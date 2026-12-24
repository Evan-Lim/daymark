/**
 * Firestore repository for tick.sh Web & Windows — 100% aligned with firestore.rules
 * and Android's TickCloudRepository.kt + TeamsRepository.kt.
 */
import {
  collection,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  onSnapshot,
  query,
  where,
  writeBatch,
  serverTimestamp,
  deleteField,
  increment,
  arrayUnion,
  arrayRemove,
} from 'https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js';
import { db, auth, APP_OWNER_EMAIL } from './firebase-config.js';
import {
  RESET_HOUR,
  today,
  studyDateForMillis,
  studyDayStartMillis,
  splitSessionAcrossReset,
  weekStartIso,
  weekDaysIso,
} from './local-day.js';
import {
  validateDisplayName,
  validateBio,
  validateTeamName,
  validateTeamDescription,
  extractInviteCode,
  sanitizeInitialDisplayName,
  MAX_TEAMS_PER_USER,
} from './moderation.js';

const INVITE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function requireUid(expectedUid) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in with Google first.');
  if (expectedUid && uid !== expectedUid) throw new Error('Signed-in account changed.');
  return uid;
}

function randomInviteCode() {
  const arr = new Uint32Array(6);
  crypto.getRandomValues(arr);
  let out = '';
  for (let i = 0; i < 6; i++) out += INVITE_ALPHABET[arr[i] % INVITE_ALPHABET.length];
  return out;
}

