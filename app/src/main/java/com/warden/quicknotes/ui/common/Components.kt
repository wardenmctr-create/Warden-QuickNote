package com.warden.quicknotes.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.warden.quicknotes.domain.Markdown

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)

/** Metinde [query] eşleşmelerini vurgular (büyük-küçük harf duyarsız). */
fun highlight(text: String, query: String?, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val q = query?.trim().orEmpty()
    if (q.isEmpty()) return@buildAnnotatedString
    var idx = text.indexOf(q, ignoreCase = true)
    while (idx >= 0) {
        addStyle(SpanStyle(background = color, fontWeight = FontWeight.SemiBold), idx, idx + q.length)
        idx = text.indexOf(q, idx + q.length, ignoreCase = true)
    }
}

/** Markdown satır içi parçalarını Compose metnine çevirir. */
fun inlineAnnotated(
    text: String,
    linkColor: Color,
    codeBg: Color,
    highlightBg: Color,
    search: String?,
    onLink: (String) -> Unit,
): AnnotatedString {
    val built = buildAnnotatedString {
        for (s in Markdown.parseInline(text)) {
            val style = SpanStyle(
                fontWeight = if (s.bold) FontWeight.Bold else null,
                fontStyle = if (s.italic) FontStyle.Italic else null,
                textDecoration = when {
                    s.underline && s.strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                    s.underline -> TextDecoration.Underline
                    s.strike -> TextDecoration.LineThrough
                    else -> null
                },
                fontFamily = if (s.code) FontFamily.Monospace else null,
                background = when {
                    s.code -> codeBg
                    s.highlight -> highlightBg
                    else -> Color.Unspecified
                },
                baselineShift = when {
                    s.superscript -> BaselineShift.Superscript
                    s.subscript -> BaselineShift.Subscript
                    else -> null
                },
                fontSize = if (s.superscript || s.subscript) 11.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
            )
            val link = s.link
            if (link != null) {
                withLink(LinkAnnotation.Clickable(link, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))) { onLink(link) }) {
                    withStyle(style) { append(s.text) }
                }
            } else {
                withStyle(style) { append(s.text) }
            }
        }
    }
    val q = search?.trim().orEmpty()
    if (q.isEmpty()) return built
    return buildAnnotatedString {
        append(built)
        var idx = built.text.indexOf(q, ignoreCase = true)
        while (idx >= 0) {
            addStyle(SpanStyle(background = Color(0x66FFC83D)), idx, idx + q.length)
            idx = built.text.indexOf(q, idx + q.length, ignoreCase = true)
        }
    }
}

private val keywordRe = Regex(
    "\\b(fun|val|var|class|object|interface|if|else|when|for|while|return|import|package|def|function|const|let|public|private|protected|static|void|int|string|true|false|null|new|try|catch|finally|throw|async|await|from|in|is|as|and|or|not|select|from|where|insert|update|delete)\\b"
)
private val stringRe = Regex("\"(\\\\.|[^\"\\\\])*\"|'(\\\\.|[^'\\\\])*'")
private val commentRe = Regex("//.*|#.*|--.*")
private val numberRe = Regex("\\b\\d+(\\.\\d+)?\\b")

