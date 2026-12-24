/**
 * Main reactive application controller for tick.sh (Static Web & Windows Desktop).
 */
import {
  APP_OWNER_EMAIL,
  GLOBAL_TEAM_ID,
  FIREBASE_PROJECT_ID,
  signInWithGoogle,
  completeRedirectSignInIfPending,
  signOutGoogle,
  subscribeAuth,
} from './firebase-config.js';
import {
  ensureUserAndPublicProfiles,
  observeTasks,
  observeSessions,
  observeExams,
  observeMyPublicProfile,
  observeGlobalPublicProfiles,
  observeBannedProfiles,
  observeActiveAdmins,
  observeMyTeams,
  observeAllTeamsForAdmin,
  syncStudyStatus,
  logFocusSession,
  updateFocusSession,
  deleteFocusSession,
  createTask,
  updateTask,
  toggleTaskCompletion,
  moveTaskToDate,
  deleteTask,
  restoreTask,
  createExam,
  updateExam,
  deleteExam,
  updateMyPublicIdentity,
  createCustomTeam,
  updateTeamDetails,
  joinTeamByInvite,
  leaveTeam,
  kickMemberFromTeam,
  deleteTeam,
  moderateResetProfile,
  moderateSetBanned,
  ownerSetAdminRole,
} from './cloud-repo.js';
import {
  today,
  parseYmd,
  plusDays,
  weekStartIso,
  formatClockHms,
  formatDurationHms,
  formatStatHms,
  formatLiveSessionPill,
  percentOfDayLeft,
  studyDateForMillis,
  studyDayStartMillis,
} from './local-day.js';
import { buildSimulatedProfiles } from './simulated-engine.js';
import { extractInviteCode } from './moderation.js';
import { h, icons, createAvatar, showToast, copyText } from './ui-helpers.js';
import {
  computeDerivedFocusData,
  renderFocusView,
  renderStatsView,
  renderTimelineView,
} from './views-focus-stats.js';
import { renderTeamsView, getRankedTeamMembers } from './views-teams.js';
import {
  openTaskComposerModal,
  openExamsModal,
  openSessionModal,
  openHistoryModal,
  openPublicProfileModal,
  openTeamFormModal,
  openJoinTeamModal,
  openMemberActionsModal,
  openModerationModal,
  openAccountModal,
  closeModal,
} from './modals.js';

const SIM_PREF_KEY = 'ticksh_show_simulated_partners';

function loadSimPref() {
  try {
    const raw = localStorage.getItem(SIM_PREF_KEY);
    return raw === null ? true : raw === 'true';
  } catch (_e) {
    return true;
  }
}

function saveSimPref(val) {
  try {
    localStorage.setItem(SIM_PREF_KEY, String(Boolean(val)));
  } catch (_e) {}
}

function detectPendingInviteCode() {
  try {
    const params = new URLSearchParams(window.location.search);
    const qJoin = params.get('join');
    if (qJoin) return extractInviteCode(qJoin);
    if (window.location.pathname.toLowerCase().includes('/join/')) {
      return extractInviteCode(window.location.pathname);
    }
    if (window.location.hash.toLowerCase().includes('join=')) {
      return extractInviteCode(window.location.hash);
    }
  } catch (_e) {}
  return null;
}

const initialToday = today();
const [initY, initM] = parseYmd(initialToday);

const state = {
  authReady: false,
  user: null,
  authError: null,
  authBusy: false,

  activeTab: 'FOCUS', // FOCUS | STATS | TIMELINE | TEAMS
  nowMillis: Date.now(),
  todayIso: initialToday,

  // Private cloud data
  tasks: [],
  sessions: [],
  exams: [],
  sessionsLoaded: false,

  // Live studying state (synced bidirectionally with /publicProfiles/{uid})
  isStudying: false,
  activeSessionStartMillis: null,
  timerBusy: false,
  profileHydrated: false,

  // Stats / Timeline selection
  statsPeriod: 'MONTHLY',
  selectedDateIso: initialToday,
  selectedMonthYear: [initY, initM],
  selectedWeekStartIso: weekStartIso(initialToday),

  // Teams & moderation
  isAppOwner: false,
  isAdmin: false,
  myProfile: null,
  globalMembers: [],
  simulatedMembers: buildSimulatedProfiles(initialToday, Date.now()),
  showSimulatedLeaderboard: loadSimPref(),
  myTeams: [],
  activeAdmins: [],
  bannedMembers: [],
  allTeamsForAdmin: [],
  selectedTeamId: null,
  teamPeriod: 'TODAY',
  teamSelectedDateIso: initialToday,

  pendingInviteCode: detectPendingInviteCode(),
};

