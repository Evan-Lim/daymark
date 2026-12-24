package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ViewTimeline
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.ActiveTimerRepository
import com.example.data.AppDatabase
import com.example.data.BADGE_MEMBER
import com.example.data.CloudTask
import com.example.data.ContentModerationValidator
import com.example.data.ReminderPreferencesRepository
import com.example.data.TeamsRepository
import com.example.data.TickCloudRepository
import com.example.reminder.NotificationHelper
import com.example.ui.TeamsViewModel
import com.example.ui.TickViewModel
import com.example.ui.components.AccountSheet
import com.example.ui.components.EditPublicProfileSheet
import com.example.ui.components.ExamDdaySheet
import com.example.ui.components.TaskComposerSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.TeamsScreen
import com.example.ui.screens.TimelineScreen
import com.example.ui.theme.DaymarkTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private enum class TickTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    FOCUS(
        labelRes = R.string.tab_focus,
        selectedIcon = Icons.Rounded.CheckCircle,
        unselectedIcon = Icons.Outlined.CheckCircle,
        testTag = "nav_tab_focus"
    ),
    STATS(
        labelRes = R.string.tab_stats,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_tab_stats"
    ),
    TIMELINE(
        labelRes = R.string.tab_timeline,
        selectedIcon = Icons.Rounded.ViewTimeline,
        unselectedIcon = Icons.Outlined.ViewTimeline,
        testTag = "nav_tab_timeline"
    ),
    TEAMS(
        labelRes = R.string.tab_teams,
        selectedIcon = Icons.Rounded.Groups,
        unselectedIcon = Icons.Outlined.Groups,
        testTag = "nav_tab_teams"
    )
}

private enum class OverlayScreen {
    NONE, REMINDERS, HISTORY
}

class MainActivity : ComponentActivity() {

    private val _pendingQuickAdd = MutableStateFlow(false)
    private val pendingQuickAdd = _pendingQuickAdd.asStateFlow()

    private val _pendingTeamInvite = MutableStateFlow<String?>(null)
    private val pendingTeamInvite = _pendingTeamInvite.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars(darkMode = false)
        NotificationHelper.ensureChannels(this)
        handleIncomingIntent(intent)

        setContent {
            TickRoot(
                pendingQuickAddFlow = pendingQuickAdd,
                onConsumeQuickAdd = { _pendingQuickAdd.value = false },
                pendingTeamInviteFlow = pendingTeamInvite,
                onConsumeTeamInvite = { _pendingTeamInvite.value = null },
                onDarkModeChanged = { isDark -> applySystemBars(isDark) }
            )
        }
    }

    private fun applySystemBars(darkMode: Boolean) {
        if (darkMode) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == ACTION_QUICK_ADD || intent.getBooleanExtra(EXTRA_OPEN_QUICK_ADD, false)) {
            _pendingQuickAdd.value = true
            intent.removeExtra(EXTRA_OPEN_QUICK_ADD)
        }
        val uriString = intent.data?.toString()
        if (!uriString.isNullOrBlank() && uriString.startsWith("ticksh://join", ignoreCase = true)) {
            ContentModerationValidator.extractInviteCode(uriString)?.let { code ->
                _pendingTeamInvite.value = code
            }
        }
    }

    companion object {
        const val ACTION_QUICK_ADD = "com.example.action.QUICK_ADD"
        const val EXTRA_OPEN_QUICK_ADD = "extra_open_quick_add"
    }
}

@Composable
private fun TickRoot(
    pendingQuickAddFlow: StateFlow<Boolean>,
    onConsumeQuickAdd: () -> Unit,
    pendingTeamInviteFlow: StateFlow<String?>,
    onConsumeTeamInvite: () -> Unit,
    onDarkModeChanged: (Boolean) -> Unit
) {
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        LaunchedEffect(Unit) { onDarkModeChanged(false) }
        DaymarkTheme(darkTheme = false) {
            AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
        }
    } else {
        key(user.uid) {
            AuthenticatedTickApp(
                user = user,
                pendingQuickAddFlow = pendingQuickAddFlow,
                onConsumeQuickAdd = onConsumeQuickAdd,
                pendingTeamInviteFlow = pendingTeamInviteFlow,
                onConsumeTeamInvite = onConsumeTeamInvite,
                onDarkModeChanged = onDarkModeChanged
            )
        }
    }
}

