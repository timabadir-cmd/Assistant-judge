package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AttachedDocAttachment
import com.example.ui.screens.judicialTextFieldColors
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.ImperialGold
import com.example.ui.theme.IvoryParchment
import com.example.ui.theme.JudicialBorder
import com.example.ui.theme.JudicialNavyCard
import com.example.ui.theme.JudicialNavyDeep
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianMidnight

@Composable
fun EvidenceSectionCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    photoUris: List<Uri>,
    attachedDocs: List<AttachedDocAttachment>,
    analyzingDocId: String?,
    isRecordingAudio: Boolean,
    isTranscribingAudio: Boolean,
    notesValue: String,
    notesPlaceholder: String,
    addPhotoTag: String,
    addDocTag: String,
    recordAudioTag: String,
    pickAudioTag: String,
    notesTag: String,
    onPickPhotos: () -> Unit,
    onRemovePhoto: (Uri) -> Unit,
    onPickDocs: () -> Unit,
    onRemoveDoc: (String) -> Unit,
    onAnalyzeDoc: (AttachedDocAttachment) -> Unit,
    onToggleRecordAudio: () -> Unit,
    onPickAudioFile: () -> Unit,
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
                    modifier = Modifier.testTag(addPhotoTag),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor.copy(alpha = 0.18f),
                        contentColor = accentColor
                    )
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ፎቶ (${photoUris.size})", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Secondary Media Toolbar: Multi-format Docs (PDF, Word, Excel, PPT, TXT) + Audio Record & File
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPickDocs,
                    modifier = Modifier.testTag(addDocTag),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = ImperialGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ሰነድ (PDF/Office) (${attachedDocs.size})", style = MaterialTheme.typography.labelSmall, color = ImperialGold)
                }

                OutlinedButton(
                    onClick = onToggleRecordAudio,
                    enabled = !isTranscribingAudio,
                    modifier = Modifier.testTag(recordAudioTag),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isRecordingAudio) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = CrimsonCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("አቁምና ጻፍ", style = MaterialTheme.typography.labelSmall, color = CrimsonCoral)
                    } else {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("ድምፅ ቅዳ", style = MaterialTheme.typography.labelSmall, color = EmeraldTeal)
                    }
                }

                OutlinedButton(
                    onClick = onPickAudioFile,
                    enabled = !isRecordingAudio && !isTranscribingAudio,
                    modifier = Modifier.testTag(pickAudioTag),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("የድምፅ ፋይል", style = MaterialTheme.typography.labelSmall, color = accentColor)
                }
            }

            if (isTranscribingAudio) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Gemini ድምፁን ወደ አማርኛ ጽሑፍ እየቀየረ ነው...",
                        style = MaterialTheme.typography.labelSmall,
                        color = ImperialGold
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = ImperialGold,
                        trackColor = JudicialNavyDeep
                    )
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

            if (attachedDocs.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    attachedDocs.forEach { doc ->
                        val isAnalyzingThis = analyzingDocId == doc.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(JudicialNavyDeep)
                                .border(1.dp, JudicialBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = ImperialGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = doc.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IvoryParchment,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (doc.isNativePdf) "PDF (Gemini Multimodal)" else "የጽሑፍ / Office ሰነድ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSlate
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { onAnalyzeDoc(doc) },
                                    enabled = analyzingDocId == null,
                                    modifier = Modifier.widthIn(min = 68.dp).testTag("analyze_doc_${doc.id}")
                                ) {
                                    if (isAnalyzingThis) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            color = ImperialGold,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = EmeraldTeal,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("ተንትን", style = MaterialTheme.typography.labelSmall, color = EmeraldTeal)
                                    }
                                }

                                IconButton(
                                    onClick = { onRemoveDoc(doc.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "ሰነድ አስወግድ",
                                        tint = CrimsonCoral,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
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
