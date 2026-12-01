package com.actionflow.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.actionflow.presentation.components.ActionFlowBottomBar
import com.actionflow.presentation.components.ActionFlowTopBar
import com.actionflow.presentation.components.DynamicIslandController
import com.actionflow.presentation.components.DynamicIslandTaskCapsule
import com.actionflow.presentation.screens.chat.ChatListScreen
import com.actionflow.presentation.screens.chat.ChatThreadScreen
import com.actionflow.presentation.screens.chat.NewConversationBottomSheet
import com.actionflow.presentation.screens.dashboard.DashboardScreen
import com.actionflow.presentation.screens.search.GlobalSearchScreen
import com.actionflow.presentation.screens.settings.SettingsScreen
import com.actionflow.presentation.screens.tasks.TasksScreen
import com.actionflow.presentation.viewmodels.AuthViewModel
import com.actionflow.presentation.viewmodels.ChatViewModel
import com.actionflow.presentation.viewmodels.DashboardViewModel
import com.actionflow.presentation.viewmodels.TaskViewModel
import com.actionflow.presentation.viewmodels.WorkspaceViewModel

@Composable
fun ActionFlowNavGraph(
    navController: NavHostController,
    authViewModel: AuthViewModel,
    workspaceViewModel: WorkspaceViewModel,
    chatViewModel: ChatViewModel,
    taskViewModel: TaskViewModel,
    dashboardViewModel: DashboardViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.ChatList.route

    val workspaceState by workspaceViewModel.uiState.collectAsState()
    val authState by authViewModel.uiState.collectAsState()
    val chatState by chatViewModel.uiState.collectAsState()
    val taskState by taskViewModel.uiState.collectAsState()
    val activeWsId = workspaceState.activeWorkspace?.effectiveId ?: ""
    val activeWsName = workspaceState.activeWorkspace?.name?.ifEmpty { "Soul Business Solutions" } ?: "Soul Business Solutions"
    val totalUnreadMessages = chatState.conversations.sumOf { it.unread.coerceAtLeast(0) }
    val activeWorkspaceTasks = taskState.tasks.filter { !it.isDone }
    val totalPendingTasks = activeWorkspaceTasks.size

    // Show Dynamic Island ONLY when inside a Group Chat
    val currentConvId = navBackStackEntry?.arguments?.getString("conversationId")
    val isInGroupChat = currentRoute == Screen.ChatThread.route &&
        !currentConvId.isNullOrEmpty() &&
        chatState.conversations
            .find { it.effectiveId == currentConvId }
            ?.type.equals("GROUP", ignoreCase = true)

    LaunchedEffect(isInGroupChat) {
        if (!isInGroupChat) {
            DynamicIslandController.close()
        }
    }

    val islandTasks = if (isInGroupChat) {
        val convSpecific = activeWorkspaceTasks.filter { it.sourceConversationId == currentConvId }
        if (convSpecific.isNotEmpty()) convSpecific else activeWorkspaceTasks
    } else {
        emptyList()
    }

    val groupChatIslandClearance = if (isInGroupChat && islandTasks.isNotEmpty()) 36.dp else 0.dp

    val isTopLevelRoute = currentRoute in listOf(
        Screen.ChatList.route,
        Screen.Tasks.route,
        Screen.Dashboard.route,
        Screen.Settings.route,
    )

    var showNewConversationSheet by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            topBar = {
                if (isTopLevelRoute) {
                    ActionFlowTopBar(
                        workspaceName = activeWsName,
                        onWorkspaceClick = { workspaceViewModel.loadWorkspaces() },
                        onNewChatClick = {
                            if (workspaceState.members.isEmpty() && activeWsId.isNotEmpty()) {
                                workspaceViewModel.loadWorkspaces()
                            }
                            showNewConversationSheet = true
                        },
                    )
                }
            },
        bottomBar = {
            if (isTopLevelRoute) {
                ActionFlowBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(Screen.ChatList.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    unreadChatCount = totalUnreadMessages,
                    pendingTaskCount = totalPendingTasks,
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.ChatList.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            // Chats List
            composable(Screen.ChatList.route) {
                LaunchedEffect(activeWsId) {
                    if (activeWsId.isNotEmpty()) {
                        chatViewModel.loadConversations(activeWsId)
                    } else {
                        workspaceViewModel.loadWorkspaces()
                    }
                }
                ChatListScreen(
                    viewModel = chatViewModel,
                    workspaceId = activeWsId,
                    workspaceMembers = workspaceState.members,
                    currentUserId = authState.user?.uid,
                    onConversationClick = { convId ->
                        navController.navigate(Screen.ChatThread.createRoute(convId))
                    },
                    onNewChatClick = {
                        if (workspaceState.members.isEmpty() && activeWsId.isNotEmpty()) {
                            workspaceViewModel.loadWorkspaces()
                        }
                    },
                )
            }

            // Chat Thread
            composable(
                route = Screen.ChatThread.route,
                arguments = listOf(navArgument("conversationId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val conversationId = backStackEntry.arguments?.getString("conversationId") ?: ""
                val activeTasks = taskState.tasks.filter { !it.isDone }
                val convTasks = activeTasks.filter { it.sourceConversationId == conversationId }
                val ongoingTasksForChat = if (convTasks.isNotEmpty()) convTasks else activeTasks

                ChatThreadScreen(
                    conversationId = conversationId,
                    workspaceId = activeWsId,
                    workspaceMembers = workspaceState.members,
                    viewModel = chatViewModel,
                    ongoingTasks = ongoingTasksForChat,
                    topExtraPadding = groupChatIslandClearance,
                    onToggleTaskStatus = { task -> taskViewModel.toggleTaskStatus(task) },
                    onOpenAllTasksClick = {
                        navController.navigate(Screen.Tasks.route) {
                            popUpTo(Screen.ChatList.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onBackClick = { navController.popBackStack() },
                    onGroupInfoClick = { /* Group info bottom sheet */ },
                    onConvertTaskClick = { msg ->
                        taskViewModel.createTask(
                            workspaceId = activeWsId,
                            title = msg.effectiveText.take(60),
                            description = msg.effectiveText,
                            priority = "HIGH",
                            dueDate = null,
                            assigneeId = null,
                        )
                        navController.navigate(Screen.Tasks.route)
                    },
                )
            }

            // Tasks
            composable(Screen.Tasks.route) {
                TasksScreen(
                    viewModel = taskViewModel,
                    workspaceId = activeWsId,
                )
            }

            // Dashboard
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    viewModel = dashboardViewModel,
                    workspaceId = activeWsId,
                    workspaceName = activeWsName,
                    workspaceMembers = workspaceState.members,
                    tasks = taskState.tasks,
                    onToggleTaskStatus = { task -> taskViewModel.toggleTaskStatus(task) },
                    onNavigateToTasksTab = { tab ->
                        taskViewModel.setTab(tab)
                        navController.navigate(Screen.Tasks.route) {
                            popUpTo(Screen.ChatList.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            // Settings
            composable(Screen.Settings.route) {
                SettingsScreen(
                    currentUser = authState.user,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    onLogout = { authViewModel.logout() },
                    workspaces = workspaceState.workspaces,
                    activeWorkspace = workspaceState.activeWorkspace,
                    workspaceMembers = workspaceState.members,
                    onSelectWorkspace = { ws -> workspaceViewModel.selectWorkspace(ws) },
                    onCreateWorkspace = { name -> workspaceViewModel.createWorkspace(name) },
                    onRefreshWorkspaces = { workspaceViewModel.loadWorkspaces() },
                )
            }

            // Global Search
            composable(Screen.GlobalSearch.route) {
                GlobalSearchScreen(
                    onBackClick = { navController.popBackStack() },
                )
            }
        }
        }

        // Dynamic Island — shown only inside Group Chats
        if (isInGroupChat) {
            DynamicIslandTaskCapsule(
                ongoingCount = islandTasks.size,
                latestTaskTitle = islandTasks.firstOrNull()?.title.orEmpty(),
                workspaceName = activeWsName,
                ongoingTasks = islandTasks,
                onToggleTaskStatus = { task -> taskViewModel.toggleTaskStatus(task) },
                onClick = {
                    navController.navigate(Screen.Tasks.route) {
                        popUpTo(Screen.ChatList.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (showNewConversationSheet) {
            NewConversationBottomSheet(
                workspaceId = activeWsId,
                members = workspaceState.members.filter { it.effectiveUserId != authState.user?.uid },
                viewModel = chatViewModel,
                onDismiss = { showNewConversationSheet = false },
                onConversationCreated = { convId ->
                    showNewConversationSheet = false
                    navController.navigate(Screen.ChatThread.createRoute(convId))
                },
            )
        }
    }
}
