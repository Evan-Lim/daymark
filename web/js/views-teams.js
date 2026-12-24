/**
 * Teams & Global Leaderboard view for tick.sh Web & Windows.
 * Mirrors Android's TeamsScreen.kt: Leaderboard (with 50 deterministic study partners + on/off toggle),
 * Custom Teams (invite code/link, edit, leave, delete), Today/Weekly/Monthly periods,
 * live session pills, 1st-place = 100% proportional bars, and Owner/Admin badges & moderation.
 */
import { h, icons, createAvatar } from './ui-helpers.js';
import { GLOBAL_TEAM_ID } from './firebase-config.js';
import {
  liveSessionSeconds,
  studySecondsForPeriod,
} from './cloud-repo.js';
import { isSimulatedUid } from './simulated-engine.js';
import {
  plusDays,
  weekStartIso,
  formatWeekRangeLabel,
  formatShortDayHeader,
  formatMonthLabel,
  formatDurationHms,
  formatLiveSessionPill,
  parseYmd,
} from './local-day.js';

export function getRankedTeamMembers(state, teamId, nowMs) {
  const todayIso = state.todayIso;
  let base;
  if (teamId === GLOBAL_TEAM_ID) {
    base = state.showSimulatedLeaderboard
      ? [...state.globalMembers, ...state.simulatedMembers]
      : [...state.globalMembers];
  } else {
    const team =
      state.myTeams.find((t) => t.id === teamId) ||
      state.allTeamsForAdmin.find((t) => t.id === teamId);
    const uidSet = new Set((team && team.memberUids) || []);
    base = state.globalMembers.filter((m) => uidSet.has(m.uid));
  }

  const includeLiveTiebreak = state.teamPeriod !== 'TODAY' || state.teamSelectedDateIso === todayIso;
  const enriched = base.map((member) => ({
    member,
    seconds: studySecondsForPeriod(member, state.teamPeriod, state.teamSelectedDateIso, todayIso, nowMs),
    liveSec: liveSessionSeconds(member, nowMs),
    isLive: Boolean(member.studying && !member.banned),
  }));

  enriched.sort((a, b) => {
    if (b.seconds !== a.seconds) return b.seconds - a.seconds;
    if (includeLiveTiebreak && a.isLive !== b.isLive) return a.isLive ? -1 : 1;
    return a.member.displayName.toLowerCase().localeCompare(b.member.displayName.toLowerCase());
  });
  return enriched;
}

function renderRoleBadge(badge) {
  if (badge === 'owner') {
    return h('span', { className: 'chip chip-owner', title: 'App Owner' }, '✦ Owner');
  }
  if (badge === 'admin') {
    return h('span', { className: 'chip chip-primary', title: 'Moderator' }, 'Admin');
  }
  return null;
}

export function renderTeamsView(state, actions) {
  if (state.selectedTeamId) {
    return renderTeamDetailView(state, actions);
  }
  return renderTeamsListView(state, actions);
}

function renderTeamsListView(state, actions) {
  const nowMs = state.nowMillis;
  const globalCombined = state.showSimulatedLeaderboard
    ? [...state.globalMembers, ...state.simulatedMembers]
    : state.globalMembers;
  const globalActive = globalCombined.filter((m) => m.studying && !m.banned).length;

  const header = h(
    'div',
    { className: 'page-header' },
    h(
      'div',
      null,
      h('h1', { className: 'page-title' }, 'Teams'),
      h('div', { className: 'page-subtitle' }, 'Study together in real time'),
    ),
    h(
      'div',
      { className: 'header-actions' },
      state.isAdmin
        ? h(
            'button',
            { className: 'btn btn-outline btn-sm', onClick: () => actions.openModerationModal() },
            icons.shield(14),
            'Mod',
          )
        : null,
      h('button', { className: 'btn btn-outline btn-sm', onClick: () => actions.openProfileModal() }, 'Profile'),
    ),
  );

  const bannedBanner = state.myProfile && state.myProfile.banned
    ? h(
        'div',
        { className: 'card', style: { background: 'var(--error-container)', color: 'var(--on-error-container)', borderColor: 'var(--error)' } },
        'Your public Teams profile is currently restricted by a moderator. Your private Focus timer, tasks, and statistics continue working normally.',
      )
    : null;

  const leaderboardCard = h(
    'button',
    { className: 'team-card', onClick: () => actions.openTeam(GLOBAL_TEAM_ID) },
    h(
      'div',
      null,
      h(
        'div',
        { className: 'team-card-title' },
        'Leaderboard',
        globalActive > 0
          ? h('span', { className: 'chip chip-primary' }, h('span', { className: 'live-dot' }), `${globalActive} studying`)
          : null,
      ),
      h('div', { className: 'team-card-meta' }, `${globalCombined.length} members · Global daily, weekly & monthly`),
    ),
    icons.chevronRight(18),
  );

  const actionRow = h(
    'div',
    { style: { display: 'flex', gap: '8px', flexWrap: 'wrap' } },
    h(
      'button',
      {
        className: 'btn btn-primary',
        style: { flex: '1' },
        disabled: Boolean(state.myProfile && state.myProfile.banned),
        onClick: () => actions.openCreateTeamModal(),
      },
      icons.plus(16),
      'Create team',
    ),
    h(
      'button',
      {
        className: 'btn btn-outline',
        style: { flex: '1' },
        disabled: Boolean(state.myProfile && state.myProfile.banned),
        onClick: () => actions.openJoinTeamModal(''),
      },
      icons.link(16),
      'Join by code',
    ),
  );

  const customTeamCards = state.myTeams.map((team) => {
    const uidSet = new Set(team.memberUids);
    const members = state.globalMembers.filter((m) => uidSet.has(m.uid));
    const liveCount = members.filter((m) => m.studying && !m.banned).length;
    return h(
      'button',
      { className: 'team-card', onClick: () => actions.openTeam(team.id) },
      h(
        'div',
        { style: { minWidth: 0 } },
        h(
          'div',
          { className: 'team-card-title' },
          team.name,
          liveCount > 0
            ? h('span', { className: 'chip chip-primary' }, h('span', { className: 'live-dot' }), `${liveCount} live`)
            : null,
        ),
        h(
          'div',
          { className: 'team-card-meta' },
          `${team.memberUids.length} members · Code ${team.inviteCode}${team.description ? ` · ${team.description}` : ''}`,
        ),
      ),
      icons.chevronRight(18),
    );
  });

  const teamsSection = h(
    'div',
    { style: { display: 'flex', flexDirection: 'column', gap: '8px' } },
    h('div', { className: 'section-label' }, `Your teams (${state.myTeams.length})`),
    customTeamCards.length > 0
      ? customTeamCards
      : h('div', { className: 'card empty-state' }, 'Create a private study team or join one with a 6-character invite code.'),
  );

  return h('div', { className: 'view-container' }, header, bannedBanner, leaderboardCard, actionRow, teamsSection);
}

