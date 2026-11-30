package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class GitaFirestoreRepository private constructor(
    private val dbProvider: () -> FirebaseFirestore,
    private val isOnlineProvider: () -> Boolean
) {

    constructor(db: FirebaseFirestore) : this({ db }, { true })

    constructor(context: Context) : this(
        dbProvider = {
            val appCtx = context.applicationContext
            FirebaseFirestore.getInstance(
                appCtx.getString(R.string.firestore_database_id)
            ).apply {
                runCatching {
                    firestoreSettings = firestoreSettings {
                        setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    }
                }
            }
        },
        isOnlineProvider = {
            NetworkMonitor.getInstance(context.applicationContext).isCurrentlyOnline()
        }
    )

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "spideylame@gmail.com"
        private const val OFFLINE_WRITE_GRACE_MS = 350L
    }

    private val db: FirebaseFirestore by lazy { dbProvider() }
    private val authOrNull: FirebaseAuth?
        get() = runCatching { Firebase.auth }.getOrNull()

    private fun requireUserId(): String {
        return authOrNull?.currentUser?.uid
            ?: throw IllegalStateException("कृपया प्रथम साइन इन करा.")
    }

    /**
     * Firestore persists mutations to its local disk cache immediately and syncs automatically
     * once connectivity returns, but [Task.await] waits for server ACK. When offline, we queue
     * the write and return immediately after a brief grace window so UI never hangs!
     */
    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitOfflineSafe() {
        if (isOnlineProvider()) {
            withTimeoutOrNull(8_000L) { await() }
        } else {
            withTimeoutOrNull(OFFLINE_WRITE_GRACE_MS) { await() }
        }
    }

    fun isCurrentUserBootstrapAdmin(): Boolean {
        val user = authOrNull?.currentUser ?: return false
        return user.email == BOOTSTRAP_ADMIN_EMAIL && user.isEmailVerified
    }

    // --- 1. BOOKMARKS ---

    fun observeBookmarks(): Flow<List<UserBookmark>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/bookmarks"
        emitAll(
            db.collection("users").document(uid).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserBookmark::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveOrUpdateBookmark(
        shloka: ShlokaContent,
        completed: Boolean,
        personalNote: String?,
        alreadyExists: Boolean
    ): Result<Unit> {
        var docPath = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/bookmarks/${shloka.id}"
        return try {
            val uid = requireUserId()
            val safeId = shloka.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(safeId)
            docPath = docRef.path

            val sanitizedNote = personalNote?.trim()?.take(500)
            if (alreadyExists) {
                val updateMap = mutableMapOf<String, Any>(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (sanitizedNote != null) {
                    updateMap["personalNote"] = sanitizedNote
                }
                docRef.update(updateMap).awaitOfflineSafe()
            } else {
                val createMap = mutableMapOf<String, Any?>(
                    "chapter" to shloka.chapter.coerceIn(1, 18),
                    "verse" to shloka.verse.coerceIn(1, 78),
                    "sanskritPreview" to shloka.sanskritDevanagari.trim().take(290).ifBlank { "श्लोक" },
                    "marathiSummary" to shloka.marathiMeaning.trim().take(390).ifBlank { "मराठी अर्थ" },
                    "completed" to completed,
                    "personalNote" to sanitizedNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createMap).awaitOfflineSafe()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (alreadyExists) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBookmarkCompleted(shlokaId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/bookmarks/$shlokaId"
        return try {
            val uid = requireUserId()
            val safeId = shlokaId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeBookmark(shlokaId: String): Result<Unit> {
        var docPath = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/bookmarks/$shlokaId"
        return try {
            val uid = requireUserId()
            val safeId = shlokaId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(safeId)
            docPath = docRef.path
            docRef.delete().awaitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- 2. ASK GITA QUESTIONS ---

    fun observeQuestions(): Flow<List<GitaQuestionRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/questions"
        emitAll(
            db.collection("users").document(uid).collection("questions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GitaQuestionRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveQuestionAnswer(
        questionText: String,
        answer: AskGitaAiAnswer
    ): Result<Unit> {
        var docPath = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/questions"
        return try {
            val uid = requireUserId()
            val cleanQuestion = questionText.trim().take(490)
            require(cleanQuestion.length >= 3) { "प्रश्न किमान ३ अक्षरांचा असावा." }

            val docRef = db.collection("users").document(uid).collection("questions").document()
            docPath = docRef.path
            val payload = mapOf(
                "questionText" to cleanQuestion,
                "shlokaRef" to answer.shlokaRef.trim().take(95).ifBlank { "श्रीमद्भगवद्गीता" },
                "sanskritVerse" to answer.sanskritVerse.trim().take(590).ifBlank { "ॐ" },
                "marathiAnswer" to answer.marathiAnswer.trim().take(1950).ifBlank { "गीता मार्गदर्शन" },
                "seekhSummary" to answer.seekhSummary.trim().take(980).ifBlank { "बोध" },
                "actionSteps" to answer.actionSteps.map { it.trim().take(290) }.filter { it.isNotBlank() }.take(5),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).awaitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteQuestion(questionId: String): Result<Unit> {
        var docPath = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/questions/$questionId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("questions").document(questionId)
            docPath = docRef.path
            docRef.delete().awaitOfflineSafe()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Deletes all cloud-stored personal bookmarks and Ask Gita question history for the
     * currently signed-in user (Google Play User Data Deletion compliance).
     */
    suspend fun deleteAllUserData(): Result<Unit> {
        var docPath = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            val bookmarksSnap = userDoc.collection("bookmarks").get().await()
            val questionsSnap = userDoc.collection("questions").get().await()
            val partnerSnap = runCatching {
                db.collection("partner_requests")
                    .whereEqualTo("submitterUid", uid)
                    .get()
                    .await()
            }.getOrNull()

            val allRefs = buildList {
                bookmarksSnap.documents.forEach { add(it.reference) }
                questionsSnap.documents.forEach { add(it.reference) }
                partnerSnap?.documents?.forEach { add(it.reference) }
            }

            // Firestore batches allow up to 500 ops each
            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- 3. PARTNER PORTAL (APPROVED SHOWCASE, MY REQUESTS, ADMIN MODERATION) ---

    fun observeApprovedPartners(): Flow<List<PartnerRequest>> = flow {
        val uid = requireUserId()
        val path = "partner_requests[status=APPROVED]"
        emitAll(
            db.collection("partner_requests")
                .whereEqualTo("status", PartnerStatus.APPROVED.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PartnerRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyPartnerRequests(): Flow<List<PartnerRequest>> = flow {
        val uid = requireUserId()
        val path = "partner_requests[submitterUid=$uid]"
        emitAll(
            db.collection("partner_requests")
                .whereEqualTo("submitterUid", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PartnerRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePendingAdminRequests(): Flow<List<PartnerRequest>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserBootstrapAdmin()) {
            emit(emptyList())
            return@flow
        }
        val path = "partner_requests[status=PENDING_REVIEW]"
        emitAll(
            db.collection("partner_requests")
                .whereEqualTo("status", PartnerStatus.PENDING_REVIEW.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PartnerRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun submitPartnerRequest(
        organizationName: String,
        category: PartnerCategory,
        headlineMarathi: String,
        descriptionMarathi: String,
        placementType: PartnerPlacementType,
        destinationUrl: String,
        aiCheck: PartnerAiCheckResult
    ): Result<Unit> {
        var docPath = "partner_requests"
        return try {
            val uid = requireUserId()
            val cleanOrg = organizationName.trim().take(100)
            val cleanHeadline = headlineMarathi.trim().take(140)
            val cleanDesc = descriptionMarathi.trim().take(600)
            val cleanUrl = destinationUrl.trim().take(250)

            require(cleanOrg.length >= 2) { "संस्थेचे नाव किमान २ अक्षरांचे असावे." }
            require(cleanHeadline.length >= 5) { "शीर्षक किमान ५ अक्षरांचे असावे." }
            require(cleanDesc.length >= 10) { "माहिती किमान १० अक्षरांची असावी." }
            require(cleanUrl.isEmpty() || cleanUrl.startsWith("https://")) {
                "वेबसाइट लिंक https:// ने सुरू व्हावी."
            }

            val docRef = db.collection("partner_requests").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "submitterUid" to uid,
                "organizationName" to cleanOrg,
                "category" to category.name,
                "headlineMarathi" to cleanHeadline,
                "descriptionMarathi" to cleanDesc,
                "placementType" to placementType.name,
                "destinationUrl" to cleanUrl.ifEmpty { null },
                "aiAlignmentScore" to aiCheck.score.coerceIn(0, 100),
                "aiReviewSummary" to aiCheck.summaryMarathi.trim().take(390).ifBlank { "आध्यात्मिक तपासणी पूर्ण." },
                "status" to PartnerStatus.PENDING_REVIEW.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun moderatePartnerRequest(
        requestId: String,
        newStatus: PartnerStatus,
        reviewerNote: String
    ): Result<Unit> {
        var docPath = "partner_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID cannot be blank" }
            val docRef = db.collection("partner_requests").document(requestId)
            docPath = docRef.path
            val updateMap = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanNote = reviewerNote.trim().take(290)
            if (cleanNote.isNotEmpty()) {
                updateMap["reviewerNote"] = cleanNote
            }
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePartnerRequest(requestId: String): Result<Unit> {
        var docPath = "partner_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("partner_requests").document(requestId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
