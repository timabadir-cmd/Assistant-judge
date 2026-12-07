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
import com.google.firebase.ai.type.GenerativeBackend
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
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "GeminiJudicialService"
private const val CALL_TIMEOUT_MS = 90_000L
private const val MAX_RETRY_ATTEMPTS = 2

private class RestApiException(val httpCode: Int, message: String) : Exception(message)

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

    @Volatile
    private var cachedDiscoveredKey: String = ""

    @Volatile
    private var cachedDiscoveredModels: List<String> = emptyList()

    private fun buildFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        useGoogleSearch: Boolean = false
    ): GenerativeModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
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
                GeminiModelOption.PRO_4_ARGON -> listOf(firebaseHydrogenSearchModel, firebaseFlashSearchModel)
                else -> listOf(firebaseHydrogenSearchModel, firebaseFlashSearchModel)
            }
        } else {
            when (option) {
                GeminiModelOption.HYDROGEN_4 -> listOf(firebaseHydrogenModel, firebaseFlashLiteModel)
                GeminiModelOption.FLASH_3_8 -> listOf(firebaseFlashModel, firebaseFlashLiteModel)
                GeminiModelOption.PRO_4_ARGON -> listOf(firebaseProModel, firebaseHydrogenModel, firebaseFlashLiteModel)
            }
        }

    private fun restModelChainFor(option: GeminiModelOption): List<String> =
        when (option) {
            GeminiModelOption.HYDROGEN_4 -> listOf(
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite"
            )
            GeminiModelOption.FLASH_3_8 -> listOf(
                "gemini-3.8-flash",
                "gemini-4-hydrogen",
                "gemini-3.5-flash-lite"
            )
            GeminiModelOption.PRO_4_ARGON -> listOf(
                "gemini-4-argon",
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite"
            )
        }

    suspend fun testConnection(option: GeminiModelOption, userApiKey: String): Result<Long> {
        val start = System.currentTimeMillis()
        val trimmedKey = userApiKey.trim()
        return try {
            if (trimmedKey.isNotEmpty()) {
                executeRestUnaryWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = listOf(RestPart.Text("Reply with OK only."))
                )
            } else {
                executeFirebaseUnaryWithFallback(firebaseChainFor(option)) { model ->
                    withTimeout(30_000L) {
                        model.generateContent("Reply with OK only.")
                    }
                }
            }
            Result.success(System.currentTimeMillis() - start)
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
        val trimmedKey = userApiKey.trim()
        val instruction =
            "ከዚህ '$fileName' የPDF ሰነድ ገጾች ላይ ያለውን የአማርኛ እና የእንግሊዝኛ ጽሑፍ ቃል በቃል ያለምንም ማሻሻያ አውጣ።\n" +
                "1. ቅደም ተከተሉን ጠብቅ።\n" +
                "2. ተጨማሪ አስተያየት አትጨምር፤ የሰነዱን ጽሑፍ ብቻ መልስ።"
        return try {
            val text = if (trimmedKey.isNotEmpty()) {
                val parts = mutableListOf<RestPart>(RestPart.Text(instruction))
                pageBitmaps.take(8).forEach { parts.add(RestPart.Image(it)) }
                executeRestUnaryWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = parts
                )
            } else {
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
                response.text?.trim().orEmpty()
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
        val trimmedKey = userApiKey.trim()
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
            val resultText = if (trimmedKey.isNotEmpty()) {
                val parts = mutableListOf<RestPart>(RestPart.Text(instruction))
                if (!extractedText.isNullOrBlank()) {
                    parts.add(RestPart.Text("=== የሰነዱ ጽሑፍ ($fileName) ===\n${extractedText.take(28_000)}"))
                } else if (rawBytes != null && rawBytes.isNotEmpty()) {
                    parts.add(RestPart.InlineBytes(rawBytes, mimeType))
                }
                executeRestUnaryWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = parts
                )
            } else {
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
                response.text?.trim().orEmpty()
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
        val trimmedKey = userApiKey.trim()
        val instruction =
            "ይህ የፍርድ ቤት ወይም የዳኛ ድምፅ ቅጂ ነው ($contextLabel)።\n" +
                "1. በድምፅ ቅጂው ውስጥ የተነገረውን ቃል በቃል (በአማርኛ፣ በእንግሊዝኛ ወይም በኦሮምኛ እንደተነገረው) በትክክል ጻፍ (Transcribe)።\n" +
                "2. አስፈላጊ ከሆነ በመጨረሻ ላይ የ2-3 መስመር አጭር ማጠቃለያ ጨምር።\n" +
                "ግልጽ እና ለመዝገብ ዝግጁ የሆነ ጽሑፍ ብቻ ስጥ።"
        return try {
            val resultText = if (trimmedKey.isNotEmpty()) {
                val parts = listOf(
                    RestPart.InlineBytes(audioBytes, mimeType),
                    RestPart.Text(instruction)
                )
                executeRestUnaryWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = parts
                )
            } else {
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
                response.text?.trim().orEmpty()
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
        val trimmedKey = userApiKey.trim()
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
                executeRestUnaryWithFallback(
                    apiKey = trimmedKey,
                    modelChain = restModelChainFor(option),
                    preferPro = option == GeminiModelOption.PRO_4_ARGON,
                    promptParts = parts
                )
            } else {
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
                response.text?.trim().orEmpty()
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
        val trimmedKey = userApiKey.trim()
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
            streamRestWithFallback(
                apiKey = trimmedKey,
                modelChain = restModelChainFor(option),
                preferPro = option == GeminiModelOption.PRO_4_ARGON,
                promptParts = parts
            ) { chunk ->
                accumulated.append(chunk)
                emit(accumulated.toString())
            }
        } else {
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
            streamFirebaseWithFallback(firebaseChainFor(option)) { model ->
                withTimeout(CALL_TIMEOUT_MS) {
                    model.generateContentStream(inputContent).collect { chunk ->
                        val piece = chunk.text.orEmpty()
                        if (piece.isNotEmpty()) {
                            accumulated.append(piece)
                            emit(accumulated.toString())
                        }
                    }
                }
            }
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
        val trimmedKey = userApiKey.trim()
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
        if (trimmedKey.isNotEmpty()) {
            streamRestWithFallback(
                apiKey = trimmedKey,
                modelChain = restModelChainFor(option),
                preferPro = option == GeminiModelOption.PRO_4_ARGON,
                promptParts = listOf(RestPart.Text(prompt))
            ) { chunk ->
                accumulated.append(chunk)
                emit(accumulated.toString())
            }
        } else {
            streamFirebaseWithFallback(firebaseChainFor(option)) { model ->
                withTimeout(CALL_TIMEOUT_MS) {
                    model.generateContentStream(prompt).collect { chunk ->
                        val piece = chunk.text.orEmpty()
                        if (piece.isNotEmpty()) {
                            accumulated.append(piece)
                            emit(accumulated.toString())
                        }
                    }
                }
            }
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
        val trimmedKey = userApiKey.trim()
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

        if (trimmedKey.isNotEmpty()) {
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
        } else {
            streamFirebaseWithFallback(firebaseChainFor(option, useGoogleSearch = enableGoogleSearch)) { model ->
                withTimeout(CALL_TIMEOUT_MS) {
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
        var lastError: Exception? = null

        val cachedForKey = if (cachedDiscoveredKey == apiKey) cachedDiscoveredModels else emptyList()
        val initialQueue = (modelChain + cachedForKey).distinct()

        suspend fun tryModels(candidates: List<String>): String? {
            for (modelName in candidates) {
                if (!tried.add(modelName)) continue
                var backoffMs = 1000L
                for (attempt in 0 until MAX_RETRY_ATTEMPTS) {
                    try {
                        return withTimeout(CALL_TIMEOUT_MS) {
                            performRestUnary(apiKey, modelName, bodyJson)
                        }
                    } catch (e: CancellationException) {
                        if (e is TimeoutCancellationException) {
                            lastError = e
                        } else {
                            throw e
                        }
                    } catch (e: Exception) {
                        lastError = e
                        if (e is RestApiException) {
                            if (e.httpCode == 400 || e.httpCode == 401 || e.httpCode == 403) {
                                throw e
                            }
                            if (e.httpCode == 404) {
                                // Model ID unavailable on this key; switch to next model immediately
                                break
                            }
                        }
                        if (!isRetryableError(e)) break
                    }
                    delay(backoffMs)
                    backoffMs *= 2
                }
            }
            return null
        }

        tryModels(initialQueue)?.let { return it }

        // Dynamic fallback: query live /v1beta/models enabled on this API key if static IDs failed
        val discovered = withContext(Dispatchers.IO) { fetchAvailableRestModels(apiKey, preferPro) }
        if (discovered.isNotEmpty()) {
            cachedDiscoveredKey = apiKey
            cachedDiscoveredModels = discovered
            tryModels(discovered)?.let { return it }
        }

        throw lastError ?: IllegalStateException("Gemini REST request failed")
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
        val bodyJson = withContext(Dispatchers.Default) {
            buildRestRequestJson(promptParts, enableGoogleSearch = enableGoogleSearch)
        }
        val tried = LinkedHashSet<String>()
        var lastError: Exception? = null

        val cachedForKey = if (cachedDiscoveredKey == apiKey) cachedDiscoveredModels else emptyList()
        val initialQueue = (modelChain + cachedForKey).distinct()

        suspend fun tryStreamModels(candidates: List<String>): Boolean {
            for (modelName in candidates) {
                if (!tried.add(modelName)) continue
                var backoffMs = 1000L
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
                            lastError = e
                        } else {
                            throw e
                        }
                    } catch (e: Exception) {
                        lastError = e
                        if (emittedAny) {
                            // Do not corrupt partial stream on another model if chunks were already emitted
                            throw e
                        }
                        if (e is RestApiException) {
                            if (e.httpCode == 400 || e.httpCode == 401 || e.httpCode == 403) {
                                throw e
                            }
                            if (e.httpCode == 404) {
                                // Model ID unavailable on this key; move to next model without sleeping
                                break
                            }
                        }
                        if (!isRetryableError(e)) break
                    }
                    delay(backoffMs)
                    backoffMs *= 2
                }
            }
            return false
        }

        if (tryStreamModels(initialQueue)) return

        // Dynamic fallback: discover live models available to this API key and stream immediately
        val discovered = withContext(Dispatchers.IO) { fetchAvailableRestModels(apiKey, preferPro) }
        if (discovered.isNotEmpty()) {
            cachedDiscoveredKey = apiKey
            cachedDiscoveredModels = discovered
            if (tryStreamModels(discovered)) return
        }

        throw lastError ?: IllegalStateException("Gemini REST stream failed")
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
                    if (supportsGenerate &&
                        name.startsWith("gemini-") &&
                        !name.contains("embedding") &&
                        !name.contains("imagen") &&
                        !name.contains("tts") &&
                        !name.contains("audio") &&
                        !name.contains("image") &&
                        !name.contains("nano-banana") &&
                        !name.contains("robotics") &&
                        !name.contains("computer-use")
                    ) {
                        candidates.add(name)
                    }
                }
                candidates.sortedWith(
                    compareByDescending<String> {
                        it.contains("hydrogen") || it.contains("3.8") || it.contains("3.5") || it.contains("4-")
                    }.thenByDescending {
                        if (preferPro) it.contains("pro") || it.contains("argon") else it.contains("hydrogen") || it.contains("flash")
                    }.thenByDescending {
                        it.contains("flash-lite") || it.contains("flash")
                    }.thenByDescending {
                        !it.contains("thinking") && !it.contains("exp")
                    }
                ).distinct().take(6)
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

    // --- Firebase AI Logic with Cross-Model 429/503 Fallback ---

    private suspend fun <T> executeFirebaseUnaryWithFallback(
        models: List<GenerativeModel>,
        block: suspend (GenerativeModel) -> T
    ): T {
        var lastError: Exception? = null
        for (model in models) {
            var backoffMs = 1000L
            for (attempt in 0 until 2) {
                try {
                    return block(model)
                } catch (e: CancellationException) {
                    if (e is TimeoutCancellationException) {
                        lastError = e
                    } else {
                        throw e
                    }
                } catch (e: Exception) {
                    lastError = e
                    if (!isRetryableError(e)) throw e
                }
                delay(backoffMs)
                backoffMs *= 2
            }
        }
        throw lastError ?: IllegalStateException("Firebase AI failed")
    }

    private suspend fun streamFirebaseWithFallback(
        models: List<GenerativeModel>,
        block: suspend (GenerativeModel) -> Unit
    ) {
        var lastError: Exception? = null
        for (model in models) {
            var backoffMs = 1000L
            for (attempt in 0 until 2) {
                try {
                    block(model)
                    return
                } catch (e: CancellationException) {
                    if (e is TimeoutCancellationException) {
                        lastError = e
                    } else {
                        throw e
                    }
                } catch (e: Exception) {
                    lastError = e
                    if (!isRetryableError(e)) throw e
                }
                delay(backoffMs)
                backoffMs *= 2
            }
        }
        throw lastError ?: IllegalStateException("Firebase AI stream failed")
    }

    private fun isRetryableError(e: Exception): Boolean {
        if (e is RestApiException && (e.httpCode == 429 || e.httpCode == 503 || e.httpCode == 500)) {
            return true
        }
        val msg = (e.message ?: "").lowercase()
        return msg.contains("503") ||
            msg.contains("429") ||
            msg.contains("unavailable") ||
            msg.contains("overloaded") ||
            msg.contains("resource exhausted") ||
            msg.contains("quota") ||
            msg.contains("rate limit") ||
            msg.contains("temporarily")
    }

    fun toAmharicError(e: Throwable, hasUserKey: Boolean = false): String {
        val raw = (e.message ?: e.localizedMessage ?: "").lowercase()
        return when {
            e is TimeoutCancellationException ->
                "የAI ትንተናው ከ90 ሰከንድ በላይ ስለወሰደ ጊዜው አልፏል። እባክዎ የፎቶዎቹን ብዛት በመቀነስ ወይም እንደገና ይሞክሩ።"
            raw.contains("401") || raw.contains("api key not valid") || raw.contains("api_key_invalid") ->
                "ያስገቡት Gemini API Key ትክክል አይደለም። እባክዎ ከGoogle AI Studio ትክክለኛውን ቁልፍ Copy አድርገው Paste ያድርጉ።"
            raw.contains("403") || raw.contains("app check") ->
                "የደህንነት ማረጋገጫ (HTTP 403) ስህተት ተፈጥሯል። እባክዎ የራስዎን Gemini API Key ከላይ ባለው ሳጥን ውስጥ ያስገቡ።"
            raw.contains("404") || raw.contains("no longer available") || raw.contains("not found") ->
                "የተመረጠው የGemini ሞዴል ለዚህ መለያ አልተገኘም (HTTP 404)። እባክዎ ከላይ ቅንብር ውስጥ 'ፈጣን ሞዴል (Gemini 3.8 Flash)' የሚለውን ይምረጡ ወይም እንደገና ይሞክሩ።"
            raw.contains("429") || raw.contains("quota") || raw.contains("resource exhausted") || raw.contains("rate limit") ->
                if (hasUserKey) {
                    "ያስገቡት API Key የጥያቄ ገደብ (HTTP 429) ደርሷል። እባክዎ ትንሽ ቆይተው ይሞክሩ ወይም Flash ሞዴልን ይምረጡ።"
                } else {
                    "የጋራው ነጻ የAI ገደብ (HTTP 429) ሞልቷል። ወዲያውኑ እንዲሰራልዎ ከላይ ባለው 'Gemini API Key' ሳጥን ውስጥ የራስዎን API Key Copy-Paste አድርገው ያስገቡ!"
                }
            raw.contains("503") || raw.contains("overloaded") || raw.contains("unavailable") ->
                "የGemini አገልግሎት በጊዜያዊነት ተጨናንቋል (503)። እባክዎ ጥቂት ሰከንዶች ቆይተው እንደገና ይሞክሩ።"
            raw.contains("network") || raw.contains("unable to resolve host") || raw.contains("offline") ->
                "የኢንተርኔት ግንኙነት የለም። መረጃዎ በአካባቢው (Offline) ተቀምጧል፤ ግንኙነት ሲመለስ ይመሳሰላል።"
            else -> "ስህተት ተፈጥሯል፦ ${e.localizedMessage ?: "ያልታወቀ ችግር"}"
        }
    }
}
