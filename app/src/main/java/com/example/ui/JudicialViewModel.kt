package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.GeminiJudicialService
import com.example.ai.LiveJudicialVoiceManager
import com.example.ai.LiveVoiceMode
import com.example.ai.LiveVoiceState
import com.example.ai.StyleLearningEngine
import com.example.ai.TranslationPair
import com.example.data.local.JudicialPreferences
import com.example.data.local.SavedGoogleAccount
import com.example.data.repository.FirebaseCloudStatus
import com.example.data.repository.JudicialRepository
import com.example.model.AttachedDocAttachment
import com.example.model.CaseType
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.GeminiModelOption
import com.example.model.GroundingSource
import com.example.model.JudicialCase
import com.example.model.MainMenu
import com.example.model.QualityGrade
import com.example.model.SourceKind
import com.example.model.SyncStatus
import com.example.util.AudioCaptureHelper
import com.example.util.ExtractedFileResult
import com.example.util.JudicialNotificationHelper
import com.example.util.MediaAndDocumentUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface GenerationStatus {
    data object Idle : GenerationStatus
    data class Preparing(val message: String) : GenerationStatus
    data object Streaming : GenerationStatus
    data object Done : GenerationStatus
    data class Error(val message: String) : GenerationStatus
}

enum class AudioTarget {
    PLAINTIFF,
    DEFENDANT,
    COMPANION
}

data class WorkspaceState(
    val activeCaseId: String? = null,
    val caseNumber: String = "",
    val ethiopianDate: String = "16/03/2019 ዓ.ም",
    val caseType: CaseType = CaseType.DIRECT_JUDGMENT,
    val judges: String = "ኑህ መሀመድ",
    val plaintiffNotes: String = "",
    val defendantNotes: String = "",
    val plaintiffPhotoUris: List<Uri> = emptyList(),
    val defendantPhotoUris: List<Uri> = emptyList(),
    val plaintiffDocs: List<AttachedDocAttachment> = emptyList(),
    val defendantDocs: List<AttachedDocAttachment> = emptyList(),
    val analyzingDocId: String? = null,
    val activeRecordingTarget: AudioTarget? = null,
    val transcribingTarget: AudioTarget? = null,
    val summarizedPlaintiffArgument: String = "",
    val summarizedDefendantArgument: String = "",
    val summarizedIssues: String = "",
    val hasArgumentSummary: Boolean = false,
    val isArgumentsApproved: Boolean = false,
    val isSummarizing: Boolean = false,
    val draftText: String = "",
    val qualityGrade: QualityGrade = QualityGrade.UNGRADED,
    val generationStatus: GenerationStatus = GenerationStatus.Idle,
    val semanticMatchSummary: String = "",
    val refinementInput: String = "",
    val isRefining: Boolean = false,
    val companionInput: String = "",
    val isCompanionResponding: Boolean = false,
    val companionStreamingText: String = "",
    val companionStreamingSources: List<GroundingSource> = emptyList(),
    val companionGoogleSearchEnabled: Boolean = false,
    val companionMessageSources: Map<String, List<GroundingSource>> = emptyMap(),
    val showCompanionSheet: Boolean = false
)

data class ArchivesState(
    val searchQuery: String = "",
    val filterCaseType: CaseType? = null,
    val defaultImportType: CaseType = CaseType.DIRECT_JUDGMENT,
    val isImporting: Boolean = false,
    val importStatus: String? = null,
    val exportingCaseId: String? = null
)

