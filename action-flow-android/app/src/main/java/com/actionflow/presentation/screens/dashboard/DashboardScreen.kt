package com.actionflow.presentation.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.actionflow.data.models.AiSuggestion
import com.actionflow.data.models.AssigneeWorkloadItem
import com.actionflow.data.models.Task
import com.actionflow.data.models.WorkspaceMember
import com.actionflow.presentation.components.TaskCard
import com.actionflow.presentation.viewmodels.DashboardViewModel
import kotlin.math.roundToInt

// ActionFlow Web Manager Dashboard Dark Palette
private val DashBg = Color(0xFF0B1117)
private val DashCardBg = Color(0xFF121A24)
private val DashInnerBg = Color(0xFF0E151E)
private val DashBorder = Color(0xFFFFFFFF).copy(alpha = 0.08f)
private val DashInnerBorder = Color(0xFFFFFFFF).copy(alpha = 0.06f)
private val DashTextPrimary = Color(0xFFF8FAFC)
private val DashTextSecondary = Color(0xFF94A3B8)
private val DashTextMuted = Color(0xFF64748B)

private val Emerald = Color(0xFF10B981)
private val EmeraldBright = Color(0xFF34D399)
private val Amber = Color(0xFFF59E0B)
private val OrangeBtn = Color(0xFFEA8A0C)
private val Rose = Color(0xFFF43F5E)
private val SkyBlue = Color(0xFF38BDF8)
private val Indigo = Color(0xFF6366F1)
private val Purple = Color(0xFFA855F7)
private val PurpleBright = Color(0xFFC084FC)
private val SlateBar = Color(0xFF94A3B8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    workspaceId: String,
    workspaceName: String = "Soul Business Solutions",
    workspaceMembers: List<WorkspaceMember> = emptyList(),
    tasks: List<Task> = emptyList(),
    onToggleTaskStatus: (Task) -> Unit = {},
    onNavigateToTasksTab: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedKpiFilter by remember { mutableStateOf<String?>(null) }
    var editingSuggestion by remember { mutableStateOf<AiSuggestion?>(null) }

    LaunchedEffect(workspaceId) {
        viewModel.loadDashboard(workspaceId)
    }

    // Live metrics computed from tasks + backend summary fallback
    val totalCount = if (tasks.isNotEmpty()) tasks.size else uiState.summary.effectiveTotal
    val completedCount = if (tasks.isNotEmpty()) tasks.count { it.isDone } else uiState.summary.effectiveCompleted
    val activeCount = if (tasks.isNotEmpty()) tasks.count { !it.isDone } else uiState.summary.effectiveInProgress
    val overdueCount = if (tasks.isNotEmpty()) tasks.count { !it.isDone && it.isOverdue } else uiState.summary.effectiveOverdue

    val activePct = if (totalCount > 0) ((activeCount * 100.0) / totalCount).roundToInt() else 0
    val completedPct = if (totalCount > 0) ((completedCount * 100.0) / totalCount).roundToInt() else 0
    val overduePct = if (totalCount > 0) ((overdueCount * 100.0) / totalCount).roundToInt() else 0

    // Status breakdown
    val todoCount = tasks.count { it.status.equals("TODO", ignoreCase = true) || it.status.equals("PENDING", ignoreCase = true) }
    val inProgressCount = tasks.count { it.status.equals("IN_PROGRESS", ignoreCase = true) }
    val inReviewCount = tasks.count { it.status.equals("IN_REVIEW", ignoreCase = true) || it.status.equals("REVIEW", ignoreCase = true) }
    val doneCount = if (tasks.isNotEmpty()) completedCount else uiState.summary.effectiveCompleted

    // Priority breakdown
    val urgentCount = tasks.count { it.priority.equals("URGENT", ignoreCase = true) }
    val highCount = tasks.count { it.priority.equals("HIGH", ignoreCase = true) }
    val mediumCount = tasks.count { it.priority.equals("MEDIUM", ignoreCase = true) }
    val lowCount = tasks.count { it.priority.equals("LOW", ignoreCase = true) }

    val wsLabel = workspaceName.ifBlank { "Soul Business Solutions" }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(DashBg),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Manager Dashboard Header (mirrors web top bar)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Emerald.copy(alpha = 0.14f))
                                .border(1.dp, Emerald.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = EmeraldBright,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Manager Dashboard",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DashTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Emerald.copy(alpha = 0.15f))
                                        .border(1.dp, Emerald.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Live Real-Time",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EmeraldBright
                                    )
                                }
                            }
                            Text(
                                text = "$wsLabel • Live Task Intelligence & Team Workload Analytics",
                                fontSize = 11.sp,
                                color = DashTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Sync Now & Live Analytics Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(DashCardBg)
                            .border(1.dp, DashBorder, RoundedCornerShape(10.dp))
                            .clickable { viewModel.loadDashboard(workspaceId) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = EmeraldBright
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Sync Now",
                                tint = DashTextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sync Now",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DashTextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Emerald.copy(alpha = 0.14f))
                            .border(1.dp, Emerald.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isLiveConnected) EmeraldBright else Amber)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isLiveConnected) "Live Analytics" else "Connecting...",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (uiState.isLiveConnected) EmeraldBright else Amber
                        )
                    }
                }
            }
        }

        // 2. 4-Card KPI Grid (2x2 matching Screenshot 1)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WebStyleKpiCard(
                        label = "ACTIVE TASKS",
                        value = activeCount.toString(),
                        subtitle = "In progress, to-do or review",
                        footerLeft = "↗ $activePct% of total",
                        footerLeftColor = EmeraldBright,
                        footerRight = "$activePct%",
                        progress = activePct / 100f,
                        progressColor = Emerald,
                        icon = Icons.Default.GridView,
                        iconTint = EmeraldBright,
                        iconBg = Emerald.copy(alpha = 0.14f),
                        topAccentColors = null,
                        borderColor = DashBorder,
                        onClick = { selectedKpiFilter = "ACTIVE" },
                        modifier = Modifier.weight(1f)
                    )
                    WebStyleKpiCard(
                        label = "TASKS COMPLETED",
                        value = completedCount.toString(),
                        subtitle = "Delivered successfully",
                        footerLeft = "↗ $completedPct% completion",
                        footerLeftColor = EmeraldBright,
                        footerRight = "$completedPct%",
                        progress = completedPct / 100f,
                        progressColor = EmeraldBright,
                        icon = Icons.Default.CheckCircleOutline,
                        iconTint = EmeraldBright,
                        iconBg = Emerald.copy(alpha = 0.16f),
                        topAccentColors = listOf(Emerald, Color(0xFF059669)),
                        borderColor = Emerald.copy(alpha = 0.45f),
                        onClick = { selectedKpiFilter = "COMPLETED" },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WebStyleKpiCard(
                        label = "OVERDUE TASKS",
                        value = overdueCount.toString(),
                        subtitle = "Past delivery deadline",
                        footerLeft = if (overdueCount > 0) "⚠ Requires attention" else "✓ On schedule",
                        footerLeftColor = if (overdueCount > 0) Rose else EmeraldBright,
                        footerRight = "$overduePct%",
                        progress = overduePct / 100f,
                        progressColor = Rose,
                        icon = Icons.Default.WarningAmber,
                        iconTint = Rose,
                        iconBg = Rose.copy(alpha = 0.15f),
                        topAccentColors = listOf(Rose, Color(0xFFE11D48)),
                        borderColor = Rose.copy(alpha = 0.50f),
                        onClick = { selectedKpiFilter = "OVERDUE" },
                        modifier = Modifier.weight(1f)
                    )
                    WebStyleKpiCard(
                        label = "TOTAL TASKS",
                        value = totalCount.toString(),
                        subtitle = "All tracked workspace deliverables",
                        footerLeft = "↗ $wsLabel scope",
                        footerLeftColor = EmeraldBright,
                        footerRight = null,
                        progress = null,
                        progressColor = Indigo,
                        icon = Icons.Default.Layers,
                        iconTint = Color(0xFF818CF8),
                        iconBg = Indigo.copy(alpha = 0.16f),
                        topAccentColors = listOf(SkyBlue, Indigo, Purple),
                        borderColor = DashBorder,
                        onClick = { selectedKpiFilter = "ALL" },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Tasks Grouped by Status (Screenshot 1 bottom-left)
        item {
            TasksGroupedByStatusCard(
                total = totalCount,
                todoCount = todoCount,
                inProgressCount = inProgressCount,
                inReviewCount = inReviewCount,
                doneCount = doneCount
            )
        }

        // 4. Tasks Grouped by Priority (Screenshot 1 bottom-right)
        item {
            TasksGroupedByPriorityCard(
                total = totalCount,
                urgentCount = urgentCount,
                highCount = highCount,
                mediumCount = mediumCount,
                lowCount = lowCount
            )
        }

        // 5. Team Workload & Capacity (Screenshot 3)
        item {
            TeamWorkloadCapacitySection(
                workload = uiState.summary.assigneeWorkload,
                onOpenKanban = { onNavigateToTasksTab("ALL") }
            )
        }

        // 6. ActionFlow AI Extractions Header (Screenshot 2)
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Purple.copy(alpha = 0.16f))
                                .border(1.dp, Purple.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = PurpleBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ActionFlow AI Extractions",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = DashTextPrimary
                            )
                            Text(
                                text = "Tasks automatically detected from recent conversation context.",
                                fontSize = 11.sp,
                                color = DashTextSecondary
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Purple.copy(alpha = 0.15f))
                        .border(1.dp, Purple.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "● MANAGER Access • ${uiState.aiSuggestions.size} pending review",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PurpleBright
                    )
                }
            }
        }

        // AI Extraction Cards (Screenshot 2)
        if (uiState.aiSuggestions.isEmpty() && !uiState.isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DashCardBg)
                        .border(1.dp, DashBorder, RoundedCornerShape(16.dp))
                        .padding(18.dp)
                ) {
                    Text(
                        text = "No pending AI extractions right now. Action items detected in workspace chats will appear here automatically.",
                        fontSize = 13.sp,
                        color = DashTextSecondary
                    )
                }
            }
        } else {
            items(uiState.aiSuggestions, key = { it.id }) { suggestion ->
                WebStyleAiExtractionCard(
                    suggestion = suggestion,
                    onApprove = { viewModel.approveSuggestion(suggestion, workspaceId) },
                    onAssignAndApprove = { editingSuggestion = suggestion },
                    onEdit = { editingSuggestion = suggestion },
                    onReject = { viewModel.rejectSuggestion(suggestion.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    // Edit / Assign & Approve Extraction Dialog
    editingSuggestion?.let { suggestion ->
        EditApproveExtractionDialog(
            suggestion = suggestion,
            workspaceMembers = workspaceMembers,
            onDismiss = { editingSuggestion = null },
            onConfirm = { newTitle, newPriority, newAssigneeId ->
                viewModel.approveSuggestion(
                    suggestion = suggestion,
                    workspaceId = workspaceId,
                    overrideTitle = newTitle,
                    overridePriority = newPriority,
                    overrideAssigneeId = newAssigneeId
                )
                editingSuggestion = null
            }
        )
    }

    // Filtered Tasks Modal Bottom Sheet when any KPI card is tapped
    selectedKpiFilter?.let { filterKey ->
        val (sheetTitle, targetTab, filteredTasks) = when (filterKey) {
            "ACTIVE" -> Triple("Active Tasks", "ALL", tasks.filter { !it.isDone })
            "COMPLETED" -> Triple("Completed Tasks", "COMPLETED", tasks.filter { it.isDone })
            "OVERDUE" -> Triple("Overdue Tasks", "OVERDUE", tasks.filter { !it.isDone && it.isOverdue })
            else -> Triple("All Workspace Tasks", "ALL", tasks)
        }

        ModalBottomSheet(
            onDismissRequest = { selectedKpiFilter = null },
            containerColor = DashCardBg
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
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$sheetTitle (${filteredTasks.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashTextPrimary
                    )
                    TextButton(
                        onClick = {
                            selectedKpiFilter = null
                            onNavigateToTasksTab(targetTab)
                        }
                    ) {
                        Text(
                            text = "Open in Tasks",
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldBright
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (filteredTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No tasks in this category.",
                            fontSize = 13.sp,
                            color = DashTextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                    ) {
                        items(filteredTasks, key = { it.effectiveId }) { task ->
                            TaskCard(
                                task = task,
                                onTaskClick = {
                                    selectedKpiFilter = null
                                    onNavigateToTasksTab(targetTab)
                                },
                                onStatusToggle = {
                                    onToggleTaskStatus(task)
                                    viewModel.loadDashboard(workspaceId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebStyleKpiCard(
    label: String,
    value: String,
    subtitle: String,
    footerLeft: String,
    footerLeftColor: Color,
    footerRight: String?,
    progress: Float?,
    progressColor: Color,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    topAccentColors: List<Color>?,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(DashCardBg)
            .border(1.dp, borderColor, shape)
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top glowing accent strip (like Tasks Completed / Overdue / Total in web UI)
            if (topAccentColors != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Brush.horizontalGradient(topAccentColors))
                )
            } else {
                Spacer(modifier = Modifier.height(3.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashTextSecondary,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 4.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(iconBg)
                            .border(1.dp, iconTint.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = value,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DashTextPrimary
                )

                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = DashTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = footerLeft,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = footerLeftColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (footerRight != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = footerRight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = DashTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(progressColor)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun TasksGroupedByStatusCard(
    total: Int,
    todoCount: Int,
    inProgressCount: Int,
    inReviewCount: Int,
    doneCount: Int
) {
    val safeTotal = total.coerceAtLeast(1)
    val segments = listOf(
        todoCount to SlateBar,
        inProgressCount to Amber,
        inReviewCount to Purple,
        doneCount to Emerald
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DashCardBg)
            .border(1.dp, DashBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Emerald.copy(alpha = 0.14f))
                        .border(1.dp, Emerald.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Tasks Grouped by Status",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashTextPrimary
                    )
                    Text(
                        text = "Live lifecycle workflow distribution",
                        fontSize = 11.sp,
                        color = DashTextSecondary
                    )
                }
            }
            Text(
                text = "$total total",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = DashTextPrimary
            )
        }

        // Segmented Pipeline Flow Bar
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            SegmentedSpectrumBar(segments = segments, total = safeTotal)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Pipeline Flow", fontSize = 10.sp, color = DashTextMuted)
                Text("100% Scope", fontSize = 10.sp, color = DashTextMuted)
            }
        }

        DistributionRow(label = "To Do", count = todoCount, total = total, accent = SlateBar)
        DistributionRow(label = "In Progress", count = inProgressCount, total = total, accent = Amber)
        DistributionRow(label = "In Review", count = inReviewCount, total = total, accent = Purple)
        DistributionRow(label = "Done", count = doneCount, total = total, accent = Emerald)
    }
}

@Composable
private fun TasksGroupedByPriorityCard(
    total: Int,
    urgentCount: Int,
    highCount: Int,
    mediumCount: Int,
    lowCount: Int
) {
    val safeTotal = total.coerceAtLeast(1)
    val segments = listOf(
        urgentCount to Rose,
        highCount to Amber,
        mediumCount to SkyBlue,
        lowCount to SlateBar
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DashCardBg)
            .border(1.dp, DashBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Amber.copy(alpha = 0.14f))
                        .border(1.dp, Amber.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = Amber,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Tasks Grouped by Priority",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashTextPrimary
                    )
                    Text(
                        text = "Urgency & critical path tracking",
                        fontSize = 11.sp,
                        color = DashTextSecondary
                    )
                }
            }
            Text(
                text = "$total total",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = DashTextPrimary
            )
        }

        // Segmented Priority Spectrum Bar
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            SegmentedSpectrumBar(segments = segments, total = safeTotal)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Urgent to Low Risk", fontSize = 10.sp, color = DashTextMuted)
                Text("Priority Spectrum", fontSize = 10.sp, color = DashTextMuted)
            }
        }

        DistributionRow(
            label = "Urgent",
            count = urgentCount,
            total = total,
            accent = Rose,
            badgeText = "🔥 High Risk"
        )
        DistributionRow(label = "High", count = highCount, total = total, accent = Amber)
        DistributionRow(label = "Medium", count = mediumCount, total = total, accent = SkyBlue)
        DistributionRow(label = "Low", count = lowCount, total = total, accent = SlateBar)
    }
}

@Composable
private fun SegmentedSpectrumBar(
    segments: List<Pair<Int, Color>>,
    total: Int
) {
    val nonZero = segments.filter { it.first > 0 }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.08f)),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (nonZero.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize())
        } else {
            nonZero.forEach { (count, color) ->
                val weight = (count.toFloat() / total.toFloat()).coerceAtLeast(0.02f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(color)
                )
            }
        }
    }
}

@Composable
private fun DistributionRow(
    label: String,
    count: Int,
    total: Int,
    accent: Color,
    badgeText: String? = null
) {
    val pct = if (total > 0) ((count * 100.0) / total).roundToInt() else 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DashInnerBg)
            .border(1.dp, DashInnerBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DashTextPrimary
                )
                if (badgeText != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Rose.copy(alpha = 0.18f))
                            .border(1.dp, Rose.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDA4AF)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = count.toString(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = DashTextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$pct%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color.White.copy(alpha = 0.07f))
        ) {
            if (pct > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((pct / 100f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp))
                        .background(accent)
                )
            }
        }
    }
}

