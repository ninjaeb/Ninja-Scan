package com.ninja.scan.ui

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ninja.scan.R
import com.ninja.scan.util.PdfEditor
import com.ninja.scan.util.SignatureLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil

/** Ink colour of the signature: a dark blue that reads as pen on a scan. */
private val InkColor = Color(0xFF1A237E)
private const val PREVIEW_DIMENSION_PX = 1400
private val STROKE_WIDTH = 3.5f.dp

/**
 * Full-screen two-step sign flow: draw a signature with a finger, then drag
 * and pinch it into place on a page. [onApply] gets the transparent signature
 * bitmap plus its position as page fractions (see [SignatureLayout]).
 */
@Composable
fun SignDocumentDialog(
    pdf: File,
    pageCount: Int,
    initialPage: Int,
    onDismiss: () -> Unit,
    onApply: (page: Int, signature: Bitmap, centerX: Float, centerY: Float, widthFraction: Float) -> Unit,
) {
    var signature by remember { mutableStateOf<Bitmap?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.systemBarsPadding().padding(16.dp)) {
                val drawn = signature
                if (drawn == null) {
                    DrawStep(onCancel = onDismiss, onDone = { signature = it })
                } else {
                    PlaceStep(
                        pdf = pdf,
                        pageCount = pageCount,
                        initialPage = initialPage,
                        signature = drawn,
                        onRedraw = { signature = null },
                        onCancel = onDismiss,
                        onApply = onApply,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.DrawStep(onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
    // One flat list of points; null separates one pen stroke from the next.
    val points = remember { mutableStateListOf<Offset?>() }
    val strokePx = with(LocalDensity.current) { STROKE_WIDTH.toPx() }

    Text(stringResource(R.string.sign_draw_title), style = MaterialTheme.typography.titleLarge)
    Text(
        stringResource(R.string.sign_draw_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            if (points.isNotEmpty()) points.add(null)
                            points.add(start)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            points.add(change.position)
                        },
                    )
                },
        ) {
            splitStrokes(points).forEach { run ->
                if (run.size == 1) {
                    drawCircle(InkColor, radius = strokePx / 2, center = run.first())
                } else {
                    drawPath(
                        smoothPath(run),
                        InkColor,
                        style = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        OutlinedButton(onClick = { points.clear() }, enabled = points.isNotEmpty()) {
            Text(stringResource(R.string.clear))
        }
        Button(
            enabled = points.isNotEmpty(),
            onClick = { buildSignatureBitmap(splitStrokes(points), strokePx)?.let(onDone) },
        ) { Text(stringResource(R.string.sign_next)) }
    }
}

@Composable
private fun ColumnScope.PlaceStep(
    pdf: File,
    pageCount: Int,
    initialPage: Int,
    signature: Bitmap,
    onRedraw: () -> Unit,
    onCancel: () -> Unit,
    onApply: (page: Int, signature: Bitmap, centerX: Float, centerY: Float, widthFraction: Float) -> Unit,
) {
    var pageIndex by remember { mutableIntStateOf(initialPage.coerceIn(0, pageCount - 1)) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var centerX by remember { mutableFloatStateOf(0.5f) }
    var centerY by remember { mutableFloatStateOf(0.82f) }
    var widthFraction by remember { mutableFloatStateOf(0.35f) }
    val signatureAspect = signature.width.toFloat() / signature.height

    LaunchedEffect(pageIndex) {
        pageBitmap = null
        pageBitmap = withContext(Dispatchers.IO) {
            PdfEditor.renderPageFromFile(pdf, pageIndex, PREVIEW_DIMENSION_PX, 0)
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
        stringResource(R.string.sign_place_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )

    BoxWithConstraints(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = pageBitmap
        if (bitmap == null) {
            CircularProgressIndicator()
        } else {
            val density = LocalDensity.current
            val pageAspect = bitmap.width.toFloat() / bitmap.height
            val fit = minOf(maxWidth.value / bitmap.width, maxHeight.value / bitmap.height)
            val pageWidth = (bitmap.width * fit).dp
            val pageHeight = (bitmap.height * fit).dp
            val widthPx = with(density) { pageWidth.toPx() }
            val heightPx = with(density) { pageHeight.toPx() }
            val box = SignatureLayout.box(centerX, centerY, widthFraction, signatureAspect, pageAspect)

            Box(
                modifier = Modifier
                    .size(pageWidth, pageHeight)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    .pointerInput(widthPx, heightPx) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            centerX = (centerX + pan.x / widthPx).coerceIn(0f, 1f)
                            centerY = (centerY + pan.y / heightPx).coerceIn(0f, 1f)
                            widthFraction = (widthFraction * zoom).coerceIn(
                                SignatureLayout.MIN_WIDTH_FRACTION,
                                SignatureLayout.MAX_WIDTH_FRACTION,
                            )
                        }
                    },
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                Image(
                    bitmap = signature.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .offset { IntOffset((box.left * widthPx).toInt(), (box.top * heightPx).toInt()) }
                        .size(
                            with(density) { (box.width * widthPx).toDp() },
                            with(density) { (box.height * heightPx).toDp() },
                        )
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        OutlinedButton(onClick = onRedraw) { Text(stringResource(R.string.sign_redraw)) }
        Button(
            enabled = pageBitmap != null,
            onClick = { onApply(pageIndex, signature, centerX, centerY, widthFraction) },
        ) { Text(stringResource(R.string.sign_apply)) }
    }
}

/** Splits the flat point list (null = pen lifted) into one list per stroke. */
private fun splitStrokes(points: List<Offset?>): List<List<Offset>> {
    val runs = mutableListOf<MutableList<Offset>>()
    var current: MutableList<Offset>? = null
    for (point in points) {
        if (point == null) {
            current = null
        } else {
            if (current == null) current = mutableListOf<Offset>().also { runs.add(it) }
            current.add(point)
        }
    }
    return runs
}

/** Quadratic-smoothed path through [run] (midpoint technique) so strokes look like ink. */
private fun smoothPath(run: List<Offset>): Path = Path().apply {
    moveTo(run.first().x, run.first().y)
    for (i in 1 until run.size) {
        val previous = run[i - 1]
        val current = run[i]
        quadraticTo(
            previous.x, previous.y,
            (previous.x + current.x) / 2, (previous.y + current.y) / 2,
        )
    }
    lineTo(run.last().x, run.last().y)
}

/** Renders the strokes onto a tightly cropped transparent bitmap. */
private fun buildSignatureBitmap(runs: List<List<Offset>>, strokePx: Float): Bitmap? {
    val all = runs.flatten()
    if (all.isEmpty()) return null
    val margin = strokePx * 1.5f
    val minX = all.minOf { it.x } - margin
    val minY = all.minOf { it.y } - margin
    val width = ceil(all.maxOf { it.x } + margin - minX).toInt().coerceAtLeast(2)
    val height = ceil(all.maxOf { it.y } + margin - minY).toInt().coerceAtLeast(2)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val ink = android.graphics.Color.argb(255, 0x1A, 0x23, 0x7E) // same blue as [InkColor]
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL }
    for (run in runs) {
        if (run.size == 1) {
            canvas.drawCircle(run.first().x - minX, run.first().y - minY, strokePx / 2, dot)
        } else {
            val path = android.graphics.Path()
            path.moveTo(run.first().x - minX, run.first().y - minY)
            for (i in 1 until run.size) {
                val previous = run[i - 1]
                val current = run[i]
                path.quadTo(
                    previous.x - minX, previous.y - minY,
                    (previous.x + current.x) / 2 - minX, (previous.y + current.y) / 2 - minY,
                )
            }
            path.lineTo(run.last().x - minX, run.last().y - minY)
            canvas.drawPath(path, stroke)
        }
    }
    return bitmap
}