let unsubscribers = [];
let adminUnsubscribers = [];
let lastSyncedTotalsSignature = '';
let localTimerActionAt = 0;

function clearSubscriptions() {
  for (const unsub of unsubscribers) {
    try { unsub(); } catch (_e) {}
  }
  unsubscribers = [];
  clearAdminSubscriptions();
}

function clearAdminSubscriptions() {
  for (const unsub of adminUnsubscribers) {
    try { unsub(); } catch (_e) {}
  }
  adminUnsubscribers = [];
}

function applyThemeAndTitle() {
  const dark = Boolean(state.user && state.isStudying);
  document.body.classList.toggle('studying-dark', dark);
  const meta = document.getElementById('meta-theme-color');
  if (meta) meta.setAttribute('content', dark ? '#161715' : '#FAF8F4');

  if (dark && state.activeSessionStartMillis) {
    const elapsed = Math.max(0, Math.floor((state.nowMillis - state.activeSessionStartMillis) / 1000));
    document.title = `● ${formatDurationHms(elapsed)} · tick.sh`;
  } else {
    document.title = 'tick.sh — Focus & Study Tracker';
  }
}

async function syncTotalsToPublicProfileIfNeeded() {
  if (!state.user || !state.profileHydrated || !state.sessionsLoaded || state.timerBusy) return;
  if (state.myProfile && state.myProfile.banned) return;
  const derived = computeDerivedFocusData(state, Date.now());
  const sig = `${state.todayIso}|${derived.loggedTodaySec}|${Object.entries(derived.recentDailyTotals).sort().join(',')}`;
  if (sig === lastSyncedTotalsSignature) return;

  // Check if public profile already matches these logged totals
  const p = state.myProfile;
  if (
    p &&
    p.todayStudyDate === state.todayIso &&
    p.todayStudySeconds === derived.loggedTodaySec &&
    JSON.stringify(p.recentDailySeconds || {}) === JSON.stringify(derived.recentDailyTotals)
  ) {
    lastSyncedTotalsSignature = sig;
    return;
  }

  lastSyncedTotalsSignature = sig;
  try {
    await syncStudyStatus(state.user.uid, {
      studying: state.isStudying,
      activeSessionStartMillis: state.activeSessionStartMillis,
      todayStudyDate: state.todayIso,
      todayStudySeconds: derived.loggedTodaySec,
      recentDailySeconds: derived.recentDailyTotals,
    });
  } catch (_err) {
    // Non-fatal
  }
}

function setupAdminListenersIfNeeded() {
  const nowAdmin =
    state.isAppOwner ||
    state.activeAdmins.some((a) => state.user && a.uid === state.user.uid && a.active);
  if (nowAdmin === state.isAdmin && (nowAdmin ? adminUnsubscribers.length > 0 : adminUnsubscribers.length === 0)) {
    return;
  }
  state.isAdmin = nowAdmin;
  clearAdminSubscriptions();
  if (nowAdmin) {
    adminUnsubscribers.push(
      observeBannedProfiles(
        (list) => {
          state.bannedMembers = list;
          renderApp();
        },
        () => {},
      ),
      observeAllTeamsForAdmin(
        (list) => {
          state.allTeamsForAdmin = list;
          renderApp();
        },
        () => {},
      ),
    );
  } else {
    state.bannedMembers = [];
    state.allTeamsForAdmin = [];
  }
}

