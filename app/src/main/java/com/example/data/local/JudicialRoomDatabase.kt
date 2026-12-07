package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.CaseType
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.GeminiModelOption
import com.example.model.JudicialCase
import com.example.model.QualityGrade
import com.example.model.SourceKind
import com.example.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "judicial_cases")
data class LocalCaseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val caseNumber: String,
    val ethiopianDate: String,
    val caseType: String,
    val judges: String,
    val plaintiffSummary: String,
    val defendantSummary: String,
    val draftContent: String,
    val qualityGrade: String,
    val sourceKind: String,
    val fileName: String?,
    val keywordsJoined: String,
    val syncStatus: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): JudicialCase = JudicialCase(
        id = id,
        userId = userId,
        caseNumber = caseNumber,
        ethiopianDate = ethiopianDate,
        caseType = CaseType.fromRaw(caseType),
        judges = judges,
        plaintiffSummary = plaintiffSummary,
        defendantSummary = defendantSummary,
        draftContent = draftContent,
        qualityGrade = QualityGrade.fromRaw(qualityGrade),
        sourceKind = SourceKind.fromRaw(sourceKind),
        fileName = fileName,
        keywords = keywordsJoined.split("||").filter { it.isNotBlank() },
        syncStatus = SyncStatus.entries.firstOrNull { it.name == syncStatus } ?: SyncStatus.PENDING_SYNC,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        fun fromDomain(case: JudicialCase): LocalCaseEntity = LocalCaseEntity(
            id = case.id,
            userId = case.userId,
            caseNumber = case.caseNumber,
            ethiopianDate = case.ethiopianDate,
            caseType = case.caseType.name,
            judges = case.judges,
            plaintiffSummary = case.plaintiffSummary,
            defendantSummary = case.defendantSummary,
            draftContent = case.draftContent,
            qualityGrade = case.qualityGrade.name,
            sourceKind = case.sourceKind.name,
            fileName = case.fileName,
            keywordsJoined = case.keywords.joinToString("||"),
            syncStatus = case.syncStatus.name,
            createdAtMillis = case.createdAtMillis,
            updatedAtMillis = case.updatedAtMillis
        )
    }
}

@Entity(tableName = "refinement_messages")
data class LocalRefinementEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val caseId: String,
    val role: String,
    val messageText: String,
    val syncStatus: String,
    val createdAtMillis: Long
) {
    fun toDomain(): ChatMessageItem = ChatMessageItem(
        id = id,
        caseId = caseId,
        role = ChatRole.fromRaw(role),
        messageText = messageText,
        syncStatus = SyncStatus.entries.firstOrNull { it.name == syncStatus } ?: SyncStatus.PENDING_SYNC,
        createdAtMillis = createdAtMillis
    )
}

@Entity(tableName = "companion_messages")
data class LocalCompanionChatEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val role: String,
    val messageText: String,
    val referencedCaseId: String?,
    val syncStatus: String,
    val createdAtMillis: Long
) {
    fun toDomain(): ChatMessageItem = ChatMessageItem(
        id = id,
        caseId = referencedCaseId,
        role = ChatRole.fromRaw(role),
        messageText = messageText,
        syncStatus = SyncStatus.entries.firstOrNull { it.name == syncStatus } ?: SyncStatus.PENDING_SYNC,
        createdAtMillis = createdAtMillis
    )
}

@Dao
interface JudicialDao {
    @Query("SELECT * FROM judicial_cases WHERE userId = :uid ORDER BY updatedAtMillis DESC")
    fun observeCases(uid: String): Flow<List<LocalCaseEntity>>

    @Query("SELECT * FROM judicial_cases WHERE userId = :uid AND syncStatus != 'SYNCED'")
    suspend fun getPendingCases(uid: String): List<LocalCaseEntity>

    @Query("SELECT * FROM judicial_cases WHERE userId = :uid")
    suspend fun getAllCasesOnce(uid: String): List<LocalCaseEntity>

