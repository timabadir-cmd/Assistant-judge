package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.LiveVoiceMode
import com.example.ai.LiveVoiceState
import com.example.ai.TranslationPair
import com.example.model.AttachedDocAttachment
import com.example.model.CaseType
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.QualityGrade
import com.example.ui.AudioTarget
import com.example.ui.GenerationStatus
import com.example.ui.WorkspaceState
import com.example.ui.components.CompanionChatSection
import com.example.ui.components.EvidenceSectionCard
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.CrimsonCoralContainer
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealContainer
import com.example.ui.theme.EthiopicSerifFontFamily
import com.example.ui.theme.ImperialGold
import com.example.ui.theme.ImperialGoldSoft
import com.example.ui.theme.IvoryParchment
import com.example.ui.theme.JudicialBorder
import com.example.ui.theme.JudicialNavyCard
import com.example.ui.theme.JudicialNavyDeep
import com.example.ui.theme.JudicialNavyElevated
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianMidnight
import com.example.ui.theme.RoyalSapphire
import com.example.ui.theme.RoyalSapphireContainer
import com.example.ui.theme.VioletIndigo
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer

private enum class PendingMicAction {
    RECORD_PLAINTIFF,
    RECORD_DEFENDANT,
    RECORD_COMPANION,
    LIVE_VOICE
}

private val SUPPORTED_DOC_MIME_TYPES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "text/plain"
)

