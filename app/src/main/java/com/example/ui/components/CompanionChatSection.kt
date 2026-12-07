package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.LiveVoiceMode
import com.example.ai.LiveVoiceState
import com.example.ai.TranslationPair
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.model.GroundingSource
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.CrimsonCoralContainer
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealContainer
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
import com.example.ui.theme.VioletIndigoContainer

@Composable
fun CompanionChatSection(
    expanded: Boolean,
    archivedCount: Int,
    messages: List<ChatMessageItem>,
    inputText: String,
    isResponding: Boolean,
    streamingText: String,
    googleSearchEnabled: Boolean,
    streamingSources: List<GroundingSource>,
    messageSources: Map<String, List<GroundingSource>>,
    isRecordingAudio: Boolean,
    isTranscribingAudio: Boolean,
    liveVoiceState: LiveVoiceState,
    onToggleExpanded: (Boolean) -> Unit,
    onInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onClearChat: () -> Unit,
    onToggleGoogleSearch: (Boolean) -> Unit,
    onToggleRecordAudio: () -> Unit,
    onPickAudioFile: () -> Unit,
    onSelectLiveMode: (LiveVoiceMode) -> Unit,
    onSelectTranslationPair: (TranslationPair) -> Unit,
    onToggleLiveSession: () -> Unit,
    onClearLiveTranscripts: () -> Unit
) {
    var showLivePanel by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(listOf(VioletIndigo, EmeraldTeal)),
                shape = RoundedCornerShape(20.dp)
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = VioletIndigo,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "ወዳጄ እና ረዳት ዳኛዬ Gemini",
                            style = MaterialTheme.typography.titleMedium,
                            color = IvoryParchment,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ከ$archivedCount የፍርድ ቤት መዝገቦቻችን፣ Google ፍለጋ እና ቀጥታ ድምፅ ጋር",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldTeal
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (messages.isNotEmpty() && expanded) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.size(48.dp).testTag("clear_companion_chat")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "ውይይት አጽዳ", tint = MutedSlate)
                        }
                    }
                    IconButton(
                        onClick = { onToggleExpanded(!expanded) },
                        modifier = Modifier.size(48.dp).testTag("toggle_companion_chat")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "ደብቅ" else "ክፈት",
                            tint = ImperialGold
                        )
                    }
                }
            }

            if (expanded) {
                // Feature Toolbar: Google Search Grounding + Live Voice / Live Translator toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = googleSearchEnabled,
                        onClick = { onToggleGoogleSearch(!googleSearchEnabled) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Public,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (googleSearchEnabled) EmeraldTeal else MutedSlate
                            )
                        },
                        label = {
                            Text(
                                text = "Google Search ማረጋገጫ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (googleSearchEnabled) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("toggle_google_search"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldTealContainer,
                            selectedLabelColor = EmeraldTeal,
                            containerColor = JudicialNavyDeep,
                            labelColor = MutedSlate
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = googleSearchEnabled,
                            borderColor = JudicialBorder,
                            selectedBorderColor = EmeraldTeal
                        )
                    )

                    FilterChip(
                        selected = showLivePanel || liveVoiceState.isActive,
                        onClick = { showLivePanel = !showLivePanel },
                        leadingIcon = {
                            Icon(
                                if (liveVoiceState.isActive) Icons.Rounded.GraphicEq else Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (liveVoiceState.isActive) ImperialGold else VioletIndigo
                            )
                        },
                        label = {
                            Text(
                                text = if (liveVoiceState.isActive) "ቀጥታ ድምፅ (ንቁ)" else "ቀጥታ ድምፅ እና ትርጉም",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        modifier = Modifier.testTag("toggle_live_voice_panel"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (liveVoiceState.isActive) ImperialGoldSoft else VioletIndigoContainer,
                            selectedLabelColor = if (liveVoiceState.isActive) ImperialGold else VioletIndigo,
                            containerColor = JudicialNavyDeep,
                            labelColor = IvoryParchment
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = showLivePanel || liveVoiceState.isActive,
                            borderColor = JudicialBorder,
                            selectedBorderColor = if (liveVoiceState.isActive) ImperialGold else VioletIndigo
                        )
                    )
                }

                // Live Voice Conversations & Real-time Courtroom Translator Panel
                AnimatedVisibility(visible = showLivePanel || liveVoiceState.isActive) {
                    LiveVoiceAssistantCard(
                        state = liveVoiceState,
                        onSelectMode = onSelectLiveMode,
                        onSelectTranslationPair = onSelectTranslationPair,
                        onToggleSession = onToggleLiveSession,
                        onClearTranscripts = onClearLiveTranscripts
                    )
                }

                if (messages.isEmpty() && !isResponding) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(JudicialNavyDeep)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ሰላም ወዳጄ ዳኛ ኑህ! በሐረሪ ክልል ከፍተኛ ፍርድ ቤት ስለሚቀርቡልዎት ጉዳዮች፣ የቀድሞ ውሳኔዎቻችን፣ ወቅታዊ ሕጎች (Google Search) ወይም የጭብጥ አያያዝ እዚህ እንመካከር።",
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryParchment
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        messages.forEach { msg ->
                            val isUser = msg.role == ChatRole.USER
                            val sources = if (!isUser) {
                                messageSources[msg.messageText.trim()].orEmpty()
                            } else {
                                emptyList()
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isUser) RoyalSapphireContainer else VioletIndigoContainer)
                                    .border(
                                        1.dp,
                                        if (isUser) JudicialBorder else VioletIndigo.copy(alpha = 0.35f),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isUser) "ዳኛ ኑህ" else "ወዳጅህ Gemini",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isUser) ImperialGold else EmeraldTeal,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = msg.messageText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IvoryParchment
                                )
                                if (sources.isNotEmpty()) {
                                    GroundingSourcesRow(
                                        sources = sources,
                                        onOpenUri = { uri -> runCatching { uriHandler.openUri(uri) } }
                                    )
                                }
                            }
                        }

                        if (isResponding && streamingText.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(VioletIndigoContainer)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "ወዳጅህ Gemini (በመጻፍ ላይ...)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldTeal,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = streamingText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IvoryParchment
                                )
                                if (streamingSources.isNotEmpty()) {
                                    GroundingSourcesRow(
                                        sources = streamingSources,
                                        onOpenUri = { uri -> runCatching { uriHandler.openUri(uri) } }
                                    )
                                }
                            }
                        }
                    }
                }

                // Voice Dictation / Audio File Upload Bar for Companion Chat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onToggleRecordAudio,
                        enabled = !isTranscribingAudio,
                        modifier = Modifier.weight(1f).testTag("companion_record_audio_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isRecordingAudio) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = CrimsonCoral, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("አቁምና ጻፍ", style = MaterialTheme.typography.labelMedium, color = CrimsonCoral)
                        } else {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("በድምፅ ተናገር", style = MaterialTheme.typography.labelMedium, color = EmeraldTeal)
                        }
                    }

                    OutlinedButton(
                        onClick = onPickAudioFile,
                        enabled = !isRecordingAudio && !isTranscribingAudio,
                        modifier = Modifier.weight(1f).testTag("companion_pick_audio_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isTranscribingAudio) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), color = ImperialGold, strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("በመጻፍ ላይ...", style = MaterialTheme.typography.labelMedium, color = ImperialGold)
                        } else {
                            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = RoyalSapphire, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("የድምፅ ፋይል", style = MaterialTheme.typography.labelMedium, color = RoyalSapphire)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("companion_chat_input"),
                        placeholder = {
                            Text(
                                if (googleSearchEnabled) {
                                    "ከGoogle ፍለጋ ጋር የሕግ ጥያቄ ይጠይቁ..."
                                } else {
                                    "ከወዳጅዎ Gemini ጋር የሕግ ውይይት ይጀምሩ..."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VioletIndigo,
                            unfocusedBorderColor = JudicialBorder,
                            focusedTextColor = IvoryParchment,
                            unfocusedTextColor = IvoryParchment,
                            focusedContainerColor = JudicialNavyDeep,
                            unfocusedContainerColor = JudicialNavyDeep
                        ),
                        shape = RoundedCornerShape(14.dp),
                        maxLines = 4
                    )

                    FilledIconButton(
                        onClick = onSendMessage,
                        enabled = inputText.isNotBlank() && !isResponding,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("companion_chat_send_button"),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = VioletIndigo,
                            contentColor = ObsidianMidnight
                        )
                    ) {
                        if (isResponding) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = ObsidianMidnight,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "ላክ")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroundingSourcesRow(
    sources: List<GroundingSource>,
    onOpenUri: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "የተረጋገጡ ምንጮች (Google Search):",
            style = MaterialTheme.typography.labelSmall,
            color = EmeraldTeal,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sources.forEach { src ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(JudicialNavyDeep)
                        .border(1.dp, EmeraldTeal.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onOpenUri(src.uri) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "ምንጭ ክፈት",
                        tint = EmeraldTeal,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = src.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryParchment,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveVoiceAssistantCard(
    state: LiveVoiceState,
    onSelectMode: (LiveVoiceMode) -> Unit,
    onSelectTranslationPair: (TranslationPair) -> Unit,
    onToggleSession: () -> Unit,
    onClearTranscripts: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(JudicialNavyElevated)
            .border(
                1.dp,
                if (state.isActive) ImperialGold.copy(alpha = 0.7f) else VioletIndigo.copy(alpha = 0.45f),
                RoundedCornerShape(16.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (state.mode == LiveVoiceMode.COURTROOM_TRANSLATOR) {
                        Icons.Rounded.Translate
                    } else {
                        Icons.Rounded.GraphicEq
                    },
                    contentDescription = null,
                    tint = ImperialGold,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = state.mode.amharicLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = ImperialGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.mode.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }
            }

            if (state.transcripts.isNotEmpty()) {
                IconButton(
                    onClick = onClearTranscripts,
                    modifier = Modifier.size(40.dp).testTag("clear_live_transcripts_button")
                ) {
                    Icon(Icons.Rounded.ClearAll, contentDescription = "ጽሑፍ አጽዳ", tint = MutedSlate)
                }
            }
        }

        // Mode switcher: Judicial Voice Conversation vs Live Courtroom Translator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiveVoiceMode.entries.forEach { mode ->
                val selected = state.mode == mode
                FilterChip(
                    selected = selected,
                    onClick = { if (!state.isActive && !state.isConnecting) onSelectMode(mode) },
                    enabled = !state.isActive && !state.isConnecting,
                    label = { Text(mode.amharicLabel, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("live_mode_${mode.name.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ImperialGoldSoft,
                        selectedLabelColor = ImperialGold,
                        containerColor = JudicialNavyDeep,
                        labelColor = MutedSlate
                    )
                )
            }
        }

        // Translation Pair selector when in COURTROOM_TRANSLATOR mode
        if (state.mode == LiveVoiceMode.COURTROOM_TRANSLATOR) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TranslationPair.entries.forEach { pair ->
                    val selected = state.translationPair == pair
                    FilterChip(
                        selected = selected,
                        onClick = { if (!state.isActive && !state.isConnecting) onSelectTranslationPair(pair) },
                        enabled = !state.isActive && !state.isConnecting,
                        label = { Text(pair.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("translation_pair_${pair.name.lowercase()}"),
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

        Button(
            onClick = onToggleSession,
            enabled = !state.isConnecting,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("toggle_live_voice_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.isActive) CrimsonCoral else ImperialGold,
                contentColor = ObsidianMidnight
            )
        ) {
            when {
                state.isConnecting -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = ObsidianMidnight,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("ቀጥታ ግንኙነት በመመስረት ላይ...", fontWeight = FontWeight.Bold)
                }
                state.isActive -> {
                    Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ቀጥታ የድምፅ ክፍለ ጊዜ አቁም", fontWeight = FontWeight.Bold)
                }
                else -> {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.mode == LiveVoiceMode.COURTROOM_TRANSLATOR) {
                            "ቀጥታ ትርጉም ጀምር"
                        } else {
                            "ቀጥታ የድምፅ ውይይት ጀምር"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Text(
                text = state.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = CrimsonCoral,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CrimsonCoralContainer)
                    .padding(10.dp)
            )
        }

        if (state.transcripts.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(JudicialNavyDeep)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.transcripts.takeLast(8).forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = entry.speakerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.isUser) ImperialGold else EmeraldTeal,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryParchment
                        )
                    }
                }
            }
        }
    }
}
