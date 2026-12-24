/**
 * All interactive modals for tick.sh Web & Windows.
 */
import { h, icons, createAvatar } from './ui-helpers.js';
import {
  formatDdayBadge,
  formatExamShortDate,
  formatHistoryDate,
  parseYmd,
} from './local-day.js';

export function closeModal() {
  const root = document.getElementById('modal-root');
  if (root) root.replaceChildren();
}

function showModal(title, bodyNodes, maxWidth = 460) {
  const root = document.getElementById('modal-root');
  if (!root) return;
  const backdrop = h(
    'div',
    {
      className: 'modal-backdrop',
      onClick: (e) => {
        if (e.target === backdrop) closeModal();
      },
    },
    h(
      'div',
      { className: 'modal-card', style: { maxWidth: `${maxWidth}px` } },
      h(
        'div',
        { className: 'modal-header' },
        h('h2', { className: 'modal-title' }, title),
        h('button', { className: 'icon-btn', 'aria-label': 'Close', onClick: closeModal }, icons.close(18)),
      ),
      ...bodyNodes,
    ),
  );
  root.replaceChildren(backdrop);
}

// --- Task Composer Modal ---
export function openTaskComposerModal(editingTask, todayIso, callbacks) {
  const titleInput = h('input', {
    className: 'input',
    type: 'text',
    placeholder: 'What needs to get done?',
    maxlength: '200',
    value: editingTask ? editingTask.title : '',
  });
  const noteInput = h('textarea', {
    className: 'textarea',
    placeholder: 'Optional notes...',
    maxlength: '1000',
    value: editingTask ? editingTask.note : '',
  });
  const dueInput = h('input', {
    className: 'input',
    type: 'date',
    value: editingTask ? editingTask.dueDate : todayIso,
  });

  const handleSave = async () => {
    const title = titleInput.value.trim();
    if (!title) {
      titleInput.focus();
      return;
    }
    await callbacks.onSave({
      id: editingTask ? editingTask.id : null,
      title,
      note: noteInput.value.trim(),
      dueDate: dueInput.value || todayIso,
    });
    closeModal();
  };

  showModal(editingTask ? 'Edit task' : 'New task', [
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Title'), titleInput),
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Due date'), dueInput),
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Notes'), noteInput),
    h(
      'div',
      { className: editingTask ? 'modal-actions-split' : 'modal-actions' },
      editingTask
        ? h(
            'button',
            {
              className: 'btn btn-danger',
              onClick: async () => {
                await callbacks.onDelete(editingTask);
                closeModal();
              },
            },
            'Delete',
          )
        : null,
      h(
        'div',
        { style: { display: 'flex', gap: '8px' } },
        h('button', { className: 'btn btn-outline', onClick: closeModal }, 'Cancel'),
        h('button', { className: 'btn btn-primary', onClick: handleSave }, editingTask ? 'Save changes' : 'Add task'),
      ),
    ),
  ]);
  setTimeout(() => titleInput.focus(), 20);
}

