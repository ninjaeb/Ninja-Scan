package com.ninja.scan.util

import java.io.File
import java.util.Locale

/** A shrunk PDF plus whether it actually fit under the requested size. */
data class CompressedPdf(val file: File, val sizeBytes: Long, val reachedTarget: Boolean)

/**
 * Plans how hard to compress a scan so it fits under a size limit (a typical
 * upload-portal restriction). Pure JVM so it is unit-tested; the repository
 * walks [steps] from gentlest to harshest and keeps the first one that fits.
 */
object CompressionPlanner {

    data class Step(val maxDimensionPx: Int, val jpegQuality: Int)

    /** Gentlest first. The first step matches the app's normal page quality. */
    val steps: List<Step> = listOf(
        Step(2480, 85),
        Step(2200, 80),
        Step(1900, 75),
        Step(1600, 70),
        Step(1400, 65),
        Step(1200, 60),
        Step(1000, 55),
        Step(800, 50),
        Step(640, 45),
    )

    const val MIN_TARGET_BYTES = 20L * 1024
    const val MAX_TARGET_BYTES = 50L * 1024 * 1024

    /** Common portal limits offered as one-tap choices. */
    val presetsBytes: List<Long> = listOf(200L * 1024, 500L * 1024, 1024L * 1024, 2L * 1024 * 1024)

    /**
     * Parses what a person types for a custom limit: "300", "300 kb", "1.5mb",
     * "1,5 MB". A bare number means KB. Returns bytes, or null when the text
     * isn't a number or falls outside [MIN_TARGET_BYTES]..[MAX_TARGET_BYTES].
     */
    fun parseTargetBytes(input: String): Long? {
        val text = input.trim().lowercase(Locale.US).replace(',', '.').replace(" ", "")
        val match = Regex("^(\\d+(?:\\.\\d+)?)(kb|mb|k|m)?$").matchEntire(text) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2]
        val bytes = if (unit == "mb" || unit == "m") number * 1024 * 1024 else number * 1024
        val rounded = bytes.toLong()
        return rounded.takeIf { it in MIN_TARGET_BYTES..MAX_TARGET_BYTES }
    }
}
