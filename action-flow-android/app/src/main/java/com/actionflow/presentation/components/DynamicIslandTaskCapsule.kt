package com.actionflow.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.actionflow.data.models.Task

@Composable
fun DynamicIslandTaskCapsule(
    ongoingCount: Int,
    latestTaskTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ongoingTasks: List<Task> = emptyList(),
    onToggleTaskStatus: ((Task) -> Unit)? = null,
) {
    var isExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val openIsland: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        isExpanded = true
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topInset = if (statusBarHeight > 0.dp) statusBarHeight else 28.dp

    val islandBlack = Color(0xFF000000)
    val islandCardBg = Color(0xFF111827)
    val islandText = Color(0xFFF8FAFC)
    val islandSubtext = Color(0xFF94A3B8)
    val emerald = Color(0xFF34D399)
    val accentColor = MaterialTheme.colorScheme.primary

    val urgentCount = remember(ongoingTasks) {
        ongoingTasks.count { it.priority.equals("URGENT", ignoreCase = true) }
    }
    val overdueCount = remember(ongoingTasks) {
        ongoingTasks.count { it.isOverdue }
    }
    val inProgressCount = remember(ongoingTasks) {
        ongoingTasks.count { it.status.equals("IN_PROGRESS", ignoreCase = true) }
    }

    val statusHintText = when {
        overdueCount > 0 -> "$overdueCount Overdue"
        urgentCount > 0 -> "$urgentCount Urgent"
        inProgressCount > 0 -> "$inProgressCount Active"
        else -> "Ongoing"
    }
    val statusHintColor = when {
        overdueCount > 0 -> Color(0xFFF87171)
        urgentCount > 0 -> Color(0xFFFBBF24)
        else -> emerald
    }

    AnimatedVisibility(
        visible = ongoingCount > 0,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier.zIndex(100f),
    ) {
        // Slim pure-black Dynamic Island pill centered directly behind the camera cutout,
        // with a generous invisible touch zone extending below the status bar so taps always register
        val pillHeight = 30.dp
        val pillTopOffset = ((topInset - pillHeight) / 2f).coerceAtLeast(6.dp)
        val pillShape = RoundedCornerShape(50.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = pillTopOffset),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Generous invisible touch target extending below the status bar for reliable taps
            Box(
                modifier = Modifier
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { openIsland() })
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = openIsland,
                    )
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Surface(
                    onClick = openIsland,
                    shape = pillShape,
                    color = islandBlack,
                    shadowElevation = 4.dp,
                    modifier = Modifier.height(pillHeight),
                ) {
                    Row(
                        modifier = Modifier
                            .height(pillHeight)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        // Left wing (left of camera cutout): Lightning + count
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
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$ongoingCount",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = islandText,
                            maxLines = 1,
                        )

                        // Center black bridge seamlessly behind the physical camera lens
                        Spacer(modifier = Modifier.width(44.dp))

                        // Right wing (right of camera cutout): Urgency dot + short status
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
                }
            }
        }
    }

    // Expanded Full-Info Dynamic Island Dialog (guaranteed above all content & supports Back button)
    if (isExpanded) {
        Dialog(
            onDismissRequest = { isExpanded = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = islandBlack,
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(26.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        // Header Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FlashOn,
                                    contentDescription = "Ongoing Tasks",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ONGOING TASKS ($ongoingCount)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = emerald,
                                    letterSpacing = 0.6.sp,
                                )
                                Text(
                                    text = latestTaskTitle.ifBlank { "Live workspace action items" },
                                    fontSize = 11.sp,
                                    color = islandSubtext,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { isExpanded = false },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = islandSubtext,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Summary Stat Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IslandStatPill(
                                label = "In Progress",
                                count = inProgressCount,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.weight(1f),
                            )
                            IslandStatPill(
                                label = "Urgent",
                                count = urgentCount,
                                color = Color(0xFFFBBF24),
                                modifier = Modifier.weight(1f),
                            )
                            IslandStatPill(
                                label = "Overdue",
                                count = overdueCount,
                                color = Color(0xFFF87171),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Scrollable Full Task Info List
                        if (ongoingTasks.isEmpty()) {
                            Text(
                                text = "All caught up! No ongoing tasks.",
                                fontSize = 12.sp,
                                color = islandSubtext,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp),
                            ) {
                                items(ongoingTasks, key = { it.effectiveId }) { task ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(islandCardBg)
                                            .border(
                                                width = 1.dp,
                                                color = if (task.isOverdue) Color(0xFFF87171).copy(alpha = 0.45f)
                                                else Color.White.copy(alpha = 0.08f),
                                                shape = RoundedCornerShape(14.dp),
                                            )
                                            .padding(12.dp),
                                    ) {
                                        // Title + Priority Badge
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = task.title,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = islandText,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            PriorityBadge(priority = task.priority)
                                        }

                                        // Full Description
                                        if (task.description.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = task.description,
                                                fontSize = 11.sp,
                                                color = islandSubtext,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        // Source Chat Snippet (if extracted from a message)
                                        if (!task.sourceSnippet.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = "“${task.sourceSnippet}”",
                                                fontSize = 10.sp,
                                                color = Color(0xFF6EE7B7).copy(alpha = 0.85f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        // Metadata Row: Status, Assignee, Due Date
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (task.status.equals("IN_PROGRESS", ignoreCase = true)) {
                                                    Color(0xFF0284C7).copy(alpha = 0.25f)
                                                } else {
                                                    Color.White.copy(alpha = 0.1f)
                                                },
                                            ) {
                                                Text(
                                                    text = task.status.replace("_", " "),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (task.status.equals("IN_PROGRESS", ignoreCase = true)) {
                                                        Color(0xFF38BDF8)
                                                    } else islandText,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = "Assignee",
                                                    tint = islandSubtext,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = task.effectiveAssigneeName,
                                                    fontSize = 10.sp,
                                                    color = islandText,
                                                    maxLines = 1,
                                                )
                                            }

                                            if (!task.dueDate.isNullOrBlank()) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Default.CalendarToday,
                                                        contentDescription = "Due Date",
                                                        tint = if (task.isOverdue) Color(0xFFF87171) else islandSubtext,
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = task.dueDate.split("T").firstOrNull() ?: task.dueDate,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (task.isOverdue) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (task.isOverdue) Color(0xFFF87171) else islandSubtext,
                                                    )
                                                }
                                            }
                                        }

                                        // Creator + Mark Done Action
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            val creatorName = task.createdBy?.displayName ?: task.creator?.displayName
                                            Text(
                                                text = if (!creatorName.isNullOrBlank()) "Created by $creatorName" else "",
                                                fontSize = 10.sp,
                                                color = islandSubtext,
                                            )
                                            Surface(
                                                onClick = { onToggleTaskStatus?.invoke(task) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = emerald.copy(alpha = 0.2f),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CheckCircleOutline,
                                                        contentDescription = "Mark Done",
                                                        tint = emerald,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "Mark Done",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = emerald,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Footer Action Button
                        Button(
                            onClick = {
                                isExpanded = false
                                onClick()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                        ) {
                            Text(
                                text = "Open Full Tasks Panel",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandStatPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(vertical = 6.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = count.toString(),
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color,
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color(0xFFCBD5E1),
            maxLines = 1,
        )
    }
}