function renderTeamDetailView(state, actions) {
  const nowMs = state.nowMillis;
  const todayIso = state.todayIso;
  const teamId = state.selectedTeamId;
  const isGlobal = teamId === GLOBAL_TEAM_ID;
  const team = isGlobal
    ? null
    : state.myTeams.find((t) => t.id === teamId) || state.allTeamsForAdmin.find((t) => t.id === teamId);

  if (!isGlobal && !team) {
    actions.closeTeamDetail();
    return renderTeamsListView(state, actions);
  }

  const ranked = getRankedTeamMembers(state, teamId, nowMs);
  const leaderSec = ranked.length > 0 ? ranked[0].seconds : 0;
  const studyingCount = ranked.filter((r) => r.isLive).length;
  const canEditTeam = Boolean(team && (team.creatorUid === state.user.uid || state.isAdmin));
  const isCreator = Boolean(team && team.creatorUid === state.user.uid);

  const subtitleParts = [`${ranked.length} members`, `${studyingCount} studying`];
  if (team && team.description) subtitleParts.push(team.description);

  const header = h(
    'div',
    { className: 'page-header' },
    h(
      'div',
      { style: { display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0, flex: '1' } },
      h(
        'button',
        { className: 'icon-btn icon-btn-bordered', 'aria-label': 'Back to Teams', onClick: () => actions.closeTeamDetail() },
        icons.back(18),
      ),
      h(
        'div',
        { style: { minWidth: 0 } },
        h('h1', { className: 'page-title', style: { fontSize: '19px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' } }, isGlobal ? 'Leaderboard' : team.name),
        h('div', { className: 'page-subtitle', style: { whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' } }, subtitleParts.join(' · ')),
      ),
    ),
    h(
      'div',
      { className: 'header-actions' },
      isGlobal
        ? h(
            'button',
            {
              className: `toggle-pill${state.showSimulatedLeaderboard ? ' on' : ''}`,
              title: 'Toggle simulated study partners on Global Leaderboard',
              onClick: () => actions.toggleSimulatedLeaderboard(),
            },
            icons.users(14),
            state.showSimulatedLeaderboard ? 'Partners ON' : 'Partners OFF',
          )
        : [
            h(
              'button',
              {
                className: 'icon-btn icon-btn-bordered',
                title: `Copy invite code (${team.inviteCode})`,
                'aria-label': 'Copy invite link',
                onClick: () => actions.copyTeamInvite(team),
              },
              icons.link(16),
            ),
            canEditTeam
              ? h(
                  'button',
                  {
                    className: 'icon-btn icon-btn-bordered',
                    title: 'Edit team details',
                    'aria-label': 'Edit team details',
                    onClick: () => actions.openEditTeamModal(team),
                  },
                  icons.edit(16),
                )
              : null,
            !isCreator
              ? h('button', { className: 'btn btn-outline btn-sm', onClick: () => actions.leaveTeam(team.id) }, 'Leave')
              : null,
            canEditTeam
              ? h(
                  'button',
                  {
                    className: 'icon-btn icon-btn-bordered',
                    title: 'Delete team',
                    'aria-label': 'Delete team',
                    onClick: () => actions.deleteTeam(team),
                  },
                  icons.trash(16),
                )
              : null,
          ],
    ),
  );

  const periodSwitch = h(
    'div',
    { className: 'segmented' },
    [
      ['TODAY', 'Today'],
      ['WEEKLY', 'Weekly'],
      ['MONTHLY', 'Monthly'],
    ].map(([key, lbl]) =>
      h(
        'button',
        {
          className: `segmented-btn${state.teamPeriod === key ? ' active' : ''}`,
          onClick: () => actions.setTeamPeriod(key),
        },
        lbl,
      ),
    ),
  );

  // Period date header bar (fixed alignment matching Android v7 fix)
  let rangeBar;
  if (state.teamPeriod === 'TODAY') {
    const earliest = plusDays(todayIso, -6);
    const canPrev = state.teamSelectedDateIso > earliest;
    const canNext = state.teamSelectedDateIso < todayIso;
    const label =
      state.teamSelectedDateIso === todayIso
        ? `Today · ${formatShortDayHeader(todayIso)}`
        : formatShortDayHeader(state.teamSelectedDateIso);
    rangeBar = h(
      'div',
      { className: 'period-header-bar' },
      h(
        'div',
        { style: { display: 'flex', alignItems: 'center', gap: '6px' } },
        h('button', { className: 'icon-btn', disabled: !canPrev, 'aria-label': 'Previous day', onClick: () => actions.stepTeamDate(-1) }, icons.chevronLeft(17)),
        h('span', { className: 'period-range-text' }, label),
        h('button', { className: 'icon-btn', disabled: !canNext, 'aria-label': 'Next day', onClick: () => actions.stepTeamDate(1) }, icons.chevronRight(17)),
      ),
      h('span', { className: 'reset-tag' }, '5 AM reset'),
    );
  } else if (state.teamPeriod === 'WEEKLY') {
    const wkLabel = `Mon–Sun · ${formatWeekRangeLabel(weekStartIso(todayIso))}`;
    rangeBar = h(
      'div',
      { className: 'period-header-bar' },
      h('span', { className: 'period-range-text' }, wkLabel),
      h('span', { className: 'reset-tag' }, '5 AM reset'),
    );
  } else {
    const [y, m] = parseYmd(todayIso);
    rangeBar = h(
      'div',
      { className: 'period-header-bar' },
      h('span', { className: 'period-range-text' }, formatMonthLabel(y, m)),
      h('span', { className: 'reset-tag' }, '5 AM reset'),
    );
  }

  const memberList = h(
    'div',
    { style: { display: 'flex', flexDirection: 'column', gap: '8px' } },
    ranked.length === 0
      ? h('div', { className: 'card empty-state' }, 'No study members to show yet.')
      : ranked.map((entry, idx) => {
          const m = entry.member;
          const isMe = m.uid === state.user.uid;
          const isSim = isSimulatedUid(m.uid);
          const pct = leaderSec > 0 ? Math.min(100, Math.round((entry.seconds / leaderSec) * 100)) : 0;
          const canManageMember =
            !isSim &&
            !isMe &&
            (state.isAppOwner ||
              (state.isAdmin && m.badge !== 'owner' && m.badge !== 'admin') ||
              (team && team.creatorUid === state.user.uid));

          return h(
            'div',
            {
              className: `member-row${isMe ? ' is-me' : ''}${canManageMember ? ' clickable' : ''}`,
              onClick: canManageMember ? () => actions.openMemberActionsModal(m, team) : null,
            },
            h(
              'div',
              { className: 'member-top' },
              h('div', { className: `member-rank${idx < 3 ? ' top' : ''}` }, idx + 1),
              createAvatar(m.photoUrl, m.displayName, entry.isLive),
              h(
                'div',
                { className: 'member-info' },
                h(
                  'div',
                  { className: 'member-name-row' },
                  h('span', { className: 'member-name' }, isMe ? `${m.displayName} (You)` : m.displayName),
                  renderRoleBadge(m.badge),
                  entry.isLive
                    ? h(
                        'span',
                        {
                          className: 'chip chip-primary mono',
                          dataset: { liveMemberPill: m.uid },
                        },
                        h('span', { className: 'live-dot' }),
                        formatLiveSessionPill(entry.liveSec),
                      )
                    : null,
                ),
                m.bio ? h('div', { className: 'member-bio' }, m.bio) : null,
              ),
              h(
                'div',
                {
                  className: 'member-duration',
                  dataset: { liveMemberTotal: m.uid },
                },
                formatDurationHms(entry.seconds),
              ),
            ),
            h(
              'div',
              { className: 'member-bar-row' },
              h(
                'div',
                { className: 'member-bar-track' },
                h('div', {
                  className: 'member-bar-fill',
                  style: { width: `${pct}%` },
                  dataset: { liveMemberBar: m.uid },
                }),
              ),
              h(
                'span',
                { className: 'member-bar-pct', dataset: { liveMemberPct: m.uid } },
                `${pct}%`,
              ),
            ),
          );
        }),
  );

  return h('div', { className: 'view-container' }, header, periodSwitch, rangeBar, memberList);
}