@Composable
private fun TeamWorkloadCapacitySection(
    workload: List<AssigneeWorkloadItem>,
    onOpenKanban: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Section Header (mirrors Screenshot 3)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Emerald.copy(alpha = 0.14f))
                        .border(1.dp, Emerald.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Team Workload & Capacity",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = DashTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DashCardBg)
                                .border(1.dp, DashBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${workload.size} Members Tracked",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DashTextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.clickable { onOpenKanban() },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Open Kanban Board",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldBright
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Default.NorthEast,
                                contentDescription = "Open Kanban Board",
                                tint = EmeraldBright,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (workload.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DashCardBg)
                    .border(1.dp, DashBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Team workload analytics will appear once tasks are assigned to workspace members.",
                    fontSize = 12.sp,
                    color = DashTextSecondary
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                workload.forEach { memberItem ->
                    WorkloadMemberCard(item = memberItem)
                }
            }
        }
    }
}

@Composable
private fun WorkloadMemberCard(item: AssigneeWorkloadItem) {
    val name = item.assignee?.displayName?.ifBlank { "Member" } ?: "Member"
    val role = item.assignee?.role?.ifBlank { "Workspace Member" } ?: "Workspace Member"
    val initial = name.firstOrNull()?.uppercase() ?: "M"
    val isHighDemand = item.activeTasks >= 3
    val totalMemberTasks = item.activeTasks + item.completedTasks
    val deliveryRate = if (totalMemberTasks > 0) {
        ((item.completedTasks * 100.0) / totalMemberTasks).roundToInt()
    } else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DashCardBg)
            .border(1.dp, DashBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top row: Avatar + Name + Optimal Load / High Demand Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Emerald.copy(alpha = 0.18f))
                            .border(1.dp, Emerald.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initial,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldBright
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isHighDemand) Amber else SkyBlue)
                            .border(1.5.dp, DashCardBg, CircleShape)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashTextPrimary
                    )
                    Text(
                        text = role,
                        fontSize = 11.sp,
                        color = DashTextSecondary
                    )
                }
            }

            val pillColor = if (isHighDemand) Amber else SkyBlue
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(pillColor.copy(alpha = 0.14f))
                    .border(1.dp, pillColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isHighDemand) "● High Demand" else "● Optimal Load",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pillColor
                )
            }
        }

        // Middle row: Active Tasks & Completed stat tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DashInnerBg)
                    .border(1.dp, DashInnerBorder, RoundedCornerShape(12.dp))
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "ACTIVE TASKS",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = DashTextMuted,
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.activeTasks.toString(),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldBright
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DashInnerBg)
                    .border(1.dp, DashInnerBorder, RoundedCornerShape(12.dp))
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "COMPLETED",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = DashTextMuted,
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.completedTasks.toString(),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldBright
                )
            }
        }

        // Bottom row: Delivery Rate + Emerald Progress Bar
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "Delivery Rate", fontSize = 11.sp, color = DashTextSecondary)
                Text(
                    text = "$deliveryRate%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = DashTextPrimary
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                if (deliveryRate > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((deliveryRate / 100f).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(EmeraldBright)
                    )
                }
            }
        }
    }
}

