package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.isGuestModeEnabled
import com.example.auth.onGoogleSignInClicked
import com.example.auth.setGuestModeEnabled
import com.example.auth.signOutUser
import com.example.data.CooperativeAccount
import com.example.data.GuestLocalRepository
import com.example.data.KoperasiRepository
import com.example.data.ReceiptOcrRepository
import com.example.data.SavingsType
import com.example.data.TransactionSource
import com.example.data.configureAppCheck
import com.example.ui.MainViewModel
import com.example.ui.UiState
import com.example.ui.components.BackupRestoreDialog
import com.example.ui.components.UpdateAndChangelogDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PassbookScreen
import com.example.ui.screens.ScanReceiptScreen
import com.example.ui.theme.BukuKoperasiTheme
import com.example.update.GitHubUpdateRepository
import com.example.update.UpdateCheckResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(val label: String) {
    DASHBOARD("Rekening"),
    SCAN("Scan Struk"),
    PASSBOOK("Buku Kas")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            BukuKoperasiTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    var currentUser by remember {
        mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull())
    }
    var isGuestMode by remember {
        mutableStateOf(currentUser == null && isGuestModeEnabled(context))
    }
    var skipAutoSignInOnce by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val firebaseAuth = runCatching { Firebase.auth }.getOrNull()
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                val user = auth.currentUser
                currentUser = user
                if (user != null) {
                    setGuestModeEnabled(context, false)
                    isGuestMode = false
                    skipAutoSignInOnce = false
                }
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    when {
        user != null -> {
            val uid = user.uid
            val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Pemilik Rekening"
            key(uid) {
                AuthenticatedKoperasiApp(
                    currentUserId = uid,
                    memberDisplayName = displayName,
                    isGuestMode = false,
                    onExitSession = {
                        skipAutoSignInOnce = true
                    },
                    onGoogleAuthSuccess = {
                        currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                        setGuestModeEnabled(context, false)
                        isGuestMode = false
                    }
                )
            }
        }

        isGuestMode -> {
            key(GuestLocalRepository.GUEST_USER_ID) {
                AuthenticatedKoperasiApp(
                    currentUserId = GuestLocalRepository.GUEST_USER_ID,
                    memberDisplayName = GuestLocalRepository.DEFAULT_GUEST_DISPLAY_NAME,
                    isGuestMode = true,
                    onExitSession = {
                        setGuestModeEnabled(context, false)
                        isGuestMode = false
                        skipAutoSignInOnce = true
                    },
                    onGoogleAuthSuccess = {
                        setGuestModeEnabled(context, false)
                        isGuestMode = false
                        skipAutoSignInOnce = false
                        currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                    }
                )
            }
        }

        else -> {
            AuthScreen(
                autoSignInEnabled = !skipAutoSignInOnce,
                onAuthSuccess = {
                    setGuestModeEnabled(context, false)
                    isGuestMode = false
                    skipAutoSignInOnce = false
                    currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                },
                onContinueAsGuest = {
                    setGuestModeEnabled(context, true)
                    isGuestMode = true
                    Toast.makeText(
                        context.applicationContext,
                        "Masuk sebagai Tamu. Data disimpan lokal di HP.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedKoperasiApp(
    currentUserId: String,
    memberDisplayName: String,
    isGuestMode: Boolean,
    onExitSession: () -> Unit,
    onGoogleAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLinkingGoogle by remember { mutableStateOf(false) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dataSource = if (isGuestMode) {
                    GuestLocalRepository(app)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    // Keep Firestore offline by default; user explicitly triggers cloud sync/backup/restore
                    runCatching { db.disableNetwork() }
                    KoperasiRepository(db = db, appContext = app)
                }
                MainViewModel(
                    appContext = app,
                    repository = dataSource,
                    ocrRepository = ReceiptOcrRepository(),
                    updateRepository = GitHubUpdateRepository(app),
                    currentUserId = currentUserId,
                    memberDisplayName = memberDisplayName,
                    isGuestMode = isGuestMode
                )
            }
        }
    )

    val triggerGoogleSignInFromGuest: () -> Unit = {
        if (!isLinkingGoogle) {
            isLinkingGoogle = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLinkingGoogle = false
                    Toast.makeText(
                        context.applicationContext,
                        "Berhasil masuk dengan akun Google.",
                        Toast.LENGTH_SHORT
                    ).show()
                    onGoogleAuthSuccess()
                },
                onAuthError = { msg ->
                    isLinkingGoogle = false
                    val firstLine = msg.lineSequence().firstOrNull().orEmpty()
                        .ifBlank { "Gagal masuk dengan Google." }
                    Toast.makeText(context.applicationContext, firstLine, Toast.LENGTH_LONG).show()
                },
                scope = scope,
                onAuthCancelled = {
                    isLinkingGoogle = false
                    Toast.makeText(
                        context.applicationContext,
                        "Login Google dibatalkan.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    val cooperativesState by viewModel.cooperativesState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val ocrState by viewModel.ocrState.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val hideBalances by viewModel.hideBalances.collectAsStateWithLifecycle()
    val configuredRepo by viewModel.configuredRepo.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val updateResult by viewModel.updateResult.collectAsStateWithLifecycle()
    val hasUnseenWhatsNew by viewModel.hasUnseenWhatsNew.collectAsStateWithLifecycle()
    val skippedVersion by viewModel.skippedVersion.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val isCloudSyncBusy by viewModel.isCloudSyncBusy.collectAsStateWithLifecycle()
    val hasPendingCloudWrites by viewModel.hasPendingCloudWrites.collectAsStateWithLifecycle()
    val lastCloudSyncEpochMs by viewModel.lastCloudSyncEpochMs.collectAsStateWithLifecycle()
    val pendingRestorePreview by viewModel.pendingRestorePreview.collectAsStateWithLifecycle()
    val backupFeedback by viewModel.backupFeedback.collectAsStateWithLifecycle()
    val guestMigrationSummary by viewModel.guestMigrationSummary.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var scanPreselectedAccountId by remember { mutableStateOf<String?>(null) }
    var scanInitialManualMode by remember { mutableStateOf(false) }
    var scanOpenedFromPassbook by remember { mutableStateOf(false) }
    var scanSessionKey by remember { mutableStateOf(0) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var autoPromptedVersion by remember { mutableStateOf<String?>(null) }

    val openScanScreen: (manualMode: Boolean, accountId: String?, fromPassbook: Boolean) -> Unit =
        { manualMode, accountId, fromPassbook ->
            viewModel.resetOcrState()
            scanInitialManualMode = manualMode
            scanPreselectedAccountId = accountId
            scanOpenedFromPassbook = fromPassbook
            scanSessionKey++
            activeTab = AppTab.SCAN
        }

    LaunchedEffect(activeTab) {
        if (activeTab != AppTab.SCAN) {
            viewModel.resetOcrState()
        }
    }

    val availableRelease = (updateResult as? UpdateCheckResult.UpdateAvailable)
        ?.release
        ?.takeIf { it.versionName != skippedVersion }

    LaunchedEffect(availableRelease?.versionName) {
        val newVersion = availableRelease?.versionName
        if (newVersion != null && autoPromptedVersion != newVersion) {
            autoPromptedVersion = newVersion
            showUpdateDialog = true
        }
    }

    var activeToast by remember { mutableStateOf<Toast?>(null) }

    LaunchedEffect(statusToast?.id) {
        val event = statusToast
        if (event != null) {
            activeToast?.cancel()
            val duration = if (event.isLong || event.message.length > 60) {
                Toast.LENGTH_LONG
            } else {
                Toast.LENGTH_SHORT
            }
            activeToast = Toast.makeText(context.applicationContext, event.message, duration).also {
                it.show()
            }
            viewModel.clearStatusToast()
        }
    }

    val cooperatives: List<CooperativeAccount> =
        (cooperativesState as? UiState.Success)?.data ?: emptyList()
    val transactions =
        (transactionsState as? UiState.Success)?.data ?: emptyList()

    if (activeTab != AppTab.DASHBOARD) {
        BackHandler {
            if (activeTab == AppTab.SCAN && scanOpenedFromPassbook) {
                scanOpenedFromPassbook = false
                activeTab = AppTab.PASSBOOK
            } else {
                activeTab = AppTab.DASHBOARD
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == AppTab.SCAN) {
                                        if (activeTab != AppTab.SCAN) {
                                            openScanScreen(false, null, false)
                                        }
                                    } else {
                                        activeTab = tab
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                        header = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.logo_koperasi_tingwe),
                                    contentDescription = "Logo Buku Koperasi",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = "Tabungan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        if (tab == AppTab.SCAN) {
                                            if (activeTab != AppTab.SCAN) {
                                                openScanScreen(false, null, false)
                                            }
                                        } else {
                                            activeTab = tab
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (activeTab) {
                        AppTab.DASHBOARD -> {
                            DashboardScreen(
                                cooperativesState = cooperativesState,
                                transactionsState = transactionsState,
                                memberDisplayName = memberDisplayName,
                                hideBalances = hideBalances,
                                isSaving = isSaving,
                                onToggleHideBalances = viewModel::toggleHideBalances,
                                onOpenPassbook = { accountId ->
                                    selectedAccountId = accountId
                                    activeTab = AppTab.PASSBOOK
                                },
                                onNavigateToScan = { manualMode ->
                                    openScanScreen(manualMode, null, false)
                                },
                                onAddAccount = { name, number, owner, address, color, initialBal ->
                                    viewModel.addAccount(
                                        name = name,
                                        accountNumber = number,
                                        ownerName = owner,
                                        address = address,
                                        themeColor = color,
                                        initialBalance = initialBal
                                    )
                                },
                                onUpdateAccount = { accountId, name, number, owner, address, color ->
                                    viewModel.updateAccount(
                                        accountId = accountId,
                                        name = name,
                                        accountNumber = number,
                                        ownerName = owner,
                                        address = address,
                                        themeColor = color
                                    )
                                },
                                onDeleteAccount = { account ->
                                    viewModel.deleteAccount(account) {
                                        if (selectedAccountId == account.id) {
                                            selectedAccountId = null
                                        }
                                    }
                                },
                                onDeleteAllSampleData = {
                                    viewModel.deleteAllSampleData {
                                        if (cooperatives.firstOrNull { it.id == selectedAccountId }?.isSampleAccount == true) {
                                            selectedAccountId = null
                                        }
                                    }
                                },
                                onLoadSampleData = viewModel::loadSampleDataManually,
                                onUpdateTransaction = { acc, orig, dateMs, dir, amount, desc, sandi ->
                                    viewModel.updateTransaction(
                                        account = acc,
                                        originalTransaction = orig,
                                        newDateEpochMs = dateMs,
                                        newDirection = dir,
                                        newAmount = amount,
                                        newDescription = desc,
                                        newSandiCode = sandi
                                    )
                                },
                                onToggleTransactionVerified = viewModel::toggleTransactionVerified,
                                onDeleteTransaction = { acc, tx ->
                                    viewModel.deleteTransaction(acc, tx)
                                },
                                availableUpdate = availableRelease,
                                hasUnseenWhatsNew = hasUnseenWhatsNew,
                                hasPendingCloudWrites = hasPendingCloudWrites,
                                isCloudSyncBusy = isCloudSyncBusy,
                                isGuestMode = isGuestMode,
                                isSigningInWithGoogle = isLinkingGoogle,
                                onSignInWithGoogle = triggerGoogleSignInFromGuest,
                                onOpenUpdateDialog = {
                                    viewModel.markWhatsNewSeen()
                                    showUpdateDialog = true
                                },
                                onOpenBackupDialog = {
                                    viewModel.clearBackupFeedback()
                                    viewModel.clearRestorePreview()
                                    showBackupDialog = true
                                },
                                onRestoreFromCloud = {
                                    viewModel.restoreFromCloud {
                                        selectedAccountId = null
                                    }
                                },
                                onSignOut = {
                                    if (isGuestMode) {
                                        onExitSession()
                                    } else {
                                        onExitSession()
                                        signOutUser(credentialManager = credentialManager, scope = scope)
                                    }
                                }
                            )
                        }

                        AppTab.SCAN -> {
                            key(scanSessionKey) {
                                ScanReceiptScreen(
                                    cooperatives = cooperatives,
                                    preselectedAccountId = scanPreselectedAccountId,
                                    initialManualMode = scanInitialManualMode,
                                    ocrState = ocrState,
                                    isSaving = isSaving,
                                    onBack = if (scanOpenedFromPassbook) {
                                        {
                                            viewModel.resetOcrState()
                                            scanOpenedFromPassbook = false
                                            activeTab = AppTab.PASSBOOK
                                        }
                                    } else {
                                        null
                                    },
                                    onScanBitmap = viewModel::scanReceiptBitmap,
                                    onResetOcr = viewModel::resetOcrState,
                                    onSaveTransaction = { acc, dateMs, sandi, desc, type, dir, amount, src, uri, summary, onSaved ->
                                        viewModel.recordTransaction(
                                            account = acc,
                                            transactionDateEpochMs = dateMs,
                                            sandiCode = sandi,
                                            description = desc,
                                            savingsType = type,
                                            direction = dir,
                                            amount = amount,
                                            source = src,
                                            receiptImageLocalUri = uri,
                                            ocrSummary = summary,
                                            onSuccess = {
                                                onSaved()
                                                viewModel.resetOcrState()
                                                selectedAccountId = acc.id
                                                scanOpenedFromPassbook = false
                                                activeTab = AppTab.PASSBOOK
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        AppTab.PASSBOOK -> {
                            PassbookScreen(
                                cooperatives = cooperatives,
                                allTransactions = transactions,
                                selectedCoopId = selectedAccountId,
                                hideBalances = hideBalances,
                                isSaving = isSaving,
                                onToggleHideBalances = viewModel::toggleHideBalances,
                                onSelectCoop = { selectedAccountId = it },
                                onBack = { activeTab = AppTab.DASHBOARD },
                                onUpdateTransaction = { acc, orig, dateMs, dir, amount, desc, sandi ->
                                    viewModel.updateTransaction(
                                        account = acc,
                                        originalTransaction = orig,
                                        newDateEpochMs = dateMs,
                                        newDirection = dir,
                                        newAmount = amount,
                                        newDescription = desc,
                                        newSandiCode = sandi
                                    )
                                },
                                onToggleVerified = viewModel::toggleTransactionVerified,
                                onDeleteTransaction = { acc, tx ->
                                    viewModel.deleteTransaction(acc, tx)
                                },
                                onUpdateAccount = { accountId, name, number, owner, address, color ->
                                    viewModel.updateAccount(
                                        accountId = accountId,
                                        name = name,
                                        accountNumber = number,
                                        ownerName = owner,
                                        address = address,
                                        themeColor = color
                                    )
                                },
                                onDeleteAccount = { acc ->
                                    viewModel.deleteAccount(acc) {
                                        if (selectedAccountId == acc.id) {
                                            selectedAccountId = null
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUpdateDialog) {
        UpdateAndChangelogDialog(
            configuredRepo = configuredRepo,
            isChecking = isCheckingUpdate,
            updateResult = updateResult,
            onSaveAndCheck = { repoSlug -> viewModel.checkForUpdates(repoSlug) },
            onSkipVersion = viewModel::skipUpdateVersion,
            onDismiss = { showUpdateDialog = false }
        )
    }

    if (showBackupDialog) {
        BackupRestoreDialog(
            status = backupStatus,
            isBusy = isBackupBusy,
            isCloudBusy = isCloudSyncBusy,
            hasPendingCloudWrites = hasPendingCloudWrites,
            lastCloudSyncEpochMs = lastCloudSyncEpochMs,
            isGuestMode = isGuestMode,
            isSigningInWithGoogle = isLinkingGoogle,
            pendingPreview = pendingRestorePreview,
            feedbackMessage = backupFeedback,
            onRefreshStatus = viewModel::refreshBackupStatus,
            onToggleAutoBackup = viewModel::setAutoBackupEnabled,
            onFolderPicked = viewModel::onBackupFolderPicked,
            onResetFolder = viewModel::resetBackupFolderToDefault,
            onBackupNow = { viewModel.runManualBackup(silent = false) },
            onBackupToCloud = viewModel::backupToCloud,
            onRestoreFromCloud = {
                viewModel.restoreFromCloud {
                    selectedAccountId = null
                }
            },
            onSignInWithGoogle = {
                showBackupDialog = false
                triggerGoogleSignInFromGuest()
            },
            onPreviewLatestBackup = viewModel::previewRestoreFromLatestFile,
            onPreviewFileUri = viewModel::previewRestoreFromUri,
            onCancelPreview = viewModel::clearRestorePreview,
            onConfirmRestore = { replaceExisting ->
                viewModel.confirmRestoreBackup(replaceExisting = replaceExisting) {
                    selectedAccountId = null
                    showBackupDialog = false
                }
            },
            onGetShareUri = viewModel::getShareableBackupUri,
            onDismiss = {
                viewModel.clearRestorePreview()
                viewModel.clearBackupFeedback()
                showBackupDialog = false
            }
        )
    }

    if (!isGuestMode && guestMigrationSummary != null) {
        val (guestAccCount, guestTxCount) = guestMigrationSummary!!
        AlertDialog(
            onDismissRequest = { if (!isSaving) viewModel.dismissGuestMigrationPrompt() },
            title = { Text("Pindahkan Data Mode Tamu?") },
            text = {
                Text(
                    "Ditemukan $guestAccCount rekening dan $guestTxCount mutasi yang sebelumnya disimpan di Mode Tamu pada HP ini. " +
                        "Apakah Anda ingin menggabungkannya ke akun Google Anda sekarang?"
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.migrateGuestDataToGoogleAccount(clearGuestAfterMerge = true) },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("confirm_migrate_guest_button")
                ) {
                    Text(if (isSaving) "Memindahkan..." else "Gabungkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissGuestMigrationPrompt() },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("dismiss_migrate_guest_button")
                ) {
                    Text("Nanti Saja")
                }
            }
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.DASHBOARD -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
    AppTab.SCAN -> if (selected) Icons.Filled.DocumentScanner else Icons.Outlined.DocumentScanner
    AppTab.PASSBOOK -> if (selected) Icons.AutoMirrored.Filled.MenuBook else Icons.AutoMirrored.Outlined.MenuBook
}