// --- Exam D-Days Modal ---
export function openExamsModal(state, callbacks) {
  const todayIso = state.todayIso;
  const upcoming = state.exams
    .filter((e) => e.examDate >= todayIso)
    .sort((a, b) => a.examDate.localeCompare(b.examDate));
  const past = state.exams
    .filter((e) => e.examDate < todayIso)
    .sort((a, b) => b.examDate.localeCompare(a.examDate));

  const titleInput = h('input', { className: 'input', type: 'text', placeholder: 'e.g. Calculus Midterm', maxlength: '80' });
  const dateInput = h('input', { className: 'input', type: 'date', value: todayIso });

  const renderExamItem = (exam) =>
    h(
      'div',
      { className: 'task-row', style: { alignItems: 'center' } },
      h('span', { className: 'chip chip-primary mono' }, formatDdayBadge(exam.examDate, todayIso)),
      h(
        'div',
        { style: { flex: '1', minWidth: 0 } },
        h('div', { className: 'task-title' }, exam.title),
        h('div', { className: 'page-subtitle' }, formatExamShortDate(exam.examDate)),
      ),
      h(
        'button',
        {
          className: 'icon-btn',
          'aria-label': 'Delete exam',
          onClick: async () => {
            await callbacks.onDelete(exam);
            closeModal();
          },
        },
        icons.trash(15),
      ),
    );

  showModal('Exam D-Days', [
    h(
      'div',
      { className: 'card-low', style: { display: 'flex', flexDirection: 'column', gap: '8px' } },
      h('div', { className: 'field-label' }, 'Add countdown'),
      titleInput,
      h(
        'div',
        { style: { display: 'flex', gap: '8px' } },
        dateInput,
        h(
          'button',
          {
            className: 'btn btn-primary',
            onClick: async () => {
              const title = titleInput.value.trim();
              if (!title) return;
              await callbacks.onAdd(title, dateInput.value || todayIso);
              closeModal();
            },
          },
          'Add',
        ),
      ),
    ),
    upcoming.length > 0
      ? h('div', { style: { display: 'flex', flexDirection: 'column', gap: '6px' } }, h('div', { className: 'section-label' }, 'Upcoming'), ...upcoming.map(renderExamItem))
      : h('div', { className: 'empty-state', style: { padding: '14px' } }, 'No upcoming exams yet.'),
    past.length > 0
      ? h('div', { style: { display: 'flex', flexDirection: 'column', gap: '6px' } }, h('div', { className: 'section-label' }, 'Past'), ...past.map(renderExamItem))
      : null,
  ]);
}

// --- Session Editor / Manual Session Modal ---
function toLocalTimeInputValue(ms) {
  const d = new Date(ms);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function combineStudyDateAndHm(studyDateIso, hmStr) {
  const [y, m, d] = parseYmd(studyDateIso);
  const [hh, mm] = String(hmStr || '09:00').split(':').map((n) => parseInt(n, 10) || 0);
  // Hours 00:00..04:59 belong to the calendar day AFTER studyDateIso (5 AM–5 AM study day)
  const dt = new Date(y, m - 1, d, hh, mm, 0, 0);
  if (hh < 5) dt.setDate(dt.getDate() + 1);
  return dt.getTime();
}

export function openSessionModal(editingSession, selectedDateIso, callbacks) {
  const now = Date.now();
  const defaultEnd = editingSession ? editingSession.endTimeMillis : now;
  const defaultStart = editingSession ? editingSession.startTimeMillis : now - 30 * 60000;
  const baseDate = editingSession ? editingSession.studyDate : selectedDateIso;

  const dateInput = h('input', { className: 'input', type: 'date', value: baseDate });
  const startInput = h('input', { className: 'input', type: 'time', value: toLocalTimeInputValue(defaultStart) });
  const endInput = h('input', { className: 'input', type: 'time', value: toLocalTimeInputValue(defaultEnd) });
  const labelInput = h('input', {
    className: 'input',
    type: 'text',
    maxlength: '120',
    value: editingSession ? editingSession.label : 'Focus session',
  });
  const noteInput = h('textarea', {
    className: 'textarea',
    maxlength: '500',
    placeholder: 'Optional session note...',
    value: editingSession ? editingSession.note : '',
  });
  const errBox = h('div', { style: { color: 'var(--error)', fontSize: '12.5px', display: 'none' } });

  const handleSave = async () => {
    const studyDate = dateInput.value || baseDate;
    const sMs = combineStudyDateAndHm(studyDate, startInput.value);
    const eMs = combineStudyDateAndHm(studyDate, endInput.value);
    if (eMs <= sMs) {
      errBox.textContent = 'End time must be after start time (within the 5 AM – 5 AM study day).';
      errBox.style.display = 'block';
      return;
    }
    await callbacks.onSave({
      session: editingSession,
      studyDate,
      startTimeMillis: sMs,
      endTimeMillis: eMs,
      label: labelInput.value.trim() || 'Focus session',
      note: noteInput.value.trim(),
    });
    closeModal();
  };

  showModal(editingSession ? 'Edit focus session' : 'Log manual focus session', [
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Study date (5 AM reset)'), dateInput),
    h(
      'div',
      { className: 'field-row' },
      h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Start time'), startInput),
      h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'End time'), endInput),
    ),
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Label'), labelInput),
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Note'), noteInput),
    errBox,
    h(
      'div',
      { className: editingSession ? 'modal-actions-split' : 'modal-actions' },
      editingSession
        ? h(
            'button',
            {
              className: 'btn btn-danger',
              onClick: async () => {
                await callbacks.onDelete(editingSession);
                closeModal();
              },
            },
            'Delete',
          )
        : null,
      h(
        'div',
        { style: { display: 'flex', gap: '8px' } },
        h('button', { className: 'btn btn-outline', onClick: closeModal }, 'Cancel'),
        h('button', { className: 'btn btn-primary', onClick: handleSave }, editingSession ? 'Save' : 'Log session'),
      ),
    ),
  ]);
}

