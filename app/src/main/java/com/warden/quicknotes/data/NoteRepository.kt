package com.warden.quicknotes.data

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.warden.quicknotes.domain.Markdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

sealed interface SaveResult {
    data class Saved(val noteId: String, val revision: Long) : SaveResult
    /** Boş yeni not: kayıt oluşturulmadı. */
    data object Skipped : SaveResult
    /** Not başka bir düzenleyicide değişti. Yerel içerik ezilmedi. */
    data class Conflict(val current: NoteEntity?) : SaveResult
    data class Failed(val message: String) : SaveResult
}

/**
 * Tüm düzenleyiciler (ana editör ve Fast Note) bu ortak depoyu kullanır; aynı veri tabanı
 * ve not kimlikleri paylaşılır, ayrı kopya veya eşitleme yoktur.
 */
class NoteRepository(private val context: Context, val db: AppDatabase) {
    private val notes = db.notes()
    private val tags = db.tags()
    private val attachments = db.attachments()
    private val revisions = db.revisions()
    private val links = db.links()

    val attachmentDir: File get() = File(context.filesDir, "attachments").apply { mkdirs() }

    fun observeActive(): Flow<List<NoteEntity>> = notes.observeActive()
    fun observeArchived() = notes.observeArchived()
    fun observeTrash() = notes.observeTrash()
    fun observeTemplates() = notes.observeTemplates()
    fun observeRecent(limit: Int) = notes.observeRecent(limit)
    fun observeNote(id: String) = notes.observe(id)
    fun observeTitles() = notes.observeTitles()
    fun observeTagsForNote(id: String) = tags.observeForNote(id)
    fun observeAttachments(id: String) = attachments.observeForNote(id)
    fun observeRevisions(id: String) = revisions.observeForNote(id)
    fun observeBacklinks(id: String) = links.observeBacklinks(id)
    fun observeAllLinks() = links.observeAll()
    fun observeCrossRefs() = tags.observeCrossRefs()
    fun observeAttachmentCounts() = attachments.observeCounts()

    suspend fun get(id: String): NoteEntity? = notes.get(id)

