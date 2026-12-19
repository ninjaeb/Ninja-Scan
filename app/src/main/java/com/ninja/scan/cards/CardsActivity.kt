package com.ninja.scan.cards

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.work.WorkInfo
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import com.ninja.scan.DocScannerApp
import com.ninja.scan.MainActivity
import com.ninja.scan.R
import com.ninja.scan.util.CardMatcher
import com.ninja.scan.util.FollowUpDates
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.ninja.scan.ui.centeredContentPadding
import com.ninja.scan.about.AboutActivity
import com.ninja.scan.data.BusinessCard
import com.ninja.scan.data.Tag
import com.ninja.scan.drive.DriveBackup
import com.ninja.scan.drive.DriveBackupWorker
import com.ninja.scan.ui.ActionGreen
import com.ninja.scan.ui.AppTitleWithIcon
import com.ninja.scan.ui.BackupRecoveryKeyDialog
import com.ninja.scan.ui.BackupRecoveryMode
import com.ninja.scan.ui.ViewRecoveryKeyDialog
import com.ninja.scan.ui.DestructiveRed
import com.ninja.scan.ui.DriveMenuButton
import com.ninja.scan.ui.DriveSyncProgressBar
import com.ninja.scan.ui.EditAmber
import com.ninja.scan.ui.HintPrefs
import com.ninja.scan.ui.LongPressHint
import com.ninja.scan.ui.LongPressableChip
import com.ninja.scan.ui.ShareBlue
import com.ninja.scan.ui.SyncProgress
import com.ninja.scan.ui.TagEditorDialog
import com.ninja.scan.ui.ThemeToggleButton
import com.ninja.scan.ui.WhatsAppGreen
import com.ninja.scan.ui.theme.DocScannerTheme
import com.ninja.scan.ui.theme.LocalePrefs
import com.ninja.scan.ui.theme.ThemePrefs
import com.ninja.scan.ui.MainDestination
import com.ninja.scan.ui.MainNavScaffold
import com.ninja.scan.ui.isWideLayout
import com.google.android.gms.auth.api.identity.Identity
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

/** Business card library: scan cards, manage contacts, export CSV/Excel. */
class CardsActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocalePrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val autoStartScan =
            savedInstanceState == null && intent.getBooleanExtra(EXTRA_START_SCAN, false)
        setContent {
            var isDarkTheme by remember { mutableStateOf(ThemePrefs.isDark(this)) }
            // Documents and Cards are separate Activities; re-read the shared
            // preference on every resume so a toggle made on one screen is
            // reflected here after navigating back, not just at creation time.
            LifecycleResumeEffect(Unit) {
                isDarkTheme = ThemePrefs.isDark(this@CardsActivity)
                onPauseOrDispose { }
            }
            DocScannerTheme(darkTheme = isDarkTheme) {
                CardsScreen(
                    autoStartScan = autoStartScan,
                    onBack = {
                        finish()
                        // Continues the swipe's motion into the activity
                        // transition instead of a plain cut: Documents slides
                        // in from the right (the direction the finger
                        // dragged), Cards slides out to the left.
                        @Suppress("DEPRECATION")
                        overridePendingTransition(R.anim.slide_in_from_right, R.anim.slide_out_to_left)
                    },
                    // Unlike onBack, this always lands on Documents itself
                    // regardless of whether Cards was opened from Documents
                    // or from About — finish() alone would only return to
                    // whichever one it actually came from.
                    onOpenDocuments = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            }
                        )
                    },
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = {
                        isDarkTheme = !isDarkTheme
                        ThemePrefs.setDark(this, isDarkTheme)
                    },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_START_SCAN = "start_scan"

        fun intent(context: Context, startScan: Boolean = false): Intent =
            Intent(context, CardsActivity::class.java)
                .putExtra(EXTRA_START_SCAN, startScan)
    }
}

private const val HINT_KEY_CARDS = "cards"

