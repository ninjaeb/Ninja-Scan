package com.ninja.scan.util

/**
 * One annotation on a page. Every coordinate is a fraction of the page
 * (0..1 across, 0..1 down) so the same mark lands in the same place on the
 * on-screen preview and on the full-resolution page it is flattened into.
 * Pure JVM so the geometry and wrapping are unit-tested.
 */
sealed interface PageMark {

    /** Opaque black box: permanently hides whatever it covers once flattened. */
    data class Redact(val box: MarkBox) : PageMark

    /** Yellow marker over text; the text underneath stays readable. */
    data class Highlight(val box: MarkBox) : PageMark

    /** Freehand pen stroke through [points] as (x, y) fractions. */
    data class Ink(val points: List<MarkPoint>) : PageMark

    /** A text note whose top-left corner sits at ([x], [y]). */
    data class Note(val text: String, val x: Float, val y: Float) : PageMark
}

data class MarkPoint(val x: Float, val y: Float)

data class MarkBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

object MarkGeometry {

    /** Drags smaller than this (as a page fraction) are treated as accidental taps. */
    const val MIN_BOX_FRACTION = 0.01f

    /** Longest note we keep, so a pasted essay can't overflow the page. */
    const val MAX_NOTE_CHARS = 240

    /** Wrap width for notes, in characters; also bounds a note's width on the page. */
    const val NOTE_WRAP_CHARS = 26

    /**
     * Builds an ordered, page-clamped box from two drag corners given as
     * fractions, or null when the drag is too small in either direction.
     */
    fun boxFromDrag(x1: Float, y1: Float, x2: Float, y2: Float): MarkBox? {
        val left = minOf(x1, x2).coerceIn(0f, 1f)
        val right = maxOf(x1, x2).coerceIn(0f, 1f)
        val top = minOf(y1, y2).coerceIn(0f, 1f)
        val bottom = maxOf(y1, y2).coerceIn(0f, 1f)
        if (right - left < MIN_BOX_FRACTION || bottom - top < MIN_BOX_FRACTION) return null
        return MarkBox(left, top, right, bottom)
    }

    /** A stroke needs at least two points to be worth keeping. */
    fun isUsableStroke(points: List<MarkPoint>): Boolean = points.size >= 2

    /**
     * Greedy word wrap to [maxChars] per line, keeping explicit line breaks.
     * Over-long words are split rather than overflowing.
     */
    fun wrapNote(text: String, maxChars: Int = NOTE_WRAP_CHARS): List<String> {
        require(maxChars > 0)
        val lines = mutableListOf<String>()
        for (paragraph in text.take(MAX_NOTE_CHARS).lines()) {
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var line = StringBuilder()
            for (rawWord in words) {
                var word = rawWord
                while (word.length > maxChars) {
                    if (line.isNotEmpty()) { lines.add(line.toString()); line = StringBuilder() }
                    lines.add(word.take(maxChars))
                    word = word.drop(maxChars)
                }
                if (line.isEmpty()) {
                    line.append(word)
                } else if (line.length + 1 + word.length <= maxChars) {
                    line.append(' ').append(word)
                } else {
                    lines.add(line.toString())
                    line = StringBuilder(word)
                }
            }
            if (line.isNotEmpty()) lines.add(line.toString())
        }
        return lines
    }
}