    /**
     * Notu kaydeder. [expectedRevision], düzenleyicinin bildiği son revizyondur. Veri tabanındaki
     * revizyon farklıysa içerik ezilmez, [SaveResult.Conflict] döner.
     */
    suspend fun save(
        noteId: String,
        title: String,
        content: String,
        expectedRevision: Long,
        isNew: Boolean,
        folderId: String? = null,
        contextLabel: String = "",
    ): SaveResult = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val now = System.currentTimeMillis()
                val plain = Markdown.toPlainText(content)
                val existing = notes.get(noteId)
                if (existing == null) {
                    if (!isNew) return@withTransaction SaveResult.Conflict(null)
                    if (title.isBlank() && content.isBlank()) return@withTransaction SaveResult.Skipped
                    notes.insert(
                        NoteEntity(
                            id = noteId, title = title, content = content, plainText = plain,
                            createdAt = now, updatedAt = now, folderId = folderId, revision = 1,
                            contextLabel = contextLabel,
                        )
                    )
                    updateLinks(noteId, content)
                    return@withTransaction SaveResult.Saved(noteId, 1)
                }
                if (existing.title == title && existing.content == content) {
                    // İçerik zaten aynı: yazma gerekmez, düzenleyici güncel revizyonu öğrenir.
                    return@withTransaction SaveResult.Saved(noteId, existing.revision)
                }
                maybeSnapshot(existing, now)
                val changed = notes.updateContentIfRevision(noteId, title, content, plain, now, expectedRevision)
                if (changed == 0) return@withTransaction SaveResult.Conflict(existing)
                updateLinks(noteId, content)
                SaveResult.Saved(noteId, expectedRevision + 1)
            }
        } catch (e: SQLiteFullException) {
            SaveResult.Failed("Depolama dolu. Metni kopyalayın veya yer açın.")
        } catch (e: Exception) {
            SaveResult.Failed(e.message ?: "Bilinmeyen kayıt hatası")
        }
    }

    private suspend fun maybeSnapshot(existing: NoteEntity, now: Long) {
        if (existing.title.isBlank() && existing.content.isBlank()) return
        val last = revisions.latest(existing.id)
        if (last == null || now - last.createdAt > SNAPSHOT_INTERVAL_MS) {
            revisions.insert(NoteRevisionEntity(noteId = existing.id, revision = existing.revision, title = existing.title, content = existing.content, createdAt = now))
            revisions.prune(existing.id, MAX_REVISIONS)
        }
    }

    /** Kapatmada veya açık kayıtta anlık sürüm noktası oluşturur. */
    suspend fun snapshotNow(noteId: String) = withContext(Dispatchers.IO) {
        val n = notes.get(noteId) ?: return@withContext
        val last = revisions.latest(noteId)
        if (last != null && last.content == n.content && last.title == n.title) return@withContext
        if (n.content.isBlank() && n.title.isBlank()) return@withContext
        revisions.insert(NoteRevisionEntity(noteId = n.id, revision = n.revision, title = n.title, content = n.content))
        revisions.prune(noteId, MAX_REVISIONS)
    }

    private suspend fun updateLinks(noteId: String, content: String) {
        links.clearFrom(noteId)
        val targets = Markdown.linkedNoteIds(content).filter { it != noteId.lowercase() }
        if (targets.isNotEmpty()) links.insertAll(targets.map { NoteLinkEntity(noteId, it) })
    }

    /** Çakışmada yerel içeriği kaybetmemek için ayrı bir kopya oluşturur. */
    suspend fun saveConflictCopy(original: NoteEntity?, title: String, content: String): String {
        val id = newId()
        val copyTitle = (title.ifBlank { original?.title ?: "" }).let { if (it.isBlank()) "Çakışan kopya" else "$it (çakışan kopya)" }
        save(id, copyTitle, content, 0, isNew = true, folderId = original?.folderId)
        return id
    }

    suspend fun createNote(title: String = "", content: String = "", folderId: String? = null): String {
        val id = newId()
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            notes.insert(NoteEntity(id = id, title = title, content = content, plainText = Markdown.toPlainText(content), createdAt = now, updatedAt = now, folderId = folderId, revision = 1))
            updateLinks(id, content)
        }
        return id
    }

    suspend fun duplicate(id: String): String? = withContext(Dispatchers.IO) {
        val n = notes.get(id) ?: return@withContext null
        val newId = createNote(if (n.title.isBlank()) "" else "${n.title} (kopya)", n.content, n.folderId)
        val refs = tags.allCrossRefs().filter { it.noteId == id }.map { NoteTagCrossRef(newId, it.tagId) }
        tags.addToNote(refs)
        copyAttachments(id, newId)
        newId
    }

    private suspend fun copyAttachments(fromNote: String, toNote: String) {
        for (a in attachments.forNote(fromNote)) {
            val src = File(attachmentDir, a.storageKey)
            if (!src.exists()) continue
            val newAtt = a.copy(id = newId(), noteId = toNote, storageKey = newId())
            src.copyTo(File(attachmentDir, newAtt.storageKey))
            attachments.upsert(newAtt)
        }
    }

    /** Seçilen notları sırayla tek notta birleştirir; kaynaklar çöp kutusuna taşınır. */
    suspend fun merge(ids: List<String>): String? = withContext(Dispatchers.IO) {
        val list = notes.getMany(ids).sortedBy { it.createdAt }
        if (list.size < 2) return@withContext null
        val content = list.joinToString("\n\n---\n\n") { n ->
            (if (n.title.isNotBlank()) "## ${n.title}\n\n" else "") + n.content
        }
        val newId = createNote(list.first().title.ifBlank { "Birleştirilmiş not" }, content, list.first().folderId)
        for (n in list) {
            for (a in attachments.forNote(n.id)) attachments.upsert(a.copy(noteId = newId))
        }
        val refs = tags.allCrossRefs().filter { it.noteId in ids }.map { NoteTagCrossRef(newId, it.tagId) }
        tags.addToNote(refs)
        notes.setDeleted(ids, System.currentTimeMillis())
        newId
    }

    /** Notu verilen karakter konumundan ikiye böler. Yeni notun kimliğini döner. */
    suspend fun split(id: String, position: Int, currentTitle: String, currentContent: String, revision: Long): Pair<SaveResult, String?> {
        val pos = position.coerceIn(0, currentContent.length)
        val first = currentContent.substring(0, pos).trimEnd()
        val second = currentContent.substring(pos).trimStart()
        if (second.isBlank()) return SaveResult.Skipped to null
        val result = save(id, currentTitle, first, revision, isNew = false)
        if (result !is SaveResult.Saved) return result to null
        val n = notes.get(id)
        val newId = createNote(if (currentTitle.isBlank()) "" else "$currentTitle (2)", second, n?.folderId)
        return result to newId
    }

    suspend fun setPinned(ids: List<String>, v: Boolean) = notes.setPinned(ids, v, System.currentTimeMillis())
    suspend fun setFavorite(ids: List<String>, v: Boolean) = notes.setFavorite(ids, v)
    suspend fun setArchived(ids: List<String>, v: Boolean) = notes.setArchived(ids, v, System.currentTimeMillis())
    suspend fun moveToTrash(ids: List<String>) = notes.setDeleted(ids, System.currentTimeMillis())
    suspend fun restore(ids: List<String>) = notes.setDeleted(ids, null)
    suspend fun moveToFolder(ids: List<String>, folderId: String?) = notes.moveToFolder(ids, folderId, System.currentTimeMillis())
    suspend fun setColor(ids: List<String>, color: Int) = notes.setColor(ids, color)
    suspend fun setLocked(id: String, v: Boolean) = notes.setLocked(id, v)
    suspend fun setReadOnly(id: String, v: Boolean) = notes.setReadOnly(id, v)
    suspend fun setTemplate(id: String, v: Boolean) = notes.setTemplate(id, v)
    suspend fun setContextLabel(id: String, label: String) = notes.setContextLabel(id, label)
    suspend fun setSortOrder(id: String, order: Long) = notes.setSortOrder(id, order)

    /** Kalıcı silme: yalnızca açık onaydan sonra çağrılmalıdır. Ekler de silinir. */
    suspend fun deletePermanently(ids: List<String>) = withContext(Dispatchers.IO) {
        val atts = attachments.forNotes(ids)
        db.withTransaction {
            attachments.deleteForNotes(ids)
            tags.removeAllForNotes(ids)
            revisions.deleteForNotes(ids)
            links.deleteForNotes(ids)
            notes.deletePermanently(ids)
        }
        atts.forEach { File(attachmentDir, it.storageKey).delete() }
    }

    suspend fun purgeTrash(olderThanDays: Int) {
        if (olderThanDays <= 0) return
        val before = System.currentTimeMillis() - olderThanDays * 24L * 3600_000L
        val ids = notes.trashOlderThan(before)
        if (ids.isNotEmpty()) deletePermanently(ids)
    }

    // --- Etiketler ---
    suspend fun addTagByName(noteIds: List<String>, name: String): TagEntity {
        val clean = name.trim().removePrefix("#")
        val tag = tags.findByName(clean) ?: TagEntity(name = clean).also { tags.upsert(it) }
        tags.addToNote(noteIds.map { NoteTagCrossRef(it, tag.id) })
        return tag
    }

    suspend fun addTag(noteIds: List<String>, tagId: String) = tags.addToNote(noteIds.map { NoteTagCrossRef(it, tagId) })
    suspend fun removeTag(noteId: String, tagId: String) = tags.removeFromNote(noteId, tagId)

    // --- Ekler ---
    suspend fun importAttachment(noteId: String, uri: Uri, mimeHint: String? = null): AttachmentEntity? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mime = mimeHint ?: resolver.getType(uri) ?: "application/octet-stream"
            var name = "dosya"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
            val key = newId()
            val target = File(attachmentDir, key)
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        digest.update(buf, 0, r)
                        size += r
                    }
                }
            } ?: return@withContext null
            val att = AttachmentEntity(noteId = noteId, mimeType = mime, fileName = name, storageKey = key, size = size, checksum = digest.digest().toHex())
            attachments.upsert(att)
            att
        } catch (e: IOException) {
            null
        }
    }

    /** Uygulamanın oluşturduğu bir dosyayı (çizim, ses kaydı, kamera) ek olarak taşır. */
    suspend fun adoptFile(noteId: String, file: File, mime: String, name: String): AttachmentEntity = withContext(Dispatchers.IO) {
        val key = newId()
        val target = File(attachmentDir, key)
        if (!file.renameTo(target)) {
            file.copyTo(target, overwrite = true)
            file.delete()
        }
        val att = AttachmentEntity(noteId = noteId, mimeType = mime, fileName = name, storageKey = key, size = target.length(), checksum = sha256(target))
        attachments.upsert(att)
        att
    }

    suspend fun deleteAttachment(id: String) = withContext(Dispatchers.IO) {
        val a = attachments.get(id) ?: return@withContext
        attachments.delete(id)
        File(attachmentDir, a.storageKey).delete()
    }

    suspend fun attachment(id: String) = attachments.get(id)
    fun fileFor(a: AttachmentEntity) = File(attachmentDir, a.storageKey)
    suspend fun attachmentsFor(noteId: String) = attachments.forNote(noteId)

    suspend fun storageUsage(): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("warden_notes.db")
        val dbSize = listOf(dbFile, File(dbFile.path + "-wal"), File(dbFile.path + "-shm")).sumOf { if (it.exists()) it.length() else 0L }
        dbSize to attachments.totalSize()
    }

    // --- Arama ---
    data class SearchOptions(
        val query: String,
        val exactPhrase: Boolean = false,
        val caseSensitive: Boolean = false,
    )

    suspend fun search(options: SearchOptions): List<NoteEntity> = withContext(Dispatchers.IO) {
        val q = options.query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val fts = buildFtsQuery(q, options.exactPhrase)
        val results = try {
            if (fts.isBlank()) emptyList() else notes.search(fts)
        } catch (e: Exception) {
            emptyList()
        }
        // FTS büyük-küçük harfe duyarsızdır; Türkçe İ/ı ve noktalama için yedek tarama da yapılır.
        val fallback = if (results.isEmpty()) {
            notes.all().filter { it.deletedAt == null && !it.isTemplate && (it.title.contains(q, true) || it.plainText.contains(q, true)) }
        } else results
        if (options.caseSensitive) fallback.filter { it.title.contains(q) || it.plainText.contains(q) } else fallback
    }

    companion object {
        const val SNAPSHOT_INTERVAL_MS = 10 * 60_000L
        const val MAX_REVISIONS = 30

        fun buildFtsQuery(query: String, exact: Boolean): String {
            val cleaned = query.replace("\"", " ").trim()
            if (cleaned.isEmpty()) return ""
            if (exact) return "\"$cleaned\""
            return cleaned.split(Regex("[\\s\\p{Punct}]+"))
                .filter { it.isNotBlank() }
                .joinToString(" ") { "\"$it\"*" }
        }

        fun sha256(file: File): String {
            val d = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r < 0) break
                    d.update(buf, 0, r)
                }
            }
            return d.digest().toHex()
        }
    }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
