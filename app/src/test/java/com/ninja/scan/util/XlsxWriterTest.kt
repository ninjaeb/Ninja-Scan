package com.ninja.scan.util

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XlsxWriterTest {

    private fun sheetOf(bytes: ByteArray): String {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "xl/worksheets/sheet1.xml") return zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        error("sheet1.xml missing")
    }

    @Test fun numbersAreRealNumericCells() {
        val out = ByteArrayOutputStream()
        XlsxWriter.writeCells(
            out, "Receipts",
            listOf(
                listOf(XlsxCell.Text("Total")),
                listOf(XlsxCell.Num("12.50"), XlsxCell.Num(""), XlsxCell.Text("a & b")),
            ),
        )
        val xml = sheetOf(out.toByteArray())
        assertTrue(xml.contains("<c><v>12.50</v></c>"))
        assertTrue("blank number writes an empty cell", xml.contains("<c/>"))
        assertTrue(xml.contains("a &amp; b"))
        assertFalse("numbers must not be stored as strings", xml.contains("<t xml:space=\"preserve\">12.50</t>"))
    }

    @Test fun plainWriteStillProducesTextCells() {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(out, "Contacts", listOf("Name"), listOf(listOf("Ada")))
        val xml = sheetOf(out.toByteArray())
        assertTrue(xml.contains("<t xml:space=\"preserve\">Name</t>"))
        assertTrue(xml.contains("<t xml:space=\"preserve\">Ada</t>"))
    }
}
