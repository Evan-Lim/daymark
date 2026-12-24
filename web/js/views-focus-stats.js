/**
 * Focus, Stats (Monthly + Weekly), and Timeline (5 AM–5 AM) views for tick.sh.
 */
import { h, icons, createAvatar } from './ui-helpers.js';
import {
  parseYmd,
  plusDays,
  daysBetween,
  daysInMonth,
  buildMonthGrid,
  weekDaysIso,
  formatHeaderDate,
  formatShortDayHeader,
  formatMonthLabel,
  formatWeekRangeLabel,
  formatDueDateChip,
  formatOverdueLabel,
  formatDdayBadge,
  formatClockHms,
  formatDurationHms,
  formatStatHms,
  formatCompactHm,
  formatMonthlyTotal,
  formatTimelineDuration,
  formatShortTime,
  percentOfDayLeft,
  studyDayStartMillis,
  studyDayEndMillis,
  weekdayShortLabel,
  heatmapTier,
} from './local-day.js';

export function computeDerivedFocusData(state, nowMs) {
  const todayIso = state.todayIso;
  const activeStartMs = state.isStudying ? state.activeSessionStartMillis : null;
  const todayStartMs = studyDayStartMillis(todayIso);
  const currentSessionSec = activeStartMs ? Math.max(0, Math.floor((nowMs - activeStartMs) / 1000)) : 0;
  const liveTodaySec = activeStartMs
    ? Math.max(0, Math.floor((nowMs - Math.max(activeStartMs, todayStartMs)) / 1000))
    : 0;

  let loggedTodaySec = 0;
  for (const s of state.sessions) {
    if (s.studyDate === todayIso) loggedTodaySec += s.durationSeconds;
  }
  const totalStudiedTodaySec = loggedTodaySec + liveTodaySec;

  // Rolling 35-day map for PublicProfile sync
  const recentSet = new Set();
  for (let i = 0; i < 35; i++) recentSet.add(plusDays(todayIso, -i));
  const recentDailyTotals = {};
  for (const s of state.sessions) {
    if (recentSet.has(s.studyDate)) {
      recentDailyTotals[s.studyDate] = (recentDailyTotals[s.studyDate] || 0) + s.durationSeconds;
    }
  }

  return {
    currentSessionSec,
    liveTodaySec,
    loggedTodaySec,
    totalStudiedTodaySec,
    recentDailyTotals,
  };
}