function randomTeamId() {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  return 'team_' + Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

function parseTimestampMillis(ts) {
  if (!ts) return null;
  if (typeof ts.toMillis === 'function') return ts.toMillis();
  if (typeof ts.seconds === 'number') return ts.seconds * 1000;
  return null;
}

function parsePublicProfile(snap) {
  if (!snap || !snap.exists()) return null;
  const d = snap.data() || {};
  const rawRecent = d.recentDailySeconds && typeof d.recentDailySeconds === 'object' ? d.recentDailySeconds : {};
  const recentDailySeconds = {};
  for (const [k, v] of Object.entries(rawRecent)) {
    const num = Number(v);
    if (Number.isFinite(num) && num >= 0) recentDailySeconds[k] = Math.floor(num);
  }
  return {
    id: snap.id,
    uid: typeof d.uid === 'string' ? d.uid : snap.id,
    displayName: typeof d.displayName === 'string' && d.displayName.trim() ? d.displayName : 'Member',
    bio: typeof d.bio === 'string' ? d.bio : '',
    photoUrl: typeof d.photoUrl === 'string' ? d.photoUrl : null,
    badge: typeof d.badge === 'string' ? d.badge : 'member',
    visibility: typeof d.visibility === 'string' ? d.visibility : 'global',
    banned: Boolean(d.banned),
    studying: Boolean(d.studying),
    activeSessionStartMillis: typeof d.activeSessionStartMillis === 'number' ? d.activeSessionStartMillis : null,
    todayStudyDate: typeof d.todayStudyDate === 'string' ? d.todayStudyDate : today(),
    todayStudySeconds: typeof d.todayStudySeconds === 'number' ? d.todayStudySeconds : 0,
    recentDailySeconds,
    createdAtMillis: parseTimestampMillis(d.createdAt),
    updatedAtMillis: parseTimestampMillis(d.updatedAt),
  };
}

// --- Profile Period Math (1:1 with TeamModels.kt) ---

export function liveSessionSeconds(profile, nowMs) {
  if (!profile || !profile.studying || !profile.activeSessionStartMillis || profile.banned) return 0;
  return Math.max(0, Math.min(86400, Math.floor((nowMs - profile.activeSessionStartMillis) / 1000)));
}

export function liveTodayPortionSeconds(profile, todayIso, nowMs) {
  if (!profile || !profile.studying || !profile.activeSessionStartMillis || profile.banned) return 0;
  const start = Math.max(profile.activeSessionStartMillis, studyDayStartMillis(todayIso));
  return Math.max(0, Math.min(86400, Math.floor((nowMs - start) / 1000)));
}

export function loggedSecondsForDate(profile, dateIso) {
  const fromMap = (profile.recentDailySeconds && profile.recentDailySeconds[dateIso]) || 0;
  if (dateIso === profile.todayStudyDate) {
    return Math.max(profile.todayStudySeconds || 0, fromMap);
  }
  return fromMap;
}

export function studySecondsForDate(profile, dateIso, todayIso, nowMs) {
  const base = loggedSecondsForDate(profile, dateIso);
  if (dateIso === todayIso) return base + liveTodayPortionSeconds(profile, todayIso, nowMs);
  return base;
}

export function studySecondsForPeriod(profile, period, selectedDateIso, todayIso, nowMs) {
  if (period === 'TODAY') {
    return studySecondsForDate(profile, selectedDateIso, todayIso, nowMs);
  }
  if (period === 'WEEKLY') {
    const days = weekDaysIso(weekStartIso(todayIso));
    return days.reduce((sum, day) => sum + studySecondsForDate(profile, day, todayIso, nowMs), 0);
  }
  // MONTHLY
  const monthPrefix = todayIso.slice(0, 8);
  const dates = new Set();
  if (profile.recentDailySeconds) {
    for (const k of Object.keys(profile.recentDailySeconds)) {
      if (k.startsWith(monthPrefix)) dates.add(k);
    }
  }
  if (profile.todayStudyDate && profile.todayStudyDate.startsWith(monthPrefix)) dates.add(profile.todayStudyDate);
  if (todayIso.startsWith(monthPrefix)) dates.add(todayIso);
  let total = 0;
  for (const day of dates) total += studySecondsForDate(profile, day, todayIso, nowMs);
  return total;
}

// --- Private User & Public Profile Bootstrap ---

export async function ensureUserAndPublicProfiles(user) {
  const uid = requireUid(user.uid);
  const userRef = doc(db, 'users', uid);
  const userSnap = await getDoc(userRef);

  const safeName = (
    (user.displayName && user.displayName.trim()) ||
    (user.email && user.email.split('@')[0]) ||
    'Focus User'
  ).slice(0, 100);
  const safeEmail = user.email ? user.email.trim().slice(0, 200) : null;
  const safePhoto = user.photoURL ? String(user.photoURL).slice(0, 500) : null;

  if (!userSnap.exists()) {
    const payload = {
      uid,
      displayName: safeName,
      dailyResetHour: RESET_HOUR,
      totalFocusSeconds: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (safeEmail) payload.email = safeEmail;
    if (safePhoto) payload.photoUrl = safePhoto;
    await setDoc(userRef, payload);
  } else {
    const upd = { displayName: safeName, updatedAt: serverTimestamp() };
    if (safeEmail) upd.email = safeEmail;
    if (safePhoto) upd.photoUrl = safePhoto;
    await updateDoc(userRef, upd);
  }

  // Public profile
  const pubRef = doc(db, 'publicProfiles', uid);
  const pubSnap = await getDoc(pubRef);
  const isOwnerEmail =
    typeof user.email === 'string' &&
    user.email.toLowerCase() === APP_OWNER_EMAIL.toLowerCase() &&
    Boolean(user.emailVerified);

  if (!pubSnap.exists()) {
    const cleanPublicName = sanitizeInitialDisplayName(user.displayName || user.email);
    const pubPayload = {
      uid,
      displayName: cleanPublicName,
      bio: '',
      badge: isOwnerEmail ? 'owner' : 'member',
      visibility: 'global',
      banned: false,
      studying: false,
      todayStudyDate: today(),
      todayStudySeconds: 0,
      recentDailySeconds: {},
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (safePhoto) pubPayload.photoUrl = safePhoto;
    await setDoc(pubRef, pubPayload);
  } else {
    const existing = parsePublicProfile(pubSnap);
    if (existing && !existing.banned && isOwnerEmail && existing.badge !== 'owner') {
      await updateDoc(pubRef, {
        badge: 'owner',
        updatedAt: serverTimestamp(),
      });
    }
  }
}

// --- Real-time Observers ---

export function observeTasks(userId, onData, onError) {
  requireUid(userId);
  return onSnapshot(
    collection(db, 'users', userId, 'tasks'),
    (snap) => {
      const list = snap.docs.map((d) => {
        const x = d.data() || {};
        return {
          id: d.id,
          userId: x.userId || userId,
          title: x.title || '',
          note: x.note || '',
          dueDate: x.dueDate || today(),
          completed: Boolean(x.completed),
          completedAtMillis: typeof x.completedAtMillis === 'number' ? x.completedAtMillis : null,
          completedDate: typeof x.completedDate === 'string' ? x.completedDate : null,
          reminderTimeMillis: typeof x.reminderTimeMillis === 'number' ? x.reminderTimeMillis : null,
          createdAtMillis: typeof x.createdAtMillis === 'number' ? x.createdAtMillis : Date.now(),
        };
      });
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeSessions(userId, onData, onError) {
  requireUid(userId);
  return onSnapshot(
    collection(db, 'users', userId, 'sessions'),
    (snap) => {
      const list = snap.docs.map((d) => {
        const x = d.data() || {};
        return {
          id: d.id,
          userId: x.userId || userId,
          studyDate: x.studyDate || today(),
          startTimeMillis: Number(x.startTimeMillis) || 0,
          endTimeMillis: Number(x.endTimeMillis) || 0,
          durationSeconds: Number(x.durationSeconds) || 0,
          label: x.label || 'Focus session',
          note: x.note || '',
          manual: Boolean(x.manual),
        };
      });
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeExams(userId, onData, onError) {
  requireUid(userId);
  return onSnapshot(
    collection(db, 'users', userId, 'exams'),
    (snap) => {
      const list = snap.docs.map((d) => {
        const x = d.data() || {};
        return {
          id: d.id,
          userId: x.userId || userId,
          title: x.title || '',
          examDate: x.examDate || today(),
          createdAtMillis: Number(x.createdAtMillis) || Date.now(),
        };
      });
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeMyPublicProfile(userId, onData, onError) {
  requireUid(userId);
  return onSnapshot(
    doc(db, 'publicProfiles', userId),
    (snap) => onData(parsePublicProfile(snap)),
    (err) => onError && onError(err),
  );
}

export function observeGlobalPublicProfiles(onData, onError) {
  const q = query(collection(db, 'publicProfiles'), where('visibility', '==', 'global'));
  return onSnapshot(
    q,
    (snap) => {
      const list = [];
      snap.forEach((d) => {
        const p = parsePublicProfile(d);
        if (p) list.push(p);
      });
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeBannedProfiles(onData, onError) {
  const q = query(collection(db, 'publicProfiles'), where('visibility', '==', 'banned'));
  return onSnapshot(
    q,
    (snap) => {
      const list = [];
      snap.forEach((d) => {
        const p = parsePublicProfile(d);
        if (p) list.push(p);
      });
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeActiveAdmins(onData, onError) {
  const q = query(collection(db, 'admins'), where('active', '==', true));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs.map((d) => {
        const x = d.data() || {};
        return {
          id: d.id,
          uid: x.uid || d.id,
          grantedBy: x.grantedBy || '',
          active: Boolean(x.active),
        };
      });
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeMyTeams(userId, onData, onError) {
  requireUid(userId);
  const q = query(collection(db, 'teams'), where('memberUids', 'array-contains', userId));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => {
          const x = d.data() || {};
          return {
            id: d.id,
            name: x.name || 'Team',
            description: x.description || '',
            inviteCode: x.inviteCode || '',
            creatorUid: x.creatorUid || '',
            memberUids: Array.isArray(x.memberUids) ? x.memberUids : [],
            createdAtMillis: parseTimestampMillis(x.createdAt) || 0,
          };
        })
        .sort((a, b) => b.createdAtMillis - a.createdAtMillis);
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

export function observeAllTeamsForAdmin(onData, onError) {
  return onSnapshot(
    collection(db, 'teams'),
    (snap) => {
      const list = snap.docs
        .map((d) => {
          const x = d.data() || {};
          return {
            id: d.id,
            name: x.name || 'Team',
            description: x.description || '',
            inviteCode: x.inviteCode || '',
            creatorUid: x.creatorUid || '',
            memberUids: Array.isArray(x.memberUids) ? x.memberUids : [],
            createdAtMillis: parseTimestampMillis(x.createdAt) || 0,
          };
        })
        .sort((a, b) => b.createdAtMillis - a.createdAtMillis);
      onData(list);
    },
    (err) => onError && onError(err),
  );
}

// --- Live Studying Sync ---

export async function syncStudyStatus(
  userId,
  { studying, activeSessionStartMillis, todayStudyDate, todayStudySeconds, recentDailySeconds },
) {
  requireUid(userId);
  const boundedRecent = {};
  const entries = Object.entries(recentDailySeconds || {})
    .sort((a, b) => b[0].localeCompare(a[0]))
    .slice(0, 35);
  for (const [k, v] of entries) {
    boundedRecent[k] = Math.max(0, Math.min(86400, Math.floor(Number(v) || 0)));
  }

  const updates = {
    studying: Boolean(studying),
    activeSessionStartMillis:
      studying && typeof activeSessionStartMillis === 'number' && activeSessionStartMillis > 0
        ? Math.floor(activeSessionStartMillis)
        : deleteField(),
    todayStudyDate: todayStudyDate || today(),
    todayStudySeconds: Math.max(0, Math.min(86400, Math.floor(Number(todayStudySeconds) || 0))),
    recentDailySeconds: boundedRecent,
    updatedAt: serverTimestamp(),
  };
  await updateDoc(doc(db, 'publicProfiles', userId), updates);
}

// --- Focus Sessions ---

export async function logFocusSession(
  userId,
  { startTimeMillis, endTimeMillis, label = 'Focus session', note = '', manual = false },
) {
  requireUid(userId);
  const startMs = Math.floor(startTimeMillis);
  const endMs = Math.floor(endTimeMillis);
  const segments = splitSessionAcrossReset(startMs, endMs);
  if (segments.length === 0) return [];

  const cleanLabel = (String(label || '').trim() || 'Focus session').slice(0, 120);
  const cleanNote = String(note || '').trim().slice(0, 500);
  const sessionsCol = collection(db, 'users', userId, 'sessions');
  const created = [];
  let addedSecondsTotal = 0;

  for (let idx = 0; idx < segments.length; idx++) {
    const seg = segments[idx];
    const durationSeconds = Math.max(1, Math.min(86400, Math.floor((seg.endMillis - seg.startMillis) / 1000)));
    const safeEnd = Math.max(seg.startMillis + 1000, seg.endMillis);
    const ref = manual ? doc(sessionsCol) : doc(sessionsCol, `auto_${startMs}_${idx}`);

    if (!manual) {
      const existing = await getDoc(ref);
      if (existing.exists()) continue;
    }

    await setDoc(ref, {
      userId,
      studyDate: seg.studyDate,
      startTimeMillis: seg.startMillis,
      endTimeMillis: safeEnd,
      durationSeconds,
      label: cleanLabel,
      note: cleanNote,
      manual: Boolean(manual),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    addedSecondsTotal += durationSeconds;
    created.push({
      id: ref.id,
      userId,
      studyDate: seg.studyDate,
      startTimeMillis: seg.startMillis,
      endTimeMillis: safeEnd,
      durationSeconds,
      label: cleanLabel,
      note: cleanNote,
      manual: Boolean(manual),
    });
  }

  if (addedSecondsTotal > 0) {
    try {
      await updateDoc(doc(db, 'users', userId), {
        totalFocusSeconds: increment(addedSecondsTotal),
        updatedAt: serverTimestamp(),
      });
    } catch (_err) {
      // Non-fatal
    }
  }
  return created;
}

export async function updateFocusSession(userId, sessionId, { studyDate, startTimeMillis, endTimeMillis, label, note }) {
  requireUid(userId);
  const startMs = Math.floor(startTimeMillis);
  const endMs = Math.floor(endTimeMillis);
  if (endMs <= startMs) throw new Error('End time must be after start time.');
  const durationSeconds = Math.max(1, Math.min(86400, Math.floor((endMs - startMs) / 1000)));
  const cleanLabel = (String(label || '').trim() || 'Focus session').slice(0, 120);
  const cleanNote = String(note || '').trim().slice(0, 500);

  await updateDoc(doc(db, 'users', userId, 'sessions', sessionId), {
    studyDate: studyDate || studyDateForMillis(startMs),
    startTimeMillis: startMs,
    endTimeMillis: endMs,
    durationSeconds,
    label: cleanLabel,
    note: cleanNote,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteFocusSession(userId, sessionId) {
  requireUid(userId);
  await deleteDoc(doc(db, 'users', userId, 'sessions', sessionId));
}

// --- Tasks ---

export async function createTask(userId, { title, note = '', dueDate }) {
  requireUid(userId);
  const cleanTitle = String(title || '').trim().slice(0, 200);
  if (!cleanTitle) throw new Error('Task title must not be blank.');
  const cleanNote = String(note || '').trim().slice(0, 1000);
  const cleanDue = dueDate && dueDate.length === 10 ? dueDate : today();
  const nowMs = Date.now();
  const ref = doc(collection(db, 'users', userId, 'tasks'));
  await setDoc(ref, {
    userId,
    title: cleanTitle,
    note: cleanNote,
    dueDate: cleanDue,
    completed: false,
    createdAtMillis: nowMs,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return ref.id;
}

export async function updateTask(userId, taskId, { title, note = '', dueDate }) {
  requireUid(userId);
  const cleanTitle = String(title || '').trim().slice(0, 200);
  if (!cleanTitle) throw new Error('Task title must not be blank.');
  const cleanNote = String(note || '').trim().slice(0, 1000);
  const cleanDue = dueDate && dueDate.length === 10 ? dueDate : today();
  await updateDoc(doc(db, 'users', userId, 'tasks', taskId), {
    title: cleanTitle,
    note: cleanNote,
    dueDate: cleanDue,
    updatedAt: serverTimestamp(),
  });
}

export async function toggleTaskCompletion(userId, task) {
  requireUid(userId);
  const newCompleted = !task.completed;
  const nowMs = Date.now();
  const todayStudy = studyDateForMillis(nowMs);
  const updates = {
    completed: newCompleted,
    updatedAt: serverTimestamp(),
  };
  if (newCompleted) {
    updates.completedAtMillis = nowMs;
    updates.completedDate = todayStudy;
  } else {
    updates.completedAtMillis = deleteField();
    updates.completedDate = deleteField();
  }
  await updateDoc(doc(db, 'users', userId, 'tasks', task.id), updates);
}

export async function moveTaskToDate(userId, taskId, newDueDate) {
  requireUid(userId);
  await updateDoc(doc(db, 'users', userId, 'tasks', taskId), {
    dueDate: newDueDate,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteTask(userId, taskId) {
  requireUid(userId);
  await deleteDoc(doc(db, 'users', userId, 'tasks', taskId));
}

export async function restoreTask(userId, task) {
  requireUid(userId);
  const ref = task.id
    ? doc(db, 'users', userId, 'tasks', task.id)
    : doc(collection(db, 'users', userId, 'tasks'));
  const payload = {
    userId,
    title: String(task.title || '').trim().slice(0, 200),
    note: String(task.note || '').trim().slice(0, 1000),
    dueDate: task.dueDate || today(),
    completed: Boolean(task.completed),
    createdAtMillis: Math.max(1, Number(task.createdAtMillis) || Date.now()),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (task.completedAtMillis) payload.completedAtMillis = task.completedAtMillis;
  if (task.completedDate) payload.completedDate = task.completedDate;
  if (task.reminderTimeMillis) payload.reminderTimeMillis = task.reminderTimeMillis;
  await setDoc(ref, payload);
}

// --- Exams ---

export async function createExam(userId, { title, examDate }) {
  requireUid(userId);
  const cleanTitle = String(title || '').trim().slice(0, 80);
  if (!cleanTitle) throw new Error('Exam title must not be blank.');
  const cleanDate = examDate && examDate.length === 10 ? examDate : today();
  const ref = doc(collection(db, 'users', userId, 'exams'));
  await setDoc(ref, {
    userId,
    title: cleanTitle,
    examDate: cleanDate,
    createdAtMillis: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function updateExam(userId, examId, { title, examDate }) {
  requireUid(userId);
  const cleanTitle = String(title || '').trim().slice(0, 80);
  if (!cleanTitle) throw new Error('Exam title must not be blank.');
  const cleanDate = examDate && examDate.length === 10 ? examDate : today();
  await updateDoc(doc(db, 'users', userId, 'exams', examId), {
    title: cleanTitle,
    examDate: cleanDate,
    updatedAt: serverTimestamp(),
  });
}

export async function deleteExam(userId, examId) {
  requireUid(userId);
  await deleteDoc(doc(db, 'users', userId, 'exams', examId));
}

// --- Teams & Public Identity ---

export async function updateMyPublicIdentity(userId, displayName, bio) {
  requireUid(userId);
  const nameRes = validateDisplayName(displayName);
  if (!nameRes.valid) throw new Error(nameRes.reason);
  const bioRes = validateBio(bio);
  if (!bioRes.valid) throw new Error(bioRes.reason);

  await updateDoc(doc(db, 'publicProfiles', userId), {
    displayName: nameRes.cleaned,
    bio: bioRes.cleaned,
    updatedAt: serverTimestamp(),
  });
}

export async function createCustomTeam(userId, { name, description, existingCreatedCount, isAdminOrOwner }) {
  requireUid(userId);
  if (!isAdminOrOwner && existingCreatedCount >= MAX_TEAMS_PER_USER) {
    throw new Error(`You can create up to ${MAX_TEAMS_PER_USER} custom teams.`);
  }
  const nameRes = validateTeamName(name);
  if (!nameRes.valid) throw new Error(nameRes.reason);
  const descRes = validateTeamDescription(description);
  if (!descRes.valid) throw new Error(descRes.reason);

  let inviteCode = randomInviteCode();
  for (let attempt = 0; attempt < 5; attempt++) {
    const existing = await getDoc(doc(db, 'teamInvites', inviteCode));
    if (!existing.exists()) break;
    inviteCode = randomInviteCode();
  }

  const teamId = randomTeamId();
  const batch = writeBatch(db);
  batch.set(doc(db, 'teams', teamId), {
    name: nameRes.cleaned,
    description: descRes.cleaned,
    inviteCode,
    creatorUid: userId,
    memberUids: [userId],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  batch.set(doc(db, 'teamInvites', inviteCode), {
    code: inviteCode,
    teamId,
    teamName: nameRes.cleaned,
    creatorUid: userId,
    createdAt: serverTimestamp(),
  });
  await batch.commit();
  return teamId;
}

export async function updateTeamDetails(teamId, name, description) {
  requireUid();
  const nameRes = validateTeamName(name);
  if (!nameRes.valid) throw new Error(nameRes.reason);
  const descRes = validateTeamDescription(description);
  if (!descRes.valid) throw new Error(descRes.reason);

  await updateDoc(doc(db, 'teams', teamId), {
    name: nameRes.cleaned,
    description: descRes.cleaned,
    updatedAt: serverTimestamp(),
  });
}

export async function joinTeamByInvite(userId, rawInput) {
  requireUid(userId);
  const code = extractInviteCode(rawInput);
  if (!code) throw new Error('Enter a valid 6-character invite code or tick.sh link.');
  const snap = await getDoc(doc(db, 'teamInvites', code));
  if (!snap.exists()) throw new Error('Invite code not found or expired.');
  const invite = snap.data() || {};
  if (!invite.teamId) throw new Error('Invalid invite record.');

  await updateDoc(doc(db, 'teams', invite.teamId), {
    memberUids: arrayUnion(userId),
    updatedAt: serverTimestamp(),
  });
  return invite.teamId;
}

export async function leaveTeam(userId, teamId) {
  requireUid(userId);
  await updateDoc(doc(db, 'teams', teamId), {
    memberUids: arrayRemove(userId),
    updatedAt: serverTimestamp(),
  });
}

export async function kickMemberFromTeam(teamId, targetUid) {
  requireUid();
  await updateDoc(doc(db, 'teams', teamId), {
    memberUids: arrayRemove(targetUid),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteTeam(team) {
  requireUid();
  const batch = writeBatch(db);
  batch.delete(doc(db, 'teams', team.id));
  if (team.inviteCode) {
    batch.delete(doc(db, 'teamInvites', team.inviteCode));
  }
  await batch.commit();
}

export async function moderateResetProfile(targetUid) {
  requireUid();
  await updateDoc(doc(db, 'publicProfiles', targetUid), {
    displayName: 'Member',
    bio: '',
    updatedAt: serverTimestamp(),
  });
}

export async function moderateSetBanned(targetUid, banned) {
  requireUid();
  await updateDoc(doc(db, 'publicProfiles', targetUid), {
    banned: Boolean(banned),
    visibility: banned ? 'banned' : 'global',
    updatedAt: serverTimestamp(),
  });
}

export async function ownerSetAdminRole(targetUid, appoint) {
  const ownerUid = requireUid();
  const batch = writeBatch(db);
  const adminRef = doc(db, 'admins', targetUid);
  const profileRef = doc(db, 'publicProfiles', targetUid);

  if (appoint) {
    batch.set(adminRef, {
      uid: targetUid,
      grantedBy: ownerUid,
      active: true,
      createdAt: serverTimestamp(),
    });
    batch.update(profileRef, {
      badge: 'admin',
      updatedAt: serverTimestamp(),
    });
  } else {
    batch.delete(adminRef);
    batch.update(profileRef, {
      badge: 'member',
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
}