// --- History Modal ---
export function openHistoryModal(state, onClearHistory) {
  const todayIso = state.todayIso;
  const pastCompleted = state.tasks.filter((t) => t.completed && t.completedDate && t.completedDate < todayIso);
  const grouped = new Map();
  for (const t of pastCompleted) {
    if (!grouped.has(t.completedDate)) grouped.set(t.completedDate, []);
    grouped.get(t.completedDate).push(t);
  }
  const dates = Array.from(grouped.keys()).sort((a, b) => b.localeCompare(a));

  showModal(
    'Completed history',
    [
      dates.length === 0
        ? h('div', { className: 'empty-state' }, 'No past completed tasks yet.')
        : h(
            'div',
            { style: { display: 'flex', flexDirection: 'column', gap: '12px' } },
            dates.map((iso) =>
              h(
                'div',
                { style: { display: 'flex', flexDirection: 'column', gap: '6px' } },
                h('div', { className: 'section-label' }, formatHistoryDate(iso, todayIso)),
                ...grouped.get(iso).map((t) =>
                  h(
                    'div',
                    { className: 'card-low' },
                    h('div', { className: 'task-title done' }, t.title),
                    t.note ? h('div', { className: 'task-note' }, t.note) : null,
                  ),
                ),
              ),
            ),
          ),
      dates.length > 0
        ? h(
            'div',
            { className: 'modal-actions' },
            h(
              'button',
              {
                className: 'btn btn-danger',
                onClick: async () => {
                  await onClearHistory(pastCompleted);
                  closeModal();
                },
              },
              'Clear history',
            ),
          )
        : null,
    ],
    500,
  );
}

// --- Public Profile Modal ---
export function openPublicProfileModal(myProfile, fallbackName, onSave) {
  const nameInput = h('input', {
    className: 'input',
    type: 'text',
    maxlength: '28',
    value: (myProfile && myProfile.displayName) || fallbackName || '',
  });
  const bioInput = h('textarea', {
    className: 'textarea',
    maxlength: '120',
    placeholder: 'Optional short study bio (up to 2 lines, no links/emails)',
    value: (myProfile && myProfile.bio) || '',
  });
  const errBox = h('div', { style: { color: 'var(--error)', fontSize: '12.5px', display: 'none' } });

  showModal('Public Teams profile', [
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Display name (2–28 chars)'), nameInput),
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Bio (optional)'), bioInput),
    errBox,
    h(
      'div',
      { className: 'modal-actions' },
      h('button', { className: 'btn btn-outline', onClick: closeModal }, 'Cancel'),
      h(
        'button',
        {
          className: 'btn btn-primary',
          onClick: async () => {
            try {
              await onSave(nameInput.value, bioInput.value);
              closeModal();
            } catch (err) {
              errBox.textContent = err.message || 'Invalid profile text';
              errBox.style.display = 'block';
            }
          },
        },
        'Save profile',
      ),
    ),
  ]);
}

