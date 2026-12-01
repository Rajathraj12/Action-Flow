package com.actionflow.presentation.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.models.AiSuggestion
import com.actionflow.data.models.TaskSummary
import com.actionflow.data.repository.TaskRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DashboardUiState(
    val summary: TaskSummary = TaskSummary(),
    val aiSuggestions: List<AiSuggestion> = emptyList(),
    val isLoading: Boolean = false,
    val isLiveConnected: Boolean = false,
    val error: String? = null
)

class DashboardViewModel(
    private val repository: TaskRepository = TaskRepository()
) : ViewModel() {
    private val tag = "ActionFlowDashboardVM"
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState = _uiState.asStateFlow()

    private var activeWorkspaceId: String = ""
    private val dismissedIds = mutableSetOf<String>()

    init {
        // Track live Socket.IO connection state
        viewModelScope.launch {
            NetworkClient.socketManager.connectionState.collect { status ->
                _uiState.value = _uiState.value.copy(
                    isLiveConnected = status.equals("Connected", ignoreCase = true)
                )
            }
        }

        // Auto-refresh dashboard metrics in real time whenever any task changes via Socket.IO
        viewModelScope.launch {
            NetworkClient.socketManager.taskEvents.collect { (event, _) ->
                Log.d(tag, "[Real-Time Dashboard] Task event '$event' received -> refreshing dashboard")
                if (activeWorkspaceId.isNotEmpty()) {
                    refreshSilently(activeWorkspaceId)
                }
            }
        }

        // Auto-refresh AI suggestions when new messages arrive or AI detection updates a message
        viewModelScope.launch {
            NetworkClient.socketManager.messageEvents.collect { (event, _) ->
                if (activeWorkspaceId.isNotEmpty() &&
                    (event == "message:new" || event == "message_received" || event == "message:updated")
                ) {
                    // Brief delay so backend AI extraction finishes indexing
                    delay(1200)
                    refreshExtractionsOnly(activeWorkspaceId)
                }
            }
        }
    }

    fun loadDashboard(workspaceId: String) {
        if (workspaceId.isBlank()) return
        activeWorkspaceId = workspaceId
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val summaryDeferred = async { repository.fetchTaskSummary(workspaceId) }
            val extractionsDeferred = async { repository.fetchAiExtractions(workspaceId) }

            val summaryRes = summaryDeferred.await()
            val extractionsRes = extractionsDeferred.await()

            val updatedSummary = summaryRes.getOrNull() ?: _uiState.value.summary
            val updatedSuggestions = extractionsRes.getOrNull()
                ?.filterNot { dismissedIds.contains(it.id) }
                ?: _uiState.value.aiSuggestions

            val errMsg = summaryRes.exceptionOrNull()?.message
                ?: extractionsRes.exceptionOrNull()?.message

            _uiState.value = _uiState.value.copy(
                summary = updatedSummary,
                aiSuggestions = updatedSuggestions,
                isLoading = false,
                error = if (summaryRes.isFailure && extractionsRes.isFailure) errMsg else null
            )
        }
    }

    private fun refreshSilently(workspaceId: String) {
        viewModelScope.launch {
            val summaryDeferred = async { repository.fetchTaskSummary(workspaceId) }
            val extractionsDeferred = async { repository.fetchAiExtractions(workspaceId) }

            val summaryRes = summaryDeferred.await()
            val extractionsRes = extractionsDeferred.await()

            _uiState.value = _uiState.value.copy(
                summary = summaryRes.getOrNull() ?: _uiState.value.summary,
                aiSuggestions = extractionsRes.getOrNull()
                    ?.filterNot { dismissedIds.contains(it.id) }
                    ?: _uiState.value.aiSuggestions
            )
        }
    }

    private fun refreshExtractionsOnly(workspaceId: String) {
        viewModelScope.launch {
            repository.fetchAiExtractions(workspaceId).onSuccess { list ->
                _uiState.value = _uiState.value.copy(
                    aiSuggestions = list.filterNot { dismissedIds.contains(it.id) }
                )
            }
        }
    }

    fun approveSuggestion(
        suggestion: AiSuggestion,
        workspaceId: String,
        overrideTitle: String? = null,
        overridePriority: String? = null,
        overrideAssigneeId: String? = null,
    ) {
        viewModelScope.launch {
            dismissedIds.add(suggestion.id)
            _uiState.value = _uiState.value.copy(
                aiSuggestions = _uiState.value.aiSuggestions.filterNot { it.id == suggestion.id }
            )
            repository.createTask(
                workspaceId = workspaceId,
                title = overrideTitle?.takeIf { it.isNotBlank() } ?: suggestion.title,
                description = "Extracted from: ${suggestion.source}\nContext: ${suggestion.context}",
                priority = overridePriority?.takeIf { it.isNotBlank() } ?: suggestion.priority,
                dueDate = suggestion.deadlineDate,
                assigneeId = overrideAssigneeId ?: suggestion.assigneeId,
                sourceMessageId = suggestion.messageId,
                sourceConversationId = suggestion.conversationId
            )
            refreshSilently(workspaceId)
        }
    }

    fun dismissSuggestion(suggestion: AiSuggestion) {
        rejectSuggestion(suggestion.id)
    }

    fun rejectSuggestion(suggestionId: String) {
        dismissedIds.add(suggestionId)
        _uiState.value = _uiState.value.copy(
            aiSuggestions = _uiState.value.aiSuggestions.filterNot { it.id == suggestionId }
        )
    }
}
