package com.ninja.scan.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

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
    fun `no password writes a plain unencrypted pdf 1_4`() {
        for (password in listOf(null, "")) {
            val (file, page) = write(password)
            val bytes = file.readBytes()
            val text = String(bytes, Charsets.ISO_8859_1)
            assertFalse(text.contains("/Encrypt"))
            assertTrue(text.startsWith("%PDF-1.4"))
            assertTrue(indexOf(bytes, page) >= 0)
        }
    }

    @Test
    fun `password writes a PDF 2_0 AES-256 encrypted pdf that hides the page images`() {
        val (file, page) = write("s3cret")
        val bytes = file.readBytes()
        val text = String(bytes, Charsets.ISO_8859_1)

        assertTrue(text.startsWith("%PDF-2.0"))
        assertTrue(text.contains("/Encrypt"))
        assertTrue(text.contains("/Filter /Standard /V 5 /R 6 /Length 256"))
        assertTrue(text.contains("/CFM /AESV3 /Length 32"))
        assertFalse("no AES-128 / RC4 leftovers", text.contains("AESV2") || text.contains("/R 4"))
        assertTrue(text.contains("/ID [<"))
        assertEquals("/Encrypt must be referenced exactly once in the trailer", 1,
            Regex("/Encrypt \\d+ 0 R").findAll(text).count())
        // Entry sizes from ISO 32000-2: U/O 48 bytes, UE/OE 32, Perms 16.
        assertEquals(48, entry(text, "U").size)
        assertEquals(48, entry(text, "O").size)
        assertEquals(32, entry(text, "UE").size)
        assertEquals(32, entry(text, "OE").size)
        assertEquals(16, entry(text, "Perms").size)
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
        val enc = PdfAesEncryption("pw12")
        val data = ByteArray(40) { it.toByte() }
        val a = enc.encrypt(data)
        val b = enc.encrypt(data)
        assertNotEquals(a.toList(), b.toList())
        assertEquals(16 + 48, a.size) // IV + 40 bytes padded to 48
    }

    @Test
    fun `each file gets its own random key and random owner password`() {
        val first = PdfAesEncryption("pw12").encryptDictionaryBody()
        val second = PdfAesEncryption("pw12").encryptDictionaryBody()
        for (name in listOf("U", "UE", "O", "OE")) {
            assertNotEquals(name, entryOf(first, name).toList(), entryOf(second, name).toList())
        }
    }

    /**
     * Algorithm 2.B known answers. Both vectors were produced by pypdf's
     * independent implementation, so they check the SHA-2 round loop (which
     * mixes SHA-256/384/512 depending on the data) rather than this code
     * agreeing with itself.
     */
    @Test
    fun `algorithm 2B hash matches independent implementation`() {
        val user = PdfAesEncryption.hash("s3cret".toByteArray(), ByteArray(8) { it.toByte() }, ByteArray(0))
        assertEquals("70c9c4bda2a69733ecd276269e93de10edef68f4a75561d4024d6181e098aa81", user.hexLower())

        val owner = PdfAesEncryption.hash(
            "owner-password-0123456789abcdef".toByteArray(),
            ByteArray(8) { (8 + it).toByte() },
            ByteArray(48) { (100 + it).toByte() },
        )
        assertEquals("e7ff7799c8f32c637cbf7b2914ecd7103f51198fdc3c74beb57a7c5a4d4eb623", owner.hexLower())
    }

    /** Opens the file the way a reader does: validate the password, unwrap the key, decrypt. */
    @Test
    fun `user password opens the file and a wrong one is rejected`() {
        val (file, page) = write("s3cret")
        val text = String(file.readBytes(), Charsets.ISO_8859_1)

        assertNull(unlockWithUserPassword(text, "wrong-password"))
        assertNull(unlockWithUserPassword(text, "s3cre"))
        assertNull(unlockWithUserPassword(text, "S3CRET"))
        val key = unlockWithUserPassword(text, "s3cret")
        assertNotNull(key)
        assertEquals(32, key!!.size)

        // /Perms decrypts under the file key to P, then "adb".
        val perms = PdfAesEncryption.aesNoPadding(Cipher.DECRYPT_MODE, key, entry(text, "Perms"), ecb = true)
        assertEquals(-4, ByteBuffer.wrap(perms, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int)
        assertEquals("Tadb", String(perms, 8, 4, Charsets.ISO_8859_1))

        // The image stream decrypts with the file key directly (no per-object key).
        val match = Regex("/Filter /DCTDecode /Length (\\d+) >>\\nstream\\n").find(text)!!
        val start = match.range.last + 1
        val stream = text.substring(start, start + match.groupValues[1].toInt()).toByteArray(Charsets.ISO_8859_1)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(stream.copyOfRange(0, 16)))
        assertArrayEquals(page, cipher.doFinal(stream.copyOfRange(16, stream.size)))
    }

    @Test
    fun `owner password unwraps the same file key as the user password`() {
        val owner = "owner-password-0123456789abcdef"
        val enc = PdfAesEncryption("s3cret", ownerPassword = owner)
        val dictionary = enc.encryptDictionaryBody()
        val userKey = unlockWithUserPassword(dictionary, "s3cret")!!

        // Algorithm 12: validate against /O with /U as extra data, unwrap /OE.
        val o = entryOf(dictionary, "O")
        val u = entryOf(dictionary, "U")
        val ownerBytes = owner.toByteArray()
        assertArrayEquals(
            o.copyOfRange(0, 32),
            PdfAesEncryption.hash(ownerBytes, o.copyOfRange(32, 40), u),
        )
        val ownerKey = PdfAesEncryption.aesNoPadding(
            Cipher.DECRYPT_MODE,
            PdfAesEncryption.hash(ownerBytes, o.copyOfRange(40, 48), u),
            entryOf(dictionary, "OE"),
        )
        assertArrayEquals(userKey, ownerKey)
    }

    @Test
    fun `passwords that are not printable ASCII are rejected`() {
        for (bad in listOf("pässword", "密码密码", "tab\tbed")) {
            assertTrue("'$bad'", runCatching { PdfAesEncryption(bad) }.isFailure)
        }
        assertTrue(runCatching { PdfAesEncryption("a ~!Z09 {}") }.isSuccess)
    }

    // --- helpers -------------------------------------------------------

    private fun ByteArray.hexLower(): String = joinToString("") { "%02x".format(it) }

    /** The hex string entry `/<name> <...>` from the /Encrypt dictionary, as bytes. */
    private fun entryOf(text: String, name: String): ByteArray {
        val hex = Regex("/$name <([0-9A-Fa-f]+)>").find(text)?.groupValues?.get(1)
            ?: error("no /$name entry")
        return ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    private fun entry(text: String, name: String) = entryOf(text, name)

    /** Algorithm 11 + unwrapping /UE: the file key, or null if the password is wrong. */
    private fun unlockWithUserPassword(text: String, password: String): ByteArray? {
        val u = entryOf(text, "U")
        val bytes = password.toByteArray()
        val check = PdfAesEncryption.hash(bytes, u.copyOfRange(32, 40), ByteArray(0))
        if (!check.contentEquals(u.copyOfRange(0, 32))) return null
        val wrapKey = PdfAesEncryption.hash(bytes, u.copyOfRange(40, 48), ByteArray(0))
        return PdfAesEncryption.aesNoPadding(Cipher.DECRYPT_MODE, wrapKey, entryOf(text, "UE"))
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
