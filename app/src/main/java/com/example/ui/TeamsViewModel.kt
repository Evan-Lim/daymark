package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.APP_OWNER_EMAIL
import com.example.data.AdminRecord
import com.example.data.GLOBAL_TEAM_ID
import com.example.data.LocalDay
import com.example.data.PublicProfile
import com.example.data.ReminderPreferencesRepository
import com.example.data.SimulatedStudyEngine
import com.example.data.StudyTeam
import com.example.data.TeamPeriod
import com.example.data.TeamsRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TEAMS_VM_TAG = "TeamsViewModel"

data class TeamsUiState(
    val currentUserId: String = "",
    val isAppOwner: Boolean = false,
    val isAdmin: Boolean = false,
    val myProfile: PublicProfile? = null,
    val globalMembers: List<PublicProfile> = emptyList(),
    val simulatedMembers: List<PublicProfile> = emptyList(),
    val showSimulatedLeaderboard: Boolean = true,
    val myTeams: List<StudyTeam> = emptyList(),
    val activeAdmins: List<AdminRecord> = emptyList(),
    val bannedMembers: List<PublicProfile> = emptyList(),
    val allTeamsForAdmin: List<StudyTeam> = emptyList(),
    val selectedTeamId: String? = null,
    val selectedPeriod: TeamPeriod = TeamPeriod.TODAY,
    val selectedDateIso: String = LocalDay.today(),
    val todayIso: String = LocalDay.today(),
    val nowMillis: Long = System.currentTimeMillis(),
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedTeam: StudyTeam?
        get() = if (selectedTeamId == null || selectedTeamId == GLOBAL_TEAM_ID) null
        else myTeams.firstOrNull { it.id == selectedTeamId }
            ?: allTeamsForAdmin.firstOrNull { it.id == selectedTeamId }

    val isGlobalSelected: Boolean
        get() = selectedTeamId == GLOBAL_TEAM_ID

    val isBanned: Boolean
        get() = myProfile?.banned == true

    fun membersForTeam(teamId: String): List<PublicProfile> {
        val base = if (teamId == GLOBAL_TEAM_ID) {
            if (showSimulatedLeaderboard) globalMembers + simulatedMembers else globalMembers
        } else {
            val team = myTeams.firstOrNull { it.id == teamId }
                ?: allTeamsForAdmin.firstOrNull { it.id == teamId }
            val uidSet = team?.memberUids?.toSet() ?: emptySet()
            globalMembers.filter { it.uid in uidSet }
        }
        val includeLiveTiebreak = selectedPeriod != TeamPeriod.TODAY || selectedDateIso == todayIso
        return base.sortedWith(
            compareByDescending<PublicProfile> {
                it.studySecondsForPeriod(selectedPeriod, selectedDateIso, todayIso, nowMillis)
            }.thenByDescending {
                includeLiveTiebreak && it.studying && !it.banned
            }.thenBy { it.displayName.lowercase() }
        )
    }

    fun leaderSecondsForTeam(teamId: String): Long {
        return membersForTeam(teamId).maxOfOrNull {
            it.studySecondsForPeriod(selectedPeriod, selectedDateIso, todayIso, nowMillis)
        } ?: 0L
    }

    fun activeStudiersCount(teamId: String): Int {
        return membersForTeam(teamId).count { it.studying && !it.banned }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TeamsViewModel(
    private val currentUserId: String,
    userEmail: String,
    isEmailVerified: Boolean,
    private val repository: TeamsRepository,
    private val prefsRepository: ReminderPreferencesRepository
) : ViewModel() {

    private val isAppOwner: Boolean =
        userEmail.equals(APP_OWNER_EMAIL, ignoreCase = true) && isEmailVerified

    private val _selectedTeamId = MutableStateFlow<String?>(null)
    private val _selectedPeriod = MutableStateFlow(TeamPeriod.TODAY)
    private val _selectedDateIso = MutableStateFlow(LocalDay.today())
    private val _isBusy = MutableStateFlow(false)
    private val _feedbackMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private var lastSyncedSignature: String? = null

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    private val myProfileFlow = repository.observeMyPublicProfile(currentUserId)
        .catch { err -> handleFlowError("myProfile", err); emit(null) }

    private val globalMembersFlow = repository.observeGlobalPublicProfiles()
        .catch { err -> handleFlowError("globalMembers", err); emit(emptyList()) }

    private val myTeamsFlow = repository.observeMyTeams(currentUserId)
        .catch { err -> handleFlowError("myTeams", err); emit(emptyList()) }

    private val activeAdminsFlow = repository.observeActiveAdmins()
        .catch { err -> handleFlowError("admins", err); emit(emptyList()) }

    private val isAdminFlow = activeAdminsFlow.map { admins ->
        isAppOwner || admins.any { it.uid == currentUserId && it.active }
    }

    private val bannedMembersFlow = isAdminFlow.flatMapLatest { admin ->
        if (admin) {
            repository.observeBannedProfiles()
                .catch { err -> handleFlowError("banned", err); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }

    private val allTeamsAdminFlow = isAdminFlow.flatMapLatest { admin ->
        if (admin) {
            repository.observeAllTeamsForAdmin()
                .catch { err -> handleFlowError("allTeams", err); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }

    private data class CoreStreams(
        val myProfile: PublicProfile?,
        val globalMembers: List<PublicProfile>,
        val myTeams: List<StudyTeam>,
        val activeAdmins: List<AdminRecord>
    )

    private data class AdminStreams(
        val isAdmin: Boolean,
        val bannedMembers: List<PublicProfile>,
        val allTeams: List<StudyTeam>
    )

    private data class NavigationState(
        val selectedTeamId: String?,
        val selectedPeriod: TeamPeriod,
        val selectedDateIso: String
    )

    private data class FeedbackState(
        val isBusy: Boolean,
        val feedback: String?,
        val error: String?,
        val showSimulatedLeaderboard: Boolean
    )

    private val coreStreamsFlow = combine(
        myProfileFlow,
        globalMembersFlow,
        myTeamsFlow,
        activeAdminsFlow
    ) { myProfile, globalMembers, myTeams, activeAdmins ->
        CoreStreams(myProfile, globalMembers, myTeams, activeAdmins)
    }

    private val adminStreamsFlow = combine(
        isAdminFlow,
        bannedMembersFlow,
        allTeamsAdminFlow
    ) { isAdmin, banned, allTeams ->
        AdminStreams(isAdmin, banned, allTeams)
    }

    private val navigationFlow = combine(
        _selectedTeamId,
        _selectedPeriod,
        _selectedDateIso
    ) { teamId, period, dateIso ->
        NavigationState(teamId, period, dateIso)
    }

    private val showSimulatedFlow = prefsRepository.preferencesFlow
        .map { it.showSimulatedLeaderboard }
        .catch { emit(true) }

    private val feedbackFlow = combine(
        _isBusy,
        _feedbackMessage,
        _errorMessage,
        showSimulatedFlow
    ) { busy, feedback, error, showSim ->
        FeedbackState(busy, feedback, error, showSim)
    }

    val uiState: StateFlow<TeamsUiState> = combine(
        coreStreamsFlow,
        adminStreamsFlow,
        navigationFlow,
        feedbackFlow,
        tickerFlow
    ) { core, admin, nav, fb, nowMs ->
        val todayIso = LocalDay.studyDateForMillis(nowMs)
        val simulated = if (fb.showSimulatedLeaderboard) {
            SimulatedStudyEngine.buildProfiles(todayIso, nowMs)
        } else {
            emptyList()
        }
        TeamsUiState(
            currentUserId = currentUserId,
            isAppOwner = isAppOwner,
            isAdmin = admin.isAdmin,
            myProfile = core.myProfile,
            globalMembers = core.globalMembers,
            simulatedMembers = simulated,
            showSimulatedLeaderboard = fb.showSimulatedLeaderboard,
            myTeams = core.myTeams,
            activeAdmins = core.activeAdmins,
            bannedMembers = admin.bannedMembers,
            allTeamsForAdmin = admin.allTeams,
            selectedTeamId = nav.selectedTeamId,
            selectedPeriod = nav.selectedPeriod,
            selectedDateIso = nav.selectedDateIso,
            todayIso = todayIso,
            nowMillis = nowMs,
            isBusy = fb.isBusy,
            feedbackMessage = fb.feedback,
            errorMessage = fb.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TeamsUiState(
            currentUserId = currentUserId,
            isAppOwner = isAppOwner,
            isAdmin = isAppOwner
        )
    )

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                if (user.uid == currentUserId) {
                    repository.ensurePublicProfile(user)
                }
            }
        }
    }

    fun syncMyStudyStatus(
        studying: Boolean,
        activeSessionStartMillis: Long?,
        todayStudyDate: String,
        loggedTodaySeconds: Long,
        recentDailySeconds: Map<String, Long>
    ) {
        val signature = "$studying|${activeSessionStartMillis ?: 0}|$todayStudyDate|$loggedTodaySeconds|${recentDailySeconds.entries.sortedBy { it.key }.joinToString(",")}"
        if (signature == lastSyncedSignature) return
        lastSyncedSignature = signature

        viewModelScope.launch {
            repository.syncStudyStatus(
                userId = currentUserId,
                studying = studying,
                activeSessionStartMillis = activeSessionStartMillis,
                todayStudyDate = todayStudyDate,
                todayStudySeconds = loggedTodaySeconds,
                recentDailySeconds = recentDailySeconds
            )
        }
    }

    fun openTeam(teamId: String) {
        _selectedTeamId.value = teamId
        _selectedPeriod.value = TeamPeriod.TODAY
        _selectedDateIso.value = LocalDay.today()
    }

    fun closeTeamDetail() {
        _selectedTeamId.value = null
    }

    fun setPeriod(period: TeamPeriod) {
        _selectedPeriod.value = period
        if (period == TeamPeriod.TODAY) {
            _selectedDateIso.value = LocalDay.today()
        }
    }

    fun stepSelectedDate(deltaDays: Int) {
        val today = LocalDay.today()
        val earliest = LocalDay.plusDays(today, -6)
        val next = LocalDay.plusDays(_selectedDateIso.value, deltaDays)
        if (next in earliest..today) {
            _selectedDateIso.value = next
        }
    }

    fun jumpSelectedDateToToday() {
        _selectedDateIso.value = LocalDay.today()
    }

    fun toggleSimulatedLeaderboard() {
        viewModelScope.launch {
            val next = !uiState.value.showSimulatedLeaderboard
            prefsRepository.setShowSimulatedLeaderboard(next)
            _feedbackMessage.value = if (next) {
                "Study partners shown"
            } else {
                "Showing real members only"
            }
        }
    }

    fun updateMyPublicIdentity(displayName: String, bio: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            repository.updateMyPublicIdentity(currentUserId, displayName, bio)
                .onSuccess {
                    _feedbackMessage.value = "Public profile updated"
                    onSuccess()
                }
                .onFailure { err ->
                    _errorMessage.value = err.message ?: "Unable to update profile"
                }
            _isBusy.value = false
        }
    }

    fun createCustomTeam(name: String, description: String, onCreated: (StudyTeam) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val current = uiState.value
            val createdByMeCount = current.myTeams.count { it.creatorUid == currentUserId }
            repository.createCustomTeam(
                userId = currentUserId,
                name = name,
                description = description,
                existingCreatedCount = createdByMeCount,
                isAdminOrOwner = current.isAdmin
            ).onSuccess { team ->
                _selectedTeamId.value = team.id
                _feedbackMessage.value = "Team created"
                onCreated(team)
            }.onFailure { err ->
                _errorMessage.value = err.message ?: "Unable to create team"
            }
            _isBusy.value = false
        }
    }

    fun updateTeamDetails(
        teamId: String,
        name: String,
        description: String,
        onUpdated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            repository.updateTeamDetails(teamId, name, description)
                .onSuccess {
                    _feedbackMessage.value = "Team updated"
                    onUpdated()
                }
                .onFailure { err ->
                    _errorMessage.value = err.message ?: "Unable to update team"
                }
            _isBusy.value = false
        }
    }

    fun joinTeamByInvite(rawCodeOrLink: String, onJoined: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            repository.joinTeamByInvite(currentUserId, rawCodeOrLink)
                .onSuccess { teamId ->
                    _selectedTeamId.value = teamId
                    _feedbackMessage.value = "Joined team"
                    onJoined()
                }
                .onFailure { err ->
                    _errorMessage.value = err.message ?: "Unable to join team"
                }
            _isBusy.value = false
        }
    }

    fun leaveTeam(teamId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.leaveTeam(currentUserId, teamId)
                .onSuccess {
                    if (_selectedTeamId.value == teamId) {
                        _selectedTeamId.value = null
                    }
                    _feedbackMessage.value = "Left team"
                }
                .onFailure { err ->
                    _errorMessage.value = err.message ?: "Unable to leave team"
                }
            _isBusy.value = false
        }
    }

    fun kickMember(teamId: String, targetUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.kickMemberFromTeam(teamId, targetUid)
                .onSuccess { _feedbackMessage.value = "Member removed from team" }
                .onFailure { err -> _errorMessage.value = err.message ?: "Unable to remove member" }
            _isBusy.value = false
        }
    }

    fun deleteTeam(team: StudyTeam) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteTeam(team)
                .onSuccess {
                    if (_selectedTeamId.value == team.id) {
                        _selectedTeamId.value = null
                    }
                    _feedbackMessage.value = "Team deleted"
                }
                .onFailure { err -> _errorMessage.value = err.message ?: "Unable to delete team" }
            _isBusy.value = false
        }
    }

    fun moderateResetProfile(targetUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.moderateResetProfile(targetUid)
                .onSuccess { _feedbackMessage.value = "Profile name and bio reset" }
                .onFailure { err -> _errorMessage.value = err.message ?: "Moderation action failed" }
            _isBusy.value = false
        }
    }

    fun moderateSetBanned(targetUid: String, banned: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.moderateSetBanned(targetUid, banned)
                .onSuccess {
                    _feedbackMessage.value = if (banned) "User banned from Teams" else "User unbanned"
                }
                .onFailure { err -> _errorMessage.value = err.message ?: "Moderation action failed" }
            _isBusy.value = false
        }
    }

    fun ownerSetAdminRole(targetUid: String, appoint: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.ownerSetAdminRole(targetUid, appoint)
                .onSuccess {
                    _feedbackMessage.value = if (appoint) "Admin appointed" else "Admin revoked"
                }
                .onFailure { err -> _errorMessage.value = err.message ?: "Role update failed" }
            _isBusy.value = false
        }
    }

    fun dismissFeedback() {
        _feedbackMessage.value = null
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    private fun handleFlowError(source: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TEAMS_VM_TAG, "Error observing $source", firestoreError ?: error)
    }
}
