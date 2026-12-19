package com.ninja.scan.util

/**
 * Splits long text into pieces the on-device translator handles well, on
 * line boundaries where possible so the pieces rejoin into the same layout.
 * Pure JVM so it is unit-tested.
 */
object TextChunker {

    fun chunk(text: String, maxChars: Int = 900): List<String> {
        require(maxChars > 0)
        val chunks = mutableListOf<String>()
        var current = StringBuilder()
        fun flush() {
            if (current.isNotBlank()) chunks.add(current.toString().trimEnd())
            current = StringBuilder()
        }
        for (rawLine in text.lines()) {
            var line = rawLine
            while (line.length > maxChars) {
                // Break an over-long line at the last space (or sentence end) before the limit.
                val cut = line.take(maxChars)
                val at = maxOf(cut.lastIndexOf(' '), cut.lastIndexOf('。'), cut.lastIndexOf('.')).takeIf { it > maxChars / 2 }
                    ?: maxChars - 1
                flush()
                chunks.add(line.take(at + 1).trimEnd())
                line = line.drop(at + 1).trimStart()
            }
            if (current.isNotEmpty() && current.length + 1 + line.length > maxChars) flush()
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        flush()
        return chunks
    }
}
