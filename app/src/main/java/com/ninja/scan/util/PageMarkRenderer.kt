package com.ninja.scan.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode

/**
 * Draws [PageMark]s onto an Android canvas. The editor preview and the final
 * flatten into the page both use this one function, so what the user sees is
 * what gets saved.
 */
object PageMarkRenderer {

    private const val PEN_COLOR = 0xFFD32F2F.toInt()
    private const val NOTE_COLOR = 0xFFB71C1C.toInt()
    private const val PEN_WIDTH_FRACTION = 0.0045f
    private const val NOTE_TEXT_FRACTION = 0.03f

    /**
     * @param preview true for the on-screen overlay: the highlight is a plain
     * translucent yellow because multiply-blending needs the page pixels
     * underneath, which an overlay doesn't have. The saved page uses multiply
     * so the text under a highlight stays dark and readable.
     */
    fun draw(canvas: Canvas, width: Float, height: Float, marks: List<PageMark>, preview: Boolean = false) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = PEN_COLOR
            strokeWidth = (width * PEN_WIDTH_FRACTION).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NOTE_COLOR
            textSize = width * NOTE_TEXT_FRACTION
        }
        for (mark in marks) {
            when (mark) {
                is PageMark.Redact -> {
                    fill.xfermode = null
                    fill.color = Color.BLACK
                    canvas.drawRect(mark.box.left * width, mark.box.top * height,
                        mark.box.right * width, mark.box.bottom * height, fill)
                }
                is PageMark.Highlight -> {
                    if (preview) {
                        fill.xfermode = null
                        fill.color = Color.argb(110, 255, 235, 59)
                    } else {
                        fill.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                        fill.color = Color.rgb(255, 235, 59)
                    }
                    canvas.drawRect(mark.box.left * width, mark.box.top * height,
                        mark.box.right * width, mark.box.bottom * height, fill)
                    fill.xfermode = null
                }
                is PageMark.Ink -> {
                    val pts = mark.points
                    if (pts.size >= 2) {
                        val path = Path().apply {
                            moveTo(pts.first().x * width, pts.first().y * height)
                            for (i in 1 until pts.size) {
                                val prev = pts[i - 1]
                                val cur = pts[i]
                                quadTo(
                                    prev.x * width, prev.y * height,
                                    (prev.x + cur.x) / 2 * width, (prev.y + cur.y) / 2 * height,
                                )
                            }
                            lineTo(pts.last().x * width, pts.last().y * height)
                        }
                        canvas.drawPath(path, pen)
                    }
                }
                is PageMark.Note -> {
                    val lineHeight = text.fontSpacing
                    var baseline = mark.y * height - text.ascent()
                    for (line in MarkGeometry.wrapNote(mark.text)) {
                        canvas.drawText(line, mark.x * width, baseline, text)
                        baseline += lineHeight
                    }
                }
            }
        }
    }
}
