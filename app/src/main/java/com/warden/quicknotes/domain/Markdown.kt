package com.warden.quicknotes.domain

/**
 * Notların kaynak biçimi: CommonMark'a yakın, sürümlenebilir bir Markdown alt kümesi
 * ve birkaç uzantı. Bu ayrıştırıcı Android'e bağımlı değildir ve birim testlerle sınanır.
 *
 * Uzantılar:
 *  - `<u>altı çizili</u>`, `==vurgu==`, `^üst^`, `~alt~`
 *  - `[[note:UUID|Başlık]]` not bağlantısı (başlık değişse de UUID ile çözülür)
 *  - `![ad](att:ID)` görsel eki, `[ad](att:ID)` dosya eki
 *  - `$$ formül $$` matematik bloğu (metin olarak gösterilir)
 *  - `+++ Başlık` ... `+++` katlanabilir bölüm
 */
object Markdown {

    sealed interface Block {
        val line: Int
    }

    data class Heading(val level: Int, val text: String, override val line: Int) : Block
    data class Paragraph(val text: String, override val line: Int) : Block
    data class Bullet(val text: String, val indent: Int, override val line: Int) : Block
    data class Numbered(val number: String, val text: String, val indent: Int, override val line: Int) : Block
    data class Check(val checked: Boolean, val text: String, val indent: Int, override val line: Int) : Block
    data class Quote(val text: String, override val line: Int) : Block
    data class Code(val language: String, val code: String, override val line: Int) : Block
    data class Table(val rows: List<List<String>>, override val line: Int) : Block
    data class Divider(override val line: Int) : Block
    data class Image(val attachmentId: String, val alt: String, override val line: Int) : Block
    data class FileRef(val attachmentId: String, val name: String, override val line: Int) : Block
    data class Math(val expression: String, override val line: Int) : Block
    data class Collapsible(val title: String, val children: List<Block>, override val line: Int) : Block
    data class Blank(override val line: Int) : Block

    data class Span(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
        val code: Boolean = false,
        val highlight: Boolean = false,
        val superscript: Boolean = false,
        val subscript: Boolean = false,
        /** "http..." harici bağlantı, "note:UUID" not bağlantısı. */
        val link: String? = null,
    )

    private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
    private val checkRe = Regex("^(\\s*)[-*+]\\s+\\[([ xX])]\\s?(.*)$")
    private val bulletRe = Regex("^(\\s*)[-*+]\\s+(.*)$")
    private val numberedRe = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
    private val imageRe = Regex("^!\\[([^\\]]*)]\\(att:([A-Za-z0-9-]+)\\)\\s*$")
    private val fileRe = Regex("^\\[([^\\]]*)]\\(att:([A-Za-z0-9-]+)\\)\\s*$")
    private val dividerRe = Regex("^\\s*(---+|\\*\\*\\*+|___+)\\s*$")
    val noteLinkRe = Regex("\\[\\[note:([0-9a-fA-F-]{36})\\|([^\\]]*)]]")
    val attachmentRefRe = Regex("\\(att:([A-Za-z0-9-]+)\\)")

    fun parse(source: String): List<Block> = parseLines(source.split('\n'), 0, source.split('\n').size)