@Composable
fun WorkspaceScreen(
    state: WorkspaceState,
    refinements: List<ChatMessageItem>,
    companionChats: List<ChatMessageItem>,
    archivedCount: Int,
    liveVoiceState: LiveVoiceState,
    onCaseNumberChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onCaseTypeChange: (CaseType) -> Unit,
    onJudgesChange: (String) -> Unit,
    onToggleCoJudge: (String) -> Unit,
    onPlaintiffNotesChange: (String) -> Unit,
    onDefendantNotesChange: (String) -> Unit,
    onAddPlaintiffPhotos: (List<Uri>) -> Unit,
    onRemovePlaintiffPhoto: (Uri) -> Unit,
    onAddDefendantPhotos: (List<Uri>) -> Unit,
    onRemoveDefendantPhoto: (Uri) -> Unit,
    onAddPlaintiffDocs: (List<Uri>) -> Unit,
    onRemovePlaintiffDoc: (String) -> Unit,
    onAddDefendantDocs: (List<Uri>) -> Unit,
    onRemoveDefendantDoc: (String) -> Unit,
    onAnalyzeDoc: (AttachedDocAttachment, Boolean) -> Unit,
    onToggleRecordAudio: (AudioTarget) -> Unit,
    onTranscribeAudioUri: (Uri, AudioTarget) -> Unit,
    onSummarizeArguments: () -> Unit,
    onSummarizedPlaintiffChange: (String) -> Unit,
    onSummarizedDefendantChange: (String) -> Unit,
    onSummarizedIssuesChange: (String) -> Unit,
    onApproveAndGenerateDraft: () -> Unit,
    onNewCase: () -> Unit,
    onDraftTextChange: (String) -> Unit,
    onSaveDraftEdits: () -> Unit,
    onExportActivePdf: () -> Unit,
    onGradeDraft: (QualityGrade) -> Unit,
    onRefinementInputChange: (String) -> Unit,
    onSendRefinement: () -> Unit,
    onToggleCompanion: (Boolean) -> Unit,
    onCompanionInputChange: (String) -> Unit,
    onSendCompanion: () -> Unit,
    onClearCompanion: () -> Unit,
    onToggleGoogleSearch: (Boolean) -> Unit,
    onSelectLiveMode: (LiveVoiceMode) -> Unit,
    onSelectTranslationPair: (TranslationPair) -> Unit,
    onToggleLiveSession: () -> Unit,
    onClearLiveTranscripts: () -> Unit,
    onNotifyCopied: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var pendingMicAction by remember { mutableStateOf<PendingMicAction?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                PendingMicAction.RECORD_PLAINTIFF -> onToggleRecordAudio(AudioTarget.PLAINTIFF)
                PendingMicAction.RECORD_DEFENDANT -> onToggleRecordAudio(AudioTarget.DEFENDANT)
                PendingMicAction.RECORD_COMPANION -> onToggleRecordAudio(AudioTarget.COMPANION)
                PendingMicAction.LIVE_VOICE -> onToggleLiveSession()
                null -> Unit
            }
        } else {
            onShowMessage("ድምፅ ለመቅዳት ወይም ቀጥታ የድምፅ ውይይት ለመጠቀም የማይክሮፎን ፈቃድ (Microphone Permission) ያስፈልጋል።")
        }
    }

    fun runWithMicPermission(action: PendingMicAction, isAlreadyActive: Boolean, block: () -> Unit) {
        if (isAlreadyActive) {
            block()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            block()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val plaintiffPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) onAddPlaintiffPhotos(uris)
    }

    val defendantPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) onAddDefendantPhotos(uris)
    }

    val plaintiffDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddPlaintiffDocs(uris)
    }

    val defendantDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddDefendantDocs(uris)
    }

    val plaintiffAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onTranscribeAudioUri(uri, AudioTarget.PLAINTIFF)
    }

    val defendantAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onTranscribeAudioUri(uri, AudioTarget.DEFENDANT)
    }

    val companionAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onTranscribeAudioUri(uri, AudioTarget.COMPANION)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WorkflowStepStrip(state = state)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isSplitFoldable = maxWidth >= 760.dp
            if (isSplitFoldable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        InputsAndPhotosColumn(
                            state = state,
                            onCaseNumberChange = onCaseNumberChange,
                            onDateChange = onDateChange,
                            onCaseTypeChange = onCaseTypeChange,
                            onJudgesChange = onJudgesChange,
                            onToggleCoJudge = onToggleCoJudge,
                            onPlaintiffNotesChange = onPlaintiffNotesChange,
                            onDefendantNotesChange = onDefendantNotesChange,
                            onPickPlaintiffPhotos = {
                                plaintiffPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRemovePlaintiffPhoto = onRemovePlaintiffPhoto,
                            onPickDefendantPhotos = {
                                defendantPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRemoveDefendantPhoto = onRemoveDefendantPhoto,
                            onPickPlaintiffDocs = { plaintiffDocLauncher.launch(SUPPORTED_DOC_MIME_TYPES) },
                            onRemovePlaintiffDoc = onRemovePlaintiffDoc,
                            onPickDefendantDocs = { defendantDocLauncher.launch(SUPPORTED_DOC_MIME_TYPES) },
                            onRemoveDefendantDoc = onRemoveDefendantDoc,
                            onAnalyzeDoc = onAnalyzeDoc,
                            onTogglePlaintiffRecord = {
                                runWithMicPermission(
                                    PendingMicAction.RECORD_PLAINTIFF,
                                    isAlreadyActive = state.activeRecordingTarget != null
                                ) { onToggleRecordAudio(AudioTarget.PLAINTIFF) }
                            },
                            onPickPlaintiffAudioFile = { plaintiffAudioLauncher.launch("audio/*") },
                            onToggleDefendantRecord = {
                                runWithMicPermission(
                                    PendingMicAction.RECORD_DEFENDANT,
                                    isAlreadyActive = state.activeRecordingTarget != null
                                ) { onToggleRecordAudio(AudioTarget.DEFENDANT) }
                            },
                            onPickDefendantAudioFile = { defendantAudioLauncher.launch("audio/*") },
                            onSummarizeArguments = onSummarizeArguments,
                            onSummarizedPlaintiffChange = onSummarizedPlaintiffChange,
                            onSummarizedDefendantChange = onSummarizedDefendantChange,
                            onSummarizedIssuesChange = onSummarizedIssuesChange,
                            onApproveAndGenerateDraft = onApproveAndGenerateDraft,
                            onNewCase = onNewCase
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1.08f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        DraftViewerAndChatsColumn(
                            state = state,
                            refinements = refinements,
                            companionChats = companionChats,
                            archivedCount = archivedCount,
                            liveVoiceState = liveVoiceState,
                            onDraftTextChange = onDraftTextChange,
                            onSaveDraftEdits = onSaveDraftEdits,
                            onExportActivePdf = onExportActivePdf,
                            onGradeDraft = onGradeDraft,
                            onRefinementInputChange = onRefinementInputChange,
                            onSendRefinement = onSendRefinement,
                            onToggleCompanion = onToggleCompanion,
                            onCompanionInputChange = onCompanionInputChange,
                            onSendCompanion = onSendCompanion,
                            onClearCompanion = onClearCompanion,
                            onToggleGoogleSearch = onToggleGoogleSearch,
                            onToggleCompanionRecord = {
                                runWithMicPermission(
                                    PendingMicAction.RECORD_COMPANION,
                                    isAlreadyActive = state.activeRecordingTarget != null
                                ) { onToggleRecordAudio(AudioTarget.COMPANION) }
                            },
                            onPickCompanionAudioFile = { companionAudioLauncher.launch("audio/*") },
                            onSelectLiveMode = onSelectLiveMode,
                            onSelectTranslationPair = onSelectTranslationPair,
                            onToggleLiveSession = {
                                runWithMicPermission(
                                    PendingMicAction.LIVE_VOICE,
                                    isAlreadyActive = liveVoiceState.isActive || liveVoiceState.isConnecting
                                ) { onToggleLiveSession() }
                            },
                            onClearLiveTranscripts = onClearLiveTranscripts,
                            onNotifyCopied = onNotifyCopied
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InputsAndPhotosColumn(
                        state = state,
                        onCaseNumberChange = onCaseNumberChange,
                        onDateChange = onDateChange,
                        onCaseTypeChange = onCaseTypeChange,
                        onJudgesChange = onJudgesChange,
                        onToggleCoJudge = onToggleCoJudge,
                        onPlaintiffNotesChange = onPlaintiffNotesChange,
                        onDefendantNotesChange = onDefendantNotesChange,
                        onPickPlaintiffPhotos = {
                            plaintiffPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemovePlaintiffPhoto = onRemovePlaintiffPhoto,
                        onPickDefendantPhotos = {
                            defendantPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveDefendantPhoto = onRemoveDefendantPhoto,
                        onPickPlaintiffDocs = { plaintiffDocLauncher.launch(SUPPORTED_DOC_MIME_TYPES) },
                        onRemovePlaintiffDoc = onRemovePlaintiffDoc,
                        onPickDefendantDocs = { defendantDocLauncher.launch(SUPPORTED_DOC_MIME_TYPES) },
                        onRemoveDefendantDoc = onRemoveDefendantDoc,
                        onAnalyzeDoc = onAnalyzeDoc,
                        onTogglePlaintiffRecord = {
                            runWithMicPermission(
                                PendingMicAction.RECORD_PLAINTIFF,
                                isAlreadyActive = state.activeRecordingTarget != null
                            ) { onToggleRecordAudio(AudioTarget.PLAINTIFF) }
                        },
                        onPickPlaintiffAudioFile = { plaintiffAudioLauncher.launch("audio/*") },
                        onToggleDefendantRecord = {
                            runWithMicPermission(
                                PendingMicAction.RECORD_DEFENDANT,
                                isAlreadyActive = state.activeRecordingTarget != null
                            ) { onToggleRecordAudio(AudioTarget.DEFENDANT) }
                        },
                        onPickDefendantAudioFile = { defendantAudioLauncher.launch("audio/*") },
                        onSummarizeArguments = onSummarizeArguments,
                        onSummarizedPlaintiffChange = onSummarizedPlaintiffChange,
                        onSummarizedDefendantChange = onSummarizedDefendantChange,
                        onSummarizedIssuesChange = onSummarizedIssuesChange,
                        onApproveAndGenerateDraft = onApproveAndGenerateDraft,
                        onNewCase = onNewCase
                    )

                    DraftViewerAndChatsColumn(
                        state = state,
                        refinements = refinements,
                        companionChats = companionChats,
                        archivedCount = archivedCount,
                        liveVoiceState = liveVoiceState,
                        onDraftTextChange = onDraftTextChange,
                        onSaveDraftEdits = onSaveDraftEdits,
                        onExportActivePdf = onExportActivePdf,
                        onGradeDraft = onGradeDraft,
                        onRefinementInputChange = onRefinementInputChange,
                        onSendRefinement = onSendRefinement,
                        onToggleCompanion = onToggleCompanion,
                        onCompanionInputChange = onCompanionInputChange,
                        onSendCompanion = onSendCompanion,
                        onClearCompanion = onClearCompanion,
                        onToggleGoogleSearch = onToggleGoogleSearch,
                        onToggleCompanionRecord = {
                            runWithMicPermission(
                                PendingMicAction.RECORD_COMPANION,
                                isAlreadyActive = state.activeRecordingTarget != null
                            ) { onToggleRecordAudio(AudioTarget.COMPANION) }
                        },
                        onPickCompanionAudioFile = { companionAudioLauncher.launch("audio/*") },
                        onSelectLiveMode = onSelectLiveMode,
                        onSelectTranslationPair = onSelectTranslationPair,
                        onToggleLiveSession = {
                            runWithMicPermission(
                                PendingMicAction.LIVE_VOICE,
                                isAlreadyActive = liveVoiceState.isActive || liveVoiceState.isConnecting
                            ) { onToggleLiveSession() }
                        },
                        onClearLiveTranscripts = onClearLiveTranscripts,
                        onNotifyCopied = onNotifyCopied
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkflowStepStrip(state: WorkspaceState) {
    val activeStep = when {
        state.isArgumentsApproved || state.draftText.isNotBlank() ||
            state.generationStatus is GenerationStatus.Preparing ||
            state.generationStatus is GenerationStatus.Streaming -> 3
        state.hasArgumentSummary -> 2
        else -> 1
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepBadgePill(
            label = "1. ክስ እና መልስ",
            isCurrent = activeStep == 1,
            isDone = state.hasArgumentSummary,
            accent = EmeraldTeal
        )
        StepBadgePill(
            label = "2. ማጠቃለያ እና ማጽደቅ",
            isCurrent = activeStep == 2,
            isDone = state.isArgumentsApproved,
            accent = WarmAmber
        )
        StepBadgePill(
            label = "3. ውሳኔ / ብይን",
            isCurrent = activeStep == 3,
            isDone = state.draftText.isNotBlank() && state.generationStatus is GenerationStatus.Done,
            accent = ImperialGold
        )
    }
}

@Composable
private fun StepBadgePill(
    label: String,
    isCurrent: Boolean,
    isDone: Boolean,
    accent: Color
) {
    val bgColor = when {
        isCurrent -> accent.copy(alpha = 0.2f)
        isDone -> EmeraldTealContainer
        else -> JudicialNavyCard
    }
    val borderColor = when {
        isCurrent -> accent
        isDone -> EmeraldTeal.copy(alpha = 0.6f)
        else -> JudicialBorder
    }
    val textColor = when {
        isCurrent -> accent
        isDone -> EmeraldTeal
        else -> MutedSlate
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isDone && !isCurrent) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(14.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = if (isCurrent || isDone) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun InputsAndPhotosColumn(
    state: WorkspaceState,
    onCaseNumberChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onCaseTypeChange: (CaseType) -> Unit,
    onJudgesChange: (String) -> Unit,
    onToggleCoJudge: (String) -> Unit,
    onPlaintiffNotesChange: (String) -> Unit,
    onDefendantNotesChange: (String) -> Unit,
    onPickPlaintiffPhotos: () -> Unit,
    onRemovePlaintiffPhoto: (Uri) -> Unit,
    onPickDefendantPhotos: () -> Unit,
    onRemoveDefendantPhoto: (Uri) -> Unit,
    onPickPlaintiffDocs: () -> Unit,
    onRemovePlaintiffDoc: (String) -> Unit,
    onPickDefendantDocs: () -> Unit,
    onRemoveDefendantDoc: (String) -> Unit,
    onAnalyzeDoc: (AttachedDocAttachment, Boolean) -> Unit,
    onTogglePlaintiffRecord: () -> Unit,
    onPickPlaintiffAudioFile: () -> Unit,
    onToggleDefendantRecord: () -> Unit,
    onPickDefendantAudioFile: () -> Unit,
    onSummarizeArguments: () -> Unit,
    onSummarizedPlaintiffChange: (String) -> Unit,
    onSummarizedDefendantChange: (String) -> Unit,
    onSummarizedIssuesChange: (String) -> Unit,
    onApproveAndGenerateDraft: () -> Unit,
    onNewCase: () -> Unit
) {
    // 1. Case Metadata Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, JudicialBorder, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "የመዝገብ መረጃዎች",
                    style = MaterialTheme.typography.titleMedium,
                    color = ImperialGold,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onNewCase,
                    modifier = Modifier.testTag("new_case_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("አዲስ መዝገብ", style = MaterialTheme.typography.labelMedium, color = EmeraldTeal)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.caseNumber,
                    onValueChange = onCaseNumberChange,
                    label = { Text("የመዝገብ ቁጥር (ለምሳሌ 31513)") },
                    modifier = Modifier.weight(1f).testTag("case_number_input"),
                    singleLine = true,
                    colors = judicialTextFieldColors(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = state.ethiopianDate,
                    onValueChange = onDateChange,
                    label = { Text("ቀን (በኢ.አ)") },
                    modifier = Modifier.weight(1f).testTag("case_date_input"),
                    singleLine = true,
                    colors = judicialTextFieldColors(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Required Case Type Selector
            Text(
                text = "የመዝገቡ ዓይነት (የግዴታ ምርጫ)",
                style = MaterialTheme.typography.labelLarge,
                color = IvoryParchment
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CaseType.entries.forEach { type ->
                    val selected = state.caseType == type
                    FilterChip(
                        selected = selected,
                        onClick = { onCaseTypeChange(type) },
                        label = {
                            Text(
                                type.amharicLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("case_type_${type.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ImperialGoldSoft,
                            selectedLabelColor = ImperialGold,
                            containerColor = JudicialNavyDeep,
                            labelColor = MutedSlate
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = JudicialBorder,
                            selectedBorderColor = ImperialGold
                        )
                    )
                }
            }

            OutlinedTextField(
                value = state.judges,
                onValueChange = onJudgesChange,
                label = { Text("ዳኛ / ዳኞች") },
                modifier = Modifier.fillMaxWidth().testTag("judges_input"),
                colors = judicialTextFieldColors(),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ተጨማሪ ዳኞች:", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                listOf("ኑህ መሀመድ", "አብራሂም ረሺድ", "ቲማጅ አብዱልቃድር").forEach { judgeName ->
                    val active = state.judges.contains(judgeName)
                    FilterChip(
                        selected = active,
                        onClick = { onToggleCoJudge(judgeName) },
                        label = { Text(judgeName, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldTealContainer,
                            selectedLabelColor = EmeraldTeal,
                            containerColor = JudicialNavyDeep,
                            labelColor = MutedSlate
                        )
                    )
                }
            }
        }
    }

    // 2. Plaintiff Claim Photos, Docs & Audio Uploader
    EvidenceSectionCard(
        title = "1. የከሳሽ / ይግባኝ ባይ ክስ (ፎቶ፣ ሰነድ እና ድምፅ)",
        subtitle = "Plaintiff / Appellant Photos, PDF/Office Docs & Audio",
        accentColor = EmeraldTeal,
        photoUris = state.plaintiffPhotoUris,
        attachedDocs = state.plaintiffDocs,
        analyzingDocId = state.analyzingDocId,
        isRecordingAudio = state.activeRecordingTarget == AudioTarget.PLAINTIFF,
        isTranscribingAudio = state.transcribingTarget == AudioTarget.PLAINTIFF,
        notesValue = state.plaintiffNotes,
        notesPlaceholder = "አማራጭ የከሳሽ ክስ ማስታወሻ ወይም ማጠቃለያ...",
        addPhotoTag = "add_plaintiff_photos_button",
        addDocTag = "add_plaintiff_docs_button",
        recordAudioTag = "record_plaintiff_audio_button",
        pickAudioTag = "pick_plaintiff_audio_button",
        notesTag = "plaintiff_notes_input",
        onPickPhotos = onPickPlaintiffPhotos,
        onRemovePhoto = onRemovePlaintiffPhoto,
        onPickDocs = onPickPlaintiffDocs,
        onRemoveDoc = onRemovePlaintiffDoc,
        onAnalyzeDoc = { doc -> onAnalyzeDoc(doc, true) },
        onToggleRecordAudio = onTogglePlaintiffRecord,
        onPickAudioFile = onPickPlaintiffAudioFile,
        onNotesChange = onPlaintiffNotesChange
    )

    // 3. Defendant Defense Photos, Docs & Audio Uploader
    EvidenceSectionCard(
        title = "2. የተከሳሽ / መልስ ሰጪ መልስ (ፎቶ፣ ሰነድ እና ድምፅ)",
        subtitle = "Defendant / Respondent Photos, PDF/Office Docs & Audio",
        accentColor = RoyalSapphire,
        photoUris = state.defendantPhotoUris,
        attachedDocs = state.defendantDocs,
        analyzingDocId = state.analyzingDocId,
        isRecordingAudio = state.activeRecordingTarget == AudioTarget.DEFENDANT,
        isTranscribingAudio = state.transcribingTarget == AudioTarget.DEFENDANT,
        notesValue = state.defendantNotes,
        notesPlaceholder = "አማራጭ የተከሳሽ መልስ ወይም መቃወሚያ ማስታወሻ...",
        addPhotoTag = "add_defendant_photos_button",
        addDocTag = "add_defendant_docs_button",
        recordAudioTag = "record_defendant_audio_button",
        pickAudioTag = "pick_defendant_audio_button",
        notesTag = "defendant_notes_input",
        onPickPhotos = onPickDefendantPhotos,
        onRemovePhoto = onRemoveDefendantPhoto,
        onPickDocs = onPickDefendantDocs,
        onRemoveDoc = onRemoveDefendantDoc,
        onAnalyzeDoc = { doc -> onAnalyzeDoc(doc, false) },
        onToggleRecordAudio = onToggleDefendantRecord,
        onPickAudioFile = onPickDefendantAudioFile,
        onNotesChange = onDefendantNotesChange
    )

    // 4. Stage 1 Summarize Button & Stage 2 Judge Review/Approval
    val isDrafting = state.generationStatus is GenerationStatus.Preparing ||
        state.generationStatus is GenerationStatus.Streaming
    val isBusy = state.isSummarizing || isDrafting

    if (!state.hasArgumentSummary) {
        Button(
            onClick = onSummarizeArguments,
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .testTag("summarize_arguments_button"),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ImperialGold,
                contentColor = ObsidianMidnight,
                disabledContainerColor = ImperialGold.copy(alpha = 0.4f)
            )
        ) {
            if (state.isSummarizing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = ObsidianMidnight,
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(10.dp))
                Text("መከራከሪያዎችን በማንበብና በማጠቃለል ላይ...", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Rounded.Summarize, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("1. የክስ እና የመልስ መከራከሪያዎችን አጠቃልል", fontWeight = FontWeight.Bold)
            }
        }
    } else {
        OutlinedButton(
            onClick = onSummarizeArguments,
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("summarize_arguments_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (state.isSummarizing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = ImperialGold,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
                Text("በድጋሚ በማጠቃለል ላይ...", color = ImperialGold)
            } else {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("መከራከሪያዎችን እንደገና አጠቃልል", color = EmeraldTeal, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    AnimatedVisibility(visible = isBusy) {
        val statusText = when {
            state.isSummarizing -> "Gemini የከሳሽ ክስና የተከሳሽ መልስ ፎቶዎችን በማንበብ መከራከሪያዎችን እያጠቃለለ ነው..."
            state.generationStatus is GenerationStatus.Preparing -> state.generationStatus.message
            state.generationStatus is GenerationStatus.Streaming -> "Gemini በጸደቁት መከራከሪያዎችና በዳኛ ኑህ አጻጻፍ ውሳኔውን እየጻፈ ነው..."
            else -> ""
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = RoyalSapphireContainer),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = IvoryParchment)
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = ImperialGold,
                    trackColor = JudicialNavyDeep
                )
            }
        }
    }

    // Stage 2: Editable Argument Summary Review & Explicit Judge Approval Gate
    AnimatedVisibility(visible = state.hasArgumentSummary) {
        val reviewAccent = if (state.isArgumentsApproved) EmeraldTeal else WarmAmber
        val badgeContainer = if (state.isArgumentsApproved) EmeraldTealContainer else WarmAmberContainer

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, reviewAccent.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = JudicialNavyElevated)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.FactCheck,
                            contentDescription = null,
                            tint = reviewAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "2. የግራ ቀኙ መከራከሪያ ማጠቃለያ",
                            style = MaterialTheme.typography.titleMedium,
                            color = IvoryParchment,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeContainer)
                            .border(1.dp, reviewAccent.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (state.isArgumentsApproved) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldTeal,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (state.isArgumentsApproved) "ጸድቋል" else "ማጽደቅ ይጠበቃል",
                            style = MaterialTheme.typography.labelSmall,
                            color = reviewAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "ከታች ያለውን የከሳሽ እና የተከሳሽ መከራከሪያ ማጠቃለያ ያረጋግጡ (ካስፈለገም ያርሙ)። ከዚያም «አጽድቄያለሁ — ውሳኔ/ብይን ረቂቅ ጀምር» ሲሉ ውሳኔው ይዘጋጃል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )

                OutlinedTextField(
                    value = state.summarizedPlaintiffArgument,
                    onValueChange = onSummarizedPlaintiffChange,
                    label = { Text("የከሳሽ / ይግባኝ ባይ ክስ መከራከሪያ ማጠቃለያ") },
                    modifier = Modifier.fillMaxWidth().testTag("summary_plaintiff_input"),
                    colors = judicialTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 3,
                    maxLines = 8
                )

                OutlinedTextField(
                    value = state.summarizedDefendantArgument,
                    onValueChange = onSummarizedDefendantChange,
                    label = { Text("የተከሳሽ / መልስ ሰጪ መልስ መከራከሪያ ማጠቃለያ") },
                    modifier = Modifier.fillMaxWidth().testTag("summary_defendant_input"),
                    colors = judicialTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 3,
                    maxLines = 8
                )

                OutlinedTextField(
                    value = state.summarizedIssues,
                    onValueChange = onSummarizedIssuesChange,
                    label = { Text("የተለዩ ጭብጦች (Proposed Issues — አማራጭ)") },
                    modifier = Modifier.fillMaxWidth().testTag("summary_issues_input"),
                    colors = judicialTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
                    maxLines = 6
                )

                Button(
                    onClick = onApproveAndGenerateDraft,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("approve_and_generate_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ImperialGold,
                        contentColor = ObsidianMidnight,
                        disabledContainerColor = ImperialGold.copy(alpha = 0.4f)
                    )
                ) {
                    if (isDrafting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = ObsidianMidnight,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("ውሳኔ/ብይን በመዘጋጀት ላይ...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Gavel, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (state.draftText.isNotBlank()) {
                                "አጽድቄያለሁ — ውሳኔ/ብይን በድጋሚ አዘጋጅ"
                            } else {
                                "2. አጽድቄያለሁ — ውሳኔ/ብይን ረቂቅ ጀምር"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (state.semanticMatchSummary.isNotBlank()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(EmeraldTealContainer)
                .border(1.dp, EmeraldTeal.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Verified, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(18.dp))
            Text(
                text = state.semanticMatchSummary,
                style = MaterialTheme.typography.bodySmall,
                color = IvoryParchment
            )
        }
    }

    if (state.generationStatus is GenerationStatus.Error) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CrimsonCoralContainer)
                .border(1.dp, CrimsonCoral.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Text(
                text = state.generationStatus.message,
                style = MaterialTheme.typography.bodySmall,
                color = CrimsonCoral
            )
        }
    }
}

@Composable
private fun DraftViewerAndChatsColumn(
    state: WorkspaceState,
    refinements: List<ChatMessageItem>,
    companionChats: List<ChatMessageItem>,
    archivedCount: Int,
    liveVoiceState: LiveVoiceState,
    onDraftTextChange: (String) -> Unit,
    onSaveDraftEdits: () -> Unit,
    onExportActivePdf: () -> Unit,
    onGradeDraft: (QualityGrade) -> Unit,
    onRefinementInputChange: (String) -> Unit,
    onSendRefinement: () -> Unit,
    onToggleCompanion: (Boolean) -> Unit,
    onCompanionInputChange: (String) -> Unit,
    onSendCompanion: () -> Unit,
    onClearCompanion: () -> Unit,
    onToggleGoogleSearch: (Boolean) -> Unit,
    onToggleCompanionRecord: () -> Unit,
    onPickCompanionAudioFile: () -> Unit,
    onSelectLiveMode: (LiveVoiceMode) -> Unit,
    onSelectTranslationPair: (TranslationPair) -> Unit,
    onToggleLiveSession: () -> Unit,
    onClearLiveTranscripts: () -> Unit,
    onNotifyCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var isEditMode by remember(state.activeCaseId) { mutableStateOf(false) }

    // Draft Document Viewer Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ImperialGold.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የተዘጋጀ ውሳኔ / ብይን ረቂቅ",
                        style = MaterialTheme.typography.titleMedium,
                        color = ImperialGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.caseType.amharicLabel} • መ/ቁ ${state.caseNumber.ifBlank { "---" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }

                if (state.draftText.isNotBlank()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { isEditMode = !isEditMode },
                            modifier = Modifier.size(44.dp).testTag("toggle_edit_draft")
                        ) {
                            Icon(
                                if (isEditMode) Icons.Rounded.CheckCircle else Icons.Rounded.Edit,
                                contentDescription = "ረቂቅ አርትዕ",
                                tint = EmeraldTeal
                            )
                        }
                        if (isEditMode) {
                            IconButton(
                                onClick = {
                                    onSaveDraftEdits()
                                    isEditMode = false
                                },
                                modifier = Modifier.size(44.dp).testTag("save_draft_edits")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = "አስቀምጥ", tint = ImperialGold)
                            }
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.draftText))
                                onNotifyCopied()
                            },
                            modifier = Modifier.size(44.dp).testTag("copy_draft_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "ቅዳ", tint = RoyalSapphire)
                        }
                        IconButton(
                            onClick = onExportActivePdf,
                            modifier = Modifier.size(44.dp).testTag("export_active_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "ወደ PDF ቀይር", tint = ImperialGold)
                        }
                    }
                }
            }

            if (state.draftText.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(JudicialNavyDeep)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "መጀመሪያ የከሳሽና የተከሳሽ ፎቶዎችን ወይም ጽሑፍ አጠቃለው ይመልከቱ፤ ከዚያም «አጽድቄያለሁ — ውሳኔ/ብይን ረቂቅ ጀምር» የሚለውን ሲጫኑ ረቂቁ እዚህ ይዘጋጃል።",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlate
                    )
                }
            } else {
                if (isEditMode) {
                    OutlinedTextField(
                        value = state.draftText,
                        onValueChange = onDraftTextChange,
                        modifier = Modifier.fillMaxWidth().testTag("draft_editor_field"),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = EthiopicSerifFontFamily),
                        colors = judicialTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        minLines = 10
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(JudicialNavyDeep)
                            .border(1.dp, JudicialBorder, RoundedCornerShape(14.dp))
                            .padding(16.dp)
                    ) {
                        Text(
                            text = state.draftText,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = EthiopicSerifFontFamily,
                                lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.1f
                            ),
                            color = IvoryParchment,
                            modifier = Modifier.testTag("draft_viewer_text")
                        )
                    }
                }

                // 3-Tier Work Quality Grading Bar
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "የስራ ጥራት መመዘኛ (Style Learning Reward)",
                        style = MaterialTheme.typography.labelLarge,
                        color = ImperialGold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QualityGradeChip(
                            grade = QualityGrade.BAD,
                            selected = state.qualityGrade == QualityGrade.BAD,
                            color = CrimsonCoral,
                            icon = Icons.Rounded.ThumbDown,
                            onClick = { onGradeDraft(QualityGrade.BAD) }
                        )
                        QualityGradeChip(
                            grade = QualityGrade.GOOD,
                            selected = state.qualityGrade == QualityGrade.GOOD,
                            color = RoyalSapphire,
                            icon = Icons.Rounded.ThumbUp,
                            onClick = { onGradeDraft(QualityGrade.GOOD) }
                        )
                        QualityGradeChip(
                            grade = QualityGrade.EXCELLENT,
                            selected = state.qualityGrade == QualityGrade.EXCELLENT,
                            color = EmeraldTeal,
                            icon = Icons.Rounded.Verified,
                            onClick = { onGradeDraft(QualityGrade.EXCELLENT) }
                        )
                    }
                }

                // Post-Draft Interactive Refinement Chat
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(JudicialNavyElevated)
                        .border(1.dp, RoyalSapphire.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "በውይይት ማሻሻያ (Refinement Chat)",
                        style = MaterialTheme.typography.titleSmall,
                        color = RoyalSapphire,
                        fontWeight = FontWeight.Bold
                    )

                    refinements.forEach { msg ->
                        val isUser = msg.role == ChatRole.USER
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isUser) RoyalSapphireContainer else JudicialNavyDeep)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = if (isUser) "የዳኛው ትዕዛዝ" else "AI ማሻሻያ",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) ImperialGold else EmeraldTeal
                            )
                            Text(msg.messageText, style = MaterialTheme.typography.bodySmall, color = IvoryParchment)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = state.refinementInput,
                            onValueChange = onRefinementInputChange,
                            placeholder = {
                                Text(
                                    "ለምሳሌ፦ 'የፍ/ሥ/ሥ ሕግ አንቀጽ 348(2) ጨምርበት'...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("refinement_input"),
                            colors = judicialTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            maxLines = 3
                        )
                        FilledIconButton(
                            onClick = onSendRefinement,
                            enabled = state.refinementInput.isNotBlank() && !state.isRefining,
                            modifier = Modifier.size(50.dp).testTag("refinement_send_button"),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = RoyalSapphire,
                                contentColor = ObsidianMidnight
                            )
                        ) {
                            if (state.isRefining) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = ObsidianMidnight,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "አሻሽል")
                            }
                        }
                    }
                }
            }
        }
    }

    // Judge Nuh's Close Judicial Companion Gemini Section
    CompanionChatSection(
        expanded = state.showCompanionSheet,
        archivedCount = archivedCount,
        messages = companionChats,
        inputText = state.companionInput,
        isResponding = state.isCompanionResponding,
        streamingText = state.companionStreamingText,
        googleSearchEnabled = state.companionGoogleSearchEnabled,
        streamingSources = state.companionStreamingSources,
        messageSources = state.companionMessageSources,
        isRecordingAudio = state.activeRecordingTarget == AudioTarget.COMPANION,
        isTranscribingAudio = state.transcribingTarget == AudioTarget.COMPANION,
        liveVoiceState = liveVoiceState,
        onToggleExpanded = onToggleCompanion,
        onInputChange = onCompanionInputChange,
        onSendMessage = onSendCompanion,
        onClearChat = onClearCompanion,
        onToggleGoogleSearch = onToggleGoogleSearch,
        onToggleRecordAudio = onToggleCompanionRecord,
        onPickAudioFile = onPickCompanionAudioFile,
        onSelectLiveMode = onSelectLiveMode,
        onSelectTranslationPair = onSelectTranslationPair,
        onToggleLiveSession = onToggleLiveSession,
        onClearLiveTranscripts = onClearLiveTranscripts
    )
}

@Composable
private fun QualityGradeChip(
    grade: QualityGrade,
    selected: Boolean,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) color.copy(alpha = 0.22f) else JudicialNavyDeep)
            .border(1.dp, if (selected) color else JudicialBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag("grade_${grade.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) color else MutedSlate, modifier = Modifier.size(16.dp))
        Text(
            text = "${grade.amharicLabel} (${grade.englishLabel})",
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) color else MutedSlate,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
fun judicialTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ImperialGold,
    unfocusedBorderColor = JudicialBorder,
    focusedLabelColor = ImperialGold,
    unfocusedLabelColor = MutedSlate,
    focusedTextColor = IvoryParchment,
    unfocusedTextColor = IvoryParchment,
    focusedContainerColor = JudicialNavyDeep,
    unfocusedContainerColor = JudicialNavyDeep
)
