package com.ninja.scan.util

/**
 * Files documents under a folder (a document tag) named after what they are:
 * Invoice, Receipt, Contract and so on, using the same type detection as
 * [SmartNamer]. Pure JVM, unit-testable.
 */
object SmartFolders {

    /** What the planner needs to know about one document. */
    data class Candidate(val scanId: Long, val ocrText: String, val hasTags: Boolean)

    /**
     * Groups the *untagged* documents whose type can be recognised, as
     * type label -> document ids. A document the user has already tagged is
     * left alone, and so is one whose text gives no clear type. The biggest
     * folders come first.
     */
    fun plan(candidates: List<Candidate>): Map<String, List<Long>> {
        val grouped = linkedMapOf<String, MutableList<Long>>()
        for (candidate in candidates) {
            if (candidate.hasTags) continue
            val type = SmartNamer.detectType(candidate.ocrText) ?: continue
            grouped.getOrPut(type) { mutableListOf() }.add(candidate.scanId)
        }
        return grouped.entries
            .sortedWith(compareByDescending<Map.Entry<String, MutableList<Long>>> { it.value.size }.thenBy { it.key })
            .associate { it.key to it.value.toList() }
    }
}
