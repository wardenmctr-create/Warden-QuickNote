package com.warden.quicknotes.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.warden.quicknotes.AppContainer
import com.warden.quicknotes.data.DraftStore
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.data.SaveResult
import com.warden.quicknotes.data.newId
import com.warden.quicknotes.domain.TextHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface SaveStatus {
    data object Idle : SaveStatus
    data object Pending : SaveStatus
    data object Saving : SaveStatus
    data object Saved : SaveStatus
    data class Failed(val message: String) : SaveStatus
    data class Conflict(val current: NoteEntity?) : SaveStatus
}

val SaveStatus.label: String
    get() = when (this) {
        SaveStatus.Idle -> ""
        SaveStatus.Pending, SaveStatus.Saving -> "Kaydediliyor…"
        SaveStatus.Saved -> "Kaydedildi"
        is SaveStatus.Failed -> "Kaydedilemedi"
        is SaveStatus.Conflict -> "Çakışma"
    }

/**
 * Düzenleyici durumu ve güvenli kayıt. Fast Note ve ana düzenleyici aynı sınıfı ve aynı depoyu
 * kullanır:
 *  - 400 ms gecikmeli otomatik kayıt,
 *  - her değişiklikte kurtarma günlüğüne taslak yazımı,
 *  - not değiştirme / kapatma öncesi [flush],
 *  - revizyon denetimi: başka yerde değişmiş not sessizce ezilmez.
 */
