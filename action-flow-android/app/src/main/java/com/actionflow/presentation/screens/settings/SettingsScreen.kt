package com.actionflow.presentation.screens.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.actionflow.data.api.InviteWorkspaceMemberRequest
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.api.NotificationPreferencesDto
import com.actionflow.data.api.UpdateMemberRoleRequest
import com.actionflow.data.models.AuthUser
import com.actionflow.data.models.Workspace
import com.actionflow.data.models.WorkspaceMember
import com.actionflow.presentation.components.ActionFlowAvatar
import kotlinx.coroutines.launch

private enum class SettingsSection(val title: String) {
    MAIN("Settings"),
    ACCOUNT("Account"),
    AI_EXTRACTIONS("AI Task Extractions"),
    TASK_PREFERENCES("Task Preferences"),
    NOTIFICATIONS("Notification Preferences"),
    TEAM_AND_ROLES("Team & Roles"),
    HELP("Help & Support")
}

@Composable
fun SettingsScreen(
    currentUser: AuthUser?,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onLogout: () -> Unit,
    workspaces: List<Workspace> = emptyList(),
    activeWorkspace: Workspace? = null,
    workspaceMembers: List<WorkspaceMember> = emptyList(),
    onSelectWorkspace: (Workspace) -> Unit = {},
    onCreateWorkspace: (String) -> Unit = {},
    onRefreshWorkspaces: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(SettingsSection.MAIN) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = activeSection != SettingsSection.MAIN) {
        activeSection = SettingsSection.MAIN
    }

    val showToast: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeSection) {
                SettingsSection.MAIN -> SettingsMainMenu(
                    currentUser = currentUser,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    onOpenSection = { activeSection = it },
                    onLogout = onLogout
                )

                SettingsSection.ACCOUNT -> AccountSettingsView(
                    currentUser = currentUser,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    onBack = { activeSection = SettingsSection.MAIN },
                    onShowMessage = showToast,
                    onLogout = onLogout
                )

                SettingsSection.AI_EXTRACTIONS -> AiExtractionsSettingsView(
                    onBack = { activeSection = SettingsSection.MAIN },
                    onShowMessage = showToast
                )

                SettingsSection.TASK_PREFERENCES -> TaskPreferencesSettingsView(
                    onBack = { activeSection = SettingsSection.MAIN },
                    onShowMessage = showToast
                )

                SettingsSection.NOTIFICATIONS -> NotificationsSettingsView(
                    onBack = { activeSection = SettingsSection.MAIN },
                    onShowMessage = showToast
                )

                SettingsSection.TEAM_AND_ROLES -> TeamAndRolesSettingsView(
                    currentUser = currentUser,
                    workspaces = workspaces,
                    activeWorkspace = activeWorkspace,
                    members = workspaceMembers,
                    onSelectWorkspace = onSelectWorkspace,
                    onCreateWorkspace = onCreateWorkspace,
                    onRefreshWorkspaces = onRefreshWorkspaces,
                    onBack = { activeSection = SettingsSection.MAIN },
                    onShowMessage = showToast
                )

                SettingsSection.HELP -> HelpSettingsView(
                    onBack = { activeSection = SettingsSection.MAIN }
                )
            }
        }
    }
}