// --- Create / Edit Team Modal ---
export function openTeamFormModal(editingTeam, onSave) {
  const nameInput = h('input', {
    className: 'input',
    type: 'text',
    maxlength: '32',
    placeholder: 'e.g. Finals Sprint Crew',
    value: editingTeam ? editingTeam.name : '',
  });
  const descInput = h('input', {
    className: 'input',
    type: 'text',
    maxlength: '80',
    placeholder: 'Optional description...',
    value: editingTeam ? editingTeam.description : '',
  });
  const errBox = h('div', { style: { color: 'var(--error)', fontSize: '12.5px', display: 'none' } });

  showModal(editingTeam ? 'Edit team' : 'Create study team', [
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Team name (2–32 chars)'), nameInput),
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Description (optional)'), descInput),
    errBox,
    h(
      'div',
      { className: 'modal-actions' },
      h('button', { className: 'btn btn-outline', onClick: closeModal }, 'Cancel'),
      h(
        'button',
        {
          className: 'btn btn-primary',
          onClick: async () => {
            try {
              await onSave(nameInput.value, descInput.value);
              closeModal();
            } catch (err) {
              errBox.textContent = err.message || 'Unable to save team';
              errBox.style.display = 'block';
            }
          },
        },
        editingTeam ? 'Save changes' : 'Create team',
      ),
    ),
  ]);
}

// --- Join Team Modal ---
export function openJoinTeamModal(initialCode, onJoin) {
  const codeInput = h('input', {
    className: 'input mono',
    type: 'text',
    placeholder: '6-char code or tick.sh invite link',
    value: initialCode || '',
  });
  const errBox = h('div', { style: { color: 'var(--error)', fontSize: '12.5px', display: 'none' } });

  showModal('Join a team', [
    h('div', { className: 'field' }, h('label', { className: 'field-label' }, 'Invite code or link'), codeInput),
    errBox,
    h(
      'div',
      { className: 'modal-actions' },
      h('button', { className: 'btn btn-outline', onClick: closeModal }, 'Cancel'),
      h(
        'button',
        {
          className: 'btn btn-primary',
          onClick: async () => {
            try {
              await onJoin(codeInput.value);
              closeModal();
            } catch (err) {
              errBox.textContent = err.message || 'Unable to join team';
              errBox.style.display = 'block';
            }
          },
        },
        'Join team',
      ),
    ),
  ]);
  setTimeout(() => codeInput.focus(), 20);
}

// --- Member Actions Modal (Kick / Moderate / Appoint Admin) ---
export function openMemberActionsModal(member, team, state, callbacks) {
  const btns = [];
  if (team && (team.creatorUid === state.user.uid || state.isAdmin) && member.uid !== team.creatorUid) {
    btns.push(
      h(
        'button',
        {
          className: 'btn btn-outline',
          style: { width: '100%' },
          onClick: async () => {
            await callbacks.onKick(team.id, member.uid);
            closeModal();
          },
        },
        'Remove from team',
      ),
    );
  }
  if (state.isAdmin && member.badge !== 'owner' && (state.isAppOwner || member.badge !== 'admin')) {
    btns.push(
      h(
        'button',
        {
          className: 'btn btn-outline',
          style: { width: '100%' },
          onClick: async () => {
            await callbacks.onResetProfile(member.uid);
            closeModal();
          },
        },
        'Reset name & bio',
      ),
    );
    btns.push(
      h(
        'button',
        {
          className: 'btn btn-danger',
          style: { width: '100%' },
          onClick: async () => {
            await callbacks.onSetBanned(member.uid, !member.banned);
            closeModal();
          },
        },
        member.banned ? 'Unban from Teams' : 'Ban from Teams',
      ),
    );
  }
  if (state.isAppOwner && member.badge !== 'owner') {
    const isAlreadyAdmin = member.badge === 'admin';
    btns.push(
      h(
        'button',
        {
          className: 'btn btn-tonal',
          style: { width: '100%' },
          onClick: async () => {
            await callbacks.onSetAdmin(member.uid, !isAlreadyAdmin);
            closeModal();
          },
        },
        isAlreadyAdmin ? 'Revoke Admin badge' : 'Appoint as Admin',
      ),
    );
  }

  showModal(member.displayName, [
    member.bio ? h('div', { className: 'page-subtitle' }, member.bio) : null,
    h('div', { style: { display: 'flex', flexDirection: 'column', gap: '8px' } }, ...btns),
  ]);
}