async function attachUserListeners(user) {
  clearSubscriptions();
  state.isAppOwner =
    typeof user.email === 'string' &&
    user.email.toLowerCase() === APP_OWNER_EMAIL.toLowerCase() &&
    Boolean(user.emailVerified);
  state.isAdmin = state.isAppOwner;
  state.profileHydrated = false;
  state.sessionsLoaded = false;
  lastSyncedTotalsSignature = '';

  try {
    await ensureUserAndPublicProfiles(user);
  } catch (err) {
    console.error('ensureUserAndPublicProfiles failed:', err);
    showToast(err.message || 'Unable to initialize cloud profile');
  }

  // Re-check user didn't sign out during bootstrap
  if (!state.user || state.user.uid !== user.uid) return;

  unsubscribers.push(
    observeTasks(
      user.uid,
      (tasks) => {
        state.tasks = tasks;
        renderApp();
      },
      (err) => showToast(err.message || 'Error syncing tasks'),
    ),
    observeSessions(
      user.uid,
      (sessions) => {
        state.sessions = sessions;
        state.sessionsLoaded = true;
        renderApp();
        syncTotalsToPublicProfileIfNeeded();
      },
      (err) => showToast(err.message || 'Error syncing sessions'),
    ),
    observeExams(
      user.uid,
      (exams) => {
        state.exams = exams;
        renderApp();
      },
      (err) => showToast(err.message || 'Error syncing exams'),
    ),
    observeMyPublicProfile(
      user.uid,
      (profile) => {
        state.myProfile = profile;
        state.profileHydrated = true;
        // Bidirectional live studying sync: adopt remote changes from Android or other tabs/Windows
        if (profile && !state.timerBusy && Date.now() - localTimerActionAt > 1200) {
          const remoteStudying = Boolean(profile.studying && profile.activeSessionStartMillis && !profile.banned);
          const remoteStart = remoteStudying ? profile.activeSessionStartMillis : null;
          if (state.isStudying !== remoteStudying || state.activeSessionStartMillis !== remoteStart) {
            state.isStudying = remoteStudying;
            state.activeSessionStartMillis = remoteStart;
            applyThemeAndTitle();
          }
        }
        renderApp();
        syncTotalsToPublicProfileIfNeeded();
      },
      (err) => console.warn('myProfile listener error:', err),
    ),
    observeGlobalPublicProfiles(
      (members) => {
        state.globalMembers = members;
        renderApp();
      },
      (err) => console.warn('globalProfiles listener error:', err),
    ),
    observeMyTeams(
      user.uid,
      (teams) => {
        state.myTeams = teams;
        renderApp();
      },
      (err) => console.warn('myTeams listener error:', err),
    ),
    observeActiveAdmins(
      (admins) => {
        state.activeAdmins = admins;
        setupAdminListenersIfNeeded();
        renderApp();
      },
      () => {},
    ),
  );

  setupAdminListenersIfNeeded();

  // Handle pending invite code from URL (?join=CODE)
  if (state.pendingInviteCode) {
    const code = state.pendingInviteCode;
    state.pendingInviteCode = null;
    state.activeTab = 'TEAMS';
    renderApp();
    actions.openJoinTeamModal(code);
  }
}

