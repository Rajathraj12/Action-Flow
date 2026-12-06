package com.actionflow.presentation.screens.chat

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.models.Message
import com.actionflow.data.models.ScheduledMessage
import com.actionflow.data.models.Task
import com.actionflow.data.models.WorkspaceMember
import com.actionflow.data.models.formatIsoTime
import com.actionflow.services.ScheduledMessageScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.actionflow.presentation.components.ActionFlowAvatar
import com.actionflow.presentation.components.DynamicIslandTaskCapsule
import com.actionflow.presentation.components.MessageBubble
import com.actionflow.presentation.components.MessageInputBar
import com.actionflow.presentation.components.PriorityBadge
import com.actionflow.presentation.components.QuickEmojiReactionRow
import com.actionflow.presentation.components.TaskCard
import com.actionflow.presentation.viewmodels.ChatViewModel
import kotlinx.coroutines.launch

private data class MentionCandidate(
    val id: String,
    val handle: String,
    val displayName: String,
    val subtitle: String,
    val initials: String,
    val online: Boolean,
    val isAll: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    conversationId: String,
    viewModel: ChatViewModel,
    onBackClick: () -> Unit,
    onGroupInfoClick: () -> Unit,
    onConvertTaskClick: (Message) -> Unit,
    modifier: Modifier = Modifier,
    workspaceId: String? = null,
    workspaceMembers: List<WorkspaceMember> = emptyList(),
    ongoingTasks: List<Task> = emptyList(),
    topExtraPadding: Dp = 0.dp,
    onToggleTaskStatus: (Task) -> Unit = {},
    onOpenAllTasksClick: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val conv = uiState.activeConversation
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var draftText by remember { mutableStateOf("") }
    var editingMessage by remember { mutableStateOf<Message?>(null) }
    var selectedMessageForOptions by remember { mutableStateOf<Message?>(null) }
    var messageForInfo by remember { mutableStateOf<Message?>(null) }
    var messageForDelete by remember { mutableStateOf<Message?>(null) }
    var showOngoingTasksSheet by remember { mutableStateOf(false) }
    var showEmojiQuickRow by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showScheduledQueueSheet by remember { mutableStateOf(false) }

    val allScheduled by ScheduledMessageScheduler.scheduledMessages.collectAsState()
    val convScheduledMessages = remember(allScheduled, conversationId) {
        allScheduled.filter { it.conversationId == conversationId }
    }

    val listState = rememberLazyListState()
    var hasScrolledInitially by remember(conversationId) { mutableStateOf(false) }

    val isGroupConversation = conv?.type.equals("GROUP", ignoreCase = true)
    val myUserId = NetworkClient.currentUserId

    // Build @mention suggestions (includes @all for Group Chats + member handles/IDs)
    val allMentionCandidates = remember(conv, workspaceMembers, myUserId) {
        val list = mutableListOf<MentionCandidate>()
        if (isGroupConversation) {
            list.add(
                MentionCandidate(
                    id = "all",
                    handle = "all",
                    displayName = "all",
                    subtitle = "Notify everyone in this group",
                    initials = "@",
                    online = true,
                    isAll = true,
                )
            )
        }
        val seenIds = mutableSetOf<String>()
        val rawParticipants = conv?.participants.orEmpty()
        rawParticipants.forEach { p ->
            val uid = p.effectiveId
            if (uid.isNotBlank() && uid != myUserId && seenIds.add(uid)) {
                val baseName = p.displayName.ifBlank { p.email.substringBefore("@").ifBlank { uid } }
                val handle = baseName.trim().replace(Regex("\\s+"), "")
                val emailHandle = p.email.substringBefore("@").takeIf { it.isNotBlank() }
                val sub = buildString {
                    append("@$handle")
                    if (!emailHandle.isNullOrBlank() && !emailHandle.equals(handle, ignoreCase = true)) {
                        append(" • $emailHandle")
                    }
                }
                list.add(
                    MentionCandidate(
                        id = uid,
                        handle = handle,
                        displayName = baseName,
                        subtitle = sub,
                        initials = p.initials.ifBlank { baseName.take(2).uppercase() },
                        online = p.online,
                    )
                )
            }
        }
        if (!isGroupConversation && conv?.otherUser != null) {
            val other = conv.otherUser
            val uid = other.effectiveId
            if (uid.isNotBlank() && uid != myUserId && seenIds.add(uid)) {
                val baseName = other.displayName.ifBlank { other.email.substringBefore("@").ifBlank { uid } }
                val handle = baseName.trim().replace(Regex("\\s+"), "")
                list.add(
                    MentionCandidate(
                        id = uid,
                        handle = handle,
                        displayName = baseName,
                        subtitle = "@$handle",
                        initials = other.initials.ifBlank { baseName.take(2).uppercase() },
                        online = other.online,
                    )
                )
            }
        }
        // Fallback / supplement with workspace members in Group Chats (or if participant list was omitted)
        if (isGroupConversation || seenIds.isEmpty()) {
            workspaceMembers.forEach { m ->
                val uid = m.effectiveUserId
                if (uid.isNotBlank() && uid != myUserId && seenIds.add(uid)) {
                    val baseName = m.displayName.ifBlank { m.email.substringBefore("@").ifBlank { uid } }
                    val handle = baseName.trim().replace(Regex("\\s+"), "")
                    val emailHandle = m.email.substringBefore("@").takeIf { it.isNotBlank() }
                    val sub = buildString {
                        append("@$handle")
                        if (!emailHandle.isNullOrBlank() && !emailHandle.equals(handle, ignoreCase = true)) {
                            append(" • $emailHandle")
                        }
                    }
                    list.add(
                        MentionCandidate(
                            id = uid,
                            handle = handle,
                            displayName = baseName,
                            subtitle = sub,
                            initials = m.initials.ifBlank { baseName.take(2).uppercase() },
                            online = m.online,
                        )
                    )
                }
            }
        }
        list
    }

    val activeMentionMatch = remember(draftText) {
        Regex("(?:^|\\s)@([A-Za-z0-9._-]*)$").find(draftText)
    }
    val activeMentionQuery = activeMentionMatch?.groupValues?.getOrNull(1)
    val filteredMentionCandidates = remember(activeMentionQuery, allMentionCandidates) {
        if (activeMentionQuery == null) {
            emptyList()
        } else if (activeMentionQuery.isEmpty()) {
            allMentionCandidates
        } else {
            allMentionCandidates.filter { candidate ->
                candidate.handle.contains(activeMentionQuery, ignoreCase = true) ||
                    candidate.displayName.contains(activeMentionQuery, ignoreCase = true) ||
                    candidate.subtitle.contains(activeMentionQuery, ignoreCase = true) ||
                    candidate.id.contains(activeMentionQuery, ignoreCase = true)
            }
        }
    }

    DisposableEffect(conversationId, workspaceId) {
        viewModel.selectConversation(conversationId, workspaceId)
        onDispose {
            viewModel.closeConversation()
        }
    }

    LaunchedEffect(conversationId, uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            val lastIndex = uiState.messages.size - 1
            if (!hasScrolledInitially) {
                listState.scrollToItem(lastIndex)
                hasScrolledInitially = true
            } else {
                listState.animateScrollToItem(lastIndex)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                )
                            )
                            .padding(top = topExtraPadding)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }

                        ActionFlowAvatar(
                            initials = conv?.effectiveInitials ?: "U",
                            online = conv?.online ?: false,
                            isGroup = conv?.type == "GROUP",
                            size = 38.dp,
                            onClick = onGroupInfoClick,
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onGroupInfoClick() },
                        ) {
                            Text(
                                text = conv?.effectiveName ?: "Conversation",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (conv?.online == true) "Online" else if (conv?.type == "GROUP") "${conv.participantCount} members" else "Offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (conv?.online == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        IconButton(onClick = {}) {
                            Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {}) {
                            Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onGroupInfoClick) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
        bottomBar = {
            Column {
                // Live @Mention Suggestions Popup
                if (filteredMentionCandidates.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AlternateEmail,
                                    contentDescription = "Mentions",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isGroupConversation) "Mention a member or @all" else "Mention user",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp),
                            ) {
                                items(filteredMentionCandidates, key = { it.id }) { candidate ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val match = activeMentionMatch
                                                if (match != null) {
                                                    val atIndex = draftText.lastIndexOf('@')
                                                    if (atIndex >= 0) {
                                                        draftText = draftText.substring(0, atIndex) + "@${candidate.handle} "
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (candidate.isAll) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Groups,
                                                    contentDescription = "Mention all",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        } else {
                                            ActionFlowAvatar(
                                                initials = candidate.initials,
                                                online = candidate.online,
                                                isGroup = false,
                                                size = 34.dp,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (candidate.isAll) "@all" else candidate.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (candidate.isAll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = candidate.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showEmojiQuickRow) {
                    QuickEmojiReactionRow(
                        onEmojiSelected = { emoji ->
                            draftText += emoji
                            showEmojiQuickRow = false
                        },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 6.dp),
                    )
                }

                // Active Edit Mode Banner
                editingMessage?.let { editing ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Editing",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Editing message",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = editing.effectiveText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingMessage = null
                                    draftText = ""
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel editing",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Pending Scheduled Messages Banner (for this conversation)
                if (convScheduledMessages.isNotEmpty()) {
                    val nextMsg = convScheduledMessages.first()
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showScheduledQueueSheet = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.ScheduleSend,
                                contentDescription = "Scheduled messages",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${convScheduledMessages.size} scheduled • Next: ${ScheduledMessageScheduler.formatShortDateTime(nextMsg.scheduledAtMillis)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "View scheduled",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (conv?.isSystem == true) {
                    Text(
                        text = "Automated chat — task assignments and deadline reminders appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                } else {
                    MessageInputBar(
                        text = draftText,
                        onTextChange = { draftText = it },
                        onSend = {
                            val trimmed = draftText.trim()
                            if (trimmed.isNotEmpty()) {
                                val currentEdit = editingMessage
                                if (currentEdit != null) {
                                    viewModel.editMessage(currentEdit.effectiveId, trimmed)
                                    editingMessage = null
                                } else {
                                    viewModel.sendMessage(trimmed)
                                }
                                draftText = ""
                            }
                        },
                        onEmojiToggle = { showEmojiQuickRow = !showEmojiQuickRow },
                        onAttach = {},
                        onScheduleClick = {
                            if (editingMessage != null) {
                                scope.launch { snackbarHostState.showSnackbar("Finish or cancel editing first to schedule a message") }
                            } else {
                                showScheduleDialog = true
                            }
                        },
                    )
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Message Canvas
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                        )
                        .padding(vertical = 8.dp),
                ) {
                    itemsIndexed(
                        uiState.messages,
                        key = { _, msg -> msg.localKey?.ifEmpty { null } ?: msg.effectiveId },
                    ) { index, msg ->
                        val dateLabel = remember(msg.createdAt) { msg.effectiveDateHeader }
                        val prevCreatedAt = if (index > 0) uiState.messages[index - 1].createdAt else ""
                        val prevDateLabel = remember(prevCreatedAt) {
                            if (prevCreatedAt.isNotEmpty()) uiState.messages[index - 1].effectiveDateHeader else ""
                        }
                        if (dateLabel.isNotEmpty() && dateLabel != prevDateLabel) {
                            ChatDateDivider(label = dateLabel)
                        }
                        MessageBubble(
                            message = msg,
                            isMine = msg.from == "me",
                            onLongClick = { selectedMessageForOptions = msg },
                            onAiTaskReviewClick = { onConvertTaskClick(msg) },
                            onRetryClick = { viewModel.retryMessage(msg) },
                        )
                    }
                }
            }
        }
    }

    // Long-press Message Context Menu (Matching Web UI Options)
    selectedMessageForOptions?.let { msg ->
        val isDeleted = msg.isDeletedForEveryone || msg.isDeleted
        Dialog(onDismissRequest = { selectedMessageForOptions = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth(0.88f),
            ) {
                Column(modifier = Modifier.padding(vertical = 10.dp)) {
                    // 1. Message info
                    MessageContextMenuItem(
                        icon = Icons.Outlined.Info,
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = "Message info",
                        onClick = {
                            selectedMessageForOptions = null
                            messageForInfo = msg
                        },
                    )

                    if (!isDeleted) {
                        // 2. AI Detect Task
                        MessageContextMenuItem(
                            icon = Icons.Default.AutoAwesome,
                            iconTint = MaterialTheme.colorScheme.primary,
                            label = "AI Detect Task",
                            labelColor = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            onClick = {
                                selectedMessageForOptions = null
                                val wsId = workspaceId ?: conv?.workspaceId ?: ""
                                if (wsId.isNotEmpty()) {
                                    viewModel.detectTaskFromMessage(wsId, conversationId, msg)
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Workspace not loaded yet")
                                    }
                                }
                            },
                        )

                        // 3. Create Task from Message
                        MessageContextMenuItem(
                            icon = Icons.Outlined.CheckBox,
                            iconTint = Color(0xFF10B981),
                            label = "Create Task from Message",
                            onClick = {
                                selectedMessageForOptions = null
                                onConvertTaskClick(msg)
                            },
                        )

                        // 4. Edit (only for sender's own messages)
                        if (msg.from == "me") {
                            MessageContextMenuItem(
                                icon = Icons.Outlined.Edit,
                                iconTint = Color(0xFFF59E0B),
                                label = "Edit",
                                onClick = {
                                    selectedMessageForOptions = null
                                    editingMessage = msg
                                    draftText = msg.effectiveText
                                },
                            )
                        }

                        // 5. Copy
                        MessageContextMenuItem(
                            icon = Icons.Outlined.ContentCopy,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "Copy",
                            onClick = {
                                selectedMessageForOptions = null
                                clipboardManager.setText(AnnotatedString(msg.effectiveText))
                                scope.launch {
                                    snackbarHostState.showSnackbar("Message copied")
                                }
                            },
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )

                    // 6. Delete message
                    MessageContextMenuItem(
                        icon = Icons.Outlined.Delete,
                        iconTint = MaterialTheme.colorScheme.error,
                        label = "Delete message",
                        labelColor = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                        onClick = {
                            selectedMessageForOptions = null
                            messageForDelete = msg
                        },
                    )
                }
            }
        }
    }

    // Message Info Dialog
    messageForInfo?.let { msg ->
        AlertDialog(
            onDismissRequest = { messageForInfo = null },
            title = {
                Text(
                    text = "Message info",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msg.effectiveText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    InfoRow("Sender", if (msg.from == "me") "You" else (msg.sender?.displayName?.ifBlank { "Member" } ?: "Member"))
                    InfoRow("Date", msg.effectiveDateHeader.ifBlank { "Today" })
                    InfoRow("Sent at", msg.effectiveTime)
                    InfoRow("Status", msg.status.replaceFirstChar { it.uppercase() })
                    if (!msg.deliveredAt.isNullOrBlank()) {
                        InfoRow("Delivered", formatIsoTime(msg.deliveredAt))
                    }
                    if (!msg.readAt.isNullOrBlank()) {
                        InfoRow("Read", formatIsoTime(msg.readAt))
                    }
                    if (msg.isEdited) {
                        InfoRow("Edited", msg.editedAt?.let { formatIsoTime(it) } ?: "Yes")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { messageForInfo = null }) {
                    Text("Close")
                }
            },
        )
    }

    // AI Detect Task Dialog
    if (uiState.isDetectingTask || uiState.aiDetectionResult != null || uiState.aiDetectionError != null) {
        val targetMsg = uiState.aiDetectionMessage
        AlertDialog(
            onDismissRequest = { viewModel.clearAiDetection() },
            icon = {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = "AI Task Detection",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                when {
                    uiState.isDetectingTask -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Analyzing message with ActionFlow AI...")
                        }
                    }
                    uiState.aiDetectionError != null -> {
                        Text(
                            text = uiState.aiDetectionError ?: "Detection failed",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    uiState.aiDetectionResult != null -> {
                        val detection = uiState.aiDetectionResult!!
                        if (detection.isTaskCandidate && detection.tasks.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Detected ${detection.tasks.size} actionable task(s):",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                detection.tasks.forEach { extracted ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = extracted.title.ifBlank { targetMsg?.effectiveText ?: "" },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                PriorityBadge(priority = extracted.priority ?: "MEDIUM")
                                                if (!extracted.assigneeName.isNullOrBlank()) {
                                                    Text(
                                                        text = "Assignee: ${extracted.assigneeName}",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            if (!extracted.deadlineText.isNullOrBlank()) {
                                                Text(
                                                    text = "Deadline: ${extracted.deadlineText}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No actionable task was detected in this message. You can still create one manually.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!uiState.isDetectingTask && targetMsg != null) {
                    val detectedTitle = uiState.aiDetectionResult?.tasks?.firstOrNull()?.title
                    Button(
                        onClick = {
                            val msgToCreate = if (!detectedTitle.isNullOrBlank()) {
                                targetMsg.copy(text = detectedTitle)
                            } else targetMsg
                            viewModel.clearAiDetection()
                            onConvertTaskClick(msgToCreate)
                        },
                    ) {
                        Text(
                            if (uiState.aiDetectionResult?.isTaskCandidate == true) "Create Task"
                            else "Create Manually"
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearAiDetection() }) {
                    Text("Close")
                }
            },
        )
    }

    // Delete Confirmation Dialog
    messageForDelete?.let { msg ->
        AlertDialog(
            onDismissRequest = { messageForDelete = null },
            title = { Text("Delete message?", fontWeight = FontWeight.Bold) },
            text = { Text("Choose how you want to delete this message.") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (msg.from == "me" && !msg.isDeletedForEveryone) {
                        TextButton(
                            onClick = {
                                viewModel.deleteMessage(msg.effectiveId, forEveryone = true)
                                messageForDelete = null
                            },
                        ) {
                            Text("Delete for everyone", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(
                        onClick = {
                            viewModel.deleteMessage(msg.effectiveId, forEveryone = false)
                            messageForDelete = null
                        },
                    ) {
                        Text("Delete for me", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { messageForDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Ongoing Tasks Interactive Bottom Sheet (opened from Dynamic Island Capsule)
    if (showOngoingTasksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOngoingTasksSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                        )
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ongoing Tasks (${ongoingTasks.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = {
                            showOngoingTasksSheet = false
                            onOpenAllTasksClick()
                        },
                    ) {
                        Text(
                            text = "View All",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (ongoingTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "All caught up! No ongoing tasks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(ongoingTasks, key = { it.effectiveId }) { task ->
                            TaskCard(
                                task = task,
                                onTaskClick = {
                                    showOngoingTasksSheet = false
                                    onOpenAllTasksClick()
                                },
                                onStatusToggle = { onToggleTaskStatus(task) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Schedule Message Date & Time Picker Dialog
    if (showScheduleDialog) {
        ScheduleMessageDialog(
            initialText = draftText,
            conversationName = conv?.effectiveName ?: "Chat",
            onDismiss = { showScheduleDialog = false },
            onSchedule = { messageText, triggerAtMillis ->
                val item = ScheduledMessageScheduler.scheduleMessage(
                    context = context,
                    conversationId = conversationId,
                    conversationName = conv?.effectiveName ?: "Chat",
                    text = messageText,
                    scheduledAtMillis = triggerAtMillis,
                )
                draftText = ""
                showScheduleDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        "Scheduled for ${ScheduledMessageScheduler.formatShortDateTime(item.scheduledAtMillis)}"
                    )
                }
            },
        )
    }

    // Pending Scheduled Messages Queue Sheet
    if (showScheduledQueueSheet) {
        ScheduledMessagesQueueSheet(
            messages = convScheduledMessages,
            onDismiss = { showScheduledQueueSheet = false },
            onSendNow = { msg ->
                ScheduledMessageScheduler.sendNow(context, msg.id)
                scope.launch { snackbarHostState.showSnackbar("Sending scheduled message now...") }
            },
            onCancel = { msg ->
                ScheduledMessageScheduler.cancelScheduledMessage(context, msg.id)
                scope.launch { snackbarHostState.showSnackbar("Scheduled message cancelled") }
            },
            onScheduleNew = {
                showScheduledQueueSheet = false
                showScheduleDialog = true
            },
        )
    }
}

@Composable
private fun MessageContextMenuItem(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight = FontWeight.Medium,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = fontWeight,
            color = labelColor,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ChatDateDivider(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            tonalElevation = 1.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ScheduleMessageDialog(
    initialText: String,
    conversationName: String,
    onDismiss: () -> Unit,
    onSchedule: (text: String, triggerAtMillis: Long) -> Unit,
) {
    val context = LocalContext.current
    val deviceZone = remember { ZoneId.systemDefault() }
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH) }

    val defaultZdt = remember {
        ZonedDateTime.now(deviceZone).plusMinutes(2).withSecond(0).withNano(0)
    }

    var messageText by remember { mutableStateOf(initialText) }
    var selectedDate by remember { mutableStateOf(defaultZdt.toLocalDate()) }
    var selectedTime by remember { mutableStateOf(defaultZdt.toLocalTime()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val scheduledZdt = remember(selectedDate, selectedTime) {
        ZonedDateTime.of(selectedDate, selectedTime, deviceZone)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ScheduleSend,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Schedule Message", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        text = "To $conversationName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = messageText,
                    onValueChange = {
                        messageText = it
                        validationError = null
                    },
                    label = { Text("Message") },
                    placeholder = { Text("Type message to schedule...") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )

                // Quick Presets
                Text(
                    text = "Quick Schedule",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val now = ZonedDateTime.now(deviceZone).withSecond(0).withNano(0)
                    listOf(
                        "+15 min" to now.plusMinutes(15),
                        "+1 hour" to now.plusHours(1),
                        "Tmrw 9 AM" to ZonedDateTime.of(now.toLocalDate().plusDays(1), LocalTime.of(9, 0), deviceZone),
                    ).forEach { (label, zdt) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .clickable {
                                    selectedDate = zdt.toLocalDate()
                                    selectedTime = zdt.toLocalTime()
                                    validationError = null
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Custom Date & Time Pickers
                Text(
                    text = "Pick Date & Time (IST)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Date Picker Button
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                val dialog = DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
                                        validationError = null
                                    },
                                    selectedDate.year,
                                    selectedDate.monthValue - 1,
                                    selectedDate.dayOfMonth,
                                )
                                dialog.datePicker.minDate = System.currentTimeMillis() - 1000L
                                dialog.show()
                            }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Pick Date",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = selectedDate.format(dateFmt),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    // Time Picker Button
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, hourOfDay, minute ->
                                        selectedTime = LocalTime.of(hourOfDay, minute)
                                        validationError = null
                                    },
                                    selectedTime.hour,
                                    selectedTime.minute,
                                    false,
                                ).show()
                            }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Pick Time",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = selectedTime.format(timeFmt),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = messageText.trim()
                    if (trimmed.isEmpty()) {
                        validationError = "Please enter a message to schedule."
                        return@Button
                    }
                    val targetMillis = scheduledZdt.toInstant().toEpochMilli()
                    if (targetMillis <= System.currentTimeMillis() + 5_000L) {
                        validationError = "Please pick a date and time in the future."
                        return@Button
                    }
                    onSchedule(trimmed, targetMillis)
                },
            ) {
                Text("Schedule", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduledMessagesQueueSheet(
    messages: List<ScheduledMessage>,
    onDismiss: () -> Unit,
    onSendNow: (ScheduledMessage) -> Unit,
    onCancel: (ScheduledMessage) -> Unit,
    onScheduleNew: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ScheduleSend,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scheduled Messages (${messages.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onScheduleNew) {
                    Text("+ New", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No scheduled messages for this chat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(messages, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = ScheduledMessageScheduler.formatFullDateTime(item.scheduledAtMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { onSendNow(item) },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "Send Now",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { onCancel(item) },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = "Cancel Scheduled",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
