package com.actionflow.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.actionflow.MainActivity
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.api.SendMessageRequest
import com.actionflow.data.models.Message
import com.actionflow.data.models.ScheduledMessage
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object ScheduledMessageScheduler {
    private const val TAG = "ActionFlowSchedMsg"
    private const val PREFS_NAME = "actionflow_scheduled_messages_prefs"
    private const val KEY_LIST = "scheduled_messages_json"

    private val DISPLAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    private val SHORT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.ENGLISH)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deliveringIds = ConcurrentHashMap.newKeySet<String>()
    private var watchdogJob: Job? = null

    private val _scheduledMessages = MutableStateFlow<List<ScheduledMessage>>(emptyList())
    val scheduledMessages = _scheduledMessages.asStateFlow()

    // Emits (conversationId, deliveredMessage) so ChatRepository updates the live chat immediately
    private val _deliveredMessages = MutableSharedFlow<Pair<String, Message>>(extraBufferCapacity = 32)
    val deliveredMessages = _deliveredMessages.asSharedFlow()

    fun formatFullDateTime(millis: Long): String {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DISPLAY_FMT)
    }

    fun formatShortDateTime(millis: Long): String {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(SHORT_FMT)
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        val stored = loadFromDisk(appCtx).sortedBy { it.scheduledAtMillis }
        _scheduledMessages.value = stored

        val now = System.currentTimeMillis()
        stored.forEach { msg ->
            if (msg.scheduledAtMillis <= now + 1000L) {
                scope.launch { deliverScheduledMessage(appCtx, msg.id) }
            } else {
                armExactAlarm(appCtx, msg)
            }
        }
        ensureWatchdogRunning(appCtx)
    }

    fun checkDueNow(context: Context) {
        val appCtx = context.applicationContext
        val stored = loadFromDisk(appCtx).sortedBy { it.scheduledAtMillis }
        _scheduledMessages.value = stored

        val now = System.currentTimeMillis()
        stored.forEach { msg ->
            if (msg.scheduledAtMillis <= now + 1000L) {
                scope.launch { deliverScheduledMessage(appCtx, msg.id) }
            }
        }
        if (stored.isNotEmpty()) {
            ensureWatchdogRunning(appCtx)
        }
    }

    fun scheduleMessage(
        context: Context,
        conversationId: String,
        conversationName: String,
        text: String,
        scheduledAtMillis: Long
    ): ScheduledMessage {
        val appCtx = context.applicationContext
        val item = ScheduledMessage(
            id = "sched_${UUID.randomUUID().toString().take(10)}",
            conversationId = conversationId,
            conversationName = conversationName.ifBlank { "Chat" },
            text = text.trim(),
            scheduledAtMillis = scheduledAtMillis,
            createdAtMillis = System.currentTimeMillis()
        )
        synchronized(this) {
            val updated = (loadFromDisk(appCtx) + item).sortedBy { it.scheduledAtMillis }
            saveToDisk(appCtx, updated)
            _scheduledMessages.value = updated
        }
        armExactAlarm(appCtx, item)
        ensureWatchdogRunning(appCtx)
        Log.d(TAG, "Scheduled message ${item.id} for conv=$conversationId at ${formatFullDateTime(scheduledAtMillis)}")
        return item
    }

    fun cancelScheduledMessage(context: Context, messageId: String) {
        val appCtx = context.applicationContext
        cancelAlarm(appCtx, messageId)
        synchronized(this) {
            val updated = loadFromDisk(appCtx).filterNot { it.id == messageId }
            saveToDisk(appCtx, updated)
            _scheduledMessages.value = updated
        }
        Log.d(TAG, "Cancelled scheduled message $messageId")
    }

    fun sendNow(context: Context, messageId: String) {
        val appCtx = context.applicationContext
        scope.launch {
            deliverScheduledMessage(appCtx, messageId)
        }
    }

    suspend fun deliverScheduledMessage(context: Context, messageId: String) {
        if (!deliveringIds.add(messageId)) return
        val appCtx = context.applicationContext
        try {
            cancelAlarm(appCtx, messageId)

            val target = synchronized(this) {
                loadFromDisk(appCtx).find { it.id == messageId }
            } ?: return

            // Ensure auth token is available even if triggered in background
            if (NetworkClient.authInterceptor.authToken.isNullOrBlank()) {
                try {
                    val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                    if (!token.isNullOrBlank()) {
                        NetworkClient.setAuthToken(token)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not refresh Firebase token before scheduled send: ${e.message}")
                }
            }

            // Send via live REST API with automatic retry for transient network / cold-start hiccups
            var sentMessage: Message? = null
            var lastError: Exception? = null
            val retryDelays = listOf(0L, 3_000L, 8_000L)
            for (waitMs in retryDelays) {
                if (waitMs > 0L) delay(waitMs)
                try {
                    val response = NetworkClient.apiService.sendMessage(
                        convId = target.conversationId,
                        body = SendMessageRequest(
                            text = target.text,
                            localKey = target.id
                        )
                    )
                    sentMessage = response.message.copy(
                        from = "me",
                        localKey = target.id,
                        status = response.message.status.ifBlank { "sent" }
                    )
                    lastError = null
                    break
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Attempt failed for scheduled message $messageId: ${e.message}")
                }
            }

            if (sentMessage == null) {
                Log.e(TAG, "Failed to deliver scheduled message $messageId after retries: ${lastError?.message}")
                return
            }

            // Remove from persistent queue once sent
            synchronized(this) {
                val updated = loadFromDisk(appCtx).filterNot { it.id == messageId }
                saveToDisk(appCtx, updated)
                _scheduledMessages.value = updated
            }

            // Immediately push into live ChatRepository so active chat thread updates instantly
            _deliveredMessages.tryEmit(target.conversationId to sentMessage)

            NotificationHelper.showNotification(
                context = appCtx,
                title = "Scheduled message sent to ${target.conversationName}",
                body = target.text,
                destinationType = "conversation",
                destinationId = target.conversationId,
                explicitNotificationId = abs("sched_sent_$messageId".hashCode())
            )
            Log.d(TAG, "Successfully delivered scheduled message $messageId on time")
        } finally {
            deliveringIds.remove(messageId)
        }
    }

    /**
     * Wall-clock watchdog (uses System.currentTimeMillis() instead of uptimeMillis delay)
     * so scheduled messages fire to the exact second while the app process is alive.
     */
    private fun ensureWatchdogRunning(context: Context) {
        if (watchdogJob?.isActive == true) return
        val appCtx = context.applicationContext
        watchdogJob = scope.launch {
            while (isActive) {
                val pending = _scheduledMessages.value
                if (pending.isEmpty()) {
                    watchdogJob = null
                    break
                }
                val now = System.currentTimeMillis()
                pending.forEach { msg ->
                    if (msg.scheduledAtMillis <= now + 500L) {
                        launch { deliverScheduledMessage(appCtx, msg.id) }
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun armExactAlarm(context: Context, msg: ScheduledMessage) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildPendingIntent(context, msg.id)

            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    msg.scheduledAtMillis,
                    pi
                )
            } else {
                // setAlarmClock fires at the exact wall-clock millisecond even in Doze mode
                val showIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(msg.scheduledAtMillis, showIntent),
                    pi
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm permission unavailable, falling back to setAndAllowWhileIdle: ${e.message}")
            try {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    msg.scheduledAtMillis,
                    buildPendingIntent(context, msg.id)
                )
            } catch (_: Exception) {}
        } catch (e: Exception) {
            Log.w(TAG, "AlarmManager schedule failed for ${msg.id}: ${e.message}")
        }
    }

    private fun cancelAlarm(context: Context, messageId: String) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(buildPendingIntent(context, messageId))
        } catch (_: Exception) {}
    }

    private fun buildPendingIntent(context: Context, messageId: String): PendingIntent {
        val requestCode = abs("af_sched_msg_$messageId".hashCode())
        val intent = Intent(context, ScheduledMessageReceiver::class.java).apply {
            putExtra(ScheduledMessageReceiver.EXTRA_SCHEDULED_ID, messageId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadFromDisk(context: Context): List<ScheduledMessage> {
        return try {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LIST, null) ?: return emptyList()
            json.decodeFromString<List<ScheduledMessage>>(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read scheduled messages: ${e.message}")
            emptyList()
        }
    }

    private fun saveToDisk(context: Context, list: List<ScheduledMessage>) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LIST, json.encodeToString(list))
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save scheduled messages: ${e.message}")
        }
    }
}
