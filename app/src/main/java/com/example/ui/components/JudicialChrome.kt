package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedGoogleAccount
import com.example.data.repository.FirebaseCloudStatus
import com.example.model.GeminiModelOption
import com.example.model.MainMenu
import com.example.ui.theme.CrimsonCoral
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
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer

private fun maskApiKey(key: String): String {
    val t = key.trim()
    if (t.isEmpty()) return "ነጻ Firebase AI Logic (ንቁ)"
    if (t.length <= 8) return "••••${t.takeLast(2)}"
    return "${t.take(4)}••••••••${t.takeLast(4)}"
}

@Composable
fun ScrollableTopJudicialHeader(
    activeMenu: MainMenu,
    selectedModel: GeminiModelOption,
    userApiKey: String,
    lastConnectionStatus: String,
    isTestingConnection: Boolean,
    isOnline: Boolean,
    pendingSyncCount: Int,
    lastSyncError: String?,
    isSyncing: Boolean,
    cloudStatus: FirebaseCloudStatus,
    learnedCount: Int,
    hasNotificationPermission: Boolean,
    biometricLockEnabled: Boolean,
    isArchivesUnlocked: Boolean,
    currentUserEmail: String,
    currentUserName: String,
    knownAccounts: List<SavedGoogleAccount>,
    onSelectMenu: (MainMenu) -> Unit,
    onSaveAndTestApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestConnection: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onLockArchives: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var hasUserToggledApiBar by remember { mutableStateOf(false) }
    var apiBarExpanded by remember {
        mutableStateOf(
            lastConnectionStatus.contains("429") ||
                lastConnectionStatus.contains("404") ||
                lastConnectionStatus.contains("403") ||
                lastConnectionStatus.contains("ስህተት") ||
                lastConnectionStatus.contains("አልተቻለም")
        )
    }
    var draftApiKey by remember(userApiKey) { mutableStateOf(userApiKey) }
    var showKeyPlain by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(userApiKey, lastConnectionStatus) {
        val hasError = lastConnectionStatus.contains("429") ||
            lastConnectionStatus.contains("404") ||
            lastConnectionStatus.contains("403") ||
            lastConnectionStatus.contains("ስህተት") ||
            lastConnectionStatus.contains("አልተቻለም")
        if (hasError) {
            apiBarExpanded = true
        } else if (!hasUserToggledApiBar) {
            apiBarExpanded = userApiKey.isBlank()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dignified Judicial Banner Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ImperialGold.copy(alpha = 0.3f), RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_court_banner_1795642670390),
                        contentDescription = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianMidnight.copy(alpha = 0.92f),
                                        ObsidianMidnight.copy(alpha = 0.65f),
                                        ObsidianMidnight.copy(alpha = 0.30f)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_icon_crest_1795642669783),
                                contentDescription = "የፍርድ ቤት አርማ",
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, ImperialGold, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                            Column {
                                Text(
                                    text = "የኑህ ረዳት ዳኛ",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = ImperialGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት • $learnedCount ናሙናዎች",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (biometricLockEnabled) {
                                IconButton(
                                    onClick = onLockArchives,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("lock_archives_button")
                                ) {
                                    Icon(
                                        imageVector = if (isArchivesUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                        contentDescription = "ማህደርን ቆልፍ",
                                        tint = if (isArchivesUnlocked) EmeraldTeal else ImperialGold
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showAccountDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    Icons.Rounded.ManageAccounts,
                                    contentDescription = "Google መለያ ቀይር ወይም ውጣ",
                                    tint = MutedSlate
                                )
                            }
                        }
                    }
                }

                // Horizontally Scrollable Status, Notification & Settings Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(JudicialNavyDeep)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Current Google Account & Switcher Pill
                    val accountLabel = currentUserEmail.ifBlank { currentUserName }.ifBlank { "Google መለያ" }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ImperialGoldSoft)
                            .border(1.dp, ImperialGold.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable { showAccountDialog = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("google_account_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = ImperialGold, modifier = Modifier.size(16.dp))
                        Text(
                            text = accountLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = IvoryParchment,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Rounded.ExpandMore, contentDescription = "መለያ ቀይር", tint = ImperialGold, modifier = Modifier.size(16.dp))
                    }

                    // Firebase Cloud Sync Status Indicator Pill
                    val (syncBg, syncTint, syncIcon, syncText) = when {
                        isSyncing -> Quad(
                            RoyalSapphireContainer,
                            RoyalSapphire,
                            Icons.Rounded.CloudSync,
                            "Firebase Cloud • በማመሳሰል ላይ..."
                        )
                        !lastSyncError.isNullOrBlank() -> Quad(
                            WarmAmberContainer,
                            CrimsonCoral,
                            Icons.Rounded.ErrorOutline,
                            if (pendingSyncCount > 0) "Firebase Cloud • ስህተት ($pendingSyncCount)"
                            else "Firebase Cloud • ዳግም ሞክር"
                        )
                        !isOnline -> Quad(
                            WarmAmberContainer,
                            WarmAmber,
                            Icons.Rounded.CloudOff,
                            if (pendingSyncCount > 0) "ከመስመር ውጭ ($pendingSyncCount በመጠባበቅ)"
                            else "ከመስመር ውጭ (Local)"
                        )
                        pendingSyncCount > 0 -> Quad(
                            WarmAmberContainer,
                            WarmAmber,
                            Icons.Rounded.CloudSync,
                            "Firebase Cloud • በመጠባበቅ ($pendingSyncCount)"
                        )
                        cloudStatus.isConnected -> Quad(
                            EmeraldTealContainer,
                            EmeraldTeal,
                            Icons.Rounded.CloudDone,
                            if (cloudStatus.cloudCasesCount > 0) {
                                "Firebase Cloud • ተመሳስሏል (${cloudStatus.cloudCasesCount})"
                            } else {
                                "Firebase Cloud • ተመሳስሏል"
                            }
                        )
                        else -> Quad(
                            EmeraldTealContainer,
                            EmeraldTeal,
                            Icons.Rounded.CloudDone,
                            "Firebase Cloud • ዝግጁ"
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(syncBg)
                            .border(1.dp, syncTint.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable(onClick = onSyncNow)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("sync_status_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(syncIcon, contentDescription = null, tint = syncTint, modifier = Modifier.size(16.dp))
                        Text(syncText, style = MaterialTheme.typography.labelMedium, color = syncTint)
                    }

                    // API Key quick toggle pill
                    val hasUserKey = userApiKey.isNotBlank()
                    val keyTint = if (hasUserKey) EmeraldTeal else ImperialGold
                    val keyBg = if (hasUserKey) EmeraldTealContainer else ImperialGoldSoft
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(keyBg)
                            .border(1.dp, keyTint.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable {
                                hasUserToggledApiBar = true
                                apiBarExpanded = !apiBarExpanded
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("api_key_toggle_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = keyTint, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (hasUserKey) "Key: ${maskApiKey(userApiKey)}" else "API Key አስገባ",
                            style = MaterialTheme.typography.labelMedium,
                            color = keyTint
                        )
                        Icon(
                            imageVector = if (apiBarExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = keyTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Notification Permission Pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (hasNotificationPermission) EmeraldTealContainer else WarmAmberContainer)
                            .border(
                                1.dp,
                                (if (hasNotificationPermission) EmeraldTeal else WarmAmber).copy(alpha = 0.45f),
                                RoundedCornerShape(50)
                            )
                            .clickable(enabled = !hasNotificationPermission, onClick = onRequestNotificationPermission)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("notification_permission_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (hasNotificationPermission) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = "የማሳወቂያ ፈቃድ",
                            tint = if (hasNotificationPermission) EmeraldTeal else WarmAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasNotificationPermission) "ማሳወቂያ: ንቁ" else "ማሳወቂያ ፍቀድ",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasNotificationPermission) EmeraldTeal else WarmAmber
                        )
                    }

                    // Gemini AI Model & Settings Trigger
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(RoyalSapphireContainer)
                            .border(1.dp, RoyalSapphire.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable(onClick = onOpenSettings)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("ai_settings_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = RoyalSapphire,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${selectedModel.modelId} • ቅንብር",
                            style = MaterialTheme.typography.labelMedium,
                            color = IvoryParchment
                        )
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "የAI ቅንብሮች",
                            tint = ImperialGold,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Prominent Copy/Paste Gemini API Key Bar (collapsible, always accessible)
        AnimatedVisibility(visible = apiBarExpanded) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (userApiKey.isNotBlank()) EmeraldTeal.copy(alpha = 0.5f) else ImperialGold.copy(alpha = 0.5f),
                        RoundedCornerShape(18.dp)
                    ),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = ImperialGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Gemini API Key (Copy & Paste)",
                                style = MaterialTheme.typography.titleSmall,
                                color = ImperialGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = maskApiKey(userApiKey),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (userApiKey.isNotBlank()) EmeraldTeal else WarmAmber
                        )
                    }

                    Text(
                        text = "በAI Studio Emulator / Play Store ውስጥ ያለ API Key በነጻ Firebase AI ይሰራል። በስልክ ላይ Debug APK ከጫኑ ነጻውን የግል Gemini API Key ከaistudio.google.com/apikey ወስደው እዚህ Paste ያድርጉ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )

                    OutlinedTextField(
                        value = draftApiKey,
                        onValueChange = { draftApiKey = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input"),
                        label = { Text("የእርስዎ Gemini API Key (AIza...)") },
                        placeholder = { Text("AIza... እዚህ Paste ያድርጉ", color = MutedSlate) },
                        singleLine = true,
                        visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                        if (pasted.isNotEmpty()) {
                                            draftApiKey = pasted
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_api_key_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentPaste,
                                        contentDescription = "API Key ለጥፍ (Paste)",
                                        tint = EmeraldTeal
                                    )
                                }
                                IconButton(onClick = { showKeyPlain = !showKeyPlain }) {
                                    Icon(
                                        imageVector = if (showKeyPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "አሳይ/ደብቅ",
                                        tint = ImperialGold
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ImperialGold,
                            unfocusedBorderColor = JudicialBorder,
                            focusedLabelColor = ImperialGold,
                            unfocusedLabelColor = MutedSlate,
                            focusedTextColor = IvoryParchment,
                            unfocusedTextColor = IvoryParchment,
                            focusedContainerColor = JudicialNavyDeep,
                            unfocusedContainerColor = JudicialNavyDeep
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    draftApiKey = pasted
                                }
                            },
                            modifier = Modifier.testTag("paste_chip_button")
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ከClipboard ለጥፍ", color = EmeraldTeal, style = MaterialTheme.typography.labelMedium)
                        }

                        Button(
                            onClick = { onSaveAndTestApiKey(draftApiKey) },
                            enabled = !isTestingConnection,
                            modifier = Modifier.testTag("save_api_key_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ImperialGold,
                                contentColor = ObsidianMidnight
                            )
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = ObsidianMidnight,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("በመሞከር ላይ...")
                            } else {
                                Text("አስቀምጥ እና ሞክር", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = onTestConnection,
                            enabled = !isTestingConnection,
                            modifier = Modifier.testTag("quick_test_connection_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ግንኙነት ሞክር", color = EmeraldTeal, style = MaterialTheme.typography.labelMedium)
                        }

                        if (userApiKey.isNotBlank() || draftApiKey.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    draftApiKey = ""
                                    onClearApiKey()
                                },
                                modifier = Modifier.testTag("clear_api_key_button")
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "API Key አጽዳ", tint = CrimsonCoral)
                            }
                        }
                    }

                    Text(
                        text = "ሁኔታ: $lastConnectionStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lastConnectionStatus.startsWith("ተገናኝቷል")) EmeraldTeal else WarmAmber
                    )
                }
            }
        }

        if (!lastSyncError.isNullOrBlank()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CrimsonCoral.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = WarmAmberContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "የFirebase Cloud Firestore ማስታወሻ፦ $lastSyncError",
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonCoral,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onSyncNow) {
                        Text("አሁን ሞክር", color = ImperialGold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Scrollable Upper 2-Menu Bar (Strictly 2 Main Menus)
        TwoMenuNavigationStrip(
            activeMenu = activeMenu,
            isArchivesLocked = biometricLockEnabled && !isArchivesUnlocked,
            onSelectMenu = onSelectMenu,
            testTagPrefix = "top"
        )
    }

    if (showAccountDialog) {
        AccountSwitcherDialog(
            currentUserEmail = currentUserEmail,
            currentUserName = currentUserName,
            knownAccounts = knownAccounts,
            onSwitchAccount = {
                showAccountDialog = false
                onSwitchAccount()
            },
            onSignOut = {
                showAccountDialog = false
                onSignOut()
            },
            onDismiss = { showAccountDialog = false }
        )
    }
}

