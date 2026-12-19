package com.ninja.scan.util

import com.ninja.scan.util.VcardWriter.Contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VcardWriterTest {

    private fun lines(vcf: String): List<String> =
        vcf.split("\r\n").filter { it.isNotEmpty() }

    @Test
    fun `full contact produces a well-formed vcard 3_0`() {
        val vcf = VcardWriter.build(
            listOf(
                Contact(
                    name = "Nurul Aisyah", company = "Acme Sdn Bhd", jobTitle = "Sales Manager",
                    phone = "+60 12-345 6789", email = "nurul@acme.my", website = "https://acme.my",
                    address = "1 Jalan Ampang\n50450 Kuala Lumpur", notes = "Met at expo",
                    tags = listOf("Client", "KL"),
                ),
            ),
        )
        val l = lines(vcf)
        assertEquals("BEGIN:VCARD", l.first())
        assertEquals("END:VCARD", l.last())
        assertTrue(l.contains("VERSION:3.0"))
        assertTrue(l.contains("FN:Nurul Aisyah"))
        assertTrue(l.contains("N:Aisyah;Nurul;;;"))
        assertTrue(l.contains("ORG:Acme Sdn Bhd"))
        assertTrue(l.contains("TITLE:Sales Manager"))
        assertTrue(l.contains("TEL;TYPE=WORK,VOICE:+60 12-345 6789"))
        assertTrue(l.contains("EMAIL;TYPE=INTERNET,WORK:nurul@acme.my"))
        assertTrue(l.contains("URL:https://acme.my"))
        assertTrue(l.contains("ADR;TYPE=WORK:;;1 Jalan Ampang\\n50450 Kuala Lumpur;;;;"))
        assertTrue(l.contains("NOTE:Met at expo"))
        assertTrue(l.contains("CATEGORIES:Client,KL"))
        assertTrue(vcf.endsWith("\r\n"))
    }

    @Test
    fun `special characters are escaped`() {
        val vcf = VcardWriter.build(listOf(Contact(name = "A", company = "Smith, Jones; & Co\\")))
        assertTrue(vcf.contains("ORG:Smith\\, Jones\\; & Co\\\\"))
    }

    @Test
    fun `chinese names stay whole in the family slot`() {
        val vcf = VcardWriter.build(listOf(Contact(name = "陈大文", phone = "123")))
        assertTrue(vcf.contains("FN:陈大文"))
        assertTrue(vcf.contains("N:陈大文;;;;"))
    }

    @Test
    fun `cards with nothing usable are skipped and others fall back to company`() {
        val vcf = VcardWriter.build(
            listOf(
                Contact(name = " ", notes = "orphan note only"),
                Contact(name = "", company = "Only Company"),
            ),
        )
        assertEquals(1, Regex("BEGIN:VCARD").findAll(vcf).count())
        assertTrue(vcf.contains("FN:Only Company"))
        assertFalse(vcf.contains("orphan"))
    }

    @Test
    fun `long lines fold at 75 octets without splitting characters`() {
        val longNote = "备注".repeat(60) + " end"
        val vcf = VcardWriter.build(listOf(Contact(name = "X", notes = longNote)))
        val physical = vcf.split("\r\n")
        assertTrue(physical.all { it.toByteArray(Charsets.UTF_8).size <= 75 })
        // Unfolding (drop CRLF+space) restores the original value exactly.
        val unfolded = vcf.replace("\r\n ", "")
        assertTrue(unfolded.contains("NOTE:$longNote"))
    }
}