// --- Actions ---
const actions = {
  setTab(tab) {
    state.activeTab = tab;
    renderApp();
  },

  async toggleTimer() {
    if (!state.user || state.timerBusy) return;
    if (state.myProfile && state.myProfile.banned) {
      showToast('Public profile is restricted; timer sync disabled.');
      return;
    }
    state.timerBusy = true;
    localTimerActionAt = Date.now();
    const uid = state.user.uid;
    const nowMs = Date.now();
    const curToday = studyDateForMillis(nowMs);
    state.todayIso = curToday;

    try {
      if (!state.isStudying) {
        // START STUDYING
        state.isStudying = true;
        state.activeSessionStartMillis = nowMs;
        applyThemeAndTitle();
        renderApp();

        const derived = computeDerivedFocusData(state, nowMs);
        await syncStudyStatus(uid, {
          studying: true,
          activeSessionStartMillis: nowMs,
          todayStudyDate: curToday,
          todayStudySeconds: derived.loggedTodaySec,
          recentDailySeconds: derived.recentDailyTotals,
        });
      } else {
        // STOP & SAVE
        const startMs = state.activeSessionStartMillis;
        state.isStudying = false;
        state.activeSessionStartMillis = null;
        applyThemeAndTitle();
        renderApp();

        let extraTodaySec = 0;
        if (startMs && nowMs - startMs >= 1000) {
          await logFocusSession(uid, {
            startTimeMillis: startMs,
            endTimeMillis: nowMs,
            label: 'Focus session',
            note: '',
            manual: false,
          });
          const todayStartMs = studyDayStartMillis(curToday);
          extraTodaySec = Math.max(0, Math.floor((nowMs - Math.max(startMs, todayStartMs)) / 1000));
        }

        const derived = computeDerivedFocusData(state, nowMs);
        const updatedTodaySec = derived.loggedTodaySec + extraTodaySec;
        const updatedRecent = { ...derived.recentDailyTotals };
        if (updatedTodaySec > 0) updatedRecent[curToday] = Math.max(updatedRecent[curToday] || 0, updatedTodaySec);

        await syncStudyStatus(uid, {
          studying: false,
          activeSessionStartMillis: null,
          todayStudyDate: curToday,
          todayStudySeconds: updatedTodaySec,
          recentDailySeconds: updatedRecent,
        });
        showToast('Focus session saved & synced');
      }
    } catch (err) {
      showToast(err.message || 'Timer sync failed');
    } finally {
      state.timerBusy = false;
      localTimerActionAt = Date.now();
      renderApp();
    }
  },

  async quickAddTask(title) {
    if (!state.user) return;
    try {
      await createTask(state.user.uid, { title, note: '', dueDate: state.todayIso });
    } catch (err) {
      showToast(err.message || 'Unable to add task');
    }
  },

  openTaskModal(editingTask) {
    openTaskComposerModal(editingTask, state.todayIso, {
      onSave: async ({ id, title, note, dueDate }) => {
        try {
          if (id) {
            await updateTask(state.user.uid, id, { title, note, dueDate });
          } else {
            await createTask(state.user.uid, { title, note, dueDate });
          }
        } catch (err) {
          showToast(err.message || 'Unable to save task');
        }
      },
      onDelete: async (task) => actions.deleteTask(task),
    });
  },

  async toggleTask(task) {
    try {
      await toggleTaskCompletion(state.user.uid, task);
    } catch (err) {
      showToast(err.message || 'Unable to update task');
    }
  },

  async moveTaskToToday(task) {
    try {
      await moveTaskToDate(state.user.uid, task.id, state.todayIso);
      showToast('Moved to today');
    } catch (err) {
      showToast(err.message || 'Unable to reschedule task');
    }
  },

  async moveAllOverdueToToday() {
    const overdue = state.tasks.filter((t) => !t.completed && t.dueDate < state.todayIso);
    try {
      await Promise.all(overdue.map((t) => moveTaskToDate(state.user.uid, t.id, state.todayIso)));
      showToast(`Moved ${overdue.length} task(s) to today`);
    } catch (err) {
      showToast(err.message || 'Unable to reschedule overdue tasks');
    }
  },

  async deleteTask(task) {
    try {
      await deleteTask(state.user.uid, task.id);
      showToast('Task deleted', {
        actionLabel: 'Undo',
        onAction: async () => {
          try {
            await restoreTask(state.user.uid, task);
          } catch (_e) {}
        },
      });
    } catch (err) {
      showToast(err.message || 'Unable to delete task');
    }
  },

  openExamsModal() {
    openExamsModal(state, {
      onAdd: async (title, examDate) => {
        try {
          await createExam(state.user.uid, { title, examDate });
          showToast('Exam countdown added');
        } catch (err) {
          showToast(err.message || 'Unable to add exam');
        }
      },
      onDelete: async (exam) => {
        try {
          await deleteExam(state.user.uid, exam.id);
          showToast('Exam deleted');
        } catch (err) {
          showToast(err.message || 'Unable to delete exam');
        }
      },
    });
  },

  openHistoryModal() {
    openHistoryModal(state, async (pastTasks) => {
      try {
        await Promise.all(pastTasks.map((t) => deleteTask(state.user.uid, t.id)));
        showToast('Past history cleared');
      } catch (err) {
        showToast(err.message || 'Unable to clear history');
      }
    });
  },

  // Stats & Timeline
  setStatsPeriod(period) {
    state.statsPeriod = period;
    if (period === 'WEEKLY') {
      state.selectedWeekStartIso = weekStartIso(state.selectedDateIso);
    }
    renderApp();
  },

  selectDate(isoDate) {
    state.selectedDateIso = isoDate;
    const [y, m] = parseYmd(isoDate);
    state.selectedMonthYear = [y, m];
    state.selectedWeekStartIso = weekStartIso(isoDate);
    renderApp();
  },

  stepSelectedDate(deltaDays) {
    actions.selectDate(plusDays(state.selectedDateIso, deltaDays));
  },

  stepMonth(deltaMonths) {
    const [y, m] = state.selectedMonthYear;
    const d = new Date(y, m - 1 + deltaMonths, 1, 12, 0, 0, 0);
    state.selectedMonthYear = [d.getFullYear(), d.getMonth() + 1];
    renderApp();
  },

  stepWeek(deltaWeeks) {
    const nextMon = plusDays(state.selectedWeekStartIso, deltaWeeks * 7);
    state.selectedWeekStartIso = nextMon;
    const weekEnd = plusDays(nextMon, 6);
    if (state.selectedDateIso < nextMon || state.selectedDateIso > weekEnd) {
      const target = state.todayIso >= nextMon && state.todayIso <= weekEnd ? state.todayIso : nextMon;
      state.selectedDateIso = target;
      const [y, m] = parseYmd(target);
      state.selectedMonthYear = [y, m];
    }
    renderApp();
  },

  openTimelineForSelectedDate() {
    state.activeTab = 'TIMELINE';
    renderApp();
  },

  openSessionModal(editingSession) {
    openSessionModal(editingSession, state.selectedDateIso, {
      onSave: async ({ session, studyDate, startTimeMillis, endTimeMillis, label, note }) => {
        try {
          if (session) {
            await updateFocusSession(state.user.uid, session.id, {
              studyDate,
              startTimeMillis,
              endTimeMillis,
              label,
              note,
            });
            showToast('Session updated');
          } else {
            await logFocusSession(state.user.uid, {
              startTimeMillis,
              endTimeMillis,
              label,
              note,
              manual: true,
            });
            showToast('Manual session logged');
          }
        } catch (err) {
          showToast(err.message || 'Unable to save session');
        }
      },
      onDelete: async (session) => {
        try {
          await deleteFocusSession(state.user.uid, session.id);
          showToast('Session deleted', {
            actionLabel: 'Undo',
            onAction: async () => {
              try {
                await logFocusSession(state.user.uid, {
                  startTimeMillis: session.startTimeMillis,
                  endTimeMillis: session.endTimeMillis,
                  label: session.label,
                  note: session.note,
                  manual: session.manual,
                });
              } catch (_e) {}
            },
          });
        } catch (err) {
          showToast(err.message || 'Unable to delete session');
        }
      },
    });
  },

  // Teams
  openTeam(teamId) {
    state.selectedTeamId = teamId;
    state.teamPeriod = 'TODAY';
    state.teamSelectedDateIso = state.todayIso;
    renderApp();
  },

  closeTeamDetail() {
    state.selectedTeamId = null;
    renderApp();
  },

  setTeamPeriod(period) {
    state.teamPeriod = period;
    if (period === 'TODAY') state.teamSelectedDateIso = state.todayIso;
    renderApp();
  },

  stepTeamDate(deltaDays) {
    const earliest = plusDays(state.todayIso, -6);
    const next = plusDays(state.teamSelectedDateIso, deltaDays);
    if (next >= earliest && next <= state.todayIso) {
      state.teamSelectedDateIso = next;
      renderApp();
    }
  },

  toggleSimulatedLeaderboard() {
    state.showSimulatedLeaderboard = !state.showSimulatedLeaderboard;
    saveSimPref(state.showSimulatedLeaderboard);
    showToast(state.showSimulatedLeaderboard ? 'Study partners shown' : 'Showing real members only');
    renderApp();
  },

  openProfileModal() {
    openPublicProfileModal(state.myProfile, state.user && state.user.displayName, async (name, bio) => {
      await updateMyPublicIdentity(state.user.uid, name, bio);
      showToast('Public profile updated');
    });
  },

  openCreateTeamModal() {
    openTeamFormModal(null, async (name, description) => {
      const createdByMeCount = state.myTeams.filter((t) => t.creatorUid === state.user.uid).length;
      const teamId = await createCustomTeam(state.user.uid, {
        name,
        description,
        existingCreatedCount: createdByMeCount,
        isAdminOrOwner: state.isAdmin,
      });
      state.selectedTeamId = teamId;
      showToast('Team created');
      renderApp();
    });
  },

  openEditTeamModal(team) {
    openTeamFormModal(team, async (name, description) => {
      await updateTeamDetails(team.id, name, description);
      showToast('Team updated');
    });
  },

  openJoinTeamModal(initialCode) {
    openJoinTeamModal(initialCode, async (rawCode) => {
      const teamId = await joinTeamByInvite(state.user.uid, rawCode);
      state.selectedTeamId = teamId;
      showToast('Joined team');
      renderApp();
    });
  },

  async copyTeamInvite(team) {
    const shareText = `${window.location.origin}/?join=${team.inviteCode} (Code: ${team.inviteCode})`;
    await copyText(shareText);
    showToast(`Copied invite code ${team.inviteCode}`);
  },

  async leaveTeam(teamId) {
    if (!window.confirm('Leave this team?')) return;
    try {
      await leaveTeam(state.user.uid, teamId);
      state.selectedTeamId = null;
      showToast('Left team');
      renderApp();
    } catch (err) {
      showToast(err.message || 'Unable to leave team');
    }
  },

  async deleteTeam(team) {
    if (!window.confirm(`Delete team "${team.name}" permanently?`)) return;
    try {
      await deleteTeam(team);
      if (state.selectedTeamId === team.id) state.selectedTeamId = null;
      showToast('Team deleted');
      renderApp();
    } catch (err) {
      showToast(err.message || 'Unable to delete team');
    }
  },

  openMemberActionsModal(member, team) {
    openMemberActionsModal(member, team, state, {
      onKick: async (teamId, targetUid) => {
        try {
          await kickMemberFromTeam(teamId, targetUid);
          showToast('Member removed from team');
        } catch (err) {
          showToast(err.message || 'Unable to remove member');
        }
      },
      onResetProfile: async (targetUid) => {
        try {
          await moderateResetProfile(targetUid);
          showToast('Profile name & bio reset');
        } catch (err) {
          showToast(err.message || 'Moderation failed');
        }
      },
      onSetBanned: async (targetUid, banned) => {
        try {
          await moderateSetBanned(targetUid, banned);
          showToast(banned ? 'User banned from Teams' : 'User unbanned');
        } catch (err) {
          showToast(err.message || 'Moderation failed');
        }
      },
      onSetAdmin: async (targetUid, appoint) => {
        try {
          await ownerSetAdminRole(targetUid, appoint);
          showToast(appoint ? 'Admin appointed' : 'Admin revoked');
        } catch (err) {
          showToast(err.message || 'Role update failed');
        }
      },
    });
  },

  openModerationModal() {
    openModerationModal(state, {
      onUnban: async (uid) => {
        try {
          await moderateSetBanned(uid, false);
          showToast('User unbanned');
        } catch (err) {
          showToast(err.message || 'Unable to unban');
        }
      },
      onOpenTeam: (teamId) => actions.openTeam(teamId),
      onDeleteTeam: (team) => actions.deleteTeam(team),
    });
  },

  openAccountModal() {
    openAccountModal(state, {
      onEditProfile: () => actions.openProfileModal(),
      onSignOut: async () => {
        clearSubscriptions();
        await signOutGoogle();
      },
    });
  },
};