export function renderFocusView(state, actions) {
  const nowMs = state.nowMillis;
  const todayIso = state.todayIso;
  const derived = computeDerivedFocusData(state, nowMs);

  const upcomingExams = state.exams
    .filter((e) => e.examDate >= todayIso)
    .sort((a, b) => a.examDate.localeCompare(b.examDate) || a.createdAtMillis - b.createdAtMillis);
  const closestExam = upcomingExams[0] || null;

  const overdue = state.tasks
    .filter((t) => !t.completed && t.dueDate < todayIso)
    .sort((a, b) => a.dueDate.localeCompare(b.dueDate) || b.createdAtMillis - a.createdAtMillis);
  const todayTasks = state.tasks
    .filter((t) => !t.completed && t.dueDate === todayIso)
    .sort((a, b) => b.createdAtMillis - a.createdAtMillis);
  const upcoming = state.tasks
    .filter((t) => !t.completed && t.dueDate > todayIso)
    .sort((a, b) => a.dueDate.localeCompare(b.dueDate) || b.createdAtMillis - a.createdAtMillis);
  const completedToday = state.tasks
    .filter((t) => t.completed && t.completedDate === todayIso)
    .sort((a, b) => (b.completedAtMillis || b.createdAtMillis) - (a.completedAtMillis || a.createdAtMillis));

  const totalTodayCount = todayTasks.length + completedToday.length;
  const pctDone = totalTodayCount === 0 ? 0 : Math.round((completedToday.length / totalTodayCount) * 100);

  const pubName = (state.myProfile && state.myProfile.displayName) || (state.user && state.user.displayName) || 'Member';
  const photoUrl = (state.user && state.user.photoURL) || null;

  // Quick add form
  const quickInput = h('input', {
    className: 'input',
    type: 'text',
    placeholder: 'Add a task for today...',
    maxlength: '200',
    'aria-label': 'Add a task for today',
  });
  const submitQuickAdd = () => {
    const val = quickInput.value.trim();
    if (!val) return;
    quickInput.value = '';
    actions.quickAddTask(val);
  };
  quickInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      e.preventDefault();
      submitQuickAdd();
    }
  });

  const header = h(
    'div',
    { className: 'page-header' },
    h(
      'div',
      null,
      h('h1', { className: 'page-title mono' }, '>_ tick.sh'),
      h('div', { className: 'page-subtitle' }, formatHeaderDate(todayIso)),
    ),
    h(
      'div',
      { className: 'header-actions' },
      h(
        'button',
        {
          className: 'icon-btn icon-btn-bordered',
          title: 'Completed history',
          'aria-label': 'Completed history',
          onClick: () => actions.openHistoryModal(),
        },
        icons.history(18),
      ),
      h(
        'button',
        {
          className: 'btn btn-outline btn-sm',
          onClick: () => actions.openTaskModal(null),
        },
        icons.plus(15),
        'New task',
      ),
      h(
        'button',
        {
          title: 'Account & profile',
          'aria-label': 'Account & profile',
          onClick: () => actions.openAccountModal(),
        },
        createAvatar(photoUrl, pubName, state.isStudying),
      ),
    ),
  );

  // Timer hero card
  const timerCard = h(
    'div',
    { className: `card timer-card${state.isStudying ? ' is-studying' : ''}` },
    h(
      'div',
      { className: 'timer-top-row' },
      h(
        'div',
        { className: 'clock-meta' },
        h('span', { className: 'clock-pill', dataset: { live: 'clock' } }, formatClockHms(nowMs)),
        h(
          'span',
          { dataset: { live: 'day-left' } },
          `${percentOfDayLeft(nowMs).toFixed(1)}% of day left · 5 AM reset`,
        ),
      ),
      h(
        'button',
        {
          className: 'dday-pill',
          onClick: () => actions.openExamsModal(),
          title: 'Manage Exam D-Days',
        },
        icons.calendar(14),
        closestExam
          ? [
              h('span', { className: 'dday-badge' }, formatDdayBadge(closestExam.examDate, todayIso)),
              h('span', null, `· ${closestExam.title}`),
            ]
          : 'Add Exam D-Day',
      ),
    ),
    h(
      'div',
      { className: 'timer-main-row' },
      h(
        'div',
        { className: 'timer-readout-col' },
        h(
          'div',
          { className: 'timer-label' },
          state.isStudying ? h('span', { className: 'live-dot' }) : null,
          state.isStudying ? 'Studying now · synced live across devices' : 'Studied today',
        ),
        h(
          'div',
          { className: 'timer-big', dataset: { live: 'today-total' } },
          formatDurationHms(derived.totalStudiedTodaySec),
        ),
        state.isStudying
          ? h(
              'div',
              { className: 'timer-session-sub', dataset: { live: 'session-elapsed' } },
              `Session ${formatDurationHms(derived.currentSessionSec)}`,
            )
          : null,
      ),
      h(
        'button',
        {
          className: `btn timer-action-btn ${state.isStudying ? 'btn-danger' : 'btn-primary'}`,
          disabled: state.timerBusy,
          onClick: () => actions.toggleTimer(),
        },
        state.isStudying ? icons.stop(17) : icons.play(17),
        state.isStudying ? 'Stop & Save' : 'Start Studying',
      ),
    ),
  );

  // Quick-add card
  const quickAddCard = h(
    'div',
    { className: 'quick-add-row' },
    quickInput,
    h('button', { className: 'btn btn-tonal', onClick: submitQuickAdd }, icons.plus(16), 'Add'),
  );

  const sections = [];

  const renderTaskRow = (task, opts = {}) =>
    h(
      'div',
      { className: 'task-row' },
      h(
        'button',
        {
          className: `task-check${task.completed ? ' checked' : ''}`,
          'aria-label': task.completed ? 'Mark incomplete' : 'Mark complete',
          onClick: () => actions.toggleTask(task),
        },
        task.completed ? icons.check(13) : null,
      ),
      h(
        'div',
        { className: 'task-body', onClick: () => actions.openTaskModal(task) },
        h('div', { className: `task-title${task.completed ? ' done' : ''}` }, task.title),
        task.note ? h('div', { className: 'task-note' }, task.note) : null,
        h(
          'div',
          { className: 'task-meta-row' },
          opts.overdueLabel
            ? h('span', { className: 'chip chip-error' }, opts.overdueLabel)
            : task.dueDate !== todayIso
              ? h('span', { className: 'chip' }, formatDueDateChip(task.dueDate, todayIso))
              : null,
        ),
      ),
      opts.showMoveToday
        ? h(
            'button',
            {
              className: 'btn btn-outline btn-sm',
              onClick: () => actions.moveTaskToToday(task),
            },
            'Today',
          )
        : null,
      h(
        'button',
        {
          className: 'icon-btn',
          title: 'Delete task',
          'aria-label': 'Delete task',
          onClick: () => actions.deleteTask(task),
        },
        icons.trash(15),
      ),
    );

  if (overdue.length > 0) {
    sections.push(
      h(
        'div',
        { className: 'card' },
        h(
          'div',
          { className: 'section-head' },
          h('span', { className: 'section-label overdue' }, `Overdue (${overdue.length})`),
          h(
            'button',
            { className: 'btn btn-ghost btn-sm', onClick: () => actions.moveAllOverdueToToday() },
            'Move all to today',
          ),
        ),
        h(
          'div',
          { className: 'task-list' },
          overdue.map((t) =>
            renderTaskRow(t, {
              overdueLabel: formatOverdueLabel(t.dueDate, todayIso),
              showMoveToday: true,
            }),
          ),
        ),
      ),
    );
  }

  sections.push(
    h(
      'div',
      { className: 'card' },
      h(
        'div',
        { className: 'section-head' },
        h('span', { className: 'section-label' }, `Today (${todayTasks.length} remaining)`),
        totalTodayCount > 0
          ? h('span', { className: 'mono', style: { fontSize: '12px', color: 'var(--muted)' } }, `${completedToday.length}/${totalTodayCount} · ${pctDone}%`)
          : null,
      ),
      totalTodayCount > 0
        ? h('div', { className: 'progress-track' }, h('div', { className: 'progress-fill', style: { width: `${pctDone}%` } }))
        : null,
      todayTasks.length > 0
        ? h('div', { className: 'task-list' }, todayTasks.map((t) => renderTaskRow(t)))
        : h(
            'div',
            { className: 'empty-state' },
            completedToday.length > 0 ? 'All tasks for today are complete.' : 'No tasks scheduled for today yet.',
          ),
    ),
  );

  if (upcoming.length > 0) {
    sections.push(
      h(
        'div',
        { className: 'card' },
        h('div', { className: 'section-head' }, h('span', { className: 'section-label' }, `Upcoming (${upcoming.length})`)),
        h('div', { className: 'task-list' }, upcoming.map((t) => renderTaskRow(t))),
      ),
    );
  }

  if (completedToday.length > 0) {
    sections.push(
      h(
        'div',
        { className: 'card' },
        h('div', { className: 'section-head' }, h('span', { className: 'section-label' }, `Completed today (${completedToday.length})`)),
        h('div', { className: 'task-list' }, completedToday.map((t) => renderTaskRow(t))),
      ),
    );
  }

  return h('div', { className: 'view-container' }, header, timerCard, quickAddCard, ...sections);
}

