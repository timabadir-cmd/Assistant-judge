package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import com.example.data.repository.FirebaseCloudStatus
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CaseType
import com.example.util.BiometricCapability
import com.example.model.JudicialCase
import com.example.model.QualityGrade
import com.example.model.SourceKind
import com.example.model.SyncStatus
import com.example.ui.ArchivesState
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealContainer
import com.example.ui.theme.EthiopicSerifFontFamily
import com.example.ui.theme.ImperialGold
import com.example.ui.theme.ImperialGoldSoft
import com.example.ui.theme.IvoryParchment
import com.example.ui.theme.JudicialBorder
import com.example.ui.theme.JudicialNavyCard
import com.example.ui.theme.JudicialNavyDeep
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianMidnight
import com.example.ui.theme.RoyalSapphire
import com.example.ui.theme.RoyalSapphireContainer
import com.example.ui.theme.VioletIndigo
import com.example.ui.theme.VioletIndigoContainer
import com.example.ui.theme.WarmAmber

@Composable
fun ArchivesScreen(
    archivesState: ArchivesState,
    filteredCases: List<JudicialCase>,
    learnedStyleCount: Int,
    cloudStatus: FirebaseCloudStatus,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    onSyncCloudNow: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterTypeChange: (CaseType?) -> Unit,
    onDefaultImportTypeChange: (CaseType) -> Unit,
    onImportFiles: (List<Uri>, CaseType) -> Unit,
    onPastePastJudgment: (String, String, CaseType, String) -> Unit,
    onOpenInWorkspace: (JudicialCase) -> Unit,
    onExportPdf: (JudicialCase, Boolean) -> Unit,
    onUpdateGrade: (String, QualityGrade) -> Unit,
    onDeleteCase: (String) -> Unit
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var caseToDelete by remember { mutableStateOf<JudicialCase?>(null) }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportFiles(uris, archivesState.defaultImportType)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Style Learning Status Banner
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    Brush.horizontalGradient(listOf(EmeraldTeal, ImperialGold)),
                    RoundedCornerShape(20.dp)
                ),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = EmeraldTeal,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = "አፑ ከ $learnedStyleCount የተጫኑ እና ከፍተኛ ደረጃ የተሰጣቸው መዝገቦች የአጻጻፍ ስልት እየተማረ ነው",
                        style = MaterialTheme.typography.titleSmall,
                        color = IvoryParchment,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "በMenu 1 ላይ አዲስ ረቂቅ ሲዘጋጅ Semantic Search ተመሳሳይ የዳኛ ኑህ ናሙናዎችን በራስ-ሰር ይመርጣል።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
            }
        }

        // 1b. Firebase Cloud Firestore Archive Backup & Sync Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (cloudStatus.isConnected) EmeraldTeal.copy(alpha = 0.45f) else RoyalSapphire.copy(alpha = 0.45f),
                    RoundedCornerShape(18.dp)
                ),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = JudicialNavyDeep)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (cloudStatus.isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                    contentDescription = null,
                    tint = if (cloudStatus.isConnected) EmeraldTeal else ImperialGold,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Firebase Cloud Firestore (የደመና ማህደር)",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (cloudStatus.isConnected) EmeraldTeal else ImperialGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (cloudStatus.isConnected) {
                            "${cloudStatus.cloudCasesCount} መዝገቦች በCloud ተመሳስለዋል • በመጠባበቅ፦ $pendingSyncCount"
                        } else {
                            "ለማረጋገጥ 'አመሳስል' ይጫኑ • በመጠባበቅ፦ $pendingSyncCount"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
                OutlinedButton(
                    onClick = onSyncCloudNow,
                    enabled = !isSyncing,
                    modifier = Modifier.testTag("archives_sync_cloud_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = EmeraldTeal)
                    } else {
                        Text("አመሳስል", color = EmeraldTeal, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2. Bulk Upload & Paste Historical Cases Card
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
                Text(
                    text = "የቀድሞ ውሳኔዎችን/ብይኖችን ጫን (Upload Past Decisions)",
                    style = MaterialTheme.typography.titleMedium,
                    color = ImperialGold,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = ".txt, .docx እና .pdf ፋይሎችን በብዛት በመምረጥ ወይም በጽሁፍ በመለጠፍ መተግበሪያው የአጻጻፍ ስልትዎን እንዲማር ያድርጉ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )

                // Tag Case Type for import
                Text("የሚጫነው መዝገብ ዓይነት መለያ (Tag):", style = MaterialTheme.typography.labelMedium, color = IvoryParchment)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CaseType.entries.forEach { type ->
                        val selected = archivesState.defaultImportType == type
                        FilterChip(
                            selected = selected,
                            onClick = { onDefaultImportTypeChange(type) },
                            label = { Text(type.amharicLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ImperialGoldSoft,
                                selectedLabelColor = ImperialGold,
                                containerColor = JudicialNavyDeep,
                                labelColor = MutedSlate
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            multiFileLauncher.launch(
                                arrayOf(
                                    "text/plain",
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        enabled = !archivesState.isImporting,
                        modifier = Modifier.testTag("bulk_upload_files_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldTeal,
                            contentColor = ObsidianMidnight
                        )
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("ፋይሎችን ጫን (Multi-File)", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { showPasteDialog = true },
                        modifier = Modifier.testTag("paste_past_judgment_button")
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = ImperialGold)
                        Spacer(Modifier.width(8.dp))
                        Text("በጽሁፍ ለጥፍ (Paste)", color = ImperialGold)
                    }
                }

                if (archivesState.isImporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = EmeraldTeal)
                }
                if (!archivesState.importStatus.isNullOrBlank()) {
                    Text(
                        text = archivesState.importStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldTeal
                    )
                }
            }
        }

        // 3. Search & Filter Row
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = archivesState.searchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ImperialGold) },
                placeholder = { Text("በመዝገብ ቁጥር፣ በዳኛ ወይም በይዘት ፈልግ...", color = MutedSlate) },
                modifier = Modifier.fillMaxWidth().testTag("archive_search_input"),
                singleLine = true,
                colors = judicialTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = archivesState.filterCaseType == null,
                    onClick = { onFilterTypeChange(null) },
                    label = { Text("ሁሉም (${filteredCases.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ImperialGoldSoft,
                        selectedLabelColor = ImperialGold,
                        containerColor = JudicialNavyCard,
                        labelColor = MutedSlate
                    )
                )
                CaseType.entries.forEach { type ->
                    FilterChip(
                        selected = archivesState.filterCaseType == type,
                        onClick = { onFilterTypeChange(type) },
                        label = { Text(type.shortLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ImperialGoldSoft,
                            selectedLabelColor = ImperialGold,
                            containerColor = JudicialNavyCard,
                            labelColor = MutedSlate
                        )
                    )
                }
            }
        }

        // 4. Archived Cases List
        if (filteredCases.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MutedSlate, modifier = Modifier.size(40.dp))
                    Text(
                        text = "በማህደር ውስጥ የተቀመጠ መዝገብ አልተገኘም",
                        style = MaterialTheme.typography.titleSmall,
                        color = IvoryParchment
                    )
                    Text(
                        text = "አዲስ ረቂቅ ያዘጋጁ ወይም ከላይ የቀድሞ ውሳኔዎችን (.txt, .docx, .pdf) ይጫኑ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
            }
        } else {
            filteredCases.forEach { item ->
                ArchiveCaseCard(
                    item = item,
                    isExportingPdf = archivesState.exportingCaseId == item.id,
                    onOpenInWorkspace = { onOpenInWorkspace(item) },
                    onExportPdf = { shareOnly -> onExportPdf(item, shareOnly) },
                    onUpdateGrade = { grade -> onUpdateGrade(item.id, grade) },
                    onRequestDelete = { caseToDelete = item }
                )
            }
        }
    }

    if (showPasteDialog) {
        PastePastJudgmentDialog(
            initialType = archivesState.defaultImportType,
            onDismiss = { showPasteDialog = false },
            onSave = { num, date, type, text ->
                onPastePastJudgment(num, date, type, text)
                showPasteDialog = false
            }
        )
    }

    caseToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { caseToDelete = null },
            containerColor = JudicialNavyCard,
            titleContentColor = CrimsonCoral,
            textContentColor = IvoryParchment,
            title = { Text("መዝገብ ይሰረዝ?") },
            text = { Text("የመዝገብ ቁጥር ${target.caseNumber} ከመሳሪያውና ከCloud ማህደር ላይ ይሰረዛል።") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCase(target.id)
                    caseToDelete = null
                }) {
                    Text("ሰርዝ", color = CrimsonCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { caseToDelete = null }) {
                    Text("ተው", color = MutedSlate)
                }
            }
        )
    }
}

