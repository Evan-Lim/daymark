package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max

class TickCloudRepository(
    private val db: FirebaseFirestore,
    private val localTaskDao: TaskDao? = null,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localTaskDao = AppDatabase.getInstance(context.applicationContext).taskDao()
    )

    private fun requireSignedInUser(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user access.")
        }
        return uid
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            requireSignedInUser(uid)
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = (user.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: "Focus User").take(100)
            val safeEmail = user.email?.trim()?.take(200)
            val safePhoto = user.photoUrl?.toString()?.take(500)

            if (!snap.exists()) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "dailyResetHour" to LocalDay.RESET_HOUR,
                    "totalFocusSeconds" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) updateMap["email"] = safeEmail
                if (safePhoto != null) updateMap["photoUrl"] = safePhoto
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeTasks(userId: String): Flow<List<CloudTask>> = flow {
        requireSignedInUser(userId)
        val path = "users/$userId/tasks"
        emitAll(
            db.collection("users").document(userId).collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSessions(userId: String): Flow<List<FocusSession>> = flow {
        requireSignedInUser(userId)
        val path = "users/$userId/sessions"
        emitAll(
            db.collection("users").document(userId).collection("sessions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FocusSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeExams(userId: String): Flow<List<CloudExam>> = flow {
        requireSignedInUser(userId)
        val path = "users/$userId/exams"
        emitAll(
            db.collection("users").document(userId).collection("exams")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudExam::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncTasksToLocalWidgetCache(tasks: List<CloudTask>) {
        val dao = localTaskDao ?: return
        val entities = tasks.map { task ->
            TaskEntity(
                id = stableLocalId(task.id),
                cloudId = task.id,
                title = task.title,
                note = task.note,
                dueDate = task.dueDate,
                isCompleted = task.completed,
                completedAtMillis = task.completedAtMillis,
                completedDate = task.completedDate,
                reminderTimeMillis = task.reminderTimeMillis,
                createdAtMillis = task.createdAtMillis
            )
        }
        dao.replaceAllTasks(entities)
    }

    suspend fun clearLocalWidgetCache() {
        localTaskDao?.clearAll()
    }

    suspend fun createTask(
        userId: String,
        title: String,
        note: String,
        dueDate: String,
        reminderTimeMillis: Long?
    ): Result<CloudTask> {
        val path = "users/$userId/tasks"
        return try {
            requireSignedInUser(userId)
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Task title must not be blank" }
            val cleanNote = note.trim().take(1000)
            val cleanDue = if (dueDate.length == 10) dueDate else LocalDay.today()
            val nowMs = System.currentTimeMillis()

            val docRef = db.collection("users").document(userId).collection("tasks").document()
            val payload = mapOf(
                "userId" to userId,
                "title" to cleanTitle,
                "note" to cleanNote,
                "dueDate" to cleanDue,
                "completed" to false,
                "reminderTimeMillis" to reminderTimeMillis?.takeIf { it > 0L },
                "createdAtMillis" to nowMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(
                CloudTask(
                    id = docRef.id,
                    userId = userId,
                    title = cleanTitle,
                    note = cleanNote,
                    dueDate = cleanDue,
                    completed = false,
                    reminderTimeMillis = reminderTimeMillis?.takeIf { it > 0L },
                    createdAtMillis = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(
        userId: String,
        taskId: String,
        title: String,
        note: String,
        dueDate: String,
        reminderTimeMillis: Long?
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            requireSignedInUser(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank" }
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Task title must not be blank" }
            val cleanNote = note.trim().take(1000)
            val cleanDue = if (dueDate.length == 10) dueDate else LocalDay.today()

            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "note" to cleanNote,
                "dueDate" to cleanDue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (reminderTimeMillis != null && reminderTimeMillis > 0L) {
                updates["reminderTimeMillis"] = reminderTimeMillis
            } else {
                updates["reminderTimeMillis"] = FieldValue.delete()
            }

            db.collection("users").document(userId)
                .collection("tasks").document(taskId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompletion(
        userId: String,
        task: CloudTask,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<CloudTask> {
        val path = "users/$userId/tasks/${task.id}"
        return try {
            requireSignedInUser(userId)
            require(task.id.isNotBlank()) { "Task ID must not be blank" }
            val newCompleted = !task.completed
            val todayStudy = LocalDay.studyDateForMillis(nowMillis)

            val updates = mutableMapOf<String, Any>(
                "completed" to newCompleted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newCompleted) {
                updates["completedAtMillis"] = nowMillis
                updates["completedDate"] = todayStudy
            } else {
                updates["completedAtMillis"] = FieldValue.delete()
                updates["completedDate"] = FieldValue.delete()
            }

            db.collection("users").document(userId)
                .collection("tasks").document(task.id)
                .update(updates)
                .await()

            Result.success(
                task.copy(
                    completed = newCompleted,
                    completedAtMillis = if (newCompleted) nowMillis else null,
                    completedDate = if (newCompleted) todayStudy else null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskCompletedByCloudId(
        cloudTaskId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/tasks/$cloudTaskId"
        return try {
            if (cloudTaskId.isBlank()) return Result.success(Unit)
            val todayStudy = LocalDay.studyDateForMillis(nowMillis)
            db.collection("users").document(uid)
                .collection("tasks").document(cloudTaskId)
                .update(
                    mapOf(
                        "completed" to true,
                        "completedAtMillis" to nowMillis,
                        "completedDate" to todayStudy,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun moveTaskToDate(userId: String, taskId: String, newDueDate: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            requireSignedInUser(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(userId)
                .collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "dueDate" to newDueDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            requireSignedInUser(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(userId)
                .collection("tasks").document(taskId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreTask(userId: String, task: CloudTask): Result<Unit> {
        val docId = task.id.takeIf { it.isNotBlank() }
        val path = "users/$userId/tasks/${docId ?: "new"}"
        return try {
            requireSignedInUser(userId)
            val col = db.collection("users").document(userId).collection("tasks")
            val docRef = if (docId != null) col.document(docId) else col.document()
            val payload = mapOf(
                "userId" to userId,
                "title" to task.title.trim().take(200),
                "note" to task.note.trim().take(1000),
                "dueDate" to task.dueDate,
                "completed" to task.completed,
                "completedAtMillis" to task.completedAtMillis,
                "completedDate" to task.completedDate,
                "reminderTimeMillis" to task.reminderTimeMillis,
                "createdAtMillis" to max(1L, task.createdAtMillis),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun logFocusSession(
        userId: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        label: String = "Focus session",
        note: String = "",
        manual: Boolean = false
    ): Result<List<FocusSession>> {
        val path = "users/$userId/sessions"
        return try {
            requireSignedInUser(userId)
            val segments = LocalDay.splitSessionAcrossReset(startTimeMillis, endTimeMillis)
            if (segments.isEmpty()) return Result.success(emptyList())

            val cleanLabel = label.trim().ifBlank { "Focus session" }.take(120)
            val cleanNote = note.trim().take(500)
            val createdList = mutableListOf<FocusSession>()
            var addedSecondsTotal = 0L

            val sessionsCol = db.collection("users").document(userId).collection("sessions")
            for ((idx, segment) in segments.withIndex()) {
                val (studyDate, segStart, segEnd) = segment
                val durationSec = ((segEnd - segStart) / 1000L).coerceAtLeast(1L).coerceAtMost(86400L)
                val docRef = if (manual) {
                    sessionsCol.document()
                } else {
                    sessionsCol.document("auto_${startTimeMillis}_${idx}")
                }
                if (!manual) {
                    val existingSnap = docRef.get().await()
                    if (existingSnap.exists()) {
                        continue
                    }
                }
                val payload = mapOf(
                    "userId" to userId,
                    "studyDate" to studyDate,
                    "startTimeMillis" to segStart,
                    "endTimeMillis" to max(segStart + 1000L, segEnd),
                    "durationSeconds" to durationSec,
                    "label" to cleanLabel,
                    "note" to cleanNote,
                    "manual" to manual,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                addedSecondsTotal += durationSec
                createdList.add(
                    FocusSession(
                        id = docRef.id,
                        userId = userId,
                        studyDate = studyDate,
                        startTimeMillis = segStart,
                        endTimeMillis = max(segStart + 1000L, segEnd),
                        durationSeconds = durationSec,
                        label = cleanLabel,
                        note = cleanNote,
                        manual = manual
                    )
                )
            }

            if (addedSecondsTotal > 0L) {
                try {
                    db.collection("users").document(userId).update(
                        mapOf(
                            "totalFocusSeconds" to FieldValue.increment(addedSecondsTotal),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                    // Non-fatal if profile doc has not been created yet
                }
            }
            Result.success(createdList)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFocusSession(
        userId: String,
        sessionId: String,
        studyDate: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        label: String,
        note: String
    ): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            requireSignedInUser(userId)
            require(sessionId.isNotBlank())
            require(endTimeMillis > startTimeMillis) { "End time must be after start time" }
            val durationSec = ((endTimeMillis - startTimeMillis) / 1000L).coerceIn(1L, 86400L)
            val cleanLabel = label.trim().ifBlank { "Focus session" }.take(120)
            val cleanNote = note.trim().take(500)

            db.collection("users").document(userId)
                .collection("sessions").document(sessionId)
                .update(
                    mapOf(
                        "studyDate" to studyDate,
                        "startTimeMillis" to startTimeMillis,
                        "endTimeMillis" to endTimeMillis,
                        "durationSeconds" to durationSec,
                        "label" to cleanLabel,
                        "note" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFocusSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            requireSignedInUser(userId)
            require(sessionId.isNotBlank())
            db.collection("users").document(userId)
                .collection("sessions").document(sessionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createExam(
        userId: String,
        title: String,
        examDate: String
    ): Result<CloudExam> {
        val path = "users/$userId/exams"
        return try {
            requireSignedInUser(userId)
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Exam title must not be blank" }
            val cleanDate = if (examDate.length == 10) examDate else LocalDay.today()
            val nowMs = System.currentTimeMillis()
            val docRef = db.collection("users").document(userId).collection("exams").document()
            val payload = mapOf(
                "userId" to userId,
                "title" to cleanTitle,
                "examDate" to cleanDate,
                "createdAtMillis" to nowMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                CloudExam(
                    id = docRef.id,
                    userId = userId,
                    title = cleanTitle,
                    examDate = cleanDate,
                    createdAtMillis = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExam(
        userId: String,
        examId: String,
        title: String,
        examDate: String
    ): Result<Unit> {
        val path = "users/$userId/exams/$examId"
        return try {
            requireSignedInUser(userId)
            require(examId.isNotBlank())
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Exam title must not be blank" }
            val cleanDate = if (examDate.length == 10) examDate else LocalDay.today()
            db.collection("users").document(userId)
                .collection("exams").document(examId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "examDate" to cleanDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExam(userId: String, examId: String): Result<Unit> {
        val path = "users/$userId/exams/$examId"
        return try {
            requireSignedInUser(userId)
            require(examId.isNotBlank())
            db.collection("users").document(userId)
                .collection("exams").document(examId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun stableLocalId(cloudId: String): Long {
            var h = 1125899906842597L
            for (ch in cloudId) {
                h = 31L * h + ch.code.toLong()
            }
            return (h and 0x7FFF_FFFFL).coerceAtLeast(1L)
        }
    }
}
