/**
 * 1:1 port of Android's LocalDay.kt — 5:00 AM daily reset calendar & duration utilities.
 */

export const RESET_HOUR = 5;
const FULL_DAY_MS = 24 * 60 * 60 * 1000;
const MONTH_NAMES = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const WEEKDAY_SHORT = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const WEEKDAY_LONG = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

function pad2(n) {
  return String(Math.floor(Math.abs(n))).padStart(2, '0');
}

export function formatYmd(year, month1Based, day) {
  return `${String(year).padStart(4, '0')}-${pad2(month1Based)}-${pad2(day)}`;
}

export function parseYmd(isoDate) {
  const parts = String(isoDate || '').split('-');
  const year = parseInt(parts[0], 10) || 2026;
  const month = parseInt(parts[1], 10) || 1;
  const day = parseInt(parts[2], 10) || 1;
  return [year, month, day];
}

export function parseToNoonDate(isoDate) {
  const [y, m, d] = parseYmd(isoDate);
  return new Date(y, m - 1, d, 12, 0, 0, 0);
}

/** Maps any epoch ms timestamp to its 5:00 AM-anchored study date ("YYYY-MM-DD"). */
export function studyDateForMillis(millis) {
  const shifted = new Date(millis);
  shifted.setHours(shifted.getHours() - RESET_HOUR);
  return formatYmd(shifted.getFullYear(), shifted.getMonth() + 1, shifted.getDate());
}

export function today(nowMillis = Date.now()) {
  return studyDateForMillis(nowMillis);
}

export function plusDays(isoDate, days) {
  const dt = parseToNoonDate(isoDate);
  dt.setDate(dt.getDate() + days);
  return formatYmd(dt.getFullYear(), dt.getMonth() + 1, dt.getDate());
}

/** Exact local epoch millis for studyDateIso at 05:00:00.000 AM. */
export function studyDayStartMillis(studyDateIso) {
  const [y, m, d] = parseYmd(studyDateIso);
  return new Date(y, m - 1, d, RESET_HOUR, 0, 0, 0).getTime();
}

/** Exact local epoch millis for the end of studyDateIso (next day 05:00:00.000 AM). */
export function studyDayEndMillis(studyDateIso) {
  return studyDayStartMillis(plusDays(studyDateIso, 1));
}

export function percentOfDayLeft(nowMillis = Date.now()) {
  const activeDay = studyDateForMillis(nowMillis);
  const start = studyDayStartMillis(activeDay);
  const end = studyDayEndMillis(activeDay);
  const span = Math.max(1, end - start);
  const remaining = Math.min(span, Math.max(0, end - nowMillis));
  return (remaining / span) * 100;
}

/** Splits [startMillis, endMillis] across 5:00 AM boundaries. */
export function splitSessionAcrossReset(startMillis, endMillis) {
  if (endMillis <= startMillis) return [];
  const segments = [];
  let cursor = startMillis;
  while (cursor < endMillis) {
    const studyDate = studyDateForMillis(cursor);
    const boundaryEnd = studyDayEndMillis(studyDate);
    const segmentEnd = Math.min(endMillis, boundaryEnd);
    if (segmentEnd > cursor) {
      segments.push({ studyDate, startMillis: cursor, endMillis: segmentEnd });
    }
    if (segmentEnd <= cursor) break;
    cursor = segmentEnd;
  }
  return segments;
}

export function daysBetween(startIso, endIso) {
  const start = parseToNoonDate(startIso).getTime();
  const end = parseToNoonDate(endIso).getTime();
  return Math.round((end - start) / FULL_DAY_MS);
}

export function isOverdue(dueDateIso, todayIso = today()) {
  return dueDateIso < todayIso;
}

export function isUpcoming(dueDateIso, todayIso = today()) {
  return dueDateIso > todayIso;
}

export function formatHeaderDate(isoDate) {
  const d = parseToNoonDate(isoDate);
  return `${WEEKDAY_LONG[d.getDay()]}, ${MONTH_NAMES[d.getMonth()]} ${d.getDate()}`;
}

export function formatShortDayHeader(isoDate) {
  const d = parseToNoonDate(isoDate);
  return `${WEEKDAY_SHORT[d.getDay()]}, ${MONTH_NAMES[d.getMonth()]} ${d.getDate()}`;
}

export function formatMonthLabel(year, month1Based) {
  return `${MONTH_NAMES[(month1Based - 1 + 12) % 12]} ${year}`;
}

export function formatMonthShort(year, month1Based) {
  return MONTH_NAMES[(month1Based - 1 + 12) % 12];
}

export function formatHistoryDate(isoDate, todayIso = today()) {
  const delta = daysBetween(isoDate, todayIso);
  const formatted = formatShortDayHeader(isoDate);
  if (delta === 0) return `Today · ${formatted}`;
  if (delta === 1) return `Yesterday · ${formatted}`;
  return formatted;
}

export function formatDueDateChip(dueDateIso, todayIso = today()) {
  const delta = daysBetween(todayIso, dueDateIso);
  if (delta === 0) return 'Today';
  if (delta === 1) return 'Tomorrow';
  if (delta === -1) return 'Yesterday';
  const d = parseToNoonDate(dueDateIso);
  return `${MONTH_NAMES[d.getMonth()]} ${d.getDate()}`;
}

