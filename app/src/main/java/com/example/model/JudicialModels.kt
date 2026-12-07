package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MainMenu(val amharicTitle: String, val subtitle: String) {
    WORKSPACE("መዝገብ እና ውይይት", "Workspace & Gemini"),
    ARCHIVES("ማህደር (Archives)", "የተዘጉ መዝገቦች እና የስልት መማሪያ")
}

enum class CaseType(
    val amharicLabel: String,
    val shortLabel: String,
    val documentHeader: String
) {
    APPEAL_JUDGMENT("የይግባኝ ውሳኔ", "ይግባኝ", "ፍ ር ድ"),
    DIRECT_JUDGMENT("የቀጥታ ውሳኔ", "ቀጥታ ክስ", "ፍ ር ድ"),
    DECREE("ብይን (የመጀመሪያ ደረጃ መቃወሚያ)", "ብይን", "ብ ይ ን");

    companion object {
        fun fromRaw(raw: String?): CaseType =
            entries.firstOrNull { it.name == raw } ?: DIRECT_JUDGMENT
    }
}

enum class QualityGrade(val amharicLabel: String, val englishLabel: String) {
    UNGRADED("ያልተመዘነ", "Ungraded"),
    BAD("ዝቅተኛ", "Bad"),
    GOOD("ጥሩ", "Good"),
    EXCELLENT("እጅግ በጣም ጥሩ", "Excellent");

    companion object {
        fun fromRaw(raw: String?): QualityGrade =
            entries.firstOrNull { it.name == raw } ?: UNGRADED
    }
}

enum class SourceKind(val amharicBadge: String) {
    AI_DRAFTED("በAI የተዘጋጀ ረቂቅ"),
    IMPORTED_STYLE_REF("የአጻጻፍ ስልት ናሙና (Style Reference)");

    companion object {
        fun fromRaw(raw: String?): SourceKind =
            entries.firstOrNull { it.name == raw } ?: AI_DRAFTED
    }
}

enum class SyncStatus(val amharicLabel: String) {
    SYNCED("ተመሳስሏል"),
    PENDING_SYNC("ለመመሳሰል በመጠባበቅ ላይ"),
    SYNC_ERROR("የማመሳሰል ችግር")
}

enum class GeminiModelOption(
    val modelId: String,
    val restModelId: String,
    val firebaseAiModelId: String,
    val amharicLabel: String,
    val subtitle: String
) {
    HYDROGEN_4(
        modelId = "gemini-4-hydrogen",
        restModelId = "gemini-4-hydrogen",
        firebaseAiModelId = "gemini-4-hydrogen",
        amharicLabel = "ዋና ፈጣን ሞዴል (Gemini 4 Hydrogen / Auto)",
        subtitle = "gemini-4-hydrogen • ከ3.8 / 3.5-lite / 2.5 Flash ጋር በራስ-ሰር የሚቀያየር (Default)"
    ),
    FLASH_3_8(
        modelId = "gemini-3.8-flash",
        restModelId = "gemini-3.8-flash",
        firebaseAiModelId = "gemini-3.8-flash",
        amharicLabel = "ፈጣን ሞዴል (Gemini 3.8 / 2.5 Flash)",
        subtitle = "gemini-3.8-flash / 2.5-flash / 3.5-flash-lite • ለዕለታዊ ውሳኔ እና ፎቶ ንባብ ፈጣን"
    ),
    PRO_4_ARGON(
        modelId = "gemini-4-argon",
        restModelId = "gemini-4-argon",
        firebaseAiModelId = "gemini-4-argon",
        amharicLabel = "ጥልቅ ትንተና (Gemini 4 Argon / 2.5 Pro)",
        subtitle = "gemini-4-argon / 2.5-pro • ለውስብስብ የሕግ ትርጓሜ እና ይግባኝ"
    );

    companion object {
        fun fromModelId(id: String?): GeminiModelOption =
            when {
                id == null -> HYDROGEN_4
                id.contains("pro", ignoreCase = true) || id.contains("argon", ignoreCase = true) -> PRO_4_ARGON
                id.contains("3.8") || id.contains("2.5-flash") -> FLASH_3_8
                else -> entries.firstOrNull {
                    it.modelId == id || it.restModelId == id || it.firebaseAiModelId == id
                } ?: HYDROGEN_4
            }
    }
}

data class GroundingSource(
    val title: String,
    val uri: String
)

data class AttachedDocAttachment(
    val id: String,
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val extractedText: String? = null,
    val isNativePdf: Boolean = false
)

enum class ChatRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): ChatRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

data class JudicialCase(
    val id: String,
    val userId: String,
    val caseNumber: String,
    val ethiopianDate: String,
    val caseType: CaseType,
    val judges: String,
    val plaintiffSummary: String,
    val defendantSummary: String,
    val draftContent: String,
    val qualityGrade: QualityGrade,
    val sourceKind: SourceKind,
    val fileName: String? = null,
    val keywords: List<String> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class ChatMessageItem(
    val id: String,
    val caseId: String? = null,
    val role: ChatRole,
    val messageText: String,
    val syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class JudicialCaseDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val caseNumber: String = "",
    val ethiopianDate: String = "",
    val caseType: String = CaseType.DIRECT_JUDGMENT.name,
    val judges: String = "ኑህ መሀመድ",
    val plaintiffSummary: String? = null,
    val defendantSummary: String? = null,
    val draftContent: String = "",
    val qualityGrade: String = QualityGrade.UNGRADED.name,
    val sourceKind: String = SourceKind.AI_DRAFTED.name,
    val fileName: String? = null,
    val keywords: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "caseNumber" to caseNumber.take(80),
            "ethiopianDate" to ethiopianDate.take(80),
            "caseType" to caseType,
            "judges" to judges.take(300),
            "plaintiffSummary" to plaintiffSummary?.take(30000),
            "defendantSummary" to defendantSummary?.take(30000),
            "draftContent" to draftContent.take(120000),
            "qualityGrade" to qualityGrade,
            "sourceKind" to sourceKind,
            "fileName" to fileName?.take(200),
            "keywords" to keywords.take(20),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "caseNumber" to caseNumber.take(80),
            "ethiopianDate" to ethiopianDate.take(80),
            "caseType" to caseType,
            "judges" to judges.take(300),
            "plaintiffSummary" to plaintiffSummary?.take(30000),
            "defendantSummary" to defendantSummary?.take(30000),
            "draftContent" to draftContent.take(120000),
            "qualityGrade" to qualityGrade,
            "fileName" to fileName?.take(200),
            "keywords" to keywords.take(20),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class RefinementMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = ChatRole.USER.name,
    val messageText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CompanionMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = ChatRole.USER.name,
    val messageText: String = "",
    val referencedCaseId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)