@Composable
private fun AccountSwitcherDialog(
    currentUserEmail: String,
    currentUserName: String,
    knownAccounts: List<SavedGoogleAccount>,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JudicialNavyCard,
        titleContentColor = ImperialGold,
        textContentColor = IvoryParchment,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.ManageAccounts, contentDescription = null, tint = ImperialGold)
                Text("የGoogle መለያዎች አስተዳደር", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JudicialNavyDeep),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(32.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("አሁን የገቡበት መለያ", style = MaterialTheme.typography.labelSmall, color = EmeraldTeal)
                            if (currentUserName.isNotBlank()) {
                                Text(currentUserName, style = MaterialTheme.typography.titleSmall, color = IvoryParchment)
                            }
                            Text(
                                currentUserEmail.ifBlank { "Google Account" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }
                }

                if (knownAccounts.isNotEmpty()) {
                    Text(
                        text = "ቀደም ሲል የተጠቀሙባቸው መለያዎች (${knownAccounts.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        color = ImperialGold
                    )
                    knownAccounts.forEach { acc ->
                        val isCurrent = acc.email.equals(currentUserEmail, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) ImperialGoldSoft else JudicialNavyDeep)
                                .border(
                                    1.dp,
                                    if (isCurrent) ImperialGold else JudicialBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSwitchAccount() }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.displayName.ifBlank { acc.email },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IvoryParchment,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (acc.email.isNotBlank()) {
                                    Text(acc.email, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                                }
                            }
                            Text(
                                text = if (isCurrent) "ንቁ" else "ቀይር",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) EmeraldTeal else ImperialGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Button(
                    onClick = onSwitchAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("switch_google_account_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ImperialGold,
                        contentColor = ObsidianMidnight
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ሌላ Google መለያ ቀይር / ጨምር", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_sign_out_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CrimsonCoral, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ከመለያው ውጣ (Sign Out)", color = CrimsonCoral, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("ዝጋ", color = ImperialGold, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun TwoMenuNavigationStrip(
    activeMenu: MainMenu,
    isArchivesLocked: Boolean = false,
    onSelectMenu: (MainMenu) -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MainMenu.entries.forEach { menu ->
            val selected = menu == activeMenu
            val accent = if (menu == MainMenu.WORKSPACE) ImperialGold else EmeraldTeal
            val icon = if (menu == MainMenu.WORKSPACE) Icons.Rounded.Gavel else Icons.Rounded.Archive
            val showLockBadge = menu == MainMenu.ARCHIVES && isArchivesLocked

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected) Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.24f), JudicialNavyElevated)
                        ) else Brush.horizontalGradient(
                            listOf(JudicialNavyCard, JudicialNavyCard)
                        )
                    )
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent else JudicialBorder,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelectMenu(menu) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("${testTagPrefix}_menu_${menu.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = menu.amharicTitle,
                    tint = if (selected) accent else MutedSlate,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = menu.amharicTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) IvoryParchment else MutedSlate,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (showLockBadge) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "በባዮሜትሪክ የተቆለፈ",
                                tint = ImperialGold,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = menu.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) accent else MutedSlate.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
fun ScrollableFooterMenuBar(
    activeMenu: MainMenu,
    isArchivesLocked: Boolean = false,
    onSelectMenu: (MainMenu) -> Unit,
    onScrollToTop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TwoMenuNavigationStrip(
            activeMenu = activeMenu,
            isArchivesLocked = isArchivesLocked,
            onSelectMenu = {
                onSelectMenu(it)
                onScrollToTop()
            },
            testTagPrefix = "bottom"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት • የዳኛ ኑህ ረዳት",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
            Spacer(Modifier.width(12.dp))
            OutlinedButton(
                onClick = onScrollToTop,
                modifier = Modifier.testTag("scroll_to_top_button")
            ) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = ImperialGold)
                Spacer(Modifier.width(4.dp))
                Text("ወደ ላይ (Top)", color = ImperialGold, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun ConnectionAndModelSettingsDialog(
    selectedModel: GeminiModelOption,
    userApiKey: String,
    biometricLockEnabled: Boolean,
    lastConnectionStatus: String,
    isTestingConnection: Boolean,
    cloudStatus: FirebaseCloudStatus,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    currentUserEmail: String,
    currentUserUid: String,
    onSelectModel: (GeminiModelOption) -> Unit,
    onSaveAndTestApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onTestConnection: () -> Unit,
    onVerifyCloudSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var draftKey by remember(userApiKey) { mutableStateOf(userApiKey) }
    var showKeyPlain by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JudicialNavyCard,
        titleContentColor = ImperialGold,
        textContentColor = IvoryParchment,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = EmeraldTeal)
                Text("Firebase Cloud፣ AI እና ደህንነት", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dedicated Firebase Cloud (Firestore) Status & Sync Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = JudicialNavyDeep),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.border(
                        1.dp,
                        if (cloudStatus.isConnected) EmeraldTeal.copy(alpha = 0.45f) else ImperialGold.copy(alpha = 0.45f),
                        RoundedCornerShape(14.dp)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (cloudStatus.isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = if (cloudStatus.isConnected) EmeraldTeal else ImperialGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Firebase Cloud (Cloud Firestore)",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (cloudStatus.isConnected) EmeraldTeal else ImperialGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (cloudStatus.isConnected) {
                                "ሁኔታ፦ ተገናኝቷል • የሰርቨር ፍጥነት ${cloudStatus.latencyMs}ms"
                            } else if (!cloudStatus.errorMessage.isNullOrBlank()) {
                                "ሁኔታ፦ ${cloudStatus.errorMessage}"
                            } else {
                                "ሁኔታ፦ Cloud Firestore ዝግጁ ነው — ለማረጋገጥ ከታች ይጫኑ"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cloudStatus.isConnected) EmeraldTeal else WarmAmber
                        )
                        Text(
                            text = "መለያ፦ ${currentUserEmail.ifBlank { currentUserUid.take(16) }} • DB: ${cloudStatus.databaseId.ifBlank { "default" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                        Text(
                            text = "በFirebase Cloud የተቀመጡ፦ ${cloudStatus.cloudCasesCount} መዝገቦች • ${cloudStatus.cloudChatsCount} ውይይቶች (በመጠባበቅ፦ $pendingSyncCount)",
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryParchment
                        )
                        Button(
                            onClick = onVerifyCloudSync,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_firebase_cloud_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalSapphire,
                                contentColor = IvoryParchment
                            )
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = IvoryParchment,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Firebase Cloud በማመሳሰል ላይ...")
                            } else {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Firebase Cloud ፈትሽ እና አመሳስል", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = JudicialNavyDeep),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "የግል Gemini API Key (403 / 429 ችግርን ለመፍታት)",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldTeal
                        )
                        Text(
                            text = "ንቁ ሁኔታ: ${maskApiKey(userApiKey)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )

                        OutlinedTextField(
                            value = draftKey,
                            onValueChange = { draftKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Gemini API Key") },
                            placeholder = { Text("AIza... እዚህ Paste ያድርጉ", color = MutedSlate) },
                            singleLine = true,
                            visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton(onClick = {
                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                        if (pasted.isNotEmpty()) draftKey = pasted
                                    }) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = EmeraldTeal)
                                    }
                                    IconButton(onClick = { showKeyPlain = !showKeyPlain }) {
                                        Icon(
                                            if (showKeyPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "አሳይ/ደብቅ",
                                            tint = ImperialGold
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ImperialGold,
                                unfocusedBorderColor = JudicialBorder,
                                focusedLabelColor = ImperialGold,
                                unfocusedLabelColor = MutedSlate,
                                focusedTextColor = IvoryParchment,
                                unfocusedTextColor = IvoryParchment,
                                focusedContainerColor = JudicialNavyCard,
                                unfocusedContainerColor = JudicialNavyCard
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onSaveAndTestApiKey(draftKey) },
                                enabled = !isTestingConnection,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ImperialGold,
                                    contentColor = ObsidianMidnight
                                )
                            ) {
                                Text("አስቀምጥ", fontWeight = FontWeight.Bold)
                            }
                            if (userApiKey.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        draftKey = ""
                                        onClearApiKey()
                                    }
                                ) {
                                    Text("አጽዳ", color = CrimsonCoral)
                                }
                            }
                        }

                        Text(
                            text = "የመጨረሻ ሙከራ: $lastConnectionStatus",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lastConnectionStatus.startsWith("ተገናኝቷል")) EmeraldTeal else ImperialGold
                        )

                        Button(
                            onClick = onTestConnection,
                            enabled = !isTestingConnection,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_connection_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldTeal,
                                contentColor = ObsidianMidnight
                            )
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = ObsidianMidnight,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("በመሞከር ላይ...")
                            } else {
                                Text("ግንኙነት ሞክር (Test Connection)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Model Selector
                Text(
                    text = "የAI ሞዴል ምርጫ (503 / 429 Fallback ንቁ ነው)",
                    style = MaterialTheme.typography.labelLarge,
                    color = ImperialGold
                )
                GeminiModelOption.entries.forEach { opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (opt == selectedModel) ImperialGoldSoft else JudicialNavyDeep)
                            .border(
                                1.dp,
                                if (opt == selectedModel) ImperialGold else JudicialBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectModel(opt) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = opt == selectedModel,
                            onClick = { onSelectModel(opt) },
                            colors = RadioButtonDefaults.colors(selectedColor = ImperialGold)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(opt.amharicLabel, style = MaterialTheme.typography.titleSmall, color = IvoryParchment)
                            Text(opt.subtitle, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                        }
                    }
                }

                // Biometric toggle specifically for Archives menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(JudicialNavyDeep)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("የማህደር (Archives) ባዮሜትሪክ ቁልፍ", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "የማህደር ሜኑን ሲከፍቱ የጣት አሻራ/PIN ይጠይቃል",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                    }
                    Switch(
                        checked = biometricLockEnabled,
                        onCheckedChange = onToggleBiometric,
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianMidnight, checkedTrackColor = EmeraldTeal)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("ዝጋ", color = ImperialGold, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
