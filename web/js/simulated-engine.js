/**
 * 1:1 deterministic port of Android's SimulatedStudyEngine.kt using 64-bit BigInt SplitMix64,
 * so the 50 Global Leaderboard study partners have identical schedules across Android, Web, and Windows.
 */
import { plusDays, studyDayStartMillis, studyDayEndMillis } from './local-day.js';

export const SIMULATED_UID_PREFIX = 'sim_';

export function isSimulatedUid(uid) {
  return String(uid || '').startsWith(SIMULATED_UID_PREFIX);
}

const MASK64 = 0xFFFFFFFFFFFFFFFFn;
const C_GAMMA = 0x9E3779B97F4A7C15n;
const C_M1 = 0xBF58476D1CE4E5B9n;
const C_M2 = 0x94D049BB133111EBn;

const TIER = {
  ULTRA: { minTarget: 465, maxTarget: 540, minBlock: 50, maxBlock: 88, minBreak: 12, maxBreak: 26, isSteady: false },
  HEAVY: { minTarget: 335, maxTarget: 455, minBlock: 40, maxBlock: 75, minBreak: 14, maxBreak: 28, isSteady: false },
  STEADY: { minTarget: 135, maxTarget: 325, minBlock: 28, maxBlock: 62, minBreak: 16, maxBreak: 34, isSteady: true },
};

const CHRONO = {
  EARLY_BIRD: { startMin: 15, startMax: 95, endMax: 1140, meal1: 420, meal2: 780 },
  DAY_BALANCED: { startMin: 115, startMax: 220, endMax: 1230, meal1: 450, meal2: 825 },
  LATE_GRINDER: { startMin: 195, startMax: 315, endMax: 1345, meal1: 495, meal2: 870 },
  NIGHT_OWL: { startMin: 285, startMax: 420, endMax: 1415, meal1: 540, meal2: 930 },
};

const PERSONAS = [
  ['sim_01', 'minji.k', 'med school step 1 prep', 'ULTRA', 'EARLY_BIRD'],
  ['sim_02', 'daniel_c', 'bar exam · quiet grind', 'ULTRA', 'EARLY_BIRD'],
  ['sim_03', 'haruto', 'algorithms & systems', 'ULTRA', 'LATE_GRINDER'],
  ['sim_04', 'jiyeon', '8h daily · no excuses', 'ULTRA', 'EARLY_BIRD'],
  ['sim_05', 'aarav.m', 'jee adv physics + math', 'ULTRA', 'DAY_BALANCED'],
  ['sim_06', 'claire_w', 'mcat 520+ sprint', 'ULTRA', 'DAY_BALANCED'],
  ['sim_07', 'seojun', 'csat · 5am club', 'ULTRA', 'EARLY_BIRD'],
  ['sim_08', 'yuna_', 'organic chem & anki', 'ULTRA', 'NIGHT_OWL'],
  ['sim_09', 'wei.lin', 'cfa level 2 candidate', 'ULTRA', 'LATE_GRINDER'],
  ['sim_10', 'elena.r', 'anatomy + pathology', 'ULTRA', 'DAY_BALANCED'],
  ['sim_11', 'kenji_t', 'phd quals · ml theory', 'ULTRA', 'NIGHT_OWL'],
  ['sim_12', 'sumin', '', 'ULTRA', 'EARLY_BIRD'],
  ['sim_13', 'noah.h', 'usmle ck · uworld blocks', 'ULTRA', 'DAY_BALANCED'],
  ['sim_14', 'mei.ling', 'a-levels bio chem math', 'ULTRA', 'LATE_GRINDER'],

  ['sim_15', 'hannah.l', 'law finals · case briefs', 'HEAVY', 'EARLY_BIRD'],
  ['sim_16', 'ryo_s', 'os & compilers', 'HEAVY', 'NIGHT_OWL'],
  ['sim_17', 'chloe.tan', 'stpm sem 3 grind', 'HEAVY', 'DAY_BALANCED'],
  ['sim_18', 'lucas.b', 'calc 3 & linear algebra', 'HEAVY', 'LATE_GRINDER'],
  ['sim_19', 'eunseo', 'nursing boards', 'HEAVY', 'EARLY_BIRD'],
  ['sim_20', 'ryan_ng', 'cpa audit + far', 'HEAVY', 'DAY_BALANCED'],
  ['sim_21', 'priya.k', 'data structures & leetcode', 'HEAVY', 'LATE_GRINDER'],
  ['sim_22', 'tomas', 'macroecon thesis', 'HEAVY', 'DAY_BALANCED'],
  ['sim_23', 'nina.v', 'biochem & genetics', 'HEAVY', 'EARLY_BIRD'],
  ['sim_24', 'jihoon', 'night desk · coffee', 'HEAVY', 'NIGHT_OWL'],
  ['sim_25', 'sophia_', 'ib hl math aa + phys', 'HEAVY', 'DAY_BALANCED'],
  ['sim_26', 'amir.h', 'electrical engineering', 'HEAVY', 'LATE_GRINDER'],
  ['sim_27', 'kaito', 'jlpt n1 + uni exams', 'HEAVY', 'NIGHT_OWL'],
  ['sim_28', 'rachel.c', 'pharmacy finals', 'HEAVY', 'EARLY_BIRD'],
  ['sim_29', 'ethan_w', '', 'HEAVY', 'DAY_BALANCED'],
  ['sim_30', 'yejin', 'architecture studio + theory', 'HEAVY', 'LATE_GRINDER'],
  ['sim_31', 'devon.p', 'actuarial exam p', 'HEAVY', 'DAY_BALANCED'],
  ['sim_32', 'sara.m', 'dental boards prep', 'HEAVY', 'NIGHT_OWL'],

  ['sim_33', 'alex_k', 'cs undergrad · quiet focus', 'STEADY', 'DAY_BALANCED'],
  ['sim_34', 'mika', 'reading + notes', 'STEADY', 'EARLY_BIRD'],
  ['sim_35', 'jun.w', 'spm trial prep', 'STEADY', 'LATE_GRINDER'],
  ['sim_36', 'olivia.d', 'psych research methods', 'STEADY', 'DAY_BALANCED'],
  ['sim_37', 'samir', 'backend & rust', 'STEADY', 'NIGHT_OWL'],
  ['sim_38', 'yuri.h', 'piano + music theory', 'STEADY', 'EARLY_BIRD'],
  ['sim_39', 'ben_t', 'stats & econometrics', 'STEADY', 'DAY_BALANCED'],
  ['sim_40', 'grace.y', 'consistent every day', 'STEADY', 'EARLY_BIRD'],
  ['sim_41', 'leo.z', 'thermodynamics', 'STEADY', 'LATE_GRINDER'],
  ['sim_42', 'hyerin', '', 'STEADY', 'NIGHT_OWL'],
  ['sim_43', 'owen.r', 'history essays', 'STEADY', 'DAY_BALANCED'],
  ['sim_44', 'ananya', 'bioinformatics lab', 'STEADY', 'LATE_GRINDER'],
  ['sim_45', 'ren_', 'linear opt & proofs', 'STEADY', 'NIGHT_OWL'],
  ['sim_46', 'zoe.l', 'french b2 + uni', 'STEADY', 'DAY_BALANCED'],
  ['sim_47', 'marcus', 'civil service exam', 'STEADY', 'EARLY_BIRD'],
  ['sim_48', 'tina.c', 'accounting midterms', 'STEADY', 'LATE_GRINDER'],
  ['sim_49', 'farah', 'med year 2', 'STEADY', 'DAY_BALANCED'],
  ['sim_50', 'kyle.j', 'late night focus', 'STEADY', 'NIGHT_OWL'],
].map(([uid, displayName, bio, tierKey, chronoKey]) => ({
  uid,
  displayName,
  bio,
  tier: TIER[tierKey],
  chrono: CHRONO[chronoKey],
}));

