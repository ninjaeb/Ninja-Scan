package com.ninja.scan.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ninja.scan.R
import com.ninja.scan.data.DocumentTag
import com.ninja.scan.data.ScanDocument
import com.ninja.scan.util.TRASH_RETENTION_DAYS
import com.ninja.scan.util.QrContent
import kotlinx.coroutines.delay
import com.ninja.scan.security.AppLock
import com.ninja.scan.util.QuickAction
import com.ninja.scan.util.SmartNamer
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.ninja.scan.drive.DriveBackup
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.launch

private const val HINT_KEY_DOCUMENTS = "documents"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanListScreen(
    quickAction: QuickAction?,
    onQuickActionHandled: () -> Unit,
    scans: List<ScanDocument>,
    searchQuery: String,
    documentTags: List<DocumentTag>,
    tagFilter: Long?,
    scanTagsByScan: Map<Long, List<DocumentTag>>,
    driveBackupEnabled: Boolean,
    justSaved: ScanDocument?,
    snackbarHostState: SnackbarHostState,
    restoreProgress: SyncProgress?,
    backupProgress: SyncProgress?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onConfirmScanDetails: (ScanDocument, String, List<Long>, String?) -> Unit,
    onDismissScanDetails: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    onToggleDriveBackup: () -> Unit,
    onSetupRecoveryKey: () -> Unit,
    onOpenCards: () -> Unit,
    onOpenAbout: () -> Unit,
    onScanCardClick: () -> Unit,
    onScanClick: () -> Unit,
    onScanIdCardClick: () -> Unit,
    onImportPdfClick: () -> Unit,
    onImportImagesClick: () -> Unit,
    onOpen: (ScanDocument) -> Unit,
    onSharePdf: (ScanDocument) -> Unit,
    onShareImages: (ScanDocument) -> Unit,
    onShareLongImage: (ScanDocument) -> Unit,
    onShareSeparatePdfs: (ScanDocument) -> Unit,
    onSharePdfs: (List<ScanDocument>) -> Unit,
    onShareImagesMulti: (List<ScanDocument>) -> Unit,
    onShareLongImageMulti: (List<ScanDocument>) -> Unit,
    onShareSeparatePdfsMulti: (List<ScanDocument>) -> Unit,
    onSaveToCloud: (ScanDocument) -> Unit,
    onExportReceipts: (List<ScanDocument>) -> Unit,
    onRename: (ScanDocument, String) -> Unit,
    onToggleScanTag: (ScanDocument, DocumentTag, Boolean) -> Unit,
    onCreateTag: (String, String, String) -> Unit,
    onUpdateTag: (DocumentTag) -> Unit,
    onDeleteTag: (Long) -> Unit,
    onDelete: (ScanDocument) -> Unit,
    onDeleteScans: (List<ScanDocument>) -> Unit,
    onMergeScans: (List<ScanDocument>) -> Unit,
    onRestoreFromDrive: () -> Unit,
    onBackupNowDrive: () -> Unit,
) {
    // Tag management (create/edit/delete, shared by the filter row's
    // long-press menu and each row's "Manage tags" dropdown).
    var creatingTag by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<DocumentTag?>(null) }
    var deletingTag by remember { mutableStateOf<DocumentTag?>(null) }

    justSaved?.let { scan ->
        SaveDetailsDialog(
            scan = scan,
            documentTags = documentTags,
            onConfirm = { title, tagIds, newFolder -> onConfirmScanDetails(scan, title, tagIds, newFolder) },
            onDismiss = onDismissScanDetails,
            onRequestCreateTag = { creatingTag = true },
        )
    }

    // Row-menu actions drive the share-format sheet and these dialogs.
    var sharingScan by remember { mutableStateOf<ScanDocument?>(null) }
    var renamingScan by remember { mutableStateOf<ScanDocument?>(null) }
    var deletingScan by remember { mutableStateOf<ScanDocument?>(null) }

    var tagFilterMenuFor by remember { mutableStateOf<Long?>(null) }
    var driveMenuOpen by remember { mutableStateOf(false) }

    // Long-press a row to pick several scans and share them together.
    val selectedIds = remember { mutableStateListOf<Long>() }
    val selectionActive = selectedIds.isNotEmpty()
    var multiSharingScans by remember { mutableStateOf<List<ScanDocument>?>(null) }
    var deletingScans by remember { mutableStateOf<List<ScanDocument>?>(null) }
    BackHandler(enabled = selectionActive) { selectedIds.clear() }

    val context = LocalContext.current
    var showAddSheet by remember { mutableStateOf(false) }
    var qrResult by remember { mutableStateOf<QrContent?>(null) }

    fun startQrScan() {
        // Google's code scanner needs no camera permission and shows
        // its own UI; cancelling it just returns here.
        GmsBarcodeScanning.getClient(context).startScan()
            .addOnSuccessListener { barcode ->
                barcode.rawValue?.let { qrResult = QrContent.classify(it) }
            }
            .addOnFailureListener {
                Toast.makeText(context, R.string.qr_scan_failed, Toast.LENGTH_SHORT).show()
            }
    }

    // A launcher shortcut or the widget asked for a scan. Wait out the app-lock
    // screen first, so a scan can't be started over it without unlocking.
    LaunchedEffect(quickAction) {
        val action = quickAction ?: return@LaunchedEffect
        while (AppLock.lockActivityShowing) delay(200)
        onQuickActionHandled()
        when (action) {
            QuickAction.ScanDocument -> onScanClick()
            QuickAction.ScanCard -> onScanCardClick()
            QuickAction.ScanQr -> startQrScan()
        }
    }
    val qrScope = androidx.compose.runtime.rememberCoroutineScope()

    var viewingRecoveryKey by remember { mutableStateOf(false) }
    var showLongPressHint by remember {
        mutableStateOf(!HintPrefs.isDismissed(context, HINT_KEY_DOCUMENTS))
    }

    MainNavScaffold(
        selected = MainDestination.Documents,
        onOpenDocuments = {},
        onOpenCards = onOpenCards,
        onOpenAbout = onOpenAbout,
        // A horizontal swipe in either direction jumps to Cards, matching the
        // "Cards" bottom-nav tab one screen over. Consumed only past a
        // deliberate threshold so it can't misfire from small drags/taps.
        modifier = Modifier.pointerInput(onOpenCards) {
            val threshold = 120.dp.toPx()
            var totalDrag = 0f
            detectHorizontalDragGestures(
                onDragStart = { totalDrag = 0f },
                onDragEnd = {
                    if (!selectionActive && abs(totalDrag) > threshold) onOpenCards()
                },
                onDragCancel = { totalDrag = 0f },
            ) { change, dragAmount ->
                totalDrag += dragAmount
                change.consume()
            }
        },
        topBar = {
            if (selectionActive) {
                CenterAlignedTopAppBar(
                    title = { Text(stringResource(R.string.selected_count, selectedIds.size)) },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds.clear() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        // Needs two or more documents; merged in the order they were tapped.
                        if (selectedIds.size >= 2) {
                            IconButton(
                                onClick = {
                                    val picked = selectedIds.mapNotNull { id -> scans.find { it.id == id } }
                                    selectedIds.clear()
                                    onMergeScans(picked)
                                },
                            ) {
                                Icon(
                                    Icons.Filled.CallMerge,
                                    contentDescription = stringResource(R.string.merge_documents),
                                    tint = ActionGreen,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val picked = scans.filter { it.id in selectedIds }
                                selectedIds.clear()
                                onExportReceipts(picked)
                            },
                        ) {
                            Icon(
                                Icons.Filled.Receipt,
                                contentDescription = stringResource(R.string.export_receipts),
                                tint = EditAmber,
                            )
                        }
                        IconButton(
                            onClick = {
                                multiSharingScans = scans.filter { it.id in selectedIds }
                            },
                        ) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = stringResource(R.string.share),
                                tint = ShareBlue,
                            )
                        }
                        IconButton(
                            onClick = {
                                deletingScans = scans.filter { it.id in selectedIds }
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
                    title = { AppTitleWithIcon(stringResource(R.string.app_name)) },
                    actions = {
                        ThemeToggleButton(isDarkTheme = isDarkTheme, onToggle = onToggleTheme)
                        DriveMenuButton(
                            enabled = driveBackupEnabled,
                            expanded = driveMenuOpen,
                            onExpandedChange = { driveMenuOpen = it },
                            onToggle = onToggleDriveBackup,
                            onRestore = onRestoreFromDrive,
                            onBackupNow = onBackupNowDrive,
                            hasRecoveryKey = DriveBackup.hasLocalKey(context),
                            onViewRecoveryKey = { viewingRecoveryKey = true },
                            onSetupRecoveryKey = onSetupRecoveryKey,
                        )
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // One entry point for every way to add to the library — scanning
            // (document/card/ID) or importing an existing PDF/images —
            // rather than an ever-growing stack of single-purpose buttons.
            ExtendedFloatingActionButton(
                onClick = { showAddSheet = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_to_library)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        val searching = searchQuery.isNotBlank()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                restoreProgress != null -> DriveSyncProgressBar(
                    stringResource(R.string.drive_restore_started), restoreProgress
                )
                backupProgress != null -> DriveSyncProgressBar(
                    stringResource(R.string.drive_backup_started), backupProgress
                )
            }
            if (scans.isNotEmpty() || searching || tagFilter != null) {
                SearchField(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (showLongPressHint && !selectionActive && scans.isNotEmpty()) {
                LongPressHint(
                    text = stringResource(R.string.hint_long_press_documents),
                    onDismiss = {
                        showLongPressHint = false
                        HintPrefs.dismiss(context, HINT_KEY_DOCUMENTS)
                    },
                )
            }
            if (scans.isNotEmpty() || documentTags.isNotEmpty() || tagFilter != null) {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = tagFilter == null,
                            onClick = { onTagFilterChange(null) },
                            label = { Text(stringResource(R.string.all_scans)) },
                        )
                    }
                    items(documentTags, key = { it.id }) { tag ->
                        // Long-press a tag chip for rename/delete.
                        Box {
                            LongPressableChip(
                                label = tag.title,
                                selected = tagFilter == tag.id,
                                leadingDot = hexToColor(tag.color),
                                onClick = {
                                    onTagFilterChange(if (tagFilter == tag.id) null else tag.id)
                                },
                                onLongClick = { tagFilterMenuFor = tag.id },
                            )
                            DropdownMenu(
                                expanded = tagFilterMenuFor == tag.id,
                                onDismissRequest = { tagFilterMenuFor = null },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.edit_tag)) },
                                    onClick = { tagFilterMenuFor = null; editingTag = tag },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete_tag)) },
                                    onClick = { tagFilterMenuFor = null; deletingTag = tag },
                                )
                            }
                        }
                    }
                    item {
                        AssistChip(
                            onClick = { creatingTag = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            label = { Text(stringResource(R.string.create_tag)) },
                        )
                    }
                }
            }
            when {
                scans.isEmpty() && searching -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.no_results),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                scans.isEmpty() -> EmptyLibrary()
                else -> LazyVerticalGrid(
                    // One column on phones; as many ~340dp columns as fit on
                    // tablets and unfolded foldables.
                    columns = if (isWideLayout()) GridCells.Adaptive(340.dp) else GridCells.Fixed(1),
                    modifier = Modifier.fillMaxSize(),
                    // Bottom padding must clear the single FAB (56dp) plus
                    // Scaffold's own margin around it, or the last row hides
                    // behind it.
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(scans, key = { it.id }) { scan ->
                        ScanRow(
                            scan = scan,
                            tags = scanTagsByScan[scan.id].orEmpty(),
                            documentTags = documentTags,
                            selectionMode = selectionActive,
                            selected = scan.id in selectedIds,
                            onClick = { onOpen(scan) },
                            onToggleSelect = {
                                if (scan.id in selectedIds) selectedIds.remove(scan.id)
                                else selectedIds.add(scan.id)
                            },
                            onShare = { sharingScan = scan },
                            onRename = { renamingScan = scan },
                            onDelete = { deletingScan = scan },
                            onSaveToCloud = { onSaveToCloud(scan) },
                            onToggleTag = { tag, applied -> onToggleScanTag(scan, tag, applied) },
                            onRequestCreateTag = { creatingTag = true },
                        )
                    }
                }
            }
        }
    }

    sharingScan?.let { scan ->
        ShareFormatSheet(
            scan = scan,
            onDismiss = { sharingScan = null },
            onPdf = { sharingScan = null; onSharePdf(scan) },
            onImages = { sharingScan = null; onShareImages(scan) },
            onLongImage = { sharingScan = null; onShareLongImage(scan) },
            onSeparatePdfs = { sharingScan = null; onShareSeparatePdfs(scan) },
        )
    }

    multiSharingScans?.let { list ->
        ShareFormatSheet(
            scans = list,
            onDismiss = { multiSharingScans = null },
            onPdf = { multiSharingScans = null; selectedIds.clear(); onSharePdfs(list) },
            onImages = { multiSharingScans = null; selectedIds.clear(); onShareImagesMulti(list) },
            onLongImage = {
                multiSharingScans = null; selectedIds.clear(); onShareLongImageMulti(list)
            },
            onSeparatePdfs = {
                multiSharingScans = null; selectedIds.clear(); onShareSeparatePdfsMulti(list)
            },
        )
    }

    renamingScan?.let { scan ->
        var title by remember(scan.id) { mutableStateOf(scan.title) }
        val focusRequester = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { renamingScan = null },
            title = { Text(stringResource(R.string.rename)) },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    modifier = Modifier.focusRequester(focusRequester),
                )
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
            },
            confirmButton = {
                TextButton(onClick = { renamingScan = null; onRename(scan, title) }) {
                    Text(stringResource(R.string.rename))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingScan = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    deletingScan?.let { scan ->
        AlertDialog(
            onDismissRequest = { deletingScan = null },
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = { Text(stringResource(R.string.delete_dialog_body, scan.title, TRASH_RETENTION_DAYS)) },
            confirmButton = {
                TextButton(onClick = { deletingScan = null; onDelete(scan) }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingScan = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    deletingScans?.let { list ->
        AlertDialog(
            onDismissRequest = { deletingScans = null },
            title = { Text(stringResource(R.string.delete_scans_dialog_title)) },
            text = { Text(stringResource(R.string.delete_scans_dialog_body, list.size, TRASH_RETENTION_DAYS)) },
            confirmButton = {
                TextButton(onClick = {
                    deletingScans = null
                    selectedIds.clear()
                    onDeleteScans(list)
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingScans = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (creatingTag) {
        TagEditorDialog(
            isNew = true,
            onDismiss = { creatingTag = false },
            onSave = { title, color ->
                creatingTag = false
                onCreateTag(title, "", color)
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
                onUpdateTag(tag.copy(title = title, color = color))
            },
        )
    }

    deletingTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { deletingTag = null },
            title = { Text(stringResource(R.string.delete_tag_title)) },
            text = { Text(stringResource(R.string.delete_scan_tag_body, tag.title)) },
            confirmButton = {
                TextButton(onClick = { deletingTag = null; onDeleteTag(tag.id) }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTag = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showAddSheet) {
        AddContentSheet(
            onDismiss = { showAddSheet = false },
            onScanDocument = { showAddSheet = false; onScanClick() },
            onScanBusinessCard = { showAddSheet = false; onScanCardClick() },
            onScanIdCard = { showAddSheet = false; onScanIdCardClick() },
            onImportPdf = { showAddSheet = false; onImportPdfClick() },
            onImportImages = { showAddSheet = false; onImportImagesClick() },
            onScanQr = { showAddSheet = false; startQrScan() },
        )
    }

    qrResult?.let {
        QrResultDialog(
            content = it,
            onDismiss = { qrResult = null },
            onSaveContact = { card ->
                val app = context.applicationContext as com.ninja.scan.DocScannerApp
                qrScope.launch {
                    val (saved, merged) = app.repository.saveScannedContact(card)
                    Toast.makeText(
                        context,
                        context.getString(
                            if (merged) R.string.qr_contact_updated else R.string.qr_contact_saved,
                            saved.name.ifBlank { saved.company },
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    if (viewingRecoveryKey) {
        DriveBackup.currentRecoveryKey(context)?.let { code ->
            ViewRecoveryKeyDialog(code = code, onDismiss = { viewingRecoveryKey = false })
        } ?: run { viewingRecoveryKey = false }
    }
}


/** Shown right after a scan is saved: set the name and pick tags. */
@Composable
private fun SaveDetailsDialog(
    scan: ScanDocument,
    documentTags: List<DocumentTag>,
    onConfirm: (title: String, tagIds: List<Long>, newFolderTitle: String?) -> Unit,
    onDismiss: () -> Unit,
    onRequestCreateTag: () -> Unit,
) {
    // Suggest a name from the scanned text ("Invoice – Shopee – 18 Dec 2026");
    // falls back to the generic timestamped name when nothing readable is found.
    val suggestedTitle = remember(scan.id) {
        SmartNamer.suggest(
            scan.ocrText,
            java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault())
                .format(java.util.Date(scan.createdAt)),
        )
    }
    val initialTitle = suggestedTitle ?: scan.title
    var titleField by remember(scan.id) {
        mutableStateOf(TextFieldValue(initialTitle, selection = TextRange(0, initialTitle.length)))
    }
    // Smart folder: a recognised document type ("Invoice") is filed under the
    // folder of that name. An existing folder is simply pre-selected; otherwise
    // a chip offers to create it. Either can be switched off before saving.
    val detectedType = remember(scan.id) { SmartNamer.detectType(scan.ocrText) }
    val matchingTag = remember(scan.id, documentTags) {
        detectedType?.let { type -> documentTags.firstOrNull { it.title.equals(type, ignoreCase = true) } }
    }
    var fileInNewFolder by remember(scan.id) { mutableStateOf(true) }
    // A freshly saved scan starts with no tags, so this only ever grows.
    var selectedTagIds by remember(scan.id) {
        mutableStateOf<Set<Long>>(setOfNotNull(matchingTag?.id))
    }
    val nameFocusRequester = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_details_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = titleField,
                    onValueChange = { titleField = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.field_name)) },
                    modifier = Modifier.focusRequester(nameFocusRequester),
                )
                LaunchedEffect(Unit) { nameFocusRequester.requestFocus() }
                if (suggestedTitle != null) {
                    Text(
                        stringResource(R.string.title_suggested_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    stringResource(R.string.save_details_tags),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    documentTags.forEach { tag ->
                        LongPressableChip(
                            label = tag.title,
                            selected = tag.id in selectedTagIds,
                            leadingDot = hexToColor(tag.color),
                            onClick = {
                                selectedTagIds = if (tag.id in selectedTagIds) {
                                    selectedTagIds - tag.id
                                } else {
                                    selectedTagIds + tag.id
                                }
                            },
                        )
                    }
                    if (detectedType != null && matchingTag == null) {
                        LongPressableChip(
                            label = stringResource(R.string.smart_folder_new, detectedType),
                            selected = fileInNewFolder,
                            onClick = { fileInNewFolder = !fileInNewFolder },
                        )
                    }
                    AssistChip(
                        onClick = onRequestCreateTag,
                        leadingIcon = {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        label = { Text(stringResource(R.string.create_tag)) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val newFolder = detectedType.takeIf { matchingTag == null && fileInNewFolder }
                onConfirm(titleField.text, selectedTagIds.toList(), newFolder)
            }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.skip))
            }
        },
    )
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Filled.Clear,
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            }
        },
        shape = RoundedCornerShape(28.dp),
    )
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                Icons.Filled.DocumentScanner,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.empty_library_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.empty_library_body),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScanRow(
    scan: ScanDocument,
    tags: List<DocumentTag>,
    documentTags: List<DocumentTag>,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSaveToCloud: () -> Unit,
    onToggleTag: (DocumentTag, Boolean) -> Unit,
    onRequestCreateTag: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var tagMenuOpen by remember { mutableStateOf(false) }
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
                    onClick = { if (selectionMode) onToggleSelect() else onClick() },
                    onLongClick = onToggleSelect,
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
                Spacer(Modifier.width(8.dp))
            }
            val thumbnail = scan.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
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
                    Icons.Filled.Description,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    scan.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                val pages =
                    if (scan.pageCount == 1) stringResource(R.string.page)
                    else stringResource(R.string.pages, scan.pageCount)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "$pages · ${Formatter.formatShortFileSize(context, scan.sizeBytes)} · " +
                            DateUtils.getRelativeTimeSpanString(scan.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (scan.driveFileId != null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Filled.CloudDone,
                            contentDescription = stringResource(R.string.backed_up_to_drive),
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (tags.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        tags.take(3).forEachIndexed { index, tag ->
                            if (index > 0) Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(hexToColor(tag.color))
                            )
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
            }
            if (!selectionMode) Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share)) },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, tint = ShareBlue) },
                        onClick = { menuOpen = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.rename)) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = EditAmber) },
                        onClick = { menuOpen = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = DestructiveRed) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.save_to_cloud)) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = { menuOpen = false; onSaveToCloud() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.manage_tags)) },
                        leadingIcon = { Icon(Icons.Filled.Label, contentDescription = null, tint = FolderIndigo) },
                        onClick = { menuOpen = false; tagMenuOpen = true },
                    )
                }
                DropdownMenu(expanded = tagMenuOpen, onDismissRequest = { tagMenuOpen = false }) {
                    documentTags.forEach { tag ->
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
                            trailingIcon = {
                                if (applied) {
                                    Icon(Icons.Filled.Check, contentDescription = null)
                                }
                            },
                            onClick = { onToggleTag(tag, applied) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.create_tag)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, tint = ActionGreen) },
                        onClick = { tagMenuOpen = false; onRequestCreateTag() },
                    )
                }
            }
        }
    }
}
