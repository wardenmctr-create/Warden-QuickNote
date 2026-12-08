package com.warden.quicknotes.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaPlayer
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AttachmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object BitmapCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Tembel yükleme: görsel yalnızca göründüğünde, hedef boyuta örneklenerek çözülür. */
    suspend fun load(file: File, maxPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = file.path + "@" + maxPx
        cache.get(key)?.let { return@withContext it }
        if (!file.exists()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@withContext null
        val rotated = try {
            val exif = ExifInterface(file.path)
            val deg = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
        } catch (e: Exception) {
            bmp
        }
        cache.put(key, rotated)
        rotated
    }

    fun invalidate(file: File) {
        cache.snapshot().keys.filter { it.startsWith(file.path + "@") }.forEach { cache.remove(it) }
    }
}

@Composable
fun AttachmentImage(attachmentId: String, modifier: Modifier = Modifier, maxPx: Int = 1080, onClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, attachmentId) {
        val a = context.container.notes.attachment(attachmentId)
        value = a?.let { BitmapCache.load(context.container.notes.fileFor(it), maxPx) }
    }
    val b = bitmap
    if (b == null) {
        Box(modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.BrokenImage, contentDescription = "Görsel yükleniyor veya bulunamadı")
        }
    } else {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = "Ek görsel",
            contentScale = ContentScale.FillWidth,
            modifier = modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(10.dp))
                .let { m -> if (onClick != null) m.then(Modifier.clickableNoRipple(onClick)) else m },
        )
    }
}

fun openAttachment(context: Context, a: AttachmentEntity) {
    val file = context.container.notes.fileFor(a)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(Intent.createChooser(intent, a.fileName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Bu dosyayı açacak uygulama yok", Toast.LENGTH_SHORT).show()
    }
}

/** Uygulama içi basit oynatıcı. Aynı anda tek ses çalınır. */
object AudioPlayback {
    private var player: MediaPlayer? = null
    var playingId by mutableStateOf<String?>(null)
        private set

    fun toggle(file: File, id: String) {
        if (playingId == id) {
            stop(); return
        }
        stop()
        try {
            player = MediaPlayer().apply {
                setDataSource(file.path)
                setOnCompletionListener { stop() }
                prepare()
                start()
            }
            playingId = id
        } catch (e: Exception) {
            stop()
        }
    }

    fun stop() {
        player?.runCatching { stop(); release() }
        player = null
        playingId = null
    }
}

@Composable
fun AttachmentChip(attachmentId: String, label: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val att by produceState<AttachmentEntity?>(null, attachmentId) { value = context.container.notes.attachment(attachmentId) }
    val a = att
    DisposableEffect(attachmentId) { onDispose { if (AudioPlayback.playingId == attachmentId) AudioPlayback.stop() } }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        onClick = { if (a != null && !a.mimeType.startsWith("audio/")) openAttachment(context, a) },
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val isAudio = a?.mimeType?.startsWith("audio/") == true
            if (isAudio && a != null) {
                IconButton(onClick = { AudioPlayback.toggle(context.container.notes.fileFor(a), a.id) }) {
                    val playing = AudioPlayback.playingId == a.id
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (playing) "Duraklat" else "Oynat")
                }
            } else {
                Icon(
                    when {
                        a == null -> Icons.AutoMirrored.Filled.InsertDriveFile
                        a.mimeType == "application/pdf" -> Icons.Default.PictureAsPdf
                        a.mimeType.startsWith("video/") -> Icons.Default.VideoFile
                        a.mimeType.startsWith("audio/") -> Icons.Default.AudioFile
                        else -> Icons.AutoMirrored.Filled.InsertDriveFile
                    },
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                (label.ifBlank { a?.fileName ?: "Ek" }) + (a?.let { "  ·  " + formatSize(it.size) } ?: "  ·  bulunamadı"),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
}

@Composable
fun rememberMutable(initial: Boolean) = remember { mutableStateOf(initial) }
