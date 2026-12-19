package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressionPlannerTest {

    @Test fun stepsGetStrictlyHarsher() {
        val steps = CompressionPlanner.steps
        for (i in 1 until steps.size) {
            assertTrue(steps[i].maxDimensionPx < steps[i - 1].maxDimensionPx)
            assertTrue(steps[i].jpegQuality < steps[i - 1].jpegQuality)
        }
        assertTrue(steps.all { it.jpegQuality in 1..100 })
    }

    @Test fun bareNumberMeansKilobytes() {
        assertEquals(300L * 1024, CompressionPlanner.parseTargetBytes("300"))
    }

    @Test fun parsesUnitsAndCommaDecimals() {
        assertEquals(500L * 1024, CompressionPlanner.parseTargetBytes("500 KB"))
        assertEquals((1.5 * 1024 * 1024).toLong(), CompressionPlanner.parseTargetBytes("1.5mb"))
        assertEquals((1.5 * 1024 * 1024).toLong(), CompressionPlanner.parseTargetBytes("1,5 MB"))
        assertEquals(2L * 1024 * 1024, CompressionPlanner.parseTargetBytes(" 2M "))
    }

    @Test fun rejectsNonsenseAndOutOfRange() {
        assertNull(CompressionPlanner.parseTargetBytes(""))
        assertNull(CompressionPlanner.parseTargetBytes("abc"))
        assertNull(CompressionPlanner.parseTargetBytes("-5"))
        assertNull(CompressionPlanner.parseTargetBytes("5"))          // under 20 KB
        assertNull(CompressionPlanner.parseTargetBytes("100 mb"))     // over 50 MB
        assertNull(CompressionPlanner.parseTargetBytes("1.2.3 mb"))
    }
}
