package com.ninja.scan.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ninja.scan.R
import com.ninja.scan.util.MarkGeometry
import com.ninja.scan.util.MarkPoint
import com.ninja.scan.util.PageMark
import com.ninja.scan.util.PageMarkRenderer
import com.ninja.scan.util.PdfEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val PREVIEW_DIMENSION_PX = 1400

private enum class MarkTool { Redact, Highlight, Draw, Text }

/**
 * Full-screen editor to black out sensitive details, highlight, draw and add
 * text notes on a document's pages. Marks are kept per page and only burned
 * into the document when the user taps Apply ([onApply]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnotateDocumentDialog(
    pdf: File,
    pageCount: Int,
    initialPage: Int,
    onDismiss: () -> Unit,
    onApply: (marksByPage: Map<Int, List<PageMark>>) -> Unit,
) {
    var pageIndex by remember { mutableIntStateOf(initialPage.coerceIn(0, pageCount - 1)) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var tool by remember { mutableStateOf(MarkTool.Redact) }
    val marks = remember { mutableStateMapOf<Int, List<PageMark>>() }
    var pendingNoteAt by remember { mutableStateOf<Offset?>(null) }
    var noteText by remember { mutableStateOf("") }
    // Live rubber-band while dragging a box or a pen stroke.
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragNow by remember { mutableStateOf<Offset?>(null) }
    val strokePoints = remember { mutableStateListOf<Offset>() }

    LaunchedEffect(pageIndex) {
        pageBitmap = null
        pageBitmap = withContext(Dispatchers.IO) {
            PdfEditor.renderPageFromFile(pdf, pageIndex, PREVIEW_DIMENSION_PX, 0)
        }
    }

    val totalMarks = marks.values.sumOf { it.size }
    val hasRedaction = marks.values.any { list -> list.any { it is PageMark.Redact } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.systemBarsPadding().padding(16.dp)) {
                Text(stringResource(R.string.annotate_title), style = MaterialTheme.typography.titleLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    MarkTool.entries.forEach { entry ->
                        FilterChip(
                            selected = tool == entry,
                            onClick = { tool = entry },
                            label = {
                                Text(
                                    stringResource(
                                        when (entry) {
                                            MarkTool.Redact -> R.string.annotate_redact
                                            MarkTool.Highlight -> R.string.annotate_highlight
                                            MarkTool.Draw -> R.string.annotate_draw
                                            MarkTool.Text -> R.string.annotate_text
                                        }
                                    )
                                )
                            },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { pageIndex-- }, enabled = pageIndex > 0) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                    }
                    Text(
                        stringResource(R.string.sign_page, pageIndex + 1, pageCount),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    IconButton(onClick = { pageIndex++ }, enabled = pageIndex < pageCount - 1) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
                Text(
                    stringResource(
                        when (tool) {
                            MarkTool.Redact -> R.string.annotate_hint_redact
                            MarkTool.Highlight -> R.string.annotate_hint_highlight
                            MarkTool.Draw -> R.string.annotate_hint_draw
                            MarkTool.Text -> R.string.annotate_hint_text
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )

                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bitmap = pageBitmap
                    if (bitmap == null) {
                        CircularProgressIndicator()
                    } else {
                        val fit = minOf(maxWidth.value / bitmap.width, maxHeight.value / bitmap.height)
                        val pageWidth = (bitmap.width * fit).dp
                        val pageHeight = (bitmap.height * fit).dp
                        Box(
                            modifier = Modifier
                                .size(pageWidth, pageHeight)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Canvas(
                                Modifier
                                    .fillMaxSize()
                                    .pointerInput(tool, pageIndex) {
                                        val w = size.width.toFloat()
                                        val h = size.height.toFloat()
                                        if (tool == MarkTool.Text) {
                                            detectTapGestures { pendingNoteAt = Offset(it.x / w, it.y / h); noteText = "" }
                                        } else {
                                            detectDragGestures(
                                                onDragStart = {
                                                    dragStart = it; dragNow = it
                                                    strokePoints.clear(); strokePoints.add(it)
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    dragNow = change.position
                                                    if (tool == MarkTool.Draw) strokePoints.add(change.position)
                                                },
                                                onDragEnd = {
                                                    val start = dragStart
                                                    val end = dragNow
                                                    if (start != null && end != null) {
                                                        val added: PageMark? = when (tool) {
                                                            MarkTool.Redact -> MarkGeometry
                                                                .boxFromDrag(start.x / w, start.y / h, end.x / w, end.y / h)
                                                                ?.let { PageMark.Redact(it) }
                                                            MarkTool.Highlight -> MarkGeometry
                                                                .boxFromDrag(start.x / w, start.y / h, end.x / w, end.y / h)
                                                                ?.let { PageMark.Highlight(it) }
                                                            MarkTool.Draw -> strokePoints
                                                                .map { MarkPoint((it.x / w).coerceIn(0f, 1f), (it.y / h).coerceIn(0f, 1f)) }
                                                                .takeIf(MarkGeometry::isUsableStroke)
                                                                ?.let { PageMark.Ink(it) }
                                                            MarkTool.Text -> null
                                                        }
                                                        if (added != null) marks[pageIndex] = marks[pageIndex].orEmpty() + added
                                                    }
                                                    dragStart = null; dragNow = null; strokePoints.clear()
                                                },
                                                onDragCancel = {
                                                    dragStart = null; dragNow = null; strokePoints.clear()
                                                },
                                            )
                                        }
                                    },
                            ) {
                                drawIntoCanvas { canvas ->
                                    PageMarkRenderer.draw(
                                        canvas.nativeCanvas, size.width, size.height,
                                        marks[pageIndex].orEmpty(), preview = true,
                                    )
                                }
                                // Rubber-band for the box tools / pen currently being dragged.
                                val start = dragStart
                                val now = dragNow
                                if (start != null && now != null) {
                                    when (tool) {
                                        MarkTool.Redact, MarkTool.Highlight -> drawRect(
                                            color = if (tool == MarkTool.Redact) Color.Black.copy(alpha = 0.6f)
                                            else Color(0x66FFEB3B),
                                            topLeft = Offset(minOf(start.x, now.x), minOf(start.y, now.y)),
                                            size = androidx.compose.ui.geometry.Size(
                                                kotlin.math.abs(now.x - start.x), kotlin.math.abs(now.y - start.y),
                                            ),
                                        )
                                        MarkTool.Draw -> strokePoints.zipWithNext().forEach { (a, b) ->
                                            drawLine(Color(0xFFD32F2F), a, b, strokeWidth = 4f)
                                        }
                                        MarkTool.Text -> {}
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasRedaction) {
                    Text(
                        stringResource(R.string.annotate_redact_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    OutlinedButton(
                        enabled = marks[pageIndex].orEmpty().isNotEmpty(),
                        onClick = { marks[pageIndex] = marks[pageIndex].orEmpty().dropLast(1) },
                    ) { Text(stringResource(R.string.undo)) }
                    Button(
                        enabled = totalMarks > 0,
                        onClick = { onApply(marks.toMap()) },
                    ) { Text(stringResource(R.string.annotate_apply)) }
                }
            }
        }
    }

    pendingNoteAt?.let { at ->
        AlertDialog(
            onDismissRequest = { pendingNoteAt = null },
            title = { Text(stringResource(R.string.annotate_text)) },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(MarkGeometry.MAX_NOTE_CHARS) },
                    label = { Text(stringResource(R.string.annotate_note_hint)) },
                    minLines = 2,
                    maxLines = 5,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = noteText.isNotBlank(),
                    onClick = {
                        // [at] is already in page fractions (see the tap handler).
                        marks[pageIndex] = marks[pageIndex].orEmpty() +
                            PageMark.Note(noteText.trim(), at.x.coerceIn(0f, 0.95f), at.y.coerceIn(0f, 0.95f))
                        pendingNoteAt = null
                    },
                ) { Text(stringResource(R.string.annotate_add)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingNoteAt = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
