package com.actionflow.data.repository

import android.util.Log
import com.actionflow.data.api.ActionFlowApiService
import com.actionflow.data.api.CreateDirectConvRequest
import com.actionflow.data.api.CreateGroupConvRequest
import com.actionflow.data.api.DeleteMessageRequest
import com.actionflow.data.api.DetectTaskRequest
import com.actionflow.data.api.EditMessageRequest
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.api.SendMessageRequest
import com.actionflow.data.api.SocketManager
import com.actionflow.data.local.LocalCacheStore
import com.actionflow.data.models.AiTaskDetection
import com.actionflow.data.models.Conversation
import com.actionflow.data.models.Message
import com.actionflow.data.models.MessageReminder
import com.actionflow.data.models.MessageSender
import com.actionflow.services.NotificationHelper
import com.actionflow.services.ScheduledMessageScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ChatRepository(
    private val apiService: ActionFlowApiService = NetworkClient.apiService,
    private val socketManager: SocketManager = NetworkClient.socketManager
) {
    private val repositoryScope = CoroutineScope(Dispatchers.IO)
    private val tag = "ActionFlowChatRepo"

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations = _conversations.asStateFlow()

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages = _messages.asStateFlow()

    private val _lastHttpStatus = MutableStateFlow<String>("Not requested")
    val lastHttpStatus = _lastHttpStatus.asStateFlow()

    private var activeConversationId: String? = null
    private var lastWorkspaceId: String? = null

    // Level 1: Fast In-Memory Cache keyed by workspaceId / conversationId
    private val conversationsCache = ConcurrentHashMap<String, List<Conversation>>()
    private val messagesCache = ConcurrentHashMap<String, List<Message>>()

    private fun cacheMessages(conversationId: String, list: List<Message>) {
        if (conversationId.isBlank()) return
        messagesCache[conversationId] = list
        if (activeConversationId == conversationId) {
            _messages.value = list
        }
        repositoryScope.launch {
            LocalCacheStore.saveMessages(conversationId, list)
        }
    }

    private fun cacheConversations(workspaceId: String?, list: List<Conversation>) {
        _conversations.value = list
        if (!workspaceId.isNullOrBlank()) {
            conversationsCache[workspaceId] = list
            repositoryScope.launch {
                LocalCacheStore.saveConversations(workspaceId, list)
            }
        }
    }

    fun getCachedMessages(conversationId: String): List<Message> {
        messagesCache[conversationId]?.let { return it }
        val disk = LocalCacheStore.getMessages(conversationId)
        if (disk.isNotEmpty()) {
            messagesCache[conversationId] = disk
        }
        return disk
    }

    init {
        // Hydrate cached conversations immediately on app startup (0ms) so user never sees empty/Retry Sync
        val cachedWsId = LocalCacheStore.getActiveWorkspace()?.effectiveId
        val initialConvs = if (!cachedWsId.isNullOrBlank()) {
            lastWorkspaceId = cachedWsId
            LocalCacheStore.getConversations(cachedWsId).ifEmpty { LocalCacheStore.getLatestConversations() }
        } else {
            LocalCacheStore.getLatestConversations()
        }
        if (initialConvs.isNotEmpty()) {
            _conversations.value = initialConvs
            cachedWsId?.let { conversationsCache[it] = initialConvs }
        }

        // Subscribe to real-time message events from Socket.IO
        repositoryScope.launch {
            socketManager.messageEvents.collect { (event, json) ->
                try {
                    handleSocketMessageEvent(event, json)
                } catch (e: Exception) {
                    Log.w(tag, "Error handling socket message event: ${e.message}", e)
                }
            }
        }

        // Subscribe to real-time conversation updates from Socket.IO
        repositoryScope.launch {
            socketManager.conversationEvents.collect { json ->
                try {
                    handleSocketConversationUpdate(json)
                } catch (e: Exception) {
                    Log.w(tag, "Error handling socket conversation event: ${e.message}", e)
                }
            }
        }

        // Immediately reflect scheduled messages in the live chat & conversation list upon delivery
        repositoryScope.launch {
            ScheduledMessageScheduler.deliveredMessages.collect { (convId, deliveredMsg) ->
                try {
                    val existing = messagesCache[convId]
                        ?: if (activeConversationId == convId) _messages.value else getCachedMessages(convId)
                    if (existing.none { it.effectiveId == deliveredMsg.effectiveId || (deliveredMsg.localKey != null && it.localKey == deliveredMsg.localKey) }) {
                        cacheMessages(convId, existing + deliveredMsg)
                    }
                    val updatedConvs = _conversations.value.map { conv ->
                        if (conv.effectiveId == convId) {
                            conv.copy(
                                lastMessageText = deliveredMsg.effectiveText,
                                lastMessageTime = deliveredMsg.createdAt.ifEmpty { Instant.now().toString() },
                                lastMessageAt = deliveredMsg.createdAt.ifEmpty { Instant.now().toString() }
                            )
                        } else conv
                    }
                    if (updatedConvs != _conversations.value) {
                        cacheConversations(lastWorkspaceId, updatedConvs)
                    }
                } catch (e: Exception) {
                    Log.w(tag, "Error syncing delivered scheduled message: ${e.message}", e)
                }
            }
        }
    }

    private fun handleSocketMessageEvent(event: String, json: JSONObject) {
        val data = if (json.has("message") && json.optJSONObject("message") != null) {
            json.optJSONObject("message")!!
        } else if (json.has("data") && json.optJSONObject("data") != null) {
            json.optJSONObject("data")!!
        } else {
            json
        }

        val convId = data.optString("conversationId")
            .ifEmpty { data.optString("conversation") }
            .ifEmpty { data.optString("convId") }
            .ifEmpty { data.optString("channelId") }
            .ifEmpty { data.optJSONObject("conversation")?.optString("_id") ?: "" }
            .ifEmpty { data.optJSONObject("conversation")?.optString("id") ?: "" }

        val msgId = data.optString("id")
            .ifEmpty { data.optString("_id") }
            .ifEmpty { data.optString("messageId") }

        Log.d(tag, "[Socket Event] Received $event for convId=$convId, msgId=$msgId")

        if (event == "message:new" || event == "message_received") {
            val text = data.optString("text")
                .ifEmpty { data.optString("content") }
                .ifEmpty { data.optString("body") }
                .ifEmpty { data.optString("message") }

            val createdAt = data.optString("createdAt")
                .ifEmpty { data.optString("timestamp") }
                .ifEmpty { Instant.now().toString() }
            val time = data.optString("time")
            val status = data.optString("status", "delivered")

            val senderObj = data.optJSONObject("sender")
                ?: data.optJSONObject("user")
                ?: data.optJSONObject("from")

            val senderId = senderObj?.optString("id")
                ?.ifEmpty { senderObj.optString("_id") }
                ?: data.optString("senderId")
                    .ifEmpty { data.optString("userId") }

            val senderName = senderObj?.optString("displayName")
                ?.ifEmpty { senderObj.optString("name") }
                ?: data.optString("senderName")

            val senderInitials = senderObj?.optString("initials")
                ?: if (senderName.isNotEmpty()) senderName.take(2).uppercase() else "U"

            val sender = if (!senderId.isNullOrEmpty() || senderName.isNotEmpty()) {
                MessageSender(
                    id = senderId ?: "",
                    displayName = senderName,
                    initials = senderInitials
                )
            } else null

            val currentUserId = NetworkClient.currentUserId
            val rawFrom = data.optString("from")
            val isMine = rawFrom == "me" ||
                    (!currentUserId.isNullOrEmpty() && (senderId == currentUserId || senderObj?.optString("email") == currentUserId))

            val fromType = if (isMine) "me" else if (rawFrom.isNotEmpty()) rawFrom else "them"

<<<<<<< HEAD
            val incomingLocalKey = data.optString("localKey")
=======
            // Task Reminders messages carry a deadline so the bubble can render a live countdown
            val reminderObj = data.optJSONObject("reminder")
            val reminder = reminderObj?.let {
                MessageReminder(
                    kind = it.optString("kind"),
                    taskId = it.optString("taskId"),
                    dueDate = if (it.isNull("dueDate")) null else it.optString("dueDate").ifEmpty { null }
                )
            }
>>>>>>> bb2bd86 (feat(reminders): Task Reminders chat, deadline notifications, and per-user custom reminders)

            val incomingMessage = Message(
                id = msgId.ifEmpty { "msg-${System.currentTimeMillis()}" },
                localKey = incomingLocalKey.ifEmpty { null },
                from = fromType,
                text = text,
                time = time,
                createdAt = createdAt,
                status = status,
                sender = sender,
                reminder = reminder
            )

            val isActiveConv = activeConversationId != null &&
                    (convId.isEmpty() || convId == activeConversationId)

            val targetConv = _conversations.value.find { it.effectiveId == convId }
            val isGroupConv = targetConv?.type.equals("GROUP", ignoreCase = true)
            val convDisplayName = targetConv?.effectiveName?.ifBlank { "Group Chat" } ?: "Group Chat"

            val mentionMatch = if (!isMine && text.isNotBlank()) {
                detectMentionForCurrentUser(text = text, isGroupChat = isGroupConv)
            } else {
                MentionMatch.NONE
            }

            if (isActiveConv) {
                val targetConvId = convId.ifEmpty { activeConversationId ?: "" }
                val currentList = _messages.value
                val existingIndex = currentList.indexOfFirst { msg ->
                    msg.effectiveId == incomingMessage.effectiveId ||
                        (msgId.isNotEmpty() && msg.id == msgId) ||
                        (incomingLocalKey.isNotEmpty() && msg.localKey == incomingLocalKey) ||
                        (isMine && msg.status == "sending" && msg.effectiveText == text)
                }
                val newList = if (existingIndex >= 0) {
                    val existing = currentList[existingIndex]
                    currentList.toMutableList().apply {
                        this[existingIndex] = incomingMessage.copy(
                            localKey = incomingMessage.localKey ?: existing.localKey
                        )
                    }
                } else {
                    currentList + incomingMessage
                }
                if (targetConvId.isNotEmpty()) {
                    cacheMessages(targetConvId, newList)
                } else {
                    _messages.value = newList
                }

                // Still alert the user immediately if explicitly mentioned (@username or @all in group chat)
                if (!isMine && mentionMatch != MentionMatch.NONE) {
                    notifyMention(
                        senderName = senderName.ifEmpty { "Colleague" },
                        groupName = convDisplayName,
                        isGroupConv = isGroupConv,
                        messageText = text,
                        convId = convId,
                        msgId = incomingMessage.effectiveId,
                        mentionMatch = mentionMatch
                    )
                }
            } else {
                // Keep inactive conversation cache updated in background too
                if (convId.isNotEmpty()) {
                    val cached = messagesCache[convId]
                    if (cached != null && cached.none { it.effectiveId == incomingMessage.effectiveId }) {
                        cacheMessages(convId, cached + incomingMessage)
                    }
                }
                if (!isMine) {
                    if (mentionMatch != MentionMatch.NONE) {
                        notifyMention(
                            senderName = senderName.ifEmpty { "Colleague" },
                            groupName = convDisplayName,
                            isGroupConv = isGroupConv,
                            messageText = text,
                            convId = convId,
                            msgId = incomingMessage.effectiveId,
                            mentionMatch = mentionMatch
                        )
                    } else {
                        // Show standard native notification banner for incoming message from colleague
                        NetworkClient.applicationContext?.let { ctx ->
                            NotificationHelper.showNotification(
                                context = ctx,
                                title = "New message from ${senderName.ifEmpty { "Colleague" }}",
                                body = text.ifEmpty { "Sent a message" },
                                destinationType = "conversation",
                                destinationId = convId
                            )
                        }
                    }
                }
            }

            if (convId.isNotEmpty()) {
                val found = _conversations.value.any { it.effectiveId == convId }
                if (found) {
                    val updatedConvs = _conversations.value.map { conv ->
                        if (conv.effectiveId == convId) {
                            conv.copy(
                                lastMessageText = text,
                                lastMessageTime = createdAt,
                                lastMessageAt = createdAt,
                                unread = if (activeConversationId == convId || isMine) 0 else conv.unread + 1
                            )
                        } else conv
                    }
                    cacheConversations(lastWorkspaceId, updatedConvs)
                } else {
                    lastWorkspaceId?.let { wsId ->
                        repositoryScope.launch { fetchConversations(wsId) }
                    }
                }
            }
        } else if (event == "message:updated") {
            val text = data.optString("text").ifEmpty { data.optString("content") }
            val updated = _messages.value.map {
                if (it.effectiveId == msgId) it.copy(text = text, isEdited = true) else it
            }
            val targetConvId = convId.ifEmpty { activeConversationId ?: "" }
            if (targetConvId.isNotEmpty()) cacheMessages(targetConvId, updated) else _messages.value = updated
        } else if (event == "message:deleted") {
            val updated = _messages.value.map {
                if (it.effectiveId == msgId) it.copy(isDeletedForEveryone = true, text = "🚫 This message was deleted") else it
            }
            val targetConvId = convId.ifEmpty { activeConversationId ?: "" }
            if (targetConvId.isNotEmpty()) cacheMessages(targetConvId, updated) else _messages.value = updated
        }
    }

    private fun handleSocketConversationUpdate(json: JSONObject) {
        val convId = json.optString("conversationId")
            .ifEmpty { json.optString("id") }
            .ifEmpty { json.optString("_id") }

        val lastText = json.optString("lastMessageText")
            .ifEmpty { json.optString("lastMessage") }
        val lastTime = json.optString("lastMessageTime")
            .ifEmpty { json.optString("updatedAt") }
        val lastAt = json.optString("lastMessageAt")
            .ifEmpty { json.optString("updatedAt") }
            .ifEmpty { lastTime }

        Log.d(tag, "[Socket Event] Conversation update for convId=$convId, lastText=$lastText")

        val found = _conversations.value.any { it.effectiveId == convId }
        if (found) {
            _conversations.value = _conversations.value.map { conv ->
                if (conv.effectiveId == convId) {
                    conv.copy(
                        lastMessageText = if (lastText.isNotEmpty()) lastText else conv.lastMessageText,
                        lastMessageTime = if (lastTime.isNotEmpty()) lastTime else conv.lastMessageTime,
                        lastMessageAt = if (lastAt.isNotEmpty()) lastAt else conv.lastMessageAt
                    )
                } else conv
            }
        } else {
            lastWorkspaceId?.let { wsId ->
                repositoryScope.launch { fetchConversations(wsId) }
            }
        }
    }

    fun setActiveConversation(conversationId: String?, workspaceId: String? = null) {
        activeConversationId?.let { socketManager.leaveConversation(it) }
        activeConversationId = conversationId
        if (conversationId != null) {
            // Immediately display cached messages (Level 1 RAM or Level 2 SQLite) in 0ms
            _messages.value = getCachedMessages(conversationId)
            // Immediately clear unread count for the opened conversation
            val clearedConvs = _conversations.value.map { conv ->
                if (conv.effectiveId == conversationId && conv.unread > 0) conv.copy(unread = 0) else conv
            }
            if (clearedConvs != _conversations.value) {
                cacheConversations(lastWorkspaceId, clearedConvs)
            }
            socketManager.joinConversation(conversationId, workspaceId)
            socketManager.markConversationRead(conversationId, workspaceId)
        }
    }

    suspend fun fetchConversations(workspaceId: String): Result<List<Conversation>> {
        lastWorkspaceId = workspaceId

        // Serve cached conversations immediately (Stale-While-Revalidate)
        val cached = conversationsCache[workspaceId] ?: LocalCacheStore.getConversations(workspaceId).also {
            if (it.isNotEmpty()) conversationsCache[workspaceId] = it
        }
        if (cached.isNotEmpty() && _conversations.value.isEmpty()) {
            _conversations.value = cached
        }

        return runCatching {
            val requestUrl = "${NetworkClient.currentBaseUrl}api/workspaces/$workspaceId/conversations"
            Log.d(tag, "[REST API] Requesting GET $requestUrl (workspaceId=$workspaceId)")
            _lastHttpStatus.value = "Fetching from $requestUrl..."
            val res = apiService.getConversations(workspaceId)
            val statusMsg = "200 OK (Received ${res.conversations.size} convs)"
            _lastHttpStatus.value = statusMsg
            Log.d(tag, "[REST API] Success: $statusMsg")
            cacheConversations(workspaceId, res.conversations)
            res.conversations
        }.onFailure { err ->
            val errMsg = err.message ?: "Network error"
            _lastHttpStatus.value = "Error: $errMsg"
            Log.e(tag, "[REST API Error] Failed GET conversations for workspace $workspaceId: $errMsg", err)
        }
    }

    suspend fun fetchMessages(conversationId: String): Result<List<Message>> {
        // Hydrate from Level 1 RAM / Level 2 SQLite immediately if not yet displayed
        val cached = getCachedMessages(conversationId)
        if (cached.isNotEmpty() && activeConversationId == conversationId && _messages.value.isEmpty()) {
            _messages.value = cached
        }

        return runCatching {
            val requestUrl = "${NetworkClient.currentBaseUrl}api/conversations/$conversationId/messages"
            Log.d(tag, "[REST API] Requesting GET $requestUrl (conversationId=$conversationId)")
            val res = apiService.getMessages(conversationId)
            val currentUserId = NetworkClient.currentUserId
            val processed = res.messages.map { msg ->
                val isMine = currentUserId != null && (
                    msg.sender?.id == currentUserId ||
                    (msg.sender?.id?.isNotEmpty() == true && msg.sender.id == currentUserId)
                )
                msg.copy(from = if (isMine || msg.from == "me") "me" else "them")
            }

            // Preserve any in-flight optimistic ("sending") or "failed" messages during background refresh
            val pendingLocal = (messagesCache[conversationId] ?: _messages.value).filter { local ->
                (local.status.equals("sending", ignoreCase = true) || local.status.equals("failed", ignoreCase = true)) &&
                    processed.none { srv ->
                        (local.localKey != null && srv.localKey == local.localKey) ||
                            (srv.from == "me" && srv.effectiveText == local.effectiveText)
                    }
            }
            val merged = processed + pendingLocal

            Log.d(tag, "[REST API] Success: Received ${processed.size} messages for conversation $conversationId")
            cacheMessages(conversationId, merged)
            merged
        }.onFailure { err ->
            Log.e(tag, "[REST API Error] Failed GET messages for conv $conversationId: ${err.message}", err)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        text: String,
        existingLocalKey: String? = null
    ): Result<Message> {
        val localKey = existingLocalKey ?: UUID.randomUUID().toString()
        val nowIso = Instant.now().toString()
        val optimisticMessage = Message(
            id = "local-$localKey",
            localKey = localKey,
            from = "me",
            text = text,
            createdAt = nowIso,
            status = "sending"
        )

        // 1. Optimistically update UI immediately (0ms perceived latency)
        val beforeList = messagesCache[conversationId] ?: _messages.value
        val existingIdx = beforeList.indexOfFirst { it.localKey == localKey || it.effectiveId == "local-$localKey" }
        val optimisticList = if (existingIdx >= 0) {
            beforeList.toMutableList().apply { this[existingIdx] = optimisticMessage }
        } else {
            beforeList + optimisticMessage
        }
        messagesCache[conversationId] = optimisticList
        if (activeConversationId == conversationId) {
            _messages.value = optimisticList
        }

        val optimisticConvs = _conversations.value.map { conv ->
            if (conv.effectiveId == conversationId) {
                conv.copy(
                    lastMessageText = text,
                    lastMessageTime = nowIso,
                    lastMessageAt = nowIso
                )
            } else conv
        }
        cacheConversations(lastWorkspaceId, optimisticConvs)

        // 2. Send POST request in the background and reconcile with server response
        return runCatching {
            Log.d(tag, "[REST API] Sending message in conv $conversationId (localKey=$localKey)")
            val res = apiService.sendMessage(
                conversationId,
                SendMessageRequest(text = text, localKey = localKey)
            )
            val rawMsg = res.message
            val currentUserId = NetworkClient.currentUserId
            val isMine = currentUserId != null && (rawMsg.sender?.id == currentUserId)
            val sentMessage = rawMsg.copy(
                from = if (isMine || rawMsg.from == "me") "me" else "them",
                localKey = rawMsg.localKey?.ifEmpty { null } ?: localKey,
                status = rawMsg.status.ifBlank { "sent" }
            )

            val currentList = messagesCache[conversationId] ?: _messages.value
            val serverIdIdx = currentList.indexOfFirst { it.effectiveId == sentMessage.effectiveId }
            val localKeyIdx = currentList.indexOfFirst { it.localKey == localKey }

            val updatedList = currentList.toMutableList()
            when {
                serverIdIdx >= 0 -> {
                    updatedList[serverIdIdx] = sentMessage
                    if (localKeyIdx >= 0 && localKeyIdx != serverIdIdx) {
                        updatedList.removeAt(localKeyIdx)
                    }
                }
                localKeyIdx >= 0 -> {
                    updatedList[localKeyIdx] = sentMessage
                }
                else -> {
                    updatedList.add(sentMessage)
                }
            }
            cacheMessages(conversationId, updatedList)

            val sentTimestamp = sentMessage.createdAt.ifEmpty { nowIso }
            val updatedConvs = _conversations.value.map { conv ->
                if (conv.effectiveId == conversationId) {
                    conv.copy(
                        lastMessageText = sentMessage.effectiveText,
                        lastMessageTime = sentTimestamp,
                        lastMessageAt = sentTimestamp
                    )
                } else conv
            }
            cacheConversations(lastWorkspaceId, updatedConvs)
            sentMessage
        }.onFailure { err ->
            Log.e(tag, "[REST API Error] Failed to send message in conv $conversationId: ${err.message}", err)
            // Mark optimistic message as failed so user can tap to retry
            val failedList = (messagesCache[conversationId] ?: _messages.value).map { msg ->
                if (msg.localKey == localKey || msg.effectiveId == "local-$localKey") {
                    msg.copy(status = "failed")
                } else msg
            }
            cacheMessages(conversationId, failedList)
        }
    }

    suspend fun retryMessage(conversationId: String, failedMessage: Message): Result<Message> {
        val retryKey = failedMessage.localKey?.ifEmpty { null }
            ?: failedMessage.effectiveId.removePrefix("local-").ifEmpty { UUID.randomUUID().toString() }
        return sendMessage(
            conversationId = conversationId,
            text = failedMessage.effectiveText,
            existingLocalKey = retryKey
        )
    }

    suspend fun editMessage(conversationId: String, messageId: String, newText: String): Result<Message> = runCatching {
        val res = apiService.editMessage(conversationId, messageId, EditMessageRequest(text = newText))
        val updated = (messagesCache[conversationId] ?: _messages.value).map {
            if (it.effectiveId == messageId) res.message.copy(from = it.from, isEdited = true) else it
        }
        cacheMessages(conversationId, updated)
        res.message
    }

    suspend fun deleteMessage(conversationId: String, messageId: String, forEveryone: Boolean): Result<Unit> = runCatching {
        val deleteType = if (forEveryone) "everyone" else "me"
        apiService.deleteMessage(conversationId, messageId, DeleteMessageRequest(deleteType = deleteType))
        val updated = (messagesCache[conversationId] ?: _messages.value).map {
            if (it.effectiveId == messageId) {
                if (forEveryone) it.copy(isDeletedForEveryone = true, text = "🚫 This message was deleted")
                else it
            } else it
        }.filterNot { it.effectiveId == messageId && !forEveryone }
        cacheMessages(conversationId, updated)
    }

    suspend fun detectTaskFromMessage(
        workspaceId: String,
        conversationId: String,
        messageId: String
    ): Result<AiTaskDetection> = runCatching {
        val res = apiService.detectTask(
            DetectTaskRequest(
                workspaceId = workspaceId,
                conversationId = conversationId,
                messageId = messageId
            )
        )
        val detection = res.toAiTaskDetection()
        val updated = (messagesCache[conversationId] ?: _messages.value).map { msg ->
            if (msg.effectiveId == messageId) msg.copy(aiTaskDetection = detection) else msg
        }
        cacheMessages(conversationId, updated)
        detection
    }

    suspend fun createDirectConversation(workspaceId: String, participantId: String): Result<Conversation> = runCatching {
        val res = apiService.createDirectConversation(workspaceId, CreateDirectConvRequest(participantId = participantId))
        _conversations.value = listOf(res.conversation) + _conversations.value.filterNot { it.effectiveId == res.conversation.effectiveId }
        res.conversation
    }

    suspend fun createGroupConversation(
        workspaceId: String,
        name: String,
        description: String?,
        participantIds: List<String>
    ): Result<Conversation> = runCatching {
        val res = apiService.createGroupConversation(
            workspaceId,
            CreateGroupConvRequest(name = name, description = description, participantIds = participantIds)
        )
        _conversations.value = listOf(res.conversation) + _conversations.value.filterNot { it.effectiveId == res.conversation.effectiveId }
        res.conversation
    }

    private enum class MentionMatch { NONE, DIRECT, ALL }

    private fun detectMentionForCurrentUser(text: String, isGroupChat: Boolean): MentionMatch {
        if (!text.contains('@')) return MentionMatch.NONE
        val mentionRegex = Regex("(?<=^|\\s)@([A-Za-z0-9._-]+)")
        val tokens = mentionRegex.findAll(text).map { it.groupValues[1].lowercase() }.toList()
        if (tokens.isEmpty()) return MentionMatch.NONE

        val me = AuthRepository.currentUserFlow.value
        val myHandles = buildSet {
            me?.displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { name ->
                add(name.lowercase())
                add(name.lowercase().replace(Regex("\\s+"), ""))
                add(name.lowercase().replace(Regex("\\s+"), "_"))
                name.split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() }?.let { add(it.lowercase()) }
            }
            me?.email?.substringBefore("@")?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it.lowercase()) }
            me?.uid?.takeIf { it.isNotEmpty() }?.let { add(it.lowercase()) }
            NetworkClient.currentUserId?.takeIf { it.isNotEmpty() }?.let { add(it.lowercase()) }
        }

        if (tokens.any { it in myHandles }) {
            return MentionMatch.DIRECT
        }
        if (isGroupChat && tokens.any { it == "all" }) {
            return MentionMatch.ALL
        }
        return MentionMatch.NONE
    }

    private fun notifyMention(
        senderName: String,
        groupName: String,
        isGroupConv: Boolean,
        messageText: String,
        convId: String,
        msgId: String,
        mentionMatch: MentionMatch
    ) {
        val ctx = NetworkClient.applicationContext ?: return
        val title = when (mentionMatch) {
            MentionMatch.DIRECT -> if (isGroupConv) {
                "$senderName mentioned you in $groupName"
            } else {
                "$senderName mentioned you"
            }
            MentionMatch.ALL -> "$senderName mentioned @all in $groupName"
            MentionMatch.NONE -> return
        }
        val notifId = kotlin.math.abs(("mention_${convId}_$msgId").hashCode())
        NotificationHelper.showNotification(
            context = ctx,
            title = title,
            body = messageText.ifBlank { "Mentioned you in a message" },
            destinationType = "conversation",
            destinationId = convId,
            explicitNotificationId = notifId
        )
    }
}
