package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkGeometryTest {

    @Test fun dragInAnyDirectionGivesOrderedBox() {
        val box = MarkGeometry.boxFromDrag(0.6f, 0.7f, 0.2f, 0.3f)!!
        assertEquals(0.2f, box.left, 0f)
        assertEquals(0.6f, box.right, 0f)
        assertEquals(0.3f, box.top, 0f)
        assertEquals(0.7f, box.bottom, 0f)
    }

    @Test fun boxIsClampedToThePage() {
        val box = MarkGeometry.boxFromDrag(-0.2f, 0.5f, 1.4f, 0.9f)!!
        assertEquals(0f, box.left, 0f)
        assertEquals(1f, box.right, 0f)
    }

    @Test fun tinyDragsAreIgnored() {
        assertNull(MarkGeometry.boxFromDrag(0.5f, 0.5f, 0.505f, 0.6f))
        assertNull(MarkGeometry.boxFromDrag(0.5f, 0.5f, 0.6f, 0.502f))
        assertNotNull(MarkGeometry.boxFromDrag(0.5f, 0.5f, 0.52f, 0.52f))
    }

    @Test fun strokeNeedsTwoPoints() {
        assertFalse(MarkGeometry.isUsableStroke(listOf(MarkPoint(0.1f, 0.1f))))
        assertTrue(MarkGeometry.isUsableStroke(listOf(MarkPoint(0.1f, 0.1f), MarkPoint(0.2f, 0.2f))))
    }

    @Test fun wrapsAtWordBoundaries() {
        val lines = MarkGeometry.wrapNote("the quick brown fox jumps over the lazy dog", 15)
        assertEquals(listOf("the quick brown", "fox jumps over", "the lazy dog"), lines)
        assertTrue(lines.all { it.length <= 15 })
    }

    @Test fun keepsExplicitLineBreaksAndSkipsBlankLines() {
        assertEquals(listOf("one", "two"), MarkGeometry.wrapNote("one\n\ntwo", 10))
    }

    @Test fun splitsWordsLongerThanALine() {
        val lines = MarkGeometry.wrapNote("abcdefghijklmnop", 6)
        assertEquals(listOf("abcdef", "ghijkl", "mnop"), lines)
    }

    @Test fun truncatesVeryLongNotes() {
        val lines = MarkGeometry.wrapNote("word ".repeat(500), 20)
        assertTrue(lines.joinToString(" ").length <= MarkGeometry.MAX_NOTE_CHARS)
    }

    @Test fun emptyTextHasNoLines() {
        assertTrue(MarkGeometry.wrapNote("   \n  ").isEmpty())
    }
}