@Composable
private fun AuthenticatedTickApp(
    user: FirebaseUser,
    pendingQuickAddFlow: StateFlow<Boolean>,
    onConsumeQuickAdd: () -> Unit,
    pendingTeamInviteFlow: StateFlow<String?>,
    onConsumeTeamInvite: () -> Unit,
    onDarkModeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: TickViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val dbId = appContext.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val localDao = AppDatabase.getInstance(appContext).taskDao()
                TickViewModel(
                    currentUserId = user.uid,
                    cloudRepository = TickCloudRepository(firestore, localDao),
                    activeTimerRepository = ActiveTimerRepository(appContext),
                    prefsRepository = ReminderPreferencesRepository(appContext),
                    appContext = appContext
                )
            }
        }
    )

    val teamsViewModel: TeamsViewModel = viewModel(
        key = "teams_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val dbId = appContext.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                TeamsViewModel(
                    currentUserId = user.uid,
                    userEmail = user.email ?: "",
                    isEmailVerified = user.isEmailVerified,
                    repository = TeamsRepository(firestore),
                    prefsRepository = ReminderPreferencesRepository(appContext)
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val teamsState by teamsViewModel.uiState.collectAsStateWithLifecycle()
    val pendingQuickAdd by pendingQuickAddFlow.collectAsStateWithLifecycle()
    val vmQuickAdd by viewModel.openQuickAddRequest.collectAsStateWithLifecycle()
    val pendingInviteCode by pendingTeamInviteFlow.collectAsStateWithLifecycle()

    var remoteProfileHydrated by remember(user.uid) { mutableStateOf(false) }

    // Adopt remote Start/Stop state from Web/Windows in real time
    LaunchedEffect(
        teamsState.myProfile?.studying,
        teamsState.myProfile?.activeSessionStartMillis,
        teamsState.myProfile?.updatedAt
    ) {
        val profile = teamsState.myProfile
        if (profile != null) {
            viewModel.reconcileRemoteTimerState(
                remoteStudying = profile.studying,
                remoteStartMillis = profile.activeSessionStartMillis,
                remoteUpdatedMillis = profile.updatedAt?.toDate()?.time
            )
            remoteProfileHydrated = true
        }
    }

    // Fallback hydration timeout for brand-new accounts whose public profile is still being created
    LaunchedEffect(user.uid) {
        kotlinx.coroutines.delay(2_000L)
        remoteProfileHydrated = true
    }

    // Sync live focus status & 35-day study totals to public profile (never tasks, exams, or email)
    LaunchedEffect(
        uiState.isLoaded,
        remoteProfileHydrated,
        uiState.isStudying,
        uiState.activeSessionStartMillis,
        uiState.todayIso,
        uiState.loggedTodaySeconds,
        uiState.recentDailyTotals
    ) {
        val remote = teamsState.myProfile
        val waitingToAdoptRemoteStart = remote != null &&
            remote.studying &&
            remote.activeSessionStartMillis != null &&
            !uiState.isStudying &&
            !viewModel.wasJustStoppedLocally(remote.activeSessionStartMillis)

        if (uiState.isLoaded && remoteProfileHydrated && !waitingToAdoptRemoteStart) {
            teamsViewModel.syncMyStudyStatus(
                studying = uiState.isStudying,
                activeSessionStartMillis = uiState.activeSessionStartMillis,
                todayStudyDate = uiState.todayIso,
                loggedTodaySeconds = uiState.loggedTodaySeconds,
                recentDailySeconds = uiState.recentDailyTotals
            )
        }
    }

    // Dynamic Focus Dark Mode: dark while timer is moving, light when stopped
    val isDarkFocus = uiState.isStudying
    LaunchedEffect(isDarkFocus) {
        onDarkModeChanged(isDarkFocus)
    }

    var activeTab by rememberSaveable { mutableStateOf(TickTab.FOCUS) }
    var overlayScreen by rememberSaveable { mutableStateOf(OverlayScreen.NONE) }
    var showTaskComposer by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<CloudTask?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showEditPublicProfileFromAccount by remember { mutableStateOf(false) }
    var showExamSheet by remember { mutableStateOf(false) }

    LaunchedEffect(pendingQuickAdd, vmQuickAdd) {
        if (pendingQuickAdd || vmQuickAdd) {
            overlayScreen = OverlayScreen.NONE
            activeTab = TickTab.FOCUS
            editingTask = null
            showTaskComposer = true
            onConsumeQuickAdd()
            viewModel.consumeQuickAddRequest()
        }
    }

    LaunchedEffect(pendingInviteCode) {
        if (!pendingInviteCode.isNullOrBlank()) {
            overlayScreen = OverlayScreen.NONE
            activeTab = TickTab.TEAMS
        }
    }

    val publicDisplayName = teamsState.myProfile?.displayName?.ifBlank { user.displayName ?: "" }
        ?: (user.displayName ?: "")
    val publicBio = teamsState.myProfile?.bio ?: ""
    val publicBadge = teamsState.myProfile?.badge ?: BADGE_MEMBER
    val userEmail = user.email ?: ""
    val userPhotoUrl = user.photoUrl?.toString()
    val userInitial = remember(publicDisplayName, userEmail) {
        val src = publicDisplayName.trim().ifEmpty { userEmail.trim() }
        src.firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    }

    DaymarkTheme(darkTheme = isDarkFocus) {
        Crossfade(
            targetState = overlayScreen,
            label = "overlay_transition"
        ) { overlay ->
            when (overlay) {
                OverlayScreen.REMINDERS -> {
                    RemindersScreen(
                        prefs = uiState.reminderPrefs,
                        onBack = { overlayScreen = OverlayScreen.NONE },
                        onToggleDailyNudge = viewModel::setDailyNudgeEnabled,
                        onUpdateDailyNudgeTime = viewModel::setDailyNudgeTime,
                        onToggleMorningOverdue = viewModel::setMorningOverdueEnabled,
                        onUpdateMorningOverdueTime = viewModel::setMorningOverdueTime
                    )
                }

                OverlayScreen.HISTORY -> {
                    HistoryScreen(
                        groups = uiState.historyGroups,
                        onBack = { overlayScreen = OverlayScreen.NONE },
                        onClearHistory = viewModel::clearPastHistory
                    )
                }

                OverlayScreen.NONE -> {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            Column {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    TickTab.entries.forEach { tab ->
                                        val selected = activeTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { activeTab = tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(tab.labelRes),
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (activeTab) {
                                TickTab.FOCUS -> {
                                    FocusScreen(
                                        uiState = uiState,
                                        userPhotoUrl = userPhotoUrl,
                                        userInitial = userInitial,
                                        onToggleTimer = viewModel::toggleFocusTimer,
                                        onOpenExams = { showExamSheet = true },
                                        onOpenNewTask = {
                                            editingTask = null
                                            showTaskComposer = true
                                        },
                                        onEditTask = { task ->
                                            editingTask = task
                                            showTaskComposer = true
                                        },
                                        onToggleTask = viewModel::toggleTaskCompletion,
                                        onDeleteTask = viewModel::deleteTask,
                                        onUndoDeleteTask = viewModel::undoDeleteTask,
                                        onMoveToToday = viewModel::moveTaskToToday,
                                        onMoveAllOverdueToToday = viewModel::moveAllOverdueToToday,
                                        onOpenHistory = { overlayScreen = OverlayScreen.HISTORY },
                                        onOpenReminders = { overlayScreen = OverlayScreen.REMINDERS },
                                        onOpenAccount = { showAccountSheet = true },
                                        onDismissError = viewModel::dismissError
                                    )
                                }

                                TickTab.STATS -> {
                                    StatsScreen(
                                        uiState = uiState,
                                        onSelectDate = viewModel::selectDate,
                                        onStepMonth = viewModel::stepMonth,
                                        onSelectStatsPeriod = viewModel::setStatsPeriod,
                                        onStepWeek = viewModel::stepWeek,
                                        onOpenTimelineForSelectedDate = { activeTab = TickTab.TIMELINE }
                                    )
                                }

                                TickTab.TIMELINE -> {
                                    TimelineScreen(
                                        uiState = uiState,
                                        onStepDate = viewModel::stepSelectedDate,
                                        onJumpToToday = { viewModel.selectDate(uiState.todayIso) },
                                        onStopLiveTimer = viewModel::stopAndSaveFocusTimer,
                                        onLogManualSession = viewModel::logManualSession,
                                        onUpdateSession = viewModel::updateFocusSession,
                                        onDeleteSession = viewModel::deleteFocusSession,
                                        onUndoDeleteSession = viewModel::undoDeleteSession
                                    )
                                }

                                TickTab.TEAMS -> {
                                    TeamsScreen(
                                        uiState = teamsState,
                                        pendingInviteCode = pendingInviteCode,
                                        onConsumePendingInvite = onConsumeTeamInvite,
                                        onOpenTeam = teamsViewModel::openTeam,
                                        onCloseTeamDetail = teamsViewModel::closeTeamDetail,
                                        onSelectPeriod = teamsViewModel::setPeriod,
                                        onStepDate = teamsViewModel::stepSelectedDate,
                                        onJumpToToday = teamsViewModel::jumpSelectedDateToToday,
                                        onUpdateProfile = { name, bio, done ->
                                            teamsViewModel.updateMyPublicIdentity(name, bio, done)
                                        },
                                        onCreateTeam = { name, desc, done ->
                                            teamsViewModel.createCustomTeam(name, desc) { done() }
                                        },
                                        onUpdateTeamDetails = { teamId, name, desc, done ->
                                            teamsViewModel.updateTeamDetails(teamId, name, desc, done)
                                        },
                                        onJoinTeam = { code, done ->
                                            teamsViewModel.joinTeamByInvite(code, done)
                                        },
                                        onLeaveTeam = teamsViewModel::leaveTeam,
                                        onKickMember = teamsViewModel::kickMember,
                                        onDeleteTeam = teamsViewModel::deleteTeam,
                                        onResetProfile = teamsViewModel::moderateResetProfile,
                                        onSetBanned = teamsViewModel::moderateSetBanned,
                                        onSetAdminRole = teamsViewModel::ownerSetAdminRole,
                                        onToggleSimulatedLeaderboard = teamsViewModel::toggleSimulatedLeaderboard,
                                        onDismissFeedback = teamsViewModel::dismissFeedback,
                                        onDismissError = teamsViewModel::dismissError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showTaskComposer) {
            TaskComposerSheet(
                editingTask = editingTask,
                todayIso = uiState.todayIso,
                onDismiss = {
                    showTaskComposer = false
                    editingTask = null
                },
                onSave = { title, note, dueDate, reminderMillis ->
                    val target = editingTask
                    if (target == null) {
                        viewModel.addTask(title, note, dueDate, reminderMillis)
                    } else {
                        viewModel.updateTask(target, title, note, dueDate, reminderMillis)
                    }
                },
                onDelete = { task -> viewModel.deleteTask(task) }
            )
        }

        if (showExamSheet) {
            ExamDdaySheet(
                todayIso = uiState.todayIso,
                upcomingExams = uiState.upcomingExams,
                pastExams = uiState.pastExams,
                onDismiss = { showExamSheet = false },
                onAddExam = viewModel::addExam,
                onUpdateExam = viewModel::updateExam,
                onDeleteExam = viewModel::deleteExam
            )
        }

        if (showAccountSheet) {
            AccountSheet(
                displayName = publicDisplayName,
                bio = publicBio,
                badge = publicBadge,
                isBanned = teamsState.isBanned,
                email = userEmail,
                photoUrl = userPhotoUrl,
                onDismiss = { showAccountSheet = false },
                onEditPublicProfile = { showEditPublicProfileFromAccount = true },
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeSignOut = { viewModel.stopTimerBeforeSignOut() }
                    )
                }
            )
        }

        if (showEditPublicProfileFromAccount) {
            EditPublicProfileSheet(
                initialDisplayName = publicDisplayName,
                initialBio = publicBio,
                isBusy = teamsState.isBusy,
                onDismiss = { showEditPublicProfileFromAccount = false },
                onSave = { name, bio ->
                    teamsViewModel.updateMyPublicIdentity(name, bio) {
                        showEditPublicProfileFromAccount = false
                    }
                }
            )
        }
    }
}
