package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.JudicialDao
import com.example.data.local.JudicialPreferences
import com.example.data.local.LocalCaseEntity
import com.example.data.local.LocalCompanionChatEntity
import com.example.data.local.LocalRefinementEntity
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.CompanionMessageDoc
import com.example.model.JudicialCase
import com.example.model.JudicialCaseDoc
import com.example.model.QualityGrade
import com.example.model.SyncStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class FirebaseCloudStatus(
    val isConnected: Boolean = false,
    val databaseId: String = "",
    val cloudCasesCount: Int = 0,
    val cloudChatsCount: Int = 0,
    val lastVerifiedMillis: Long = 0L,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

class JudicialRepository(
    private val dao: JudicialDao,
    private val db: FirebaseFirestore,
    private val prefs: JudicialPreferences,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeNetworkAvailability(): Flow<Boolean> = callbackFlow {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(true)
            awaitClose {}
            return@callbackFlow
        }

        fun checkOnline(): Boolean {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        trySend(checkOnline())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(checkOnline())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)
        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    // Offline-first Room streams
    fun observeLocalCases(uid: String): Flow<List<JudicialCase>> =
        dao.observeCases(uid).map { list -> list.map { it.toDomain() } }

    fun observeLocalRefinements(uid: String, caseId: String): Flow<List<ChatMessageItem>> =
        dao.observeRefinements(uid, caseId).map { list -> list.map { it.toDomain() } }

    fun observeLocalCompanionChats(uid: String): Flow<List<ChatMessageItem>> =
        dao.observeCompanionMessages(uid).map { list -> list.map { it.toDomain() } }

    fun observeTotalPendingSyncCount(uid: String): Flow<Int> =
        dao.observePendingTotalCount(uid)

    // Remote Firestore snapshot observer (syncs remote updates into Room)
    fun observeAndMergeRemoteCases(uid: String): Flow<Result<Unit>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid) { "Signed-in user mismatch." }
        val path = "users/$uid/cases"
        db.collection("users").document(uid).collection("cases")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot -> Result.success(snapshot) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                emit(Result.failure(firestoreError ?: error))
            }
            .collect { snapResult ->
                val snapshot = snapResult.getOrNull()
                if (snapshot == null) {
                    emit(Result.failure(snapResult.exceptionOrNull() ?: IllegalStateException("Remote sync paused or failed.")))
                    return@collect
                }
                val remoteDocs = snapshot.toObjects(
                    JudicialCaseDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val existingLocal = dao.getAllCasesOnce(uid).associateBy { it.id }
                val merged = remoteDocs.mapNotNull { doc ->
                    if (doc.id.isBlank()) return@mapNotNull null
                    val local = existingLocal[doc.id]
                    if (local != null && local.syncStatus == SyncStatus.PENDING_SYNC.name) {
                        // Preserve pending offline edits until pushed
                        local
                    } else {
                        LocalCaseEntity(
                            id = doc.id,
                            userId = uid,
                            caseNumber = doc.caseNumber,
                            ethiopianDate = doc.ethiopianDate,
                            caseType = doc.caseType,
                            judges = doc.judges,
                            plaintiffSummary = doc.plaintiffSummary.orEmpty(),
                            defendantSummary = doc.defendantSummary.orEmpty(),
                            draftContent = doc.draftContent,
                            qualityGrade = doc.qualityGrade,
                            sourceKind = doc.sourceKind,
                            fileName = doc.fileName,
                            keywordsJoined = doc.keywords.joinToString("||"),
                            syncStatus = SyncStatus.SYNCED.name,
                            createdAtMillis = doc.createdAt?.toDate()?.time ?: local?.createdAtMillis ?: System.currentTimeMillis(),
                            updatedAtMillis = doc.updatedAt?.toDate()?.time ?: local?.updatedAtMillis ?: System.currentTimeMillis()
                        )
                    }
                }
                if (merged.isNotEmpty()) {
                    dao.upsertCases(merged)
                }
                prefs.setLastSyncMillis(System.currentTimeMillis())
                emit(Result.success(Unit))
            }
    }

    fun observeAndMergeRemoteCompanionChats(uid: String): Flow<Result<Unit>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid) { "Signed-in user mismatch." }
        val path = "users/$uid/companionChats"
        db.collection("users").document(uid).collection("companionChats")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot -> Result.success(snapshot) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                emit(Result.failure(firestoreError ?: error))
            }
            .collect { snapResult ->
                val snapshot = snapResult.getOrNull()
                if (snapshot == null) {
                    emit(Result.failure(snapResult.exceptionOrNull() ?: IllegalStateException("Companion chat sync failed.")))
                    return@collect
                }
                val docs = snapshot.toObjects(
                    CompanionMessageDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val entities = docs.mapNotNull { doc ->
                    if (doc.id.isBlank()) return@mapNotNull null
                    LocalCompanionChatEntity(
                        id = doc.id,
                        userId = uid,
                        role = ChatRole.fromRaw(doc.role).name,
                        messageText = doc.messageText,
                        referencedCaseId = doc.referencedCaseId,
                        syncStatus = SyncStatus.SYNCED.name,
                        createdAtMillis = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
                if (entities.isNotEmpty()) {
                    dao.upsertCompanionMessages(entities)
                }
                emit(Result.success(Unit))
            }
    }

    suspend fun saveCaseOfflineFirst(judicialCase: JudicialCase): Result<JudicialCase> {
        val now = System.currentTimeMillis()
        val pendingCase = judicialCase.copy(
            id = judicialCase.id.ifBlank { UUID.randomUUID().toString() },
            syncStatus = SyncStatus.PENDING_SYNC,
            updatedAtMillis = now
        )
        // 1. Always persist locally to Room first (offline-first guarantee)
        dao.upsertCase(LocalCaseEntity.fromDomain(pendingCase))

        // 2. Attempt immediate Firestore sync
        return syncSingleCaseToFirestore(pendingCase)
    }

    suspend fun updateCaseGradeOfflineFirst(
        uid: String,
        caseId: String,
        grade: QualityGrade
    ): Result<Unit> {
        val existing = dao.getCaseById(caseId) ?: return Result.failure(IllegalArgumentException("Case not found"))
        val updated = existing.copy(
            qualityGrade = grade.name,
            syncStatus = SyncStatus.PENDING_SYNC.name,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertCase(updated)
        return syncSingleCaseToFirestore(updated.toDomain()).map { }
    }

    suspend fun deleteCaseOfflineFirst(uid: String, caseId: String): Result<Unit> {
        dao.deleteRefinementsForCase(uid, caseId)
        dao.deleteCase(uid, caseId)
        var docPath = "users/$uid/cases/$caseId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "User mismatch" }
            val ref = db.collection("users").document(uid).collection("cases").document(caseId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addRefinementMessageOfflineFirst(
        uid: String,
        caseId: String,
        role: ChatRole,
        messageText: String
    ): Result<Unit> {
        val msgId = UUID.randomUUID().toString()
        val entity = LocalRefinementEntity(
            id = msgId,
            userId = uid,
            caseId = caseId,
            role = role.name,
            messageText = messageText.take(30000),
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtMillis = System.currentTimeMillis()
        )
        dao.upsertRefinement(entity)
        return syncRefinementMessageToFirestore(entity)
    }

    suspend fun addCompanionMessageOfflineFirst(
        uid: String,
        role: ChatRole,
        messageText: String,
        referencedCaseId: String? = null
    ): Result<Unit> {
        val msgId = UUID.randomUUID().toString()
        val entity = LocalCompanionChatEntity(
            id = msgId,
            userId = uid,
            role = role.name,
            messageText = messageText.take(30000),
            referencedCaseId = referencedCaseId?.takeIf { it.isNotBlank() },
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtMillis = System.currentTimeMillis()
        )
        dao.upsertCompanionMessage(entity)
        return syncCompanionMessageToFirestore(entity)
    }

    suspend fun clearCompanionHistory(uid: String): Result<Unit> {
        dao.clearCompanionMessages(uid)
        val path = "users/$uid/companionChats"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "User mismatch" }
            val snap = db.collection("users").document(uid).collection("companionChats").get().await()
            for (doc in snap.documents) {
                doc.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncAllPending(uid: String): Result<Int> {
        var syncedCount = 0
        var lastError: Throwable? = null

        val pendingCases = dao.getPendingCases(uid)
        for (entity in pendingCases) {
            val res = syncSingleCaseToFirestore(entity.toDomain())
            if (res.isSuccess) syncedCount++ else lastError = res.exceptionOrNull()
        }

        val pendingRefinements = dao.getPendingRefinements(uid)
        for (entity in pendingRefinements) {
            val res = syncRefinementMessageToFirestore(entity)
            if (res.isSuccess) syncedCount++ else lastError = res.exceptionOrNull()
        }

        val pendingChats = dao.getPendingCompanionMessages(uid)
        for (entity in pendingChats) {
            val res = syncCompanionMessageToFirestore(entity)
            if (res.isSuccess) syncedCount++ else lastError = res.exceptionOrNull()
        }

        return if (lastError == null) {
            prefs.setLastSyncMillis(System.currentTimeMillis())
            Result.success(syncedCount)
        } else {
            Result.failure(lastError)
        }
    }

    suspend fun verifyAndSyncWithCloud(uid: String): Result<FirebaseCloudStatus> {
        val start = System.currentTimeMillis()
        val dbId = runCatching { appContext.getString(R.string.firestore_database_id) }.getOrDefault("")
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Signed-in user mismatch." }

            // 1. Push any queued offline writes to Cloud Firestore first
            val pushRes = syncAllPending(uid)
            if (pushRes.isFailure) {
                val err = pushRes.exceptionOrNull() ?: IllegalStateException("Pending sync failed")
                return Result.failure(err)
            }

            // 2. Fetch directly from Firestore server to prove live Firebase Cloud connectivity & pull remote updates
            val casesSnap = db.collection("users").document(uid).collection("cases")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .get(Source.SERVER)
                .await()

            val remoteDocs = casesSnap.toObjects(
                JudicialCaseDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val existingLocal = dao.getAllCasesOnce(uid).associateBy { it.id }
            val mergedCases = remoteDocs.mapNotNull { doc ->
                if (doc.id.isBlank()) return@mapNotNull null
                val local = existingLocal[doc.id]
                if (local != null && local.syncStatus == SyncStatus.PENDING_SYNC.name) {
                    local
                } else {
                    LocalCaseEntity(
                        id = doc.id,
                        userId = uid,
                        caseNumber = doc.caseNumber,
                        ethiopianDate = doc.ethiopianDate,
                        caseType = doc.caseType,
                        judges = doc.judges,
                        plaintiffSummary = doc.plaintiffSummary.orEmpty(),
                        defendantSummary = doc.defendantSummary.orEmpty(),
                        draftContent = doc.draftContent,
                        qualityGrade = doc.qualityGrade,
                        sourceKind = doc.sourceKind,
                        fileName = doc.fileName,
                        keywordsJoined = doc.keywords.joinToString("||"),
                        syncStatus = SyncStatus.SYNCED.name,
                        createdAtMillis = doc.createdAt?.toDate()?.time ?: local?.createdAtMillis ?: System.currentTimeMillis(),
                        updatedAtMillis = doc.updatedAt?.toDate()?.time ?: local?.updatedAtMillis ?: System.currentTimeMillis()
                    )
                }
            }
            if (mergedCases.isNotEmpty()) {
                dao.upsertCases(mergedCases)
            }

            val chatsSnap = db.collection("users").document(uid).collection("companionChats")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .get(Source.SERVER)
                .await()

            val chatDocs = chatsSnap.toObjects(
                CompanionMessageDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val chatEntities = chatDocs.mapNotNull { doc ->
                if (doc.id.isBlank()) return@mapNotNull null
                LocalCompanionChatEntity(
                    id = doc.id,
                    userId = uid,
                    role = ChatRole.fromRaw(doc.role).name,
                    messageText = doc.messageText,
                    referencedCaseId = doc.referencedCaseId,
                    syncStatus = SyncStatus.SYNCED.name,
                    createdAtMillis = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
            if (chatEntities.isNotEmpty()) {
                dao.upsertCompanionMessages(chatEntities)
            }

            val now = System.currentTimeMillis()
            prefs.setLastSyncMillis(now)
            Result.success(
                FirebaseCloudStatus(
                    isConnected = true,
                    databaseId = dbId,
                    cloudCasesCount = remoteDocs.size,
                    cloudChatsCount = chatDocs.size,
                    lastVerifiedMillis = now,
                    latencyMs = (now - start).coerceAtLeast(1L),
                    errorMessage = null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid/cases")
            Result.failure(e)
        }
    }

    private suspend fun syncSingleCaseToFirestore(judicialCase: JudicialCase): Result<JudicialCase> {
        val uid = judicialCase.userId
        var docPath = "users/$uid/cases/${judicialCase.id}"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Signed-in user changed; refusing cross-user write." }
            require(judicialCase.id.isNotBlank()) { "Case ID must not be blank" }

            val docRef = db.collection("users").document(uid).collection("cases").document(judicialCase.id)
            docPath = docRef.path

            val docModel = JudicialCaseDoc(
                id = judicialCase.id,
                userId = uid,
                caseNumber = judicialCase.caseNumber.ifBlank { "ያልተገለጸ" },
                ethiopianDate = judicialCase.ethiopianDate,
                caseType = judicialCase.caseType.name,
                judges = judicialCase.judges.ifBlank { "ኑህ መሀመድ" },
                plaintiffSummary = judicialCase.plaintiffSummary.takeIf { it.isNotBlank() },
                defendantSummary = judicialCase.defendantSummary.takeIf { it.isNotBlank() },
                draftContent = judicialCase.draftContent.ifBlank { "ረቂቅ" },
                qualityGrade = judicialCase.qualityGrade.name,
                sourceKind = judicialCase.sourceKind.name,
                fileName = judicialCase.fileName?.takeIf { it.isNotBlank() },
                keywords = judicialCase.keywords.take(20)
            )

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                try {
                    docRef.update(docModel.toUpdateMap()).await()
                } catch (updateErr: FirebaseFirestoreException) {
                    if (updateErr.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        docRef.set(docModel.toCreateMap(uid)).await()
                    } else {
                        throw updateErr
                    }
                }
            } else {
                docRef.set(docModel.toCreateMap(uid)).await()
            }

            val syncedCase = judicialCase.copy(syncStatus = SyncStatus.SYNCED)
            dao.upsertCase(LocalCaseEntity.fromDomain(syncedCase))
            prefs.setLastSyncMillis(System.currentTimeMillis())
            Result.success(syncedCase)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncRefinementMessageToFirestore(entity: LocalRefinementEntity): Result<Unit> {
        var docPath = "users/${entity.userId}/cases/${entity.caseId}/refinements/${entity.id}"
        return try {
            val currentUid = requireUserId()
            check(currentUid == entity.userId) { "User mismatch" }
            val safeText = entity.messageText.trim().take(30000)
            if (safeText.isEmpty()) {
                dao.upsertRefinement(entity.copy(syncStatus = SyncStatus.SYNCED.name))
                return Result.success(Unit)
            }
            val parentRef = db.collection("users").document(entity.userId).collection("cases").document(entity.caseId)
            if (!parentRef.get().await().exists()) {
                return Result.failure(IllegalStateException("Parent case not yet synced to Firestore"))
            }
            val msgRef = parentRef.collection("refinements").document(entity.id)
            docPath = msgRef.path
            val payload = mapOf(
                "userId" to currentUid,
                "role" to entity.role,
                "messageText" to safeText,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(payload).await()
            dao.upsertRefinement(entity.copy(syncStatus = SyncStatus.SYNCED.name))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncCompanionMessageToFirestore(entity: LocalCompanionChatEntity): Result<Unit> {
        var docPath = "users/${entity.userId}/companionChats/${entity.id}"
        return try {
            val currentUid = requireUserId()
            check(currentUid == entity.userId) { "User mismatch" }
            val safeText = entity.messageText.trim().take(30000)
            if (safeText.isEmpty()) {
                dao.upsertCompanionMessage(entity.copy(syncStatus = SyncStatus.SYNCED.name))
                return Result.success(Unit)
            }
            val msgRef = db.collection("users").document(entity.userId)
                .collection("companionChats").document(entity.id)
            docPath = msgRef.path
            val raw = mutableMapOf<String, Any?>(
                "userId" to currentUid,
                "role" to entity.role,
                "messageText" to safeText,
                "referencedCaseId" to entity.referencedCaseId?.takeIf { it.isNotBlank() }?.take(128),
                "createdAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = raw.filterValues { it != null } as Map<String, Any>
            msgRef.set(payload).await()
            dao.upsertCompanionMessage(entity.copy(syncStatus = SyncStatus.SYNCED.name))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getAllCasesSnapshot(uid: String): List<JudicialCase> =
        dao.getAllCasesOnce(uid).map { it.toDomain() }
}
