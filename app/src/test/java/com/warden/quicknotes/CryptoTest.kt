package com.warden.quicknotes

import com.warden.quicknotes.security.Crypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {
    @Test
    fun `sifreleme ve cozme`() {
        val data = "gizli notlar ğüşıöç".toByteArray()
        val enc = Crypto.encrypt(data, "parola123".toCharArray())
        assertTrue(Crypto.isEncrypted(enc))
        assertArrayEquals(data, Crypto.decrypt(enc, "parola123".toCharArray()))
    }

    @Test(expected = Crypto.WrongPasswordException::class)
    fun `yanlis parola reddedilir`() {
        val enc = Crypto.encrypt("x".toByteArray(), "dogru-parola".toCharArray())
        Crypto.decrypt(enc, "yanlis-parola".toCharArray())
    }

    @Test(expected = Crypto.WrongPasswordException::class)
    fun `bozulmus dosya reddedilir`() {
        val enc = Crypto.encrypt("veri".toByteArray(), "parola123".toCharArray())
        enc[enc.size - 3] = (enc[enc.size - 3].toInt() xor 1).toByte()
        Crypto.decrypt(enc, "parola123".toCharArray())
    }

    @Test
    fun `PIN yalnizca ozet olarak dogrulanir`() {
        val (hash, salt) = Crypto.hashPin("4821")
        assertFalse(hash.contains("4821"))
        assertTrue(Crypto.verifyPin("4821", hash, salt))
        assertFalse(Crypto.verifyPin("4822", hash, salt))
    }
}
