package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val dailyResetHour: Long = LocalDay.RESET_HOUR.toLong(),
    val totalFocusSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val note: String = "",
    val dueDate: String = LocalDay.today(),
    val completed: Boolean = false,
    val completedAtMillis: Long? = null,
    val completedDate: String? = null,
    val reminderTimeMillis: Long? = null,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FocusSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studyDate: String = LocalDay.today(),
    val startTimeMillis: Long = 0L,
    val endTimeMillis: Long = 0L,
    val durationSeconds: Long = 0L,
    val label: String = "Focus session",
    val note: String = "",
    val manual: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExam(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val examDate: String = LocalDay.today(),
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
