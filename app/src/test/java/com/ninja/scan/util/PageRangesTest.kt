package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PageRangesTest {
    @Test fun `single page`() = assertEquals("3", PageRanges.format(listOf(2)))

    @Test fun `consecutive pages become a range`() =
        assertEquals("1–4", PageRanges.format(listOf(0, 1, 2, 3)))

    @Test fun `two adjacent pages are listed, not ranged`() =
        assertEquals("2, 3", PageRanges.format(listOf(1, 2)))

    @Test fun `gaps make separate groups and order and duplicates are ignored`() =
        assertEquals("1–3, 6, 8–10", PageRanges.format(listOf(9, 0, 1, 2, 5, 7, 8, 8)))

    @Test fun `empty selection gives empty text`() = assertEquals("", PageRanges.format(emptyList()))
}
