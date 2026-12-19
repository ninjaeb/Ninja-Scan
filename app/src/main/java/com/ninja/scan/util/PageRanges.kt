package com.ninja.scan.util

/** Formats page selections for human-readable titles. Pure JVM, unit-tested. */
object PageRanges {

    /**
     * Turns 0-based page [indices] into a compact 1-based description:
     * `[0, 1, 2, 5]` -> `"1–3, 6"`. Duplicates and order are ignored.
     */
    fun format(indices: Collection<Int>): String {
        val pages = indices.map { it + 1 }.filter { it >= 1 }.distinct().sorted()
        if (pages.isEmpty()) return ""
        val parts = mutableListOf<String>()
        var start = pages.first()
        var previous = start
        for (page in pages.drop(1) + Int.MAX_VALUE) {
            if (page == previous + 1) {
                previous = page
                continue
            }
            parts.add(
                when {
                    start == previous -> "$start"
                    previous == start + 1 -> "$start, $previous"
                    else -> "$start–$previous"
                }
            )
            start = page
            previous = page
        }
        return parts.joinToString(", ")
    }
}
