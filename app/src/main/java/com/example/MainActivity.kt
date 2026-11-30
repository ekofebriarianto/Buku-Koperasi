package com.example

import android.app.Application
import android.os.Bundle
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
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.auth.signOutUser
import com.example.data.CooperativeAccount
import com.example.data.KoperasiRepository
import com.example.data.ReceiptOcrRepository
import com.example.data.configureAppCheck
import com.example.ui.MainViewModel
import com.example.ui.UiState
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
    DASHBOARD("Beranda"),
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
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Anggota Koperasi"
        key(uid) {
            AuthenticatedKoperasiApp(
                currentUserId = uid,
                memberDisplayName = displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedKoperasiApp(
    currentUserId: String,
    memberDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                } as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    repository = KoperasiRepository(db),
                    ocrRepository = ReceiptOcrRepository(),
                    updateRepository = GitHubUpdateRepository(app),
                    currentUserId = currentUserId,
                    memberDisplayName = memberDisplayName
                )
            }
        }
    )

    val cooperativesState by viewModel.cooperativesState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val ocrState by viewModel.ocrState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val configuredRepo by viewModel.configuredRepo.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val updateResult by viewModel.updateResult.collectAsStateWithLifecycle()
    val hasUnseenWhatsNew by viewModel.hasUnseenWhatsNew.collectAsStateWithLifecycle()
    val skippedVersion by viewModel.skippedVersion.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var selectedPassbookCoopId by remember { mutableStateOf<String?>(null) }
    var scanInitialManualMode by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    val availableRelease = (updateResult as? UpdateCheckResult.UpdateAvailable)
        ?.release
        ?.takeIf { it.versionName != skippedVersion }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val cooperatives: List<CooperativeAccount> =
        (cooperativesState as? UiState.Success)?.data ?: emptyList()
    val transactions =
        (transactionsState as? UiState.Success)?.data ?: emptyList()

    if (activeTab != AppTab.DASHBOARD) {
        BackHandler {
            activeTab = AppTab.DASHBOARD
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == AppTab.SCAN) scanInitialManualMode = false
                                    activeTab = tab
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
                        modifier = Modifier.fillMaxHeight(),
                        header = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.logo_koperasi_tingwe),
                                    contentDescription = "Logo Koperasi Eco-Tembakau Tingwe",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = "Tingwe",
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
                                        if (tab == AppTab.SCAN) scanInitialManualMode = false
                                        activeTab = tab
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
                                isSaving = isSaving,
                                onOpenPassbook = { coopId ->
                                    selectedPassbookCoopId = coopId
                                    activeTab = AppTab.PASSBOOK
                                },
                                onNavigateToScan = { manualMode ->
                                    scanInitialManualMode = manualMode
                                    activeTab = AppTab.SCAN
                                },
                                onAddCooperative = { name, memberNo, memberName, branch, color, pokok, wajib, sukarela ->
                                    viewModel.addCooperative(
                                        name = name,
                                        memberNumber = memberNo,
                                        memberName = memberName,
                                        branchOrLocation = branch,
                                        themeColor = color,
                                        initialPokok = pokok,
                                        initialWajib = wajib,
                                        initialSukarela = sukarela
                                    )
                                },
                                onUpdateCooperative = { coopId, name, memberNo, memberName, branch, color ->
                                    viewModel.updateCooperativeMetadata(
                                        coopId = coopId,
                                        name = name,
                                        memberNumber = memberNo,
                                        memberName = memberName,
                                        branchOrLocation = branch,
                                        themeColor = color
                                    )
                                },
                                onToggleTransactionVerified = viewModel::toggleTransactionVerified,
                                onDeleteTransaction = { coop, tx ->
                                    viewModel.deleteTransaction(coop, tx)
                                },
                                availableUpdate = availableRelease,
                                hasUnseenWhatsNew = hasUnseenWhatsNew,
                                onOpenUpdateDialog = {
                                    viewModel.markWhatsNewSeen()
                                    showUpdateDialog = true
                                },
                                onSignOut = {
                                    signOutUser(credentialManager = credentialManager, scope = scope)
                                }
                            )
                        }

                        AppTab.SCAN -> {
                            ScanReceiptScreen(
                                cooperatives = cooperatives,
                                initialManualMode = scanInitialManualMode,
                                ocrState = ocrState,
                                isSaving = isSaving,
                                onScanBitmap = viewModel::scanReceiptBitmap,
                                onResetOcr = viewModel::resetOcrState,
                                onSaveTransaction = { coop, dateMs, sandi, desc, type, dir, amount, src, uri, summary ->
                                    viewModel.recordTransaction(
                                        cooperative = coop,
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
                                            selectedPassbookCoopId = coop.id
                                            activeTab = AppTab.PASSBOOK
                                        }
                                    )
                                }
                            )
                        }

                        AppTab.PASSBOOK -> {
                            PassbookScreen(
                                cooperatives = cooperatives,
                                allTransactions = transactions,
                                selectedCoopId = selectedPassbookCoopId,
                                onSelectCoop = { selectedPassbookCoopId = it },
                                onBack = { activeTab = AppTab.DASHBOARD },
                                onToggleVerified = viewModel::toggleTransactionVerified,
                                onDeleteTransaction = { coop, tx ->
                                    viewModel.deleteTransaction(coop, tx)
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
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.DASHBOARD -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.SCAN -> if (selected) Icons.Filled.DocumentScanner else Icons.Outlined.DocumentScanner
    AppTab.PASSBOOK -> if (selected) Icons.AutoMirrored.Filled.MenuBook else Icons.AutoMirrored.Outlined.MenuBook
}
