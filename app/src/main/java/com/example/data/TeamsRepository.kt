package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

/**
 * Firestore repository for tick.sh Teams, non-PII public study profiles,
 * invite links/codes, and Owner/Admin moderation controls.
 */
class TeamsRepository(
    private val firestore: FirebaseFirestore
) {
    private val publicProfiles get() = firestore.collection("publicProfiles")
    private val adminsCollection get() = firestore.collection("admins")
    private val teamsCollection get() = firestore.collection("teams")
    private val invitesCollection get() = firestore.collection("teamInvites")

    private fun requireSignedInUid(): String {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) throw IllegalStateException("User must be signed in.")
        return uid
    }

    // --- Real-time Observers ---

    fun observeMyPublicProfile(userId: String): Flow<PublicProfile?> {
        require(userId.isNotBlank())
        return publicProfiles.document(userId).snapshots().map { doc ->
            if (!doc.exists()) null else doc.toPublicProfileSafe()
        }
    }

    fun observeGlobalPublicProfiles(): Flow<List<PublicProfile>> {
        return publicProfiles
            .whereEqualTo("visibility", VISIBILITY_GLOBAL)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toPublicProfileSafe() }
            }
    }

    fun observeBannedProfiles(): Flow<List<PublicProfile>> {
        return publicProfiles
            .whereEqualTo("visibility", VISIBILITY_BANNED)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toPublicProfileSafe() }
            }
    }

    fun observeActiveAdmins(): Flow<List<AdminRecord>> {
        return adminsCollection
            .whereEqualTo("active", true)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
    }

    fun observeMyTeams(userId: String): Flow<List<StudyTeam>> {
        require(userId.isNotBlank())
        return teamsCollection
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(StudyTeam::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
    }

    fun observeAllTeamsForAdmin(): Flow<List<StudyTeam>> {
        return teamsCollection
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(StudyTeam::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
    }

    // --- Public Profile Lifecycle & Live Study Sync ---

    suspend fun ensurePublicProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "publicProfiles/$uid"
        return try {
            requireSignedInUid()
            val ref = publicProfiles.document(uid)
            val snap = ref.get().await()
            val isOwnerEmail = user.email.equals(APP_OWNER_EMAIL, ignoreCase = true) && user.isEmailVerified
            val todayIso = LocalDay.today()

            if (!snap.exists()) {
                val safeName = ContentModerationValidator.sanitizeInitialDisplayName(user.displayName)
                val payload = mutableMapOf<String, Any?>(
                    "uid" to uid,
                    "displayName" to safeName,
                    "bio" to "",
                    "photoUrl" to user.photoUrl?.toString(),
                    "badge" to if (isOwnerEmail) BADGE_OWNER else BADGE_MEMBER,
                    "visibility" to VISIBILITY_GLOBAL,
                    "banned" to false,
                    "studying" to false,
                    "todayStudyDate" to todayIso,
                    "todayStudySeconds" to 0L,
                    "recentDailySeconds" to emptyMap<String, Long>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val existing = snap.toPublicProfileSafe()
                if (existing != null && !existing.banned && isOwnerEmail && existing.badge != BADGE_OWNER) {
                    ref.update(
                        mapOf(
                            "badge" to BADGE_OWNER,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMyPublicIdentity(
        userId: String,
        displayName: String,
        bio: String
    ): Result<Unit> {
        val path = "publicProfiles/$userId"
        return try {
            val uid = requireSignedInUid()
            require(uid == userId)
            val nameRes = ContentModerationValidator.validateDisplayName(displayName)
            if (nameRes is ContentModerationValidator.ValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(nameRes.reason))
            }
            val bioRes = ContentModerationValidator.validateBio(bio)
            if (bioRes is ContentModerationValidator.ValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(bioRes.reason))
            }
            val cleanName = (nameRes as ContentModerationValidator.ValidationResult.Valid).cleaned
            val cleanBio = (bioRes as ContentModerationValidator.ValidationResult.Valid).cleaned

            publicProfiles.document(userId).update(
                mapOf(
                    "displayName" to cleanName,
                    "bio" to cleanBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncStudyStatus(
        userId: String,
        studying: Boolean,
        activeSessionStartMillis: Long?,
        todayStudyDate: String,
        todayStudySeconds: Long,
        recentDailySeconds: Map<String, Long>
    ): Result<Unit> {
        val path = "publicProfiles/$userId"
        return try {
            val uid = requireSignedInUid()
            require(uid == userId)
            val boundedRecent = recentDailySeconds.entries
                .sortedByDescending { it.key }
                .take(35)
                .associate { it.key to it.value.coerceIn(0L, 86_400L) }

            val updates = mutableMapOf<String, Any>(
                "studying" to studying,
                "activeSessionStartMillis" to (activeSessionStartMillis ?: FieldValue.delete()),
                "todayStudyDate" to todayStudyDate,
                "todayStudySeconds" to todayStudySeconds.coerceIn(0L, 86_400L),
                "recentDailySeconds" to boundedRecent,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            publicProfiles.document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Silently ignore if profile doesn't exist yet or user is banned
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Lightweight live-status sync used when toggling the timer from the 2x1 home screen widget. */
    suspend fun syncLiveWidgetStatus(
        userId: String,
        studying: Boolean,
        activeSessionStartMillis: Long?,
        todayStudyDate: String,
        todayStudySeconds: Long
    ): Result<Unit> {
        val path = "publicProfiles/$userId"
        return try {
            val uid = requireSignedInUid()
            require(uid == userId)
            val updates = mutableMapOf<String, Any>(
                "studying" to studying,
                "activeSessionStartMillis" to (activeSessionStartMillis ?: FieldValue.delete()),
                "todayStudyDate" to todayStudyDate,
                "todayStudySeconds" to todayStudySeconds.coerceIn(0L, 86_400L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            publicProfiles.document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Custom Team Creation, Invites & Membership ---

    suspend fun createCustomTeam(
        userId: String,
        name: String,
        description: String,
        existingCreatedCount: Int,
        isAdminOrOwner: Boolean
    ): Result<StudyTeam> {
        val teamId = "team_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "teams/$teamId"
        return try {
            val uid = requireSignedInUid()
            require(uid == userId)
            if (!isAdminOrOwner && existingCreatedCount >= ContentModerationValidator.MAX_TEAMS_PER_USER) {
                return Result.failure(
                    IllegalStateException("You can create up to ${ContentModerationValidator.MAX_TEAMS_PER_USER} custom teams.")
                )
            }
            val nameRes = ContentModerationValidator.validateTeamName(name)
            if (nameRes is ContentModerationValidator.ValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(nameRes.reason))
            }
            val descRes = ContentModerationValidator.validateTeamDescription(description)
            if (descRes is ContentModerationValidator.ValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(descRes.reason))
            }
            val cleanName = (nameRes as ContentModerationValidator.ValidationResult.Valid).cleaned
            val cleanDesc = (descRes as ContentModerationValidator.ValidationResult.Valid).cleaned

            // Generate collision-free 6-char invite code
            var inviteCode = generateInviteCode()
            repeat(5) {
                val existingInvite = invitesCollection.document(inviteCode).get().await()
                if (!existingInvite.exists()) return@repeat
                inviteCode = generateInviteCode()
            }

            val teamRef = teamsCollection.document(teamId)
            val inviteRef = invitesCollection.document(inviteCode)

            val batch = firestore.batch()
            batch.set(
                teamRef,
                mapOf(
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "inviteCode" to inviteCode,
                    "creatorUid" to userId,
                    "memberUids" to listOf(userId),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "code" to inviteCode,
                    "teamId" to teamId,
                    "teamName" to cleanName,
                    "creatorUid" to userId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                StudyTeam(
                    id = teamId,
                    name = cleanName,
                    description = cleanDesc,
                    inviteCode = inviteCode,
                    creatorUid = userId,
                    memberUids = listOf(userId)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinTeamByInvite(userId: String, rawCodeOrLink: String): Result<String> {
        val code = ContentModerationValidator.extractInviteCode(rawCodeOrLink)
            ?: return Result.failure(IllegalArgumentException("Enter a valid 6-character invite code or tick.sh link."))
        val invitePath = "teamInvites/$code"
        return try {
            val uid = requireSignedInUid()
            require(uid == userId)

            val inviteSnap = invitesCollection.document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invite code not found or expired."))
            }
            val invite = inviteSnap.toObject(TeamInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Invalid invite record."))

            teamsCollection.document(invite.teamId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(userId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(invite.teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, invitePath)
            Result.failure(e)
        }
    }

    suspend fun leaveTeam(userId: String, teamId: String): Result<Unit> {
        val path = "teams/$teamId"
        return try {
            val uid = requireSignedInUid()
            require(uid == userId)
            teamsCollection.document(teamId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(userId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun kickMemberFromTeam(teamId: String, targetUid: String): Result<Unit> {
        val path = "teams/$teamId"
        return try {
            requireSignedInUid()
            teamsCollection.document(teamId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTeamDetails(
        teamId: String,
        name: String,
        description: String
    ): Result<Unit> {
        val path = "teams/$teamId"
        return try {
            requireSignedInUid()
            val nameRes = ContentModerationValidator.validateTeamName(name)
            if (nameRes is ContentModerationValidator.ValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(nameRes.reason))
            }
            val descRes = ContentModerationValidator.validateTeamDescription(description)
            if (descRes is ContentModerationValidator.ValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(descRes.reason))
            }
            val cleanName = (nameRes as ContentModerationValidator.ValidationResult.Valid).cleaned
            val cleanDesc = (descRes as ContentModerationValidator.ValidationResult.Valid).cleaned

            teamsCollection.document(teamId).update(
                mapOf(
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeam(team: StudyTeam): Result<Unit> {
        val path = "teams/${team.id}"
        return try {
            requireSignedInUid()
            val batch = firestore.batch()
            batch.delete(teamsCollection.document(team.id))
            if (team.inviteCode.isNotBlank()) {
                batch.delete(invitesCollection.document(team.inviteCode))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Owner & Admin Moderation ---

    suspend fun moderateResetProfile(targetUid: String): Result<Unit> {
        val path = "publicProfiles/$targetUid"
        return try {
            requireSignedInUid()
            publicProfiles.document(targetUid).update(
                mapOf(
                    "displayName" to "Member",
                    "bio" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun moderateSetBanned(targetUid: String, banned: Boolean): Result<Unit> {
        val path = "publicProfiles/$targetUid"
        return try {
            requireSignedInUid()
            publicProfiles.document(targetUid).update(
                mapOf(
                    "banned" to banned,
                    "visibility" to if (banned) VISIBILITY_BANNED else VISIBILITY_GLOBAL,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun ownerSetAdminRole(targetUid: String, appoint: Boolean): Result<Unit> {
        val path = "admins/$targetUid"
        return try {
            val ownerUid = requireSignedInUid()
            val batch = firestore.batch()
            val adminRef = adminsCollection.document(targetUid)
            val profileRef = publicProfiles.document(targetUid)

            if (appoint) {
                batch.set(
                    adminRef,
                    mapOf(
                        "uid" to targetUid,
                        "grantedBy" to ownerUid,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    profileRef,
                    mapOf(
                        "badge" to BADGE_ADMIN,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.delete(adminRef)
                batch.update(
                    profileRef,
                    mapOf(
                        "badge" to BADGE_MEMBER,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toPublicProfileSafe(): PublicProfile? {
        val data = data ?: return null
        val rawRecent = data["recentDailySeconds"] as? Map<*, *>
        val parsedRecent = mutableMapOf<String, Long>()
        rawRecent?.forEach { (k, v) ->
            val key = k as? String
            val num = (v as? Number)?.toLong()
            if (key != null && num != null) {
                parsedRecent[key] = num.coerceAtLeast(0L)
            }
        }
        return PublicProfile(
            id = id,
            uid = (data["uid"] as? String) ?: id,
            displayName = (data["displayName"] as? String)?.ifBlank { "Member" } ?: "Member",
            bio = (data["bio"] as? String) ?: "",
            photoUrl = data["photoUrl"] as? String,
            badge = (data["badge"] as? String) ?: BADGE_MEMBER,
            visibility = (data["visibility"] as? String) ?: VISIBILITY_GLOBAL,
            banned = (data["banned"] as? Boolean) ?: false,
            studying = (data["studying"] as? Boolean) ?: false,
            activeSessionStartMillis = (data["activeSessionStartMillis"] as? Number)?.toLong(),
            todayStudyDate = (data["todayStudyDate"] as? String) ?: LocalDay.today(),
            todayStudySeconds = (data["todayStudySeconds"] as? Number)?.toLong() ?: 0L,
            recentDailySeconds = parsedRecent,
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    companion object {
        private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val secureRandom = SecureRandom()

        fun generateInviteCode(): String {
            return buildString(6) {
                repeat(6) {
                    append(INVITE_ALPHABET[secureRandom.nextInt(INVITE_ALPHABET.length)])
                }
            }
        }
    }
}
