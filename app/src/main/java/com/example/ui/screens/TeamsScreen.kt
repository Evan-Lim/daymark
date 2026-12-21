package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GLOBAL_TEAM_ID
import com.example.data.LocalDay
import com.example.data.PublicProfile
import com.example.data.StudyTeam
import com.example.data.TeamPeriod
import com.example.ui.TeamsUiState
import com.example.ui.components.AdminModerationSheet
import com.example.ui.components.CreateOrJoinTeamSheet
import com.example.ui.components.EditPublicProfileSheet
import com.example.ui.components.MemberAvatar
import com.example.ui.components.MemberProfileSheet
import com.example.ui.components.RoleSymbolBadge
import com.example.ui.components.TeamInviteSheet
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@Composable
fun TeamsScreen(
    uiState: TeamsUiState,
    pendingInviteCode: String?,
    onConsumePendingInvite: () -> Unit,
    onOpenTeam: (String) -> Unit,
    onCloseTeamDetail: () -> Unit,
    onSelectPeriod: (TeamPeriod) -> Unit,
    onStepDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onUpdateProfile: (String, String, () -> Unit) -> Unit,
    onCreateTeam: (String, String, () -> Unit) -> Unit,
    onUpdateTeamDetails: (String, String, String, () -> Unit) -> Unit,
    onJoinTeam: (String, () -> Unit) -> Unit,
    onLeaveTeam: (String) -> Unit,
    onKickMember: (String, String) -> Unit,
    onDeleteTeam: (StudyTeam) -> Unit,
    onResetProfile: (String) -> Unit,
    onSetBanned: (String, Boolean) -> Unit,
    onSetAdminRole: (String, Boolean) -> Unit,
    onToggleSimulatedLeaderboard: () -> Unit,
    onDismissFeedback: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateOrJoin by remember { mutableStateOf(false) }
    var prefilledInvite by remember { mutableStateOf("") }
    var showEditProfile by remember { mutableStateOf(false) }
    var showAdminSheet by remember { mutableStateOf(false) }
    var showInviteSheet by remember { mutableStateOf(false) }
    var inspectedMember by remember { mutableStateOf<PublicProfile?>(null) }

    LaunchedEffect(pendingInviteCode) {
        if (!pendingInviteCode.isNullOrBlank()) {
            prefilledInvite = pendingInviteCode
            showCreateOrJoin = true
            onConsumePendingInvite()
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onDismissFeedback()
    }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onDismissError()
    }

    if (uiState.selectedTeamId != null) {
        BackHandler { onCloseTeamDetail() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopCenter
    ) {
        if (uiState.selectedTeamId == null) {
            TeamsOverviewContent(
                uiState = uiState,
                onOpenTeam = onOpenTeam,
                onOpenCreateOrJoin = {
                    prefilledInvite = ""
                    showCreateOrJoin = true
                },
                onOpenEditProfile = { showEditProfile = true },
                onOpenAdminPanel = { showAdminSheet = true }
            )
        } else {
            val activeTeamId = uiState.selectedTeamId
            val activeCustomTeam = uiState.selectedTeam
            val teamTitle = if (activeTeamId == GLOBAL_TEAM_ID) {
                stringResource(R.string.teams_global_name)
            } else {
                activeCustomTeam?.name ?: "Team"
            }
            val members = uiState.membersForTeam(activeTeamId)
            val leaderSeconds = uiState.leaderSecondsForTeam(activeTeamId)

            TeamDetailContent(
                title = teamTitle,
                customTeam = activeCustomTeam,
                members = members,
                leaderSeconds = leaderSeconds,
                selectedPeriod = uiState.selectedPeriod,
                selectedDateIso = uiState.selectedDateIso,
                todayIso = uiState.todayIso,
                nowMillis = uiState.nowMillis,
                currentUserId = uiState.currentUserId,
                showSimulatedLeaderboard = uiState.showSimulatedLeaderboard,
                onBack = onCloseTeamDetail,
                onSelectPeriod = onSelectPeriod,
                onStepDate = onStepDate,
                onJumpToToday = onJumpToToday,
                onOpenInvite = { showInviteSheet = true },
                onToggleSimulatedLeaderboard = onToggleSimulatedLeaderboard,
                onInspectMember = { inspectedMember = it }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }

    if (showCreateOrJoin) {
        CreateOrJoinTeamSheet(
            initialInviteInput = prefilledInvite,
            isBusy = uiState.isBusy,
            onDismiss = { showCreateOrJoin = false },
            onJoin = { code ->
                onJoinTeam(code) { showCreateOrJoin = false }
            },
            onCreate = { name, desc ->
                onCreateTeam(name, desc) { showCreateOrJoin = false }
            }
        )
    }

    if (showEditProfile) {
        EditPublicProfileSheet(
            initialDisplayName = uiState.myProfile?.displayName ?: "",
            initialBio = uiState.myProfile?.bio ?: "",
            isBusy = uiState.isBusy,
            onDismiss = { showEditProfile = false },
            onSave = { name, bio ->
                onUpdateProfile(name, bio) { showEditProfile = false }
            }
        )
    }

    if (showInviteSheet && uiState.selectedTeam != null) {
        TeamInviteSheet(
            team = uiState.selectedTeam!!,
            currentUserId = uiState.currentUserId,
            isAdmin = uiState.isAdmin,
            isBusy = uiState.isBusy,
            onDismiss = { showInviteSheet = false },
            onCopiedFeedback = { showInviteSheet = false },
            onUpdateTeamDetails = onUpdateTeamDetails,
            onLeaveTeam = onLeaveTeam,
            onDeleteTeam = onDeleteTeam
        )
    }

    if (showAdminSheet && uiState.isAdmin) {
        AdminModerationSheet(
            viewerIsOwner = uiState.isAppOwner,
            globalMembers = uiState.globalMembers,
            bannedMembers = uiState.bannedMembers,
            allTeams = uiState.allTeamsForAdmin,
            onDismiss = { showAdminSheet = false },
            onUnban = { uid -> onSetBanned(uid, false) },
            onRevokeAdmin = { uid -> onSetAdminRole(uid, false) },
            onDeleteTeam = onDeleteTeam
        )
    }

    inspectedMember?.let { member ->
        // Refresh from live list if available (real or simulated)
        val liveMember = uiState.globalMembers.firstOrNull { it.uid == member.uid }
            ?: uiState.simulatedMembers.firstOrNull { it.uid == member.uid }
            ?: uiState.bannedMembers.firstOrNull { it.uid == member.uid }
            ?: member
        MemberProfileSheet(
            member = liveMember,
            todayIso = uiState.todayIso,
            nowMillis = uiState.nowMillis,
            currentUserId = uiState.currentUserId,
            viewerIsOwner = uiState.isAppOwner,
            viewerIsAdmin = uiState.isAdmin,
            activeCustomTeam = uiState.selectedTeam,
            onDismiss = { inspectedMember = null },
            onKickFromTeam = onKickMember,
            onResetProfile = onResetProfile,
            onSetBanned = onSetBanned,
            onSetAdminRole = onSetAdminRole
        )
    }
}

@Composable
private fun TeamsOverviewContent(
    uiState: TeamsUiState,
    onOpenTeam: (String) -> Unit,
    onOpenCreateOrJoin: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenAdminPanel: () -> Unit
) {
    val globalCount = uiState.membersForTeam(GLOBAL_TEAM_ID).size
    val globalStudying = uiState.activeStudiersCount(GLOBAL_TEAM_ID)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .testTag("teams_overview_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "teams_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.teams_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.isAdmin) {
                        IconButton(
                            onClick = onOpenAdminPanel,
                            modifier = Modifier.testTag("teams_admin_panel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AdminPanelSettings,
                                contentDescription = stringResource(R.string.teams_admin_panel_desc),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenEditProfile,
                        enabled = !uiState.isBanned,
                        modifier = Modifier.testTag("teams_edit_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.teams_edit_profile_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenCreateOrJoin,
                        enabled = !uiState.isBanned,
                        modifier = Modifier.testTag("teams_create_join_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.teams_create_or_join_desc),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        if (uiState.isBanned) {
            item(key = "banned_banner") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.teams_banned_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // My compact identity strip
        uiState.myProfile?.let { me ->
            item(key = "my_identity_strip") {
                Surface(
                    onClick = { if (!me.banned) onOpenEditProfile() },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MemberAvatar(
                            photoUrl = me.photoUrl,
                            initial = me.initialLetter(),
                            badge = me.badge,
                            size = 34.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = me.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                RoleSymbolBadge(badge = me.badge)
                            }
                            Text(
                                text = me.bio.ifBlank { "Tap to set display name & bio" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Pinned Global Team Card
        item(key = "global_team_card") {
            TeamSummaryCard(
                title = stringResource(R.string.teams_global_name),
                subtitle = stringResource(R.string.teams_global_subtitle),
                memberCount = globalCount,
                studyingCount = globalStudying,
                isGlobal = true,
                onClick = { onOpenTeam(GLOBAL_TEAM_ID) },
                testTag = "global_team_card"
            )
        }

        item(key = "my_teams_label") {
            Text(
                text = stringResource(R.string.teams_my_section).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        if (uiState.myTeams.isEmpty()) {
            item(key = "empty_custom_teams") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.teams_empty_custom),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onOpenCreateOrJoin,
                            enabled = !uiState.isBanned,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "+ Create or join with invite code",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        } else {
            itemsIndexed(uiState.myTeams, key = { _, team -> team.id }) { _, team ->
                TeamSummaryCard(
                    title = team.name,
                    subtitle = team.description.ifBlank { "Code: ${team.inviteCode}" },
                    memberCount = team.memberUids.size,
                    studyingCount = uiState.activeStudiersCount(team.id),
                    isGlobal = false,
                    onClick = { onOpenTeam(team.id) },
                    testTag = "custom_team_card_${team.id}"
                )
            }
        }
    }
}

@Composable
private fun TeamSummaryCard(
    title: String,
    subtitle: String,
    memberCount: Int,
    studyingCount: Int,
    isGlobal: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            0.75.dp,
            if (isGlobal) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (isGlobal) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGlobal) Icons.Outlined.Leaderboard else Icons.Outlined.Group,
                    contentDescription = null,
                    tint = if (isGlobal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (studyingCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = "$studyingCount live",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (studyingCount > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (memberCount == 1) "1 member" else "$memberCount members",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TeamDetailContent(
    title: String,
    customTeam: StudyTeam?,
    members: List<PublicProfile>,
    leaderSeconds: Long,
    selectedPeriod: TeamPeriod,
    selectedDateIso: String,
    todayIso: String,
    nowMillis: Long,
    currentUserId: String,
    showSimulatedLeaderboard: Boolean,
    onBack: () -> Unit,
    onSelectPeriod: (TeamPeriod) -> Unit,
    onStepDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onOpenInvite: () -> Unit,
    onToggleSimulatedLeaderboard: () -> Unit,
    onInspectMember: (PublicProfile) -> Unit
) {
    val earliestIso = remember(todayIso) { LocalDay.plusDays(todayIso, -6) }
    val canStepPrev = selectedDateIso > earliestIso
    val canStepNext = selectedDateIso < todayIso
    val liveCount = members.count { it.studying && !it.banned }
    val currentWeekRange = remember(todayIso) {
        LocalDay.formatWeekRangeLabel(LocalDay.weekStartIso(todayIso))
    }
    val currentMonthLabel = remember(todayIso) {
        val (y, m, _) = LocalDay.parseYmd(todayIso)
        LocalDay.formatMonthLabel(y, m)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .testTag("team_detail_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "detail_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("team_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val memberLabel = if (members.size == 1) "1 member" else "${members.size} members"
                    Text(
                        text = "$memberLabel · $liveCount studying",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!customTeam?.description.isNullOrBlank()) {
                        Text(
                            text = customTeam!!.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (customTeam != null) {
                    IconButton(
                        onClick = onOpenInvite,
                        modifier = Modifier.testTag("team_detail_invite_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = stringResource(R.string.teams_share_invite_desc),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    IconButton(
                        onClick = onToggleSimulatedLeaderboard,
                        modifier = Modifier.testTag("leaderboard_sim_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (showSimulatedLeaderboard) Icons.Outlined.Group
                            else Icons.Outlined.PersonOutline,
                            contentDescription = stringResource(R.string.teams_toggle_simulated_desc),
                            tint = if (showSimulatedLeaderboard) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Period switcher: Today (default) · Weekly · Monthly
        item(key = "period_switcher") {
            TeamPeriodSegmentedRow(
                selectedPeriod = selectedPeriod,
                onSelectPeriod = onSelectPeriod
            )
        }

        // Context bar / 7-day stepper for active period
        item(key = "period_context_bar") {
            if (selectedPeriod == TeamPeriod.TODAY) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onStepDate(-1) },
                            enabled = canStepPrev
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.action_prev_period),
                                tint = if (canStepPrev) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (selectedDateIso == todayIso) stringResource(R.string.period_today)
                                else LocalDay.formatShortDayHeader(selectedDateIso),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selectedDateIso != todayIso) {
                                TextButton(
                                    onClick = onJumpToToday,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.period_today),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { onStepDate(1) },
                            enabled = canStepNext
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = stringResource(R.string.action_next_period),
                                tint = if (canStepNext) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (selectedPeriod == TeamPeriod.WEEKLY) {
                                "Mon–Sun · $currentWeekRange"
                            } else {
                                currentMonthLabel
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.period_reset_hint),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (members.isEmpty()) {
            item(key = "empty_members") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No members yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            itemsIndexed(members, key = { _, m -> m.uid }) { index, member ->
                val studySec = member.studySecondsForPeriod(
                    period = selectedPeriod,
                    selectedDateIso = selectedDateIso,
                    todayIso = todayIso,
                    nowMillis = nowMillis
                )
                val showLiveCountup = member.studying && !member.banned &&
                    (selectedPeriod != TeamPeriod.TODAY || selectedDateIso == todayIso)
                val liveSessionSec = if (showLiveCountup) member.liveSessionSeconds(nowMillis) else 0L
                val isMe = member.uid == currentUserId
                val barFraction = if (leaderSeconds > 0L) {
                    (studySec.toFloat() / leaderSeconds.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val barPercent = (barFraction * 100f).roundToInt()
                val isLeader = index == 0 && studySec > 0L

                Surface(
                    onClick = { onInspectMember(member) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (isMe) MaterialTheme.colorScheme.surfaceContainerLow
                    else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        0.75.dp,
                        if (showLiveCountup) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("team_member_row_${member.uid}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                fontWeight = if (isLeader) FontWeight.Bold else FontWeight.Medium,
                                color = if (isLeader) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(20.dp)
                            )

                            MemberAvatar(
                                photoUrl = member.photoUrl,
                                initial = member.initialLetter(),
                                badge = member.badge,
                                size = 34.dp
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = member.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isMe) FontWeight.SemiBold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    RoleSymbolBadge(badge = member.badge)
                                    if (showLiveCountup) {
                                        LiveSessionPill(seconds = liveSessionSec)
                                    }
                                }
                                if (member.bio.isNotBlank()) {
                                    Text(
                                        text = member.bio,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Text(
                                text = LocalDay.formatDurationHms(studySec),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 13.sp,
                                fontWeight = if (showLiveCountup || isLeader) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (showLiveCountup) MaterialTheme.colorScheme.primary
                                else if (studySec > 0L) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(7.dp))

                        // Proportional ranking bar: 1st place = 100%, everyone else scaled proportionally
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 29.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                            ) {
                                if (barFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(barFraction)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                if (showLiveCountup || isLeader) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                                }
                                            )
                                    )
                                }
                            }

                            Text(
                                text = "$barPercent%",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.5.sp,
                                fontWeight = if (isLeader) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (showLiveCountup || isLeader) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(30.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSessionPill(seconds: Long) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = LocalDay.formatLiveSessionPill(seconds),
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun TeamPeriodSegmentedRow(
    selectedPeriod: TeamPeriod,
    onSelectPeriod: (TeamPeriod) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(
                Triple(TeamPeriod.TODAY, stringResource(R.string.period_today), "teams_period_today"),
                Triple(TeamPeriod.WEEKLY, stringResource(R.string.period_weekly), "teams_period_weekly"),
                Triple(TeamPeriod.MONTHLY, stringResource(R.string.period_monthly), "teams_period_monthly")
            ).forEach { (period, label, tag) ->
                val isSelected = selectedPeriod == period
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelectPeriod(period) }
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}
