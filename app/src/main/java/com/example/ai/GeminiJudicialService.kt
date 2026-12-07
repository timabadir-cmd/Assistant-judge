package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.model.CaseType
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.GeminiModelOption
import com.example.model.GroundingSource
import com.example.model.JudicialCase
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

private const val TAG = "GeminiJudicialService"
private const val PRIMARY_FIREBASE_TIMEOUT_MS = 28_000L
private const val FALLBACK_FIREBASE_TIMEOUT_MS = 38_000L
private const val CALL_TIMEOUT_MS = 75_000L
private const val MAX_RETRY_ATTEMPTS = 2

private class RestApiException(val httpCode: Int, message: String) : Exception(message)

data class ConnectionTestOutcome(
    val sourceLabel: String,
    val latencyMs: Long
)

data class SummarizedArgumentsResult(
    val plaintiffSummary: String,
    val defendantSummary: String,
    val proposedIssues: String,
    val detectedCaseNumber: String = ""
)

data class CompanionStreamChunk(
    val text: String,
    val sources: List<GroundingSource> = emptyList()
)

class GeminiJudicialService {

    companion object {
        fun sanitizeApiKey(raw: String): String {
            var cleaned = raw.trim()
            if (cleaned.startsWith("GEMINI_API_KEY=", ignoreCase = true)) {
                cleaned = cleaned.substringAfter("=").trim()
            }
            if (cleaned.startsWith("Bearer ", ignoreCase = true)) {
                cleaned = cleaned.removeRange(0, 7).trim()
            }
            cleaned = cleaned.trim('"', '\'', '`', ' ', '\n', '\r', '\t')
            return cleaned.filterNot { it.isWhitespace() }
        }
    }

    @Volatile
    private var cachedDiscoveredKey: String = ""

    @Volatile
    private var cachedDiscoveredModels: List<String> = emptyList()

    private fun buildFirebaseModel(
        modelName: String,
        level: ThinkingLevel?,
        useGoogleSearch: Boolean = false
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = if (level != null) {
            generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        } else {
            null
        },
        tools = if (useGoogleSearch) listOf(Tool.googleSearch()) else null
    )

