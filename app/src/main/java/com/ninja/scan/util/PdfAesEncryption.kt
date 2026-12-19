package com.ninja.scan.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * PDF 2.0 Standard Security Handler, revision 6 (V=5, AES-256 / "AESV3"), as
 * specified in ISO 32000-2 §7.6. Opening the file requires [userPassword];
 * a random owner password is generated so nobody can strip the protection
 * with a known owner password.
 *
 * Unlike revisions 2-4, the file encryption key is not derived from the
 * passwords: it is a random 32-byte value that the /UE and /OE entries store
 * wrapped under keys derived from each password (Algorithm 2.B). Every
 * stream and string is then encrypted with that file key directly — there is
 * no per-object key derivation, no MD5 and no RC4.
 *
 * Pure JVM (no Android types) so it is unit-testable and can be checked
 * against independent PDF readers.
 */
internal class PdfAesEncryption(
    userPassword: String,
    val documentId: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) },
    private val random: SecureRandom = SecureRandom(),
    /** Random unless a test needs to open the file as owner with an independent reader. */
    ownerPassword: String = ByteArray(32).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) },
) {
    /** Allow everything once the file is open (-4 = all permission bits set). */
    private val permissions = -4

    private val fileKey = ByteArray(32).also { random.nextBytes(it) }

    private val userEntry: ByteArray // /U: 32-byte hash + validation salt + key salt
    private val userKeyEntry: ByteArray // /UE: file key wrapped under the user key
    private val ownerEntry: ByteArray // /O
    private val ownerKeyEntry: ByteArray // /OE
    private val permsEntry: ByteArray // /Perms

    init {
        require(documentId.size == 16) { "document id must be 16 bytes" }
        val user = passwordBytes(userPassword)
        val owner = passwordBytes(ownerPassword)

        // Algorithm 8: /U and /UE. The user entries hash with no extra data.
        val userValidationSalt = randomBytes(8)
        val userKeySalt = randomBytes(8)
        userEntry = hash(user, userValidationSalt, ByteArray(0)) + userValidationSalt + userKeySalt
        userKeyEntry = aesNoPadding(Cipher.ENCRYPT_MODE, hash(user, userKeySalt, ByteArray(0)), fileKey)

        // Algorithm 9: /O and /OE. The owner entries also mix in the whole /U.
        val ownerValidationSalt = randomBytes(8)
        val ownerKeySalt = randomBytes(8)
        ownerEntry = hash(owner, ownerValidationSalt, userEntry) + ownerValidationSalt + ownerKeySalt
        ownerKeyEntry = aesNoPadding(Cipher.ENCRYPT_MODE, hash(owner, ownerKeySalt, userEntry), fileKey)

        permsEntry = computePerms()
    }

    /** Body of the /Encrypt dictionary (entries only, without the << >> delimiters). */
    fun encryptDictionaryBody(): String =
        "/Filter /Standard /V 5 /R 6 /Length 256 " +
            "/CF << /StdCF << /AuthEvent /DocOpen /CFM /AESV3 /Length 32 >> >> " +
            "/StmF /StdCF /StrF /StdCF " +
            "/O <${hex(ownerEntry)}> /U <${hex(userEntry)}> " +
            "/OE <${hex(ownerKeyEntry)}> /UE <${hex(userKeyEntry)}> " +
            "/Perms <${hex(permsEntry)}> /P $permissions"

    /** The /ID array body for the trailer: `<id> <id>`. */
    fun idArray(): String = "[<${hex(documentId)}> <${hex(documentId)}>]"

    /**
     * Encrypts one stream or string: a fresh random IV followed by the
     * AES-256-CBC/PKCS#5 ciphertext, keyed directly by the file key
     * (Algorithm 1.A — the object number is not part of the key).
     */
    fun encrypt(data: ByteArray): ByteArray {
        val iv = randomBytes(16)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(fileKey, "AES"), IvParameterSpec(iv))
        return iv + cipher.doFinal(data)
    }

    private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { random.nextBytes(it) }

    /**
     * Algorithm 10: /Perms is the permissions word, an "encrypt metadata"
     * flag, the marker "adb" and 4 random bytes, encrypted as one AES-256 block
     * under the file key so a reader can tell /P was not tampered with.
     */
    private fun computePerms(): ByteArray {
        val block = ByteArray(16)
        for (i in 0 until 4) block[i] = (permissions shr (8 * i)).toByte()
        for (i in 4 until 8) block[i] = 0xFF.toByte() // P is sign-extended to 64 bits
        block[8] = 'T'.code.toByte() // /EncryptMetadata true (the default)
        block[9] = 'a'.code.toByte()
        block[10] = 'd'.code.toByte()
        block[11] = 'b'.code.toByte()
        randomBytes(4).copyInto(block, 12)
        return aesNoPadding(Cipher.ENCRYPT_MODE, fileKey, block, ecb = true)
    }

    internal companion object {
        /**
         * Passwords are used as their UTF-8 bytes, truncated to 127 bytes. The
         * spec runs non-ASCII passwords through SASLprep first, which this
         * does not implement — so only printable ASCII is accepted (the app's
         * password dialog already enforces that).
         */
        fun passwordBytes(password: String): ByteArray {
            require(password.all { it.code in 0x20..0x7E }) { "password must be printable ASCII" }
            return password.toByteArray(Charsets.UTF_8).copyOf(minOf(password.length, 127))
        }

        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }

        /**
         * Algorithm 2.B (ISO 32000-2): the revision 6 password hash. [udata]
         * is empty for the user password and the 48-byte /U entry for the
         * owner password.
         */
        fun hash(password: ByteArray, salt: ByteArray, udata: ByteArray): ByteArray {
            var k = MessageDigest.getInstance("SHA-256").digest(password + salt + udata)
            var round = 0
            while (true) {
                val k1 = password + k + udata
                val repeated = ByteArray(k1.size * 64)
                for (i in 0 until 64) k1.copyInto(repeated, i * k1.size)

                // AES-128-CBC, no padding: key = K[0..16), iv = K[16..32).
                val e = aesNoPadding(Cipher.ENCRYPT_MODE, k.copyOfRange(0, 16), repeated, iv = k.copyOfRange(16, 32))

                // The first 16 bytes of E as a big-endian number mod 3. 256 ≡ 1
                // (mod 3), so that is just the byte sum mod 3.
                val algorithm = when (e.take(16).sumOf { it.toInt() and 0xFF } % 3) {
                    0 -> "SHA-256"
                    1 -> "SHA-384"
                    else -> "SHA-512"
                }
                k = MessageDigest.getInstance(algorithm).digest(e)
                round++
                // At least 64 rounds, then until the last byte of E <= round - 32.
                if (round >= 64 && (e.last().toInt() and 0xFF) <= round - 32) break
            }
            return k.copyOf(32)
        }

        /**
         * AES/CBC/NoPadding (zero IV unless given), or single-block
         * AES/ECB/NoPadding for /Perms. Both modes are mandated by the spec
         * for these entries; [data] is always a whole number of blocks.
         */
        fun aesNoPadding(
            mode: Int,
            key: ByteArray,
            data: ByteArray,
            iv: ByteArray = ByteArray(16),
            ecb: Boolean = false,
        ): ByteArray {
            val cipher = Cipher.getInstance(if (ecb) "AES/ECB/NoPadding" else "AES/CBC/NoPadding")
            if (ecb) cipher.init(mode, SecretKeySpec(key, "AES"))
            else cipher.init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            return cipher.doFinal(data)
        }
    }
}
