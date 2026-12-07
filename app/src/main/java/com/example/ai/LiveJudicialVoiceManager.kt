package com.example.ai

import android.annotation.SuppressLint
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.LiveAudioConversationConfig
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "LiveJudicialVoice"

enum class LiveVoiceMode(val amharicLabel: String, val subtitle: String) {
    JUDICIAL_CONVERSATION(
        amharicLabel = "ቀጥታ የድምፅ ውይይት (Live Voice)",
        subtitle = "ከረዳት ዳኛ Gemini ጋር በቀጥታ በድምፅ መነጋገር"
    ),
    COURTROOM_TRANSLATOR(
        amharicLabel = "ቀጥታ የችሎት ትርጉም (Live Translate)",
        subtitle = "በአማርኛ፣ እንግሊዝኛ እና አፋን ኦሮሞ ቀጥታ የድምፅ ትርጉም"
    )
}

enum class TranslationPair(val label: String, val promptInstruction: String) {
    AMHARIC_ENGLISH(
        label = "አማርኛ ↔ English",
        promptInstruction = "Translate spoken Amharic immediately into clear legal English, and spoken English immediately into clear legal Amharic."
    ),
    AMHARIC_OROMO(
        label = "አማርኛ ↔ Afaan Oromo",
        promptInstruction = "Translate spoken Amharic immediately into Afaan Oromo, and spoken Afaan Oromo immediately into clear Amharic."
    ),
    ENGLISH_OROMO(
        label = "English ↔ Afaan Oromo",
        promptInstruction = "Translate spoken English immediately into Afaan Oromo, and spoken Afaan Oromo immediately into clear English."
    )
}

data class LiveTranscriptEntry(
    val id: String,
    val speakerLabel: String,
    val text: String,
    val isUser: Boolean
)

data class LiveVoiceState(
    val isConnecting: Boolean = false,
    val isActive: Boolean = false,
    val mode: LiveVoiceMode = LiveVoiceMode.JUDICIAL_CONVERSATION,
    val translationPair: TranslationPair = TranslationPair.AMHARIC_ENGLISH,
    val transcripts: List<LiveTranscriptEntry> = emptyList(),
    val errorMessage: String? = null
)

@OptIn(PublicPreviewAPI::class)
class LiveJudicialVoiceManager {

    private val _state = MutableStateFlow(LiveVoiceState())
    val state: StateFlow<LiveVoiceState> = _state.asStateFlow()

    private var activeSession: LiveSession? = null

