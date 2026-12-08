package com.warden.quicknotes.ui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.warden.quicknotes.data.ViewMode
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.ui.common.highlight
import com.warden.quicknotes.ui.theme.LocalUiPrefs
import com.warden.quicknotes.ui.theme.noteColor

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NoteItem(
    item: NoteListItem,
    viewMode: ViewMode,
    selected: Boolean,
    query: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val n = item.note
    val prefs = LocalUiPrefs.current
    val cs = MaterialTheme.colorScheme
    val bg = noteColor(n.color, prefs.dark).takeIf { it != Color.Unspecified } ?: cs.surfaceContainerLow
    val compact = viewMode == ViewMode.COMPACT || viewMode == ViewMode.LIST
    val titleText = n.title.ifBlank { if (n.locked) "Kilitli not" else n.plainText.lineSequence().firstOrNull().orEmpty().ifBlank { "Başlıksız not" } }
    // Kilitli notun içeriği önizlemede gösterilmez.
    val preview = if (n.locked) "" else if (n.title.isBlank()) n.plainText.substringAfter('\n', "") else n.plainText
    val hlColor = if (prefs.dark) Color(0xFF6B5E10) else Color(0xFFFFF3A0)

    Surface(
        shape = RoundedCornerShape(if (compact) 10.dp else 16.dp),
        color = bg,
        border = if (selected) BorderStroke(2.dp, cs.primary) else BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = buildString {
                    append(titleText)
                    if (n.pinned) append(", sabitlenmiş")
                    if (n.locked) append(", kilitli")
                }
                if (selected) stateDescription = "Seçili"
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Seç"),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = if (viewMode == ViewMode.COMPACT) 8.dp else 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp).padding(end = 4.dp))
                if (n.pinned) Icon(Icons.Default.PushPin, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                if (n.favorite) Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF5B400), modifier = Modifier.size(16.dp))
                if (n.locked) Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                if (n.pinned || n.favorite || n.locked || selected) Spacer(Modifier.width(6.dp))
                Text(
                    highlight(titleText, query, hlColor),
                    style = if (compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (viewMode == ViewMode.COMPACT) Text(Dates.relative(n.updatedAt), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            if (viewMode != ViewMode.COMPACT && preview.isNotBlank()) {
                Text(
                    highlight(snippet(preview, query), query, hlColor),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = if (prefs.lite) 2 else when (viewMode) { ViewMode.CARD -> 6; ViewMode.GRID -> 8; else -> 2 },
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (item.checkTotal > 0 && viewMode != ViewMode.COMPACT) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckBox, contentDescription = null, modifier = Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                    LinearProgressIndicator(
                        progress = { item.checkDone.toFloat() / item.checkTotal },
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    )
                    Text("${item.checkDone}/${item.checkTotal}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
            if (viewMode != ViewMode.COMPACT) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(Dates.relative(n.updatedAt), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    if (item.attachments > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AttachFile, contentDescription = "${item.attachments} ek", modifier = Modifier.size(12.dp), tint = cs.onSurfaceVariant)
                        Text("${item.attachments}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                    if (item.openTasks > 0) Text("${item.openTasks} görev", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                    if (n.contextLabel.isNotBlank()) Text("@${n.contextLabel}", style = MaterialTheme.typography.labelSmall, color = cs.tertiary)
                    for (t in item.tags.take(4)) {
                        Surface(shape = RoundedCornerShape(6.dp), color = cs.primary.copy(alpha = 0.12f)) {
                            Text("#${t.name}", style = MaterialTheme.typography.labelSmall, color = cs.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Arama terimi metnin ilerisindeyse eşleşmenin etrafını gösterir. */
private fun snippet(text: String, query: String?): String {
    val flat = text.replace('\n', ' ')
    val q = query?.trim().orEmpty()
    if (q.isEmpty()) return text.take(600)
    val idx = flat.indexOf(q, ignoreCase = true)
    if (idx < 80) return flat.take(600)
    return "…" + flat.substring(idx - 60).take(600)
}
