package com.example.data

import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic, local-only simulation engine that generates 50 realistic human study partners
 * for the Global Leaderboard.
 *
 * Every partner follows an authentic 5:00 AM–5:00 AM study-day schedule with:
 * - Natural wake/sleep chronotypes (early birds, balanced daytime, and late-night owls)
 * - Realistic 35–115 min deep focus blocks separated by short breaks and meal gaps
 * - Second-level start/end jitter so durations look organically human (never round multiples)
 * - Occasional lighter rest days and peak sprint days across a full 35-day rolling history
 */
object SimulatedStudyEngine {

    const val SIMULATED_UID_PREFIX = "sim_"

    fun isSimulatedUid(uid: String): Boolean = uid.startsWith(SIMULATED_UID_PREFIX)

    private enum class StudyTier(
        val minTargetMinutes: Int,
        val maxTargetMinutes: Int,
        val minBlockMinutes: Int,
        val maxBlockMinutes: Int,
        val minBreakMinutes: Int,
        val maxBreakMinutes: Int
    ) {
        ULTRA(465, 540, 50, 88, 12, 26),   // ~7h 45m – 9h 00m (top grinders)
        HEAVY(335, 455, 40, 75, 14, 28),   // ~5h 35m – 7h 35m
        STEADY(135, 325, 28, 62, 16, 34)   // ~2h 15m – 5h 25m
    }

    private enum class Chronotype(
        val startOffsetMinRange: IntRange, // minutes after 5:00 AM
        val endOffsetMinMax: Int,          // max minutes after 5:00 AM (1440 = next 5:00 AM)
        val meal1OffsetMin: Int,           // primary meal break anchor
        val meal2OffsetMin: Int            // secondary meal break anchor
    ) {
        EARLY_BIRD(15..95, 1140, 420, 780),        // ~5:15 AM – 12:00 AM
        DAY_BALANCED(115..220, 1230, 450, 825),    // ~6:55 AM – 1:30 AM
        LATE_GRINDER(195..315, 1345, 495, 870),    // ~8:15 AM – 3:25 AM
        NIGHT_OWL(285..420, 1415, 540, 930)        // ~9:45 AM – 4:35 AM
    }

    private data class PersonaSpec(
        val uid: String,
        val displayName: String,
        val bio: String,
        val tier: StudyTier,
        val chronotype: Chronotype
    )

    data class StudyBlock(
        val startMillis: Long,
        val endMillis: Long
    ) {
        val durationSeconds: Long get() = max(0L, (endMillis - startMillis) / 1000L)
    }

