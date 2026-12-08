package com.warden.quicknotes

import com.warden.quicknotes.domain.TextHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TextHistoryTest {
    @Test
    fun `hizli yazim tek adimda birlesir, geri ve ileri alinir`() {
        var now = 0L
        val h = TextHistory<String>(clock = { now })
        // "" -> "a" -> "ab" -> "abc" hızlı yazıldı (tek adım), ara verildi, sonra "abcd"
        h.record(""); now += 100
        h.record("a"); now += 100
        h.record("ab"); now += 2000
        h.record("abc")
        assertEquals("abc", h.undo("abcd"))
        assertEquals("", h.undo("abc"))
        assertNull(h.undo(""))
        assertEquals("abc", h.redo(""))
        assertEquals("abcd", h.redo("abc"))
        assertFalse(h.canRedo)
    }

    @Test
    fun `yeni degisiklik ileri alma gecmisini temizler`() {
        val h = TextHistory<String>(clock = { 0L })
        h.record("a", force = true)
        h.undo("b")
        h.record("a", force = true)
        assertFalse(h.canRedo)
    }
}
