package com.actionflow.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.models.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DynamicIslandController {
    private val _isExpanded = MutableStateFlow(false)
    val isExpanded = _isExpanded.asStateFlow()

    var hasActiveTasks: Boolean = false

    fun open() {
        if (hasActiveTasks) {
            _isExpanded.value = true
        }
    }

    fun close() {
        _isExpanded.value = false
    }
}

private val SHORT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
private val IST_ZONE_ID: ZoneId = ZoneId.of("Asia/Kolkata")

private fun formatShortDueDate(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return try {
        Instant.parse(raw).atZone(IST_ZONE_ID).format(SHORT_DATE_FMT)
    } catch (_: Exception) {
        raw.split("T").firstOrNull() ?: raw
    }
}

@Composable
fun DynamicIslandTaskCapsule(
    ongoingCount: Int,
    latestTaskTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    workspaceName: String = "Soul Business Solutions",
    ongoingTasks: List<Task> = emptyList(),
    onToggleTaskStatus: ((Task) -> Unit)? = null,
) {
    val isExpanded by DynamicIslandController.isExpanded.collectAsState()
    DynamicIslandController.hasActiveTasks = ongoingCount > 0

    // Android Back button smoothly morphs the expanded island back to the compact pill
    BackHandler(enabled = isExpanded) {
        DynamicIslandController.close()
    }

    val haptic = LocalHapticFeedback.current
    val openIsland: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        DynamicIslandController.open()
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topInset = if (statusBarHeight > 0.dp) statusBarHeight else 28.dp
    val pillHeight = 30.dp
    val pillTopOffset = topInset + 4.dp

    // Single coordinated transition for seamless 60/120fps Dynamic Island morphing
    val islandTransition = updateTransition(targetState = isExpanded, label = "islandTransition")
    val cornerRadius by islandTransition.animateDp(
        transitionSpec = { tween(durationMillis = 260, easing = FastOutSlowInEasing) },
        label = "islandCornerRadius",
    ) { expanded ->
        if (expanded) 30.dp else 18.dp
    }
    val safeCornerRadius = cornerRadius.coerceAtLeast(0.dp)
    val safeTopOffset = pillTopOffset.coerceAtLeast(0.dp)

    val islandBlack = Color(0xFF000000)
    val cardBg = Color(0xFF111827)
    val tabTrackBg = Color(0xFF111827)
    val textPrimary = Color(0xFFF8FAFC)
    val textSecondary = Color(0xFF94A3B8)
    val emerald = Color(0xFF10B981)
    val emeraldBright = Color(0xFF34D399)
    val accentColor = MaterialTheme.colorScheme.primary

    val meId = NetworkClient.currentUserId
    val inProgressTasks = remember(ongoingTasks) {
        ongoingTasks.filter { it.status.equals("IN_PROGRESS", ignoreCase = true) }
    }
    val assignedTasks = remember(ongoingTasks, meId) {
        if (meId.isNullOrEmpty()) emptyList()
        else ongoingTasks.filter { it.assignee?.uid == meId || it.assigneeId == meId }
    }
    val urgentCount = remember(ongoingTasks) {
        ongoingTasks.count { it.priority.equals("URGENT", ignoreCase = true) }
    }
    val overdueCount = remember(ongoingTasks) {
        ongoingTasks.count { it.isOverdue }
    }

    val statusHintText = when {
        overdueCount > 0 -> "$overdueCount Overdue"
        urgentCount > 0 -> "$urgentCount Urgent"
        inProgressTasks.isNotEmpty() -> "${inProgressTasks.size} Active"
        else -> "Open"
    }
    val statusHintColor = when {
        overdueCount > 0 -> Color(0xFFF87171)
        urgentCount > 0 -> Color(0xFFFBBF24)
        else -> emeraldBright
    }

    var activeTab by remember {
        mutableStateOf(if (inProgressTasks.isNotEmpty()) "ONGOING" else "ALL_OPEN")
    }

    AnimatedVisibility(
        visible = ongoingCount > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.zIndex(100f),
    ) {
        Box(
            modifier = if (isExpanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // GPU-composited dark scrim behind the expanded Dynamic Island (tap anywhere outside to collapse)
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { DynamicIslandController.close() },
                )
            }

            // Single Morphing Pure-Black Dynamic Island Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = safeTopOffset, start = 10.dp, end = 10.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                val islandShape = RoundedCornerShape(safeCornerRadius)

                Surface(
                    shape = islandShape,
                    color = islandBlack,
                    shadowElevation = if (isExpanded) 12.dp else 4.dp,
                    modifier = Modifier
                        .clip(islandShape)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = if (isExpanded) 0.12f else 0.08f),
                            shape = islandShape,
                        )
                        .then(
                            if (!isExpanded) Modifier.clickable { openIsland() }
                            else Modifier
                        ),
                ) {
                    islandTransition.AnimatedContent(
                        transitionSpec = {
                            (fadeIn(tween(180, delayMillis = 40, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(90, easing = FastOutSlowInEasing)))
                                .using(
                                    SizeTransform(clip = true) { _, _ ->
                                        spring(
                                            dampingRatio = 0.86f,
                                            stiffness = Spring.StiffnessMedium,
                                        )
                                    }
                                )
                        },
                        contentAlignment = Alignment.TopCenter,
                    ) { expanded ->
                            if (!expanded) {
                                // Compact Pill State — positioned cleanly right below the status bar & camera notch
                                Row(
                                    modifier = Modifier
                                        .height(pillHeight)
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(19.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FlashOn,
                                            contentDescription = "Ongoing Tasks",
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$ongoingCount Ongoing",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = textPrimary,
                                        maxLines = 1,
                                    )

                                    Text(
                                        text = " • ",
                                        fontSize = 11.sp,
                                        color = textSecondary,
                                    )

                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(statusHintColor),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = statusHintText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusHintColor,
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                // Expanded Dynamic Island State — Live Workspace Tasks
                                val displayedTasks = when (activeTab) {
                                    "ONGOING" -> inProgressTasks
                                    "ASSIGNED" -> assignedTasks
                                    else -> ongoingTasks
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                ) {
                                    // Header
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(emerald),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Layers,
                                                contentDescription = "Workspace Tasks",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "Live Workspace Tasks",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = textPrimary,
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(emeraldBright),
                                                )
                                            }
                                            Text(
                                                text = workspaceName.ifBlank { "Soul Business Solutions" },
                                                fontSize = 12.sp,
                                                color = textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.10f))
                                                .clickable {
                                                    DynamicIslandController.close()
                                                    onClick()
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "New Task",
                                                tint = textPrimary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.10f))
                                                .clickable { DynamicIslandController.close() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Close",
                                                tint = textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                    // Segmented Tabs: Ongoing | All Open | Assigned
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(tabTrackBg)
                                            .border(
                                                width = 1.dp,
                                                color = Color.White.copy(alpha = 0.06f),
                                                shape = RoundedCornerShape(24.dp),
                                            )
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        listOf(
                                            "ONGOING" to "Ongoing (${inProgressTasks.size})",
                                            "ALL_OPEN" to "All Open (${ongoingTasks.size})",
                                            "ASSIGNED" to "Assigned (${assignedTasks.size})",
                                        ).forEach { (key, label) ->
                                            val selected = activeTab == key
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(20.dp))
                                                    .background(
                                                        if (selected) Color(0xFF064E3B) else Color.Transparent
                                                    )
                                                    .then(
                                                        if (selected) Modifier.border(
                                                            width = 1.dp,
                                                            color = emerald.copy(alpha = 0.65f),
                                                            shape = RoundedCornerShape(20.dp),
                                                        ) else Modifier
                                                    )
                                                    .clickable { activeTab = key }
                                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) emeraldBright else textSecondary,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }

                                    // Scrollable Live Task Cards
                                    if (displayedTasks.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 24.dp, horizontal = 16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "No tasks in this view.",
                                                fontSize = 13.sp,
                                                color = textSecondary,
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 320.dp)
                                                .padding(horizontal = 14.dp),
                                        ) {
                                            itemsIndexed(
                                                displayedTasks,
                                                key = { index, task -> task.effectiveId.ifBlank { "task_$index" } },
                                            ) { _, task ->
                                                LiveIslandTaskCard(
                                                    task = task,
                                                    cardBg = cardBg,
                                                    textPrimary = textPrimary,
                                                    textSecondary = textSecondary,
                                                    emerald = emerald,
                                                    emeraldBright = emeraldBright,
                                                    onToggleComplete = { onToggleTaskStatus?.invoke(task) },
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                    // Footer: Open Full Task Board ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                DynamicIslandController.close()
                                                onClick()
                                            }
                                            .padding(horizontal = 18.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Open Full Task Board",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = emeraldBright,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Open Full Task Board",
                                            tint = emeraldBright,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun LiveIslandTaskCard(
    task: Task,
    cardBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    emeraldBright: Color,
    onToggleComplete: () -> Unit,
) {
    val isUrgent = task.priority.equals("URGENT", ignoreCase = true)
    val isHigh = task.priority.equals("HIGH", ignoreCase = true)
    val priorityBg = when {
        isUrgent -> Color(0xFF451A1F)
        isHigh -> Color(0xFF422006)
        else -> Color(0xFF1E293B)
    }
    val priorityBorder = when {
        isUrgent -> Color(0xFFEF4444).copy(alpha = 0.45f)
        isHigh -> Color(0xFFF59E0B).copy(alpha = 0.45f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val priorityText = when {
        isUrgent -> Color(0xFFF87171)
        isHigh -> Color(0xFFFBBF24)
        else -> textSecondary
    }
    val priorityLabel = if (isUrgent) "🔥 URGENT" else task.priority.uppercase()

    val isInProgress = task.status.equals("IN_PROGRESS", ignoreCase = true)
    val statusBg = if (isInProgress) Color(0xFF064E3B) else Color(0xFF1E293B)
    val statusBorder = if (isInProgress) emerald.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f)
    val statusTextColor = if (isInProgress) emeraldBright else textSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(priorityBg)
                        .border(1.dp, priorityBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = priorityLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = priorityText,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusBg)
                        .border(1.dp, statusBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "● ${task.status.replace("_", " ")}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusTextColor,
                    )
                }

                if (task.isOverdue) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF451A1F))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "Overdue",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF87171),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = task.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF064E3B)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = task.effectiveAssigneeInitials,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = emeraldBright,
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = task.effectiveAssigneeName,
                        fontSize = 12.sp,
                        color = textSecondary,
                        maxLines = 1,
                    )
                }

                val shortDate = remember(task.dueDate) { formatShortDueDate(task.dueDate) }
                if (shortDate.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Due date",
                            tint = textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = shortDate,
                            fontSize = 12.sp,
                            color = textSecondary,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .clickable { onToggleComplete() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Complete Task",
                tint = textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
