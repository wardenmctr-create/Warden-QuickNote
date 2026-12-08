package com.warden.quicknotes.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warden.quicknotes.container
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.ui.common.ConfirmDialog
import com.warden.quicknotes.ui.common.EmptyState
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

private fun NoteEntity.displayTitle() =
    if (locked) title.ifBlank { "Kilitli not" } else title.ifBlank { plainText.lineSequence().firstOrNull().orEmpty().ifBlank { "Başlıksız not" } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val notes by remember { c.notes.observeArchived() }.collectAsStateWithLifecycle(initialValue = emptyList())
    Scaffold(topBar = {
        TopAppBar(title = { Text("Arşiv") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } })
    }) { p ->
        LazyColumn(Modifier.padding(p).fillMaxSize()) {
            if (notes.isEmpty()) item { EmptyState("Arşiv boş", "Arşivlenen notlar ana listeden kaldırılır ama silinmez.") }
            items(notes, key = { it.id }) { n ->
                ListItem(
                    headlineContent = { Text(n.displayTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(Dates.relative(n.updatedAt)) },
                    trailingContent = { IconButton(onClick = { scope.launch { c.notes.setArchived(listOf(n.id), false) } }) { Icon(Icons.Default.Unarchive, "Arşivden çıkar") } },
                    modifier = Modifier.clickable(enabled = !n.locked) { onOpen(n.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(onBack: () -> Unit, trashDays: Int) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val notes by remember { c.notes.observeTrash() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var confirm by remember { mutableStateOf<List<String>?>(null) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Çöp kutusu") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            actions = { if (notes.isNotEmpty()) IconButton(onClick = { confirm = notes.map { it.id } }) { Icon(Icons.Default.DeleteSweep, "Çöp kutusunu boşalt") } },
        )
    }) { p ->
        LazyColumn(Modifier.padding(p).fillMaxSize()) {
            item {
                Text(
                    if (trashDays > 0) "Çöp kutusundaki notlar $trashDays gün sonra kalıcı olarak silinir." else "Otomatik silme kapalı.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
                )
            }
            if (notes.isEmpty()) item { EmptyState("Çöp kutusu boş", "Silinen notlar burada kurtarılabilir.") }
            items(notes, key = { it.id }) { n ->
                ListItem(
                    headlineContent = { Text(n.displayTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("Silindi: " + Dates.relative(n.deletedAt ?: 0)) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { scope.launch { c.notes.restore(listOf(n.id)) } }) { Icon(Icons.Default.Restore, "Geri yükle") }
                            IconButton(onClick = { confirm = listOf(n.id) }) { Icon(Icons.Default.DeleteForever, "Kalıcı olarak sil") }
                        }
                    },
                )
            }
        }
    }
    confirm?.let { ids ->
        ConfirmDialog("Kalıcı olarak sil", "${ids.size} not ve ekleri kalıcı olarak silinecek. Bu işlem geri alınamaz.", "Kalıcı sil", destructive = true, onDismiss = { confirm = null }) {
            scope.launch { c.notes.deletePermanently(ids) }
            confirm = null
        }
    }
}

data class BuiltInTemplate(val title: String, val content: String)

val BuiltInTemplates = listOf(
    BuiltInTemplate("Hata raporu", "## Ortam\n- Uygulama / sürüm: \n- Cihaz: \n\n## Adımlar\n1. \n2. \n\n## Beklenen\n\n## Gerçekleşen\n\n## Notlar\n"),
    BuiltInTemplate("Toplantı notu", "## Katılımcılar\n- \n\n## Gündem\n1. \n\n## Kararlar\n- \n\n## Yapılacaklar\n- [ ] \n"),
    BuiltInTemplate("Günlük", "## Bugün\n\n## Minnettar olduklarım\n- \n\n## Yarın için\n- [ ] \n"),
    BuiltInTemplate("Yapılacaklar listesi", "- [ ] \n- [ ] \n- [ ] \n"),
    BuiltInTemplate("Haftalık plan", "## Pazartesi\n- [ ] \n## Salı\n- [ ] \n## Çarşamba\n- [ ] \n## Perşembe\n- [ ] \n## Cuma\n- [ ] \n## Hafta sonu\n- [ ] \n"),
    BuiltInTemplate("Proje", "## Amaç\n\n## Kapsam\n\n## Kilometre taşları\n| Adım | Tarih | Durum |\n| --- | --- | --- |\n|  |  |  |\n\n## Riskler\n- \n"),
    BuiltInTemplate("Ders notu (Cornell)", "## Konu\n\n## Notlar\n\n+++ Anahtar sorular\n- \n+++\n\n## Özet\n"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(onBack: () -> Unit, onUseTemplate: (templateNoteId: String?, builtIn: BuiltInTemplate?) -> Unit, onEdit: (String) -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val custom by remember { c.notes.observeTemplates() }.collectAsStateWithLifecycle(initialValue = emptyList())
    Scaffold(topBar = {
        TopAppBar(title = { Text("Şablonlar") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } })
    }) { p ->
        LazyColumn(Modifier.padding(p).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Text("Hazır şablonlar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp)) }
            items(BuiltInTemplates) { t ->
                ListItem(
                    headlineContent = { Text(t.title) },
                    supportingContent = { Text(t.content.lines().filter { it.isNotBlank() }.take(2).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.clickable { onUseTemplate(null, t) },
                )
            }
            item { Text("Kendi şablonlarım", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp)) }
            if (custom.isEmpty()) item {
                Text("Bir notu düzenleyici menüsünden \"Şablon olarak kaydet\" ile buraya ekleyebilirsiniz.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            }
            items(custom, key = { it.id }) { n ->
                ListItem(
                    headlineContent = { Text(n.title.ifBlank { "Başlıksız şablon" }) },
                    trailingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                            TextButton(onClick = { onEdit(n.id) }) { Text("Düzenle") }
                            TextButton(onClick = { scope.launch { c.notes.setTemplate(n.id, false) } }) { Text("Kaldır") }
                        }
                    },
                    modifier = Modifier.clickable { onUseTemplate(n.id, null) },
                )
            }
        }
    }
}

/** Bilgi grafiği: notlar düğüm, bağlantılar kenar. Basit kuvvet yerleşimi; sürükle/yakınlaştır, dokununca açılır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val c = LocalContext.current.container
    val notes by remember { c.notes.observeActive() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val links by remember { c.notes.observeAllLinks() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val cs = MaterialTheme.colorScheme
    var scale by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    val visible = remember(notes) { notes.filter { !it.locked } }
    val ids = remember(visible) { visible.map { it.id.lowercase() }.toSet() }
    val edges = remember(links, ids) { links.filter { it.sourceNoteId.lowercase() in ids && it.targetNoteId.lowercase() in ids } }
    val connected = remember(edges) { edges.flatMap { listOf(it.sourceNoteId.lowercase(), it.targetNoteId.lowercase()) }.toSet() }
    val nodes = remember(visible, connected) { visible.filter { it.id.lowercase() in connected }.take(300) }
    val positions = remember(nodes, edges) { layout(nodes.map { it.id.lowercase() }, edges.map { it.sourceNoteId.lowercase() to it.targetNoteId.lowercase() }) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Bilgi grafiği") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } })
    }) { p ->
        if (nodes.isEmpty()) {
            Box(Modifier.padding(p)) { EmptyState("Bağlantı yok", "Profesyonel modda düzenleyicideki bağlantı düğmesiyle notları birbirine bağlayın; burada ağ olarak görünür.") }
            return@Scaffold
        }
        androidx.compose.foundation.Canvas(
            Modifier.padding(p).fillMaxSize().background(cs.surface)
                .pointerInput(Unit) { detectTransformGestures { _, panChange, zoom, _ -> scale = (scale * zoom).coerceIn(0.3f, 4f); pan += panChange } }
                .pointerInput(positions, scale, pan) {
                    detectTapGestures { tap ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val hit = positions.entries.minByOrNull { (_, pos) ->
                            val s = center + pan + pos * scale
                            hypot(s.x - tap.x, s.y - tap.y)
                        }
                        if (hit != null) {
                            val s = center + pan + hit.value * scale
                            if (hypot(s.x - tap.x, s.y - tap.y) < 40f) nodes.firstOrNull { it.id.lowercase() == hit.key }?.let { onOpen(it.id) }
                        }
                    }
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f) + pan
            edges.forEach { e ->
                val a = positions[e.sourceNoteId.lowercase()] ?: return@forEach
                val b = positions[e.targetNoteId.lowercase()] ?: return@forEach
                drawLine(cs.outline.copy(alpha = 0.6f), center + a * scale, center + b * scale, 2f)
            }
            val paint = android.graphics.Paint().apply { color = cs.onSurface.toArgb(); textSize = 28f * scale.coerceIn(0.6f, 1.5f); isAntiAlias = true }
            nodes.forEach { n ->
                val pos = positions[n.id.lowercase()] ?: return@forEach
                val s = center + pos * scale
                val degree = edges.count { it.sourceNoteId.equals(n.id, true) || it.targetNoteId.equals(n.id, true) }
                drawCircle(cs.primary, 8f + 3f * sqrt(degree.toFloat()), s)
                drawIntoCanvas { it.nativeCanvas.drawText(n.displayTitle().take(24), s.x + 14f, s.y + 8f, paint) }
            }
        }
    }
}

private fun layout(ids: List<String>, edges: List<Pair<String, String>>): Map<String, Offset> {
    val n = ids.size
    if (n == 0) return emptyMap()
    val pos = HashMap<String, Offset>()
    ids.forEachIndexed { i, id ->
        val a = 2 * Math.PI * i / n
        val r = 120f + 18f * n
        pos[id] = Offset((r * cos(a)).toFloat(), (r * sin(a)).toFloat())
    }
    val k = 140f
    repeat(if (n > 150) 60 else 150) {
        val disp = HashMap<String, Offset>().apply { ids.forEach { put(it, Offset.Zero) } }
        for (i in 0 until n) for (j in i + 1 until n) {
            val a = ids[i]; val b = ids[j]
            val d = pos[a]!! - pos[b]!!
            val dist = maxOf(1f, d.getDistance())
            val f = k * k / dist
            val v = d / dist * f
            disp[a] = disp[a]!! + v
            disp[b] = disp[b]!! - v
        }
        for ((a, b) in edges) {
            val pa = pos[a] ?: continue; val pb = pos[b] ?: continue
            val d = pa - pb
            val dist = maxOf(1f, d.getDistance())
            val v = d / dist * (dist * dist / k)
            disp[a] = disp[a]!! - v
            disp[b] = disp[b]!! + v
        }
        for (id in ids) {
            val d = disp[id]!!
            val len = maxOf(1f, d.getDistance())
            pos[id] = pos[id]!! + d / len * minOf(len, 20f) - pos[id]!! * 0.01f
        }
    }
    return pos
}
