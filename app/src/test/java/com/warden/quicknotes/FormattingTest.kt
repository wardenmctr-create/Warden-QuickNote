package com.warden.quicknotes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.warden.quicknotes.ui.editor.Formatting
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {
    @Test
    fun `secimi kalin yapar ve geri alir`() {
        val v = TextFieldValue("merhaba dünya", TextRange(0, 7))
        val bold = Formatting.wrap(v, "**")
        assertEquals("**merhaba** dünya", bold.text)
        assertEquals(TextRange(2, 9), bold.selection)
        assertEquals("merhaba dünya", Formatting.wrap(bold, "**").text)
    }

    @Test
    fun `satir oneki eklenir ve kaldirilir`() {
        val v = TextFieldValue("a\nb", TextRange(0, 3))
        val list = Formatting.toggleLinePrefix(v, "- ")
        assertEquals("- a\n- b", list.text)
        assertEquals("a\nb", Formatting.toggleLinePrefix(list.copy(selection = TextRange(0, list.text.length)), "- ").text)
    }

    @Test
    fun `numarali liste`() {
        val v = TextFieldValue("x\ny", TextRange(0, 3))
        assertEquals("1. x\n2. y", Formatting.toggleLinePrefix(v, "", numbered = true).text)
    }

    @Test
    fun `ikinci satirda imlecle onek yalnizca o satira uygulanir`() {
        val v = TextFieldValue("bir\niki", TextRange(5))
        assertEquals("bir\n- [ ] iki", Formatting.toggleLinePrefix(v, "- [ ] ").text)
    }

    @Test
    fun `liste devami ve bos ogede liste biter`() {
        val old = TextFieldValue("- [x] a", TextRange(7))
        val typed = TextFieldValue("- [x] a\n", TextRange(8))
        val cont = Formatting.continueList(old, typed)
        assertEquals("- [x] a\n- [ ] ", cont.text)
        val typed2 = TextFieldValue(cont.text + "\n", TextRange(cont.text.length + 1))
        assertEquals("- [x] a\n", Formatting.continueList(cont, typed2).text)
        val num = Formatting.continueList(TextFieldValue("1. a"), TextFieldValue("1. a\n", TextRange(5)))
        assertEquals("1. a\n2. ", num.text)
    }

    @Test
    fun `blok ekleme yeni satira yapilir`() {
        val v = TextFieldValue("metin", TextRange(5))
        assertEquals("metin\n---", Formatting.insertBlock(v, "---").text)
    }
}