// --- STATS VIEW (MONTHLY DEFAULT + WEEKLY MON–SUN) ---

function accumulateHourlyBuckets(startMs, endMs, studyDateIso, buckets) {
  const dayStart = studyDayStartMillis(studyDateIso);
  const dayEnd = studyDayEndMillis(studyDateIso);
  const clampedStart = Math.max(startMs, dayStart);
  const clampedEnd = Math.min(endMs, dayEnd);
  if (clampedEnd <= clampedStart) return;

  const hourMs = 3600000;
  let cursor = clampedStart;
  while (cursor < clampedEnd) {
    const idx = Math.max(0, Math.min(23, Math.floor((cursor - dayStart) / hourMs)));
    const bucketEnd = dayStart + (idx + 1) * hourMs;
    const sliceEnd = Math.min(clampedEnd, bucketEnd);
    buckets[idx] += Math.max(0, Math.floor((sliceEnd - cursor) / 1000));
    cursor = sliceEnd;
  }
}

export function renderStatsView(state, actions) {
  const nowMs = state.nowMillis;
  const todayIso = state.todayIso;
  const derived = computeDerivedFocusData(state, nowMs);
  const selDate = state.selectedDateIso;
  const [selYear, selMonth] = state.selectedMonthYear;
  const [todayY, todayM, todayD] = parseYmd(todayIso);

  // Monthly totals
  const monthPrefix = `${String(selYear).padStart(4, '0')}-${String(selMonth).padStart(2, '0')}-`;
  const monthDaily = {};
  for (const s of state.sessions) {
    if (s.studyDate.startsWith(monthPrefix)) {
      monthDaily[s.studyDate] = (monthDaily[s.studyDate] || 0) + s.durationSeconds;
    }
  }
  if (derived.liveTodaySec > 0 && todayIso.startsWith(monthPrefix)) {
    monthDaily[todayIso] = (monthDaily[todayIso] || 0) + derived.liveTodaySec;
  }
  const monthVals = Object.values(monthDaily);
  const monthTotalSec = monthVals.reduce((a, b) => a + b, 0);
  const monthBestDaySec = monthVals.length ? Math.max(...monthVals) : 0;
  const totalDaysInMonth = daysInMonth(selYear, selMonth);
  const elapsedMonthDays = selYear === todayY && selMonth === todayM ? Math.max(1, Math.min(todayD, totalDaysInMonth)) : totalDaysInMonth;
  const monthDailyAvgSec = Math.floor(monthTotalSec / Math.max(1, elapsedMonthDays));

  // Weekly totals (Mon–Sun)
  const weekDays = weekDaysIso(state.selectedWeekStartIso);
  const weekSet = new Set(weekDays);
  const weekMap = {};
  for (const s of state.sessions) {
    if (weekSet.has(s.studyDate)) {
      weekMap[s.studyDate] = (weekMap[s.studyDate] || 0) + s.durationSeconds;
    }
  }
  if (derived.liveTodaySec > 0 && weekSet.has(todayIso)) {
    weekMap[todayIso] = (weekMap[todayIso] || 0) + derived.liveTodaySec;
  }
  const weekTotals = weekDays.map((iso) => ({ iso, sec: weekMap[iso] || 0 }));
  const weekTotalSec = weekTotals.reduce((a, b) => a + b.sec, 0);
  const weekBestDaySec = Math.max(0, ...weekTotals.map((x) => x.sec));
  const elapsedWeekDays = weekSet.has(todayIso) ? Math.max(1, Math.min(7, daysBetween(state.selectedWeekStartIso, todayIso) + 1)) : 7;
  const weekDailyAvgSec = Math.floor(weekTotalSec / elapsedWeekDays);

  // Selected day breakdown
  const daySessions = state.sessions
    .filter((s) => s.studyDate === selDate)
    .sort((a, b) => a.startTimeMillis - b.startTimeMillis);
  const extraLive = selDate === todayIso && state.isStudying ? derived.liveTodaySec : 0;
  const dayTotalSec = daySessions.reduce((a, b) => a + b.durationSeconds, 0) + extraLive;
  const dayMaxFocus = Math.max(extraLive, ...daySessions.map((s) => s.durationSeconds), 0);
  const todayStartMs = studyDayStartMillis(todayIso);
  const startCandidates = daySessions.map((s) => s.startTimeMillis);
  if (selDate === todayIso && state.isStudying && state.activeSessionStartMillis) {
    startCandidates.push(Math.max(state.activeSessionStartMillis, todayStartMs));
  }
  const endCandidates = daySessions.map((s) => s.endTimeMillis);
  if (selDate === todayIso && state.isStudying) endCandidates.push(nowMs);
  const firstStart = startCandidates.length ? Math.min(...startCandidates) : null;
  const lastEnd = endCandidates.length ? Math.max(...endCandidates) : null;

  const hourlySec = new Array(24).fill(0);
  for (const s of daySessions) accumulateHourlyBuckets(s.startTimeMillis, s.endTimeMillis, selDate, hourlySec);
  if (selDate === todayIso && state.isStudying && state.activeSessionStartMillis && nowMs > state.activeSessionStartMillis) {
    accumulateHourlyBuckets(Math.max(state.activeSessionStartMillis, todayStartMs), nowMs, selDate, hourlySec);
  }
  const hourlyMins = hourlySec.map((sec) => Math.min(60, Math.floor(sec / 60)));
  const completedTasksOnDay = state.tasks.filter((t) => t.completed && t.completedDate === selDate).length;

  const header = h(
    'div',
    { className: 'page-header' },
    h('h1', { className: 'page-title' }, 'Statistics'),
    h('span', { className: 'reset-tag' }, '5 AM reset'),
  );

  const periodSwitch = h(
    'div',
    { className: 'segmented' },
    h(
      'button',
      {
        className: `segmented-btn${state.statsPeriod === 'MONTHLY' ? ' active' : ''}`,
        onClick: () => actions.setStatsPeriod('MONTHLY'),
      },
      'Monthly',
    ),
    h(
      'button',
      {
        className: `segmented-btn${state.statsPeriod === 'WEEKLY' ? ' active' : ''}`,
        onClick: () => actions.setStatsPeriod('WEEKLY'),
      },
      'Weekly',
    ),
  );

  let periodCard;
  if (state.statsPeriod === 'MONTHLY') {
    const cells = buildMonthGrid(selYear, selMonth);
    periodCard = h(
      'div',
      { className: 'card' },
      h(
        'div',
        { className: 'stats-nav-row' },
        h('button', { className: 'icon-btn', 'aria-label': 'Previous month', onClick: () => actions.stepMonth(-1) }, icons.chevronLeft(18)),
        h('div', { className: 'stats-nav-title' }, formatMonthLabel(selYear, selMonth)),
        h('button', { className: 'icon-btn', 'aria-label': 'Next month', onClick: () => actions.stepMonth(1) }, icons.chevronRight(18)),
      ),
      h(
        'div',
        { className: 'stats-summary-bar' },
        h('div', null, h('div', { className: 'stats-summary-label' }, 'Month total'), h('div', { className: 'stats-summary-val' }, formatMonthlyTotal(monthTotalSec))),
        h('div', null, h('div', { className: 'stats-summary-label' }, 'Daily avg'), h('div', { className: 'stats-summary-val' }, formatMonthlyTotal(monthDailyAvgSec))),
        h('div', null, h('div', { className: 'stats-summary-label' }, 'Best day'), h('div', { className: 'stats-summary-val' }, formatMonthlyTotal(monthBestDaySec))),
      ),
      h(
        'div',
        { className: 'cal-weekdays' },
        ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map((w) => h('div', null, w)),
      ),
      h(
        'div',
        { className: 'cal-grid' },
        cells.map((cell) => {
          const sec = cell.inCurrentMonth ? monthDaily[cell.isoDate] || 0 : 0;
          const tier = cell.inCurrentMonth ? heatmapTier(sec) : 0;
          const cls = [
            'cal-cell',
            `hm-${tier}`,
            cell.inCurrentMonth ? '' : 'out-month',
            cell.isoDate === selDate ? 'selected' : '',
            cell.isoDate === todayIso ? 'today-mark' : '',
          ]
            .filter(Boolean)
            .join(' ');
          return h(
            'button',
            {
              className: cls,
              onClick: () => actions.selectDate(cell.isoDate),
            },
            h('span', { className: 'cal-day-num' }, cell.dayOfMonth),
            h('span', { className: 'cal-day-hm' }, sec > 0 ? formatCompactHm(sec) : ''),
          );
        }),
      ),
    );
  } else {
    const maxSec = Math.max(3600, ...weekTotals.map((w) => w.sec));
    periodCard = h(
      'div',
      { className: 'card' },
      h(
        'div',
        { className: 'stats-nav-row' },
        h('button', { className: 'icon-btn', 'aria-label': 'Previous week', onClick: () => actions.stepWeek(-1) }, icons.chevronLeft(18)),
        h('div', { className: 'stats-nav-title' }, formatWeekRangeLabel(state.selectedWeekStartIso)),
        h('button', { className: 'icon-btn', 'aria-label': 'Next week', onClick: () => actions.stepWeek(1) }, icons.chevronRight(18)),
      ),
      h(
        'div',
        { className: 'stats-summary-bar' },
        h('div', null, h('div', { className: 'stats-summary-label' }, 'Week total'), h('div', { className: 'stats-summary-val' }, formatMonthlyTotal(weekTotalSec))),
        h('div', null, h('div', { className: 'stats-summary-label' }, 'Daily avg'), h('div', { className: 'stats-summary-val' }, formatMonthlyTotal(weekDailyAvgSec))),
        h('div', null, h('div', { className: 'stats-summary-label' }, 'Best day'), h('div', { className: 'stats-summary-val' }, formatMonthlyTotal(weekBestDaySec))),
      ),
      h(
        'div',
        { className: 'week-chart' },
        weekTotals.map((item) => {
          const [, , dayNum] = parseYmd(item.iso);
          const pct = item.sec > 0 ? Math.max(5, Math.round((item.sec / maxSec) * 100)) : 0;
          const isSel = item.iso === selDate;
          return h(
            'button',
            {
              className: `week-col${isSel ? ' selected' : ''}`,
              onClick: () => actions.selectDate(item.iso),
            },
            h('span', { className: 'week-bar-val' }, item.sec > 0 ? formatCompactHm(item.sec) : ''),
            h(
              'div',
              { className: 'week-bar-track' },
              h('div', { className: 'week-bar-fill', style: { height: `${pct}%` } }),
            ),
            h('span', { className: 'week-day-lbl' }, weekdayShortLabel(item.iso)),
            h('span', { className: 'week-day-num' }, dayNum),
          );
        }),
      ),
    );
  }

  const dayCard = h(
    'div',
    { className: 'card' },
    h(
      'div',
      { className: 'page-header' },
      h('div', { style: { fontWeight: '700', fontSize: '16px' } }, formatShortDayHeader(selDate)),
      h(
        'button',
        { className: 'btn btn-ghost btn-sm', onClick: () => actions.openTimelineForSelectedDate() },
        'Timeline →',
      ),
    ),
    h(
      'div',
      { className: 'day-metrics-grid' },
      h(
        'div',
        null,
        h('div', { className: 'day-metric-lbl' }, 'Total focus time'),
        h('div', { className: 'day-metric-val', dataset: selDate === todayIso ? { live: 'stat-day-total' } : {} }, formatStatHms(dayTotalSec)),
      ),
      h(
        'div',
        null,
        h('div', { className: 'day-metric-lbl' }, 'Max focus time'),
        h('div', { className: 'day-metric-val' }, formatStatHms(dayMaxFocus)),
      ),
      h(
        'div',
        null,
        h('div', { className: 'day-metric-lbl' }, 'Start time'),
        h('div', { className: 'day-metric-val' }, firstStart ? formatShortTime(firstStart) : '--:--'),
      ),
      h(
        'div',
        null,
        h('div', { className: 'day-metric-lbl' }, 'End time'),
        h('div', { className: 'day-metric-val' }, lastEnd ? formatShortTime(lastEnd) : '--:--'),
      ),
    ),
    h('div', { className: 'divider' }),
    h(
      'div',
      { style: { display: 'flex', justifyContent: 'space-between', fontSize: '12.5px', color: 'var(--muted)', marginTop: '8px' } },
      h('span', null, `${daySessions.length + (extraLive > 0 ? 1 : 0)} sessions`),
      h('span', null, `${completedTasksOnDay} tasks done`),
    ),
    h(
      'div',
      { className: 'hourly-chart', title: 'Hourly focus distribution (5 AM to 5 AM)' },
      hourlyMins.map((mins) =>
        h('div', {
          className: `hourly-bar${mins === 0 ? ' empty' : ''}`,
          style: { height: mins === 0 ? '4px' : `${Math.max(10, Math.round((mins / 60) * 100))}%` },
          title: `${mins} min`,
        }),
      ),
    ),
    h(
      'div',
      { className: 'hourly-axis' },
      h('span', null, '5a'),
      h('span', null, '11a'),
      h('span', null, '5p'),
      h('span', null, '11p'),
      h('span', null, '4a'),
    ),
  );

  return h('div', { className: 'view-container' }, header, periodSwitch, periodCard, dayCard);
}