    private fun parseLines(lines: List<String>, from: Int, to: Int): List<Block> {
        val out = mutableListOf<Block>()
        var i = from
        while (i < to) {
            val raw = lines[i]
            val line = raw.trimEnd('\r')
            when {
                line.trimStart().startsWith("```") -> {
                    val lang = line.trimStart().removePrefix("```").trim()
                    val start = i
                    val body = StringBuilder()
                    i++
                    while (i < to && !lines[i].trimStart().startsWith("```")) {
                        if (body.isNotEmpty()) body.append('\n')
                        body.append(lines[i].trimEnd('\r'))
                        i++
                    }
                    out += Code(lang, body.toString(), start)
                    i++ // kapanış çiti
                    continue
                }
                line.trim() == "$$" || (line.trim().startsWith("$$") && line.trim().endsWith("$$") && line.trim().length > 4) -> {
                    val start = i
                    val t = line.trim()
                    if (t != "$$") {
                        out += Math(t.removePrefix("$$").removeSuffix("$$").trim(), start)
                        i++
                        continue
                    }
                    val body = StringBuilder()
                    i++
                    while (i < to && lines[i].trim() != "$$") {
                        if (body.isNotEmpty()) body.append('\n')
                        body.append(lines[i].trimEnd('\r'))
                        i++
                    }
                    out += Math(body.toString(), start)
                    i++
                    continue
                }
                line.startsWith("+++ ") -> {
                    val start = i
                    val title = line.removePrefix("+++").trim()
                    var end = i + 1
                    var depth = 1
                    while (end < to) {
                        val l = lines[end].trimEnd('\r')
                        if (l.startsWith("+++ ")) depth++
                        else if (l.trim() == "+++") {
                            depth--
                            if (depth == 0) break
                        }
                        end++
                    }
                    out += Collapsible(title, parseLines(lines, i + 1, end), start)
                    i = end + 1
                    continue
                }
                line.trimStart().startsWith("|") -> {
                    val start = i
                    val rows = mutableListOf<List<String>>()
                    while (i < to && lines[i].trimStart().startsWith("|")) {
                        val cells = lines[i].trim().trim('|').split('|').map { it.trim() }
                        val isSeparator = cells.all { it.matches(Regex(":?-{2,}:?")) }
                        if (!isSeparator) rows += cells
                        i++
                    }
                    out += Table(rows, start)
                    continue
                }
                line.isBlank() -> out += Blank(i)
                dividerRe.matches(line) -> out += Divider(i)
                headingRe.matches(line) -> {
                    val m = headingRe.find(line)!!
                    out += Heading(m.groupValues[1].length, m.groupValues[2], i)
                }
                checkRe.matches(line) -> {
                    val m = checkRe.find(line)!!
                    out += Check(m.groupValues[2] != " ", m.groupValues[3], m.groupValues[1].length / 2, i)
                }
                bulletRe.matches(line) -> {
                    val m = bulletRe.find(line)!!
                    out += Bullet(m.groupValues[2], m.groupValues[1].length / 2, i)
                }
                numberedRe.matches(line) -> {
                    val m = numberedRe.find(line)!!
                    out += Numbered(m.groupValues[2], m.groupValues[3], m.groupValues[1].length / 2, i)
                }
                line.startsWith(">") -> out += Quote(line.removePrefix(">").trimStart(), i)
                imageRe.matches(line.trim()) -> {
                    val m = imageRe.find(line.trim())!!
                    out += Image(m.groupValues[2], m.groupValues[1], i)
                }
                fileRe.matches(line.trim()) -> {
                    val m = fileRe.find(line.trim())!!
                    out += FileRef(m.groupValues[2], m.groupValues[1], i)
                }
                else -> out += Paragraph(line, i)
            }
            i++
        }
        return out
    }

