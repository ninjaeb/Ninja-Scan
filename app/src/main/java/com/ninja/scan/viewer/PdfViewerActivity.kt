package com.ninja.scan.viewer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.widget.Toast
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ninja.scan.DocScannerApp
import com.ninja.scan.R
import com.ninja.scan.data.ScanDocument
import com.ninja.scan.editor.PageEditorActivity
import com.ninja.scan.ui.ActionGreen
import com.ninja.scan.ui.DestructiveRed
import com.ninja.scan.ui.EditAmber
import com.ninja.scan.ui.FolderIndigo
import com.ninja.scan.ui.HintPrefs
import com.ninja.scan.ui.LongPressHint
import com.ninja.scan.ui.PagesShareSheet
import com.ninja.scan.ui.AnnotateDocumentDialog
import com.ninja.scan.ui.PasswordProtectDialog
import com.ninja.scan.ui.ReceiptDetailsDialog
import com.ninja.scan.ui.ReduceSizeDialog
import com.ninja.scan.ui.ShareBlue
import com.ninja.scan.ui.RecognizedTextDialog
import com.ninja.scan.ui.ShareFormatSheet
import com.ninja.scan.ui.SignDocumentDialog
import com.ninja.scan.ui.theme.DocScannerTheme
import com.ninja.scan.ui.theme.LocalePrefs
import com.ninja.scan.ui.theme.ThemePrefs
import com.ninja.scan.util.EditPage
import com.ninja.scan.util.PdfEditor
import com.ninja.scan.util.PrintActions
import com.ninja.scan.util.ShareActions
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Displays a scanned PDF in-app with a bottom action bar: Add watermark /
 * Add Scan / Share (format sheet) / Edit pages / Print / Save (PDF or images).
 */
class PdfViewerActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocalePrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scanId = intent.getLongExtra(EXTRA_SCAN_ID, -1L)
        if (scanId <= 0) {
            finish()
            return
        }
        setContent {
            DocScannerTheme(darkTheme = ThemePrefs.isDark(this)) {
                PdfViewerScreen(scanId = scanId, onBack = { finish() })
            }
        }
    }

    companion object {
        private const val EXTRA_SCAN_ID = "scan_id"

        fun intent(context: Context, scanId: Long): Intent =
            Intent(context, PdfViewerActivity::class.java).putExtra(EXTRA_SCAN_ID, scanId)
    }
}

