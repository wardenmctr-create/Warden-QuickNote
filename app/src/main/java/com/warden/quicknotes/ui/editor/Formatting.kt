package com.warden.quicknotes.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Seçili metni Markdown işaretleriyle sarmalayan / satır önekleri ekleyen işlemler. */
object Formatting {

    fun wrap(v: TextFieldValue, prefix: String, suffix: String = prefix, placeholder: String = "metin"): TextFieldValue {
        val s = v.selection.min
        val e = v.selection.max
        val text = v.text
        // Zaten sarılıysa işareti kaldır
        if (s >= prefix.length && e + suffix.length <= text.length &&
            text.substring(s - prefix.length, s) == prefix && text.substring(e, e + suffix.length) == suffix
        ) {
            val nt = text.removeRange(e, e + suffix.length).removeRange(s - prefix.length, s)
            return TextFieldValue(nt, TextRange(s - prefix.length, e - prefix.length))
        }
        val inner = if (s == e) placeholder else text.substring(s, e)
        val nt = text.substring(0, s) + prefix + inner + suffix + text.substring(e)
        return TextFieldValue(nt, TextRange(s + prefix.length, s + prefix.length + inner.length))
    }

    private fun lineBounds(text: String, s: Int, e: Int): Pair<Int, Int> {
        val start = if (s <= 0) 0 else text.lastIndexOf('\n', s - 1) + 1
        val end = text.indexOf('\n', e).let { if (it < 0) text.length else it }
        return start to end
    }

    /** Seçimin kapsadığı satırlara önek ekler; tüm satırlarda varsa kaldırır. */
    fun toggleLinePrefix(v: TextFieldValue, prefix: String, numbered: Boolean = false): TextFieldValue {
        val text = v.text
        val (ls, le) = lineBounds(text, v.selection.min, v.selection.max)
        val lines = text.substring(ls, le).split('\n')
        val prefixRe = if (numbered) Regex("^\\d+[.)]\\s") else null
        val allHave = lines.all { l -> if (prefixRe != null) prefixRe.containsMatchIn(l) else l.startsWith(prefix) }
        val newLines = lines.mapIndexed { i, l ->
            when {
                allHave && prefixRe != null -> l.replaceFirst(prefixRe, "")
                allHave -> l.removePrefix(prefix)
                numbered -> "${i + 1}. " + stripListPrefix(l)
                else -> prefix + stripListPrefix(l, keepIfSame = prefix)
            }
        }
        val replaced = newLines.joinToString("\n")
        val nt = text.substring(0, ls) + replaced + text.substring(le)
        val delta = replaced.length - (le - ls)
        val cursor = if (v.selection.collapsed) (v.selection.end + (newLines.first().length - lines.first().length)).coerceIn(0, nt.length) else -1
        return if (cursor >= 0) TextFieldValue(nt, TextRange(cursor)) else TextFieldValue(nt, TextRange(ls, le + delta))
    }

    private val listPrefixRe = Regex("^(#{1,6}\\s|[-*+]\\s\\[[ xX]]\\s|[-*+]\\s|\\d+[.)]\\s|>\\s?)")

    private fun stripListPrefix(l: String, keepIfSame: String? = null): String {
        if (keepIfSame != null && l.startsWith(keepIfSame)) return l.removePrefix(keepIfSame)
        return l.replaceFirst(listPrefixRe, "")
    }

    fun heading(v: TextFieldValue, level: Int): TextFieldValue = toggleLinePrefix(v, "#".repeat(level) + " ")

    /** İmleç konumunda yeni satırda blok ekler. */
    fun insertBlock(v: TextFieldValue, block: String, cursorOffsetInBlock: Int = block.length): TextFieldValue {
        val text = v.text
        val pos = v.selection.max
        val needsLeadingNewline = pos > 0 && text[pos - 1] != '\n'
        val needsTrailingNewline = pos < text.length && text[pos] != '\n'
        val ins = (if (needsLeadingNewline) "\n" else "") + block + (if (needsTrailingNewline) "\n" else "")
        val nt = text.substring(0, pos) + ins + text.substring(pos)
        val cursor = pos + (if (needsLeadingNewline) 1 else 0) + cursorOffsetInBlock
        return TextFieldValue(nt, TextRange(cursor.coerceIn(0, nt.length)))
    }

    fun insertInline(v: TextFieldValue, s: String): TextFieldValue {
        val text = v.text
        val nt = text.substring(0, v.selection.min) + s + text.substring(v.selection.max)
        return TextFieldValue(nt, TextRange(v.selection.min + s.length))
    }

    fun indent(v: TextFieldValue, outdent: Boolean): TextFieldValue {
        val text = v.text
        val (ls, le) = lineBounds(text, v.selection.min, v.selection.max)
        val lines = text.substring(ls, le).split('\n')
        val newLines = lines.map { if (outdent) it.removePrefix("  ") else "  $it" }
        val replaced = newLines.joinToString("\n")
        val nt = text.substring(0, ls) + replaced + text.substring(le)
        val shift = newLines.first().length - lines.first().length
        return TextFieldValue(nt, TextRange((v.selection.start + shift).coerceIn(ls, nt.length), (v.selection.end + replaced.length - (le - ls)).coerceIn(0, nt.length)))
    }

    /**
     * Liste devamı: Enter'a basıldığında önceki satır liste öğesiyse yeni satıra aynı öneki ekler.
     * Boş liste öğesinde Enter, öneki kaldırır.
     */
    fun continueList(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        if (new.text.length != old.text.length + 1 || !new.selection.collapsed) return new
        val pos = new.selection.end
        if (pos == 0 || new.text[pos - 1] != '\n') return new
        val prevLineStart = new.text.lastIndexOf('\n', pos - 2).let { if (it < 0) 0 else it + 1 }
        val prevLine = new.text.substring(prevLineStart, pos - 1)
        val m = Regex("^(\\s*)([-*+]\\s\\[[ xX]]\\s|[-*+]\\s|(\\d+)[.)]\\s)").find(prevLine) ?: return new
        val indent = m.groupValues[1]
        val marker = m.groupValues[2]
        if (prevLine.length == m.value.length) {
            // Boş öğe: listeyi bitir
            val nt = new.text.substring(0, prevLineStart) + new.text.substring(pos)
            return TextFieldValue(nt, TextRange(prevLineStart))
        }
        val next = when {
            marker.contains("[") -> marker.substring(0, 2) + "[ ] "
            m.groupValues[3].isNotEmpty() -> "${m.groupValues[3].toInt() + 1}${marker[m.groupValues[3].length]} "
            else -> marker
        }
        val ins = indent + next
        val nt = new.text.substring(0, pos) + ins + new.text.substring(pos)
        return TextFieldValue(nt, TextRange(pos + ins.length))
    }

    const val TABLE_TEMPLATE = "| Başlık 1 | Başlık 2 | Başlık 3 |\n| --- | --- | --- |\n|  |  |  |\n|  |  |  |"
}