// --- Moderation Panel Modal (Owner / Admin) ---
export function openModerationModal(state, callbacks) {
  showModal(
    'Moderation panel',
    [
      h('div', { className: 'section-label' }, `Banned users (${state.bannedMembers.length})`),
      state.bannedMembers.length === 0
        ? h('div', { className: 'page-subtitle' }, 'No banned users.')
        : h(
            'div',
            { style: { display: 'flex', flexDirection: 'column', gap: '6px' } },
            state.bannedMembers.map((m) =>
              h(
                'div',
                { className: 'task-row', style: { alignItems: 'center' } },
                h('div', { style: { flex: '1' } }, m.displayName),
                h(
                  'button',
                  {
                    className: 'btn btn-outline btn-sm',
                    onClick: async () => {
                      await callbacks.onUnban(m.uid);
                      closeModal();
                    },
                  },
                  'Unban',
                ),
              ),
            ),
          ),
      h('div', { className: 'divider' }),
      h('div', { className: 'section-label' }, `All teams (${state.allTeamsForAdmin.length})`),
      state.allTeamsForAdmin.length === 0
        ? h('div', { className: 'page-subtitle' }, 'No custom teams.')
        : h(
            'div',
            { style: { display: 'flex', flexDirection: 'column', gap: '6px' } },
            state.allTeamsForAdmin.map((t) =>
              h(
                'div',
                { className: 'task-row', style: { alignItems: 'center' } },
                h(
                  'div',
                  { style: { flex: '1', cursor: 'pointer' }, onClick: () => { closeModal(); callbacks.onOpenTeam(t.id); } },
                  h('div', { className: 'task-title' }, t.name),
                  h('div', { className: 'page-subtitle' }, `${t.memberUids.length} members · ${t.inviteCode}`),
                ),
                h(
                  'button',
                  {
                    className: 'icon-btn',
                    'aria-label': 'Delete team',
                    onClick: async () => {
                      await callbacks.onDeleteTeam(t);
                      closeModal();
                    },
                  },
                  icons.trash(15),
                ),
              ),
            ),
          ),
    ],
    520,
  );
}

// --- Account Modal ---
export function openAccountModal(state, callbacks) {
  const pubName = (state.myProfile && state.myProfile.displayName) || (state.user && state.user.displayName) || 'Member';
  const pubBio = (state.myProfile && state.myProfile.bio) || '';
  const badge = (state.myProfile && state.myProfile.badge) || 'member';

  showModal('Account & Sync', [
    h(
      'div',
      { style: { display: 'flex', alignItems: 'center', gap: '12px' } },
      createAvatar(state.user && state.user.photoURL, pubName, state.isStudying),
      h(
        'div',
        { style: { minWidth: 0, flex: '1' } },
        h(
          'div',
          { style: { display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap' } },
          h('strong', null, pubName),
          badge === 'owner' ? h('span', { className: 'chip chip-owner' }, '✦ Owner') : null,
          badge === 'admin' ? h('span', { className: 'chip chip-primary' }, 'Admin') : null,
        ),
        h('div', { className: 'page-subtitle' }, (state.user && state.user.email) || ''),
        pubBio ? h('div', { className: 'task-note' }, pubBio) : null,
      ),
    ),
    h(
      'div',
      { className: 'sync-banner' },
      h('span', null, 'Real-time cloud sync active (Android · Web · Windows)'),
      h('span', { className: 'live-dot' }),
    ),
    h(
      'div',
      { className: 'modal-actions-split' },
      h(
        'button',
        {
          className: 'btn btn-outline',
          onClick: () => {
            closeModal();
            callbacks.onEditProfile();
          },
        },
        'Edit public profile',
      ),
      h(
        'button',
        {
          className: 'btn btn-danger',
          onClick: async () => {
            closeModal();
            await callbacks.onSignOut();
          },
        },
        icons.logout(15),
        'Sign out',
      ),
    ),
  ]);
}