@Composable
private fun WebStyleAiExtractionCard(
    suggestion: AiSuggestion,
    onApprove: () -> Unit,
    onAssignAndApprove: () -> Unit,
    onEdit: () -> Unit,
    onReject: () -> Unit
) {
    val isUnassigned = suggestion.isUnassigned ||
        suggestion.assignee.equals("Unassigned", ignoreCase = true) ||
        suggestion.assigneeId.isNullOrBlank()
    val confidencePct = (suggestion.confidence * 100).roundToInt().coerceIn(1, 100)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DashCardBg)
            .border(1.dp, DashBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top meta: confidence pill + source channel
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Purple.copy(alpha = 0.18f))
                    .border(1.dp, Purple.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "✨ $confidencePct% confidence",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = PurpleBright
                )
            }

            if (suggestion.source.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = DashTextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = suggestion.source,
                        fontSize = 11.sp,
                        color = DashTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Title
        Text(
            text = suggestion.title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (isUnassigned) EmeraldBright else DashTextPrimary
        )

        // Assignee + Deadline Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isUnassigned) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Amber.copy(alpha = 0.15f))
                        .border(1.dp, Amber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "⚠ Assignee: Unassigned (Action Required)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Amber
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Emerald.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = suggestion.assigneeInitials.ifBlank { suggestion.assignee.take(2).uppercase() },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldBright
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Assignee: ${suggestion.assignee}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = DashTextPrimary
                    )
                }
            }

            if (suggestion.deadline.isNotBlank() && !suggestion.deadline.equals("No deadline", ignoreCase = true)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = DashTextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Deadline: ${suggestion.deadline}",
                        fontSize = 11.sp,
                        color = DashTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Quoted source message context box
        if (suggestion.context.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DashInnerBg)
                    .border(1.dp, DashInnerBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "\"${suggestion.context}\"",
                    fontSize = 12.sp,
                    fontStyle = FontStyle.Italic,
                    color = DashTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Action Buttons Row (Approve / Assign & Approve | Edit | Reject)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = if (isUnassigned) onAssignAndApprove else onApprove,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isUnassigned) OrangeBtn else Emerald,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1.3f)
            ) {
                Icon(
                    imageVector = if (isUnassigned) Icons.Default.Edit else Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isUnassigned) "Assign & Approve" else "Approve",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = onEdit,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DashBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(0.75f)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit",
                    tint = Amber,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Edit",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DashTextPrimary
                )
            }

            OutlinedButton(
                onClick = onReject,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DashBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(0.75f)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Reject",
                    tint = DashTextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Reject",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DashTextSecondary
                )
            }
        }
    }
}