    private val PERSONAS: List<PersonaSpec> = listOf(
        // --- 14 Top Grinders (8h–9h daily target) ---
        PersonaSpec("sim_01", "minji.k", "med school step 1 prep", StudyTier.ULTRA, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_02", "daniel_c", "bar exam · quiet grind", StudyTier.ULTRA, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_03", "haruto", "algorithms & systems", StudyTier.ULTRA, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_04", "jiyeon", "8h daily · no excuses", StudyTier.ULTRA, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_05", "aarav.m", "jee adv physics + math", StudyTier.ULTRA, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_06", "claire_w", "mcat 520+ sprint", StudyTier.ULTRA, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_07", "seojun", "csat · 5am club", StudyTier.ULTRA, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_08", "yuna_", "organic chem & anki", StudyTier.ULTRA, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_09", "wei.lin", "cfa level 2 candidate", StudyTier.ULTRA, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_10", "elena.r", "anatomy + pathology", StudyTier.ULTRA, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_11", "kenji_t", "phd quals · ml theory", StudyTier.ULTRA, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_12", "sumin", "", StudyTier.ULTRA, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_13", "noah.h", "usmle ck · uworld blocks", StudyTier.ULTRA, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_14", "mei.ling", "a-levels bio chem math", StudyTier.ULTRA, Chronotype.LATE_GRINDER),

        // --- 18 Heavy Grinders (9h–11h daily target) ---
        PersonaSpec("sim_15", "hannah.l", "law finals · case briefs", StudyTier.HEAVY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_16", "ryo_s", "os & compilers", StudyTier.HEAVY, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_17", "chloe.tan", "stpm sem 3 grind", StudyTier.HEAVY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_18", "lucas.b", "calc 3 & linear algebra", StudyTier.HEAVY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_19", "eunseo", "nursing boards", StudyTier.HEAVY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_20", "ryan_ng", "cpa audit + far", StudyTier.HEAVY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_21", "priya.k", "data structures & leetcode", StudyTier.HEAVY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_22", "tomas", "macroecon thesis", StudyTier.HEAVY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_23", "nina.v", "biochem & genetics", StudyTier.HEAVY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_24", "jihoon", "night desk · coffee", StudyTier.HEAVY, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_25", "sophia_", "ib hl math aa + phys", StudyTier.HEAVY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_26", "amir.h", "electrical engineering", StudyTier.HEAVY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_27", "kaito", "jlpt n1 + uni exams", StudyTier.HEAVY, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_28", "rachel.c", "pharmacy finals", StudyTier.HEAVY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_29", "ethan_w", "", StudyTier.HEAVY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_30", "yejin", "architecture studio + theory", StudyTier.HEAVY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_31", "devon.p", "actuarial exam p", StudyTier.HEAVY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_32", "sara.m", "dental boards prep", StudyTier.HEAVY, Chronotype.NIGHT_OWL),

        // --- 18 Steady Students (5.5h–8.8h daily target) ---
        PersonaSpec("sim_33", "alex_k", "cs undergrad · quiet focus", StudyTier.STEADY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_34", "mika", "reading + notes", StudyTier.STEADY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_35", "jun.w", "spm trial prep", StudyTier.STEADY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_36", "olivia.d", "psych research methods", StudyTier.STEADY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_37", "samir", "backend & rust", StudyTier.STEADY, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_38", "yuri.h", "piano + music theory", StudyTier.STEADY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_39", "ben_t", "stats & econometrics", StudyTier.STEADY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_40", "grace.y", "consistent every day", StudyTier.STEADY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_41", "leo.z", "thermodynamics", StudyTier.STEADY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_42", "hyerin", "", StudyTier.STEADY, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_43", "owen.r", "history essays", StudyTier.STEADY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_44", "ananya", "bioinformatics lab", StudyTier.STEADY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_45", "ren_", "linear opt & proofs", StudyTier.STEADY, Chronotype.NIGHT_OWL),
        PersonaSpec("sim_46", "zoe.l", "french b2 + uni", StudyTier.STEADY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_47", "marcus", "civil service exam", StudyTier.STEADY, Chronotype.EARLY_BIRD),
        PersonaSpec("sim_48", "tina.c", "accounting midterms", StudyTier.STEADY, Chronotype.LATE_GRINDER),
        PersonaSpec("sim_49", "farah", "med year 2", StudyTier.STEADY, Chronotype.DAY_BALANCED),
        PersonaSpec("sim_50", "kyle.j", "late night focus", StudyTier.STEADY, Chronotype.NIGHT_OWL)
    )

    private data class DayCache(
        val todayIso: String,
        val todaySchedules: List<Pair<PersonaSpec, List<StudyBlock>>>,
        val past34ByUid: Map<String, Map<String, Long>>
    )

    @Volatile
    private var dayCache: DayCache? = null

    fun partnerCount(): Int = PERSONAS.size

    /**
     * Generates the 50 simulated [PublicProfile] entries evaluated at [nowMillis] for [todayIso].
     * Uses a per-day in-memory cache so 1-second UI ticks remain sub-millisecond.
     */
    fun buildProfiles(todayIso: String, nowMillis: Long): List<PublicProfile> {
        val cache = getOrBuildDayCache(todayIso)
        return cache.todaySchedules.map { (spec, blocks) ->
            var loggedTodaySec = 0L
            var studying = false
            var activeStartMs: Long? = null

            for (block in blocks) {
                when {
                    block.endMillis <= nowMillis -> {
                        loggedTodaySec += block.durationSeconds
                    }
                    block.startMillis <= nowMillis && nowMillis < block.endMillis -> {
                        studying = true
                        activeStartMs = block.startMillis
                        break
                    }
                    else -> break
                }
            }

            val baseHistory = cache.past34ByUid[spec.uid].orEmpty()
            val fullHistory = if (loggedTodaySec > 0L) {
                HashMap<String, Long>(baseHistory.size + 1).apply {
                    putAll(baseHistory)
                    put(todayIso, loggedTodaySec)
                }
            } else {
                baseHistory
            }

            PublicProfile(
                id = spec.uid,
                uid = spec.uid,
                displayName = spec.displayName,
                bio = spec.bio,
                photoUrl = null,
                badge = BADGE_MEMBER,
                visibility = VISIBILITY_GLOBAL,
                banned = false,
                studying = studying,
                activeSessionStartMillis = activeStartMs,
                todayStudyDate = todayIso,
                todayStudySeconds = loggedTodaySec,
                recentDailySeconds = fullHistory
            )
        }
    }

    /** Exposed for unit tests to inspect deterministic schedules for a single day. */
    internal fun generateDayBlocksForTest(uid: String, studyDateIso: String): List<StudyBlock> {
        val spec = PERSONAS.first { it.uid == uid }
        return generateDayBlocks(spec, studyDateIso)
    }

    private fun getOrBuildDayCache(todayIso: String): DayCache {
        val existing = dayCache
        if (existing != null && existing.todayIso == todayIso) return existing

        synchronized(this) {
            val recheck = dayCache
            if (recheck != null && recheck.todayIso == todayIso) return recheck

            val pastDates = (1..34).map { offset -> LocalDay.plusDays(todayIso, -offset) }
            val todaySchedules = PERSONAS.map { spec ->
                spec to generateDayBlocks(spec, todayIso)
            }
            val pastMap = HashMap<String, Map<String, Long>>(PERSONAS.size)
            for (spec in PERSONAS) {
                val dailyMap = HashMap<String, Long>(34)
                for (iso in pastDates) {
                    val totalSec = generateDayBlocks(spec, iso).sumOf { it.durationSeconds }
                    if (totalSec > 0L) {
                        dailyMap[iso] = totalSec
                    }
                }
                pastMap[spec.uid] = dailyMap
            }

            val built = DayCache(
                todayIso = todayIso,
                todaySchedules = todaySchedules,
                past34ByUid = pastMap
            )
            dayCache = built
            return built
        }
    }

    private fun generateDayBlocks(spec: PersonaSpec, studyDateIso: String): List<StudyBlock> {
        val dayStartMs = LocalDay.studyDayStartMillis(studyDateIso)
        val dayEndMs = LocalDay.studyDayEndMillis(studyDateIso)
        val rng = SeededRng(hashSeed(spec.uid, studyDateIso))

        val tier = spec.tier
        val chrono = spec.chronotype

        // Natural day-to-day human variance: mostly regular, occasional lighter recovery or sprint day
        val moodRoll = rng.nextInt(100)
        val baseTargetMin = rng.nextInt(tier.minTargetMinutes, tier.maxTargetMinutes)
        val targetSeconds = when {
            // Lighter recovery day (~10% for ultra/heavy, ~15% for steady)
            moodRoll < (if (tier == StudyTier.STEADY) 15 else 10) -> {
                val factor = 0.58 + rng.nextInt(22) / 100.0
                (baseTargetMin * factor * 60.0).toLong()
            }
            // High-focus sprint day (~10%)
            moodRoll >= 90 -> {
                val factor = 1.02 + rng.nextInt(5) / 100.0
                (baseTargetMin * factor * 60.0).toLong()
            }
            else -> baseTargetMin * 60L + rng.nextInt(0, 59)
        }.coerceAtMost(9L * 3600L + 25L * 60L) // Top ceiling ~9h 25m on peak days

        val startOffsetMin = rng.nextInt(chrono.startOffsetMinRange.first, chrono.startOffsetMinRange.last)
        val hardEndMs = min(dayEndMs - 60_000L, dayStartMs + chrono.endOffsetMinMax * 60_000L)
        val meal1StartMs = dayStartMs + (chrono.meal1OffsetMin + rng.nextInt(-30, 35)) * 60_000L
        val meal2StartMs = dayStartMs + (chrono.meal2OffsetMin + rng.nextInt(-30, 40)) * 60_000L
        var tookMeal1 = false
        var tookMeal2 = false

        var cursorMs = dayStartMs + startOffsetMin * 60_000L + rng.nextInt(0, 59) * 1000L
        var accumulatedSec = 0L
        val blocks = ArrayList<StudyBlock>(14)

        while (accumulatedSec < targetSeconds && cursorMs + 15 * 60_000L < hardEndMs) {
            val remainingSec = targetSeconds - accumulatedSec
            val rawBlockSec = rng.nextInt(tier.minBlockMinutes, tier.maxBlockMinutes) * 60L + rng.nextInt(0, 59)
            val chosenSec = if (remainingSec <= rawBlockSec + 12 * 60L) {
                remainingSec
            } else {
                min(rawBlockSec, remainingSec)
            }

            val blockStart = cursorMs
            val blockEnd = min(blockStart + chosenSec * 1000L, hardEndMs)
            val actualSec = (blockEnd - blockStart) / 1000L
            if (actualSec < 180L) break

            blocks.add(StudyBlock(blockStart, blockEnd))
            accumulatedSec += actualSec

            if (accumulatedSec >= targetSeconds) break

            // Decide break length: meal gap vs. regular break
            val breakSec = when {
                !tookMeal1 && blockEnd >= meal1StartMs -> {
                    tookMeal1 = true
                    rng.nextInt(38, 58) * 60L + rng.nextInt(0, 59)
                }
                !tookMeal2 && blockEnd >= meal2StartMs -> {
                    tookMeal2 = true
                    rng.nextInt(40, 62) * 60L + rng.nextInt(0, 59)
                }
                else -> {
                    val extraPause = if (rng.nextInt(100) < 15) rng.nextInt(10, 22) else 0
                    (rng.nextInt(tier.minBreakMinutes, tier.maxBreakMinutes) + extraPause) * 60L +
                        rng.nextInt(0, 59)
                }
            }

            cursorMs = blockEnd + breakSec * 1000L
        }

        return blocks
    }

    private fun hashSeed(uid: String, isoDate: String): Long {
        var h = 0x9E3779B97F4A7C15UL.toLong()
        val key = "$uid|$isoDate|ticksh_sim_v1"
        for (ch in key) {
            h = (h xor ch.code.toLong()) * 0xBF58476D1CE4E5B9UL.toLong()
            h = h xor (h ushr 31)
        }
        return if (h == 0L) 0x517CC1B727220A95L else h
    }

    private class SeededRng(private var state: Long) {
        fun nextLong(): Long {
            state += 0x9E3779B97F4A7C15UL.toLong()
            var z = state
            z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
            z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
            return z xor (z ushr 31)
        }

        fun nextInt(bound: Int): Int {
            if (bound <= 1) return 0
            val v = nextLong() ushr 1
            return (v % bound.toLong()).toInt()
        }

        fun nextInt(minInclusive: Int, maxInclusive: Int): Int {
            if (maxInclusive <= minInclusive) return minInclusive
            return minInclusive + nextInt(maxInclusive - minInclusive + 1)
        }
    }
}