// --- Rendering ---

function renderAuthScreen() {
  const errNode = state.authError
    ? h('div', { className: 'auth-error' }, ...state.authError)
    : null;

  return h(
    'div',
    { className: 'auth-screen' },
    h(
      'div',
      { className: 'auth-card' },
      h('div', { className: 'brand-mark-lg' }, '>_'),
      h('div', { className: 'auth-title' }, 'tick.sh'),
      h('div', { className: 'auth-sub' }, 'Calm focus timer, tasks, 5 AM statistics, and live study teams — synced across Android, Web, and Windows.'),
      h(
        'div',
        { className: 'auth-features' },
        h('div', { className: 'auth-feature-row' }, h('span', { className: 'auth-feature-dot' }), 'Exact real-time live studying status sync'),
        h('div', { className: 'auth-feature-row' }, h('span', { className: 'auth-feature-dot' }), 'Automatic dark focus mode while studying'),
        h('div', { className: 'auth-feature-row' }, h('span', { className: 'auth-feature-dot' }), '5:00 AM daily reset · Monthly & Weekly stats'),
      ),
      h(
        'button',
        {
          className: 'btn btn-primary',
          style: { width: '100%', minHeight: '46px' },
          disabled: state.authBusy,
          onClick: async () => {
            state.authBusy = true;
            state.authError = null;
            renderApp();
            try {
              await signInWithGoogle();
            } catch (err) {
              if (err && err.code === 'auth/unauthorized-domain') {
                const host = window.location.hostname;
                state.authError = [
                  h('strong', null, 'One-time Netlify domain setup required:'),
                  h('div', { style: { marginTop: '6px' } }, 'Add ', h('code', null, host), ' to Firebase Console → Authentication → Settings → Authorized domains for project ', h('code', null, FIREBASE_PROJECT_ID), '.'),
                  h(
                    'button',
                    {
                      className: 'btn btn-outline btn-sm',
                      style: { marginTop: '8px' },
                      onClick: async () => {
                        await copyText(host);
                        showToast(`Copied ${host}`);
                      },
                    },
                    `Copy ${host}`,
                  ),
                ];
              } else if (err && err.code !== 'auth/popup-closed-by-user') {
                state.authError = [err.message || 'Sign-in failed. Please try again.'];
              }
            } finally {
              state.authBusy = false;
              renderApp();
            }
          },
        },
        state.authBusy ? 'Signing in...' : 'Continue with Google',
      ),
      errNode,
    ),
  );
}