function hashSeed(uid, isoDate) {
  let h = C_GAMMA;
  const key = `${uid}|${isoDate}|ticksh_sim_v1`;
  for (let i = 0; i < key.length; i++) {
    h = ((h ^ BigInt(key.charCodeAt(i))) * C_M1) & MASK64;
    h = (h ^ (h >> 31n)) & MASK64;
  }
  return h === 0n ? 0x517CC1B727220A95n : h;
}

class SeededRng {
  constructor(seed) {
    this.state = seed & MASK64;
  }
  nextU64() {
    this.state = (this.state + C_GAMMA) & MASK64;
    let z = this.state;
    z = ((z ^ (z >> 30n)) * C_M1) & MASK64;
    z = ((z ^ (z >> 27n)) * C_M2) & MASK64;
    return (z ^ (z >> 31n)) & MASK64;
  }
  nextInt(bound) {
    if (bound <= 1) return 0;
    const v = this.nextU64() >> 1n;
    return Number(v % BigInt(bound));
  }
  nextRange(minInclusive, maxInclusive) {
    if (maxInclusive <= minInclusive) return minInclusive;
    return minInclusive + this.nextInt(maxInclusive - minInclusive + 1);
  }
}

export function generateDayBlocks(spec, studyDateIso) {
  const dayStartMs = studyDayStartMillis(studyDateIso);
  const dayEndMs = studyDayEndMillis(studyDateIso);
  const rng = new SeededRng(hashSeed(spec.uid, studyDateIso));

  const tier = spec.tier;
  const chrono = spec.chrono;

  const moodRoll = rng.nextInt(100);
  const baseTargetMin = rng.nextRange(tier.minTarget, tier.maxTarget);
  let targetSeconds;
  if (moodRoll < (tier.isSteady ? 15 : 10)) {
    const factor = 0.58 + rng.nextInt(22) / 100.0;
    targetSeconds = Math.trunc(baseTargetMin * factor * 60.0);
  } else if (moodRoll >= 90) {
    const factor = 1.02 + rng.nextInt(5) / 100.0;
    targetSeconds = Math.trunc(baseTargetMin * factor * 60.0);
  } else {
    targetSeconds = baseTargetMin * 60 + rng.nextRange(0, 59);
  }
  const ceilingSec = 9 * 3600 + 25 * 60;
  if (targetSeconds > ceilingSec) targetSeconds = ceilingSec;

  const startOffsetMin = rng.nextRange(chrono.startMin, chrono.startMax);
  const hardEndMs = Math.min(dayEndMs - 60000, dayStartMs + chrono.endMax * 60000);
  const meal1StartMs = dayStartMs + (chrono.meal1 + rng.nextRange(-30, 35)) * 60000;
  const meal2StartMs = dayStartMs + (chrono.meal2 + rng.nextRange(-30, 40)) * 60000;
  let tookMeal1 = false;
  let tookMeal2 = false;

  let cursorMs = dayStartMs + startOffsetMin * 60000 + rng.nextRange(0, 59) * 1000;
  let accumulatedSec = 0;
  const blocks = [];

  while (accumulatedSec < targetSeconds && cursorMs + 15 * 60000 < hardEndMs) {
    const remainingSec = targetSeconds - accumulatedSec;
    const rawBlockSec = rng.nextRange(tier.minBlock, tier.maxBlock) * 60 + rng.nextRange(0, 59);
    const chosenSec = remainingSec <= rawBlockSec + 12 * 60 ? remainingSec : Math.min(rawBlockSec, remainingSec);

    const blockStart = cursorMs;
    const blockEnd = Math.min(blockStart + chosenSec * 1000, hardEndMs);
    const actualSec = Math.floor((blockEnd - blockStart) / 1000);
    if (actualSec < 180) break;

    blocks.push({ startMillis: blockStart, endMillis: blockEnd, durationSeconds: actualSec });
    accumulatedSec += actualSec;
    if (accumulatedSec >= targetSeconds) break;

    let breakSec;
    if (!tookMeal1 && blockEnd >= meal1StartMs) {
      tookMeal1 = true;
      breakSec = rng.nextRange(38, 58) * 60 + rng.nextRange(0, 59);
    } else if (!tookMeal2 && blockEnd >= meal2StartMs) {
      tookMeal2 = true;
      breakSec = rng.nextRange(40, 62) * 60 + rng.nextRange(0, 59);
    } else {
      const extraPause = rng.nextInt(100) < 15 ? rng.nextRange(10, 22) : 0;
      breakSec = (rng.nextRange(tier.minBreak, tier.maxBreak) + extraPause) * 60 + rng.nextRange(0, 59);
    }
    cursorMs = blockEnd + breakSec * 1000;
  }
  return blocks;
}