/** Basit sözdizimi renklendirme: anahtar kelime, metin, sayı ve yorum. */
fun highlightCode(code: String, dark: Boolean): AnnotatedString = buildAnnotatedString {
    append(code)
    val kw = if (dark) Color(0xFF8AB4FF) else Color(0xFF1A4FD0)
    val str = if (dark) Color(0xFF9EE6A0) else Color(0xFF1B7F2A)
    val num = if (dark) Color(0xFFFFB86C) else Color(0xFFB45309)
    val com = if (dark) Color(0xFF8A8F98) else Color(0xFF6B7280)
    keywordRe.findAll(code).forEach { addStyle(SpanStyle(color = kw, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1) }
    numberRe.findAll(code).forEach { addStyle(SpanStyle(color = num), it.range.first, it.range.last + 1) }
    stringRe.findAll(code).forEach { addStyle(SpanStyle(color = str), it.range.first, it.range.last + 1) }
    code.lines().fold(0) { offset, line ->
        commentRe.find(line)?.let { m ->
            // Metin içindeki # veya // işaretlerini yorum sayma
            val before = line.substring(0, m.range.first)
            if (before.count { it == '"' } % 2 == 0) addStyle(SpanStyle(color = com, fontStyle = FontStyle.Italic), offset + m.range.first, offset + line.length)
        }
        offset + line.length + 1
    }
}

/**
 * Markdown içeriği okuma görünümünde gösterir. Onay kutuları dokunulabilir,
 * not bağlantıları ve web bağlantıları [onLink] ile açılır.
 */
@Composable
fun MarkdownView(
    source: String,
    modifier: Modifier = Modifier,
    fontScale: Float = 1f,
    search: String? = null,
    onToggleCheck: ((Int) -> Unit)? = null,
    onLink: (String) -> Unit = {},
    onImageClick: ((String) -> Unit)? = null,
) {
    val blocks = remember(source) { Markdown.parse(source) }
    Column(modifier) {
        RenderBlocks(blocks, fontScale, search, onToggleCheck, onLink, onImageClick)
    }
}

@Composable
private fun RenderBlocks(
    blocks: List<Markdown.Block>,
    fontScale: Float,
    search: String?,
    onToggleCheck: ((Int) -> Unit)?,
    onLink: (String) -> Unit,
    onImageClick: ((String) -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val dark = com.warden.quicknotes.ui.theme.LocalUiPrefs.current.dark
    val body = MaterialTheme.typography.bodyLarge.let { it.copy(fontSize = it.fontSize * fontScale, lineHeight = it.lineHeight * fontScale) }
    val codeBg = cs.surfaceContainerHighest
    val hl = if (dark) Color(0xFF6B5E10) else Color(0xFFFFF3A0)
    fun inline(t: String) = inlineAnnotated(t, cs.primary, codeBg, hl, search, onLink)

    for (b in blocks) {
        when (b) {
            is Markdown.Heading -> {
                val style = when (b.level) {
                    1 -> MaterialTheme.typography.headlineSmall
                    2 -> MaterialTheme.typography.titleLarge
                    3 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                }
                Text(inline(b.text), style = style.copy(fontSize = style.fontSize * fontScale, fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            }
            is Markdown.Paragraph -> Text(inline(b.text), style = body, modifier = Modifier.padding(vertical = 2.dp))
            is Markdown.Bullet -> Row(Modifier.padding(start = (12 * b.indent).dp, top = 2.dp, bottom = 2.dp)) {
                Text("•  ", style = body)
                Text(inline(b.text), style = body)
            }
            is Markdown.Numbered -> Row(Modifier.padding(start = (12 * b.indent).dp, top = 2.dp, bottom = 2.dp)) {
                Text("${b.number}.  ", style = body)
                Text(inline(b.text), style = body)
            }
            is Markdown.Check -> Row(
                Modifier.padding(start = (12 * b.indent).dp).fillMaxWidth()
                    .let { if (onToggleCheck != null) it.clickable(role = Role.Checkbox) { onToggleCheck(b.line) } else it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = b.checked, onCheckedChange = if (onToggleCheck != null) { _ -> onToggleCheck(b.line) } else null)
                Text(
                    inline(b.text),
                    style = body.copy(
                        textDecoration = if (b.checked) TextDecoration.LineThrough else null,
                        color = if (b.checked) cs.onSurfaceVariant else cs.onSurface,
                    ),
                )
            }
            is Markdown.Quote -> Row(Modifier.padding(vertical = 4.dp)) {
                Box(Modifier.width(4.dp).padding(vertical = 2.dp).background(cs.primary).size(4.dp, 24.dp))
                Text(inline(b.text), style = body.copy(fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant), modifier = Modifier.padding(start = 10.dp))
            }
            is Markdown.Code -> Surface(color = codeBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    if (b.language.isNotBlank()) Text(b.language, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text(
                        highlightCode(b.code, dark),
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp * fontScale),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }
            is Markdown.Math -> Surface(color = codeBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(b.expression, style = TextStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = 16.sp * fontScale), modifier = Modifier.padding(10.dp))
            }
            is Markdown.Table -> Box(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                Column(Modifier.border(BorderStroke(1.dp, cs.outlineVariant), RoundedCornerShape(6.dp))) {
                    val cols = b.rows.maxOfOrNull { it.size } ?: 0
                    b.rows.forEachIndexed { r, row ->
                        Row(Modifier.background(if (r == 0) cs.surfaceContainerHigh else Color.Transparent)) {
                            for (c in 0 until cols) {
                                Text(
                                    inline(row.getOrElse(c) { "" }),
                                    style = body.copy(fontWeight = if (r == 0) FontWeight.Bold else null),
                                    modifier = Modifier.widthIn(min = 72.dp, max = 220.dp).border(BorderStroke(0.5.dp, cs.outlineVariant)).padding(6.dp),
                                )
                            }
                        }
                    }
                }
            }
            is Markdown.Divider -> HorizontalDivider(Modifier.padding(vertical = 8.dp))
            is Markdown.Image -> Column(Modifier.padding(vertical = 4.dp)) {
                AttachmentImage(b.attachmentId, onClick = onImageClick?.let { { it(b.attachmentId) } })
                if (b.alt.isNotBlank()) Text(b.alt, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            is Markdown.FileRef -> AttachmentChip(b.attachmentId, b.name)
            is Markdown.Collapsible -> {
                var open by rememberSaveable(b.line, b.title) { mutableStateOf(false) }
                Surface(shape = RoundedCornerShape(8.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (open) "Daralt" else "Genişlet")
                            Text(inline(b.title), style = body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 6.dp))
                        }
                        if (open) Column(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp)) {
                            RenderBlocks(b.children, fontScale, search, onToggleCheck, onLink, onImageClick)
                        }
                    }
                }
            }
            is Markdown.Blank -> Box(Modifier.size(6.dp))
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    label: String = "",
    confirm: String = "Tamam",
    singleLine: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = value, onValueChange = { value = it }, label = if (label.isNotEmpty()) ({ Text(label) }) else null, singleLine = singleLine, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, destructive: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun ColorPickerRow(colors: List<Color>, selected: Int, onSelect: (Int) -> Unit, labels: List<String>) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEachIndexed { i, c ->
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .background(if (c == Color.Unspecified) MaterialTheme.colorScheme.surfaceVariant else c)
                    .border(2.dp, if (i == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(role = Role.RadioButton, onClickLabel = labels.getOrElse(i) { "" }) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                if (i == selected) Icon(Icons.Default.Check, contentDescription = labels.getOrElse(i) { "" } + " seçili", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}