@Composable
private fun EditApproveExtractionDialog(
    suggestion: AiSuggestion,
    workspaceMembers: List<WorkspaceMember>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, priority: String, assigneeId: String?) -> Unit
) {
    var title by remember(suggestion.id) { mutableStateOf(suggestion.title) }
    var priority by remember(suggestion.id) { mutableStateOf(suggestion.priority.ifBlank { "MEDIUM" }) }
    var selectedAssigneeId by remember(suggestion.id) { mutableStateOf(suggestion.assigneeId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DashCardBg,
        titleContentColor = DashTextPrimary,
        textContentColor = DashTextSecondary,
        title = {
            Text(
                text = "Assign & Approve Task",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Priority",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = DashTextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("LOW", "MEDIUM", "HIGH", "URGENT").forEach { p ->
                        val selected = priority.equals(p, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Emerald.copy(alpha = 0.20f) else DashInnerBg)
                                .border(
                                    1.dp,
                                    if (selected) Emerald else DashBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { priority = p }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.take(3),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) EmeraldBright else DashTextSecondary
                            )
                        }
                    }
                }

                if (workspaceMembers.isNotEmpty()) {
                    Text(
                        text = "Assign To",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashTextSecondary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(workspaceMembers, key = { it.effectiveUserId }) { member ->
                            val isSelected = selectedAssigneeId == member.effectiveUserId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) Emerald.copy(alpha = 0.16f) else DashInnerBg)
                                    .border(
                                        1.dp,
                                        if (isSelected) Emerald else DashInnerBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedAssigneeId = member.effectiveUserId }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = member.displayName.ifBlank { member.email },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) EmeraldBright else DashTextPrimary
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = EmeraldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim(), priority, selectedAssigneeId) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White)
            ) {
                Text("Approve", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = DashTextSecondary)
            }
        }
    )
}
