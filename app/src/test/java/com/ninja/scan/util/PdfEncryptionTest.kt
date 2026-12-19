package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

class PdfEncryptionTest {

    /** A real 24x32 JPEG (unit tests run against Android's JDK subset: no ImageIO/AWT). */
    private fun jpeg(): ByteArray = Base64.getDecoder().decode(TINY_JPEG_BASE64)

    private fun write(password: String?): Pair<File, ByteArray> {
        val file = File.createTempFile("enc", ".pdf").apply { deleteOnExit() }
        val writer = JpegPdfWriter(file, password)
        val page = jpeg()
        writer.addPage(page, 24, 32)
        writer.addPage(page, 24, 32)
        assertEquals(2, writer.finish())
        return file to page
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    @Test
    fun `no password writes a plain unencrypted pdf`() {
        for (password in listOf(null, "")) {
            val (file, page) = write(password)
            val bytes = file.readBytes()
            val text = String(bytes, Charsets.ISO_8859_1)
            assertFalse(text.contains("/Encrypt"))
            assertTrue(indexOf(bytes, page) >= 0)
        }
    }

    @Test
    fun `password writes an AES-128 encrypted pdf that hides the page images`() {
        val (file, page) = write("s3cret")
        val bytes = file.readBytes()
        val text = String(bytes, Charsets.ISO_8859_1)

        assertTrue(text.contains("/Encrypt"))
        assertTrue(text.contains("/Filter /Standard /V 4 /R 4"))
        assertTrue(text.contains("/CFM /AESV2"))
        assertTrue(text.contains("/ID [<"))
        assertEquals("/Encrypt must be referenced exactly once in the trailer", 1,
            Regex("/Encrypt \\d+ 0 R").findAll(text).count())
        // The JPEG payload must not appear in the clear.
        assertEquals(-1, indexOf(bytes, page))
        assertFalse(text.contains("/Im0 Do"))
    }

    @Test
    fun `xref offsets stay correct when encrypted`() {
        val (file, _) = write("s3cret")
        val text = String(file.readBytes(), Charsets.ISO_8859_1)
        val xrefStart = text.lastIndexOf("xref")
        val entries = text.substring(xrefStart).lines()
            .filter { it.matches(Regex("\\d{10} \\d{5} [nf] ?")) }
        entries.drop(1).forEachIndexed { index, entry ->
            val offset = entry.substringBefore(' ').toInt()
            assertTrue(
                "object ${index + 1} should start at its xref offset",
                text.startsWith("${index + 1} 0 obj", offset),
            )
        }
    }

    @Test
    fun `stream length matches the encrypted bytes`() {
        val (file, _) = write("s3cret")
        val text = String(file.readBytes(), Charsets.ISO_8859_1)
        Regex("/Length (\\d+) >>\\nstream\\n").findAll(text).forEach { match ->
            val length = match.groupValues[1].toInt()
            val start = match.range.last + 1
            assertEquals("\nendstream", text.substring(start + length, start + length + 10))
            assertEquals("AES streams are IV (16) + whole 16-byte blocks", 0, length % 16)
        }
    }

    @Test
    fun `encrypting the same data twice gives different output`() {
        val enc = PdfAesEncryption("pw")
        val data = ByteArray(40) { it.toByte() }
        val a = enc.encrypt(5, data)
        val b = enc.encrypt(5, data)
        assertNotEquals(a.toList(), b.toList())
        assertEquals(16 + 48, a.size) // IV + 40 bytes padded to 48
    }

    private companion object {
        const val TINY_JPEG_BASE64 =
        "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAoHBwgHBgoICAgLCgoLDhgQDg0NDh0VFhEYIx8lJCIfIiEmKzcvJik0KS" +
        "EiMEExNDk7Pj4+JS5ESUM8SDc9Pjv/2wBDAQoLCw4NDhwQEBw7KCIoOzs7Ozs7Ozs7Ozs7Ozs7Ozs7Ozs7Ozs7Ozs7" +
        "Ozs7Ozs7Ozs7Ozs7Ozs7Ozs7Ozs7Ozv/wAARCAAgABgDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAw" +
        "QFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkK" +
        "FhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmq" +
        "KjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEB" +
        "AQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRob" +
        "HBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOE" +
        "hYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+P" +
        "n6/9oADAMBAAIRAxEAPwDzW3tOnFadvadOKnt7TpxWnb2nTiuytiDfLsVsQW9p04orat7TpxRXmTxGp9vh8V7hTt7T" +
        "pxWnb2nTirFvadOK07e06cVyVsQfkWXYrYgt7TpxRW1b2vTiivNniNT7fD4r3D//2Q=="
    }
}
