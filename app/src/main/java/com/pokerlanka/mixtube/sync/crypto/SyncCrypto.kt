package com.pokerlanka.mixtube.sync.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The symmetric primitives linked devices build on, all standard JCE and hardware-accelerated where available:
 * HKDF-SHA256 (RFC 5869) over `javax.crypto.Mac("HmacSHA256")`, and AES-256-GCM (`AES/GCM/NoPadding`, 128-bit tag).
 */
object SyncCrypto {
    private const val DERIVED_KEY_LEN = 32
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    // --- randomness ---

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { secureRandom.nextBytes(it) }

    // --- HKDF-SHA256 (RFC 5869) ---

    /** HKDF-Extract: `PRK = HMAC-SHA256(salt, ikm)`. */
    fun hkdfExtract(
        salt: ByteArray,
        ikm: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        return mac.doFinal(ikm)
    }

    /** HKDF-Expand: T(i) = HMAC(PRK, T(i-1) ∥ info ∥ i); OKM = first [length] bytes. */
    fun hkdfExpand(
        prk: ByteArray,
        info: ByteArray,
        length: Int,
    ): ByteArray {
        require(length > 0 && length <= 255 * 32) { "HKDF length out of range" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var t = ByteArray(0)
        var pos = 0
        var counter = 1
        while (pos < length) {
            mac.reset()
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val toCopy = minOf(t.size, length - pos)
            System.arraycopy(t, 0, out, pos, toCopy)
            pos += toCopy
            counter++
        }
        return out
    }

    /** Full HKDF (extract then expand) with `salt`. */
    fun hkdf(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int = DERIVED_KEY_LEN,
    ): ByteArray = hkdfExpand(hkdfExtract(salt, ikm), info, length)

    // --- AES-256-GCM ---

    /** Seal: returns `ciphertext ∥ tag(16)` */
    fun seal(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(plaintext)
    }

    /**
     * Open: input is `ciphertext ∥ tag(16)`. Throws [javax.crypto.AEADBadTagException] (a
     * [javax.crypto.BadPaddingException] subtype) if the tag/AAD do not verify — the caller MUST
     * treat that as "drop the connection".
     */
    fun open(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertextAndTag)
    }
}
