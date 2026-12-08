package com.warden.quicknotes

import com.warden.quicknotes.domain.Markdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
    @Test
    fun `bloklar ayristirilir`() {
        val src = "# Başlık\n- madde\n1. bir\n- [ ] yap\n- [x] bitti\n> alıntı\n---\n```kotlin\nval a = 1\n```\n| a | b |\n| --- | --- |\n| 1 | 2 |\n$$ x^2 $$\n![foto](att:abc)\n[rapor.pdf](att:def)"
        val b = Markdown.parse(src)
        assertTrue(b[0] is Markdown.Heading)
        assertTrue(b[1] is Markdown.Bullet)
        assertTrue(b[2] is Markdown.Numbered)
        assertEquals(false, (b[3] as Markdown.Check).checked)
        assertEquals(true, (b[4] as Markdown.Check).checked)
        assertTrue(b[5] is Markdown.Quote)
        assertTrue(b[6] is Markdown.Divider)
        assertEquals("val a = 1", (b[7] as Markdown.Code).code)
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), (b[8] as Markdown.Table).rows)
        assertEquals("x^2", (b[9] as Markdown.Math).expression)
        assertEquals("abc", (b[10] as Markdown.Image).attachmentId)
        assertEquals("def", (b[11] as Markdown.FileRef).attachmentId)
    }

    @Test
    fun `satir ici bicimler`() {
        val spans = Markdown.parseInline("**kalın** *italik* ~~çizik~~ <u>alt</u> ==vurgu== `kod`")
        assertTrue(spans.first { it.text == "kalın" }.bold)
        assertTrue(spans.first { it.text == "italik" }.italic)
        assertTrue(spans.first { it.text == "çizik" }.strike)
        assertTrue(spans.first { it.text == "alt" }.underline)
        assertTrue(spans.first { it.text == "vurgu" }.highlight)
        assertTrue(spans.first { it.text == "kod" }.code)
    }

    @Test
    fun `not baglantisi UUID ile cozulur`() {
        val id = "123e4567-e89b-12d3-a456-426614174000"
        val src = "bkz. [[note:$id|Eski başlık]]"
        assertEquals(setOf(id), Markdown.linkedNoteIds(src))
        val link = Markdown.parseInline(src).first { it.link != null }
        assertEquals("note:$id", link.link)
        assertEquals("Eski başlık", link.text)
    }

    @Test
    fun `katlanabilir bolum`() {
        val b = Markdown.parse("+++ Detay\niç metin\n+++\nsonra")
        val col = b[0] as Markdown.Collapsible
        assertEquals("Detay", col.title)
        assertEquals("iç metin", (col.children[0] as Markdown.Paragraph).text)
        assertEquals("sonra", (b[1] as Markdown.Paragraph).text)
    }

    @Test
    fun `onay kutusu degistirme ve istatistik`() {
        val src = "- [ ] a\n- [x] b\nmetin"
        val toggled = Markdown.toggleCheck(src, 0)
        assertEquals("- [x] a\n- [x] b\nmetin", toggled)
        assertEquals(Markdown.CheckStats(2, 2), Markdown.checkStats(toggled))
        assertEquals(src, Markdown.toggleCheck(src, 2))
    }

    @Test
    fun `duz metin isareti icermez ve Turkce karakterleri korur`() {
        val plain = Markdown.toPlainText("# Çalışma\n**Güçlü** ışık ve ğüşiöç 🙂")
        assertEquals("Çalışma\nGüçlü ışık ve ğüşiöç 🙂", plain)
        assertFalse(plain.contains("*"))
    }

    @Test
    fun `icindekiler kod blogu icindeki diyezleri yok sayar`() {
        val toc = Markdown.tableOfContents("# A\n```\n# yorum\n```\n## B")
        assertEquals(listOf("A", "B"), toc.map { it.title })
    }

    @Test
    fun `html disa ve ice aktarma`() {
        val html = Markdown.toHtml("Başlık", "**a** <script>\n- [x] b")
        assertTrue(html.contains("<b>a</b>"))
        assertTrue(html.contains("&lt;script&gt;"))
        val md = Markdown.fromHtml("<h2>Konu</h2><p>Merhaba <b>dünya</b></p><ul><li>bir</li></ul>")
        assertTrue(md.contains("## Konu"))
        assertTrue(md.contains("**dünya**"))
        assertTrue(md.contains("- bir"))
    }

    @Test
    fun `kelime sayaci`() {
        assertEquals(3, Markdown.wordCount("  bir  iki\nüç "))
        assertEquals(0, Markdown.wordCount(""))
    }
}
