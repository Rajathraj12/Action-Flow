package com.actionflow.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
<<<<<<< HEAD
import androidx.compose.runtime.remember
=======
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import java.time.Instant
>>>>>>> bb2bd86 (feat(reminders): Task Reminders chat, deadline notifications, and per-user custom reminders)
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.actionflow.data.models.Message
import com.actionflow.presentation.theme.ActionFlowTheme
import com.actionflow.presentation.theme.BubbleInShape
import com.actionflow.presentation.theme.BubbleOutShape

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: Message,
    isMine: Boolean,
    onLongClick: () -> Unit,
    onAiTaskReviewClick: (() -> Unit)? = null,
    onRetryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isFailed = isMine && message.status.equals("failed", ignoreCase = true)
    val bubbleColor = if (isMine) {
        ActionFlowTheme.customColors.bubbleOut
    } else {
        ActionFlowTheme.customColors.bubbleIn
    }

    val textColor = if (isMine) {
        ActionFlowTheme.customColors.bubbleOutForeground
    } else {
        ActionFlowTheme.customColors.bubbleInForeground
    }

    val bubbleShape = if (isMine) BubbleOutShape else BubbleInShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isFailed && onRetryClick != null) {
            IconButton(
                onClick = onRetryClick,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry sending",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        }

        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            shadowElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = { if (isFailed) onRetryClick?.invoke() },
                    onLongClick = onLongClick,
                ),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                // Sender display name in Group chat for inbound messages
                if (!isMine && message.sender != null) {
                    Text(
                        text = message.sender.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }

                // Message Text with @mention & @all highlighting
                val isDeletedMsg = message.isDeletedForEveryone || message.isDeleted
                val rawText = message.effectiveText
                val mentionAccent = if (isMine) Color(0xFFA7F3D0) else MaterialTheme.colorScheme.primary
                val annotatedText = remember(rawText, isDeletedMsg, mentionAccent) {
                    if (isDeletedMsg || !rawText.contains('@')) {
                        null
                    } else {
                        val regex = Regex("(?<=^|\\s)@[A-Za-z0-9._-]+")
                        buildAnnotatedString {
                            var lastIndex = 0
                            for (match in regex.findAll(rawText)) {
                                if (match.range.first > lastIndex) {
                                    append(rawText.substring(lastIndex, match.range.first))
                                }
                                val token = match.value
                                val isAll = token.equals("@all", ignoreCase = true)
                                withStyle(
                                    SpanStyle(
                                        color = if (isAll) Color(0xFFFBBF24) else mentionAccent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                ) {
                                    append(token)
                                }
                                lastIndex = match.range.last + 1
                            }
                            if (lastIndex < rawText.length) {
                                append(rawText.substring(lastIndex))
                            }
                        }
                    }
                }

                if (annotatedText != null) {
                    Text(
                        text = annotatedText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                    )
                } else {
                    Text(
                        text = rawText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isDeletedMsg) textColor.copy(alpha = 0.6f) else textColor,
                    )
                }

                // Live deadline countdown for Task Reminders messages
                val reminderDue = message.reminder?.dueDate
                if (!reminderDue.isNullOrEmpty() && message.reminder?.kind != "COMPLETED" &&
                    !message.isDeletedForEveryone && !message.isDeleted
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    ReminderCountdownChip(dueDateIso = reminderDue)
                }

                // AI Task Detection Badge (if AI detected action item in message)
                if (message.reminder == null && message.aiTaskDetection?.isTaskCandidate == true && (!message.isDeletedForEveryone) && (!message.isDeleted)) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        modifier = Modifier.padding(vertical = 2.dp),
                        onClick = { onAiTaskReviewClick?.invoke() },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI Action Item",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "AI Action Item Detected • Tap to review",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Footer metadata (Edited badge, Time, Delivery Ticks)
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isFailed) {
                        Text(
                            text = "Failed • Retry",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable { onRetryClick?.invoke() },
                        )
                    } else if (message.isEdited) {
                        Text(
                            text = "edited",
                            fontSize = 10.sp,
                            color = textColor.copy(alpha = 0.6f),
                        )
                    }

                    val formattedTime = remember(message.createdAt, message.time) {
                        message.effectiveTime
                    }
                    Text(
                        text = formattedTime,
                        fontSize = 10.sp,
                        color = textColor.copy(alpha = 0.65f),
                    )

                    if (isMine) {
                        DeliveryTicks(status = message.status)
                    }
                }
            }
        }
    }
}

/** Ticks every second until the deadline, then shows how long the task is overdue. */
@Composable
private fun ReminderCountdownChip(dueDateIso: String) {
    val dueMs = remember(dueDateIso) {
        try { Instant.parse(dueDateIso).toEpochMilli() } catch (_: Exception) { null }
    } ?: return

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(dueMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            if (nowMs >= dueMs) break
            delay(1000)
        }
    }

    val leftMs = dueMs - nowMs
    val overdue = leftMs <= 0
    val total = kotlin.math.abs(leftMs) / 1000
    val d = total / 86400
    val h = (total % 86400) / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val clock = when {
        d > 0 -> "${d}d %02dh %02dm %02ds".format(h, m, s)
        h > 0 -> "${h}h %02dm %02ds".format(m, s)
        else -> "%02dm %02ds".format(m, s)
    }
    val color = when {
        overdue -> MaterialTheme.colorScheme.error
        leftMs < 3_600_000L -> androidx.compose.ui.graphics.Color(0xFFD97706)
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.15f),
    ) {
        Text(
            text = if (overdue) "Overdue by $clock" else "$clock left",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
