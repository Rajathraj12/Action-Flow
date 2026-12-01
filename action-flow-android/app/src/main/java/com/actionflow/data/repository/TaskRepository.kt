package com.actionflow.data.repository

import android.util.Log
import com.actionflow.data.api.ActionFlowApiService
import com.actionflow.data.api.CreateTaskRequest
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.api.SocketManager
import com.actionflow.data.api.UpdateTaskAssigneeRequest
import com.actionflow.data.api.UpdateTaskRequest
import com.actionflow.data.api.UpdateTaskStatusRequest
import com.actionflow.data.models.AiSuggestion
import com.actionflow.data.models.AuthUser
import com.actionflow.data.models.Task
import com.actionflow.data.models.TaskSummary
import com.actionflow.services.NotificationHelper
import com.actionflow.services.TaskDeadlineReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

class TaskRepository(
    private val apiService: ActionFlowApiService = NetworkClient.apiService,
    private val socketManager: SocketManager = NetworkClient.socketManager,
) {
    private val repositoryScope = CoroutineScope(Dispatchers.IO)
    private val tag = "ActionFlowTaskRepo"

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks = _tasks.asStateFlow()

    private val _summary = MutableStateFlow<TaskSummary?>(null)
    val summary = _summary.asStateFlow()

    private var lastWorkspaceId: String? = null

    init {
        // Subscribe to real-time task events from Socket.IO
        repositoryScope.launch {
            socketManager.taskEvents.collect { (event, json) ->
                try {
                    handleSocketTaskEvent(event, json)
                } catch (e: Exception) {
                    Log.w(tag, "Error handling socket task event: ${e.message}", e)
                }
            }
        }

        // Automatically resync tasks whenever Socket.IO reconnects
        repositoryScope.launch {
            socketManager.connectionState.collect { status ->
                if (status.equals("Connected", ignoreCase = true)) {
                    lastWorkspaceId?.let { wsId ->
                        fetchTasks(wsId)
                    }
                }
            }
        }
    }

    private fun handleSocketTaskEvent(event: String, json: JSONObject) {
        val data = if (json.has("task") && json.optJSONObject("task") != null) {
            json.optJSONObject("task")!!
        } else if (json.has("data") && json.optJSONObject("data") != null) {
            json.optJSONObject("data")!!
        } else {
            json
        }

        val taskId = data.optString("id")
            .ifEmpty { data.optString("_id") }
            .ifEmpty { data.optString("taskId") }
            .ifEmpty { json.optString("taskId") }

        val eventWsId = data.optString("workspaceId")
            .ifEmpty { json.optString("workspaceId") }
            .ifEmpty { lastWorkspaceId ?: "" }

        if (taskId.isNotEmpty()) {
            val meId = NetworkClient.currentUserId
            when (event) {
                "task:created" -> {
                    val incomingTask = parseTaskJson(data)
                    val current = _tasks.value
                    if (current.none { it.effectiveId == incomingTask.effectiveId }) {
                        _tasks.value = listOf(incomingTask) + current
                    }
                    notifyIfAssignedToMe(incomingTask, meId)
                    syncDeadlineReminders(_tasks.value)
                }
                "task:updated", "task:status_changed", "task:completed", "task:assigned" -> {
                    val incomingTask = parseTaskJson(data)
                    val current = _tasks.value
                    val exists = current.any { it.effectiveId == taskId }
                    if (exists) {
                        _tasks.value = current.map { existing ->
                            if (existing.effectiveId == taskId) {
                                existing.copy(
                                    title = incomingTask.title.ifBlank { existing.title },
                                    description = incomingTask.description.ifBlank { existing.description },
                                    status = data.optString("status").ifBlank { existing.status },
                                    priority = data.optString("priority").ifBlank { existing.priority },
                                    dueDate = incomingTask.dueDate ?: existing.dueDate,
                                    isOverdue = if (data.has("isOverdue")) incomingTask.isOverdue else existing.isOverdue,
                                    assignee = incomingTask.assignee ?: existing.assignee,
                                    createdBy = incomingTask.createdBy ?: existing.createdBy
                                )
                            } else existing
                        }
                    } else if (incomingTask.title.isNotBlank()) {
                        _tasks.value = listOf(incomingTask) + current
                    }
                    if (event == "task:assigned") {
                        notifyIfAssignedToMe(incomingTask, meId)
                    }
                    syncDeadlineReminders(_tasks.value)
                }
                "task:deleted" -> {
                    _tasks.value = _tasks.value.filterNot { it.effectiveId == taskId }
                    NetworkClient.applicationContext?.let { ctx ->
                        TaskDeadlineReminderScheduler.cancelRemindersForTask(ctx, taskId)
                    }
                }
            }
        }

        // Silent background resync so all populated fields (assignee, overdue, summary) stay 100% accurate
        if (eventWsId.isNotEmpty() && (lastWorkspaceId == null || eventWsId == lastWorkspaceId)) {
            repositoryScope.launch {
                fetchTasks(eventWsId)
            }
        }
    }

    private fun notifyIfAssignedToMe(task: Task, meId: String?) {
        val ctx = NetworkClient.applicationContext ?: return
        if (meId.isNullOrBlank()) return

        val assignedToMe = task.assignee?.uid == meId || task.assigneeId == meId
        val createdByMe = task.createdBy?.uid == meId || task.creator?.uid == meId || task.creatorId == meId
        if (!assignedToMe || createdByMe || task.isDone) return

        val creatorName = task.createdBy?.displayName?.ifBlank { null }
            ?: task.creator?.displayName?.ifBlank { null }
        val notifTitle = if (creatorName != null) {
            "$creatorName assigned you a task"
        } else {
            "New Task Scheduled for You"
        }
        val dueFormatted = TaskDeadlineReminderScheduler.formatDueDateIst(task.dueDate)
        val notifBody = buildString {
            append(task.title.ifBlank { "You have a new task" })
            append(" • ")
            append(task.priority.uppercase())
            if (dueFormatted.isNotEmpty()) {
                append(" • Due ")
                append(dueFormatted)
            }
        }
        NotificationHelper.showNotification(
            context = ctx,
            title = notifTitle,
            body = notifBody,
            destinationType = "task",
            destinationId = task.effectiveId,
        )
    }

    private fun syncDeadlineReminders(tasks: List<Task>) {
        val ctx = NetworkClient.applicationContext ?: return
        TaskDeadlineReminderScheduler.syncRemindersForTasks(
            context = ctx,
            tasks = tasks,
            currentUserId = NetworkClient.currentUserId,
        )
    }

    private fun parseUserJson(jsonObj: JSONObject?): AuthUser? {
        if (jsonObj == null) return null
        val id = jsonObj.optString("id").ifEmpty { jsonObj.optString("_id") }
        val displayName = jsonObj.optString("displayName").ifEmpty { jsonObj.optString("name") }
        val email = jsonObj.optString("email")
        val initials = jsonObj.optString("initials").ifEmpty { if (displayName.isNotEmpty()) displayName.take(2).uppercase() else "U" }
        val avatarUrl = jsonObj.optString("avatarUrl").ifEmpty { null }
        if (id.isEmpty() && displayName.isEmpty()) return null
        return AuthUser(
            id = id,
            email = email,
            displayName = displayName,
            initials = initials,
            avatarUrl = avatarUrl
        )
    }

    private fun parseTaskJson(json: JSONObject): Task {
        val taskId = json.optString("id").ifEmpty { json.optString("_id") }
        val workspaceId = json.optString("workspaceId")
        val title = json.optString("title")
        val description = json.optString("description")
        val status = json.optString("status", "TODO")
        val priority = json.optString("priority", "MEDIUM")
        val dueDate = json.optString("dueDate").ifEmpty { null }
        val isOverdue = json.optBoolean("isOverdue", false)
        val assigneeObj = json.optJSONObject("assignee")
        val createdByObj = json.optJSONObject("createdBy") ?: json.optJSONObject("creator")
        val srcMsgId = json.optString("sourceMessageId").ifEmpty { null }
        val srcConvId = json.optString("sourceConversationId").ifEmpty { null }

        return Task(
            id = taskId,
            workspaceId = workspaceId,
            title = title,
            description = description,
            status = status,
            priority = priority,
            dueDate = dueDate,
            isOverdue = isOverdue,
            assignee = parseUserJson(assigneeObj),
            createdBy = parseUserJson(createdByObj),
            sourceMessageId = srcMsgId,
            sourceConversationId = srcConvId
        )
    }

    suspend fun fetchTasks(
        workspaceId: String,
        filter: String? = null,
        status: String? = null,
        priority: String? = null,
        assigneeId: String? = null,
        search: String? = null,
    ): Result<List<Task>> = runCatching {
        lastWorkspaceId = workspaceId
        val res = apiService.getTasks(
            workspaceId = workspaceId,
            filter = filter,
            status = status,
            priority = priority,
            assigneeId = assigneeId,
            search = search,
        )
        _tasks.value = res.tasks
        syncDeadlineReminders(res.tasks)
        res.tasks
    }

    suspend fun createTask(
        workspaceId: String,
        title: String,
        description: String = "",
        priority: String = "MEDIUM",
        dueDate: String? = null,
        assigneeId: String? = null,
        sourceMessageId: String? = null,
        sourceConversationId: String? = null,
    ): Result<Task> = runCatching {
        val res = apiService.createTask(
            workspaceId = workspaceId,
            body = CreateTaskRequest(
                title = title,
                description = description,
                priority = priority,
                dueDate = dueDate,
                assigneeId = assigneeId,
                sourceMessageId = sourceMessageId,
                sourceConversationId = sourceConversationId,
            ),
        )
        _tasks.value = listOf(res.task) + _tasks.value.filterNot { it.effectiveId == res.task.effectiveId }
        res.task
    }

    suspend fun updateTask(
        workspaceId: String,
        taskId: String,
        title: String? = null,
        description: String? = null,
        status: String? = null,
        priority: String? = null,
        dueDate: String? = null,
        assigneeId: String? = null,
    ): Result<Task> {
        val resolvedWsId = workspaceId.ifBlank { lastWorkspaceId ?: "" }
        val previous = _tasks.value
        // Optimistic instant UI update (0ms)
        _tasks.value = previous.map { task ->
            if (task.effectiveId == taskId) {
                task.copy(
                    title = title ?: task.title,
                    description = description ?: task.description,
                    status = status ?: task.status,
                    priority = priority ?: task.priority,
                    dueDate = dueDate ?: task.dueDate,
                    assigneeId = assigneeId ?: task.assigneeId
                )
            } else task
        }

        return runCatching {
            var latestTask: Task? = null

            // 1. Update status via dedicated /status endpoint
            if (!status.isNullOrBlank()) {
                val statusRes = apiService.updateTaskStatus(
                    workspaceId = resolvedWsId,
                    taskId = taskId,
                    body = UpdateTaskStatusRequest(status = status.uppercase()),
                )
                latestTask = statusRes.task
            }

            // 2. Update assignee via dedicated /assignee endpoint
            if (!assigneeId.isNullOrBlank()) {
                val assigneeRes = apiService.updateTaskAssignee(
                    workspaceId = resolvedWsId,
                    taskId = taskId,
                    body = UpdateTaskAssigneeRequest(assigneeId = assigneeId),
                )
                latestTask = assigneeRes.task
            }

            // 3. Update task metadata fields if any were provided
            if (title != null || description != null || priority != null || dueDate != null) {
                val res = apiService.updateTask(
                    workspaceId = resolvedWsId,
                    taskId = taskId,
                    body = UpdateTaskRequest(
                        title = title,
                        description = description,
                        priority = priority,
                        dueDate = dueDate,
                    ),
                )
                latestTask = res.task
            }

            val finalTask = latestTask ?: _tasks.value.first { it.effectiveId == taskId }
            _tasks.value = _tasks.value.map { if (it.effectiveId == taskId) finalTask else it }
            syncDeadlineReminders(_tasks.value)
            finalTask
        }.onFailure { err ->
            Log.e(tag, "Failed to update task $taskId: ${err.message}", err)
            _tasks.value = previous
        }
    }

    suspend fun deleteTask(workspaceId: String, taskId: String): Result<Unit> {
        val previous = _tasks.value
        _tasks.value = previous.filterNot { it.effectiveId == taskId }
        return runCatching {
            apiService.deleteTask(workspaceId, taskId)
            NetworkClient.applicationContext?.let { ctx ->
                TaskDeadlineReminderScheduler.cancelRemindersForTask(ctx, taskId)
            }
            Unit
        }.onFailure {
            _tasks.value = previous
        }
    }

    suspend fun fetchTaskSummary(workspaceId: String): Result<TaskSummary> = runCatching {
        val res = apiService.getTaskSummary(workspaceId)
        _summary.value = res.summary
        res.summary
    }

    suspend fun fetchAiExtractions(workspaceId: String): Result<List<AiSuggestion>> = runCatching {
        apiService.getAiExtractions(workspaceId).extractions
    }
}
