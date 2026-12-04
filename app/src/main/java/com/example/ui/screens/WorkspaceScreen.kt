package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.CaseType
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.QualityGrade
import com.example.ui.GenerationStatus
import com.example.ui.WorkspaceState
import com.example.ui.components.CompanionChatSection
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

@Composable
fun WorkspaceScreen(
    state: WorkspaceState,
    refinements: List<ChatMessageItem>,
    companionChats: List<ChatMessageItem>,
    archivedCount: Int,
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
    onGenerateDraft: () -> Unit,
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
    onNotifyCopied: () -> Unit
) {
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
                        onGenerateDraft = onGenerateDraft,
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
                    onGenerateDraft = onGenerateDraft,
                    onNewCase = onNewCase
                )

                DraftViewerAndChatsColumn(
                    state = state,
                    refinements = refinements,
                    companionChats = companionChats,
                    archivedCount = archivedCount,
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
                    onNotifyCopied = onNotifyCopied
                )
            }
        }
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
    onGenerateDraft: () -> Unit,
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

    // 2. Plaintiff Claim Photos Uploader
    PhotoEvidenceSectionCard(
        title = "1. የከሳሽ / ይግባኝ ባይ ክስ ፎቶዎች",
        subtitle = "Plaintiff / Appellant Claim Photos (Multi-Select)",
        accentColor = EmeraldTeal,
        photoUris = state.plaintiffPhotoUris,
        notesValue = state.plaintiffNotes,
        notesPlaceholder = "አማራጭ የከሳሽ ክስ ማስታወሻ ወይም ማጠቃለያ...",
        addButtonTag = "add_plaintiff_photos_button",
        notesTag = "plaintiff_notes_input",
        onPickPhotos = onPickPlaintiffPhotos,
        onRemovePhoto = onRemovePlaintiffPhoto,
        onNotesChange = onPlaintiffNotesChange
    )

    // 3. Defendant Defense Photos Uploader
    PhotoEvidenceSectionCard(
        title = "2. የተከሳሽ / መልስ ሰጪ መልስ/መከላከያ ፎቶዎች",
        subtitle = "Defendant / Respondent Defense Photos (Multi-Select)",
        accentColor = RoyalSapphire,
        photoUris = state.defendantPhotoUris,
        notesValue = state.defendantNotes,
        notesPlaceholder = "አማራጭ የተከሳሽ መልስ ወይም መቃወሚያ ማስታወሻ...",
        addButtonTag = "add_defendant_photos_button",
        notesTag = "defendant_notes_input",
        onPickPhotos = onPickDefendantPhotos,
        onRemovePhoto = onRemoveDefendantPhoto,
        onNotesChange = onDefendantNotesChange
    )

    // 4. Primary Generate Button & Loading Progress
    val isGenerating = state.generationStatus is GenerationStatus.Preparing ||
        state.generationStatus is GenerationStatus.Streaming

    Button(
        onClick = onGenerateDraft,
        enabled = !isGenerating,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .testTag("generate_draft_button"),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = ImperialGold,
            contentColor = ObsidianMidnight,
            disabledContainerColor = ImperialGold.copy(alpha = 0.4f)
        )
    ) {
        if (isGenerating) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = ObsidianMidnight,
                strokeWidth = 2.5.dp
            )
            Spacer(Modifier.width(10.dp))
            Text("ረቂቅ በመዘጋጀት ላይ...", fontWeight = FontWeight.Bold)
        } else {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text("ውሳኔ/ብይን ረቂቅ እና ጭብጥ አዘጋጅ", fontWeight = FontWeight.Bold)
        }
    }

    AnimatedVisibility(visible = isGenerating) {
        val statusText = when (val st = state.generationStatus) {
            is GenerationStatus.Preparing -> st.message
            GenerationStatus.Streaming -> "Gemini የዳኛ ኑህን አጻጻፍ ተከትሎ ውሳኔውን እየጻፈ ነው..."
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
private fun PhotoEvidenceSectionCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    photoUris: List<Uri>,
    notesValue: String,
    notesPlaceholder: String,
    addButtonTag: String,
    notesTag: String,
    onPickPhotos: () -> Unit,
    onRemovePhoto: (Uri) -> Unit,
    onNotesChange: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = accentColor, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                }
                Button(
                    onClick = onPickPhotos,
                    modifier = Modifier.testTag(addButtonTag),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor.copy(alpha = 0.18f),
                        contentColor = accentColor
                    )
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ፎቶዎች (${photoUris.size})", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (photoUris.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    photoUris.forEach { uri ->
                        Box(
                            modifier = Modifier
                                .size(94.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "የመዝገብ ፎቶ",
                                modifier = Modifier.size(94.dp),
                                contentScale = ContentScale.Crop
                            )
                            IconButton(
                                onClick = { onRemovePhoto(uri) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianMidnight.copy(alpha = 0.8f))
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "ፎቶ አስወግድ",
                                    tint = CrimsonCoral,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notesValue,
                onValueChange = onNotesChange,
                placeholder = { Text(notesPlaceholder, style = MaterialTheme.typography.bodySmall, color = MutedSlate) },
                modifier = Modifier.fillMaxWidth().testTag(notesTag),
                colors = judicialTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                minLines = 2,
                maxLines = 4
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
                        text = "የከሳሽና የተከሳሽ ፎቶዎችን ከመረጡ በኋላ «ውሳኔ/ብይን ረቂቅ እና ጭብጥ አዘጋጅ» የሚለውን ቁልፍ ይጫኑ።",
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
        onToggleExpanded = onToggleCompanion,
        onInputChange = onCompanionInputChange,
        onSendMessage = onSendCompanion,
        onClearChat = onClearCompanion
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