// --- TIMELINE VIEW (5:00 AM – 5:00 AM) ---

export function renderTimelineView(state, actions) {
  const nowMs = state.nowMillis;
  const todayIso = state.todayIso;
  const selDate = state.selectedDateIso;
  const dayStart = studyDayStartMillis(selDate);
  const dayEnd = studyDayEndMillis(selDate);
  const effectiveEnd = selDate === todayIso ? Math.min(nowMs, dayEnd) : selDate > todayIso ? dayStart : dayEnd;

  const daySessions = state.sessions
    .filter((s) => s.studyDate === selDate)
    .sort((a, b) => a.startTimeMillis - b.startTimeMillis);
  const activeStartMs = selDate === todayIso && state.isStudying ? state.activeSessionStartMillis : null;

  const entries = [];
  let cursor = dayStart;
  for (const session of daySessions) {
    const sStart = Math.max(session.startTimeMillis, dayStart);
    const sEnd = Math.min(session.endTimeMillis, dayEnd);
    if (sStart - cursor >= 60000) {
      const gapSec = Math.floor((sStart - cursor) / 1000);
      entries.push({ type: 'gap', start: cursor, end: sStart, sec: gapSec, shortBreak: entries.length > 0 && gapSec < 3600 });
    }
    entries.push({ type: 'session', session });
    cursor = Math.max(cursor, sEnd);
  }
  if (activeStartMs) {
    const liveStart = Math.max(activeStartMs, dayStart);
    if (liveStart - cursor >= 60000) {
      const gapSec = Math.floor((liveStart - cursor) / 1000);
      entries.push({ type: 'gap', start: cursor, end: liveStart, sec: gapSec, shortBreak: entries.length > 0 && gapSec < 3600 });
    }
    entries.push({ type: 'live', start: liveStart, end: nowMs, sec: Math.max(0, Math.floor((nowMs - liveStart) / 1000)) });
  } else if (effectiveEnd - cursor >= 60000) {
    entries.push({ type: 'gap', start: cursor, end: effectiveEnd, sec: Math.floor((effectiveEnd - cursor) / 1000), shortBreak: false });
  }

  const header = h(
    'div',
    { className: 'page-header' },
    h(
      'div',
      null,
      h('h1', { className: 'page-title' }, 'Timeline'),
      h('div', { className: 'page-subtitle' }, '5:00 AM – 5:00 AM daily log'),
    ),
    h(
      'div',
      { className: 'header-actions' },
      selDate !== todayIso
        ? h('button', { className: 'btn btn-outline btn-sm', onClick: () => actions.selectDate(todayIso) }, 'Today')
        : null,
      h(
        'button',
        { className: 'btn btn-primary btn-sm', onClick: () => actions.openSessionModal(null) },
        icons.plus(15),
        'Log session',
      ),
    ),
  );

  const dateBar = h(
    'div',
    { className: 'period-header-bar' },
    h('button', { className: 'icon-btn', 'aria-label': 'Previous day', onClick: () => actions.stepSelectedDate(-1) }, icons.chevronLeft(18)),
    h('div', { className: 'period-range-text' }, formatShortDayHeader(selDate)),
    h('button', { className: 'icon-btn', 'aria-label': 'Next day', onClick: () => actions.stepSelectedDate(1) }, icons.chevronRight(18)),
  );

  const list = h(
    'div',
    { className: 'timeline-list' },
    entries.length === 0
      ? h('div', { className: 'card empty-state' }, 'No focus sessions recorded for this day.')
      : entries.map((entry) => {
          if (entry.type === 'gap') {
            return h(
              'div',
              { className: 'timeline-gap' },
              h('div', { className: 'timeline-gap-line' }),
              h(
                'span',
                null,
                `${entry.shortBreak ? 'Break' : 'Idle'} · ${formatTimelineDuration(entry.sec)} (${formatShortTime(entry.start)} – ${formatShortTime(entry.end)})`,
              ),
            );
          }
          if (entry.type === 'live') {
            return h(
              'div',
              { className: 'timeline-session live' },
              h(
                'div',
                null,
                h(
                  'div',
                  { className: 'timeline-session-time', style: { display: 'flex', alignItems: 'center', gap: '6px' } },
                  h('span', { className: 'live-dot' }),
                  `${formatShortTime(entry.start)} – Now`,
                ),
                h('div', { className: 'timeline-session-label' }, 'Active focus session'),
              ),
              h(
                'div',
                { style: { display: 'flex', alignItems: 'center', gap: '10px' } },
                h('span', { className: 'timeline-session-dur', dataset: { live: 'timeline-live-dur' } }, formatDurationHms(entry.sec)),
                h('button', { className: 'btn btn-danger btn-sm', onClick: () => actions.toggleTimer() }, 'Stop'),
              ),
            );
          }
          const s = entry.session;
          return h(
            'div',
            { className: 'timeline-session', onClick: () => actions.openSessionModal(s) },
            h(
              'div',
              { style: { minWidth: 0 } },
              h(
                'div',
                { className: 'timeline-session-time' },
                `${formatShortTime(s.startTimeMillis)} – ${formatShortTime(s.endTimeMillis)}${s.manual ? ' · Manual' : ''}`,
              ),
              h('div', { className: 'timeline-session-label' }, s.label || 'Focus session'),
              s.note ? h('div', { className: 'task-note' }, s.note) : null,
            ),
            h('div', { className: 'timeline-session-dur' }, formatTimelineDuration(s.durationSeconds)),
          );
        }),
  );

  return h('div', { className: 'view-container' }, header, dateBar, list);
}
