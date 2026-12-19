package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class DocxWriterTest {

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val parts = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                parts[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }
        return parts
    }

    private fun build(title: String?, text: String): Map<String, String> {
        val out = ByteArrayOutputStream()
        DocxWriter.write(out, title, text)
        return unzip(out.toByteArray())
    }

    @Test
    fun `contains the three required parts and every part is well-formed xml`() {
        val parts = build("My scan", "Hello\nWorld")
        assertEquals(
            setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"),
            parts.keys,
        )
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        parts.values.forEach { xml ->
            factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        }
    }

    @Test
    fun `each line becomes a paragraph and the title is bold`() {
        val xml = build("Invoice", "Line one\nLine two")["word/document.xml"]!!
        assertTrue(xml.contains("<w:b/>"))
        assertTrue(xml.contains(">Invoice</w:t>"))
        assertTrue(xml.contains(">Line one</w:t>"))
        assertTrue(xml.contains(">Line two</w:t>"))
        assertEquals(3, Regex("<w:p>").findAll(xml).count())
    }

    @Test
    fun `xml specials are escaped and control characters are dropped`() {
        val xml = build(null, "a < b & \"c\" > d\u0001\u0008 end")["word/document.xml"]!!
        assertTrue(xml.contains("a &lt; b &amp; &quot;c&quot; &gt; d end"))
        assertFalse(xml.contains("\u0001"))
    }

    @Test
    fun `chinese and malay text round-trips as utf-8`() {
        val xml = build(null, "发票 总额 RM100\nTarikh: 18 Disember")["word/document.xml"]!!
        assertTrue(xml.contains("发票 总额 RM100"))
        assertTrue(xml.contains("Tarikh: 18 Disember"))
    }

    @Test
    fun `runs of blank lines collapse to a single empty paragraph`() {
        val xml = build(null, "A\n\n\n\nB")["word/document.xml"]!!
        assertEquals(1, Regex("<w:p/>").findAll(xml).count())
    }
}
