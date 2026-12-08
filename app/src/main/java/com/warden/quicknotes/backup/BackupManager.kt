package com.warden.quicknotes.backup

import android.content.Context
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.warden.quicknotes.WardenApp
import com.warden.quicknotes.data.AppDatabase
import com.warden.quicknotes.data.NoteRepository
import com.warden.quicknotes.domain.Markdown
import com.warden.quicknotes.security.Crypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Tam yedek: ZIP içinde manifest.json (sağlama toplamları), data.json ve ekler.
 * İsteğe bağlı olarak tüm ZIP parola ile AES-GCM şifrelenir.
 */
class BackupManager(private val context: Context, private val db: AppDatabase, private val notes: NoteRepository) {

    data class RestoreReport(val notes: Int, val attachments: Int, val skippedNewer: Int, val corruptAttachments: Int)

    suspend fun collect(): BackupData = withContext(Dispatchers.IO) {
        BackupData(
            notes = db.notes().all(), folders = db.folders().all(), tags = db.tags().all(),
            noteTags = db.tags().allCrossRefs(), attachments = db.attachments().all(),
            revisions = db.revisions().all(), tasks = db.tasks().all(), habits = db.habits().allHabits(),
            habitChecks = db.habits().allChecks(), savedSearches = db.savedSearches().all(),
        )
    }

    suspend fun writeBackup(out: OutputStream, password: CharArray?) = withContext(Dispatchers.IO) {
        val data = collect()
        val zipBytes = ByteArrayOutputStream()
        ZipOutputStream(zipBytes).use { zip ->
            val json = BackupCodec.encode(data).toByteArray(Charsets.UTF_8)
            val attList = JSONArray()
            for (a in data.attachments) {
                val f = File(notes.attachmentDir, a.storageKey)
                if (!f.exists()) continue
                zip.putNextEntry(ZipEntry("attachments/${a.storageKey}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                attList.put(JSONObject().put("key", a.storageKey).put("sha256", a.checksum))
            }
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(json)
            zip.closeEntry()
            val manifest = JSONObject()
                .put("format", BackupCodec.FORMAT)
                .put("schema", BackupCodec.SCHEMA)
                .put("createdAt", System.currentTimeMillis())
                .put("dataSha256", Crypto.sha256Hex(json))
                .put("noteCount", data.notes.size)
                .put("attachments", attList)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val bytes = zipBytes.toByteArray()
        out.write(if (password != null && password.isNotEmpty()) Crypto.encrypt(bytes, password) else bytes)
        out.flush()
    }

    fun isEncrypted(head: ByteArray) = Crypto.isEncrypted(head)

    /**
     * Yedeği okur, bütünlüğünü doğrular ve birleştirir: cihazdaki daha yeni not korunur,
     * eksik veya daha eski olanlar yedekten alınır.
     */
    suspend fun restore(input: InputStream, password: CharArray?): RestoreReport = withContext(Dispatchers.IO) {
        var bytes = input.readBytes()
        if (Crypto.isEncrypted(bytes)) {
            require(password != null && password.isNotEmpty()) { "Bu yedek şifreli. Parola girin." }
            bytes = Crypto.decrypt(bytes, password)
        }
        var json: ByteArray? = null
        var manifest: JSONObject? = null
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val content = zip.readBytes()
                when {
                    e.name == "data.json" -> json = content
                    e.name == "manifest.json" -> manifest = JSONObject(String(content, Charsets.UTF_8))
                    e.name.startsWith("attachments/") && !e.name.contains("..") -> files[e.name.removePrefix("attachments/")] = content
                }
            }
        }
        val dataBytes = json ?: throw IllegalArgumentException("Yedekte data.json bulunamadı")
        val m = manifest ?: throw IllegalArgumentException("Yedekte manifest.json bulunamadı")
        if (m.optString("dataSha256") != Crypto.sha256Hex(dataBytes)) throw IllegalArgumentException("Yedek bütünlük kontrolünden geçemedi (veri değişmiş veya bozuk)")
        val data = BackupCodec.decode(String(dataBytes, Charsets.UTF_8))

        var corrupt = 0
        val goodAttachments = data.attachments.filter { a ->
            val b = files[a.storageKey]
            val ok = b != null && (a.checksum.isBlank() || Crypto.sha256Hex(b) == a.checksum)
            if (!ok) corrupt++
            ok
        }
        for (a in goodAttachments) {
            val target = File(notes.attachmentDir, a.storageKey)
            if (!target.exists()) target.writeBytes(files.getValue(a.storageKey))
        }

        var skipped = 0
        db.withTransaction {
            val existing = db.notes().all().associateBy { it.id }
            val toWrite = data.notes.filter { n ->
                val cur = existing[n.id]
                val keep = cur == null || cur.updatedAt <= n.updatedAt
                if (!keep) skipped++
                keep
            }.map { it.copy(plainText = Markdown.toPlainText(it.content)) }
            db.notes().upsertAll(toWrite)
            db.folders().upsertAll(data.folders)
            val existingTagNames = db.tags().all().associateBy { it.name.lowercase() }
            val tagIdMap = mutableMapOf<String, String>()
            val newTags = data.tags.mapNotNull { t ->
                val same = existingTagNames[t.name.lowercase()]
                if (same != null && same.id != t.id) { tagIdMap[t.id] = same.id; null } else t
            }
            db.tags().upsertAll(newTags)
            db.tags().addToNote(data.noteTags.map { it.copy(tagId = tagIdMap[it.tagId] ?: it.tagId) })
            db.attachments().upsertAll(goodAttachments)
            val existingRevKeys = db.revisions().all().map { it.noteId to it.createdAt }.toSet()
            db.revisions().insertAll(data.revisions.filter { (it.noteId to it.createdAt) !in existingRevKeys })
            db.tasks().upsertAll(data.tasks)
            db.habits().upsertHabits(data.habits)
            db.habits().insertChecks(data.habitChecks)
            db.savedSearches().upsertAll(data.savedSearches)
        }
        RestoreReport(data.notes.size - skipped, goodAttachments.size, skipped, corrupt)
    }

    // --- Otomatik yerel yedek (uygulama klasöründe, son 5 kopya) ---
    val autoBackupDir: File get() = File(context.filesDir, "backups").apply { mkdirs() }

    suspend fun writeAutoBackup() {
        val file = File(autoBackupDir, "auto-${System.currentTimeMillis()}.wqn.zip")
        val tmp = File(autoBackupDir, file.name + ".tmp")
        tmp.outputStream().use { writeBackup(it, null) }
        // Aşamalı yazma: yarım kalan yedek, geçerli yedeğin yerini almaz.
        tmp.renameTo(file)
        autoBackupDir.listFiles { f -> f.name.startsWith("auto-") && f.name.endsWith(".wqn.zip") }
            ?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
    }

    fun listAutoBackups(): List<File> =
        autoBackupDir.listFiles { f -> f.name.endsWith(".wqn.zip") }?.sortedByDescending { it.name } ?: emptyList()

    companion object {
        private const val WORK = "auto-backup"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK)
                return
            }
            val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).setRequiresBatteryNotLow(true).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as WardenApp).container
        return try {
            c.backup.writeAutoBackup()
            c.notes.purgeTrash(c.settings.current().trashDays)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
