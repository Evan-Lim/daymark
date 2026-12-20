package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

const val APP_OWNER_EMAIL = "penangmapper15@gmail.com"
const val GLOBAL_TEAM_ID = "global"
const val BADGE_OWNER = "owner"
const val BADGE_ADMIN = "admin"
const val BADGE_MEMBER = "member"
const val VISIBILITY_GLOBAL = "global"
const val VISIBILITY_BANNED = "banned"

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId
    val id: String = "",
    val uid: String = "",
    val displayName: String = "Member",
    val bio: String = "",
    val photoUrl: String? = null,
    val badge: String = BADGE_MEMBER,
    val visibility: String = VISIBILITY_GLOBAL,
    val banned: Boolean = false,
    val studying: Boolean = false,
    val activeSessionStartMillis: Long? = null,
    val todayStudyDate: String = LocalDay.today(),
    val todayStudySeconds: Long = 0L,
    val recentDailySeconds: Map<String, Long> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val isOwnerRole: Boolean get() = badge == BADGE_OWNER
    val isAdminRole: Boolean get() = badge == BADGE_ADMIN

    fun studySecondsForDate(dateIso: String, todayIso: String, nowMillis: Long): Long {
        val baseLogged = if (dateIso == todayStudyDate) {
            maxOf(todayStudySeconds, recentDailySeconds[dateIso] ?: 0L)
        } else {
            recentDailySeconds[dateIso] ?: 0L
        }
        if (dateIso == todayIso && studying && activeSessionStartMillis != null && !banned) {
            val todayStartMs = LocalDay.studyDayStartMillis(todayIso)
            val effectiveStart = maxOf(activeSessionStartMillis, todayStartMs)
            val liveSec = ((nowMillis - effectiveStart) / 1000L).coerceIn(0L, 86_400L)
            return baseLogged + liveSec
        }
        return baseLogged
    }

    fun initialLetter(): String {
        return displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    }
}

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId
    val id: String = "",
    val uid: String = "",
    val grantedBy: String = "",
    val active: Boolean = true,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTeam(
    @DocumentId
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun inviteLink(): String = "ticksh://join/$inviteCode"
}

@Keep
@IgnoreExtraProperties
data class TeamInvite(
    @DocumentId
    val id: String = "",
    val code: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val creatorUid: String = "",
    val createdAt: Timestamp? = null
)
