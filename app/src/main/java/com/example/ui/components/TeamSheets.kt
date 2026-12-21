package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BADGE_ADMIN
import com.example.data.BADGE_OWNER
import com.example.data.ContentModerationValidator
import com.example.data.LocalDay
import com.example.data.PublicProfile
import com.example.data.SimulatedStudyEngine
import com.example.data.StudyTeam
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberProfileSheet(
    member: PublicProfile,
    todayIso: String,
    nowMillis: Long,
    currentUserId: String,
    viewerIsOwner: Boolean,
    viewerIsAdmin: Boolean,
    activeCustomTeam: StudyTeam?,
    onDismiss: () -> Unit,
    onKickFromTeam: (String, String) -> Unit,
    onResetProfile: (String) -> Unit,
    onSetBanned: (String, Boolean) -> Unit,
    onSetAdminRole: (String, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isSelf = member.uid == currentUserId
    val isSimulated = SimulatedStudyEngine.isSimulatedUid(member.uid)
    val canModerateTarget = !isSimulated && viewerIsAdmin && !isSelf && member.badge != BADGE_OWNER &&
        (viewerIsOwner || member.badge != BADGE_ADMIN)
    val canKickFromCustomTeam = !isSimulated && activeCustomTeam != null && !isSelf &&
        member.uid != activeCustomTeam.creatorUid &&
        (activeCustomTeam.creatorUid == currentUserId || canModerateTarget)
    val canToggleAdmin = !isSimulated && viewerIsOwner && !isSelf && member.badge != BADGE_OWNER && !member.banned

    val sevenDays = remember(todayIso) {
        (6 downTo 0).map { offset -> LocalDay.plusDays(todayIso, -offset) }
    }
    val dailySeconds = sevenDays.map { d -> d to member.studySecondsForDate(d, todayIso, nowMillis) }
    val maxDaySec = (dailySeconds.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    val todaySec = member.studySecondsForDate(todayIso, todayIso, nowMillis)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MemberAvatar(
                    photoUrl = member.photoUrl,
                    initial = member.initialLetter(),
                    badge = member.badge,
                    size = 48.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = member.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        RoleSymbolBadge(badge = member.badge)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (member.studying && !member.banned) {
                            val liveSession = member.liveSessionSeconds(nowMillis)
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = "Live ${LocalDay.formatLiveSessionPill(liveSession)} · Today ${LocalDay.formatDurationHms(todaySec)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "Today ${LocalDay.formatDurationHms(todaySec)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (member.bio.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = member.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Compact 7-day study bar
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = "LAST 7 DAYS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        dailySeconds.forEach { (iso, sec) ->
                            val fraction = (sec.toFloat() / maxDaySec.toFloat()).coerceIn(0f, 1f)
                            val dayNum = iso.takeLast(2).trimStart('0').ifEmpty { "0" }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(
                                                if (sec <= 0L) 3.dp
                                                else (34f * fraction).coerceAtLeast(5f).dp
                                            )
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                if (sec > 0L) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = dayNum,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.5.sp,
                                    color = if (iso == todayIso) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (canKickFromCustomTeam || canModerateTarget || canToggleAdmin) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canToggleAdmin) {
                        val isCurrentlyAdmin = member.badge == BADGE_ADMIN
                        OutlinedButton(
                            onClick = {
                                onSetAdminRole(member.uid, !isCurrentlyAdmin)
                                onDismiss()
                            },
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("owner_toggle_admin_button")
                        ) {
                            Text(
                                text = if (isCurrentlyAdmin) "Revoke admin" else "Appoint admin",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (canKickFromCustomTeam && activeCustomTeam != null) {
                        OutlinedButton(
                            onClick = {
                                onKickFromTeam(activeCustomTeam.id, member.uid)
                                onDismiss()
                            },
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("kick_member_button")
                        ) {
                            Text(
                                text = "Kick from ${activeCustomTeam.name}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (canModerateTarget) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onResetProfile(member.uid)
                                    onDismiss()
                                },
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("mod_reset_profile_button")
                            ) {
                                Text(
                                    text = "Reset profile",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    onSetBanned(member.uid, !member.banned)
                                    onDismiss()
                                },
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("mod_ban_toggle_button")
                            ) {
                                Text(
                                    text = if (member.banned) "Unban" else "Ban user",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPublicProfileSheet(
    initialDisplayName: String,
    initialBio: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(initialDisplayName) { mutableStateOf(initialDisplayName) }
    var bio by remember(initialBio) { mutableStateOf(initialBio) }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = stringResource(R.string.teams_profile_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = {
                    if (it.length <= ContentModerationValidator.MAX_DISPLAY_NAME) {
                        name = it
                        localError = null
                    }
                },
                label = { Text(stringResource(R.string.teams_display_name_label)) },
                singleLine = true,
                supportingText = { Text("${name.trim().length}/${ContentModerationValidator.MAX_DISPLAY_NAME}") },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_display_name_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = {
                    if (it.length <= ContentModerationValidator.MAX_BIO) {
                        bio = it
                        localError = null
                    }
                },
                label = { Text(stringResource(R.string.teams_bio_label)) },
                maxLines = 2,
                supportingText = { Text("${bio.trim().length}/${ContentModerationValidator.MAX_BIO}") },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_bio_input")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.teams_moderation_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (localError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = localError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    val nameRes = ContentModerationValidator.validateDisplayName(name)
                    if (nameRes is ContentModerationValidator.ValidationResult.Invalid) {
                        localError = nameRes.reason
                        return@Button
                    }
                    val bioRes = ContentModerationValidator.validateBio(bio)
                    if (bioRes is ContentModerationValidator.ValidationResult.Invalid) {
                        localError = bioRes.reason
                        return@Button
                    }
                    onSave(name, bio)
                },
                enabled = !isBusy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_public_profile_button")
            ) {
                Text(
                    text = stringResource(R.string.action_save_changes),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOrJoinTeamSheet(
    initialInviteInput: String = "",
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
    onCreate: (String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialInviteInput) { mutableIntStateOf(if (initialInviteInput.isNotBlank()) 0 else 0) }
    var inviteInput by remember(initialInviteInput) { mutableStateOf(initialInviteInput) }
    var teamName by remember { mutableStateOf("") }
    var teamDesc by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to stringResource(R.string.teams_join_tab),
                    1 to stringResource(R.string.teams_create_tab)
                ).forEach { (index, label) ->
                    val active = selectedTab == index
                    Surface(
                        onClick = {
                            selectedTab = index
                            localError = null
                        },
                        shape = MaterialTheme.shapes.small,
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.75.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("team_sheet_tab_$index")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = inviteInput,
                    onValueChange = {
                        inviteInput = it
                        localError = null
                    },
                    label = { Text(stringResource(R.string.teams_join_hint)) },
                    placeholder = { Text("ticksh://join/AB3K9X or AB3K9X") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_team_code_input")
                )

                if (localError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val extracted = ContentModerationValidator.extractInviteCode(inviteInput)
                        if (extracted == null) {
                            localError = "Enter a valid 6-character code or ticksh://join link."
                            return@Button
                        }
                        onJoin(extracted)
                    },
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("join_team_submit_button")
                ) {
                    Text(stringResource(R.string.teams_join_button))
                }
            } else {
                OutlinedTextField(
                    value = teamName,
                    onValueChange = {
                        if (it.length <= ContentModerationValidator.MAX_TEAM_NAME) {
                            teamName = it
                            localError = null
                        }
                    },
                    label = { Text(stringResource(R.string.teams_create_name_hint)) },
                    singleLine = true,
                    supportingText = { Text("${teamName.trim().length}/${ContentModerationValidator.MAX_TEAM_NAME}") },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_team_name_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = teamDesc,
                    onValueChange = {
                        if (it.length <= ContentModerationValidator.MAX_TEAM_DESC) {
                            teamDesc = it
                            localError = null
                        }
                    },
                    label = { Text(stringResource(R.string.teams_create_desc_hint)) },
                    singleLine = true,
                    supportingText = { Text("${teamDesc.trim().length}/${ContentModerationValidator.MAX_TEAM_DESC}") },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_team_desc_input")
                )

                if (localError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        val nameRes = ContentModerationValidator.validateTeamName(teamName)
                        if (nameRes is ContentModerationValidator.ValidationResult.Invalid) {
                            localError = nameRes.reason
                            return@Button
                        }
                        val descRes = ContentModerationValidator.validateTeamDescription(teamDesc)
                        if (descRes is ContentModerationValidator.ValidationResult.Invalid) {
                            localError = descRes.reason
                            return@Button
                        }
                        onCreate(teamName, teamDesc)
                    },
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_team_submit_button")
                ) {
                    Text(stringResource(R.string.teams_create_button))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamInviteSheet(
    team: StudyTeam,
    currentUserId: String,
    isAdmin: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCopiedFeedback: () -> Unit,
    onUpdateTeamDetails: (String, String, String, () -> Unit) -> Unit,
    onLeaveTeam: (String) -> Unit,
    onDeleteTeam: (StudyTeam) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inviteLink = team.inviteLink()
    val isCreator = team.creatorUid == currentUserId
    val canEditTeam = isCreator || isAdmin

    var isEditing by remember(team.id) { mutableStateOf(false) }
    var editedName by remember(team.id, team.name) { mutableStateOf(team.name) }
    var editedDesc by remember(team.id, team.description) { mutableStateOf(team.description) }
    var editError by remember(team.id) { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
        ) {
            if (isEditing && canEditTeam) {
                Text(
                    text = stringResource(R.string.teams_edit_details),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = editedName,
                    onValueChange = {
                        if (it.length <= ContentModerationValidator.MAX_TEAM_NAME) {
                            editedName = it
                            editError = null
                        }
                    },
                    label = { Text(stringResource(R.string.teams_create_name_hint)) },
                    singleLine = true,
                    supportingText = { Text("${editedName.trim().length}/${ContentModerationValidator.MAX_TEAM_NAME}") },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_team_name_input")
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = editedDesc,
                    onValueChange = {
                        if (it.length <= ContentModerationValidator.MAX_TEAM_DESC) {
                            editedDesc = it
                            editError = null
                        }
                    },
                    label = { Text(stringResource(R.string.teams_create_desc_hint)) },
                    singleLine = true,
                    supportingText = { Text("${editedDesc.trim().length}/${ContentModerationValidator.MAX_TEAM_DESC}") },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_team_desc_input")
                )

                if (editError != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = editError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            editedName = team.name
                            editedDesc = team.description
                            editError = null
                            isEditing = false
                        },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cancel_edit_team_button")
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }

                    Button(
                        onClick = {
                            val nameRes = ContentModerationValidator.validateTeamName(editedName)
                            if (nameRes is ContentModerationValidator.ValidationResult.Invalid) {
                                editError = nameRes.reason
                                return@Button
                            }
                            val descRes = ContentModerationValidator.validateTeamDescription(editedDesc)
                            if (descRes is ContentModerationValidator.ValidationResult.Invalid) {
                                editError = descRes.reason
                                return@Button
                            }
                            onUpdateTeamDetails(team.id, editedName, editedDesc) {
                                isEditing = false
                            }
                        },
                        enabled = !isBusy,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_team_details_button")
                    ) {
                        Text(stringResource(R.string.teams_save_details))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = team.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (team.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = team.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (canEditTeam) {
                        IconButton(
                            onClick = {
                                editedName = team.name
                                editedDesc = team.description
                                editError = null
                                isEditing = true
                            },
                            modifier = Modifier.testTag("edit_team_details_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.teams_edit_details),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "INVITE CODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = team.inviteCode,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 3.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = inviteLink,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("tick.sh team invite", inviteLink))
                        onCopiedFeedback()
                    },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_invite_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.teams_copy_link))
                }

                Button(
                    onClick = {
                        val shareText = "Join \"${team.name}\" on tick.sh:\n$inviteLink\nCode: ${team.inviteCode}"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share team invite"))
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("share_invite_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.teams_share_link))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            if (isCreator || isAdmin) {
                OutlinedButton(
                    onClick = {
                        onDeleteTeam(team)
                        onDismiss()
                    },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_team_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.teams_delete_button),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {
                        onLeaveTeam(team.id)
                        onDismiss()
                    },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("leave_team_button")
                ) {
                    Text(
                        text = stringResource(R.string.teams_leave_button),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminModerationSheet(
    viewerIsOwner: Boolean,
    globalMembers: List<PublicProfile>,
    bannedMembers: List<PublicProfile>,
    allTeams: List<StudyTeam>,
    onDismiss: () -> Unit,
    onUnban: (String) -> Unit,
    onRevokeAdmin: (String) -> Unit,
    onDeleteTeam: (StudyTeam) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) }
    val adminsList = remember(globalMembers) { globalMembers.filter { it.badge == BADGE_ADMIN } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = stringResource(R.string.teams_admin_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to "Admins (${adminsList.size})",
                    1 to "Banned (${bannedMembers.size})",
                    2 to "Teams (${allTeams.size})"
                ).forEach { (idx, title) ->
                    val selected = tab == idx
                    Surface(
                        onClick = { tab = idx },
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (tab) {
                    0 -> {
                        if (adminsList.isEmpty()) {
                            item {
                                Text(
                                    text = "No appointed admins yet. Tap any member in a team to appoint an admin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(adminsList, key = { it.uid }) { admin ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            MemberAvatar(
                                                photoUrl = admin.photoUrl,
                                                initial = admin.initialLetter(),
                                                badge = admin.badge,
                                                size = 32.dp
                                            )
                                            Text(
                                                text = admin.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            RoleSymbolBadge(badge = admin.badge)
                                        }
                                        if (viewerIsOwner) {
                                            TextButton(onClick = { onRevokeAdmin(admin.uid) }) {
                                                Text("Revoke", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (bannedMembers.isEmpty()) {
                            item {
                                Text(
                                    text = "No banned users.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(bannedMembers, key = { it.uid }) { user ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = user.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = user.uid.take(12),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { onUnban(user.uid) }) {
                                            Text("Unban", color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (allTeams.isEmpty()) {
                            item {
                                Text(
                                    text = "No custom teams created yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(allTeams, key = { it.id }) { team ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = team.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${team.memberUids.size} members · ${team.inviteCode}",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { onDeleteTeam(team) }) {
                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
