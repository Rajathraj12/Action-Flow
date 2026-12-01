package com.actionflow.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.actionflow.data.models.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object TaskDeadlineReminderScheduler {
    private const val TAG = "ActionFlowDeadlineSched"
    private const val PREFS_NAME = "actionflow_deadline_alerts"
    private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val DISPLAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.ENGLISH)

    private val REMINDER_OFFSETS = listOf(
        60L * 60L * 1000L to "in 1 hour",
        15L * 60L * 1000L to "in 15 mins",
    )

    fun parseDueDateMillis(dueDate: String?): Long? {
        val raw = dueDate?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return try {
            Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(raw).toInstant().toEpochMilli()
            } catch (_: Exception) {
                try {
                    // Date-only string like "2026-12-02" -> default 09:00 AM IST
                    val date = LocalDate.parse(raw.take(10))
                    ZonedDateTime.of(date, LocalTime.of(9, 0), IST_ZONE).toInstant().toEpochMilli()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    fun formatDueDateIst(dueDate: String?): String {
        val millis = parseDueDateMillis(dueDate) ?: return ""
        return Instant.ofEpochMilli(millis).atZone(IST_ZONE).format(DISPLAY_FMT)
    }

    fun syncRemindersForTasks(
        context: Context,
        tasks: List<Task>,
        currentUserId: String?,
    ) {
        val now = System.currentTimeMillis()
        tasks.forEach { task ->
            val taskId = task.effectiveId
            if (taskId.isBlank()) return@forEach

            val isAssignedToMe = !currentUserId.isNullOrBlank() && (
                task.assignee?.uid == currentUserId ||
                    task.assigneeId == currentUserId
            )

            // Cancel alarms for completed tasks or tasks not assigned to the current user
            if (task.isDone || !isAssignedToMe) {
                cancelRemindersForTask(context, taskId)
                return@forEach
            }

            val dueMillis = parseDueDateMillis(task.dueDate)
            if (dueMillis == null) {
                cancelRemindersForTask(context, taskId)
                return@forEach
            }

            // If deadline is already approaching within the next 60 minutes (and hasn't passed by >24h),
            // fire a one-time immediate approaching alert so the user doesn't miss it.
            val msRemaining = dueMillis - now
            if (msRemaining in 1L..(60L * 60L * 1000L)) {
                val minsLeft = (msRemaining / 60000L).coerceAtLeast(1L)
                val alertKey = "soon_${taskId}_$dueMillis"
                if (!hasFiredImmediateAlert(context, alertKey)) {
                    markImmediateAlertFired(context, alertKey)
                    NotificationHelper.showNotification(
                        context = context.applicationContext,
                        title = "Deadline Approaching (in $minsLeft mins)",
                        body = "${task.title} • Priority: ${task.priority.uppercase()}",
                        destinationType = "task",
                        destinationId = taskId,
                        explicitNotificationId = abs(alertKey.hashCode()),
                    )
                }
            }

            // Schedule future approaching-deadline alarms (1 hour before & 15 mins before)
            REMINDER_OFFSETS.forEach { (offsetMs, label) ->
                val triggerAt = dueMillis - offsetMs
                if (triggerAt > now + 5_000L) {
                    scheduleAlarm(
                        context = context,
                        taskId = taskId,
                        taskTitle = task.title,
                        priority = task.priority,
                        label = label,
                        triggerAtMillis = triggerAt,
                    )
                } else {
                    cancelSingleAlarm(context, taskId, label)
                }
            }
        }
    }

    fun cancelRemindersForTask(context: Context, taskId: String) {
        if (taskId.isBlank()) return
        REMINDER_OFFSETS.forEach { (_, label) ->
            cancelSingleAlarm(context, taskId, label)
        }
    }

    private fun scheduleAlarm(
        context: Context,
        taskId: String,
        taskTitle: String,
        priority: String,
        label: String,
        triggerAtMillis: Long,
    ) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pendingIntent = buildPendingIntent(
                context = context,
                taskId = taskId,
                taskTitle = taskTitle,
                priority = priority,
                label = label,
            )
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
            Log.d(TAG, "Scheduled deadline alert ($label) for task '$taskTitle' at $triggerAtMillis")
        } catch (e: Exception) {
            Log.w(TAG, "Unable to schedule alarm for task $taskId: ${e.message}")
        }
    }

    private fun cancelSingleAlarm(context: Context, taskId: String, label: String) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pendingIntent = buildPendingIntent(
                context = context,
                taskId = taskId,
                taskTitle = "",
                priority = "",
                label = label,
            )
            alarmManager.cancel(pendingIntent)
        } catch (_: Exception) {}
    }

    private fun buildPendingIntent(
        context: Context,
        taskId: String,
        taskTitle: String,
        priority: String,
        label: String,
    ): PendingIntent {
        val requestCode = abs("af_deadline_${taskId}_$label".hashCode())
        val intent = Intent(context, TaskDeadlineReceiver::class.java).apply {
            putExtra(TaskDeadlineReceiver.EXTRA_TASK_ID, taskId)
            putExtra(TaskDeadlineReceiver.EXTRA_TASK_TITLE, taskTitle)
            putExtra(TaskDeadlineReceiver.EXTRA_REMINDER_LABEL, label)
            putExtra(TaskDeadlineReceiver.EXTRA_TASK_PRIORITY, priority)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun hasFiredImmediateAlert(context: Context, key: String): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(key, false)
    }

    private fun markImmediateAlertFired(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(key, true)
            .apply()
    }
}
