package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextChunkerTest {

    @Test fun shortTextIsOneChunk() {
        assertEquals(listOf("hello\nworld"), TextChunker.chunk("hello\nworld", 100))
    }

    @Test fun splitsOnLineBoundariesWithinTheLimit() {
        val chunks = TextChunker.chunk("aaaa\nbbbb\ncccc", 9)
        assertEquals(listOf("aaaa\nbbbb", "cccc"), chunks)
    }

    @Test fun neverExceedsTheLimit() {
        val text = ("word ".repeat(300) + "\n").repeat(5)
        val chunks = TextChunker.chunk(text, 200)
        assertTrue(chunks.all { it.length <= 200 })
    }

    @Test fun overLongLinesAreSplitAtSpacesAndNothingIsLost() {
        val line = (1..120).joinToString(" ") { "w$it" }
        val chunks = TextChunker.chunk(line, 100)
        assertTrue(chunks.size > 1)
        assertEquals(line, chunks.joinToString(" "))
    }

    @Test fun blankTextHasNoChunks() {
        assertTrue(TextChunker.chunk("  \n \n", 50).isEmpty())
    }
}
