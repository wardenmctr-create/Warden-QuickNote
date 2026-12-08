package com.warden.quicknotes.ui.editor

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warden.quicknotes.container
import com.warden.quicknotes.data.NoteRevisionEntity
import com.warden.quicknotes.data.NoteTitle
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.domain.Markdown
import com.warden.quicknotes.ui.common.BitmapCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

@Composable
fun NoteLinkPickerDialog(excludeId: String, onDismiss: () -> Unit, onPick: (NoteTitle) -> Unit) {
    val context = LocalContext.current
    val titles by remember { context.container.notes.observeTitles() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nota bağlantı ekle") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, placeholder = { Text("Not ara") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(titles.filter { it.id != excludeId && (q.isBlank() || it.title.contains(q, true)) }, key = { it.id }) { t ->
                        Text(
                            t.title.ifBlank { "Başlıksız not" },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(t) }.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun WebLinkDialog(initialText: String, onDismiss: () -> Unit, onInsert: (text: String, url: String) -> Unit) {
    var text by remember { mutableStateOf(initialText) }
    var url by remember { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Web bağlantısı") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, label = { Text("Görünen metin") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("Adres") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onInsert(text.ifBlank { url }, url.trim()) }, enabled = url.length > 8) { Text("Ekle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun FindReplaceBar(
    content: String,
    onReplace: (String) -> Unit,
    onFind: (start: Int, end: Int) -> Unit,
    onClose: () -> Unit,
) {
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var index by remember { mutableStateOf(0) }
    val matches = remember(content, find, caseSensitive) {
        if (find.isEmpty()) emptyList() else buildList {
            var i = content.indexOf(find, 0, !caseSensitive)
            while (i >= 0) { add(i); i = content.indexOf(find, i + find.length, !caseSensitive) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(find, { find = it; index = 0 }, label = { Text("Bul") }, singleLine = true, modifier = Modifier.weight(1f))
            Text(if (matches.isEmpty()) "0" else "${index + 1}/${matches.size}", modifier = Modifier.padding(horizontal = 8.dp))
            TextButton(onClick = {
                if (matches.isNotEmpty()) {
                    index = (index + 1) % matches.size
                    onFind(matches[index], matches[index] + find.length)
                }
            }, enabled = matches.isNotEmpty()) { Text("Sonraki") }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(replace, { replace = it }, label = { Text("Değiştir") }, singleLine = true, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                val i = matches.getOrNull(index) ?: return@TextButton
                onReplace(content.substring(0, i) + replace + content.substring(i + find.length))
            }, enabled = matches.isNotEmpty()) { Text("Bir") }
            TextButton(onClick = { onReplace(content.replace(find, replace, !caseSensitive)) }, enabled = matches.isNotEmpty()) { Text("Tümü") }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(caseSensitive, { caseSensitive = it })
            Text("Büyük/küçük harf duyarlı", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Kapat") }
        }
        HorizontalDivider()
    }
}

@Composable
fun RevisionHistoryDialog(noteId: String, onDismiss: () -> Unit, onRestore: (NoteRevisionEntity) -> Unit) {
    val context = LocalContext.current
    val revisions by remember(noteId) { context.container.notes.observeRevisions(noteId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    var preview by remember { mutableStateOf<NoteRevisionEntity?>(null) }
    val p = preview
    if (p != null) {
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(Dates.formatDateTime(p.createdAt)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        if (p.title.isNotBlank()) Text(p.title, style = MaterialTheme.typography.titleMedium)
                        Text(Markdown.toPlainText(p.content), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onRestore(p); preview = null }) { Text("Bu sürümü geri yükle") } },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Geri") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sürüm geçmişi") },
        text = {
            if (revisions.isEmpty()) Text("Henüz kayıtlı sürüm yok. Sürümler düzenleme sırasında en fazla 10 dakikada bir ve not kapatılırken oluşturulur.")
            else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(revisions, key = { it.id }) { r ->
                    Column(Modifier.fillMaxWidth().clickable { preview = r }.padding(vertical = 10.dp)) {
                        Text(Dates.formatDateTime(r.createdAt), style = MaterialTheme.typography.bodyLarge)
                        Text(Markdown.toPlainText(r.content).replace('\n', ' ').take(90), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

@Composable
fun TocDialog(content: String, onDismiss: () -> Unit, onJump: (line: Int) -> Unit, onInsert: () -> Unit) {
    val toc = remember(content) { Markdown.tableOfContents(content) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("İçindekiler") },
        text = {
            if (toc.isEmpty()) Text("Notta başlık yok. Araç çubuğundaki H düğmesiyle başlık ekleyebilirsiniz.")
            else LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(toc) { e ->
                    Text(e.title, modifier = Modifier.fillMaxWidth().clickable { onJump(e.line) }.padding(start = ((e.level - 1) * 14).dp, top = 8.dp, bottom = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onInsert, enabled = toc.isNotEmpty()) { Text("Nota ekle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

fun tocMarkdown(content: String): String =
    Markdown.tableOfContents(content).joinToString("\n") { "  ".repeat(it.level - 1) + "- " + it.title }

/** Ses kaydı: mikrofon izni yalnızca bu özellik kullanılırken istenir. */
@Composable
fun AudioRecorderDialog(onDismiss: () -> Unit, onRecorded: (File) -> Unit) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var seconds by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    fun start() {
        try {
            val dir = File(context.cacheDir, "capture").apply { mkdirs() }
            val f = File(dir, "ses-${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(f.path)
            r.prepare()
            r.start()
            recorder = r
            file = f
            seconds = 0
        } catch (e: Exception) {
            error = "Kayıt başlatılamadı: ${e.message}"
        }
    }

    fun stop(save: Boolean) {
        val r = recorder ?: return
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        val f = file
        if (save && ok && f != null && f.length() > 0) onRecorded(f) else f?.delete()
    }

    LaunchedEffect(recorder) {
        while (recorder != null) {
            delay(1000); seconds++
        }
    }
    DisposableEffect(Unit) { onDispose { stop(false) } }

    AlertDialog(
        onDismissRequest = { stop(false); onDismiss() },
        title = { Text("Ses kaydı") },
        text = {
            Column {
                Text(if (recorder != null) "Kaydediliyor… %02d:%02d".format(seconds / 60, seconds % 60) else "Kayda başlamak için düğmeye basın.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (recorder == null) Button(onClick = ::start) { Icon(Icons.Default.Mic, null); Text(" Başlat") }
            else Button(onClick = { stop(true); onDismiss() }) { Icon(Icons.Default.Stop, null); Text(" Durdur ve ekle") }
        },
        dismissButton = { TextButton(onClick = { stop(false); onDismiss() }) { Text("Vazgeç") } },
    )
}

/** Görsel düzenleme: döndürme ve yeniden boyutlandırma/sıkıştırma. */
@Composable
fun ImageEditDialog(attachmentId: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val bmp by produceState<Bitmap?>(null, attachmentId, version) {
        val a = context.container.notes.attachment(attachmentId)
        value = a?.let { BitmapCache.load(context.container.notes.fileFor(it), 1080) }
    }

    fun transform(rotate: Float, maxSide: Int?) {
        scope.launch {
            busy = true
            withContext(Dispatchers.IO) {
                val c = context.container
                val a = c.notes.attachment(attachmentId) ?: return@withContext
                val file = c.notes.fileFor(a)
                val src = BitmapCache.load(file, maxSide ?: 4096) ?: return@withContext
                var out = src
                if (rotate != 0f) out = Bitmap.createBitmap(out, 0, 0, out.width, out.height, Matrix().apply { postRotate(rotate) }, true)
                if (maxSide != null && max(out.width, out.height) > maxSide) {
                    val scale = maxSide.toFloat() / max(out.width, out.height)
                    out = Bitmap.createScaledBitmap(out, (out.width * scale).toInt(), (out.height * scale).toInt(), true)
                }
                val tmp = File(file.path + ".tmp")
                tmp.outputStream().use { out.compress(if (a.mimeType == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 85, it) }
                tmp.renameTo(file)
                BitmapCache.invalidate(file)
                c.db.attachments().upsert(a.copy(size = file.length(), checksum = com.warden.quicknotes.data.NoteRepository.sha256(file)))
            }
            busy = false
            version++
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Görsel") },
        text = {
            Column {
                bmp?.let { Image(it.asImageBitmap(), contentDescription = "Görsel önizleme", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { transform(-90f, null) }, enabled = !busy) { Text("↺ Döndür") }
                    TextButton(onClick = { transform(90f, null) }, enabled = !busy) { Text("↻ Döndür") }
                    TextButton(onClick = { transform(0f, 1600) }, enabled = !busy) { Text("Küçült") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDelete) { Text("Eki sil", color = MaterialTheme.colorScheme.error) } },
    )
}
