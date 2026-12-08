package com.warden.quicknotes.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import android.print.PrintAttributes
import android.print.PrintManager
import com.warden.quicknotes.data.AttachmentEntity
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.data.NoteRepository
import com.warden.quicknotes.domain.Markdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val label: String, val extension: String, val mime: String) {
    TXT("Düz metin (.txt)", "txt", "text/plain"),
    MARKDOWN("Markdown (.md)", "md", "text/markdown"),
    HTML("HTML (.html)", "html", "text/html"),
    JSON("JSON (.json)", "json", "application/json"),
}

class Exporter(private val context: Context, private val notes: NoteRepository) {
    private var printingView: WebView? = null

    fun fileName(note: NoteEntity, format: ExportFormat): String {
        val base = note.title.ifBlank { note.plainText.lineSequence().firstOrNull()?.take(40) ?: "" }.ifBlank { "not" }
        return base.replace(Regex("[\\\\/:*?\"<>|\\n]"), "_").trim() + "." + format.extension
    }

    suspend fun render(note: NoteEntity, format: ExportFormat, embedImages: Boolean = true): String = withContext(Dispatchers.IO) {
        when (format) {
            ExportFormat.TXT -> (if (note.title.isNotBlank()) note.title + "\n\n" else "") + Markdown.toPlainText(note.content)
            ExportFormat.MARKDOWN -> (if (note.title.isNotBlank()) "# ${note.title}\n\n" else "") + note.content
            ExportFormat.HTML -> {
                val atts = notes.attachmentsFor(note.id).associateBy { it.id }
                Markdown.toHtml(note.title, note.content) { id -> atts[id]?.let { if (embedImages) dataUri(it) else null } }
            }
            ExportFormat.JSON -> JSONObject()
                .put("id", note.id).put("title", note.title).put("content", note.content)
                .put("format", note.contentFormat).put("createdAt", note.createdAt).put("updatedAt", note.updatedAt)
                .toString(2)
        }
    }

    private fun dataUri(a: AttachmentEntity): String? {
        if (!a.mimeType.startsWith("image/")) return null
        val f = notes.fileFor(a)
        if (!f.exists() || f.length() > 8 * 1024 * 1024) return null
        return "data:${a.mimeType};base64," + Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
    }

    suspend fun write(note: NoteEntity, format: ExportFormat, out: OutputStream) = withContext(Dispatchers.IO) {
        out.write(render(note, format).toByteArray(Charsets.UTF_8))
        out.flush()
    }

    /** Toplu dışa aktarma: her not ayrı Markdown dosyası, ekler attachments/ altında. */
    suspend fun writeBulkZip(list: List<NoteEntity>, out: OutputStream) = withContext(Dispatchers.IO) {
        ZipOutputStream(out).use { zip ->
            val used = mutableSetOf<String>()
            for (n in list) {
                val base = fileName(n, ExportFormat.MARKDOWN).removeSuffix(".md")
                var name = "$base.md"
                var i = 2
                while (!used.add(name)) name = "$base (${i++}).md"
                zip.putNextEntry(ZipEntry(name))
                zip.write(render(n, ExportFormat.MARKDOWN).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for (a in notes.attachmentsFor(n.id)) {
                    val f = notes.fileFor(a)
                    if (!f.exists()) continue
                    zip.putNextEntry(ZipEntry("attachments/${a.storageKey}_${a.fileName.replace("/", "_")}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /** TXT, Markdown ve HTML dosyalarını yeni not olarak içe aktarır. */
    suspend fun importFiles(uris: List<Uri>, folderId: String?): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (uri in uris) {
            val resolver = context.contentResolver
            var name = "İçe aktarılan not"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
            val text = resolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) } ?: continue
            val lower = name.lowercase()
            var title = name.substringBeforeLast('.')
            var content = when {
                lower.endsWith(".html") || lower.endsWith(".htm") -> Markdown.fromHtml(text)
                else -> text.replace("\r\n", "\n")
            }
            // Markdown dosyası tek bir # başlıkla başlıyorsa bunu not başlığı yap.
            val firstLine = content.lineSequence().firstOrNull()
            if (firstLine != null && firstLine.startsWith("# ")) {
                title = firstLine.removePrefix("# ").trim()
                content = content.substringAfter('\n', "").trimStart('\n')
            }
            notes.createNote(title, content, folderId)
            count++
        }
        count
    }

    /** Android yazdırma hizmeti: yazıcıya gönderme veya "PDF olarak kaydet". */
    fun print(activityContext: Context, title: String, html: String) {
        val webView = WebView(activityContext)
        printingView = webView // yazdırma bitene kadar çöp toplayıcıdan korunur
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                val pm = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val jobName = title.ifBlank { "Warden not" }
                pm.print(jobName, view.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                printingView = null
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