class JudicialViewModel(
    private val repository: JudicialRepository,
    private val prefs: JudicialPreferences,
    private val geminiService: GeminiJudicialService,
    private val appContext: Context,
    val currentUserId: String
) : ViewModel() {

    private val _activeMenu = MutableStateFlow(MainMenu.WORKSPACE)
    val activeMenu: StateFlow<MainMenu> = _activeMenu.asStateFlow()

    private val _workspace = MutableStateFlow(WorkspaceState())
    val workspace: StateFlow<WorkspaceState> = _workspace.asStateFlow()

    private val _archives = MutableStateFlow(ArchivesState())
    val archives: StateFlow<ArchivesState> = _archives.asStateFlow()

    private val _showSettingsModal = MutableStateFlow(false)
    val showSettingsModal: StateFlow<Boolean> = _showSettingsModal.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _isSyncingNow = MutableStateFlow(false)
    val isSyncingNow: StateFlow<Boolean> = _isSyncingNow.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _cloudStatus = MutableStateFlow(
        FirebaseCloudStatus(
            databaseId = runCatching { appContext.getString(R.string.firestore_database_id) }.getOrDefault("")
        )
    )
    val cloudStatus: StateFlow<FirebaseCloudStatus> = _cloudStatus.asStateFlow()

    private val audioHelper = AudioCaptureHelper()
    private val liveVoiceManager = LiveJudicialVoiceManager()
    val liveVoiceState: StateFlow<LiveVoiceState> = liveVoiceManager.state

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    val selectedModel: StateFlow<GeminiModelOption> = prefs.selectedModel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GeminiModelOption.HYDROGEN_4)

    val userApiKey: StateFlow<String> = prefs.userApiKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val biometricLockEnabled: StateFlow<Boolean> = prefs.biometricLockEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val lastSyncMillis: StateFlow<Long> = prefs.lastSyncMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val lastConnectionStatus: StateFlow<String> = prefs.lastConnectionStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "አልተሞከረም")

    val isOnline: StateFlow<Boolean> = repository.observeNetworkAvailability()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val allCases: StateFlow<List<JudicialCase>> = repository.observeLocalCases(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val filteredArchivedCases: StateFlow<List<JudicialCase>> =
        combine(allCases, _archives) { cases, filter ->
            val q = filter.searchQuery.trim().lowercase()
            cases.filter { item ->
                val typeOk = filter.filterCaseType == null || item.caseType == filter.filterCaseType
                val queryOk = q.isBlank() ||
                    item.caseNumber.lowercase().contains(q) ||
                    item.judges.lowercase().contains(q) ||
                    item.draftContent.lowercase().contains(q) ||
                    (item.fileName?.lowercase()?.contains(q) == true)
                typeOk && queryOk
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val learnedStyleCount: StateFlow<Int> = allCases
        .map { list ->
            list.count {
                it.sourceKind == SourceKind.IMPORTED_STYLE_REF ||
                    it.qualityGrade == QualityGrade.EXCELLENT ||
                    it.qualityGrade == QualityGrade.GOOD
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val knownAccounts: StateFlow<List<SavedGoogleAccount>> = prefs.knownGoogleAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pendingSyncCount: StateFlow<Int> = repository.observeTotalPendingSyncCount(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeCaseRefinements: StateFlow<List<ChatMessageItem>> = _workspace
        .map { it.activeCaseId }
        .flatMapLatest { caseId ->
            if (caseId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeLocalRefinements(currentUserId, caseId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val companionChats: StateFlow<List<ChatMessageItem>> =
        repository.observeLocalCompanionChats(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        startRemoteSyncObservers()
    }

    private fun startRemoteSyncObservers() {
        viewModelScope.launch {
            repository.observeAndMergeRemoteCases(currentUserId).collectLatest { res ->
                res.fold(
                    onSuccess = { _lastSyncError.value = null },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: err.message ?: "የCloud ማመሳሰል ስህተት"
                        _lastSyncError.value = msg
                        _cloudStatus.update { it.copy(isConnected = false, errorMessage = msg) }
                    }
                )
            }
        }
        viewModelScope.launch {
            repository.observeAndMergeRemoteCompanionChats(currentUserId).collectLatest { res ->
                res.onFailure { err ->
                    _lastSyncError.value = err.localizedMessage ?: err.message ?: "የውይይት Cloud ማመሳሰል ስህተት"
                }
            }
        }
        viewModelScope.launch {
            isOnline.collectLatest { online ->
                if (online) {
                    syncPendingNow(silent = true)
                } else {
                    _cloudStatus.update { it.copy(isConnected = false) }
                }
            }
        }
    }

    fun selectMenu(menu: MainMenu) {
        _activeMenu.value = menu
    }

    fun toggleSettingsModal(show: Boolean) {
        _showSettingsModal.value = show
    }

    fun setSelectedModel(option: GeminiModelOption) {
        viewModelScope.launch {
            prefs.setSelectedModel(option)
            _toastEvents.tryEmit("ሞዴል ወደ ${option.amharicLabel} ተቀይሯል።")
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setBiometricLockEnabled(enabled)
        }
    }

    fun saveAndTestApiKey(rawKey: String) {
        val cleaned = GeminiJudicialService.sanitizeApiKey(rawKey)
        viewModelScope.launch {
            prefs.setUserApiKey(cleaned)
            if (cleaned.isEmpty()) {
                prefs.setLastConnectionStatus("ወደ ነጻው Firebase AI ተመልሷል")
                _toastEvents.tryEmit("የግል API Key ጸድቷል።")
            } else {
                _toastEvents.tryEmit("API Key ተቀምጧል፤ ግንኙነት በመሞከር ላይ...")
                testGeminiConnectionInternal(overrideKey = cleaned)
            }
        }
    }

    fun clearUserApiKey() {
        viewModelScope.launch {
            prefs.setUserApiKey("")
            prefs.setLastConnectionStatus("አልተሞከረም")
            _toastEvents.tryEmit("የግል API Key ተሰርዟል።")
        }
    }

    fun testGeminiConnection() {
        if (_isTestingConnection.value) return
        viewModelScope.launch {
            testGeminiConnectionInternal(overrideKey = null)
        }
    }

    private suspend fun testGeminiConnectionInternal(overrideKey: String?) {
        if (_isTestingConnection.value) return
        _isTestingConnection.value = true
        val model = selectedModel.value
        val activeKey = GeminiJudicialService.sanitizeApiKey(overrideKey ?: userApiKey.value)
        val result = geminiService.testConnection(model, activeKey)
        result.fold(
            onSuccess = { outcome ->
                val status = "ተገናኝቷል (${outcome.sourceLabel}) • ${outcome.latencyMs}ms"
                prefs.setLastConnectionStatus(status)
                _toastEvents.tryEmit("የGemini ግንኙነት በተሳካ ሁኔታ ተረጋግጧል (${outcome.sourceLabel}, ${outcome.latencyMs}ms)")
            },
            onFailure = { err ->
                val msg = err.message ?: "ግንኙነቱ አልተሳካም"
                prefs.setLastConnectionStatus("ስህተት፦ $msg")
                _toastEvents.tryEmit(msg)
            }
        )
        _isTestingConnection.value = false
    }

    fun syncPendingNow(silent: Boolean = false) {
        if (_isSyncingNow.value) return
        viewModelScope.launch {
            _isSyncingNow.value = true
            val res = repository.verifyAndSyncWithCloud(currentUserId)
            res.fold(
                onSuccess = { status ->
                    _lastSyncError.value = null
                    _cloudStatus.value = status
                    if (!silent) {
                        _toastEvents.tryEmit(
                            "Firebase Cloud ተረጋግጧል • ${status.cloudCasesCount} መዝገቦች እና ${status.cloudChatsCount} ውይይቶች ተመሳስለዋል (${status.latencyMs}ms)"
                        )
                    }
                },
                onFailure = { err ->
                    val errText = err.localizedMessage ?: err.message ?: "የFirebase Cloud ማመሳሰል አልተሳካም"
                    _lastSyncError.value = errText
                    _cloudStatus.update { it.copy(isConnected = false, errorMessage = errText) }
                    if (!silent) {
                        _toastEvents.tryEmit("Firebase Cloud ማመሳሰል አልተቻለም፦ $errText")
                    }
                }
            )
            _isSyncingNow.value = false
        }
    }

    // Workspace inputs
    fun updateCaseNumber(value: String) = _workspace.update { it.copy(caseNumber = value) }
    fun updateEthiopianDate(value: String) = _workspace.update { it.copy(ethiopianDate = value) }
    fun updateCaseType(type: CaseType) = _workspace.update { state ->
        val defaultJudges = if (type == CaseType.APPEAL_JUDGMENT && !state.judges.contains("አብራሂም")) {
            "ኑህ መሀመድ፣ አብራሂም ረሺድ፣ ቲማጅ አብዱልቃድር"
        } else if (type != CaseType.APPEAL_JUDGMENT && state.judges.contains("ቲማጅ")) {
            "ኑህ መሀመድ"
        } else {
            state.judges
        }
        state.copy(caseType = type, judges = defaultJudges)
    }

    fun updateJudges(value: String) = _workspace.update { it.copy(judges = value) }
    fun toggleCoJudge(name: String) {
        _workspace.update { state ->
            val currentList = state.judges.split("፣", ",").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
            if (currentList.contains(name)) {
                if (currentList.size > 1) currentList.remove(name)
            } else {
                currentList.add(name)
            }
            state.copy(judges = currentList.joinToString("፣ "))
        }
    }

    fun updatePlaintiffNotes(value: String) = _workspace.update { it.copy(plaintiffNotes = value) }
    fun updateDefendantNotes(value: String) = _workspace.update { it.copy(defendantNotes = value) }

    fun addPlaintiffPhotos(uris: List<Uri>) {
        _workspace.update {
            it.copy(
                plaintiffPhotoUris = (it.plaintiffPhotoUris + uris).distinct(),
                isArgumentsApproved = false
            )
        }
    }

    fun removePlaintiffPhoto(uri: Uri) {
        _workspace.update {
            it.copy(
                plaintiffPhotoUris = it.plaintiffPhotoUris - uri,
                isArgumentsApproved = false
            )
        }
    }

    fun addDefendantPhotos(uris: List<Uri>) {
        _workspace.update {
            it.copy(
                defendantPhotoUris = (it.defendantPhotoUris + uris).distinct(),
                isArgumentsApproved = false
            )
        }
    }

    fun removeDefendantPhoto(uri: Uri) {
        _workspace.update {
            it.copy(
                defendantPhotoUris = it.defendantPhotoUris - uri,
                isArgumentsApproved = false
            )
        }
    }

    fun updateSummarizedPlaintiff(value: String) {
        _workspace.update { it.copy(summarizedPlaintiffArgument = value, isArgumentsApproved = false) }
    }

    fun updateSummarizedDefendant(value: String) {
        _workspace.update { it.copy(summarizedDefendantArgument = value, isArgumentsApproved = false) }
    }

    fun updateSummarizedIssues(value: String) {
        _workspace.update { it.copy(summarizedIssues = value, isArgumentsApproved = false) }
    }

    fun startNewCaseWorkspace() {
        _workspace.value = WorkspaceState()
    }

    fun openArchivedCaseInWorkspace(item: JudicialCase) {
        val hasSavedArgs = item.plaintiffSummary.isNotBlank() || item.defendantSummary.isNotBlank()
        _workspace.update {
            it.copy(
                activeCaseId = item.id,
                caseNumber = item.caseNumber,
                ethiopianDate = item.ethiopianDate,
                caseType = item.caseType,
                judges = item.judges,
                plaintiffNotes = item.plaintiffSummary,
                defendantNotes = item.defendantSummary,
                summarizedPlaintiffArgument = item.plaintiffSummary,
                summarizedDefendantArgument = item.defendantSummary,
                summarizedIssues = "",
                hasArgumentSummary = hasSavedArgs,
                isArgumentsApproved = hasSavedArgs,
                isSummarizing = false,
                draftText = item.draftContent,
                qualityGrade = item.qualityGrade,
                generationStatus = GenerationStatus.Done,
                plaintiffPhotoUris = emptyList(),
                defendantPhotoUris = emptyList(),
                semanticMatchSummary = "ከማህደር የተከፈተ መዝገብ (${item.sourceKind.amharicBadge})"
            )
        }
        _activeMenu.value = MainMenu.WORKSPACE
    }

    fun addPlaintiffDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = buildDocAttachments(uris)
            if (added.isNotEmpty()) {
                _workspace.update { cur ->
                    val existingUris = cur.plaintiffDocs.map { it.uriString }.toSet()
                    val filtered = added.filter { it.uriString !in existingUris }
                    cur.copy(
                        plaintiffDocs = cur.plaintiffDocs + filtered,
                        isArgumentsApproved = false
                    )
                }
                _toastEvents.tryEmit("${added.size} የከሳሽ ሰነድ(ዶች) ተያይዘዋል።")
            }
        }
    }

    fun removePlaintiffDocument(docId: String) {
        _workspace.update {
            it.copy(
                plaintiffDocs = it.plaintiffDocs.filterNot { d -> d.id == docId },
                isArgumentsApproved = false
            )
        }
    }

    fun addDefendantDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = buildDocAttachments(uris)
            if (added.isNotEmpty()) {
                _workspace.update { cur ->
                    val existingUris = cur.defendantDocs.map { it.uriString }.toSet()
                    val filtered = added.filter { it.uriString !in existingUris }
                    cur.copy(
                        defendantDocs = cur.defendantDocs + filtered,
                        isArgumentsApproved = false
                    )
                }
                _toastEvents.tryEmit("${added.size} የተከሳሽ ሰነድ(ዶች) ተያይዘዋል።")
            }
        }
    }

    fun removeDefendantDocument(docId: String) {
        _workspace.update {
            it.copy(
                defendantDocs = it.defendantDocs.filterNot { d -> d.id == docId },
                isArgumentsApproved = false
            )
        }
    }

    private suspend fun buildDocAttachments(uris: List<Uri>): List<AttachedDocAttachment> {
        val result = mutableListOf<AttachedDocAttachment>()
        for (uri in uris) {
            val fileName = MediaAndDocumentUtils.getDisplayFileName(appContext, uri)
            val mime = appContext.contentResolver.getType(uri).orEmpty()
            val lower = fileName.lowercase()
            when {
                lower.endsWith(".pdf") || mime == "application/pdf" -> {
                    result.add(
                        AttachedDocAttachment(
                            id = UUID.randomUUID().toString(),
                            uriString = uri.toString(),
                            fileName = fileName,
                            mimeType = "application/pdf",
                            isNativePdf = true
                        )
                    )
                }
                else -> {
                    when (val extracted = MediaAndDocumentUtils.extractDocumentContent(appContext, uri)) {
                        is ExtractedFileResult.TextExtracted -> {
                            result.add(
                                AttachedDocAttachment(
                                    id = UUID.randomUUID().toString(),
                                    uriString = uri.toString(),
                                    fileName = extracted.fileName,
                                    mimeType = mime.ifBlank { "text/plain" },
                                    extractedText = extracted.text,
                                    isNativePdf = false
                                )
                            )
                        }
                        is ExtractedFileResult.Unsupported -> {
                            _toastEvents.tryEmit("${extracted.fileName}: ${extracted.reason}")
                        }
                        is ExtractedFileResult.PdfBitmapsForOcr -> {
                            extracted.bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                            result.add(
                                AttachedDocAttachment(
                                    id = UUID.randomUUID().toString(),
                                    uriString = uri.toString(),
                                    fileName = fileName,
                                    mimeType = "application/pdf",
                                    isNativePdf = true
                                )
                            )
                        }
                    }
                }
            }
        }
        return result
    }

    fun analyzeAttachedDocument(doc: AttachedDocAttachment, isPlaintiff: Boolean) {
        if (_workspace.value.analyzingDocId != null) return
        viewModelScope.launch {
            _workspace.update { it.copy(analyzingDocId = doc.id) }
            try {
                val rawPair = if (doc.isNativePdf) {
                    MediaAndDocumentUtils.readUriBytesForMultimodal(
                        appContext,
                        doc.uriString.toUri(),
                        "application/pdf"
                    )
                } else null

                if (doc.isNativePdf && rawPair == null && doc.extractedText.isNullOrBlank()) {
                    _toastEvents.tryEmit("PDF ፋይሉ ከ18MB በላይ ስለሆነ ወይም ማንበብ ስላልተቻለ መጠኑን ይቀንሱ።")
                    return@launch
                }

                val res = geminiService.analyzeDocument(
                    option = selectedModel.value,
                    userApiKey = userApiKey.value.trim(),
                    fileName = doc.fileName,
                    extractedText = doc.extractedText,
                    rawBytes = rawPair?.first,
                    mimeType = rawPair?.second ?: doc.mimeType
                )
                res.fold(
                    onSuccess = { analysis ->
                        _workspace.update { cur ->
                            val header = "[የሰነድ ትንተና፦ ${doc.fileName}]\n$analysis"
                            if (isPlaintiff) {
                                val merged = listOf(cur.plaintiffNotes.trim(), header)
                                    .filter { it.isNotBlank() }
                                    .joinToString("\n\n")
                                cur.copy(plaintiffNotes = merged, isArgumentsApproved = false)
                            } else {
                                val merged = listOf(cur.defendantNotes.trim(), header)
                                    .filter { it.isNotBlank() }
                                    .joinToString("\n\n")
                                cur.copy(defendantNotes = merged, isArgumentsApproved = false)
                            }
                        }
                        _toastEvents.tryEmit("የ«${doc.fileName}» ሰነድ ትንተና ወደ ማስታወሻው ገብቷል።")
                    },
                    onFailure = { err ->
                        _toastEvents.tryEmit(err.message ?: "ሰነዱን መተንተን አልተቻለም።")
                    }
                )
            } finally {
                _workspace.update { it.copy(analyzingDocId = null) }
            }
        }
    }

    fun toggleAudioRecording(target: AudioTarget) {
        val currentTarget = _workspace.value.activeRecordingTarget
        if (currentTarget != null) {
            val recordedFile = audioHelper.stopRecording()
            _workspace.update { it.copy(activeRecordingTarget = null) }
            if (currentTarget == target && recordedFile != null) {
                transcribeAudioBytesInternal(
                    bytes = recordedFile.readBytes(),
                    mimeType = "audio/mp4",
                    target = target,
                    cleanupFile = recordedFile
                )
            } else {
                recordedFile?.delete()
            }
            return
        }

        val started = audioHelper.startRecording(appContext)
        started.fold(
            onSuccess = {
                _workspace.update { it.copy(activeRecordingTarget = target) }
                _toastEvents.tryEmit("የድምፅ ቀረጻ ተጀምሯል — ሲጨርሱ «አቁምና ጻፍ» ይጫኑ።")
            },
            onFailure = {
                _toastEvents.tryEmit("ማይክሮፎን መክፈት አልተቻለም። እባክዎ የድምፅ ፈቃድ ይስጡ።")
            }
        )
    }

    fun transcribeSelectedAudioUri(uri: Uri, target: AudioTarget) {
        if (_workspace.value.transcribingTarget != null) return
        viewModelScope.launch {
            _workspace.update { it.copy(transcribingTarget = target) }
            val payload = MediaAndDocumentUtils.readUriBytesForMultimodal(
                context = appContext,
                uri = uri,
                fallbackMimeType = "audio/mpeg"
            )
            if (payload == null) {
                _workspace.update { it.copy(transcribingTarget = null) }
                _toastEvents.tryEmit("የድምፅ ፋይሉን ማንበብ አልተቻለም (ወይም ከ18MB በላይ ነው)።")
                return@launch
            }
            transcribeAudioBytesInternal(
                bytes = payload.first,
                mimeType = payload.second,
                target = target,
                cleanupFile = null
            )
        }
    }

    private fun transcribeAudioBytesInternal(
        bytes: ByteArray,
        mimeType: String,
        target: AudioTarget,
        cleanupFile: java.io.File?
    ) {
        viewModelScope.launch {
            _workspace.update { it.copy(transcribingTarget = target) }
            val label = when (target) {
                AudioTarget.PLAINTIFF -> "የከሳሽ ክስ ድምፅ"
                AudioTarget.DEFENDANT -> "የተከሳሽ መልስ ድምፅ"
                AudioTarget.COMPANION -> "የዳኛ ኑህ የድምፅ መልዕክት"
            }
            try {
                val res = geminiService.transcribeAudio(
                    option = selectedModel.value,
                    userApiKey = userApiKey.value.trim(),
                    audioBytes = bytes,
                    mimeType = mimeType,
                    contextLabel = label
                )
                res.fold(
                    onSuccess = { transcript ->
                        _workspace.update { cur ->
                            when (target) {
                                AudioTarget.PLAINTIFF -> cur.copy(
                                    plaintiffNotes = listOf(cur.plaintiffNotes.trim(), "[የድምፅ ጽሑፍ]\n$transcript")
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n\n"),
                                    isArgumentsApproved = false
                                )
                                AudioTarget.DEFENDANT -> cur.copy(
                                    defendantNotes = listOf(cur.defendantNotes.trim(), "[የድምፅ ጽሑፍ]\n$transcript")
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n\n"),
                                    isArgumentsApproved = false
                                )
                                AudioTarget.COMPANION -> cur.copy(
                                    companionInput = listOf(cur.companionInput.trim(), transcript)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" ")
                                )
                            }
                        }
                        _toastEvents.tryEmit("ድምፁ በተሳካ ሁኔታ ወደ ጽሑፍ ተቀይሯል።")
                    },
                    onFailure = { err ->
                        _toastEvents.tryEmit(err.message ?: "ድምፁን ወደ ጽሑፍ መቀየር አልተቻለም።")
                    }
                )
            } finally {
                cleanupFile?.delete()
                _workspace.update { it.copy(transcribingTarget = null) }
            }
        }
    }

    fun summarizePleadings() {
        val state = _workspace.value
        if (state.isSummarizing) return
        if (state.plaintiffPhotoUris.isEmpty() &&
            state.defendantPhotoUris.isEmpty() &&
            state.plaintiffDocs.isEmpty() &&
            state.defendantDocs.isEmpty() &&
            state.plaintiffNotes.isBlank() &&
            state.defendantNotes.isBlank()
        ) {
            _workspace.update {
                it.copy(generationStatus = GenerationStatus.Error("እባክዎ መጀመሪያ የከሳሽ ክስ እና የተከሳሽ መልስ ፎቶዎችን፣ ሰነዶችን ወይም ጽሑፍ ያስገቡ።"))
            }
            return
        }

        viewModelScope.launch {
            _workspace.update {
                it.copy(
                    isSummarizing = true,
                    isArgumentsApproved = false,
                    generationStatus = GenerationStatus.Preparing("የክስ እና የመልስ ፎቶዎችንና ሰነዶችን በማመቻቸት መከራከሪያዎችን እያጠቃለለ ነው...")
                )
            }

            val plaintiffBitmaps = state.plaintiffPhotoUris.mapNotNull {
                MediaAndDocumentUtils.compressUriToOptimizedBitmap(appContext, it)
            }
            val defendantBitmaps = state.defendantPhotoUris.mapNotNull {
                MediaAndDocumentUtils.compressUriToOptimizedBitmap(appContext, it)
            }
            val plaintiffDocTexts = state.plaintiffDocs.mapNotNull { doc ->
                doc.extractedText?.let { "[${doc.fileName}]\n$it" }
            }
            val defendantDocTexts = state.defendantDocs.mapNotNull { doc ->
                doc.extractedText?.let { "[${doc.fileName}]\n$it" }
            }
            val plaintiffRawDocs = state.plaintiffDocs.filter { it.isNativePdf }.mapNotNull { doc ->
                MediaAndDocumentUtils.readUriBytesForMultimodal(appContext, doc.uriString.toUri(), doc.mimeType)
            }
            val defendantRawDocs = state.defendantDocs.filter { it.isNativePdf }.mapNotNull { doc ->
                MediaAndDocumentUtils.readUriBytesForMultimodal(appContext, doc.uriString.toUri(), doc.mimeType)
            }

            try {
                val res = geminiService.summarizePleadings(
                    option = selectedModel.value,
                    userApiKey = userApiKey.value.trim(),
                    caseNumber = state.caseNumber.trim(),
                    ethiopianDate = state.ethiopianDate.trim(),
                    caseType = state.caseType,
                    judges = state.judges.trim().ifBlank { "ኑህ መሀመድ" },
                    plaintiffNotes = state.plaintiffNotes.trim(),
                    defendantNotes = state.defendantNotes.trim(),
                    plaintiffBitmaps = plaintiffBitmaps,
                    defendantBitmaps = defendantBitmaps,
                    plaintiffDocTexts = plaintiffDocTexts,
                    defendantDocTexts = defendantDocTexts,
                    plaintiffRawDocs = plaintiffRawDocs,
                    defendantRawDocs = defendantRawDocs
                )
                res.fold(
                    onSuccess = { summary ->
                        _workspace.update { cur ->
                            cur.copy(
                                caseNumber = cur.caseNumber.ifBlank { summary.detectedCaseNumber },
                                summarizedPlaintiffArgument = summary.plaintiffSummary,
                                summarizedDefendantArgument = summary.defendantSummary,
                                summarizedIssues = summary.proposedIssues,
                                hasArgumentSummary = true,
                                isArgumentsApproved = false,
                                isSummarizing = false,
                                generationStatus = GenerationStatus.Idle
                            )
                        }
                        _toastEvents.tryEmit("የግራ ቀኙ መከራከሪያ ተጠቃሏል። እባክዎ ገምግመው ያጽድቁ።")
                        JudicialNotificationHelper.notifyTaskResult(
                            context = appContext,
                            notificationId = 1005,
                            title = "የግራ ቀኙ መከራከሪያ ተጠቃሏል",
                            message = "ማጠቃለያውን ገምግመው ሲያጸድቁ ውሳኔ/ብይን ማዘጋጀቱን ይጀምራል።"
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: geminiService.toAmharicError(err, hasUserKey = userApiKey.value.isNotBlank())
                        prefs.setLastConnectionStatus("ስህተት፦ ${msg.take(120)}")
                        _workspace.update {
                            it.copy(
                                isSummarizing = false,
                                generationStatus = GenerationStatus.Error(msg)
                            )
                        }
                        JudicialNotificationHelper.notifyTaskResult(
                            context = appContext,
                            notificationId = 1002,
                            title = "መከራከሪያዎችን ማጠቃለል አልተሳካም",
                            message = msg
                        )
                    }
                )
            } finally {
                plaintiffBitmaps.forEach { if (!it.isRecycled) it.recycle() }
                defendantBitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun approveAndGenerateDraft() {
        val state = _workspace.value
        if (state.isSummarizing) return
        if (!state.hasArgumentSummary) {
            _workspace.update {
                it.copy(generationStatus = GenerationStatus.Error("ውሳኔ ከመጀመሩ በፊት መጀመሪያ «መከራከሪያዎችን አጠቃልል» የሚለውን ይጫኑ እና ማጠቃለያውን ያጽድቁ።"))
            }
            return
        }
        if (state.caseNumber.isBlank()) {
            _workspace.update {
                it.copy(generationStatus = GenerationStatus.Error("እባክዎ መጀመሪያ የመዝገብ ቁጥር ያስገቡ።"))
            }
            return
        }
        val approvedPlaintiff = state.summarizedPlaintiffArgument.trim()
        val approvedDefendant = state.summarizedDefendantArgument.trim()
        val approvedIssues = state.summarizedIssues.trim()
        if (approvedPlaintiff.isBlank() && approvedDefendant.isBlank()) {
            _workspace.update {
                it.copy(generationStatus = GenerationStatus.Error("የጸደቀ የከሳሽ ወይም የተከሳሽ መከራከሪያ ጽሑፍ ባዶ ነው።"))
            }
            return
        }

        viewModelScope.launch {
            _workspace.update {
                it.copy(
                    isArgumentsApproved = true,
                    generationStatus = GenerationStatus.Preparing("በጸደቁት መከራከሪያዎችና ከማህደር በተገኘ የዳኛ ኑህ ስልት ረቂቅ እየተዘጋጀ ነው..."),
                    draftText = ""
                )
            }

            // 1. Pre-processing Semantic Search on stored historical cases using approved summary
            val storedCases = repository.getAllCasesSnapshot(currentUserId)
            val semanticContext = StyleLearningEngine.buildSemanticStyleContext(
                allCases = storedCases,
                targetCaseType = state.caseType,
                currentCaseNumber = state.caseNumber,
                currentJudges = state.judges,
                currentQueryText = "$approvedPlaintiff $approvedDefendant $approvedIssues"
            )
            val matchInfo = if (semanticContext.matchedPrecedents.isNotEmpty()) {
                val nums = semanticContext.matchedPrecedents.joinToString("፣ ") { "መ/ቁ ${it.sourceCase.caseNumber}" }
                "ከ ${semanticContext.totalLearnedCount} የተማሩ መዝገቦች ውስጥ ተመሳሳይ ስልት ($nums) ተመርጧል።"
            } else {
                "በመደበኛው የዳኛ ኑህ ${state.caseType.amharicLabel} አብነት እየተዘጋጀ ነው።"
            }
            _workspace.update { it.copy(semanticMatchSummary = matchInfo) }

            try {
                val activeKey = userApiKey.value.trim()
                var finalDraft = ""
                geminiService.generateDraftStream(
                    option = selectedModel.value,
                    userApiKey = activeKey,
                    caseNumber = state.caseNumber.trim(),
                    ethiopianDate = state.ethiopianDate.trim(),
                    caseType = state.caseType,
                    judges = state.judges.trim().ifBlank { "ኑህ መሀመድ" },
                    approvedPlaintiffSummary = approvedPlaintiff,
                    approvedDefendantSummary = approvedDefendant,
                    approvedIssues = approvedIssues,
                    plaintiffBitmaps = emptyList(),
                    defendantBitmaps = emptyList(),
                    semanticContext = semanticContext
                ).collect { streamed ->
                    finalDraft = streamed
                    _workspace.update {
                        it.copy(
                            draftText = streamed,
                            generationStatus = GenerationStatus.Streaming
                        )
                    }
                }

                // 2. Offline-first save to Room + Firestore sync (storing approved summaries too)
                val caseId = state.activeCaseId ?: UUID.randomUUID().toString()
                val newCase = JudicialCase(
                    id = caseId,
                    userId = currentUserId,
                    caseNumber = state.caseNumber.trim(),
                    ethiopianDate = state.ethiopianDate.trim(),
                    caseType = state.caseType,
                    judges = state.judges.trim().ifBlank { "ኑህ መሀመድ" },
                    plaintiffSummary = approvedPlaintiff,
                    defendantSummary = approvedDefendant,
                    draftContent = finalDraft,
                    qualityGrade = QualityGrade.UNGRADED,
                    sourceKind = SourceKind.AI_DRAFTED,
                    keywords = StyleLearningEngine.extractLegalKeywords(finalDraft),
                    syncStatus = SyncStatus.PENDING_SYNC
                )
                val savedRes = repository.saveCaseOfflineFirst(newCase)
                val savedId = savedRes.getOrNull()?.id ?: caseId

                _workspace.update {
                    it.copy(
                        activeCaseId = savedId,
                        qualityGrade = QualityGrade.UNGRADED,
                        generationStatus = GenerationStatus.Done
                    )
                }
                _toastEvents.tryEmit("ረቂቁ ተዘጋጅቶ በማህደር ተቀምጧል።")
                JudicialNotificationHelper.notifyTaskResult(
                    context = appContext,
                    notificationId = 1001,
                    title = "ረቂቅ ውሳኔ ተዘጋጅቷል",
                    message = "የመ/ቁ ${state.caseNumber.trim()} (${state.caseType.amharicLabel}) ተጠናቆ በማህደር ተቀምጧል።"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("JudicialVM", "Draft generation failed", e)
                val errMsg = geminiService.toAmharicError(e, hasUserKey = userApiKey.value.isNotBlank())
                prefs.setLastConnectionStatus("ስህተት፦ ${errMsg.take(120)}")
                _workspace.update {
                    it.copy(generationStatus = GenerationStatus.Error(errMsg))
                }
                JudicialNotificationHelper.notifyTaskResult(
                    context = appContext,
                    notificationId = 1002,
                    title = "የAI ረቂቅ ዝግጅት አልተሳካም",
                    message = errMsg
                )
            }
        }
    }

    fun updateDraftTextManually(updated: String) {
        _workspace.update { it.copy(draftText = updated) }
    }

    fun saveCurrentDraftEdits() {
        val state = _workspace.value
        if (state.draftText.isBlank() || state.caseNumber.isBlank()) return
        viewModelScope.launch {
            val caseId = state.activeCaseId ?: UUID.randomUUID().toString()
            val item = JudicialCase(
                id = caseId,
                userId = currentUserId,
                caseNumber = state.caseNumber.trim(),
                ethiopianDate = state.ethiopianDate.trim(),
                caseType = state.caseType,
                judges = state.judges.trim().ifBlank { "ኑህ መሀመድ" },
                plaintiffSummary = state.plaintiffNotes.trim(),
                defendantSummary = state.defendantNotes.trim(),
                draftContent = state.draftText,
                qualityGrade = state.qualityGrade,
                sourceKind = SourceKind.AI_DRAFTED,
                keywords = StyleLearningEngine.extractLegalKeywords(state.draftText)
            )
            repository.saveCaseOfflineFirst(item)
            _workspace.update { it.copy(activeCaseId = caseId) }
            _toastEvents.tryEmit("ማስተካከያው ተቀምጧል።")
        }
    }

    fun gradeActiveDraft(grade: QualityGrade) {
        val state = _workspace.value
        _workspace.update { it.copy(qualityGrade = grade) }
        val caseId = state.activeCaseId ?: return
        viewModelScope.launch {
            repository.updateCaseGradeOfflineFirst(currentUserId, caseId, grade)
            _toastEvents.tryEmit("የስራ ጥራት ደረጃ (${grade.amharicLabel}) ተመዝግቧል።")
        }
    }

    fun updateRefinementInput(text: String) {
        _workspace.update { it.copy(refinementInput = text) }
    }

    fun submitRefinementInstruction() {
        val state = _workspace.value
        val instruction = state.refinementInput.trim()
        if (instruction.isBlank() || state.draftText.isBlank() || state.isRefining) return

        viewModelScope.launch {
            val caseId = state.activeCaseId ?: UUID.randomUUID().toString()
            if (state.activeCaseId == null) {
                repository.saveCaseOfflineFirst(
                    JudicialCase(
                        id = caseId,
                        userId = currentUserId,
                        caseNumber = state.caseNumber.ifBlank { "ረቂቅ" },
                        ethiopianDate = state.ethiopianDate,
                        caseType = state.caseType,
                        judges = state.judges,
                        plaintiffSummary = state.plaintiffNotes,
                        defendantSummary = state.defendantNotes,
                        draftContent = state.draftText,
                        qualityGrade = state.qualityGrade,
                        sourceKind = SourceKind.AI_DRAFTED,
                        keywords = StyleLearningEngine.extractLegalKeywords(state.draftText)
                    )
                )
            }

            _workspace.update {
                it.copy(
                    activeCaseId = caseId,
                    refinementInput = "",
                    isRefining = true
                )
            }
            repository.addRefinementMessageOfflineFirst(currentUserId, caseId, ChatRole.USER, instruction)

            val storedCases = repository.getAllCasesSnapshot(currentUserId)
            val styleCtx = StyleLearningEngine.buildSemanticStyleContext(
                allCases = storedCases,
                targetCaseType = state.caseType,
                currentCaseNumber = state.caseNumber,
                currentJudges = state.judges,
                currentQueryText = instruction
            )

            try {
                var updatedDraft = state.draftText
                geminiService.refineDraftStream(
                    option = selectedModel.value,
                    userApiKey = userApiKey.value.trim(),
                    caseType = state.caseType,
                    currentDraft = state.draftText,
                    instruction = instruction,
                    styleContext = styleCtx
                ).collect { streamed ->
                    updatedDraft = streamed
                    _workspace.update { it.copy(draftText = streamed) }
                }

                repository.saveCaseOfflineFirst(
                    JudicialCase(
                        id = caseId,
                        userId = currentUserId,
                        caseNumber = state.caseNumber.ifBlank { "ረቂቅ" },
                        ethiopianDate = state.ethiopianDate,
                        caseType = state.caseType,
                        judges = state.judges,
                        plaintiffSummary = state.plaintiffNotes,
                        defendantSummary = state.defendantNotes,
                        draftContent = updatedDraft,
                        qualityGrade = state.qualityGrade,
                        sourceKind = SourceKind.AI_DRAFTED,
                        keywords = StyleLearningEngine.extractLegalKeywords(updatedDraft)
                    )
                )
                repository.addRefinementMessageOfflineFirst(
                    currentUserId,
                    caseId,
                    ChatRole.MODEL,
                    "ረቂቁ በትዕዛዝዎ መሰረት ሙሉ በሙሉ ተሻሽሏል።"
                )
                JudicialNotificationHelper.notifyTaskResult(
                    context = appContext,
                    notificationId = 1003,
                    title = "ረቂቅ በውይይት ተሻሽሏል",
                    message = "የመ/ቁ ${state.caseNumber.ifBlank { "ረቂቅ" }} በትዕዛዝዎ መሰረት ተሻሽሏል።"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errMsg = geminiService.toAmharicError(e, hasUserKey = userApiKey.value.isNotBlank())
                repository.addRefinementMessageOfflineFirst(currentUserId, caseId, ChatRole.MODEL, errMsg)
                _toastEvents.tryEmit(errMsg)
            } finally {
                _workspace.update { it.copy(isRefining = false) }
            }
        }
    }

    // Companion Legal Chat (ወዳጄ እና ረዳት ዳኛዬ Gemini) + Google Search Grounding + Live Voice
    fun toggleCompanionSheet(show: Boolean) {
        _workspace.update { it.copy(showCompanionSheet = show) }
    }

    fun updateCompanionInput(text: String) {
        _workspace.update { it.copy(companionInput = text) }
    }

    fun toggleCompanionGoogleSearch(enabled: Boolean) {
        _workspace.update { it.copy(companionGoogleSearchEnabled = enabled) }
    }

    fun setLiveVoiceMode(mode: LiveVoiceMode) {
        liveVoiceManager.setMode(mode)
    }

    fun setLiveTranslationPair(pair: TranslationPair) {
        liveVoiceManager.setTranslationPair(pair)
    }

    fun toggleLiveVoiceSession() {
        val current = liveVoiceManager.state.value
        if (current.isActive || current.isConnecting) {
            liveVoiceManager.stopSession(viewModelScope)
            return
        }
        val st = _workspace.value
        val ctx = buildString {
            if (st.caseNumber.isNotBlank()) append("የመ/ቁ ${st.caseNumber} ")
            append("(${st.caseType.amharicLabel})፣ ዳኞች፦ ${st.judges}")
            if (st.summarizedPlaintiffArgument.isNotBlank()) {
                append("። ከሳሽ፦ ${st.summarizedPlaintiffArgument.take(300)}")
            }
            if (st.summarizedDefendantArgument.isNotBlank()) {
                append("። ተከሳሽ፦ ${st.summarizedDefendantArgument.take(300)}")
            }
        }
        liveVoiceManager.startSession(viewModelScope, ctx)
    }

    fun clearLiveTranscripts() {
        liveVoiceManager.clearTranscripts()
    }

    fun sendCompanionMessage() {
        val state = _workspace.value
        val msg = state.companionInput.trim()
        if (msg.isBlank() || state.isCompanionResponding) return

        viewModelScope.launch {
            _workspace.update {
                it.copy(
                    companionInput = "",
                    isCompanionResponding = true,
                    companionStreamingText = "",
                    companionStreamingSources = emptyList()
                )
            }
            val refId = state.activeCaseId
            repository.addCompanionMessageOfflineFirst(currentUserId, ChatRole.USER, msg, refId)

            val storedCases = repository.getAllCasesSnapshot(currentUserId)
            val activeCase = storedCases.firstOrNull { it.id == refId }
            val history = companionChats.value

            try {
                var fullReply = ""
                var latestSources = emptyList<GroundingSource>()
                val sanitizedKey = GeminiJudicialService.sanitizeApiKey(userApiKey.value)
                geminiService.companionChatStream(
                    option = selectedModel.value,
                    userApiKey = sanitizedKey,
                    userMessage = msg,
                    recentHistory = history,
                    archivedCases = storedCases,
                    activeCase = activeCase,
                    enableGoogleSearch = state.companionGoogleSearchEnabled
                ).collect { chunk ->
                    fullReply = chunk.text
                    latestSources = chunk.sources
                    _workspace.update {
                        it.copy(
                            companionStreamingText = chunk.text,
                            companionStreamingSources = chunk.sources
                        )
                    }
                }
                if (latestSources.isNotEmpty() && fullReply.isNotBlank()) {
                    _workspace.update { cur ->
                        cur.copy(
                            companionMessageSources = cur.companionMessageSources + (fullReply.trim() to latestSources)
                        )
                    }
                }
                repository.addCompanionMessageOfflineFirst(currentUserId, ChatRole.MODEL, fullReply, refId)
                val sourceLabel = if (sanitizedKey.isNotEmpty()) {
                    "Personal API Key"
                } else {
                    "Firebase AI • ${selectedModel.value.firebaseAiModelId}"
                }
                prefs.setLastConnectionStatus("ተገናኝቷል ($sourceLabel)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errMsg = geminiService.toAmharicError(e, hasUserKey = userApiKey.value.isNotBlank())
                prefs.setLastConnectionStatus("ስህተት፦ ${errMsg.take(120)}")
                repository.addCompanionMessageOfflineFirst(currentUserId, ChatRole.MODEL, errMsg, refId)
                _toastEvents.tryEmit(errMsg)
            } finally {
                _workspace.update {
                    it.copy(
                        isCompanionResponding = false,
                        companionStreamingText = "",
                        companionStreamingSources = emptyList()
                    )
                }
            }
        }
    }

    fun clearCompanionChat() {
        viewModelScope.launch {
            repository.clearCompanionHistory(currentUserId)
            _workspace.update { it.copy(companionMessageSources = emptyMap()) }
            _toastEvents.tryEmit("የውይይት ታሪክ ጸድቷል።")
        }
    }

    // Archives actions
    fun updateArchiveSearch(query: String) = _archives.update { it.copy(searchQuery = query) }
    fun updateArchiveFilterType(type: CaseType?) = _archives.update { it.copy(filterCaseType = type) }
    fun updateDefaultImportType(type: CaseType) = _archives.update { it.copy(defaultImportType = type) }

    fun importPastDecisionFiles(uris: List<Uri>, taggedCaseType: CaseType) {
        if (uris.isEmpty() || _archives.value.isImporting) return
        viewModelScope.launch {
            _archives.update { it.copy(isImporting = true, importStatus = "ሰነዶችን በማንበብ ላይ...") }
            var importedCount = 0
            var failedCount = 0
            var lastFailureReason: String? = null

            for ((idx, uri) in uris.withIndex()) {
                _archives.update {
                    it.copy(importStatus = "ፋይል ${idx + 1}/${uris.size} በመጫን ላይ...")
                }
                val extracted = MediaAndDocumentUtils.extractDocumentContent(appContext, uri)
                val finalText: String?
                val fileName: String

                when (extracted) {
                    is ExtractedFileResult.TextExtracted -> {
                        fileName = extracted.fileName
                        finalText = extracted.text
                    }
                    is ExtractedFileResult.PdfBitmapsForOcr -> {
                        fileName = extracted.fileName
                        _archives.update {
                            it.copy(importStatus = "Gemini Vision '$fileName' PDF እያነበበ ነው...")
                        }
                        val ocrRes = geminiService.extractTextFromPdfBitmaps(
                            selectedModel.value,
                            userApiKey.value.trim(),
                            extracted.bitmaps,
                            fileName
                        )
                        extracted.bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                        if (ocrRes.isFailure) {
                            lastFailureReason = ocrRes.exceptionOrNull()?.message
                        }
                        finalText = ocrRes.getOrNull()
                    }
                    is ExtractedFileResult.Unsupported -> {
                        fileName = extracted.fileName
                        finalText = null
                        lastFailureReason = extracted.reason
                        _toastEvents.tryEmit("${extracted.fileName}: ${extracted.reason}")
                    }
                }

                if (!finalText.isNullOrBlank()) {
                    val inferredNumber = Regex("""\d{3,6}""").find(fileName)?.value
                        ?: Regex("""የመ/ቁ[:፦፣\s-]*([^\s\n]+)""").find(finalText)?.groupValues?.getOrNull(1)
                        ?: "ናሙና-${System.currentTimeMillis() % 10000}"

                    val styleRefCase = JudicialCase(
                        id = UUID.randomUUID().toString(),
                        userId = currentUserId,
                        caseNumber = inferredNumber,
                        ethiopianDate = "የቀድሞ መዝገብ",
                        caseType = taggedCaseType,
                        judges = "ኑህ መሀመድ",
                        plaintiffSummary = "",
                        defendantSummary = "",
                        draftContent = finalText.take(110000),
                        qualityGrade = QualityGrade.EXCELLENT,
                        sourceKind = SourceKind.IMPORTED_STYLE_REF,
                        fileName = fileName,
                        keywords = StyleLearningEngine.extractLegalKeywords(finalText)
                    )
                    repository.saveCaseOfflineFirst(styleRefCase)
                    importedCount++
                } else {
                    failedCount++
                }
            }

            val summaryMsg = buildString {
                append("$importedCount የአጻጻፍ ስልት ናሙና(ዎች) ተጭነዋል።")
                if (failedCount > 0) {
                    append(" ($failedCount አልተሳካም")
                    if (!lastFailureReason.isNullOrBlank()) append("፦ $lastFailureReason")
                    append(")")
                }
            }
            _archives.update {
                it.copy(
                    isImporting = false,
                    importStatus = summaryMsg
                )
            }
            _toastEvents.tryEmit(summaryMsg)
            JudicialNotificationHelper.notifyTaskResult(
                context = appContext,
                notificationId = 1004,
                title = "የማህደር ጭነት ተጠናቋል",
                message = summaryMsg
            )
        }
    }

    fun pastePastJudgment(caseNumber: String, ethiopianDate: String, caseType: CaseType, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val item = JudicialCase(
                id = UUID.randomUUID().toString(),
                userId = currentUserId,
                caseNumber = caseNumber.trim().ifBlank { "ናሙና-${System.currentTimeMillis() % 10000}" },
                ethiopianDate = ethiopianDate.trim().ifBlank { "የቀድሞ መዝገብ" },
                caseType = caseType,
                judges = "ኑህ መሀመድ",
                plaintiffSummary = "",
                defendantSummary = "",
                draftContent = text.trim().take(110000),
                qualityGrade = QualityGrade.EXCELLENT,
                sourceKind = SourceKind.IMPORTED_STYLE_REF,
                fileName = "በጽሁፍ የገባ ናሙና",
                keywords = StyleLearningEngine.extractLegalKeywords(text)
            )
            repository.saveCaseOfflineFirst(item)
            _toastEvents.tryEmit("የቀድሞ ውሳኔው እንደ የአጻጻፍ ስልት ናሙና ተቀምጧል።")
        }
    }

    fun updateArchivedCaseGrade(caseId: String, grade: QualityGrade) {
        viewModelScope.launch {
            repository.updateCaseGradeOfflineFirst(currentUserId, caseId, grade)
            _toastEvents.tryEmit("ደረጃው ወደ '${grade.amharicLabel}' ተሻሽሏል።")
        }
    }

    fun deleteArchivedCase(caseId: String) {
        viewModelScope.launch {
            repository.deleteCaseOfflineFirst(currentUserId, caseId)
            if (_workspace.value.activeCaseId == caseId) {
                _workspace.update { it.copy(activeCaseId = null) }
            }
            _toastEvents.tryEmit("መዝገቡ ተሰርዟል።")
        }
    }

    fun exportLockedPdf(item: JudicialCase, shareOnly: Boolean = false) {
        viewModelScope.launch {
            _archives.update { it.copy(exportingCaseId = item.id) }
            val result = MediaAndDocumentUtils.exportLockedJudgmentPdf(appContext, item)
            _archives.update { it.copy(exportingCaseId = null) }
            result.fold(
                onSuccess = { uri ->
                    val opened = MediaAndDocumentUtils.openOrSharePdf(appContext, uri, shareOnly)
                    if (!opened) {
                        _toastEvents.tryEmit("PDF ተዘጋጅቷል፤ ነገር ግን በመሳሪያው ላይ PDF መክፈቻ መተግበሪያ አልተገኘም።")
                    }
                },
                onFailure = { err ->
                    _toastEvents.tryEmit("PDF ማዘጋጀት አልተቻለም፦ ${err.localizedMessage ?: ""}")
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioHelper.cancelRecording()
        liveVoiceManager.stopBlockingOnClear()
    }
}
