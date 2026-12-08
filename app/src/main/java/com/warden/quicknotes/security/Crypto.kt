package com.warden.quicknotes.security

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Parola tabanlı şifreleme yardımcıları. Android'e bağımlı değildir; birim testlerle sınanır.
 *
 * Şifreli yedek biçimi:
 *   MAGIC(8) | sürüm(1) | tuz(16) | iv(12) | AES-256-GCM şifreli metin + etiket
 * Anahtar: PBKDF2-HMAC-SHA256, [ITERATIONS] tur. GCM etiketi bütünlüğü de doğrular;
 * yanlış parola veya bozulmuş dosya [WrongPasswordException] ile reddedilir.
 */
object Crypto {
    val MAGIC = "WQNENC01".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    const val ITERATIONS = 120_000
    private const val PIN_ITERATIONS = 60_000
    private val random = SecureRandom()

    class WrongPasswordException : Exception("Parola yanlış veya dosya bozuk")

    fun isEncrypted(data: ByteArray): Boolean =
        data.size > MAGIC.size && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val key = deriveKey(password, salt, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val ct = cipher.doFinal(plain)
        return ByteArrayOutputStream().apply {
            write(MAGIC); write(byteArrayOf(VERSION)); write(salt); write(iv); write(ct)
        }.toByteArray()
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (!isEncrypted(data)) throw IllegalArgumentException("Şifreli yedek değil")
        var p = MAGIC.size
        val version = data[p]; p += 1
        if (version != VERSION) throw IllegalArgumentException("Desteklenmeyen şifreleme sürümü: $version")
        val salt = data.copyOfRange(p, p + 16); p += 16
        val iv = data.copyOfRange(p, p + 12); p += 12
        val key = deriveKey(password, salt, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        return try {
            cipher.doFinal(data, p, data.size - p)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    // --- PIN: yalnızca tuzlanmış özet saklanır ---
    fun hashPin(pin: String, saltHex: String? = null): Pair<String, String> {
        val salt = saltHex?.let { fromHex(it) } ?: ByteArray(16).also(random::nextBytes)
        val hash = deriveKey(pin.toCharArray(), salt, PIN_ITERATIONS)
        return toHex(hash) to toHex(salt)
    }

    fun verifyPin(pin: String, hashHex: String, saltHex: String): Boolean {
        val (h, _) = hashPin(pin, saltHex)
        return MessageDigest.isEqual(h.toByteArray(), hashHex.toByteArray())
    }

    fun sha256Hex(data: ByteArray): String = toHex(MessageDigest.getInstance("SHA-256").digest(data))

    fun toHex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    fun fromHex(s: String): ByteArray = ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