/** Widest a PDF page is shown/rendered (dp); keeps pages readable and cheap on tablets. */
private const val VIEWER_MAX_WIDTH_DP = 720

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfViewerScreen(scanId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val app = context.applicationContext as DocScannerApp
    val scope = rememberCoroutineScope()

    var scan by remember { mutableStateOf<ScanDocument?>(null) }
    var sharing by remember { mutableStateOf(false) }
    var editingWatermark by remember { mutableStateOf(false) }
    var renamingTitle by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var viewingText by remember { mutableStateOf(false) }
    var protectingPdf by remember { mutableStateOf(false) }
    var reducingSize by remember { mutableStateOf(false) }
    var signing by remember { mutableStateOf(false) }
    var annotating by remember { mutableStateOf(false) }
    var editingReceipt by remember { mutableStateOf(false) }
    var signInitialPage by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    // Long-press a page thumbnail to pick several pages and export/share
    // just those, instead of the whole document.
    val selectedPages = remember { mutableStateListOf<Int>() }
    val pageSelectionActive = selectedPages.isNotEmpty()
    var sharingPages by remember { mutableStateOf(false) }
    var confirmingPageDelete by remember { mutableStateOf(false) }
    BackHandler(enabled = pageSelectionActive) { selectedPages.clear() }
    var showLongPressHint by remember {
        mutableStateOf(!HintPrefs.isDismissed(context, HINT_KEY_PAGES))
    }

    LaunchedEffect(scanId) {
        val loaded = app.repository.getScan(scanId)
        if (loaded == null || !File(loaded.pdfPath).exists()) onBack() else scan = loaded
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { destination ->
        val current = scan
        if (destination != null && current != null) {
            scope.launch { app.repository.exportTo(current, destination) }
        }
    }

    val addScanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val newUris = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            ?.pages.orEmpty().map { it.imageUri }
        val current = scan
        if (newUris.isNotEmpty() && current != null) {
            scope.launch {
                val existingCount = withContext(Dispatchers.IO) {
                    PdfEditor.pageCount(File(current.pdfPath))
                }
                val allPages = List(existingCount) { EditPage.FromPdf(it) } +
                    newUris.map { EditPage.FromImage(it) }
                scan = app.repository.applyPageEdits(current.id, allPages, current.watermark)
            }
        }
    }

    val current = scan
    Scaffold(
        topBar = {
            if (pageSelectionActive) {
                CenterAlignedTopAppBar(
                    title = { Text(stringResource(R.string.selected_count, selectedPages.size)) },
                    navigationIcon = {
                        IconButton(onClick = { selectedPages.clear() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        // Composites the two selected pages (a card's front
                        // and back, scanned as separate pages) into one
                        // ID-card-formatted page, appended to this SAME
                        // document — it grows by one page rather than
                        // becoming a separate document; the two source
                        // pages stay in place.
                        if (selectedPages.size == 2 && current != null) {
                            IconButton(
                                onClick = {
                                    current?.let { doc ->
                                        val pages = selectedPages.sorted()
                                        selectedPages.clear()
                                        scope.launch {
                                            val result = runCatching {
                                                app.repository.appendIdCardPage(
                                                    doc, pages[0], pages[1],
                                                )
                                            }
                                            result.onSuccess { updated ->
                                                scan = updated
                                                snackbarHostState.showSnackbar(
                                                    context.getString(
                                                        R.string.scan_saved,
                                                        Formatter.formatShortFileSize(context, updated.sizeBytes),
                                                    )
                                                )
                                            }.onFailure {
                                                snackbarHostState.showSnackbar(
                                                    context.getString(
                                                        R.string.scan_failed,
                                                        it.message ?: "unknown error",
                                                    )
                                                )
                                            }
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Filled.Badge,
                                    contentDescription = stringResource(R.string.convert_to_id_card),
                                    tint = ActionGreen,
                                )
                            }
                        }
                        // Copies the selected pages into a brand-new document; the
                        // source document keeps every page.
                        IconButton(
                            enabled = current != null,
                            onClick = {
                                current?.let { doc ->
                                    val pages = selectedPages.sorted()
                                    selectedPages.clear()
                                    Toast.makeText(context, R.string.working, Toast.LENGTH_SHORT).show()
                                    scope.launch {
                                        runCatching { app.repository.extractPages(doc, pages) }
                                            .onSuccess { created ->
                                                val result = snackbarHostState.showSnackbar(
                                                    context.getString(R.string.split_created, created.title),
                                                    actionLabel = context.getString(R.string.open),
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    context.startActivity(PdfViewerActivity.intent(context, created.id))
                                                }
                                            }
                                            .onFailure {
                                                snackbarHostState.showSnackbar(
                                                    context.getString(
                                                        R.string.scan_failed,
                                                        it.message ?: "unknown error",
                                                    )
                                                )
                                            }
                                    }
                                }
                            },
                        ) {
                            Icon(
                                Icons.Filled.CallSplit,
                                contentDescription = stringResource(R.string.split_pages),
                                tint = ActionGreen,
                            )
                        }
                        IconButton(onClick = { sharingPages = true }) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = stringResource(R.string.share),
                                tint = ShareBlue,
                            )
                        }
                        // Deletes just the selected pages from this document
                        // (see PageEditorActivity for the same precedent) —
                        // disabled rather than hidden once every page is
                        // selected, since a document can't be left empty.
                        val canDeletePages = current != null && selectedPages.size < current.pageCount
                        IconButton(
                            onClick = { confirmingPageDelete = true },
                            enabled = canDeletePages,
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = if (canDeletePages) DestructiveRed else LocalContentColor.current,
                            )
                        }
                    },
                )
            } else {
                CenterAlignedTopAppBar(
                    title = {
                        // Tap the title to rename the document.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(enabled = current != null) {
                                renamingTitle = true
                            },
                        ) {
                            Text(
                                current?.title.orEmpty(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (current != null) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = stringResource(R.string.rename),
                                    modifier = Modifier.size(16.dp),
                                    tint = EditAmber,
                                )
                            }
                        }
                    },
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
                                onClick = { moreMenuOpen = true },
                                enabled = current != null,
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.more_options),
                                )
                            }
                            DropdownMenu(
                                expanded = moreMenuOpen,
                                onDismissRequest = { moreMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.recognized_text)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.TextFields, contentDescription = null, tint = FolderIndigo)
                                    },
                                    onClick = { moreMenuOpen = false; viewingText = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.receipt_details)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Receipt, contentDescription = null, tint = EditAmber)
                                    },
                                    onClick = { moreMenuOpen = false; editingReceipt = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reduce_size)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Compress, contentDescription = null, tint = ActionGreen)
                                    },
                                    onClick = { moreMenuOpen = false; reducingSize = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.protect_pdf)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = DestructiveRed)
                                    },
                                    onClick = { moreMenuOpen = false; protectingPdf = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.annotate_title)) },
                                    // Same restriction as signing: an ID-card scan is one composite
                                    // page over separate front/back originals, which a redaction
                                    // couldn't reach, so the unredacted original would survive.
                                    enabled = current?.isIdCard == false,
                                    leadingIcon = {
                                        Icon(Icons.Filled.Brush, contentDescription = null, tint = FolderIndigo)
                                    },
                                    onClick = {
                                        moreMenuOpen = false
                                        val hintRows = if (showLongPressHint) 1 else 0
                                        signInitialPage = (listState.firstVisibleItemIndex - hintRows).coerceAtLeast(0)
                                        annotating = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sign_document)) },
                                    // ID-card scans are one composite page over separate
                                    // front/back originals, so they can't be signed safely.
                                    enabled = current?.isIdCard == false,
                                    leadingIcon = {
                                        Icon(Icons.Filled.Draw, contentDescription = null, tint = EditAmber)
                                    },
                                    onClick = {
                                        moreMenuOpen = false
                                        // The page at the top of the screen, allowing for the hint row.
                                        val hintRows = if (showLongPressHint) 1 else 0
                                        signInitialPage = (listState.firstVisibleItemIndex - hintRows).coerceAtLeast(0)
                                        signing = true
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = false,
                    enabled = current != null,
                    onClick = { editingWatermark = true },
                    icon = {
                        Icon(
                            Icons.Filled.BrandingWatermark,
                            contentDescription = null,
                            tint = if (current != null) EditAmber else LocalContentColor.current,
                        )
                    },
                    label = { BarLabel(stringResource(R.string.watermark)) },
                )
                NavigationBarItem(
                    selected = false,
                    enabled = current != null,
                    onClick = {
                        GmsDocumentScanning.getClient(addScanOptions)
                            .getStartScanIntent(activity)
                            .addOnSuccessListener { sender ->
                                addScanLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            }
                    },
                    icon = {
                        Icon(
                            Icons.Filled.AddAPhoto,
                            contentDescription = null,
                            tint = if (current != null) ActionGreen else LocalContentColor.current,
                        )
                    },
                    label = { BarLabel(stringResource(R.string.add_scan)) },
                )
                NavigationBarItem(
                    selected = false,
                    enabled = current != null,
                    onClick = { sharing = true },
                    icon = {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = null,
                            tint = if (current != null) ShareBlue else LocalContentColor.current,
                        )
                    },
                    label = { BarLabel(stringResource(R.string.share)) },
                )
                NavigationBarItem(
                    selected = false,
                    enabled = current != null,
                    onClick = {
                        current?.let {
                            context.startActivity(PageEditorActivity.intent(context, it.id))
                        }
                    },
                    icon = {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = null,
                            tint = if (current != null) EditAmber else LocalContentColor.current,
                        )
                    },
                    label = { BarLabel(stringResource(R.string.edit)) },
                )
                NavigationBarItem(
                    selected = false,
                    enabled = current != null,
                    onClick = { current?.let { PrintActions.printPdf(activity, it) } },
                    icon = {
                        Icon(
                            Icons.Filled.Print,
                            contentDescription = null,
                            tint = if (current != null) FolderIndigo else LocalContentColor.current,
                        )
                    },
                    label = { BarLabel(stringResource(R.string.print)) },
                )
            }
        },
    ) { padding ->
        if (current == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            val session = remember(current.pdfPath, current.watermark, current.pageCount) {
                PdfSession(File(current.pdfPath), current.watermark, current.isIdCard)
            }
            DisposableEffect(session) {
                onDispose { session.close() }
            }
            // On a tablet a page rendered edge to edge is enormous and wastes
            // memory; render and lay out pages at a readable width, centered.
            val widthPx = with(LocalDensity.current) {
                minOf(LocalConfiguration.current.screenWidthDp, VIEWER_MAX_WIDTH_DP).dp.roundToPx()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.TopCenter,
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = VIEWER_MAX_WIDTH_DP.dp)
                    .fillMaxHeight(),
            ) {
                if (showLongPressHint && !pageSelectionActive && session.pageCount > 1) {
                    item {
                        LongPressHint(
                            text = stringResource(R.string.hint_long_press_pages),
                            onDismiss = {
                                showLongPressHint = false
                                HintPrefs.dismiss(context, HINT_KEY_PAGES)
                            },
                        )
                    }
                }
                items(session.pageCount) { index ->
                    PdfPage(
                        session = session,
                        index = index,
                        targetWidthPx = widthPx,
                        selectionMode = pageSelectionActive,
                        selected = index in selectedPages,
                        onClick = {
                            if (pageSelectionActive) {
                                if (index in selectedPages) selectedPages.remove(index)
                                else selectedPages.add(index)
                            }
                        },
                        onLongClick = {
                            if (index in selectedPages) selectedPages.remove(index)
                            else selectedPages.add(index)
                        },
                    )
                }
            }
            }
        }
    }

    if (sharing && current != null) {
        ShareFormatSheet(
            scan = current,
            onDismiss = { sharing = false },
            onPdf = { sharing = false; ShareActions.sharePdf(activity, current) },
            onImages = { sharing = false; ShareActions.shareImages(activity, current) },
            onLongImage = { sharing = false; ShareActions.shareLongImage(activity, current) },
            onSeparatePdfs = {
                sharing = false; ShareActions.shareSeparatePdfs(activity, current)
            },
            onSaveAsPdf = { sharing = false; exportLauncher.launch("${current.title}.pdf") },
            onSaveAsImages = {
                sharing = false
                scope.launch {
                    val count = app.repository.saveImagesToDevice(current)
                    val message = if (count > 0) {
                        context.getString(R.string.saved_images_to_device, count)
                    } else {
                        context.getString(R.string.save_images_failed)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            },
        )
    }

    if (editingReceipt && current != null) {
        ReceiptDetailsDialog(
            initial = app.repository.resolveReceipt(current),
            onDismiss = { editingReceipt = false },
            onSave = { receipt ->
                editingReceipt = false
                scope.launch {
                    scan = app.repository.saveReceiptDetails(current, receipt)
                    snackbarHostState.showSnackbar(context.getString(R.string.receipt_saved))
                }
            },
        )
    }

    if (annotating && current != null) {
        AnnotateDocumentDialog(
            pdf = File(current.pdfPath),
            pageCount = current.pageCount,
            initialPage = signInitialPage,
            onDismiss = { annotating = false },
            onApply = { marksByPage ->
                annotating = false
                Toast.makeText(context, R.string.working, Toast.LENGTH_SHORT).show()
                scope.launch {
                    runCatching { app.repository.applyAnnotations(current, marksByPage) }
                        .onSuccess {
                            scan = it
                            snackbarHostState.showSnackbar(context.getString(R.string.annotate_done))
                        }
                        .onFailure {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.edit_failed, it.message ?: "unknown error")
                            )
                        }
                }
            },
        )
    }

    if (signing && current != null) {
        SignDocumentDialog(
            pdf = File(current.pdfPath),
            pageCount = current.pageCount,
            initialPage = signInitialPage,
            onDismiss = { signing = false },
            onApply = { page, signature, centerX, centerY, widthFraction ->
                signing = false
                Toast.makeText(context, R.string.working, Toast.LENGTH_SHORT).show()
                scope.launch {
                    runCatching {
                        app.repository.applySignature(current, page, signature, centerX, centerY, widthFraction)
                    }.onSuccess {
                        scan = it
                        snackbarHostState.showSnackbar(context.getString(R.string.sign_added))
                    }.onFailure {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.edit_failed, it.message ?: "unknown error")
                        )
                    }
                }
            },
        )
    }

    if (reducingSize && current != null) {
        ReduceSizeDialog(
            currentBytes = current.sizeBytes,
            onDismiss = { reducingSize = false },
            onConfirm = { targetBytes ->
                reducingSize = false
                ShareActions.shareCompressedPdf(activity, current, targetBytes)
            },
        )
    }

    if (protectingPdf && current != null) {
        PasswordProtectDialog(
            onDismiss = { protectingPdf = false },
            onConfirm = { password ->
                protectingPdf = false
                ShareActions.sharePasswordProtectedPdf(activity, current, password)
            },
        )
    }

    if (viewingText && current != null) {
        RecognizedTextDialog(
            text = current.ocrText,
            onDismiss = { viewingText = false },
            onShareTxt = { viewingText = false; ShareActions.shareText(activity, current) },
            onShareDocx = { viewingText = false; ShareActions.shareDocx(activity, current) },
        )
    }

    if (sharingPages && current != null) {
        val pages = selectedPages.sorted()
        PagesShareSheet(
            pageCount = pages.size,
            onDismiss = { sharingPages = false },
            onPdf = {
                sharingPages = false
                selectedPages.clear()
                ShareActions.sharePagesPdf(activity, current, pages)
            },
            onImages = {
                sharingPages = false
                selectedPages.clear()
                ShareActions.sharePageImages(activity, current, pages)
            },
            onLongImage = {
                sharingPages = false
                selectedPages.clear()
                ShareActions.sharePagesLongImage(activity, current, pages)
            },
            onSeparatePdfs = {
                sharingPages = false
                selectedPages.clear()
                ShareActions.sharePagesSeparatePdfs(activity, current, pages)
            },
        )
    }

    if (confirmingPageDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmingPageDelete = false },
            title = { Text(stringResource(R.string.delete_pages_dialog_title)) },
            text = { Text(stringResource(R.string.delete_pages_dialog_body, selectedPages.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingPageDelete = false
                    val toRemove = selectedPages.toSet()
                    selectedPages.clear()
                    scope.launch {
                        val remaining = (0 until current.pageCount)
                            .filter { it !in toRemove }
                            .map { EditPage.FromPdf(it) }
                        val result = runCatching {
                            app.repository.applyPageEdits(current.id, remaining, current.watermark)
                        }
                        result.onSuccess { scan = it }
                            .onFailure { e ->
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.edit_failed, e.message ?: "unknown error")
                                )
                            }
                    }
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingPageDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (editingWatermark && current != null) {
        var text by remember(current.id) { mutableStateOf(current.watermark.orEmpty()) }
        val focusRequester = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { editingWatermark = false },
            title = { Text(stringResource(R.string.watermark)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.watermark_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .focusRequester(focusRequester),
                    )
                    LaunchedEffect(Unit) { focusRequester.requestFocus() }
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        enabled = current.watermark != null || text.isNotBlank(),
                        onClick = {
                            editingWatermark = false
                            scope.launch { scan = app.repository.updateWatermark(current, null) }
                        },
                    ) {
                        Text(stringResource(R.string.clear))
                    }
                    TextButton(onClick = {
                        editingWatermark = false
                        scope.launch { scan = app.repository.updateWatermark(current, text) }
                    }) {
                        Text(stringResource(R.string.save))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { editingWatermark = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (renamingTitle && current != null) {
        var title by remember(current.id) { mutableStateOf(current.title) }
        val focusRequester = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { renamingTitle = false },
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
                TextButton(onClick = {
                    renamingTitle = false
                    val trimmed = title.trim()
                    if (trimmed.isNotEmpty()) {
                        scope.launch {
                            app.repository.rename(current, trimmed)
                            scan = current.copy(title = trimmed)
                        }
                    }
                }) {
                    Text(stringResource(R.string.rename))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTitle = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** Single-line bottom-bar label that never wraps ("Watermark" fits a 6-item bar). */
@Composable
private fun BarLabel(text: String) {
    Text(
        text,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelSmall,
    )
}

private const val HINT_KEY_PAGES = "pages"

private val addScanOptions = GmsDocumentScannerOptions.Builder()
    .setGalleryImportAllowed(true)
    .setPageLimit(50)
    .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
    .build()

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PdfPage(
    session: PdfSession,
    index: Int,
    targetWidthPx: Int,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, session, index, targetWidthPx) {
        value = session.renderPage(index, targetWidthPx)
    }
    val currentBitmap = bitmap
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(session.pageAspectRatio(index))
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        if (selectionMode) {
            if (selected) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.7f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Wraps PdfRenderer, which allows only one open page at a time — all
 * rendering is serialized behind a mutex and moved off the main thread.
 */
private class PdfSession(file: File, private val watermark: String?, private val isIdCard: Boolean) {

    private val descriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(descriptor)
    private val mutex = Mutex()

    val pageCount: Int = renderer.pageCount

    fun pageAspectRatio(index: Int): Float = ratios.getOrElse(index) { DEFAULT_RATIO }

    private val ratios: List<Float> = List(pageCount) { i ->
        renderer.openPage(i).use { page ->
            if (page.height > 0) page.width.toFloat() / page.height else DEFAULT_RATIO
        }
    }

    suspend fun renderPage(index: Int, targetWidthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    renderer.openPage(index).use { page ->
                        val width = targetWidthPx.coerceAtLeast(1)
                        val height = (width * page.height / page.width).coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        if (!watermark.isNullOrBlank()) {
                            PdfEditor.applyWatermark(bitmap, watermark, isIdCard)
                        }
                        bitmap
                    }
                }.getOrNull()
            }
        }

    fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }

    private companion object {
        const val DEFAULT_RATIO = 0.707f // A4 portrait
    }
}