// FULL mode: better crop, shadow/stain cleanup, and auto-enhance produce a
// sharper image and noticeably better OCR field extraction.
private val cardScannerOptions = GmsDocumentScannerOptions.Builder()
    .setGalleryImportAllowed(true)
    .setPageLimit(1)
    .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
    .build()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardsScreen(
    autoStartScan: Boolean,
    onBack: () -> Unit,
    onOpenDocuments: () -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as DocScannerApp
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var driveMenuOpen by remember { mutableStateOf(false) }
    var driveBackupEnabled by remember { mutableStateOf(DriveBackup.isEnabled(context)) }
    // What to do once Drive consent is granted: enable backup, or restore.
    var pendingDriveRestore by remember { mutableStateOf(false) }
    // Set when backup/restore needs an encryption key this device doesn't
    // have cached yet — see BackupRecoveryKeyDialog below.
    var recoveryKeyPrompt by remember { mutableStateOf<BackupRecoveryMode?>(null) }
    var pendingDriveToken by remember { mutableStateOf<String?>(null) }
    var viewingRecoveryKey by remember { mutableStateOf(false) }
    var restoreProgress by remember { mutableStateOf<SyncProgress?>(null) }
    var backupProgress by remember { mutableStateOf<SyncProgress?>(null) }

    LaunchedEffect(Unit) {
        DriveBackup.restoreWorkInfo(context).collect { infos ->
            val info = infos.firstOrNull() ?: return@collect
            restoreProgress = if (info.state == WorkInfo.State.RUNNING) {
                SyncProgress(
                    current = info.progress.getInt(DriveBackup.KEY_PROGRESS_CURRENT, 0),
                    total = info.progress.getInt(DriveBackup.KEY_PROGRESS_TOTAL, 0),
                )
            } else {
                null
            }
        }
    }
    var lastBackupState by remember { mutableStateOf<WorkInfo.State?>(null) }
    LaunchedEffect(Unit) {
        DriveBackup.backupWorkInfo(context).collect { infos ->
            val info = infos.firstOrNull() ?: return@collect
            backupProgress = if (info.state == WorkInfo.State.RUNNING) {
                SyncProgress(
                    current = info.progress.getInt(DriveBackup.KEY_PROGRESS_CURRENT, 0),
                    total = info.progress.getInt(DriveBackup.KEY_PROGRESS_TOTAL, 0),
                )
            } else {
                null
            }
            if (info.state == lastBackupState) return@collect
            lastBackupState = info.state
            when (info.state) {
                WorkInfo.State.SUCCEEDED -> {
                    val backedUpScans = info.outputData.getInt(DriveBackupWorker.KEY_SCANS_BACKED_UP, 0)
                    val backedUpCards = info.outputData.getInt(DriveBackupWorker.KEY_CARDS_BACKED_UP, 0)
                    if (backedUpScans > 0 || backedUpCards > 0) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.drive_backup_done, backedUpScans, backedUpCards)
                            )
                        }
                    }
                }
                WorkInfo.State.FAILED -> {
                    if (info.outputData.getBoolean(DriveBackupWorker.KEY_NEEDS_RECOVERY_KEY, false)) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.drive_backup_needs_recovery_key)
                            )
                        }
                    } else {
                        val failures = info.outputData.getInt(DriveBackupWorker.KEY_FAILURES, 0)
                        if (failures > 0) {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.drive_backup_incomplete, failures)
                                )
                            }
                        }
                    }
                }
                else -> {}
            }
        }
    }

    fun performPendingDriveAction() {
        if (pendingDriveRestore) {
            DriveBackup.enqueueRestore(context)
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.drive_restore_started))
            }
        } else {
            DriveBackup.setEnabled(context, true)
            driveBackupEnabled = true
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.drive_backup_enabled))
            }
        }
    }

    // Runs the pending action once a usable key is confirmed, or routes to
    // the recovery-key dialog (generate new vs. enter one from elsewhere)
    // when this device doesn't have one cached yet.
    fun handleDriveAuthorized(token: String) {
        scope.launch {
            when (DriveBackup.resolveKeyRequirement(context, token)) {
                DriveBackup.KeyRequirement.Ready -> performPendingDriveAction()
                DriveBackup.KeyRequirement.NeedsSetup -> {
                    pendingDriveToken = token
                    recoveryKeyPrompt = BackupRecoveryMode.GENERATE
                }
                DriveBackup.KeyRequirement.NeedsUnlock -> {
                    pendingDriveToken = token
                    recoveryKeyPrompt = BackupRecoveryMode.ENTER
                }
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val token = runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(activityResult.data)
        }.getOrNull()?.accessToken
        if (token != null) {
            handleDriveAuthorized(token)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.drive_backup_failed, "consent not granted")
                )
            }
        }
    }

    fun requestDriveAuthorization() {
        DriveBackup.requestAuthorization(
            context = context,
            onNeedsConsent = { pendingIntent ->
                driveConsentLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            },
            onGranted = { token -> handleDriveAuthorized(token) },
            onFailure = { message ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.drive_backup_failed, message)
                    )
                }
            },
        )
    }

    val cards by app.repository.cards.collectAsState(initial = emptyList())
    val allTags by app.repository.tags.collectAsState(initial = emptyList())
    var draft by remember { mutableStateOf<BusinessCard?>(null) }
    // A new card that looks like one already saved: (the new card, its pending tag ids, the saved match).
    var duplicatePrompt by remember { mutableStateOf<Triple<BusinessCard, List<Long>, BusinessCard>?>(null) }
    var deleting by remember { mutableStateOf<BusinessCard?>(null) }
    var parsing by remember { mutableStateOf(false) }

    // Long-press a card to pick several and delete them together.
    val selectedCardIds = remember { mutableStateListOf<Long>() }
    val cardSelectionActive = selectedCardIds.isNotEmpty()
    var deletingCards by remember { mutableStateOf<List<BusinessCard>?>(null) }
    BackHandler(enabled = cardSelectionActive) { selectedCardIds.clear() }
    var showLongPressHint by remember {
        mutableStateOf(!HintPrefs.isDismissed(context, HINT_KEY_CARDS))
    }
    var exportMenuOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<Long?>(null) }
    var tagFilterMenuFor by remember { mutableStateOf<Long?>(null) }
    var creatingTagFilter by remember { mutableStateOf(false) }
    var editingTagFilter by remember { mutableStateOf<Tag?>(null) }
    var deletingTagFilter by remember { mutableStateOf<Tag?>(null) }

    // Refreshed whenever the card list changes, and when returning from the
    // detail screen (tag edits there don't touch the `cards` Flow itself).
    var tagsByCard by remember { mutableStateOf<Map<Long, List<Tag>>>(emptyMap()) }
    LaunchedEffect(cards, draft) { tagsByCard = app.repository.getCardTagsByCard() }

    val searchFiltered = if (searchQuery.isBlank()) cards else cards.filter { card ->
        val query = searchQuery.trim()
        listOf(
            card.name, card.company, card.jobTitle, card.phone,
            card.email, card.website, card.address, card.notes,
        ).any { it.contains(query, ignoreCase = true) } ||
            tagsByCard[card.id].orEmpty().any { it.title.contains(query, ignoreCase = true) }
    }
    val filteredCards = tagFilter?.let { id ->
        searchFiltered.filter { card -> tagsByCard[card.id].orEmpty().any { it.id == id } }
    } ?: searchFiltered

    val handleCardImage: (Uri) -> Unit = { imageUri ->
        parsing = true
        scope.launch {
            draft = runCatching { app.repository.parseCardImage(imageUri) }.getOrNull()
            parsing = false
            if (draft == null) {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.card_scan_failed)
                )
            }
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val imageUri = GmsDocumentScanningResult
            .fromActivityResultIntent(activityResult.data)
            ?.pages.orEmpty()
            .firstOrNull()?.imageUri
        if (imageUri != null) handleCardImage(imageUri)
    }

    // Lets the user pick an existing photo of a card instead of a fresh
    // live capture — e.g. one already sitting in their gallery.
    val importImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) handleCardImage(uri) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { destination ->
        if (destination != null) scope.launch {
            val ok = app.repository.exportCardsCsv(cards, destination)
            snackbarHostState.showSnackbar(
                context.getString(if (ok) R.string.exported_contacts else R.string.export_failed)
            )
        }
    }

    val xlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { destination ->
        if (destination != null) scope.launch {
            val ok = app.repository.exportCardsXlsx(cards, destination)
            snackbarHostState.showSnackbar(
                context.getString(if (ok) R.string.exported_contacts else R.string.export_failed)
            )
        }
    }

    val vcfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-vcard")
    ) { destination ->
        if (destination != null) scope.launch {
            val ok = app.repository.exportCardsVcf(cards, destination)
            snackbarHostState.showSnackbar(
                context.getString(if (ok) R.string.exported_contacts else R.string.export_failed)
            )
        }
    }

    val launchCardScanner: () -> Unit = {
        GmsDocumentScanning.getClient(cardScannerOptions)
            .getStartScanIntent(context as ComponentActivity)
            .addOnSuccessListener { sender ->
                scannerLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }
    }

    // Launched from the main screen's "Scan business card" button: go
    // straight into capture instead of landing on the list first.
    LaunchedEffect(Unit) {
        if (autoStartScan) launchCardScanner()
    }

    BackHandler(enabled = draft != null) { draft = null }

    if (draft != null) {
        CardDetailScreen(
            card = draft!!,
            onBack = { draft = null },
            onSave = { updated, pendingTagIds ->
                scope.launch {
                    // Scanning someone twice shouldn't leave two entries: ask first.
                    val match = if (updated.id == 0L) app.repository.findDuplicateCard(updated) else null
                    if (match != null) {
                        duplicatePrompt = Triple(updated, pendingTagIds, match)
                    } else {
                        draft = null
                        val saved = app.repository.saveCard(updated)
                        // Tags picked before a brand-new card had a real id are
                        // applied now that saveCard has assigned one.
                        for (tagId in pendingTagIds) {
                            app.repository.toggleCardTag(saved.id, tagId, currentlyApplied = false)
                        }
                        tagsByCard = app.repository.getCardTagsByCard()
                    }
                }
            },
        )
        duplicatePrompt?.let { (incoming, pendingTagIds, match) ->
            AlertDialog(
                onDismissRequest = { duplicatePrompt = null },
                title = { Text(stringResource(R.string.duplicate_card_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.duplicate_card_body,
                            incoming.name.ifBlank { incoming.company }.ifBlank { incoming.email },
                            match.name.ifBlank { match.company }.ifBlank { match.email },
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        duplicatePrompt = null
                        draft = null
                        scope.launch {
                            val saved = app.repository.saveCard(CardMatcher.merge(match, incoming))
                            for (tagId in pendingTagIds) {
                                app.repository.toggleCardTag(saved.id, tagId, currentlyApplied = false)
                            }
                            tagsByCard = app.repository.getCardTagsByCard()
                        }
                    }) { Text(stringResource(R.string.duplicate_card_update)) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { duplicatePrompt = null }) {
                            Text(stringResource(R.string.cancel))
                        }
                        TextButton(onClick = {
                            duplicatePrompt = null
                            draft = null
                            scope.launch {
                                val saved = app.repository.saveCard(incoming)
                                for (tagId in pendingTagIds) {
                                    app.repository.toggleCardTag(saved.id, tagId, currentlyApplied = false)
                                }
                                tagsByCard = app.repository.getCardTagsByCard()
                            }
                        }) { Text(stringResource(R.string.duplicate_card_keep_both)) }
                    }
                },
            )
        }
        return
    }

    MainNavScaffold(
        selected = MainDestination.Cards,
        onOpenDocuments = onOpenDocuments,
        onOpenCards = {},
        onOpenAbout = { context.startActivity(AboutActivity.intent(context)) },
        // A horizontal swipe in either direction goes back to Documents, one
        // screen over. Consumed only past a deliberate threshold so it can't
        // misfire from small drags/taps.
        modifier = Modifier.pointerInput(onBack) {
            val threshold = 120.dp.toPx()
            var totalDrag = 0f
            detectHorizontalDragGestures(
                onDragStart = { totalDrag = 0f },
                onDragEnd = {
                    if (!cardSelectionActive && abs(totalDrag) > threshold) onBack()
                },
                onDragCancel = { totalDrag = 0f },
            ) { change, dragAmount ->
                totalDrag += dragAmount
                change.consume()
            }
        },
        topBar = {
            if (cardSelectionActive) {
                CenterAlignedTopAppBar(
                    title = { Text(stringResource(R.string.selected_count, selectedCardIds.size)) },
                    navigationIcon = {
                        IconButton(onClick = { selectedCardIds.clear() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                deletingCards = cards.filter { it.id in selectedCardIds }
                            },
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = DestructiveRed,
                            )
                        }
                    },
                )
            } else {
                CenterAlignedTopAppBar(
                    title = { AppTitleWithIcon(stringResource(R.string.business_cards)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    actions = {
                        Box {
                            IconButton(
                                onClick = { exportMenuOpen = true },
                                enabled = cards.isNotEmpty(),
                            ) {
                                Icon(
                                    Icons.Filled.FileDownload,
                                    contentDescription = stringResource(R.string.export_contacts),
                                    tint = if (cards.isNotEmpty()) ShareBlue else LocalContentColor.current,
                                )
                            }
                            DropdownMenu(
                                expanded = exportMenuOpen,
                                onDismissRequest = { exportMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_csv)) },
                                    onClick = {
                                        exportMenuOpen = false
                                        csvLauncher.launch("ninja-scan-contacts.csv")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_excel)) },
                                    onClick = {
                                        exportMenuOpen = false
                                        xlsxLauncher.launch("ninja-scan-contacts.xlsx")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.export_vcard)) },
                                    onClick = {
                                        exportMenuOpen = false
                                        vcfLauncher.launch("ninja-scan-contacts.vcf")
                                    },
                                )
                            }
                        }
                        ThemeToggleButton(isDarkTheme = isDarkTheme, onToggle = onToggleTheme)
                        DriveMenuButton(
                            enabled = driveBackupEnabled,
                            expanded = driveMenuOpen,
                            onExpandedChange = { driveMenuOpen = it },
                            onToggle = {
                                if (driveBackupEnabled) {
                                    DriveBackup.setEnabled(context, false)
                                    driveBackupEnabled = false
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.drive_backup_disabled)
                                        )
                                    }
                                } else {
                                    pendingDriveRestore = false
                                    requestDriveAuthorization()
                                }
                            },
                            onRestore = {
                                pendingDriveRestore = true
                                requestDriveAuthorization()
                            },
                            onBackupNow = {
                                DriveBackup.enqueue(context)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.drive_backup_started)
                                    )
                                }
                            },
                            hasRecoveryKey = DriveBackup.hasLocalKey(context),
                            onViewRecoveryKey = { viewingRecoveryKey = true },
                            onSetupRecoveryKey = {
                                pendingDriveRestore = false
                                requestDriveAuthorization()
                            },
                        )
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End) {
                ExtendedFloatingActionButton(
                    onClick = launchCardScanner,
                    icon = { Icon(Icons.Filled.ContactPage, contentDescription = null) },
                    text = { Text(stringResource(R.string.scan_business_card)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.height(12.dp))
                ExtendedFloatingActionButton(
                    onClick = { importImageLauncher.launch("image/*") },
                    icon = { Icon(Icons.Filled.Image, contentDescription = null) },
                    text = { Text(stringResource(R.string.import_photo)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                restoreProgress != null -> DriveSyncProgressBar(
                    stringResource(R.string.drive_restore_started), restoreProgress!!
                )
                backupProgress != null -> DriveSyncProgressBar(
                    stringResource(R.string.drive_backup_started), backupProgress!!
                )
            }
            if (cards.isNotEmpty() || searchQuery.isNotBlank()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_cards_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Filled.Clear,
                                    contentDescription = stringResource(R.string.clear_search),
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (showLongPressHint && !cardSelectionActive && cards.isNotEmpty()) {
                LongPressHint(
                    text = stringResource(R.string.hint_long_press_cards),
                    onDismiss = {
                        showLongPressHint = false
                        HintPrefs.dismiss(context, HINT_KEY_CARDS)
                    },
                )
            }
            if (cards.isNotEmpty() || allTags.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    item {
                        LongPressableChip(
                            label = stringResource(R.string.all_cards),
                            selected = tagFilter == null,
                            onClick = { tagFilter = null },
                        )
                    }
                    items(allTags, key = { it.id }) { tag ->
                        // Long-press a tag chip for rename/delete.
                        Box {
                            LongPressableChip(
                                label = tag.title,
                                selected = tagFilter == tag.id,
                                leadingDot = hexToColor(tag.color),
                                onClick = { tagFilter = if (tagFilter == tag.id) null else tag.id },
                                onLongClick = { tagFilterMenuFor = tag.id },
                            )
                            DropdownMenu(
                                expanded = tagFilterMenuFor == tag.id,
                                onDismissRequest = { tagFilterMenuFor = null },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.edit_tag)) },
                                    onClick = { tagFilterMenuFor = null; editingTagFilter = tag },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete_tag)) },
                                    onClick = { tagFilterMenuFor = null; deletingTagFilter = tag },
                                )
                            }
                        }
                    }
                    item {
                        AssistChip(
                            onClick = { creatingTagFilter = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = ActionGreen,
                                )
                            },
                            label = { Text(stringResource(R.string.create_tag)) },
                        )
                    }
                }
            }
            when {
                parsing -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                filteredCards.isEmpty() && searchQuery.isNotBlank() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.no_card_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                cards.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.ContactPage,
                            contentDescription = null,
                            modifier = Modifier.size(72.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(R.string.no_cards_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.no_cards_body),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> LazyVerticalGrid(
                    columns = if (isWideLayout()) GridCells.Adaptive(340.dp) else GridCells.Fixed(1),
                    modifier = Modifier.fillMaxSize(),
                    // Bottom padding must clear the two stacked FABs (56dp
                    // each + 12dp spacer between = 124dp) plus Scaffold's own
                    // margin around them, or the last row hides behind them.
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 180.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredCards, key = { it.id }) { card ->
                        val cardTags = tagsByCard[card.id].orEmpty()
                        CardRow(
                            card = card,
                            tags = cardTags,
                            allTags = allTags,
                            driveBackupEnabled = driveBackupEnabled,
                            selectionMode = cardSelectionActive,
                            selected = card.id in selectedCardIds,
                            onOpen = { draft = card },
                            onToggleSelect = {
                                if (card.id in selectedCardIds) selectedCardIds.remove(card.id)
                                else selectedCardIds.add(card.id)
                            },
                            onSaveToContacts = { saveToContacts(context, card, cardTags) },
                            onDelete = { deleting = card },
                            onToggleTag = { tag, applied ->
                                scope.launch {
                                    app.repository.toggleCardTag(card.id, tag.id, applied)
                                    tagsByCard = app.repository.getCardTagsByCard()
                                }
                            },
                            onCreateTag = { creatingTagFilter = true },
                        )
                    }
                }
            }
        }
    }

    deleting?.let { card ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_card_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_card_body,
                        card.name.ifBlank { card.company },
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { app.repository.deleteCard(card) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    deletingCards?.let { list ->
        AlertDialog(
            onDismissRequest = { deletingCards = null },
            title = { Text(stringResource(R.string.delete_cards_dialog_title)) },
            text = { Text(stringResource(R.string.delete_cards_dialog_body, list.size)) },
            confirmButton = {
                TextButton(onClick = {
                    deletingCards = null
                    selectedCardIds.clear()
                    scope.launch { app.repository.deleteCards(list) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingCards = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (creatingTagFilter) {
        TagEditorDialog(
            isNew = true,
            onDismiss = { creatingTagFilter = false },
            onSave = { title, color ->
                creatingTagFilter = false
                scope.launch { app.repository.createTag(title, "", color) }
            },
        )
    }

    editingTagFilter?.let { tag ->
        TagEditorDialog(
            existingTitle = tag.title,
            existingColor = tag.color,
            isNew = false,
            onDismiss = { editingTagFilter = null },
            onSave = { title, color ->
                editingTagFilter = null
                scope.launch { app.repository.updateTag(tag.copy(title = title, color = color)) }
            },
        )
    }

    deletingTagFilter?.let { tag ->
        AlertDialog(
            onDismissRequest = { deletingTagFilter = null },
            title = { Text(stringResource(R.string.delete_tag_title)) },
            text = { Text(stringResource(R.string.delete_tag_body, tag.title)) },
            confirmButton = {
                TextButton(onClick = {
                    if (tagFilter == tag.id) tagFilter = null
                    deletingTagFilter = null
                    scope.launch { app.repository.deleteTag(tag.id) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTagFilter = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    recoveryKeyPrompt?.let { mode ->
        BackupRecoveryKeyDialog(
            mode = mode,
            onDismiss = { recoveryKeyPrompt = null; pendingDriveToken = null },
            onGenerate = { DriveBackup.generateRecoveryKey(context) },
            onEnter = { code ->
                val token = pendingDriveToken
                token != null && DriveBackup.unlockWithRecoveryKey(context, token, code)
            },
            onSuccess = {
                recoveryKeyPrompt = null
                pendingDriveToken = null
                performPendingDriveAction()
            },
        )
    }

    if (viewingRecoveryKey) {
        DriveBackup.currentRecoveryKey(context)?.let { code ->
            ViewRecoveryKeyDialog(code = code, onDismiss = { viewingRecoveryKey = false })
        } ?: run { viewingRecoveryKey = false }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardRow(
    card: BusinessCard,
    tags: List<Tag>,
    allTags: List<Tag>,
    driveBackupEnabled: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit,
    onSaveToContacts: () -> Unit,
    onDelete: () -> Unit,
    onToggleTag: (Tag, Boolean) -> Unit,
    onCreateTag: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var addTagMenuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { if (selectionMode) onToggleSelect() else onOpen() },
                    onLongClick = onToggleSelect,
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
                Spacer(Modifier.width(8.dp))
            }
            val thumbnail = card.thumbnailPath?.let(::File)?.takeIf { it.exists() }
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                Icon(
                    Icons.Filled.ContactPage,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    card.name.ifBlank { card.company }
                        .ifBlank { stringResource(R.string.business_cards) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                val subtitle = listOf(card.company, card.phone, card.email, card.metAt)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                // A photo backed up already shows solid+tinted; one still
                // queued to upload shows a muted outline instead of nothing,
                // so "no icon" always means backup is off, never "unknown".
                val synced = card.photoDriveFileId != null
                val pending = !synced && driveBackupEnabled && card.thumbnailPath != null
                if (subtitle.isNotBlank() || synced || pending) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (synced || pending) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                if (synced) Icons.Filled.CloudDone else Icons.Filled.CloudQueue,
                                contentDescription = stringResource(
                                    if (synced) R.string.backed_up_to_drive else R.string.backup_pending
                                ),
                                modifier = Modifier.size(14.dp),
                                tint = if (synced) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                card.followUpAt?.let { at ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (at < System.currentTimeMillis()) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            " " + FollowUpDates.toLocalDate(at)
                                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                CardTagsRow(tags)
            }
            if (!selectionMode) Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.save_to_contacts)) },
                        leadingIcon = {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = ActionGreen)
                        },
                        onClick = { menuOpen = false; onSaveToContacts() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_tag)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = ActionGreen)
                        },
                        onClick = { menuOpen = false; addTagMenuOpen = true },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = DestructiveRed)
                        },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
                // A second menu anchored to the same overflow icon, opened
                // after the first closes — Compose menus don't nest, so a
                // "submenu" is really just a sibling shown in its place.
                DropdownMenu(expanded = addTagMenuOpen, onDismissRequest = { addTagMenuOpen = false }) {
                    allTags.forEach { tag ->
                        val applied = tags.any { it.id == tag.id }
                        DropdownMenuItem(
                            text = { Text(tag.title) },
                            leadingIcon = {
                                Box(
                                    Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(hexToColor(tag.color))
                                )
                            },
                            trailingIcon = if (applied) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = ActionGreen) }
                            } else null,
                            onClick = { onToggleTag(tag, applied) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.create_tag)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, tint = ActionGreen) },
                        onClick = { addTagMenuOpen = false; onCreateTag() },
                    )
                }
            }
        }
    }
}

/** Small colored-dot + title row shown under a card's other details. */
@Composable
private fun CardTagsRow(tags: List<Tag>) {
    if (tags.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        tags.take(3).forEachIndexed { index, tag ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(hexToColor(tag.color)))
            Spacer(Modifier.width(4.dp))
            Text(
                tag.title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun hexToColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

/**
 * Full-page contact details editor, with the scanned card image at the
 * top and every field filling the width. Replaces the earlier dialog,
 * which cramped the fields into a small centered box.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardDetailScreen(
    card: BusinessCard,
    onBack: () -> Unit,
    onSave: (BusinessCard, List<Long>) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as DocScannerApp
    val scope = rememberCoroutineScope()

    var name by remember(card) { mutableStateOf(card.name) }
    var company by remember(card) { mutableStateOf(card.company) }
    var jobTitle by remember(card) { mutableStateOf(card.jobTitle) }
    var phone by remember(card) { mutableStateOf(card.phone) }
    var email by remember(card) { mutableStateOf(card.email) }
    var website by remember(card) { mutableStateOf(card.website) }
    var address by remember(card) { mutableStateOf(card.address) }
    var notes by remember(card) { mutableStateOf(card.notes) }
    var metAt by remember(card) { mutableStateOf(card.metAt) }
    var followUpAt by remember(card) { mutableStateOf(card.followUpAt) }

    // A brand-new (unsaved) card has id == 0L: tag choices are held locally
    // until `onSave` gives the caller a real id to link them to. For an
    // existing card, toggling writes straight through to the DB.
    val allTags by app.repository.tags.collectAsState(initial = emptyList())
    var appliedTagIds by remember(card.id) { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(card.id) {
        appliedTagIds = if (card.id == 0L) emptyList() else app.repository.getCardTags(card.id).map { it.id }
    }
    val cardTags = allTags.filter { it.id in appliedTagIds }
    var tagMenuOpen by remember { mutableStateOf(false) }
    var creatingTag by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<Tag?>(null) }
    var deletingTag by remember { mutableStateOf<Tag?>(null) }

    fun toggleTag(tag: Tag) {
        val applied = tag.id in appliedTagIds
        if (card.id != 0L) {
            scope.launch { app.repository.toggleCardTag(card.id, tag.id, applied) }
        }
        appliedTagIds = if (applied) appliedTagIds - tag.id else appliedTagIds + tag.id
    }

    fun currentCard() = card.copy(
        name = name.trim(),
        company = company.trim(),
        jobTitle = jobTitle.trim(),
        phone = phone.trim(),
        email = email.trim(),
        website = website.trim(),
        address = address.trim(),
        notes = notes.trim(),
        metAt = metAt.trim(),
        followUpAt = followUpAt,
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(name.ifBlank { stringResource(R.string.business_cards) }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { saveToContacts(context, currentCard(), cardTags) }) {
                        Icon(
                            Icons.Filled.PersonAdd,
                            contentDescription = stringResource(R.string.save_to_contacts),
                            tint = ActionGreen,
                        )
                    }
                    TextButton(onClick = {
                        onSave(currentCard(), if (card.id == 0L) appliedTagIds else emptyList())
                    }) { Text(stringResource(R.string.save)) }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // A plain Row doesn't consume window insets the way M3's
                    // NavigationBar does — without this, edge-to-edge
                    // (enforced on Android 15) draws the buttons behind the
                    // system navigation bar.
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp + centeredContentPadding(), vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { saveToContacts(context, currentCard(), cardTags) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                ) {
                    Icon(
                        Icons.Filled.PersonAdd,
                        contentDescription = null,
                        tint = ActionGreen,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.add_to_contacts), maxLines = 1)
                }
                Button(
                    onClick = {
                        onSave(currentCard(), if (card.id == 0L) appliedTagIds else emptyList())
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp + centeredContentPadding(), vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val thumbnail = card.thumbnailPath?.let(::File)?.takeIf { it.exists() }
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                cardTags.forEach { tag ->
                    LongPressableChip(
                        label = tag.title,
                        selected = true,
                        leadingDot = hexToColor(tag.color),
                        onClick = { toggleTag(tag) },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                Box {
                    AssistChip(
                        onClick = { tagMenuOpen = true },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = ActionGreen,
                            )
                        },
                        label = { Text(stringResource(R.string.add_tag)) },
                    )
                    DropdownMenu(expanded = tagMenuOpen, onDismissRequest = { tagMenuOpen = false }) {
                        allTags.forEach { tag ->
                            DropdownMenuItem(
                                text = { Text(tag.title) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(hexToColor(tag.color))
                                    )
                                },
                                trailingIcon = {
                                    Row {
                                        IconButton(
                                            onClick = { tagMenuOpen = false; editingTag = tag },
                                            modifier = Modifier.size(24.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Edit,
                                                contentDescription = stringResource(R.string.edit_tag),
                                                modifier = Modifier.size(16.dp),
                                                tint = EditAmber,
                                            )
                                        }
                                        IconButton(
                                            onClick = { tagMenuOpen = false; deletingTag = tag },
                                            modifier = Modifier.size(24.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = stringResource(R.string.delete_tag),
                                                modifier = Modifier.size(16.dp),
                                                tint = DestructiveRed,
                                            )
                                        }
                                    }
                                },
                                onClick = { tagMenuOpen = false; toggleTag(tag) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.create_tag)) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, tint = ActionGreen) },
                            onClick = { tagMenuOpen = false; creatingTag = true },
                        )
                    }
                }
            }

            @Composable
            fun field(
                value: String,
                label: Int,
                onChange: (String) -> Unit,
                minLines: Int = 1,
                keyboardType: KeyboardType = KeyboardType.Text,
                trailingIcon: (@Composable () -> Unit)? = null,
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onChange,
                    label = { Text(stringResource(label)) },
                    singleLine = minLines == 1,
                    minLines = minLines,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    trailingIcon = trailingIcon,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            field(name, R.string.field_name, { name = it })
            field(company, R.string.field_company, { company = it })
            field(jobTitle, R.string.field_job_title, { jobTitle = it })
            field(
                phone, R.string.field_phone, { phone = it },
                keyboardType = KeyboardType.Phone,
                trailingIcon = if (phone.isNotBlank()) {
                    {
                        Row {
                            IconButton(onClick = { openDialer(context, phone) }) {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = stringResource(R.string.call),
                                    tint = ActionGreen,
                                )
                            }
                            IconButton(onClick = { openWhatsApp(context, phone) }) {
                                Icon(
                                    Icons.Filled.Chat,
                                    contentDescription = stringResource(R.string.whatsapp),
                                    tint = WhatsAppGreen,
                                )
                            }
                        }
                    }
                } else null,
            )
            field(
                email, R.string.field_email, { email = it },
                keyboardType = KeyboardType.Email,
                trailingIcon = if (email.isNotBlank()) {
                    {
                        IconButton(onClick = { openEmail(context, email) }) {
                            Icon(
                                Icons.Filled.Email,
                                contentDescription = stringResource(R.string.send_email),
                                tint = EditAmber,
                            )
                        }
                    }
                } else null,
            )
            field(
                website, R.string.field_website, { website = it },
                keyboardType = KeyboardType.Uri,
                trailingIcon = if (website.isNotBlank()) {
                    {
                        IconButton(onClick = { openWebsite(context, website) }) {
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = stringResource(R.string.open_website),
                                tint = ShareBlue,
                            )
                        }
                    }
                } else null,
            )
            field(
                address, R.string.field_address, { address = it }, minLines = 3,
                trailingIcon = if (address.isNotBlank()) {
                    {
                        IconButton(onClick = { openMap(context, address) }) {
                            Icon(
                                Icons.Filled.Map,
                                contentDescription = stringResource(R.string.open_map),
                                tint = DestructiveRed,
                            )
                        }
                    }
                } else null,
            )
            field(notes, R.string.field_notes, { notes = it }, minLines = 3)
            field(metAt, R.string.field_met_at, { metAt = it })
            FollowUpSection(followUpAt = followUpAt, onChange = { followUpAt = it })
        }
    }

    if (creatingTag) {
        TagEditorDialog(
            isNew = true,
            onDismiss = { creatingTag = false },
            onSave = { title, color ->
                creatingTag = false
                scope.launch {
                    val tag = app.repository.createTag(title, "", color)
                    toggleTag(tag)
                }
            },
        )
    }

    editingTag?.let { tag ->
        TagEditorDialog(
            existingTitle = tag.title,
            existingColor = tag.color,
            isNew = false,
            onDismiss = { editingTag = null },
            onSave = { title, color ->
                editingTag = null
                scope.launch { app.repository.updateTag(tag.copy(title = title, color = color)) }
            },
        )
    }

    deletingTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { deletingTag = null },
            title = { Text(stringResource(R.string.delete_tag_title)) },
            text = { Text(stringResource(R.string.delete_tag_body, tag.title)) },
            confirmButton = {
                TextButton(onClick = {
                    deletingTag = null
                    scope.launch { app.repository.deleteTag(tag.id) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTag = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Opens the system "create contact" screen pre-filled from the card. */
private fun saveToContacts(context: Context, card: BusinessCard, tags: List<Tag>) {
    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        putExtra(ContactsContract.Intents.Insert.NAME, card.name)
        putExtra(ContactsContract.Intents.Insert.COMPANY, card.company)
        putExtra(ContactsContract.Intents.Insert.JOB_TITLE, card.jobTitle)
        putExtra(ContactsContract.Intents.Insert.PHONE, card.phone)
        putExtra(ContactsContract.Intents.Insert.EMAIL, card.email)
        putExtra(ContactsContract.Intents.Insert.POSTAL, card.address)
        val tagsLabel = tags.takeIf { it.isNotEmpty() }
            ?.let { context.getString(R.string.contact_tags_label, it.joinToString(", ") { tag -> tag.title }) }
        val notes = listOfNotNull(card.notes.takeIf { it.isNotBlank() }, tagsLabel)
            .joinToString("\n")
        if (notes.isNotBlank()) {
            putExtra(ContactsContract.Intents.Insert.NOTES, notes)
        }
        // Insert.WEBSITE doesn't exist on the basic extras above; a website
        // needs its own structured Data row, passed via Insert.DATA.
        if (card.website.isNotBlank()) {
            val websiteRow = ContentValues().apply {
                put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                put(ContactsContract.CommonDataKinds.Website.URL, card.website)
                put(ContactsContract.CommonDataKinds.Website.TYPE, ContactsContract.CommonDataKinds.Website.TYPE_WORK)
            }
            putParcelableArrayListExtra(
                ContactsContract.Intents.Insert.DATA,
                arrayListOf(websiteRow),
            )
        }
    }
    runCatching { context.startActivity(intent) }
}

/** Strips visual formatting (spaces, dashes, parens) to a dialable "+"-prefixed number. */
private fun normalizePhone(phone: String): String {
    val digits = phone.filter { it.isDigit() }
    return if (phone.trimStart().startsWith("+")) "+$digits" else digits
}

/** Opens the system dialer pre-filled with the number (no CALL_PHONE permission needed). */
private fun openDialer(context: Context, phone: String) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(normalizePhone(phone))}"))
    runCatching { context.startActivity(intent) }
}

/** wa.me expects digits only (country code, no "+", spaces, or dashes). */
private fun openWhatsApp(context: Context, phone: String) {
    val digits = normalizePhone(phone).removePrefix("+")
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
    runCatching { context.startActivity(intent) }
}

/** EXTRA_EMAIL (rather than embedding the address in the URI) avoids encoding pitfalls. */
private fun openEmail(context: Context, email: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
    }
    runCatching { context.startActivity(intent) }
}

private fun openWebsite(context: Context, url: String) {
    val normalized = if (url.startsWith("http://") || url.startsWith("https://")) {
        url
    } else {
        "https://$url"
    }
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized))
    runCatching { context.startActivity(intent) }
}

/** Tries a maps app first (geo: URI), falling back to a Maps web search. */
private fun openMap(context: Context, address: String) {
    val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address)}"))
    val opened = runCatching { context.startActivity(geoIntent) }.isSuccess
    if (!opened) {
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(address)}"),
        )
        runCatching { context.startActivity(webIntent) }
    }
}

