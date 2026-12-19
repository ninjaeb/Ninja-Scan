package com.ninja.scan.util

/**
 * Where a signature sits on a page, as fractions of the page, so the live
 * preview in the sign dialog and the final stamp onto the page bitmap use
 * exactly the same maths. Pure JVM, unit-tested.
 */
object SignatureLayout {

    const val MIN_WIDTH_FRACTION = 0.08f
    const val MAX_WIDTH_FRACTION = 0.9f

    /** Left/top/width/height, each as a fraction (0..1) of the page's width or height. */
    data class Box(val left: Float, val top: Float, val width: Float, val height: Float)

    /**
     * [centerX]/[centerY] are the desired centre, [widthFraction] the desired
     * width (fraction of page width). [signatureAspect] and [pageAspect] are
     * width/height ratios. The result is kept entirely inside the page.
     */
    fun box(
        centerX: Float,
        centerY: Float,
        widthFraction: Float,
        signatureAspect: Float,
        pageAspect: Float,
    ): Box {
        val sigAspect = signatureAspect.coerceAtLeast(0.01f)
        val pgAspect = pageAspect.coerceAtLeast(0.01f)
        // A very wide/tall signature must still fit the page height.
        val maxWidth = minOf(MAX_WIDTH_FRACTION, sigAspect / pgAspect)
        val width = widthFraction.coerceIn(minOf(MIN_WIDTH_FRACTION, maxWidth), maxWidth)
        val height = width * pgAspect / sigAspect
        val left = (centerX - width / 2).coerceIn(0f, 1f - width)
        val top = (centerY - height / 2).coerceIn(0f, 1f - height)
        return Box(left, top, width, height)
    }
}