@Composable
private fun ArchiveCaseCard(
    item: JudicialCase,
    isExportingPdf: Boolean,
    onOpenInWorkspace: () -> Unit,
    onExportPdf: (Boolean) -> Unit,
    onUpdateGrade: (QualityGrade) -> Unit,
    onRequestDelete: () -> Unit
) {
    val isStyleRef = item.sourceKind == SourceKind.IMPORTED_STYLE_REF
    val gradeColor = when (item.qualityGrade) {
        QualityGrade.EXCELLENT -> EmeraldTeal
        QualityGrade.GOOD -> RoyalSapphire
        QualityGrade.BAD -> CrimsonCoral
        QualityGrade.UNGRADED -> MutedSlate
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, JudicialBorder, RoundedCornerShape(20.dp)),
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
                    Text(
                        text = "የመ/ቁ ${item.caseNumber} • ${item.caseType.amharicLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = ImperialGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.ethiopianDate} • ዳኞች፦ ${item.judges}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
                IconButton(onClick = onRequestDelete, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "ሰርዝ", tint = CrimsonCoral.copy(alpha = 0.8f))
                }
            }

            // Badges Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BadgeChip(
                    text = item.sourceKind.amharicBadge,
                    bg = if (isStyleRef) VioletIndigoContainer else RoyalSapphireContainer,
                    fg = if (isStyleRef) VioletIndigo else RoyalSapphire
                )
                BadgeChip(
                    text = "ጥራት: ${item.qualityGrade.amharicLabel}",
                    bg = gradeColor.copy(alpha = 0.16f),
                    fg = gradeColor
                )
                BadgeChip(
                    text = item.syncStatus.amharicLabel,
                    bg = if (item.syncStatus == SyncStatus.SYNCED) EmeraldTealContainer else ImperialGoldSoft,
                    fg = if (item.syncStatus == SyncStatus.SYNCED) EmeraldTeal else WarmAmber
                )
            }

            // Excerpt
            Text(
                text = item.draftContent.trim(),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = EthiopicSerifFontFamily),
                color = IvoryParchment,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(JudicialNavyDeep)
                    .padding(10.dp)
            )

            // Quick grade switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ደረጃ:", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                listOf(QualityGrade.BAD, QualityGrade.GOOD, QualityGrade.EXCELLENT).forEach { g ->
                    FilterChip(
                        selected = item.qualityGrade == g,
                        onClick = { onUpdateGrade(g) },
                        label = { Text(g.amharicLabel, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldTealContainer,
                            selectedLabelColor = EmeraldTeal,
                            containerColor = JudicialNavyDeep,
                            labelColor = MutedSlate
                        )
                    )
                }
            }

            // Actions Row (Workspace Open + Tamper-Proof Locked PDF Export + Share)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenInWorkspace,
                    modifier = Modifier.testTag("open_archive_${item.id}")
                ) {
                    Text("በWorkspace ክፈት", color = RoyalSapphire, style = MaterialTheme.typography.labelMedium)
                }

                Button(
                    onClick = { onExportPdf(false) },
                    enabled = !isExportingPdf,
                    modifier = Modifier.testTag("export_pdf_${item.id}"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ImperialGold,
                        contentColor = ObsidianMidnight
                    )
                ) {
                    if (isExportingPdf) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ObsidianMidnight, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("ወደ PDF ቀይር (Locked PDF)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { onExportPdf(true) },
                    enabled = !isExportingPdf
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "PDF አጋራ", tint = EmeraldTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("አጋራ", color = EmeraldTeal, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun PastePastJudgmentDialog(
    initialType: CaseType,
    onDismiss: () -> Unit,
    onSave: (String, String, CaseType, String) -> Unit
) {
    var caseNum by remember { mutableStateOf("") }
    var ethDate by remember { mutableStateOf("የቀድሞ መዝገብ") }
    var selectedType by remember { mutableStateOf(initialType) }
    var bodyText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JudicialNavyCard,
        titleContentColor = ImperialGold,
        textContentColor = IvoryParchment,
        title = { Text("የቀድሞ ውሳኔ/ብይን በጽሁፍ ለጥፍ") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = caseNum,
                        onValueChange = { caseNum = it },
                        label = { Text("የመ/ቁ") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = judicialTextFieldColors()
                    )
                    OutlinedTextField(
                        value = ethDate,
                        onValueChange = { ethDate = it },
                        label = { Text("ቀን") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = judicialTextFieldColors()
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CaseType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.shortLabel) }
                        )
                    }
                }

                OutlinedTextField(
                    value = bodyText,
                    onValueChange = { bodyText = it },
                    label = { Text("የውሳኔው/ብይኑ ሙሉ ጽሁፍ") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                    maxLines = 12,
                    colors = judicialTextFieldColors()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(caseNum, ethDate, selectedType, bodyText) },
                enabled = bodyText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ImperialGold, contentColor = ObsidianMidnight)
            ) {
                Text("እንደ ናሙና አስቀምጥ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ተው", color = MutedSlate)
            }
        }
    )
}