@Composable
private fun SettingsMainMenu(
    currentUser: AuthUser?,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    onLogout: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // User Profile Header Card (tapping opens Account)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenSection(SettingsSection.ACCOUNT) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ActionFlowAvatar(
                        initials = currentUser?.initials?.ifBlank { currentUser.displayName.take(2).uppercase() } ?: "U",
                        online = true,
                        size = 54.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser?.displayName?.ifBlank { "User" } ?: "User",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentUser?.email?.ifBlank { "Connected" } ?: "Connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Role: ${currentUser?.role ?: "Member"}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Account",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick Dark Mode Toggle
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Dark Theme", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Switch between light and dark theme", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = onToggleTheme,
                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        // All 6 Web App Settings Sections
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column {
                    SettingsRow(
                        icon = Icons.Default.Key,
                        title = "Account",
                        subtitle = "Profile details, security, environment",
                        onClick = { onOpenSection(SettingsSection.ACCOUNT) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsRow(
                        icon = Icons.Default.AutoAwesome,
                        title = "AI Extractions",
                        subtitle = "LLM scanning, auto-tagging, approval workflows",
                        onClick = { onOpenSection(SettingsSection.AI_EXTRACTIONS) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsRow(
                        icon = Icons.Default.CheckBox,
                        title = "Task Preferences",
                        subtitle = "Defaults, priority mapping, lifecycle rules",
                        onClick = { onOpenSection(SettingsSection.TASK_PREFERENCES) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsRow(
                        icon = Icons.Default.Notifications,
                        title = "Notifications",
                        subtitle = "Deadlines, assignments, push alerts",
                        onClick = { onOpenSection(SettingsSection.NOTIFICATIONS) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsRow(
                        icon = Icons.Default.Group,
                        title = "Team & Roles",
                        subtitle = "Manage members, invites, and role permissions",
                        onClick = { onOpenSection(SettingsSection.TEAM_AND_ROLES) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = "Help & Support",
                        subtitle = "ActionFlow documentation & support",
                        onClick = { onOpenSection(SettingsSection.HELP) }
                    )
                }
            }
        }

        // Sign Out Button
        item {
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsSubHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingsGroupLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun AccountSettingsView(
    currentUser: AuthUser?,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    onLogout: () -> Unit
) {
    var currentUrl by remember { mutableStateOf(NetworkClient.currentBaseUrl) }
    val isLocal = currentUrl.contains("10.0.2.2") || currentUrl.contains("localhost")
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsSubHeader("Account", onBack) }

        item { SettingsGroupLabel("Appearance") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                SettingsToggleRow(
                    title = "Dark Mode",
                    description = "Switch between light and dark theme for the entire app",
                    checked = isDarkTheme,
                    onCheckedChange = onToggleTheme
                )
            }
        }

        item { SettingsGroupLabel("Security") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column {
                    SettingsInfoRow("Email address", currentUser?.email ?: "Connected")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Two-step verification", "Managed via Firebase") {
                        onShowMessage("Two-step verification is secured by Firebase Authentication")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Active sessions", "1 device (Android)") {
                        onShowMessage("Currently signed in on this Android device")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Delete account", "", isDanger = true) {
                        showDeleteConfirm = true
                    }
                }
            }
        }

        item { SettingsGroupLabel("Backend Connection") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = if (isLocal) "Local Emulator" else "Render Cloud",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentUrl,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            val nextUrl = if (isLocal) NetworkClient.CLOUD_BASE_URL else NetworkClient.EMULATOR_LOCAL_URL
                            NetworkClient.setBaseUrl(nextUrl)
                            currentUrl = nextUrl
                            onShowMessage("Switched backend to ${if (isLocal) "Render Cloud" else "Local Emulator"}")
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            text = if (isLocal) "Use Cloud" else "Use Local",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account?", fontWeight = FontWeight.Bold) },
            text = { Text("Account deletion is managed by your workspace administrator. You can sign out of this device right now.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AiExtractionsSettingsView(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("actionflow_settings", Context.MODE_PRIVATE) }

    var enableAi by remember { mutableStateOf(prefs.getBoolean("ai_enable_extraction", true)) }
    var requireApproval by remember { mutableStateOf(prefs.getBoolean("ai_require_approval", true)) }
    var autoPriorities by remember { mutableStateOf(prefs.getBoolean("ai_auto_priorities", true)) }
    var detectDeadlines by remember { mutableStateOf(prefs.getBoolean("ai_detect_deadlines", true)) }

    fun save(key: String, value: Boolean, label: String) {
        prefs.edit().putBoolean(key, value).apply()
        onShowMessage("$label ${if (value) "enabled" else "disabled"}")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsSubHeader("AI Task Extractions", onBack) }

        item { SettingsGroupLabel("Extraction Settings") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column {
                    SettingsToggleRow(
                        title = "Enable AI Extraction",
                        description = "Allow LLM to scan group chats for potential work assignments",
                        checked = enableAi,
                        onCheckedChange = {
                            enableAi = it
                            save("ai_enable_extraction", it, "AI Extraction")
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsToggleRow(
                        title = "Require Manager Approval",
                        description = "Send extracted tasks to Manager Dashboard for review before creation",
                        checked = requireApproval,
                        onCheckedChange = {
                            requireApproval = it
                            save("ai_require_approval", it, "Manager Approval")
                        }
                    )
                }
            }
        }

        item { SettingsGroupLabel("Smart Tagging") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column {
                    SettingsToggleRow(
                        title = "Auto-assign priorities",
                        description = "AI will determine task priority based on message urgency",
                        checked = autoPriorities,
                        onCheckedChange = {
                            autoPriorities = it
                            save("ai_auto_priorities", it, "Auto-assign priorities")
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsToggleRow(
                        title = "Detect deadlines",
                        description = "Automatically extract due dates from conversation context",
                        checked = detectDeadlines,
                        onCheckedChange = {
                            detectDeadlines = it
                            save("ai_detect_deadlines", it, "Deadline detection")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskPreferencesSettingsView(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("actionflow_settings", Context.MODE_PRIVATE) }

    var defaultPriority by remember { mutableStateOf(prefs.getString("task_default_priority", "Medium") ?: "Medium") }
    var defaultAssignee by remember { mutableStateOf(prefs.getString("task_default_assignee", "Self") ?: "Self") }
    var autoArchive by remember { mutableStateOf(prefs.getBoolean("task_auto_archive", true)) }

    var showPriorityPicker by remember { mutableStateOf(false) }
    var showAssigneePicker by remember { mutableStateOf(false) }
    var showStatusesDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsSubHeader("Task Preferences", onBack) }

        item { SettingsGroupLabel("Defaults") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column {
                    SettingsInfoRow("Default Priority", defaultPriority) { showPriorityPicker = true }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Default Assignee", defaultAssignee) { showAssigneePicker = true }
                }
            }
        }

        item { SettingsGroupLabel("Lifecycle") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column {
                    SettingsToggleRow(
                        title = "Auto-archive completed",
                        description = "Move tasks to archive 7 days after completion",
                        checked = autoArchive,
                        onCheckedChange = {
                            autoArchive = it
                            prefs.edit().putBoolean("task_auto_archive", it).apply()
                            onShowMessage("Auto-archive ${if (it) "enabled" else "disabled"}")
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Custom Statuses", "4 active") { showStatusesDialog = true }
                }
            }
        }
    }

    if (showPriorityPicker) {
        AlertDialog(
            onDismissRequest = { showPriorityPicker = false },
            title = { Text("Default Priority", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Low", "Medium", "High", "Urgent").forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    defaultPriority = option
                                    prefs.edit().putString("task_default_priority", option).apply()
                                    showPriorityPicker = false
                                    onShowMessage("Default priority set to $option")
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(option, fontWeight = FontWeight.Medium)
                            if (defaultPriority == option) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPriorityPicker = false }) { Text("Close") } }
        )
    }

    if (showAssigneePicker) {
        AlertDialog(
            onDismissRequest = { showAssigneePicker = false },
            title = { Text("Default Assignee", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Self", "Unassigned").forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    defaultAssignee = option
                                    prefs.edit().putString("task_default_assignee", option).apply()
                                    showAssigneePicker = false
                                    onShowMessage("Default assignee set to $option")
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(option, fontWeight = FontWeight.Medium)
                            if (defaultAssignee == option) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAssigneePicker = false }) { Text("Close") } }
        )
    }

    if (showStatusesDialog) {
        AlertDialog(
            onDismissRequest = { showStatusesDialog = false },
            title = { Text("Active Workflow Statuses", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("To Do", "In Progress", "In Review", "Done").forEach { status ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(status, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStatusesDialog = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun NotificationsSettingsView(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var prefs by remember { mutableStateOf(NotificationPreferencesDto()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isLoading = true
        try {
            val res = NetworkClient.apiService.getNotificationPreferences()
            prefs = res.preferences
        } catch (_: Exception) {
            // Keep defaults if offline
        } finally {
            isLoading = false
        }
    }

    fun updateSingle(key: String, value: Boolean, nextState: NotificationPreferencesDto) {
        val prev = prefs
        prefs = nextState
        isSaving = true
        scope.launch {
            try {
                val res = NetworkClient.apiService.updateNotificationPreferences(mapOf(key to value))
                prefs = res.preferences
                onShowMessage("Notification preferences saved")
            } catch (e: Exception) {
                prefs = prev
                onShowMessage("Failed to save: ${e.message ?: "Network error"}")
            } finally {
                isSaving = false
            }
        }
    }

    fun setAll(enabled: Boolean) {
        val prev = prefs
        val next = NotificationPreferencesDto(
            taskAssigned = enabled,
            taskStatusChanged = enabled,
            taskCompleted = enabled,
            dueDateReminders = enabled,
            directMessages = enabled,
            groupMessages = enabled,
            emailNotifications = prefs.emailNotifications,
            browserNotifications = enabled
        )
        prefs = next
        isSaving = true
        scope.launch {
            try {
                val res = NetworkClient.apiService.updateNotificationPreferences(
                    mapOf(
                        "taskAssigned" to enabled,
                        "taskStatusChanged" to enabled,
                        "taskCompleted" to enabled,
                        "dueDateReminders" to enabled,
                        "directMessages" to enabled,
                        "groupMessages" to enabled,
                        "browserNotifications" to enabled
                    )
                )
                prefs = res.preferences
                onShowMessage(if (enabled) "All notifications turned ON" else "All notifications muted")
            } catch (e: Exception) {
                prefs = prev
                onShowMessage("Failed to update: ${e.message ?: "Network error"}")
            } finally {
                isSaving = false
            }
        }
    }

    val masterOn = prefs.taskAssigned || prefs.taskStatusChanged || prefs.taskCompleted ||
        prefs.dueDateReminders || prefs.directMessages || prefs.groupMessages

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SettingsSubHeader("Notifications", onBack)
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                }
            }
        } else {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    SettingsToggleRow(
                        title = if (masterOn) "Notifications Active" else "Notifications Muted",
                        description = "Master switch synced with your ActionFlow account",
                        checked = masterOn,
                        enabled = !isSaving,
                        onCheckedChange = { setAll(it) }
                    )
                }
            }

            item { SettingsGroupLabel("Task Alerts") }
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Column {
                        SettingsToggleRow(
                            title = "Task Assigned",
                            description = "Notify when a new task is assigned to you",
                            checked = prefs.taskAssigned,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("taskAssigned", it, prefs.copy(taskAssigned = it)) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                        SettingsToggleRow(
                            title = "Task Status Changed",
                            description = "Notify when task progress or status updates",
                            checked = prefs.taskStatusChanged,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("taskStatusChanged", it, prefs.copy(taskStatusChanged = it)) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                        SettingsToggleRow(
                            title = "Task Completed",
                            description = "Notify when teammates mark tasks done",
                            checked = prefs.taskCompleted,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("taskCompleted", it, prefs.copy(taskCompleted = it)) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                        SettingsToggleRow(
                            title = "Due Date Reminders",
                            description = "Alert 1 hour and 15 minutes before deadlines",
                            checked = prefs.dueDateReminders,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("dueDateReminders", it, prefs.copy(dueDateReminders = it)) }
                        )
                    }
                }
            }

            item { SettingsGroupLabel("Messaging & Mentions") }
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Column {
                        SettingsToggleRow(
                            title = "Direct Messages",
                            description = "Push alerts for 1-on-1 conversations",
                            checked = prefs.directMessages,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("directMessages", it, prefs.copy(directMessages = it)) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                        SettingsToggleRow(
                            title = "Group Messages & @mentions",
                            description = "Alerts for group chats, @username, and @all mentions",
                            checked = prefs.groupMessages,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("groupMessages", it, prefs.copy(groupMessages = it)) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                        SettingsToggleRow(
                            title = "Email Notifications",
                            description = "Receive digest notifications via email",
                            checked = prefs.emailNotifications,
                            enabled = !isSaving,
                            onCheckedChange = { updateSingle("emailNotifications", it, prefs.copy(emailNotifications = it)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamAndRolesSettingsView(
    currentUser: AuthUser?,
    workspaces: List<Workspace>,
    activeWorkspace: Workspace?,
    members: List<WorkspaceMember>,
    onSelectWorkspace: (Workspace) -> Unit,
    onCreateWorkspace: (String) -> Unit,
    onRefreshWorkspaces: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var showInviteDialog by remember { mutableStateOf(false) }
    var showCreateWsDialog by remember { mutableStateOf(false) }
    var roleEditingMember by remember { mutableStateOf<WorkspaceMember?>(null) }

    val canManageRoles = activeWorkspace?.effectiveRole?.let {
        it.equals("Owner", ignoreCase = true) || it.equals("Admin", ignoreCase = true)
    } ?: false

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsSubHeader("Team & Roles", onBack) }

        item { SettingsGroupLabel("Workspaces (${workspaces.size})") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    workspaces.forEach { ws ->
                        val isActive = ws.effectiveId == activeWorkspace?.effectiveId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                                .clickable {
                                    onSelectWorkspace(ws)
                                    onShowMessage("Switched to ${ws.name}")
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ws.name.ifBlank { "Workspace" },
                                    fontWeight = FontWeight.Bold,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Role: ${ws.effectiveRole}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isActive) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCreateWsDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Workspace", fontSize = 12.sp)
                        }
                        Button(
                            onClick = { showInviteDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Invite Member", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item { SettingsGroupLabel("Members (${members.size})") }
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (members.isEmpty()) {
                        Text(
                            text = "No workspace members loaded yet.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        members.forEach { member ->
                            val isMe = member.effectiveUserId == currentUser?.uid
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = canManageRoles && !isMe) {
                                        roleEditingMember = member
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ActionFlowAvatar(
                                    initials = member.initials.ifBlank { member.displayName.take(2).uppercase() },
                                    online = member.online,
                                    size = 36.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.displayName.ifBlank { member.email } + if (isMe) " (You)" else "",
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = member.email,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = member.role,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateWsDialog) {
        var wsName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateWsDialog = false },
            title = { Text("Create Workspace", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = wsName,
                    onValueChange = { wsName = it },
                    label = { Text("Workspace Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (wsName.isNotBlank()) {
                            onCreateWorkspace(wsName.trim())
                            showCreateWsDialog = false
                            onShowMessage("Creating workspace \"${wsName.trim()}\"...")
                        }
                    },
                    enabled = wsName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateWsDialog = false }) { Text("Cancel") } }
        )
    }

    if (showInviteDialog) {
        var inviteEmail by remember { mutableStateOf("") }
        var inviteRole by remember { mutableStateOf("Member") }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invite Team Member", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = inviteEmail,
                        onValueChange = { inviteEmail = it },
                        label = { Text("Email address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Member", "Manager", "Admin").forEach { r ->
                            val selected = inviteRole == r
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { inviteRole = r }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(r, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val wsId = activeWorkspace?.effectiveId.orEmpty()
                        if (wsId.isNotEmpty() && inviteEmail.isNotBlank()) {
                            showInviteDialog = false
                            scope.launch {
                                try {
                                    NetworkClient.apiService.inviteWorkspaceMember(
                                        wsId,
                                        InviteWorkspaceMemberRequest(email = inviteEmail.trim(), role = inviteRole)
                                    )
                                    onShowMessage("Invitation sent to ${inviteEmail.trim()}")
                                    onRefreshWorkspaces()
                                } catch (e: Exception) {
                                    onShowMessage("Invite failed: ${e.message ?: "Check permissions"}")
                                }
                            }
                        }
                    },
                    enabled = inviteEmail.contains("@")
                ) { Text("Send Invite") }
            },
            dismissButton = { TextButton(onClick = { showInviteDialog = false }) { Text("Cancel") } }
        )
    }

    roleEditingMember?.let { member ->
        AlertDialog(
            onDismissRequest = { roleEditingMember = null },
            title = { Text("Update Role for ${member.displayName}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Member", "Manager", "Admin").forEach { roleOption ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val wsId = activeWorkspace?.effectiveId.orEmpty()
                                    roleEditingMember = null
                                    if (wsId.isNotEmpty()) {
                                        scope.launch {
                                            try {
                                                NetworkClient.apiService.updateWorkspaceMemberRole(
                                                    wsId,
                                                    member.effectiveUserId,
                                                    UpdateMemberRoleRequest(roleOption)
                                                )
                                                onShowMessage("Updated ${member.displayName} to $roleOption")
                                                onRefreshWorkspaces()
                                            } catch (e: Exception) {
                                                onShowMessage("Failed: ${e.message ?: "Permission denied"}")
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(roleOption, fontWeight = FontWeight.Medium)
                            if (member.role.equals(roleOption, ignoreCase = true)) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { roleEditingMember = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun HelpSettingsView(onBack: () -> Unit) {
    var activeDialogTopic by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsSubHeader("Help & Support", onBack) }

        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column {
                    SettingsInfoRow("Help Center", "") {
                        activeDialogTopic = "Help Center" to "Use @username or @all in Group Chats to notify teammates, long-press any message to run AI Task Detection, and track live team velocity in the Manager Dashboard."
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("ActionFlow Documentation", "v1.0") {
                        activeDialogTopic = "ActionFlow Documentation" to "ActionFlow Android connects live to your workspace backend via REST + Socket.IO with offline SQLite caching, Firebase push alerts, and deadline reminders."
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Contact Support", "support@actionflow.com") {
                        activeDialogTopic = "Contact Support" to "Need help with your workspace or account? Reach out to support@actionflow.com or contact your Workspace Owner."
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), thickness = 0.5.dp)
                    SettingsInfoRow("Terms & Privacy Policy", "") {
                        activeDialogTopic = "Terms & Privacy Policy" to "Your messages, tasks, and workspace analytics are encrypted in transit over HTTPS/WSS and scoped strictly to your authorized workspaces."
                    }
                }
            }
        }
    }

    activeDialogTopic?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { activeDialogTopic = null },
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = { Text(body) },
            confirmButton = { TextButton(onClick = { activeDialogTopic = null }) { Text("Got it") } }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
private fun SettingsInfoRow(
    title: String,
    value: String,
    isDanger: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.SemiBold,
            color = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value.isNotBlank()) {
                Text(
                    text = value,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            if (onClick != null) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