let dayCache = null;

function getOrBuildDayCache(todayIso) {
  if (dayCache && dayCache.todayIso === todayIso) return dayCache;
  const pastDates = [];
  for (let offset = 1; offset <= 34; offset++) {
    pastDates.push(plusDays(todayIso, -offset));
  }
  const todaySchedules = PERSONAS.map((spec) => ({
    spec,
    blocks: generateDayBlocks(spec, todayIso),
  }));
  const past34ByUid = new Map();
  for (const spec of PERSONAS) {
    const dailyMap = {};
    for (const iso of pastDates) {
      const totalSec = generateDayBlocks(spec, iso).reduce((acc, b) => acc + b.durationSeconds, 0);
      if (totalSec > 0) dailyMap[iso] = totalSec;
    }
    past34ByUid.set(spec.uid, dailyMap);
  }
  dayCache = { todayIso, todaySchedules, past34ByUid };
  return dayCache;
}

export function buildSimulatedProfiles(todayIso, nowMillis) {
  const cache = getOrBuildDayCache(todayIso);
  return cache.todaySchedules.map(({ spec, blocks }) => {
    let loggedTodaySec = 0;
    let studying = false;
    let activeStartMs = null;

    for (const block of blocks) {
      if (block.endMillis <= nowMillis) {
        loggedTodaySec += block.durationSeconds;
      } else if (block.startMillis <= nowMillis && nowMillis < block.endMillis) {
        studying = true;
        activeStartMs = block.startMillis;
        break;
      } else {
        break;
      }
    }

    const baseHistory = cache.past34ByUid.get(spec.uid) || {};
    const fullHistory = loggedTodaySec > 0
      ? { ...baseHistory, [todayIso]: loggedTodaySec }
      : baseHistory;

    return {
      id: spec.uid,
      uid: spec.uid,
      displayName: spec.displayName,
      bio: spec.bio,
      photoUrl: null,
      badge: 'member',
      visibility: 'global',
      banned: false,
      studying,
      activeSessionStartMillis: activeStartMs,
      todayStudyDate: todayIso,
      todayStudySeconds: loggedTodaySec,
      recentDailySeconds: fullHistory,
    };
  });
}

export function getSimulatedPartnerCount() {
  return PERSONAS.length;
}