    @Query("SELECT * FROM judicial_cases WHERE id = :caseId LIMIT 1")
    suspend fun getCaseById(caseId: String): LocalCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCase(entity: LocalCaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCases(entities: List<LocalCaseEntity>)

    @Query("DELETE FROM judicial_cases WHERE id = :caseId AND userId = :uid")
    suspend fun deleteCase(uid: String, caseId: String)

    @Query("SELECT * FROM refinement_messages WHERE userId = :uid AND caseId = :caseId ORDER BY createdAtMillis ASC")
    fun observeRefinements(uid: String, caseId: String): Flow<List<LocalRefinementEntity>>

    @Query("SELECT * FROM refinement_messages WHERE userId = :uid AND syncStatus != 'SYNCED'")
    suspend fun getPendingRefinements(uid: String): List<LocalRefinementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRefinement(entity: LocalRefinementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRefinements(entities: List<LocalRefinementEntity>)

    @Query("DELETE FROM refinement_messages WHERE userId = :uid AND caseId = :caseId")
    suspend fun deleteRefinementsForCase(uid: String, caseId: String)

    @Query("SELECT * FROM companion_messages WHERE userId = :uid ORDER BY createdAtMillis ASC")
    fun observeCompanionMessages(uid: String): Flow<List<LocalCompanionChatEntity>>

    @Query("SELECT * FROM companion_messages WHERE userId = :uid AND syncStatus != 'SYNCED'")
    suspend fun getPendingCompanionMessages(uid: String): List<LocalCompanionChatEntity>

    @Query(
        "SELECT " +
            "(SELECT COUNT(*) FROM judicial_cases WHERE userId = :uid AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM refinement_messages WHERE userId = :uid AND syncStatus != 'SYNCED') + " +
            "(SELECT COUNT(*) FROM companion_messages WHERE userId = :uid AND syncStatus != 'SYNCED')"
    )
    fun observePendingTotalCount(uid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanionMessage(entity: LocalCompanionChatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanionMessages(entities: List<LocalCompanionChatEntity>)

    @Query("DELETE FROM companion_messages WHERE userId = :uid")
    suspend fun clearCompanionMessages(uid: String)
}

@Database(
    entities = [
        LocalCaseEntity::class,
        LocalRefinementEntity::class,
        LocalCompanionChatEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JudicialDatabase : RoomDatabase() {
    abstract fun judicialDao(): JudicialDao

    companion object {
        @Volatile
        private var INSTANCE: JudicialDatabase? = null

        fun getInstance(context: Context): JudicialDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JudicialDatabase::class.java,
                    "nuh_judicial_assistant.db"
                ).build().also { INSTANCE = it }
            }
    }
}

data class SavedGoogleAccount(
    val uid: String,
    val email: String,
    val displayName: String
)

private val Context.judicialDataStore by preferencesDataStore(name = "nuh_judicial_prefs")

class JudicialPreferences(private val context: Context) {
    private object Keys {
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val USER_API_KEY = stringPreferencesKey("user_gemini_api_key")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        val LAST_CONNECTION_STATUS = stringPreferencesKey("last_connection_status")
        val KNOWN_GOOGLE_ACCOUNTS = stringPreferencesKey("known_google_accounts_json")
    }

    val selectedModel: Flow<GeminiModelOption> = context.judicialDataStore.data.map { prefs ->
        GeminiModelOption.fromModelId(prefs[Keys.SELECTED_MODEL])
    }

    val userApiKey: Flow<String> = context.judicialDataStore.data.map { prefs ->
        prefs[Keys.USER_API_KEY] ?: ""
    }

    val biometricLockEnabled: Flow<Boolean> = context.judicialDataStore.data.map { prefs ->
        prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: true
    }

    val lastSyncMillis: Flow<Long> = context.judicialDataStore.data.map { prefs ->
        prefs[Keys.LAST_SYNC_MILLIS] ?: 0L
    }

    val lastConnectionStatus: Flow<String> = context.judicialDataStore.data.map { prefs ->
        prefs[Keys.LAST_CONNECTION_STATUS] ?: "አልተሞከረም"
    }

    val knownGoogleAccounts: Flow<List<SavedGoogleAccount>> = context.judicialDataStore.data.map { prefs ->
        parseKnownAccounts(prefs[Keys.KNOWN_GOOGLE_ACCOUNTS].orEmpty())
    }

    suspend fun setSelectedModel(option: GeminiModelOption) {
        context.judicialDataStore.edit { it[Keys.SELECTED_MODEL] = option.modelId }
    }

    suspend fun setUserApiKey(apiKey: String) {
        context.judicialDataStore.edit { it[Keys.USER_API_KEY] = apiKey.trim() }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.judicialDataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun setLastSyncMillis(millis: Long) {
        context.judicialDataStore.edit { it[Keys.LAST_SYNC_MILLIS] = millis }
    }

    suspend fun setLastConnectionStatus(status: String) {
        context.judicialDataStore.edit { it[Keys.LAST_CONNECTION_STATUS] = status }
    }

    suspend fun recordSignedInAccount(uid: String, email: String?, displayName: String?) {
        if (uid.isBlank()) return
        val safeEmail = email?.trim().orEmpty().ifBlank { "Google Account ($uid)" }
        val safeName = displayName?.trim().orEmpty().ifBlank { safeEmail.substringBefore('@') }
        context.judicialDataStore.edit { prefs ->
            val current = parseKnownAccounts(prefs[Keys.KNOWN_GOOGLE_ACCOUNTS].orEmpty())
                .filterNot { it.uid == uid || (email != null && it.email.equals(safeEmail, ignoreCase = true)) }
            val updated = listOf(SavedGoogleAccount(uid = uid, email = safeEmail, displayName = safeName)) + current
            prefs[Keys.KNOWN_GOOGLE_ACCOUNTS] = serializeKnownAccounts(updated.take(6))
        }
    }

    private fun parseKnownAccounts(raw: String): List<SavedGoogleAccount> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uid = obj.optString("uid").trim()
                    val email = obj.optString("email").trim()
                    val name = obj.optString("displayName").trim()
                    if (uid.isNotBlank() && email.isNotBlank()) {
                        add(SavedGoogleAccount(uid = uid, email = email, displayName = name.ifBlank { email }))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeKnownAccounts(accounts: List<SavedGoogleAccount>): String {
        val arr = org.json.JSONArray()
        accounts.forEach { acc ->
            arr.put(
                org.json.JSONObject().apply {
                    put("uid", acc.uid)
                    put("email", acc.email)
                    put("displayName", acc.displayName)
                }
            )
        }
        return arr.toString()
    }
}
