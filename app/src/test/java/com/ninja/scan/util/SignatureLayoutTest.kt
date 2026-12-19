package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureLayoutTest {

    private val eps = 1e-4f

    @Test
    fun `centred signature keeps its width and derives height from aspect ratios`() {
        // A4-ish page (0.7 w/h), signature 3:1, 30% of the page width.
        val box = SignatureLayout.box(0.5f, 0.5f, 0.3f, 3f, 0.7f)
        assertEquals(0.3f, box.width, eps)
        assertEquals(0.3f * 0.7f / 3f, box.height, eps)
        assertEquals(0.35f, box.left, eps)
        assertEquals(0.5f - box.height / 2, box.top, eps)
    }

    @Test
    fun `box is pushed back inside the page at the edges`() {
        val topLeft = SignatureLayout.box(0f, 0f, 0.3f, 3f, 0.7f)
        assertEquals(0f, topLeft.left, eps)
        assertEquals(0f, topLeft.top, eps)
        val bottomRight = SignatureLayout.box(1f, 1f, 0.3f, 3f, 0.7f)
        assertEquals(1f, bottomRight.left + bottomRight.width, eps)
        assertEquals(1f, bottomRight.top + bottomRight.height, eps)
    }

    @Test
    fun `width is clamped to the allowed range`() {
        assertEquals(SignatureLayout.MIN_WIDTH_FRACTION, SignatureLayout.box(0.5f, 0.5f, 0.001f, 3f, 0.7f).width, eps)
        assertEquals(SignatureLayout.MAX_WIDTH_FRACTION, SignatureLayout.box(0.5f, 0.5f, 5f, 3f, 0.7f).width, eps)
    }

    @Test
    fun `a tall signature never becomes taller than the page`() {
        val box = SignatureLayout.box(0.5f, 0.5f, 0.9f, 0.2f, 0.7f)
        assertTrue(box.height <= 1f + eps)
        assertTrue(box.top >= 0f && box.top + box.height <= 1f + eps)
    }
}