export function formatOverdueLabel(dueDateIso, todayIso = today()) {
  const days = daysBetween(dueDateIso, todayIso);
  return days <= 1 ? 'Yesterday' : `${days} days overdue`;
}

export function formatDdayBadge(examDateIso, todayIso = today()) {
  const daysUntil = daysBetween(todayIso, examDateIso);
  if (daysUntil === 0) return 'D-Day';
  if (daysUntil > 0) return `D-${daysUntil}`;
  return `D+${-daysUntil}`;
}

export function formatExamShortDate(examDateIso) {
  const d = parseToNoonDate(examDateIso);
  return `${MONTH_NAMES[d.getMonth()]} ${d.getDate()}`;
}

export function formatClockHms(nowMillis = Date.now()) {
  const d = new Date(nowMillis);
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
}

export function formatDurationHms(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds || 0));
  const h = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  return `${pad2(h)}:${pad2(m)}:${pad2(s)}`;
}

export function formatStatHms(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds || 0));
  const h = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  return `${h}:${pad2(m)}:${pad2(s)}`;
}

export function formatCompactHm(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds || 0));
  const totalMinutes = Math.floor(safe / 60);
  if (totalMinutes <= 0 && safe > 0) return '0:01';
  const h = Math.floor(totalMinutes / 60);
  const m = totalMinutes % 60;
  return `${h}:${pad2(m)}`;
}

export function formatMonthlyTotal(totalSeconds) {
  const totalMinutes = Math.floor(Math.max(0, totalSeconds || 0) / 60);
  const h = Math.floor(totalMinutes / 60);
  const m = totalMinutes % 60;
  return `${h}h ${m}m`;
}

export function formatTimelineDuration(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds || 0));
  const h = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  if (h > 0 && m > 0) return `${h}h ${m}m`;
  if (h > 0) return `${h}h`;
  if (m > 0 && s > 0) return `${m}m ${s}s`;
  if (m > 0) return `${m}m`;
  return `${s}s`;
}

export function formatShortTime(millis) {
  const d = new Date(millis);
  let hours = d.getHours();
  const minutes = pad2(d.getMinutes());
  const ampm = hours >= 12 ? 'pm' : 'am';
  hours = hours % 12 || 12;
  return `${hours}:${minutes} ${ampm}`;
}

export function formatLiveSessionPill(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds || 0));
  const h = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  if (h > 0) return `${h}:${pad2(m)}:${pad2(s)}`;
  return `${pad2(m)}:${pad2(s)}`;
}

export function daysInMonth(year, month1Based) {
  return new Date(year, month1Based, 0).getDate();
}

export function buildMonthGrid(year, month1Based) {
  const first = new Date(year, month1Based - 1, 1, 12, 0, 0, 0);
  const totalInMonth = daysInMonth(year, month1Based);
  const dow = first.getDay(); // 0=Sun..6=Sat
  const leadingEmpty = dow === 0 ? 6 : dow - 1;
  const totalCells = leadingEmpty + totalInMonth <= 35 ? 35 : 42;

  const cursor = new Date(first.getTime());
  cursor.setDate(cursor.getDate() - leadingEmpty);
  const cells = [];
  for (let i = 0; i < totalCells; i++) {
    const cm = cursor.getMonth() + 1;
    const cd = cursor.getDate();
    cells.push({
      isoDate: formatYmd(cursor.getFullYear(), cm, cd),
      dayOfMonth: cd,
      inCurrentMonth: cm === month1Based,
    });
    cursor.setDate(cursor.getDate() + 1);
  }
  return cells;
}

export function weekStartIso(isoDate) {
  const dt = parseToNoonDate(isoDate);
  const dow = dt.getDay();
  const offsetToMonday = dow === 0 ? -6 : 1 - dow;
  dt.setDate(dt.getDate() + offsetToMonday);
  return formatYmd(dt.getFullYear(), dt.getMonth() + 1, dt.getDate());
}

export function weekDaysIso(weekStartMondayIso) {
  const out = [];
  for (let i = 0; i < 7; i++) out.push(plusDays(weekStartMondayIso, i));
  return out;
}

export function formatWeekRangeLabel(weekStartMondayIso) {
  const startD = parseToNoonDate(weekStartMondayIso);
  const endD = parseToNoonDate(plusDays(weekStartMondayIso, 6));
  return `${MONTH_NAMES[startD.getMonth()]} ${startD.getDate()} – ${MONTH_NAMES[endD.getMonth()]} ${endD.getDate()}`;
}

export function weekdayShortLabel(isoDate) {
  return WEEKDAY_SHORT[parseToNoonDate(isoDate).getDay()];
}

export function heatmapTier(seconds) {
  if (!seconds || seconds <= 0) return 0;
  const mins = seconds / 60;
  if (mins < 60) return 1;
  if (mins < 180) return 2;
  if (mins < 360) return 3;
  if (mins < 540) return 4;
  return 5;
}