const NAV_TABS = [
  { id: 'FOCUS', label: 'Focus', icon: icons.focus },
  { id: 'STATS', label: 'Stats', icon: icons.stats },
  { id: 'TIMELINE', label: 'Timeline', icon: icons.timeline },
  { id: 'TEAMS', label: 'Teams', icon: icons.teams },
];

function renderShell() {
  const derived = computeDerivedFocusData(state, state.nowMillis);
  const pubName = (state.myProfile && state.myProfile.displayName) || (state.user && state.user.displayName) || 'Member';
  const photoUrl = (state.user && state.user.photoURL) || null;

  const rail = h(
    'aside',
    { className: 'nav-rail', 'aria-label': 'Main navigation' },
    h(
      'div',
      { className: 'rail-brand' },
      h('div', { className: 'rail-brand-badge' }, '>_'),
      h('div', { className: 'rail-brand-name' }, 'tick.sh'),
    ),
    ...NAV_TABS.map((t) =>
      h(
        'button',
        {
          className: `rail-nav-btn${state.activeTab === t.id ? ' active' : ''}`,
          onClick: () => actions.setTab(t.id),
        },
        t.icon(19),
        h('span', null, t.label),
      ),
    ),
    h('div', { className: 'rail-spacer' }),
    h(
      'button',
      {
        className: `rail-status-pill${state.isStudying ? ' live' : ''}`,
        onClick: () => actions.toggleTimer(),
        title: state.isStudying ? 'Click to stop & save' : 'Click to start studying',
      },
      h(
        'div',
        { className: 'rail-status-top' },
        state.isStudying ? h('span', { className: 'live-dot' }) : null,
        state.isStudying ? 'Studying · Stop' : 'Idle · Start',
      ),
      h(
        'div',
        { className: 'rail-status-time', dataset: { live: 'rail-status-time' } },
        formatDurationHms(derived.totalStudiedTodaySec),
      ),
    ),
    h(
      'button',
      { className: 'rail-account-btn', onClick: () => actions.openAccountModal() },
      createAvatar(photoUrl, pubName, state.isStudying),
      h(
        'div',
        { className: 'rail-account-meta' },
        h('div', { className: 'rail-account-name' }, pubName),
        h('div', { className: 'rail-account-sub' }, 'Synced live'),
      ),
    ),
  );

  let activeView;
  if (state.activeTab === 'FOCUS') activeView = renderFocusView(state, actions);
  else if (state.activeTab === 'STATS') activeView = renderStatsView(state, actions);
  else if (state.activeTab === 'TIMELINE') activeView = renderTimelineView(state, actions);
  else activeView = renderTeamsView(state, actions);

  const bottomBar = h(
    'nav',
    { className: 'bottom-bar', 'aria-label': 'Mobile navigation' },
    ...NAV_TABS.map((t) =>
      h(
        'button',
        {
          className: `bottom-bar-btn${state.activeTab === t.id ? ' active' : ''}`,
          onClick: () => actions.setTab(t.id),
        },
        h('div', { className: 'bottom-icon-pill' }, t.icon(19)),
        h('span', null, t.label),
      ),
    ),
  );

  return h(
    'div',
    { className: 'shell' },
    rail,
    h('main', { className: 'main-content' }, activeView),
    bottomBar,
  );
}

