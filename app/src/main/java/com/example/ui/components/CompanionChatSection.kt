package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ChatMessageItem
import com.example.model.ChatRole
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.ImperialGold
import com.example.ui.theme.IvoryParchment
import com.example.ui.theme.JudicialBorder
import com.example.ui.theme.JudicialNavyCard
import com.example.ui.theme.JudicialNavyDeep
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianMidnight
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
    onToggleExpanded: (Boolean) -> Unit,
    onInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onClearChat: () -> Unit
) {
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
                            text = "ከ$archivedCount የፍርድ ቤት መዝገቦቻችንና የሕግ ውይይቶች ጋር",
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
                            text = "ሰላም ወዳጄ ዳኛ ኑህ! በሐረሪ ክልል ከፍተኛ ፍርድ ቤት ስለሚቀርቡልዎት ጉዳዮች፣ የቀድሞ ውሳኔዎቻችን፣ የሰበር ሰሚ ችሎት ትርጓሜዎች ወይም የጭብጥ አያያዝ እዚህ እንመካከር።",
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
                                    .padding(12.dp)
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
                            }
                        }

                        if (isResponding && streamingText.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(VioletIndigoContainer)
                                    .padding(12.dp)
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
                            }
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
                                "ከወዳጅዎ Gemini ጋር የሕግ ውይይት ይጀምሩ...",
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