class NoteEditorController(
    private val c: AppContainer,
    private val slot: String,
    private val scope: CoroutineScope,
) {
    var noteId by mutableStateOf(newId())
        private set
    var isNew by mutableStateOf(true)
        private set
    var title by mutableStateOf(TextFieldValue(""))
        private set
    var content by mutableStateOf(TextFieldValue(""))
        private set
    var status by mutableStateOf<SaveStatus>(SaveStatus.Idle)
        private set
    var loaded by mutableStateOf<NoteEntity?>(null)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    var folderId: String? = null
    var contextLabel: String = ""
    private var revision = 0L
    private var dirty = false
    private var saveJob: Job? = null
    private val mutex = Mutex()
    private val history = TextHistory<TextFieldValue>()

    fun onTitleChange(v: TextFieldValue) {
        if (readOnly) return
        val changed = v.text != title.text
        title = v
        if (changed) markDirty()
    }

    fun onContentChange(v: TextFieldValue) {
        if (readOnly) return
        if (v.text != content.text) {
            history.record(content)
            content = v
            updateUndo()
            markDirty()
        } else {
            content = v
        }
    }

    /** Biçimlendirme gibi programatik değişiklikler: ayrı geri alma adımı. */
    fun replaceContent(v: TextFieldValue) {
        if (readOnly) return
        history.record(content, force = true)
        content = v
        updateUndo()
        markDirty()
    }

    val readOnly: Boolean get() = loaded?.readOnly == true

    fun undo() {
        history.undo(content)?.let { content = it; updateUndo(); markDirty() }
    }

    fun redo() {
        history.redo(content)?.let { content = it; updateUndo(); markDirty() }
    }

    private fun updateUndo() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    private fun markDirty() {
        dirty = true
        status = SaveStatus.Pending
        c.drafts.write(slot, DraftStore.Draft(noteId, title.text, content.text, revision, isNew, System.currentTimeMillis()))
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(AUTOSAVE_DELAY_MS)
            save()
        }
    }

    private suspend fun save(): SaveStatus = mutex.withLock {
        if (!dirty) return@withLock status
        val t = title.text
        val body = content.text
        val id = noteId
        status = SaveStatus.Saving
        val result = c.notes.save(id, t, body, revision, isNew, folderId, contextLabel)
        if (id != noteId) return@withLock status // bu arada başka nota geçildi
        val stillSame = t == title.text && body == content.text
        when (result) {
            is SaveResult.Saved -> {
                revision = result.revision
                isNew = false
                if (stillSame) {
                    dirty = false
                    c.drafts.clear(slot, id)
                    status = SaveStatus.Saved
                }
                loaded = c.notes.get(id)
            }
            SaveResult.Skipped -> {
                if (stillSame) {
                    dirty = false
                    c.drafts.clear(slot, id)
                    status = SaveStatus.Idle
                }
            }
            is SaveResult.Conflict -> status = SaveStatus.Conflict(result.current)
            is SaveResult.Failed -> status = SaveStatus.Failed(result.message)
        }
        status
    }

    /**
     * Bekleyen kaydı tamamlar. Kapatma, not değiştirme ve ana uygulamaya geçişten önce çağrılır.
     * İptal edilemez: pencere kapanırken bile kayıt yarım kalmaz.
     */
    suspend fun flush(): SaveStatus = withContext(NonCancellable) {
        saveJob?.cancel()
        if (dirty) save() else status
    }

    val hasUnsavedChanges: Boolean get() = dirty

    suspend fun load(id: String): Boolean {
        val n = c.notes.get(id) ?: return false
        noteId = n.id
        isNew = false
        revision = n.revision
        folderId = n.folderId
        contextLabel = n.contextLabel
        title = TextFieldValue(n.title)
        content = TextFieldValue(n.content, TextRange(n.content.length))
        loaded = n
        dirty = false
        history.clear(); updateUndo()
        status = SaveStatus.Idle
        return true
    }

    fun startNew(folder: String? = null, initialTitle: String = "", initialContent: String = "") {
        noteId = newId()
        isNew = true
        revision = 0
        folderId = folder
        contextLabel = ""
        title = TextFieldValue(initialTitle)
        content = TextFieldValue(initialContent, TextRange(initialContent.length))
        loaded = null
        dirty = false
        history.clear(); updateUndo()
        status = SaveStatus.Idle
        if (initialContent.isNotBlank() || initialTitle.isNotBlank()) markDirty()
    }

    /** Not kaydedildikten sonra dışarıdan değişen meta veriyi (kilit, salt okunur vb.) yeniler. */
    suspend fun refreshMeta() {
        val n = c.notes.get(noteId) ?: return
        loaded = n
        folderId = n.folderId
        if (!dirty && n.revision != revision) {
            revision = n.revision
            title = TextFieldValue(n.title)
            content = TextFieldValue(n.content, TextRange(n.content.length.coerceAtMost(content.selection.end)))
        }
    }

    /**
     * Süreç ölümünden kalan taslağı geri getirir. Geri getirildiyse true döner;
     * içerik kaydedilmemiş olarak işaretlenir ve normal kayıt akışına girer.
     */
    suspend fun recoverDraft(): Boolean {
        val d = c.drafts.read(slot) ?: return false
        val existing = c.notes.get(d.noteId)
        if (existing != null && existing.title == d.title && existing.content == d.content) {
            c.drafts.clear(slot); return false
        }
        if (existing == null && d.title.isBlank() && d.content.isBlank()) {
            c.drafts.clear(slot); return false
        }
        noteId = d.noteId
        isNew = existing == null
        revision = d.baseRevision
        loaded = existing
        folderId = existing?.folderId
        title = TextFieldValue(d.title)
        content = TextFieldValue(d.content, TextRange(d.content.length))
        history.clear(); updateUndo()
        markDirty()
        return true
    }

    /** Çakışma: yerel içerik ayrı bir not olarak kaydedilir ve açılır. */
    suspend fun resolveConflictAsCopy() {
        val s = status as? SaveStatus.Conflict
        val copyId = c.notes.saveConflictCopy(s?.current, title.text, content.text)
        c.drafts.clear(slot)
        dirty = false
        load(copyId)
    }

    /** Çakışma: yerel değişiklikler bırakılır, kayıtlı güncel sürüm yüklenir. */
    suspend fun resolveConflictReload() {
        c.drafts.clear(slot)
        dirty = false
        if (!load(noteId)) startNew()
    }

    companion object {
        const val AUTOSAVE_DELAY_MS = 400L
    }
}