function renderApp() {
  const root = document.getElementById('app');
  if (!root) return;
  applyThemeAndTitle();
  if (!state.authReady) return;
  if (!state.user) {
    closeModal();
    root.replaceChildren(renderAuthScreen());
    return;
  }
  root.replaceChildren(renderShell());
}

// --- Smooth 1-Second In-Place Live Ticker ---
function tickLiveReadouts() {
  const nowMs = Date.now();
  state.nowMillis = nowMs;
  const currentToday = studyDateForMillis(nowMs);
  const rolledOverDay = currentToday !== state.todayIso;
  if (rolledOverDay) {
    state.todayIso = currentToday;
    state.selectedDateIso = currentToday;
    state.teamSelectedDateIso = currentToday;
    const [y, m] = parseYmd(currentToday);
    state.selectedMonthYear = [y, m];
    state.selectedWeekStartIso = weekStartIso(currentToday);
  }

  // Rebuild simulated study partner snapshots every second (sub-ms using cached day blocks)
  if (state.showSimulatedLeaderboard) {
    state.simulatedMembers = buildSimulatedProfiles(state.todayIso, nowMs);
  }

  applyThemeAndTitle();
  if (!state.user) return;
  if (rolledOverDay) {
    renderApp();
    return;
  }

  const derived = computeDerivedFocusData(state, nowMs);

  const clockEl = document.querySelector('[data-live="clock"]');
  if (clockEl) clockEl.textContent = formatClockHms(nowMs);

  const dayLeftEl = document.querySelector('[data-live="day-left"]');
  if (dayLeftEl) dayLeftEl.textContent = `${percentOfDayLeft(nowMs).toFixed(1)}% of day left · 5 AM reset`;

  const todayTotalStr = formatDurationHms(derived.totalStudiedTodaySec);
  const todayTotalEl = document.querySelector('[data-live="today-total"]');
  if (todayTotalEl) todayTotalEl.textContent = todayTotalStr;

  const railTimeEl = document.querySelector('[data-live="rail-status-time"]');
  if (railTimeEl) railTimeEl.textContent = todayTotalStr;

  const sessionEl = document.querySelector('[data-live="session-elapsed"]');
  if (sessionEl && state.isStudying) {
    sessionEl.textContent = `Session ${formatDurationHms(derived.currentSessionSec)}`;
  }

  const statDayEl = document.querySelector('[data-live="stat-day-total"]');
  if (statDayEl) statDayEl.textContent = formatStatHms(derived.totalStudiedTodaySec);

  const tlLiveEl = document.querySelector('[data-live="timeline-live-dur"]');
  if (tlLiveEl && state.isStudying) {
    tlLiveEl.textContent = formatDurationHms(derived.liveTodaySec);
  }

  // Live Teams leaderboard readouts in-place
  if (state.activeTab === 'TEAMS' && state.selectedTeamId) {
    const ranked = getRankedTeamMembers(state, state.selectedTeamId, nowMs);
    const leaderSec = ranked.length > 0 ? ranked[0].seconds : 0;
    for (const r of ranked) {
      const uid = r.member.uid;
      const totEl = document.querySelector(`[data-live-member-total="${CSS.escape(uid)}"]`);
      if (totEl) totEl.textContent = formatDurationHms(r.seconds);
      const pct = leaderSec > 0 ? Math.min(100, Math.round((r.seconds / leaderSec) * 100)) : 0;
      const barEl = document.querySelector(`[data-live-member-bar="${CSS.escape(uid)}"]`);
      if (barEl) barEl.style.width = `${pct}%`;
      const pctEl = document.querySelector(`[data-live-member-pct="${CSS.escape(uid)}"]`);
      if (pctEl) pctEl.textContent = `${pct}%`;
      const pillEl = document.querySelector(`[data-live-member-pill="${CSS.escape(uid)}"]`);
      if (pillEl && r.isLive) {
        const textNode = pillEl.lastChild;
        if (textNode && textNode.nodeType === Node.TEXT_NODE) {
          textNode.nodeValue = formatLiveSessionPill(r.liveSec);
        }
      }
    }
  }
}

// --- Desktop Launcher Heartbeat (only active on localhost Windows .exe) ---
if (window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1') {
  setInterval(() => {
    fetch('/__ping', { method: 'GET', cache: 'no-store' }).catch(() => {});
  }, 4000);
}

// --- Boot ---
completeRedirectSignInIfPending();
subscribeAuth(async (user) => {
  state.authReady = true;
  state.user = user || null;
  if (user) {
    renderApp();
    await attachUserListeners(user);
  } else {
    clearSubscriptions();
    state.isStudying = false;
    state.activeSessionStartMillis = null;
    state.myProfile = null;
    state.tasks = [];
    state.sessions = [];
    state.exams = [];
    state.myTeams = [];
    renderApp();
  }
});

setInterval(tickLiveReadouts, 1000);
