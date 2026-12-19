package com.ninja.scan.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * PDF Standard Security Handler, revision 4 (V=4, AES-128 / "AESV2"), as
 * specified in ISO 32000-1 §7.6. Opening the file requires [userPassword];
 * a random owner password is generated so nobody can strip the protection
 * with a known owner password.
 *
 * Pure JVM (no Android types) so it is unit-testable and can be checked
 * against independent PDF readers. RC4 is implemented here only because the
 * spec uses it to derive the O/U entries — the document content itself is
 * encrypted with AES-128-CBC.
 */
internal class PdfAesEncryption(
    userPassword: String,
    val documentId: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) },
    private val random: SecureRandom = SecureRandom(),
) {
    /** Allow everything once the file is open (-4 = all permission bits set). */
    private val permissions = -4

    private val ownerEntry: ByteArray
    private val userEntry: ByteArray
    private val fileKey: ByteArray

    init {
        require(documentId.size == 16) { "document id must be 16 bytes" }
        val user = padPassword(userPassword)
        val ownerPassword = ByteArray(16).also { random.nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        ownerEntry = computeOwnerEntry(padPassword(ownerPassword), user)
        fileKey = computeFileKey(user, ownerEntry, permissions, documentId)
        userEntry = computeUserEntry(fileKey, documentId)
    }

    /** Body of the /Encrypt dictionary (entries only, without the << >> delimiters). */
    fun encryptDictionaryBody(): String =
        "/Filter /Standard /V 4 /R 4 /Length 128 " +
            "/CF << /StdCF << /AuthEvent /DocOpen /CFM /AESV2 /Length 16 >> >> " +
            "/StmF /StdCF /StrF /StdCF " +
            "/O <${hex(ownerEntry)}> /U <${hex(userEntry)}> /P $permissions"

    /** The /ID array body for the trailer: `<id> <id>`. */
    fun idArray(): String = "[<${hex(documentId)}> <${hex(documentId)}>]"

    /**
     * Encrypts one stream or string belonging to indirect object
     * [objectNumber] (generation 0): a fresh random IV followed by the
     * AES-128-CBC/PKCS#5 ciphertext, per Algorithm 1.
     */
    fun encrypt(objectNumber: Int, data: ByteArray): ByteArray {
        val iv = ByteArray(16).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(objectKey(objectNumber), "AES"), IvParameterSpec(iv))
        return iv + cipher.doFinal(data)
    }

    /** Algorithm 1 for AES: MD5(fileKey + objNum[3 LE] + gen[2 LE] + "sAlT"). */
    private fun objectKey(objectNumber: Int): ByteArray {
        val md = MessageDigest.getInstance("MD5")
        md.update(fileKey)
        md.update(
            byteArrayOf(
                objectNumber.toByte(),
                (objectNumber shr 8).toByte(),
                (objectNumber shr 16).toByte(),
                0, 0, // generation number 0
            ),
        )
        md.update(byteArrayOf(0x73, 0x41, 0x6C, 0x54)) // "sAlT"
        return md.digest() // 16 bytes (key length 16 + 5 is capped at 16)
    }

    private companion object {
        val PAD = intArrayOf(
            0x28, 0xBF, 0x4E, 0x5E, 0x4E, 0x75, 0x8A, 0x41, 0x64, 0x00, 0x4E, 0x56, 0xFF, 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, 0xB6, 0xD0, 0x68, 0x3E, 0x80, 0x2F, 0x0C, 0xA9, 0xFE, 0x64, 0x53, 0x69, 0x7A,
        ).map { it.toByte() }.toByteArray()

        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }

        /** Truncates to 32 bytes / pads with the standard string (Algorithm 2 step a). */
        fun padPassword(password: String): ByteArray {
            val bytes = password.toByteArray(Charsets.ISO_8859_1).take(32).toByteArray()
            return bytes + PAD.copyOfRange(0, 32 - bytes.size)
        }

        fun md5(vararg parts: ByteArray): ByteArray {
            val md = MessageDigest.getInstance("MD5")
            parts.forEach(md::update)
            return md.digest()
        }

        /** Algorithm 3 (R>=3): the /O entry. */
        fun computeOwnerEntry(paddedOwner: ByteArray, paddedUser: ByteArray): ByteArray {
            var digest = md5(paddedOwner)
            repeat(50) { digest = md5(digest) }
            val key = digest.copyOf(16)
            var result = rc4(key, paddedUser)
            for (i in 1..19) result = rc4(xorKey(key, i), result)
            return result
        }

        /** Algorithm 2 (R4): the file encryption key. */
        fun computeFileKey(
            paddedUser: ByteArray,
            ownerEntry: ByteArray,
            permissions: Int,
            documentId: ByteArray,
        ): ByteArray {
            val p = byteArrayOf(
                permissions.toByte(), (permissions shr 8).toByte(),
                (permissions shr 16).toByte(), (permissions shr 24).toByte(),
            )
            var digest = md5(paddedUser, ownerEntry, p, documentId)
            repeat(50) { digest = md5(digest.copyOf(16)) }
            return digest.copyOf(16)
        }

        /** Algorithm 5 (R>=3): the /U entry. */
        fun computeUserEntry(fileKey: ByteArray, documentId: ByteArray): ByteArray {
            var result = rc4(fileKey, md5(PAD, documentId))
            for (i in 1..19) result = rc4(xorKey(fileKey, i), result)
            return result + ByteArray(16) // 16 arbitrary bytes pad it to 32
        }

        fun xorKey(key: ByteArray, value: Int): ByteArray =
            ByteArray(key.size) { (key[it].toInt() xor value).toByte() }

        /** Plain RC4 (only used for the O/U derivation required by the spec). */
        fun rc4(key: ByteArray, data: ByteArray): ByteArray {
            val s = IntArray(256) { it }
            var j = 0
            for (i in 0 until 256) {
                j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
                val t = s[i]; s[i] = s[j]; s[j] = t
            }
            val out = ByteArray(data.size)
            var a = 0
            var b = 0
            for (n in data.indices) {
                a = (a + 1) and 0xFF
                b = (b + s[a]) and 0xFF
                val t = s[a]; s[a] = s[b]; s[b] = t
                out[n] = (data[n].toInt() xor s[(s[a] + s[b]) and 0xFF]).toByte()
            }
            return out
        }
    }
}
