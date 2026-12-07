package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.onChooseFromAllGoogleAccountsClicked
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.local.SavedGoogleAccount
import com.example.ui.theme.CrimsonCoral
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.ImperialGold
import com.example.ui.theme.IvoryParchment
import com.example.ui.theme.JudicialBorder
import com.example.ui.theme.JudicialNavyCard
import com.example.ui.theme.JudicialNavyDeep
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianMidnight
import com.example.ui.theme.RoyalSapphire
import com.example.util.BiometricCapability

@Composable
fun BiometricLockScreen(
    capability: BiometricCapability,
    errorMessage: String?,
    onRequestBiometric: () -> Unit,
    onContinueWithoutBiometric: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ObsidianMidnight, JudicialNavyDeep, ObsidianMidnight)
                )
            )
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .border(1.dp, ImperialGold.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_icon_crest_1795642669783),
                    contentDescription = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት አርማ",
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .border(2.dp, ImperialGold, CircleShape),
                    contentScale = ContentScale.Crop
                )

                Text(
                    text = "የኑህ ረዳት ዳኛ",
                    style = MaterialTheme.typography.displaySmall,
                    color = ImperialGold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "በሐረሪ ክልል ከፍተኛ ፍርድ ቤት",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldTeal,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "ሚስጥራዊ የፍርድ ቤት መዝገቦችንና ረቂቅ ውሳኔዎችን ለመጠበቅ እባክዎ የጣት አሻራ ወይም የመሳሪያ ማለፊያ ቁልፍ ያረጋግጡ።",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            .testTag("biometric_unlock_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ImperialGold,
                            contentColor = ObsidianMidnight
                        )
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text("በባዮሜትሪክ ክፈት (Unlock)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = "በዚህ መሳሪያ ላይ ባዮሜትሪክ ወይም የስልክ መቆለፊያ ስላልተዘጋጀ በቀጥታ መግባት ይችላሉ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = onContinueWithoutBiometric,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("biometric_fallback_button")
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = EmeraldTeal)
                        Spacer(Modifier.size(8.dp))
                        Text("ወደ መተግበሪያው ግባ", color = IvoryParchment)
                    }
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    knownAccounts: List<SavedGoogleAccount> = emptyList(),
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun launchPrimaryGoogleSignIn(clearFirst: Boolean) {
        errorMessage = null
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
            },
            clearPreviousCredentialFirst = clearFirst
        )
    }

    fun launchAllAccountsChooser() {
        errorMessage = null
        isLoading = true
        onChooseFromAllGoogleAccountsClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ObsidianMidnight, JudicialNavyDeep, ObsidianMidnight)
                )
            )
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .border(1.dp, JudicialBorder, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = JudicialNavyCard)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_court_banner_1795642670390),
                        contentDescription = "የፍርድ ቤት ችሎት ምስል",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ObsidianMidnight.copy(alpha = 0.15f),
                                        JudicialNavyCard.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "የኑህ ረዳት ዳኛ",
                            style = MaterialTheme.typography.displaySmall,
                            color = ImperialGold
                        )
                        Text(
                            text = "በሐረሪ ክልል ከፍተኛ ፍርድ ቤት የዳኝነት AI ረዳት",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldTeal
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FeatureHighlightRow(
                        icon = Icons.Rounded.Gavel,
                        tint = ImperialGold,
                        text = "በዳኛ ኑህ የአጻጻፍ ስልት እና 3 ኦፊሴላዊ አብነቶች መሰረት ፍርድና ብይን ማዘጋጀት"
                    )
                    FeatureHighlightRow(
                        icon = Icons.Rounded.VerifiedUser,
                        tint = RoyalSapphire,
                        text = "የከሳሽና የተከሳሽ ፎቶዎችን በGemini Vision ማንበብ፣ ጭብጥ መያዝና ከማህደር መማር"
                    )

                    if (knownAccounts.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(JudicialNavyDeep)
                                .border(1.dp, EmeraldTeal.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "በዚህ ስልክ ላይ የገቡ የGoogle መለያዎች (${knownAccounts.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldTeal,
                                fontWeight = FontWeight.Bold
                            )
                            knownAccounts.forEach { acc ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(JudicialNavyCard)
                                        .border(1.dp, JudicialBorder, RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isLoading) { launchAllAccountsChooser() }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        tint = ImperialGold,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = acc.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = IvoryParchment,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = acc.email,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedSlate,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "ይግቡ",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldTeal,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonCoral,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    Button(
                        onClick = { launchPrimaryGoogleSignIn(clearFirst = false) },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("google_sign_in_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ImperialGold,
                            contentColor = ObsidianMidnight
                        )
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = ObsidianMidnight,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Text(
                                text = "በGoogle መለያ ይግቡ (Sign in with Google)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { launchAllAccountsChooser() },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_multi_account_button")
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ከብዙ Google መለያዎች ይምረጡ (Choose Any Account)",
                            color = EmeraldTeal,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = { launchPrimaryGoogleSignIn(clearFirst = true) },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("google_add_account_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = ImperialGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ሌላ / አዲስ Google መለያ ያክሉ (Use Another Account)",
                            color = ImperialGold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Text(
                        text = "እያንዳንዱ Google መለያ የራሱ የተለየ መዝገብ፣ ማህደር እና የCloud Sync አለው።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    text: String
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(JudicialNavyDeep, RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = IvoryParchment
        )
    }
}