@Composable
fun ArchivesBiometricGateCard(
    capability: BiometricCapability,
    errorMessage: String?,
    onRequestBiometric: () -> Unit,
    onContinueWithoutBiometric: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ImperialGold.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "የተቆለፈ ማህደር",
                tint = ImperialGold,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "የተዘጉ መዝገቦች ማህደር (Archives) ተቆልፏል",
                style = MaterialTheme.typography.titleMedium,
                color = ImperialGold,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "የዳኛ ኑህን የቀድሞ ውሳኔዎችና ሚስጥራዊ የማህደር መዝገቦች ለመክፈት እባክዎ የጣት አሻራ ወይም የስልክ ማለፊያ ቁልፍ ያረጋግጡ።",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate,
                textAlign = TextAlign.Center
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonCoral,
                    textAlign = TextAlign.Center
                )
            }

            if (capability == BiometricCapability.READY) {
                Button(
                    onClick = onRequestBiometric,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("archives_biometric_unlock_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ImperialGold,
                        contentColor = ObsidianMidnight
                    )
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("ማህደሩን በባዮሜትሪክ ክፈት", fontWeight = FontWeight.Bold)
                }
            } else {
                Text(
                    text = "በዚህ መሳሪያ ላይ ባዮሜትሪክ ስላልተዘጋጀ በቀጥታ መክፈት ይችላሉ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = onContinueWithoutBiometric,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("archives_biometric_fallback_button")
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = EmeraldTeal)
                    Spacer(Modifier.width(8.dp))
                    Text("ማህደሩን ክፈት", color = IvoryParchment)
                }
            }
        }
    }
}