    private val firebaseHydrogenModel: GenerativeModel by lazy {
        buildFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val firebaseFlashModel: GenerativeModel by lazy {
        buildFirebaseModel("gemini-3.8-flash", ThinkingLevel.LOW)
    }

    private val firebaseFlashLiteModel: GenerativeModel by lazy {
        buildFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val firebaseProModel: GenerativeModel by lazy {
        buildFirebaseModel("gemini-4-argon", ThinkingLevel.LOW)
    }

    private val firebaseHydrogenSearchModel: GenerativeModel by lazy {
        buildFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, useGoogleSearch = true)
    }

    private val firebaseFlashSearchModel: GenerativeModel by lazy {
        buildFirebaseModel("gemini-3.8-flash", ThinkingLevel.LOW, useGoogleSearch = true)
    }

    private fun firebaseChainFor(
        option: GeminiModelOption,
        useGoogleSearch: Boolean = false
    ): List<GenerativeModel> =
        if (useGoogleSearch) {
            when (option) {
                GeminiModelOption.FLASH_3_8 -> listOf(
                    firebaseFlashSearchModel,
                    firebaseHydrogenSearchModel,
                    firebaseFlashModel,
                    firebaseHydrogenModel,
                    firebaseFlashLiteModel
                )
                else -> listOf(
                    firebaseHydrogenSearchModel,
                    firebaseFlashSearchModel,
                    firebaseHydrogenModel,
                    firebaseFlashModel,
                    firebaseFlashLiteModel
                )
            }
        } else {
            when (option) {
                GeminiModelOption.HYDROGEN_4 -> listOf(
                    firebaseHydrogenModel,
                    firebaseFlashModel,
                    firebaseFlashLiteModel
                )
                GeminiModelOption.FLASH_3_8 -> listOf(
                    firebaseFlashModel,
                    firebaseHydrogenModel,
                    firebaseFlashLiteModel
                )
                GeminiModelOption.PRO_4_ARGON -> listOf(
                    firebaseProModel,
                    firebaseHydrogenModel,
                    firebaseFlashModel,
                    firebaseFlashLiteModel
                )
            }
        }

    private fun restModelChainFor(option: GeminiModelOption): List<String> =
        when (option) {
            GeminiModelOption.HYDROGEN_4 -> listOf(
                "gemini-2.5-flash",
                "gemini-2.5-flash-lite",
                "gemini-flash-latest",
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite"
            )
            GeminiModelOption.FLASH_3_8 -> listOf(
                "gemini-2.5-flash",
                "gemini-2.5-flash-lite",
                "gemini-flash-latest",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite",
                "gemini-4-hydrogen"
            )
            GeminiModelOption.PRO_4_ARGON -> listOf(
                "gemini-2.5-pro",
                "gemini-2.5-flash",
                "gemini-4-argon",
                "gemini-4-hydrogen",
                "gemini-2.5-flash-lite",
                "gemini-3.5-flash-lite"
            )
        }

    suspend fun testConnection(option: GeminiModelOption, userApiKey: String): Result<ConnectionTestOutcome> {
        val start = System.currentTimeMillis()
        val trimmedKey = sanitizeApiKey(userApiKey)
        return try {
            val label = if (trimmedKey.isNotEmpty()) {
                try {
                    executeRestUnaryWithFallback(
                        apiKey = trimmedKey,
                        modelChain = restModelChainFor(option),
                        preferPro = option == GeminiModelOption.PRO_4_ARGON,
                        promptParts = listOf(RestPart.Text("Reply with OK only."))
                    )
                    "Personal API Key • Gemini REST"
                } catch (restErr: Exception) {
                    if (!shouldFallbackRestToFirebase(restErr)) throw restErr
                    Log.w(TAG, "Personal key connection test failed (${restErr.message}); testing Firebase AI fallback", restErr)
                    try {
                        executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                            model.generateContent("Reply with OK only.")
                        }
                        "Firebase AI (${option.firebaseAiModelId} • ከግል Key ገደብ/ስህተት ተቀይሮ)"
                    } catch (fbErr: Exception) {
                        throw combineRestAndFirebaseError(restErr, fbErr)
                    }
                }
            } else {
                executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                    model.generateContent("Reply with OK only.")
                }
                "Firebase AI (${option.firebaseAiModelId})"
            }
            Result.success(ConnectionTestOutcome(label, System.currentTimeMillis() - start))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Connection test failed", e)
            Result.failure(Exception(toAmharicError(e, hasUserKey = trimmedKey.isNotEmpty())))
        }
    }

    suspend fun extractTextFromPdfBitmaps(
        option: GeminiModelOption,
        userApiKey: String,
        pageBitmaps: List<Bitmap>,
        fileName: String
    ): Result<String> {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val instruction =
            "ከዚህ '$fileName' የPDF ሰነድ ገጾች ላይ ያለውን የአማርኛ እና የእንግሊዝኛ ጽሑፍ ቃል በቃል ያለምንም ማሻሻያ አውጣ።\n" +
                "1. ቅደም ተከተሉን ጠብቅ።\n" +
                "2. ተጨማሪ አስተያየት አትጨምር፤ የሰነዱን ጽሑፍ ብቻ መልስ።"
        return try {
            suspend fun runFirebaseOcr(): String {
                val response = executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                    withTimeout(CALL_TIMEOUT_MS) {
                        model.generateContent(
                            content {
                                text(instruction)
                                pageBitmaps.take(8).forEach { bmp -> image(bmp) }
                            }
                        )
                    }
                }
                return response.text?.trim().orEmpty()
            }

            val text = if (trimmedKey.isNotEmpty()) {
                val parts = mutableListOf<RestPart>(RestPart.Text(instruction))
                pageBitmaps.take(8).forEach { parts.add(RestPart.Image(it)) }
                try {
                    executeRestUnaryWithFallback(
                        apiKey = trimmedKey,
                        modelChain = restModelChainFor(option),
                        preferPro = option == GeminiModelOption.PRO_4_ARGON,
                        promptParts = parts
                    )
                } catch (restErr: Exception) {
                    if (!shouldFallbackRestToFirebase(restErr)) throw restErr
                    Log.w(TAG, "Personal key REST failed (${restErr.message}); falling back to Firebase AI", restErr)
                    try {
                        runFirebaseOcr()
                    } catch (fbErr: Exception) {
                        throw combineRestAndFirebaseError(restErr, fbErr)
                    }
                }
            } else {
                runFirebaseOcr()
            }
            if (text.isNotBlank()) Result.success(text)
            else Result.failure(IllegalStateException("ከPDF ገጾች ጽሑፍ ማውጣት አልተቻለም።"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "PDF OCR failed", e)
            Result.failure(Exception(toAmharicError(e, hasUserKey = trimmedKey.isNotEmpty())))
        }
    }

    suspend fun analyzeDocument(
        option: GeminiModelOption,
        userApiKey: String,
        fileName: String,
        extractedText: String?,
        rawBytes: ByteArray?,
        mimeType: String,
        focusPrompt: String = ""
    ): Result<String> {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val instruction = buildString {
            append("በሐረሪ ክልል ከፍተኛ ፍርድ ቤት ለዳኛ ኑህ የቀረበውን '$fileName' ሰነድ በጥልቀት ተንትን።\n")
            append("1. የሰነዱ ዋና ዓይነትና ዓላማ\n")
            append("2. የግራ ቀኙ ስም፣ ቀኖች፣ የገንዘብ መጠን እና ቁልፍ ፍሬ ነገሮች\n")
            append("3. ከጉዳዩ ጋር ተያያዥ የሕግ ነጥቦችና ማስረጃዎች\n")
            if (focusPrompt.isNotBlank()) {
                append("\nየዳኛው ተጨማሪ ጥያቄ፦ $focusPrompt\n")
            }
            append("\nመልስህን በግልጽ፣ በአጭርና በተደራጀ አማርኛ አቅርብ።")
        }
        return try {
            suspend fun runFirebaseDoc(): String {
                val response = executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                    withTimeout(CALL_TIMEOUT_MS) {
                        model.generateContent(
                            content {
                                text(instruction)
                                if (!extractedText.isNullOrBlank()) {
                                    text("=== የሰነዱ ጽሑፍ ($fileName) ===\n${extractedText.take(28_000)}")
                                } else if (rawBytes != null && rawBytes.isNotEmpty()) {
                                    inlineData(rawBytes, mimeType)
                                }
                            }
                        )
                    }
                }
                return response.text?.trim().orEmpty()
            }

            val resultText = if (trimmedKey.isNotEmpty()) {
                val parts = mutableListOf<RestPart>(RestPart.Text(instruction))
                if (!extractedText.isNullOrBlank()) {
                    parts.add(RestPart.Text("=== የሰነዱ ጽሑፍ ($fileName) ===\n${extractedText.take(28_000)}"))
                } else if (rawBytes != null && rawBytes.isNotEmpty()) {
                    parts.add(RestPart.InlineBytes(rawBytes, mimeType))
                }
                try {
                    executeRestUnaryWithFallback(
                        apiKey = trimmedKey,
                        modelChain = restModelChainFor(option),
                        preferPro = option == GeminiModelOption.PRO_4_ARGON,
                        promptParts = parts
                    )
                } catch (restErr: Exception) {
                    if (!shouldFallbackRestToFirebase(restErr)) throw restErr
                    Log.w(TAG, "Personal key REST doc failed (${restErr.message}); falling back to Firebase AI", restErr)
                    try {
                        runFirebaseDoc()
                    } catch (fbErr: Exception) {
                        throw combineRestAndFirebaseError(restErr, fbErr)
                    }
                }
            } else {
                runFirebaseDoc()
            }
            if (resultText.isNotBlank()) Result.success(resultText)
            else Result.failure(IllegalStateException("ከሰነዱ ትንተና ማግኘት አልተቻለም።"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Document analysis failed", e)
            Result.failure(Exception(toAmharicError(e, hasUserKey = trimmedKey.isNotEmpty())))
        }
    }

    suspend fun transcribeAudio(
        option: GeminiModelOption,
        userApiKey: String,
        audioBytes: ByteArray,
        mimeType: String,
        contextLabel: String
    ): Result<String> {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val instruction =
            "ይህ የፍርድ ቤት ወይም የዳኛ ድምፅ ቅጂ ነው ($contextLabel)።\n" +
                "1. በድምፅ ቅጂው ውስጥ የተነገረውን ቃል በቃል (በአማርኛ፣ በእንግሊዝኛ ወይም በኦሮምኛ እንደተነገረው) በትክክል ጻፍ (Transcribe)።\n" +
                "2. አስፈላጊ ከሆነ በመጨረሻ ላይ የ2-3 መስመር አጭር ማጠቃለያ ጨምር።\n" +
                "ግልጽ እና ለመዝገብ ዝግጁ የሆነ ጽሑፍ ብቻ ስጥ።"
        return try {
            suspend fun runFirebaseAudio(): String {
                val response = executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                    withTimeout(CALL_TIMEOUT_MS) {
                        model.generateContent(
                            content {
                                inlineData(audioBytes, mimeType)
                                text(instruction)
                            }
                        )
                    }
                }
                return response.text?.trim().orEmpty()
            }

            val resultText = if (trimmedKey.isNotEmpty()) {
                val parts = listOf(
                    RestPart.InlineBytes(audioBytes, mimeType),
                    RestPart.Text(instruction)
                )
                try {
                    executeRestUnaryWithFallback(
                        apiKey = trimmedKey,
                        modelChain = restModelChainFor(option),
                        preferPro = option == GeminiModelOption.PRO_4_ARGON,
                        promptParts = parts
                    )
                } catch (restErr: Exception) {
                    if (!shouldFallbackRestToFirebase(restErr)) throw restErr
                    Log.w(TAG, "Personal key REST audio failed (${restErr.message}); falling back to Firebase AI", restErr)
                    try {
                        runFirebaseAudio()
                    } catch (fbErr: Exception) {
                        throw combineRestAndFirebaseError(restErr, fbErr)
                    }
                }
            } else {
                runFirebaseAudio()
            }
            if (resultText.isNotBlank()) Result.success(resultText)
            else Result.failure(IllegalStateException("ድምፁን ወደ ጽሑፍ መቀየር አልተቻለም።"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            Result.failure(Exception(toAmharicError(e, hasUserKey = trimmedKey.isNotEmpty())))
        }
    }

    suspend fun summarizePleadings(
        option: GeminiModelOption,
        userApiKey: String,
        caseNumber: String,
        ethiopianDate: String,
        caseType: CaseType,
        judges: String,
        plaintiffNotes: String,
        defendantNotes: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        plaintiffDocTexts: List<String> = emptyList(),
        defendantDocTexts: List<String> = emptyList(),
        plaintiffRawDocs: List<Pair<ByteArray, String>> = emptyList(),
        defendantRawDocs: List<Pair<ByteArray, String>> = emptyList()
    ): Result<SummarizedArgumentsResult> {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val systemInstruction = """
            አንተ በሐረሪ ክልል ከፍተኛ ፍርድ ቤት የዳኛ ኑህ መሀመድ የሕግ ረዳት ነህ።
            በዚህ ደረጃ ውሳኔ ወይም ብይን ገና አትጽፍም! ተልዕኮህ የቀረቡትን የከሳሽ/ይግባኝ ባይ ክስ እና የተከሳሽ/መልስ ሰጪ መልስ ፎቶዎችን፣ ሰነዶችንና ማስታወሻዎችን በጥንቃቄ አንብበህ (OCR/Document Analysis)፣ የግራ ቀኙን ዋና መከራከሪያዎች፣ የቀረቡ ማስረጃዎችን፣ የገንዘብ/የንብረት ጥያቄዎችን እና ሊያዙ የሚገባቸውን ጭብጦች ለዳኛ ኑህ በግልጽ ማጠቃለል ነው።

            ምላሽህን በትክክል ከዚህ በታች ባሉት 4 መለያዎች (Tags) ብቻ ከፋፍለህ አቅርብ፦

            [[CASE_NUMBER]]
            (በፎቶዎቹ/ሰነዶቹ ላይ የተገኘ የመዝገብ ቁጥር ካለ ቁጥሩን ብቻ ጻፍ፤ ካልተገኘ ወይም ቀድሞ ከተሰጠ '$caseNumber' ጻፍ)

            [[PLAINTIFF_ARGUMENT]]
            (የከሳሽ / ይግባኝ ባይ የክስ ወይም የይግባኝ አቤቱታ ሙሉ ማጠቃለያ በአማርኛ፦ የክስ ቀን፣ የግራ ቀኝ ስም ከተነበበ፣ ዋና ፍሬ ነገሮች፣ የተጠየቀው ዳኝነት፣ የቀረቡ ማስረጃዎች እና የተጠቀሱ የሕግ አንቀጾች)

            [[DEFENDANT_ARGUMENT]]
            (የተከሳሽ / መልስ ሰጪ መልስ ወይም የመጀመሪያ ደረጃ መቃወሚያ ሙሉ ማጠቃለያ በአማርኛ፦ የመልስ ቀን፣ የመጀመሪያ ደረጃ መቃወሚያዎች ካሉ፣ በፍሬ ነገር ላይ የሰጡት መከላከያ፣ የቀረቡ ማስረጃዎች እና የተጠየቀው ውሳኔ/ብይን)

            [[PROPOSED_ISSUES]]
            (ከግራ ቀኙ መከራከሪያ በመነሳት ፍርድ ቤቱ ሊይዛቸው የሚገቡ 1፣ 2፣ 3... ጭብጦች በቁጥር ተደርድረው)
        """.trimIndent()

        val promptHeader = buildString {
            append("የመዝገብ መረጃ፦\n")
            append("• የመዝገብ ቁጥር፦ ${caseNumber.ifBlank { "ከሰነዱ ይነበብ" }}\n")
            append("• ቀን፦ $ethiopianDate\n")
            append("• የመዝገቡ ዓይነት፦ ${caseType.amharicLabel}\n")
            append("• ዳኛ / ዳኞች፦ $judges\n\n")
            if (plaintiffNotes.isNotBlank()) {
                append("የከሳሽ/ይግባኝ ባይ ክስ ማስታወሻ፦\n$plaintiffNotes\n\n")
            }
            if (plaintiffDocTexts.isNotEmpty()) {
                append("የከሳሽ የተያያዙ ሰነዶች ጽሑፍ፦\n")
                plaintiffDocTexts.forEach { append(it.take(15_000)).append("\n\n") }
            }
            if (defendantNotes.isNotBlank()) {
                append("የተከሳሽ/መልስ ሰጪ መልስ ማስታወሻ፦\n$defendantNotes\n\n")
            }
            if (defendantDocTexts.isNotEmpty()) {
                append("የተከሳሽ የተያያዙ ሰነዶች ጽሑፍ፦\n")
                defendantDocTexts.forEach { append(it.take(15_000)).append("\n\n") }
            }
            append(
                "የተያያዙ ፋይሎች፦ የከሳሽ (${plaintiffBitmaps.size} ፎቶዎች፣ ${plaintiffRawDocs.size + plaintiffDocTexts.size} ሰነዶች)፣ " +
                    "የተከሳሽ (${defendantBitmaps.size} ፎቶዎች፣ ${defendantRawDocs.size + defendantDocTexts.size} ሰነዶች)።"
            )
        }

        return try {
            suspend fun runFirebaseSummarize(): String {
                val inputContent = content {
                    text(systemInstruction)
                    text(promptHeader)
                    if (plaintiffBitmaps.isNotEmpty() || plaintiffRawDocs.isNotEmpty()) {
                        text("=== የከሳሽ / ይግባኝ ባይ ክስ እና ማስረጃ ፋይሎች ===")
                        plaintiffBitmaps.forEach { image(it) }
                        plaintiffRawDocs.forEach { (bytes, mime) -> inlineData(bytes, mime) }
                    }
                    if (defendantBitmaps.isNotEmpty() || defendantRawDocs.isNotEmpty()) {
                        text("=== የተከሳሽ / መልስ ሰጪ መልስ እና መከላከያ ፋይሎች ===")
                        defendantBitmaps.forEach { image(it) }
                        defendantRawDocs.forEach { (bytes, mime) -> inlineData(bytes, mime) }
                    }
                }
                val response = executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                    withTimeout(CALL_TIMEOUT_MS) {
                        model.generateContent(inputContent)
                    }
                }
                return response.text?.trim().orEmpty()
            }

            val rawResponse = if (trimmedKey.isNotEmpty()) {
                val parts = mutableListOf<RestPart>(
                    RestPart.Text(systemInstruction),
                    RestPart.Text(promptHeader)
                )
                if (plaintiffBitmaps.isNotEmpty() || plaintiffRawDocs.isNotEmpty()) {
                    parts.add(RestPart.Text("=== የከሳሽ / ይግባኝ ባይ ክስ እና ማስረጃ ፋይሎች ==="))
                    plaintiffBitmaps.forEach { parts.add(RestPart.Image(it)) }
                    plaintiffRawDocs.forEach { (bytes, mime) -> parts.add(RestPart.InlineBytes(bytes, mime)) }
                }
                if (defendantBitmaps.isNotEmpty() || defendantRawDocs.isNotEmpty()) {
                    parts.add(RestPart.Text("=== የተከሳሽ / መልስ ሰጪ መልስ እና መከላከያ ፋይሎች ==="))
                    defendantBitmaps.forEach { parts.add(RestPart.Image(it)) }
                    defendantRawDocs.forEach { (bytes, mime) -> parts.add(RestPart.InlineBytes(bytes, mime)) }
                }
                try {
                    executeRestUnaryWithFallback(
                        apiKey = trimmedKey,
                        modelChain = restModelChainFor(option),
                        preferPro = option == GeminiModelOption.PRO_4_ARGON,
                        promptParts = parts
                    )
                } catch (restErr: Exception) {
                    if (!shouldFallbackRestToFirebase(restErr)) throw restErr
                    Log.w(TAG, "Personal key REST summarize failed (${restErr.message}); falling back to Firebase AI", restErr)
                    try {
                        runFirebaseSummarize()
                    } catch (fbErr: Exception) {
                        throw combineRestAndFirebaseError(restErr, fbErr)
                    }
                }
            } else {
                runFirebaseSummarize()
            }

            if (rawResponse.isBlank()) {
                return Result.failure(IllegalStateException("ሞዴሉ ባዶ ማጠቃለያ መልሷል። እባክዎ ፎቶዎቹን ያረጋግጡ።"))
            }

            val parsed = parseSummarizedArguments(rawResponse, fallbackNotes = plaintiffNotes to defendantNotes)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pleadings summarization failed", e)
            Result.failure(Exception(toAmharicError(e, hasUserKey = trimmedKey.isNotEmpty())))
        }
    }

    internal fun parseSummarizedArguments(
        raw: String,
        fallbackNotes: Pair<String, String>
    ): SummarizedArgumentsResult {
        fun extractSection(tag: String): String {
            val regex = Regex("""\[\[$tag\]\]\s*(.*?)(?=\[\[[A-Z_]+\]\]|\z)""", setOf(RegexOption.DOT_MATCHES_ALL))
            return regex.find(raw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        val caseNum = extractSection("CASE_NUMBER")
            .replace("\n", " ")
            .trim()
            .takeIf { it.isNotBlank() && !it.contains("አልተገኘም") && !it.contains("ከሰነዱ") }
            .orEmpty()

        val pSummary = extractSection("PLAINTIFF_ARGUMENT")
        val dSummary = extractSection("DEFENDANT_ARGUMENT")
        val issues = extractSection("PROPOSED_ISSUES")

        return if (pSummary.isNotBlank() || dSummary.isNotBlank() || issues.isNotBlank()) {
            SummarizedArgumentsResult(
                plaintiffSummary = pSummary.ifBlank { fallbackNotes.first.ifBlank { "የከሳሽ/ይግባኝ ባይ ክስ ማጠቃለያ አልቀረበም።" } },
                defendantSummary = dSummary.ifBlank { fallbackNotes.second.ifBlank { "የተከሳሽ/መልስ ሰጪ መልስ አልቀረበም / በሌለበት።" } },
                proposedIssues = issues,
                detectedCaseNumber = caseNum
            )
        } else {
            SummarizedArgumentsResult(
                plaintiffSummary = raw.trim(),
                defendantSummary = fallbackNotes.second.ifBlank { "የተከሳሽ መልስ በጽሑፉ ውስጥ ተካቷል።" },
                proposedIssues = "",
                detectedCaseNumber = caseNum
            )
        }
    }

    fun generateDraftStream(
        option: GeminiModelOption,
        userApiKey: String,
        caseNumber: String,
        ethiopianDate: String,
        caseType: CaseType,
        judges: String,
        approvedPlaintiffSummary: String,
        approvedDefendantSummary: String,
        approvedIssues: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        semanticContext: SemanticStyleContext
    ): Flow<String> = flow {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val systemPrompt = JudicialTemplates.buildSystemInstruction(caseType)
        val userPrompt = buildString {
            append("የመዝገብ ዝርዝር መረጃ፦\n")
            append("• የመዝገብ ቁጥር፦ $caseNumber\n")
            append("• ቀን፦ $ethiopianDate\n")
            append("• የመዝገቡ ዓይነት፦ ${caseType.amharicLabel}\n")
            append("• ዳኛ / ዳኞች፦ $judges\n\n")

            append("=== በዳኛ ኑህ ተገምግመው የጸደቁ የግራ ቀኙ መከራከሪያዎች (JUDGE-APPROVED SUMMARY) ===\n")
            if (approvedPlaintiffSummary.isNotBlank()) {
                append("ሀ. የጸደቀ የከሳሽ / ይግባኝ ባይ ክስ ማጠቃለያ፦\n$approvedPlaintiffSummary\n\n")
            }
            if (approvedDefendantSummary.isNotBlank()) {
                append("ለ. የጸደቀ የተከሳሽ / መልስ ሰጪ መልስ ማጠቃለያ፦\n$approvedDefendantSummary\n\n")
            }
            if (approvedIssues.isNotBlank()) {
                append("ሐ. በዳኛው የጸደቁ ጭብጦች (Approved Issues)፦\n$approvedIssues\n\n")
            }

            append(semanticContext.promptInjectionText)
            append("\n")
            append(
                "ተልዕኮ፦ ዳኛ ኑህ ከላይ የተዘረዘሩትን የከሳሽ እና የተከሳሽ መከራከሪያዎች እንዲሁም ጭብጦችን አጽድቀው ውሳኔ/ብይን እንድታዘጋጅ ትዕዛዝ ሰጥተውሃል። " +
                    "ከላይ በጸደቀው መረጃ እና በዳኛ ኑህ '${caseType.amharicLabel}' አብነት መሰረት ሙሉ፣ ጥልቅና የተዋቀረ የአማርኛ ፍርድ/ብይን ረቂቅ ከራስጌ እስከ ፊርማ ድረስ አዘጋጅ።"
            )
        }

        val accumulated = StringBuilder()
        suspend fun runFirebaseDraftStream() {
            val inputContent = content {
                text(systemPrompt)
                text(userPrompt)
                if (plaintiffBitmaps.isNotEmpty()) {
                    text("=== ማጣቀሻ የከሳሽ ፎቶዎች ===")
                    plaintiffBitmaps.forEach { image(it) }
                }
                if (defendantBitmaps.isNotEmpty()) {
                    text("=== ማጣቀሻ የተከሳሽ ፎቶዎች ===")
                    defendantBitmaps.forEach { image(it) }
                }
            }
            streamFirebaseWithFallback(
                models = firebaseChainFor(option),
                hasEmitted = { accumulated.isNotEmpty() }
            ) { model ->
                model.generateContentStream(inputContent).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
        }

        if (trimmedKey.isNotEmpty()) {
            val parts = mutableListOf<RestPart>(
                RestPart.Text(systemPrompt),
                RestPart.Text(userPrompt)
            )
            if (plaintiffBitmaps.isNotEmpty()) {
                parts.add(RestPart.Text("=== ማጣቀሻ የከሳሽ ፎቶዎች ==="))
                plaintiffBitmaps.forEach { parts.add(RestPart.Image(it)) }
            }
            if (defendantBitmaps.isNotEmpty()) {
                parts.add(RestPart.Text("=== ማጣቀሻ የተከሳሽ ፎቶዎች ==="))
                defendantBitmaps.forEach { parts.add(RestPart.Image(it)) }
            }
            try {
                streamRestWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = parts
                ) { chunk ->
                    accumulated.append(chunk)
                    emit(accumulated.toString())
                }
            } catch (restErr: Exception) {
                if (accumulated.isNotEmpty() || !shouldFallbackRestToFirebase(restErr)) throw restErr
                Log.w(TAG, "Personal key REST draft stream failed (${restErr.message}); falling back to Firebase AI", restErr)
                try {
                    runFirebaseDraftStream()
                } catch (fbErr: Exception) {
                    throw combineRestAndFirebaseError(restErr, fbErr)
                }
            }
        } else {
            runFirebaseDraftStream()
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("ሞዴሉ ባዶ ረቂቅ መልሷል። እባክዎ የጸደቁትን መከራከሪያዎች ወይም መረጃውን ያረጋግጡ።")
        }
    }.flowOn(Dispatchers.IO)

    fun refineDraftStream(
        option: GeminiModelOption,
        userApiKey: String,
        caseType: CaseType,
        currentDraft: String,
        instruction: String,
        styleContext: SemanticStyleContext
    ): Flow<String> = flow {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val systemPrompt = JudicialTemplates.buildSystemInstruction(caseType)
        val prompt = """
            $systemPrompt

            ${styleContext.promptInjectionText}

            === አሁን ያለው የፍርድ/ብይን ረቂቅ ===
            $currentDraft

            === የዳኛው የማሻሻያ ትዕዛዝ (Refinement Instruction) ===
            $instruction

            መመሪያ፦ የዳኛ ኑህን የአጻጻፍ ስልትና መዋቅር ሳታበላሽ፣ ከላይ በቀረበው የማሻሻያ ትዕዛዝ መሰረት ሙሉውን የተሻሻለ ረቂቅ ከራስጌ እስከ ፊርማ ድረስ እንደገና ጽፈህ ስጥ።
        """.trimIndent()

        val accumulated = StringBuilder()
        suspend fun runFirebaseRefineStream() {
            streamFirebaseWithFallback(
                models = firebaseChainFor(option),
                hasEmitted = { accumulated.isNotEmpty() }
            ) { model ->
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
        }

        if (trimmedKey.isNotEmpty()) {
            try {
                streamRestWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = listOf(RestPart.Text(prompt))
                ) { chunk ->
                    accumulated.append(chunk)
                    emit(accumulated.toString())
                }
            } catch (restErr: Exception) {
                if (accumulated.isNotEmpty() || !shouldFallbackRestToFirebase(restErr)) throw restErr
                Log.w(TAG, "Personal key REST refine failed (${restErr.message}); falling back to Firebase AI", restErr)
                try {
                    runFirebaseRefineStream()
                } catch (fbErr: Exception) {
                    throw combineRestAndFirebaseError(restErr, fbErr)
                }
            }
        } else {
            runFirebaseRefineStream()
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("ማሻሻያውን ማዘጋጀት አልተቻለም።")
        }
    }.flowOn(Dispatchers.IO)

    fun companionChatStream(
        option: GeminiModelOption,
        userApiKey: String,
        userMessage: String,
        recentHistory: List<ChatMessageItem>,
        archivedCases: List<JudicialCase>,
        activeCase: JudicialCase?,
        enableGoogleSearch: Boolean = false
    ): Flow<CompanionStreamChunk> = flow {
        val trimmedKey = sanitizeApiKey(userApiKey)
        val archiveDigest = StyleLearningEngine.buildCompanionArchiveDigest(archivedCases)
        val activeCaseContext = activeCase?.let {
            """
            በአሁኑ ጊዜ የተከፈተ መዝገብ፦
            • የመ/ቁ ${it.caseNumber} (${it.ethiopianDate}) - ${it.caseType.amharicLabel}
            • ዳኞች፦ ${it.judges}
            • ረቂቅ ይዘት (ቅንጫቢ)፦ ${it.draftContent.take(2500)}
            """.trimIndent()
        } ?: "በአሁኑ ጊዜ የተከፈተ መዝገብ የለም።"

        val historyText = recentHistory.takeLast(8).joinToString("\n") { msg ->
            val speaker = if (msg.role == ChatRole.USER) "ዳኛ ኑህ" else "ወዳጅህ Gemini"
            "$speaker: ${msg.messageText}"
        }

        val searchHint = if (enableGoogleSearch) {
            "\nማሳሰቢያ፦ Google Search Grounding ንቁ ስለሆነ የኢትዮጵያ ሕጎችን፣ አዋጆችን፣ የሰበር ሰሚ ችሎት ቅጽ ውሳኔዎችን ወይም ወቅታዊ መረጃዎችን ከድር ፈልገህ ከምንጮች ጋር አረጋግጥ።\n"
        } else ""

        val fullPrompt = """
            ${JudicialTemplates.COMPANION_SYSTEM_INSTRUCTION}
            $searchHint
            $archiveDigest

            $activeCaseContext

            === የቅርብ ጊዜ የውይይት ታሪክ ===
            $historyText

            === የአሁኑ የዳኛ ኑህ ጥያቄ/ሐሳብ ===
            $userMessage
        """.trimIndent()

        val accumulated = StringBuilder()
        val collectedSources = linkedMapOf<String, GroundingSource>()

        suspend fun runFirebaseCompanionStream() {
            streamFirebaseWithFallback(
                models = firebaseChainFor(option, useGoogleSearch = enableGoogleSearch),
                hasEmitted = { accumulated.isNotEmpty() }
            ) { model ->
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val groundingChunks = chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks
                    groundingChunks?.forEach { gc ->
                        val web = gc.web
                        val uri = web?.uri.orEmpty()
                        val title = web?.title?.takeIf { it.isNotBlank() } ?: web?.domain.orEmpty()
                        if (uri.isNotBlank()) {
                            collectedSources[uri] = GroundingSource(
                                title = title.ifBlank { uri },
                                uri = uri
                            )
                        }
                    }
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty() || collectedSources.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(CompanionStreamChunk(accumulated.toString(), collectedSources.values.toList()))
                    }
                }
            }
        }

        if (trimmedKey.isNotEmpty()) {
            try {
                streamRestWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = listOf(RestPart.Text(fullPrompt)),
                    enableGoogleSearch = enableGoogleSearch,
                    onGroundingSources = { sources ->
                        sources.forEach { src ->
                            if (src.uri.isNotBlank()) {
                                collectedSources[src.uri] = src
                            }
                        }
                    }
                ) { chunk ->
                    accumulated.append(chunk)
                    emit(CompanionStreamChunk(accumulated.toString(), collectedSources.values.toList()))
                }
                if (collectedSources.isNotEmpty()) {
                    emit(CompanionStreamChunk(accumulated.toString(), collectedSources.values.toList()))
                }
            } catch (restErr: Exception) {
                if (accumulated.isNotEmpty() || !shouldFallbackRestToFirebase(restErr)) throw restErr
                Log.w(TAG, "Personal key REST companion failed (${restErr.message}); falling back to Firebase AI", restErr)
                try {
                    runFirebaseCompanionStream()
                } catch (fbErr: Exception) {
                    throw combineRestAndFirebaseError(restErr, fbErr)
                }
            }
        } else {
            runFirebaseCompanionStream()
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("ከGemini ምላሽ ማግኘት አልተቻለም።")
        }
    }.flowOn(Dispatchers.IO)

    // --- Direct Gemini Developer REST API (when user pastes personal API Key) ---

    private sealed class RestPart {
        data class Text(val value: String) : RestPart()
        data class Image(val bitmap: Bitmap) : RestPart()
        data class InlineBytes(val bytes: ByteArray, val mimeType: String) : RestPart()
    }

    private fun buildRestRequestJson(
        parts: List<RestPart>,
        enableGoogleSearch: Boolean = false
    ): String {
        val partsArray = JSONArray()
        for (part in parts) {
            when (part) {
                is RestPart.Text -> {
                    partsArray.put(JSONObject().apply { put("text", part.value) })
                }
                is RestPart.Image -> {
                    val baos = ByteArrayOutputStream()
                    part.bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    partsArray.put(
                        JSONObject().apply {
                            put(
                                "inline_data",
                                JSONObject().apply {
                                    put("mime_type", "image/jpeg")
                                    put("data", b64)
                                }
                            )
                        }
                    )
                }
                is RestPart.InlineBytes -> {
                    val b64 = Base64.encodeToString(part.bytes, Base64.NO_WRAP)
                    partsArray.put(
                        JSONObject().apply {
                            put(
                                "inline_data",
                                JSONObject().apply {
                                    put("mime_type", part.mimeType)
                                    put("data", b64)
                                }
                            )
                        }
                    )
                }
            }
        }
        return JSONObject().apply {
            put(
                "contents",
                JSONArray().apply {
                    put(JSONObject().apply { put("parts", partsArray) })
                }
            )
            if (enableGoogleSearch) {
                put(
                    "tools",
                    JSONArray().apply {
                        put(JSONObject().apply { put("google_search", JSONObject()) })
                    }
                )
            }
        }.toString()
    }

    private suspend fun executeRestUnaryWithFallback(
        apiKey: String,
        modelChain: List<String>,
        preferPro: Boolean,
        promptParts: List<RestPart>
    ): String {
        val bodyJson = withContext(Dispatchers.Default) { buildRestRequestJson(promptParts) }
        val tried = LinkedHashSet<String>()
        var bestError: Exception? = null

        val cachedForKey = if (cachedDiscoveredKey == apiKey) cachedDiscoveredModels else emptyList()
        val initialQueue = (modelChain + cachedForKey).distinct()

        suspend fun tryModels(candidates: List<String>): String? {
            for (modelName in candidates) {
                if (!tried.add(modelName)) continue
                var backoffMs = 800L
                for (attempt in 0 until MAX_RETRY_ATTEMPTS) {
                    try {
                        return withTimeout(CALL_TIMEOUT_MS) {
                            performRestUnary(apiKey, modelName, bodyJson)
                        }
                    } catch (e: CancellationException) {
                        if (e is TimeoutCancellationException) {
                            bestError = pickMoreInformativeError(bestError, e)
                        } else {
                            throw e
                        }
                    } catch (e: Exception) {
                        bestError = pickMoreInformativeError(bestError, e)
                        if (e is RestApiException) {
                            if (e.httpCode == 401 || e.httpCode == 403 || (e.httpCode == 400 && !isModelOrToolUnsupported(e))) {
                                throw e
                            }
                            if (e.httpCode == 404 || e.httpCode == 429 || e.httpCode == 400) {
                                // Move straight to next model bucket (separate quota / availability) without sleeping
                                break
                            }
                        }
                        if (!isTransientRetryable(e)) break
                    }
                    delay(backoffMs)
                    backoffMs *= 2
                }
            }
            return null
        }

        tryModels(initialQueue)?.let { return it }

        // Dynamic fallback: query live /v1beta/models enabled on this API key
        val discovered = withContext(Dispatchers.IO) { fetchAvailableRestModels(apiKey, preferPro) }
        if (discovered.isNotEmpty()) {
            cachedDiscoveredKey = apiKey
            cachedDiscoveredModels = discovered
            tryModels(discovered)?.let { return it }
        }

        throw bestError ?: IllegalStateException("Gemini REST request failed")
    }

    private suspend fun streamRestWithFallback(
        apiKey: String,
        modelChain: List<String>,
        preferPro: Boolean,
        promptParts: List<RestPart>,
        enableGoogleSearch: Boolean = false,
        onGroundingSources: (List<GroundingSource>) -> Unit = {},
        onChunk: suspend (String) -> Unit
    ) {
        val primaryBodyJson = withContext(Dispatchers.Default) {
            buildRestRequestJson(promptParts, enableGoogleSearch = enableGoogleSearch)
        }
        val tried = LinkedHashSet<String>()
        var bestError: Exception? = null

        val cachedForKey = if (cachedDiscoveredKey == apiKey) cachedDiscoveredModels else emptyList()
        val initialQueue = (modelChain + cachedForKey).distinct()

        suspend fun tryStreamModels(candidates: List<String>, bodyJson: String): Boolean {
            for (modelName in candidates) {
                if (!tried.add(modelName)) continue
                var backoffMs = 800L
                for (attempt in 0 until MAX_RETRY_ATTEMPTS) {
                    var emittedAny = false
                    try {
                        withTimeout(CALL_TIMEOUT_MS) {
                            performRestSseStream(apiKey, modelName, bodyJson) { textPiece, sources ->
                                if (sources.isNotEmpty()) onGroundingSources(sources)
                                if (textPiece.isNotEmpty()) {
                                    emittedAny = true
                                    onChunk(textPiece)
                                }
                            }
                        }
                        if (emittedAny) return true
                    } catch (e: CancellationException) {
                        if (e is TimeoutCancellationException) {
                            bestError = pickMoreInformativeError(bestError, e)
                        } else {
                            throw e
                        }
                    } catch (e: Exception) {
                        bestError = pickMoreInformativeError(bestError, e)
                        if (emittedAny) {
                            throw e
                        }
                        if (e is RestApiException) {
                            if (e.httpCode == 401 || e.httpCode == 403 || (e.httpCode == 400 && !isModelOrToolUnsupported(e))) {
                                throw e
                            }
                            if (e.httpCode == 404 || e.httpCode == 429 || e.httpCode == 400) {
                                // Move immediately to next candidate model
                                break
                            }
                        }
                        if (!isTransientRetryable(e)) break
                    }
                    delay(backoffMs)
                    backoffMs *= 2
                }
            }
            return false
        }

        if (tryStreamModels(initialQueue, primaryBodyJson)) return

        // Dynamic fallback: discover live models available to this API key and stream immediately
        val discovered = withContext(Dispatchers.IO) { fetchAvailableRestModels(apiKey, preferPro) }
        if (discovered.isNotEmpty()) {
            cachedDiscoveredKey = apiKey
            cachedDiscoveredModels = discovered
            if (tryStreamModels(discovered, primaryBodyJson)) return
        }

        // If Google Search tool failed cleanly before streaming, retry without google_search tool
        val googleSearchErr = bestError
        if (enableGoogleSearch && googleSearchErr != null && isModelOrToolUnsupported(googleSearchErr)) {
            tried.clear()
            val plainBodyJson = withContext(Dispatchers.Default) {
                buildRestRequestJson(promptParts, enableGoogleSearch = false)
            }
            val combinedQueue = (initialQueue + discovered).distinct()
            if (tryStreamModels(combinedQueue, plainBodyJson)) return
        }

        throw bestError ?: IllegalStateException("Gemini REST stream failed")
    }

    private fun fetchAvailableRestModels(apiKey: String, preferPro: Boolean): List<String> {
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("x-goog-api-key", apiKey)
            }
            try {
                if (conn.responseCode !in 200..299) return emptyList()
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val modelsArr = JSONObject(raw).optJSONArray("models") ?: return emptyList()
                val candidates = mutableListOf<String>()
                for (i in 0 until modelsArr.length()) {
                    val obj = modelsArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").removePrefix("models/")
                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    var supportsGenerate = false
                    if (methods != null) {
                        for (m in 0 until methods.length()) {
                            if (methods.optString(m) == "generateContent") {
                                supportsGenerate = true
                                break
                            }
                        }
                    }
                    val excluded = !supportsGenerate ||
                        !name.startsWith("gemini-") ||
                        name.startsWith("gemini-1.") ||
                        name.startsWith("gemini-2.0") ||
                        name == "gemini-pro" ||
                        name == "gemini-pro-vision" ||
                        name.contains("embedding") ||
                        name.contains("imagen") ||
                        name.contains("tts") ||
                        name.contains("audio") ||
                        name.contains("live") ||
                        name.contains("image") ||
                        name.contains("nano-banana") ||
                        name.contains("robotics") ||
                        name.contains("computer-use") ||
                        name.contains("customtools") ||
                        name.contains("deep-research") ||
                        name.contains("aqa") ||
                        name.contains("thinking-exp")
                    if (!excluded) {
                        candidates.add(name)
                    }
                }
                candidates.sortedWith(
                    compareByDescending<String> {
                        it == "gemini-4-hydrogen" || it == "gemini-3.8-flash" ||
                            it == "gemini-3.5-flash-lite" || it == "gemini-2.5-flash" ||
                            it == "gemini-2.5-flash-lite"
                    }.thenByDescending {
                        if (preferPro) {
                            it.contains("argon") || it.contains("pro")
                        } else {
                            it.contains("hydrogen") || it.contains("flash")
                        }
                    }.thenByDescending {
                        !it.contains("preview") && !it.contains("exp")
                    }.thenByDescending {
                        it.contains("flash-lite") || it.contains("flash")
                    }
                ).distinct().take(10)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Dynamic Gemini model discovery failed", e)
            emptyList()
        }
    }

    private fun performRestUnary(apiKey: String, modelName: String, bodyJson: String): String {
        val bodyBytes = bodyJson.toByteArray(Charsets.UTF_8)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 85_000
            doOutput = true
            setFixedLengthStreamingMode(bodyBytes.size)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            conn.outputStream.use { out ->
                out.write(bodyBytes)
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = extractRestErrorMessage(raw, code)
                throw RestApiException(code, "HTTP $code: $msg")
            }
            checkRestBlockOrSafety(raw)
            extractTextFromGeminiResponseJson(raw)
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun performRestSseStream(
        apiKey: String,
        modelName: String,
        bodyJson: String,
        onChunk: suspend (String, List<GroundingSource>) -> Unit
    ) {
        val bodyBytes = bodyJson.toByteArray(Charsets.UTF_8)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelName:streamGenerateContent?alt=sse")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 85_000
            doOutput = true
            setFixedLengthStreamingMode(bodyBytes.size)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            conn.outputStream.use { out ->
                out.write(bodyBytes)
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errRaw = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val msg = extractRestErrorMessage(errRaw, code)
                throw RestApiException(code, "HTTP $code: $msg")
            }
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    if (line.startsWith("data:")) {
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isNotEmpty() && jsonStr != "[DONE]") {
                            val errObj = runCatching { JSONObject(jsonStr).optJSONObject("error") }.getOrNull()
                            if (errObj != null) {
                                val errCode = errObj.optInt("code", 500)
                                val errMsg = errObj.optString("message", "Stream error")
                                throw RestApiException(errCode, "HTTP $errCode: $errMsg")
                            }
                            checkRestBlockOrSafety(jsonStr)
                            val textPiece = extractTextFromGeminiResponseJson(jsonStr)
                            val sources = extractGroundingSourcesFromGeminiResponseJson(jsonStr)
                            if (textPiece.isNotEmpty() || sources.isNotEmpty()) {
                                onChunk(textPiece, sources)
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun extractGroundingSourcesFromGeminiResponseJson(raw: String): List<GroundingSource> {
        return try {
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates") ?: return emptyList()
            if (candidates.length() == 0) return emptyList()
            val grounding = candidates.optJSONObject(0)?.optJSONObject("groundingMetadata") ?: return emptyList()
            val chunks = grounding.optJSONArray("groundingChunks") ?: return emptyList()
            val list = mutableListOf<GroundingSource>()
            for (i in 0 until chunks.length()) {
                val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                val uri = web.optString("uri").trim()
                val title = web.optString("title").trim().ifBlank { uri }
                if (uri.isNotBlank()) {
                    list.add(GroundingSource(title = title, uri = uri))
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun checkRestBlockOrSafety(raw: String) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val blockReason = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
        if (blockReason.isNotBlank()) {
            throw IllegalStateException("ጥያቄው በAI የደህንነት መመሪያ ($blockReason) ታግዷል። እባክዎ ጽሑፉን ወይም ፎቶውን ያስተካክሉ።")
        }
    }

    private fun extractRestErrorMessage(raw: String, code: Int): String {
        return try {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "API Error $code"
        } catch (_: Exception) {
            raw.take(200).ifBlank { "API Error $code" }
        }
    }

    private fun extractTextFromGeminiResponseJson(raw: String): String {
        return try {
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                sb.append(t)
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    // --- Firebase AI Logic with Split-Timeout Cross-Model Failover ---

    private suspend fun <T> executeFirebaseUnaryWithFallback(
        models: List<GenerativeModel>,
        block: suspend (GenerativeModel) -> T
    ): T {
        var bestError: Exception? = null
        models.forEachIndexed { index, model ->
            val attemptTimeoutMs = if (index == 0) PRIMARY_FIREBASE_TIMEOUT_MS else FALLBACK_FIREBASE_TIMEOUT_MS
            var backoffMs = 600L
            for (attempt in 0 until 2) {
                try {
                    return withTimeout(attemptTimeoutMs) {
                        block(model)
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.w(TAG, "Firebase AI unary timeout on attempt $index/$attempt", e)
                    bestError = pickMoreInformativeError(bestError, e)
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Firebase AI unary error on model #$index: ${e.message}", e)
                    bestError = pickMoreInformativeError(bestError, e)
                    if (isAppCheckOrOfflineFatal(e)) throw e
                    if (isModelOrToolUnsupported(e) || isQuotaRateLimitError(e) || isBillingOrTierError(e)) {
                        // Move immediately to next model in chain
                        break
                    }
                    if (!isTransientRetryable(e) || attempt == 1) {
                        // If non-transient on this specific model and other models remain, try next model
                        break
                    }
                }
                delay(backoffMs)
                backoffMs *= 2
            }
        }
        throw bestError ?: IllegalStateException("Firebase AI failed")
    }

    private suspend fun streamFirebaseWithFallback(
        models: List<GenerativeModel>,
        hasEmitted: () -> Boolean = { false },
        block: suspend (GenerativeModel) -> Unit
    ) {
        var bestError: Exception? = null
        models.forEachIndexed { index, model ->
            val attemptTimeoutMs = if (index == 0) PRIMARY_FIREBASE_TIMEOUT_MS else FALLBACK_FIREBASE_TIMEOUT_MS
            var backoffMs = 600L
            for (attempt in 0 until 2) {
                try {
                    withTimeout(attemptTimeoutMs) {
                        block(model)
                    }
                    return
                } catch (e: TimeoutCancellationException) {
                    Log.w(TAG, "Firebase AI stream timeout on model #$index/$attempt", e)
                    bestError = pickMoreInformativeError(bestError, e)
                    if (hasEmitted()) throw e
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Firebase AI stream error on model #$index: ${e.message}", e)
                    bestError = pickMoreInformativeError(bestError, e)
                    if (hasEmitted() || isAppCheckOrOfflineFatal(e)) throw e
                    if (isModelOrToolUnsupported(e) || isQuotaRateLimitError(e) || isBillingOrTierError(e)) {
                        // Move immediately to next model in chain
                        break
                    }
                    if (!isTransientRetryable(e) || attempt == 1) {
                        // If other models remain, try next model before giving up
                        break
                    }
                }
                delay(backoffMs)
                backoffMs *= 2
            }
        }
        throw bestError ?: IllegalStateException("Firebase AI stream failed")
    }

    private fun combineRestAndFirebaseError(restErr: Exception, fbErr: Exception): Exception {
        val restMsg = restErr.message.orEmpty().take(120)
        val fbMsg = fbErr.message.orEmpty().take(120)
        return Exception("Firebase AI: $fbMsg | Personal Key: $restMsg", fbErr)
    }

    private fun isAppCheckOrOfflineFatal(e: Exception): Boolean {
        if (e is UnknownHostException || e is ConnectException || e is SSLException) return true
        val msg = (e.message ?: "").lowercase()
        return msg.contains("app check") ||
            msg.contains("appcheck") ||
            msg.contains("attestation") ||
            msg.contains("permission_denied") ||
            msg.contains("403") ||
            msg.contains("unable to resolve host") ||
            msg.contains("failed to connect") ||
            msg.contains("network is unreachable")
    }

    private fun isBillingOrTierError(e: Exception): Boolean {
        val msg = (e.message ?: "").lowercase()
        return msg.contains("billing") ||
            msg.contains("blaze") ||
            msg.contains("tier") ||
            msg.contains("plan")
    }

    private fun errorSeverityRank(e: Exception): Int {
        val msg = (e.message ?: "").lowercase()
        val code = (e as? RestApiException)?.httpCode
        return when {
            code == 401 || msg.contains("api_key_invalid") || msg.contains("api key not valid") -> 100
            msg.contains("app check") || msg.contains("appcheck") || code == 403 || msg.contains("403") -> 90
            isQuotaRateLimitError(e) -> 80
            e is TimeoutCancellationException || e is SocketTimeoutException || e is RequestTimeoutException ||
                code == 503 || code == 500 || isTransientRetryable(e) -> 70
            e is UnknownHostException || e is ConnectException || e is SSLException -> 75
            isModelOrToolUnsupported(e) -> 40
            else -> 60
        }
    }

    private fun pickMoreInformativeError(current: Exception?, next: Exception): Exception {
        if (current == null) return next
        return if (errorSeverityRank(next) >= errorSeverityRank(current)) next else current
    }

    private fun isModelOrToolUnsupported(e: Exception): Boolean {
        if (e is RestApiException && e.httpCode == 404) return true
        val msg = (e.message ?: "").lowercase()
        return msg.contains("404") ||
            msg.contains("not found") ||
            msg.contains("no longer available") ||
            msg.contains("not supported for generatecontent") ||
            msg.contains("is not supported") ||
            msg.contains("thinking_level") ||
            msg.contains("thinkinglevel") ||
            (e is RestApiException && e.httpCode == 400 && (
                msg.contains("tool") ||
                    msg.contains("search") ||
                    msg.contains("grounding") ||
                    msg.contains("model")
                ))
    }

    private fun isQuotaRateLimitError(e: Exception): Boolean {
        if (e is QuotaExceededException) return true
        if (e is RestApiException && e.httpCode == 429) return true
        val msg = (e.message ?: "").lowercase()
        return msg.contains("429") ||
            msg.contains("quota") ||
            msg.contains("resource exhausted") ||
            msg.contains("resource_exhausted") ||
            msg.contains("rate limit") ||
            msg.contains("too many requests")
    }

    private fun isTransientRetryable(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is SocketTimeoutException) return true
        if (e is RestApiException && (e.httpCode == 429 || e.httpCode == 503 || e.httpCode == 500 || e.httpCode == 504)) {
            return true
        }
        val msg = (e.message ?: "").lowercase()
        if (e is ServerException) {
            if ("app check" in msg || "appcheck" in msg || Regex("\\b(?:400|401|403)\\b").containsMatchIn(msg)) {
                return false
            }
            return true
        }
        return isQuotaRateLimitError(e) ||
            msg.contains("503") ||
            msg.contains("504") ||
            msg.contains("timed out") ||
            msg.contains("timeout") ||
            msg.contains("unavailable") ||
            msg.contains("overloaded") ||
            msg.contains("high demand") ||
            msg.contains("temporarily") ||
            msg.contains("deadline exceeded")
    }

    private fun shouldFallbackRestToFirebase(e: Exception): Boolean {
        val code = (e as? RestApiException)?.httpCode
        return code == 400 ||
            code == 401 ||
            code == 403 ||
            code == 404 ||
            code == 429 ||
            code == 500 ||
            code == 503 ||
            code == 504 ||
            e is TimeoutCancellationException ||
            e is SocketTimeoutException ||
            isQuotaRateLimitError(e) ||
            isModelOrToolUnsupported(e) ||
            isTransientRetryable(e)
    }

    private fun hasRootException(t: Throwable, check: (Throwable) -> Boolean): Boolean {
        return generateSequence(t) { it.cause }.any(check)
    }

    fun toAmharicError(e: Throwable, hasUserKey: Boolean = false): String {
        val rawFull = e.message ?: e.localizedMessage ?: ""
        val raw = rawFull.lowercase()
        val detailTag = rawFull.trim().take(150).takeIf { it.isNotBlank() }?.let { "\n[ዝርዝር፦ $it]" }.orEmpty()
        val isCombinedRestAndFb = raw.contains("firebase ai:") && raw.contains("| personal key:")
        return when {
            hasRootException(e) {
                it is UnknownHostException || it is ConnectException || it is SSLException
            } || raw.contains("unable to resolve host") || raw.contains("failed to connect") ||
                raw.contains("network is unreachable") || raw.contains("offline") ||
                (hasRootException(e) { it is IOException } && raw.contains("network")) ->
                "የኢንተርኔት ግንኙነት የለም ወይም ከGoogle/Firebase ጋር መገናኘት አልተቻለም። እባክዎ ዋይፋይ/ሞባይል ዳታ አረጋግጠው እንደገና ይሞክሩ።$detailTag"

            e is TimeoutCancellationException || e is RequestTimeoutException ||
                hasRootException(e) { it is SocketTimeoutException } ||
                raw.contains("timed out") || raw.contains("timeout") ->
                "የAI ምላሽ ጊዜው አልፏል። እባክዎ ኢንተርኔትዎን አረጋግጠው እንደገና ይሞክሩ።$detailTag"

            raw.contains("401") || raw.contains("api key not valid") || raw.contains("api_key_invalid") ->
                "ያስገቡት Gemini API Key ትክክል አይደለም። ከGoogle AI Studio ትክክለኛውን ቁልፍ Paste ያድርጉ (ወይም ቁልፉን አጽድተው ነጻውን Firebase AI ይሞክሩ)።$detailTag"

            raw.contains("app check") || raw.contains("appcheck") || raw.contains("attestation") ||
                (raw.contains("403") && (isCombinedRestAndFb || !hasUserKey || raw.contains("firebase ai:"))) ->
                "የFirebase AI / App Check (HTTP 403) ማረጋገጫ ስህተት ተፈጥሯል። አፑ በስልክ ላይ በDebug APK ከተጫነ ነጻውን አገልግሎት ለማለፍ ከላይ 'API Key አስገባ' ውስጥ ከaistudio.google.com/apikey ነጻ የግል Gemini API Key Paste ያድርጉ።$detailTag"

            raw.contains("403") ->
                "ያስገቡት API Key ወይም ፕሮጀክት የGenerative Language API ፈቃድ የለውም (HTTP 403)።$detailTag"

            raw.contains("404") || raw.contains("no longer available") || raw.contains("not found") ->
                "የተመረጠው የGemini ሞዴል ለዚህ መለያ አልተገኘም (HTTP 404)። እባክዎ የግል API Key ካለዎት 'አስቀምጥ እና ሞክር' ይጫኑ ወይም ቁልፉን አጽድተው Firebase AI ይሞክሩ።$detailTag"

            isQuotaRateLimitError(e as? Exception ?: Exception(rawFull)) ->
                if (hasUserKey) {
                    "ያስገቡት API Key የጥያቄ ገደብ (HTTP 429) ደርሷል። ትንሽ ቆይተው ይሞክሩ ወይም አዲስ API Key ያስገቡ (ወይም Key አጽድተው Firebase AI ይሞክሩ)።$detailTag"
                } else {
                    "የFirebase AI አገልግሎት የጥያቄ ገደብ (HTTP 429) ደርሷል። ከላይ 'API Key አስገባ' ውስጥ የራስዎን ነጻ Gemini API Key ያስገቡ ወይም ጥቂት ሰከንዶች ይቆዩ።$detailTag"
                }

            raw.contains("503") || raw.contains("overloaded") || raw.contains("high demand") || raw.contains("unavailable") ->
                "የGemini አገልግሎት በጊዜያዊነት ተጨናንቋል (503)። እባክዎ ጥቂት ሰከንዶች ቆይተው እንደገና ይሞክሩ።$detailTag"

            else -> "ከGemini API ጋር መገናኘት አልተቻለም፦ ${e.localizedMessage ?: "ያልታወቀ ችግር"}"
        }
    }
}
