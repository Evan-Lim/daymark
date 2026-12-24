/**
 * 1:1 port of Android's ContentModerationValidator.kt for public Teams text.
 */

export const MIN_DISPLAY_NAME = 2;
export const MAX_DISPLAY_NAME = 28;
export const MAX_BIO = 120;
export const MIN_TEAM_NAME = 2;
export const MAX_TEAM_NAME = 32;
export const MAX_TEAM_DESC = 80;
export const MAX_TEAMS_PER_USER = 5;
export const MAX_TEAM_MEMBERS = 50;

const EMAIL_REGEX = /[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}/;
const URL_REGEX = /(https?:\/\/|www\.|\b[a-z0-9\-]+\.(com|net|org|io|me|gg|co|edu|gov|my)\b|t\.me\/|wa\.me\/|discord\.gg\/)/i;
const PHONE_REGEX = /(\+?\d[\d\s\-().]{6,}\d)/;
const ADDRESS_REGEX = /\b\d{1,5}\s+[a-z]{2,}\s+(st|street|rd|road|ave|avenue|blvd|ln|lane|dr|drive|jalan|jln|lorong|taman)\b/i;
const REPEATED_SPAM_REGEX = /(.)\1{5,}/;
const INVITE_CODE_REGEX = /^[A-Z0-9]{6}$/;

function checkSafety(text) {
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i);
    if (code < 32 && text[i] !== '\n') {
      return 'Contains unsupported control characters.';
    }
  }
  if (EMAIL_REGEX.test(text)) return 'Email addresses are not allowed in public profiles or teams.';
  if (PHONE_REGEX.test(text)) return 'Phone numbers are not allowed to protect privacy.';
  if (URL_REGEX.test(text)) return 'External links and URLs are not allowed.';
  if (ADDRESS_REGEX.test(text)) return 'Physical street addresses are not allowed.';
  if (REPEATED_SPAM_REGEX.test(text)) return 'Avoid repeating the same character excessively.';
  return null;
}

export function validateDisplayName(raw) {
  const cleaned = String(raw || '').replace(/[\r\n\t]+/g, ' ').trim();
  if (cleaned.length < MIN_DISPLAY_NAME) {
    return { valid: false, reason: `Display name must be at least ${MIN_DISPLAY_NAME} characters.` };
  }
  if (cleaned.length > MAX_DISPLAY_NAME) {
    return { valid: false, reason: `Display name must be ${MAX_DISPLAY_NAME} characters or less.` };
  }
  const err = checkSafety(cleaned);
  if (err) return { valid: false, reason: err };
  return { valid: true, cleaned };
}

export function validateBio(raw) {
  const lines = String(raw || '')
    .replace(/\r\n/g, '\n')
    .replace(/\r/g, '\n')
    .split('\n')
    .map((l) => l.trim())
    .filter((l) => l.length > 0);
  if (lines.length > 2) {
    return { valid: false, reason: 'Bio can have at most 2 lines.' };
  }
  const cleaned = lines.join('\n');
  if (cleaned.length > MAX_BIO) {
    return { valid: false, reason: `Bio must be ${MAX_BIO} characters or less.` };
  }
  if (cleaned.length > 0) {
    const err = checkSafety(cleaned);
    if (err) return { valid: false, reason: err };
  }
  return { valid: true, cleaned };
}

export function validateTeamName(raw) {
  const cleaned = String(raw || '').replace(/[\r\n\t]+/g, ' ').trim();
  if (cleaned.length < MIN_TEAM_NAME) {
    return { valid: false, reason: `Team name must be at least ${MIN_TEAM_NAME} characters.` };
  }
  if (cleaned.length > MAX_TEAM_NAME) {
    return { valid: false, reason: `Team name must be ${MAX_TEAM_NAME} characters or less.` };
  }
  const err = checkSafety(cleaned);
  if (err) return { valid: false, reason: err };
  return { valid: true, cleaned };
}

export function validateTeamDescription(raw) {
  const cleaned = String(raw || '').replace(/[\r\n\t]+/g, ' ').trim();
  if (cleaned.length > MAX_TEAM_DESC) {
    return { valid: false, reason: `Description must be ${MAX_TEAM_DESC} characters or less.` };
  }
  if (cleaned.length > 0) {
    const err = checkSafety(cleaned);
    if (err) return { valid: false, reason: err };
  }
  return { valid: true, cleaned };
}

export function extractInviteCode(rawInput) {
  const trimmed = String(rawInput || '').trim();
  if (!trimmed) return null;
  let candidate = trimmed;
  const lower = trimmed.toLowerCase();
  if (lower.includes('/join/')) {
    candidate = trimmed.slice(lower.lastIndexOf('/join/') + 6).split('?')[0].split('#')[0].trim();
  } else if (lower.includes('join=')) {
    const idx = lower.lastIndexOf('join=');
    candidate = trimmed.slice(idx + 5).split('&')[0].split('#')[0].trim();
  } else if (lower.startsWith('ticksh://')) {
    candidate = trimmed.split('/').pop().split('?')[0].trim();
  }
  candidate = candidate.toUpperCase().replace(/[^A-Z0-9]/g, '');
  return INVITE_CODE_REGEX.test(candidate) ? candidate : null;
}

export function sanitizeInitialDisplayName(rawName, fallbackPrefix = 'Member') {
  const base = String(rawName || '')
    .split('@')[0]
    .replace(/[^A-Za-z0-9 ._\-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, MAX_DISPLAY_NAME);
  const res = validateDisplayName(base);
  return res.valid ? res.cleaned : fallbackPrefix;
}
