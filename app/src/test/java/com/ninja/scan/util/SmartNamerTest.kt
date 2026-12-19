package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartNamerTest {

    @Test
    fun `blank text gives no suggestion`() {
        assertNull(SmartNamer.suggest(""))
        assertNull(SmartNamer.suggest("   \n  \n"))
    }

    @Test
    fun `invoice keyword and company line combine with the date`() {
        val text = "Shopee Malaysia\nTAX INVOICE\nNo. 000123\nTotal RM 120.00"
        assertEquals(
            "Invoice – Shopee Malaysia – 18 Dec 2026",
            SmartNamer.suggest(text, "18 Dec 2026"),
        )
    }

    @Test
    fun `type is not repeated when the headline already contains it`() {
        val text = "Official Receipt\nPaid in full"
        assertEquals("Official Receipt", SmartNamer.suggest(text))
    }

    @Test
    fun `numeric and contact lines are skipped as headlines`() {
        val text = "012-3456789\nhello@example.com\nwww.example.com\n12/03/2025\nAcme Sdn Bhd\nAddress line"
        assertEquals("Acme Sdn Bhd", SmartNamer.suggest(text))
    }

    @Test
    fun `long headline is cut at a word boundary`() {
        val text = "Annual general meeting minutes of the neighbourhood"
        assertEquals("Annual general meeting minutes of the", SmartNamer.suggest(text))
    }

    @Test
    fun `malay and chinese keywords are recognised`() {
        assertEquals("Receipt", SmartNamer.suggest("RESIT\n1234", null)?.substringBefore(" – "))
        assertEquals("Invoice", SmartNamer.suggest("发票\n金额 100", null)?.substringBefore(" – "))
    }

    @Test
    fun `sentence-length lines are not used as headings`() {
        val text = "The quick brown fox jumps over the lazy dog near the riverbank today"
        assertNull(SmartNamer.suggest(text))
    }

    @Test
    fun `only noise gives no suggestion`() {
        assertNull(SmartNamer.suggest("123\n45.67\n--\n8"))
    }

    @Test
    fun `punctuation around a heading is trimmed`() {
        assertEquals("Meeting Notes", SmartNamer.suggest("=== Meeting Notes ===\nitem one"))
    }
}
