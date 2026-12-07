package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiJudicialService
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOut
import com.example.data.local.JudicialDatabase
import com.example.data.local.JudicialPreferences
import com.example.data.repository.JudicialRepository
import com.example.model.JudicialCase
import com.example.model.MainMenu
import com.example.model.SourceKind
import com.example.ui.JudicialViewModel
import com.example.ui.components.ConnectionAndModelSettingsDialog
import com.example.ui.components.ScrollableFooterMenuBar
import com.example.ui.components.ScrollableTopJudicialHeader
import com.example.ui.screens.ArchivesBiometricGateCard
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.JudicialNavyDeep
import com.example.ui.theme.NuhJudicialTheme
import com.example.ui.theme.ObsidianMidnight
import com.example.util.BiometricAuthHelper
import com.example.util.BiometricCapability
import com.example.util.JudicialNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianMidnight.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianMidnight.toArgb())
        )

        setContent {
            NuhJudicialTheme {
                RootJudicialApp(activity = this)
            }
        }
    }
}

@Composable
private fun RootJudicialApp(activity: FragmentActivity) {
    AuthGatedNavigation(activity = activity)
}

@Composable
private fun AuthGatedNavigation(activity: FragmentActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val prefs = remember(context) { JudicialPreferences(context.applicationContext) }
    val knownAccounts by prefs.knownGoogleAccounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var skipAutoSignIn by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(skipAutoSignIn) {
        if (auth.currentUser == null && !skipAutoSignIn) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { skipAutoSignIn = false },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            knownAccounts = knownAccounts,
            onAuthSuccess = { skipAutoSignIn = false }
        )
    } else {
        val uid = user.uid
        val email = user.email.orEmpty()
        val displayName = user.displayName.orEmpty()

        LaunchedEffect(uid, email, displayName) {
            prefs.recordSignedInAccount(uid = uid, email = email, displayName = displayName)
        }

        key(uid) {
            AuthenticatedJudicialShell(
                activity = activity,
                currentUserId = uid,
                currentUserEmail = email,
                currentUserName = displayName,
                onSwitchAccount = {
                    skipAutoSignIn = true
                    signOut(credentialManager = credentialManager, scope = scope)
                },
                onSignOut = {
                    skipAutoSignIn = true
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedJudicialShell(
    activity: FragmentActivity,
    currentUserId: String,
    currentUserEmail: String,
    currentUserName: String,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val viewModel: JudicialViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val roomDb = JudicialDatabase.getInstance(app)
                val prefs = JudicialPreferences(app)
                val repo = JudicialRepository(
                    dao = roomDb.judicialDao(),
                    db = firestore,
                    prefs = prefs,
                    appContext = app.applicationContext
                )
                JudicialViewModel(
                    repository = repo,
                    prefs = prefs,
                    geminiService = GeminiJudicialService(),
                    appContext = app.applicationContext,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val context = LocalContext.current
    val activeMenu by viewModel.activeMenu.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspace.collectAsStateWithLifecycle()
    val archivesState by viewModel.archives.collectAsStateWithLifecycle()
    val filteredArchives by viewModel.filteredArchivedCases.collectAsStateWithLifecycle()
    val allCases by viewModel.allCases.collectAsStateWithLifecycle()
    val refinements by viewModel.activeCaseRefinements.collectAsStateWithLifecycle()
    val companionChats by viewModel.companionChats.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val userApiKey by viewModel.userApiKey.collectAsStateWithLifecycle()
    val biometricEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingNow.collectAsStateWithLifecycle()
    val cloudStatus by viewModel.cloudStatus.collectAsStateWithLifecycle()
    val knownAccounts by viewModel.knownAccounts.collectAsStateWithLifecycle()
    val learnedCount by viewModel.learnedStyleCount.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsModal.collectAsStateWithLifecycle()
    val isTestingConnection by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val lastConnectionStatus by viewModel.lastConnectionStatus.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val mainScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    // Android 13+ Runtime Notification Permission for AI work completion alerts
    var hasNotificationPermission by remember {
        mutableStateOf(JudicialNotificationHelper.hasNotificationPermission(context))
    }
    var askedNotificationOnce by rememberSaveable { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || JudicialNotificationHelper.hasNotificationPermission(context)
        scope.launch {
            snackbarHostState.showSnackbar(
                if (hasNotificationPermission) {
                    "የማሳወቂያ ፈቃድ ተሰጥቷል፤ Gemini ስራውን ሲጨርስ ያሳውቅዎታል።"
                } else {
                    "የማሳወቂያ ፈቃድ አልተሰጠም፤ ከላይ 'ማሳወቂያ ፍቀድ' በመጫን መፍቀድ ይችላሉ።"
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission &&
            !askedNotificationOnce
        ) {
            askedNotificationOnce = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Biometric Lock specifically protecting the Archives menu
    val biometricCapability = remember(activity) { BiometricAuthHelper.checkCapability(activity) }
    var isArchivesUnlocked by remember { mutableStateOf(false) }
    var archivesBiometricError by remember { mutableStateOf<String?>(null) }

    fun triggerArchivesBiometric() {
        archivesBiometricError = null
        if (biometricCapability == BiometricCapability.READY) {
            BiometricAuthHelper.authenticate(
                activity = activity,
                onSuccess = {
                    archivesBiometricError = null
                    isArchivesUnlocked = true
                },
                onError = { err ->
                    archivesBiometricError = err
                }
            )
        } else {
            isArchivesUnlocked = true
        }
    }

    fun selectMenuWithArchivesBiometric(menu: MainMenu) {
        viewModel.selectMenu(menu)
        if (menu == MainMenu.ARCHIVES && biometricEnabled && !isArchivesUnlocked) {
            if (biometricCapability == BiometricCapability.READY) {
                triggerArchivesBiometric()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (activeMenu == MainMenu.ARCHIVES) {
        BackHandler {
            viewModel.selectMenu(MainMenu.WORKSPACE)
        }
    }

    // Use WindowInsets.systemBars in Scaffold + imePadding() on the scrollable Box
    // so keyboard opening shrinks the scrollable viewport cleanly without double-insets,
    // keeping typed text always visible and allowing full scrolling of top & bottom menus.
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianMidnight,
        contentWindowInsets = WindowInsets.systemBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ObsidianMidnight, JudicialNavyDeep, ObsidianMidnight)
                    )
                )
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            // Single Unified Full-Scrollable Column (upper menu, API key bar, content, and lower menu all scroll!)
            Column(
                modifier = Modifier
                    .widthIn(max = 1180.dp)
                    .fillMaxWidth()
                    .verticalScroll(mainScrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScrollableTopJudicialHeader(
                    activeMenu = activeMenu,
                    selectedModel = selectedModel,
                    userApiKey = userApiKey,
                    lastConnectionStatus = lastConnectionStatus,
                    isTestingConnection = isTestingConnection,
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncCount,
                    lastSyncError = lastSyncError,
                    isSyncing = isSyncing,
                    cloudStatus = cloudStatus,
                    learnedCount = learnedCount,
                    hasNotificationPermission = hasNotificationPermission,
                    biometricLockEnabled = biometricEnabled,
                    isArchivesUnlocked = isArchivesUnlocked,
                    currentUserEmail = currentUserEmail,
                    currentUserName = currentUserName,
                    knownAccounts = knownAccounts,
                    onSelectMenu = ::selectMenuWithArchivesBiometric,
                    onSaveAndTestApiKey = viewModel::saveAndTestApiKey,
                    onClearApiKey = viewModel::clearUserApiKey,
                    onTestConnection = viewModel::testGeminiConnection,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenSettings = { viewModel.toggleSettingsModal(true) },
                    onSyncNow = { viewModel.syncPendingNow(silent = false) },
                    onLockArchives = {
                        isArchivesUnlocked = false
                        archivesBiometricError = null
                        scope.launch {
                            snackbarHostState.showSnackbar("የማህደር (Archives) ሜኑ በባዮሜትሪክ ተቆልፏል።")
                        }
                    },
                    onSwitchAccount = onSwitchAccount,
                    onSignOut = onSignOut
                )

                when (activeMenu) {
                    MainMenu.WORKSPACE -> {
                        WorkspaceScreen(
                            state = workspaceState,
                            refinements = refinements,
                            companionChats = companionChats,
                            archivedCount = allCases.size,
                            liveVoiceState = liveVoiceState,
                            onCaseNumberChange = viewModel::updateCaseNumber,
                            onDateChange = viewModel::updateEthiopianDate,
                            onCaseTypeChange = viewModel::updateCaseType,
                            onJudgesChange = viewModel::updateJudges,
                            onToggleCoJudge = viewModel::toggleCoJudge,
                            onPlaintiffNotesChange = viewModel::updatePlaintiffNotes,
                            onDefendantNotesChange = viewModel::updateDefendantNotes,
                            onAddPlaintiffPhotos = viewModel::addPlaintiffPhotos,
                            onRemovePlaintiffPhoto = viewModel::removePlaintiffPhoto,
                            onAddDefendantPhotos = viewModel::addDefendantPhotos,
                            onRemoveDefendantPhoto = viewModel::removeDefendantPhoto,
                            onAddPlaintiffDocs = viewModel::addPlaintiffDocuments,
                            onRemovePlaintiffDoc = viewModel::removePlaintiffDocument,
                            onAddDefendantDocs = viewModel::addDefendantDocuments,
                            onRemoveDefendantDoc = viewModel::removeDefendantDocument,
                            onAnalyzeDoc = viewModel::analyzeAttachedDocument,
                            onToggleRecordAudio = viewModel::toggleAudioRecording,
                            onTranscribeAudioUri = viewModel::transcribeSelectedAudioUri,
                            onSummarizeArguments = viewModel::summarizePleadings,
                            onSummarizedPlaintiffChange = viewModel::updateSummarizedPlaintiff,
                            onSummarizedDefendantChange = viewModel::updateSummarizedDefendant,
                            onSummarizedIssuesChange = viewModel::updateSummarizedIssues,
                            onApproveAndGenerateDraft = viewModel::approveAndGenerateDraft,
                            onNewCase = viewModel::startNewCaseWorkspace,
                            onDraftTextChange = viewModel::updateDraftTextManually,
                            onSaveDraftEdits = viewModel::saveCurrentDraftEdits,
                            onExportActivePdf = {
                                val current = allCases.firstOrNull { it.id == workspaceState.activeCaseId }
                                    ?: JudicialCase(
                                        id = workspaceState.activeCaseId ?: "preview",
                                        userId = currentUserId,
                                        caseNumber = workspaceState.caseNumber.ifBlank { "ረቂቅ" },
                                        ethiopianDate = workspaceState.ethiopianDate,
                                        caseType = workspaceState.caseType,
                                        judges = workspaceState.judges,
                                        plaintiffSummary = workspaceState.plaintiffNotes,
                                        defendantSummary = workspaceState.defendantNotes,
                                        draftContent = workspaceState.draftText,
                                        qualityGrade = workspaceState.qualityGrade,
                                        sourceKind = SourceKind.AI_DRAFTED
                                    )
                                viewModel.exportLockedPdf(current, shareOnly = false)
                            },
                            onGradeDraft = viewModel::gradeActiveDraft,
                            onRefinementInputChange = viewModel::updateRefinementInput,
                            onSendRefinement = viewModel::submitRefinementInstruction,
                            onToggleCompanion = viewModel::toggleCompanionSheet,
                            onCompanionInputChange = viewModel::updateCompanionInput,
                            onSendCompanion = viewModel::sendCompanionMessage,
                            onClearCompanion = viewModel::clearCompanionChat,
                            onToggleGoogleSearch = viewModel::toggleCompanionGoogleSearch,
                            onSelectLiveMode = viewModel::setLiveVoiceMode,
                            onSelectTranslationPair = viewModel::setLiveTranslationPair,
                            onToggleLiveSession = viewModel::toggleLiveVoiceSession,
                            onClearLiveTranscripts = viewModel::clearLiveTranscripts,
                            onNotifyCopied = {
                                scope.launch { snackbarHostState.showSnackbar("ረቂቁ ወደ Clipboard ተቀድቷል።") }
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    MainMenu.ARCHIVES -> {
                        if (biometricEnabled && !isArchivesUnlocked) {
                            ArchivesBiometricGateCard(
                                capability = biometricCapability,
                                errorMessage = archivesBiometricError,
                                onRequestBiometric = { triggerArchivesBiometric() },
                                onContinueWithoutBiometric = { isArchivesUnlocked = true }
                            )
                        } else {
                            ArchivesScreen(
                                archivesState = archivesState,
                                filteredCases = filteredArchives,
                                learnedStyleCount = learnedCount,
                                cloudStatus = cloudStatus,
                                pendingSyncCount = pendingSyncCount,
                                isSyncing = isSyncing,
                                onSyncCloudNow = { viewModel.syncPendingNow(silent = false) },
                                onSearchChange = viewModel::updateArchiveSearch,
                                onFilterTypeChange = viewModel::updateArchiveFilterType,
                                onDefaultImportTypeChange = viewModel::updateDefaultImportType,
                                onImportFiles = viewModel::importPastDecisionFiles,
                                onPastePastJudgment = viewModel::pastePastJudgment,
                                onOpenInWorkspace = viewModel::openArchivedCaseInWorkspace,
                                onExportPdf = { item, share -> viewModel.exportLockedPdf(item, share) },
                                onUpdateGrade = viewModel::updateArchivedCaseGrade,
                                onDeleteCase = viewModel::deleteArchivedCase
                            )
                        }
                    }
                }

                // Scrollable Lower 2-Menu Bar
                ScrollableFooterMenuBar(
                    activeMenu = activeMenu,
                    isArchivesLocked = biometricEnabled && !isArchivesUnlocked,
                    onSelectMenu = ::selectMenuWithArchivesBiometric,
                    onScrollToTop = {
                        scope.launch { mainScrollState.animateScrollTo(0) }
                    }
                )
            }
        }
    }

    if (showSettings) {
        ConnectionAndModelSettingsDialog(
            selectedModel = selectedModel,
            userApiKey = userApiKey,
            biometricLockEnabled = biometricEnabled,
            lastConnectionStatus = lastConnectionStatus,
            isTestingConnection = isTestingConnection,
            cloudStatus = cloudStatus,
            pendingSyncCount = pendingSyncCount,
            isSyncing = isSyncing,
            currentUserEmail = currentUserEmail,
            currentUserUid = currentUserId,
            onSelectModel = viewModel::setSelectedModel,
            onSaveAndTestApiKey = viewModel::saveAndTestApiKey,
            onClearApiKey = viewModel::clearUserApiKey,
            onToggleBiometric = { enabled ->
                viewModel.setBiometricLockEnabled(enabled)
                if (!enabled) {
                    isArchivesUnlocked = true
                }
            },
            onTestConnection = viewModel::testGeminiConnection,
            onVerifyCloudSync = { viewModel.syncPendingNow(silent = false) },
            onDismiss = { viewModel.toggleSettingsModal(false) }
        )
    }
}