    fun setMode(mode: LiveVoiceMode) {
        _state.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun setTranslationPair(pair: TranslationPair) {
        _state.update { it.copy(translationPair = pair, errorMessage = null) }
    }

    fun clearTranscripts() {
        _state.update { it.copy(transcripts = emptyList(), errorMessage = null) }
    }

    @SuppressLint("MissingPermission")
    fun startSession(
        scope: CoroutineScope,
        caseContextSummary: String
    ) {
        val current = _state.value
        if (current.isConnecting || current.isActive) return

        _state.update { it.copy(isConnecting = true, errorMessage = null) }

        scope.launch(Dispatchers.IO) {
            try {
                val systemPromptText = when (current.mode) {
                    LiveVoiceMode.JUDICIAL_CONVERSATION -> buildString {
                        append("አንተ በሐረሪ ክልል ከፍተኛ ፍርድ ቤት የዳኛ ኑህ መሀመድ የቅርብ ረዳት ዳኛ (Gemini Live Voice Assistant) ነህ። ")
                        append("በአማርኛ ወይም በእንግሊዝኛ ዳኛው በድምፅ ሲያናግሩህ በአጭር፣ ግልጽ እና የተከበረ የፍርድ ቤት ቋንቋ በቀጥታ መልስ ስጥ። ")
                        if (caseContextSummary.isNotBlank()) {
                            append("\nየአሁኑ መዝገብ አውድ፦ $caseContextSummary")
                        }
                    }
                    LiveVoiceMode.COURTROOM_TRANSLATOR -> buildString {
                        append("You are an official real-time courtroom interpreter for Judge Nuh Mohamed at Harari Regional High Court. ")
                        append(current.translationPair.promptInstruction)
                        append(" Output ONLY the faithful interpretation without commentary, adding legal precision.")
                    }
                }

                val liveConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    speechConfig = SpeechConfig(voice = Voice("Aoede"))
                    inputAudioTranscription = AudioTranscriptionConfig()
                    outputAudioTranscription = AudioTranscriptionConfig()
                }

                val systemContent = content("system") { text(systemPromptText) }
                val liveModels = listOf(
                    "gemini-3.1-flash-live-preview",
                    "gemini-live-2.5-flash-native-audio",
                    "gemini-2.5-flash-native-audio-preview-12-2025"
                )

                var connectedSession: LiveSession? = null
                var lastErr: Exception? = null
                for (modelName in liveModels) {
                    try {
                        val liveModel = Firebase.ai.liveModel(
                            modelName = modelName,
                            generationConfig = liveConfig,
                            systemInstruction = systemContent
                        )
                        connectedSession = liveModel.connect()
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastErr = e
                        Log.w(TAG, "Live API connect failed on $modelName", e)
                    }
                }

                val session = connectedSession
                    ?: throw (lastErr ?: IllegalStateException("Live API connection failed"))

                activeSession = session
                val conversationConfig = LiveAudioConversationConfig.Builder()
                    .setEnableInterruptions(true)
                    .setTranscriptHandler { input, output ->
                        val inText = input?.text?.trim().orEmpty()
                        val outText = output?.text?.trim().orEmpty()
                        if (inText.isNotEmpty() || outText.isNotEmpty()) {
                            _state.update { st ->
                                val updated = st.transcripts.toMutableList()
                                if (inText.isNotEmpty()) {
                                    updated.add(
                                        LiveTranscriptEntry(
                                            id = "in_${System.nanoTime()}",
                                            speakerLabel = if (st.mode == LiveVoiceMode.COURTROOM_TRANSLATOR) "ተናጋሪ" else "ዳኛ ኑህ",
                                            text = inText,
                                            isUser = true
                                        )
                                    )
                                }
                                if (outText.isNotEmpty()) {
                                    updated.add(
                                        LiveTranscriptEntry(
                                            id = "out_${System.nanoTime()}",
                                            speakerLabel = if (st.mode == LiveVoiceMode.COURTROOM_TRANSLATOR) "ትርጉም" else "Gemini Live",
                                            text = outText,
                                            isUser = false
                                        )
                                    )
                                }
                                st.copy(transcripts = updated.takeLast(40))
                            }
                        }
                    }
                    .setGoAwayHandler {
                        _state.update { st ->
                            st.copy(
                                isActive = false,
                                isConnecting = false,
                                errorMessage = "የLive የድምፅ ክፍለ ጊዜ ተጠናቋል፤ እንደገና መጀመር ይችላሉ።"
                            )
                        }
                    }
                    .build()

                session.startAudioConversation(conversationConfig)
                _state.update { it.copy(isConnecting = false, isActive = true, errorMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live Voice session error", e)
                runCatching { activeSession?.close() }
                activeSession = null
                val raw = (e.message ?: e.localizedMessage ?: "").lowercase()
                val friendlyErr = when {
                    raw.contains("app check") || raw.contains("appcheck") || raw.contains("403") ->
                        "የቀጥታ ድምፅ (Live Voice) የFirebase App Check (403) ማረጋገጫ አላለፈም። በስልክ ላይ የድምፅ ቀረጻን ወይም የጽሁፍ ውይይትን ከግል API Key ጋር መጠቀም ይችላሉ።"
                    raw.contains("unable to resolve host") || raw.contains("failed to connect") || raw.contains("network") ->
                        "የቀጥታ ድምፅ ግንኙነት አልተሳካም፦ የኢንተርኔት ግንኙነት የለም።"
                    else ->
                        "የቀጥታ ድምፅ ግንኙነት አልተሳካም፦ ${e.localizedMessage ?: "እባክዎ እንደገና ይሞክሩ"}"
                }
                _state.update {
                    it.copy(
                        isConnecting = false,
                        isActive = false,
                        errorMessage = friendlyErr
                    )
                }
            }
        }
    }

    fun stopSession(scope: CoroutineScope) {
        val session = activeSession
        activeSession = null
        _state.update { it.copy(isConnecting = false, isActive = false) }
        if (session != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { session.stopAudioConversation() }
                runCatching { session.close() }
            }
        }
    }

    fun stopBlockingOnClear() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            runCatching { session.stopAudioConversation() }
        }
    }
}