    /** Satır içi biçimlendirmeyi parçalara ayırır. */
    fun parseInline(text: String): List<Span> {
        val spans = mutableListOf<Span>()
        var bold = false
        var italic = false
        var underline = false
        var strike = false
        var highlight = false
        var sup = false
        var sub = false
        val buf = StringBuilder()

        fun flush() {
            if (buf.isNotEmpty()) {
                spans += Span(buf.toString(), bold, italic, underline, strike, false, highlight, sup, sub)
                buf.clear()
            }
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            val rest = text.substring(i)
            when {
                c == '\\' && i + 1 < text.length -> {
                    buf.append(text[i + 1]); i += 2
                }
                rest.startsWith("[[note:") -> {
                    val m = noteLinkRe.find(text, i)
                    if (m != null && m.range.first == i) {
                        flush()
                        spans += Span(m.groupValues[2].ifBlank { "Not" }, bold, italic, underline, strike, false, highlight, link = "note:" + m.groupValues[1])
                        i = m.range.last + 1
                    } else { buf.append(c); i++ }
                }
                c == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i) {
                        flush()
                        spans += Span(text.substring(i + 1, end), code = true)
                        i = end + 1
                    } else { buf.append(c); i++ }
                }
                c == '[' -> {
                    val close = text.indexOf("](", i)
                    val end = if (close > 0) text.indexOf(')', close) else -1
                    if (close > i && end > close) {
                        val label = text.substring(i + 1, close)
                        val url = text.substring(close + 2, end)
                        flush()
                        spans += Span(label.ifBlank { url }, bold, italic, underline, strike, false, highlight, link = url)
                        i = end + 1
                    } else { buf.append(c); i++ }
                }
                rest.startsWith("**") || rest.startsWith("__") -> { flush(); bold = !bold; i += 2 }
                rest.startsWith("~~") -> { flush(); strike = !strike; i += 2 }
                rest.startsWith("==") -> { flush(); highlight = !highlight; i += 2 }
                rest.startsWith("<u>") -> { flush(); underline = true; i += 3 }
                rest.startsWith("</u>") -> { flush(); underline = false; i += 4 }
                c == '*' || (c == '_' && (i == 0 || !text[i - 1].isLetterOrDigit() || italic)) -> { flush(); italic = !italic; i++ }
                c == '^' -> { flush(); sup = !sup; i++ }
                c == '~' -> { flush(); sub = !sub; i++ }
                else -> { buf.append(c); i++ }
            }
        }
        flush()
        return spans
    }

    /** Arama indeksi ve önizleme için düz metin. */
    fun toPlainText(source: String): String {
        val sb = StringBuilder()
        fun appendBlocks(blocks: List<Block>) {
            for (b in blocks) {
                val text = when (b) {
                    is Heading -> inlineText(b.text)
                    is Paragraph -> inlineText(b.text)
                    is Bullet -> inlineText(b.text)
                    is Numbered -> inlineText(b.text)
                    is Check -> inlineText(b.text)
                    is Quote -> inlineText(b.text)
                    is Code -> b.code
                    is Table -> b.rows.joinToString("\n") { r -> r.joinToString(" ") { inlineText(it) } }
                    is Math -> b.expression
                    is Image -> b.alt
                    is FileRef -> b.name
                    is Collapsible -> { sb.append(inlineText(b.title)).append('\n'); appendBlocks(b.children); null }
                    is Divider, is Blank -> null
                }
                if (text != null && text.isNotBlank()) sb.append(text).append('\n')
            }
        }
        appendBlocks(parse(source))
        return sb.toString().trim()
    }

    fun inlineText(text: String): String = parseInline(text).joinToString("") { it.text }

    /** İçerikteki benzersiz not bağlantısı hedefleri. */
    fun linkedNoteIds(source: String): Set<String> =
        noteLinkRe.findAll(source).map { it.groupValues[1].lowercase() }.toSet()

    fun attachmentIds(source: String): Set<String> =
        attachmentRefRe.findAll(source).map { it.groupValues[1] }.toSet()

    /** Verilen satırdaki onay kutusunu değiştirir. Satır onay kutusu değilse içerik aynen döner. */
    fun toggleCheck(source: String, line: Int): String {
        val lines = source.split('\n').toMutableList()
        if (line !in lines.indices) return source
        val l = lines[line]
        val m = checkRe.find(l) ?: return source
        val idx = l.indexOf('[', m.range.first)
        if (idx < 0 || idx + 2 >= l.length) return source
        val newMark = if (l[idx + 1] == ' ') 'x' else ' '
        lines[line] = l.substring(0, idx + 1) + newMark + l.substring(idx + 2)
        return lines.joinToString("\n")
    }

    data class CheckStats(val done: Int, val total: Int)

    fun checkStats(source: String): CheckStats {
        var done = 0
        var total = 0
        for (l in source.split('\n')) {
            val m = checkRe.find(l) ?: continue
            total++
            if (m.groupValues[2] != " ") done++
        }
        return CheckStats(done, total)
    }

    data class TocEntry(val level: Int, val title: String, val line: Int)

    fun tableOfContents(source: String): List<TocEntry> {
        val out = mutableListOf<TocEntry>()
        var inCode = false
        source.split('\n').forEachIndexed { i, l ->
            if (l.trimStart().startsWith("```")) inCode = !inCode
            if (!inCode) headingRe.find(l)?.let { out += TocEntry(it.groupValues[1].length, inlineText(it.groupValues[2]), i) }
        }
        return out
    }

    fun wordCount(text: String): Int = text.split(Regex("\\s+")).count { it.isNotBlank() }

    /** Notu markdown'dan basit HTML'e çevirir (dışa aktarma ve yazdırma). */
    fun toHtml(title: String, source: String, attachmentUri: (String) -> String? = { null }): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html lang=\"tr\"><head><meta charset=\"utf-8\"><title>")
            .append(escape(title)).append("</title><style>")
            .append("body{font-family:sans-serif;max-width:760px;margin:24px auto;padding:0 16px;line-height:1.5}")
            .append("pre{background:#f2f4f8;padding:12px;overflow:auto}code{background:#f2f4f8}")
            .append("blockquote{border-left:4px solid #2f6fed;margin:0;padding-left:12px;color:#444}")
            .append("table{border-collapse:collapse}td,th{border:1px solid #bbb;padding:4px 8px}mark{background:#fff3a0}")
            .append("</style></head><body>")
        if (title.isNotBlank()) sb.append("<h1>").append(escape(title)).append("</h1>")
        appendHtml(sb, parse(source), attachmentUri)
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun appendHtml(sb: StringBuilder, blocks: List<Block>, att: (String) -> String?) {
        for (b in blocks) {
            when (b) {
                is Heading -> sb.append("<h${b.level + 1}>").append(inlineHtml(b.text)).append("</h${b.level + 1}>")
                is Paragraph -> sb.append("<p>").append(inlineHtml(b.text)).append("</p>")
                is Bullet -> sb.append("<ul style=\"margin-left:${b.indent * 16}px\"><li>").append(inlineHtml(b.text)).append("</li></ul>")
                is Numbered -> sb.append("<p style=\"margin-left:${b.indent * 16}px\">").append(b.number).append(". ").append(inlineHtml(b.text)).append("</p>")
                is Check -> sb.append("<p style=\"margin-left:${b.indent * 16}px\">").append(if (b.checked) "&#9745; " else "&#9744; ").append(inlineHtml(b.text)).append("</p>")
                is Quote -> sb.append("<blockquote>").append(inlineHtml(b.text)).append("</blockquote>")
                is Code -> sb.append("<pre><code>").append(escape(b.code)).append("</code></pre>")
                is Math -> sb.append("<pre class=\"math\">").append(escape(b.expression)).append("</pre>")
                is Table -> {
                    sb.append("<table>")
                    b.rows.forEachIndexed { r, row ->
                        sb.append("<tr>")
                        row.forEach { cell ->
                            val tag = if (r == 0) "th" else "td"
                            sb.append("<$tag>").append(inlineHtml(cell)).append("</$tag>")
                        }
                        sb.append("</tr>")
                    }
                    sb.append("</table>")
                }
                is Divider -> sb.append("<hr>")
                is Image -> {
                    val uri = att(b.attachmentId)
                    if (uri != null) sb.append("<p><img style=\"max-width:100%\" alt=\"").append(escape(b.alt)).append("\" src=\"").append(escape(uri)).append("\"></p>")
                    else sb.append("<p>[").append(escape(b.alt)).append("]</p>")
                }
                is FileRef -> sb.append("<p>&#128206; ").append(escape(b.name)).append("</p>")
                is Collapsible -> {
                    sb.append("<details open><summary>").append(inlineHtml(b.title)).append("</summary>")
                    appendHtml(sb, b.children, att)
                    sb.append("</details>")
                }
                is Blank -> Unit
            }
        }
    }

    private fun inlineHtml(text: String): String = parseInline(text).joinToString("") { s ->
        var t = escape(s.text)
        if (s.code) t = "<code>$t</code>"
        if (s.bold) t = "<b>$t</b>"
        if (s.italic) t = "<i>$t</i>"
        if (s.underline) t = "<u>$t</u>"
        if (s.strike) t = "<s>$t</s>"
        if (s.highlight) t = "<mark>$t</mark>"
        if (s.superscript) t = "<sup>$t</sup>"
        if (s.subscript) t = "<sub>$t</sub>"
        val link = s.link
        if (link != null && (link.startsWith("http://") || link.startsWith("https://"))) t = "<a href=\"${escape(link)}\">$t</a>"
        t
    }

    fun escape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Basit HTML içe aktarma: etiketleri temizler, temel blokları markdown'a çevirir. */
    fun fromHtml(html: String): String {
        var s = html
        s = s.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "")
        s = s.replace(Regex("(?i)<h([1-6])[^>]*>")) { "\n" + "#".repeat(it.groupValues[1].toInt()) + " " }
        s = s.replace(Regex("(?i)<br\\s*/?>"), "\n")
        s = s.replace(Regex("(?i)</(p|div|h[1-6]|li|tr|blockquote)>"), "\n")
        s = s.replace(Regex("(?i)<li[^>]*>"), "- ")
        s = s.replace(Regex("(?i)<(b|strong)>"), "**").replace(Regex("(?i)</(b|strong)>"), "**")
        s = s.replace(Regex("(?i)<(i|em)>"), "*").replace(Regex("(?i)</(i|em)>"), "*")
        s = s.replace(Regex("(?i)<hr[^>]*>"), "\n---\n")
        s = s.replace(Regex("<[^>]+>"), "")
        s = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
        return s.lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
