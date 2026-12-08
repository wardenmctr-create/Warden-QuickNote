package com.warden.quicknotes.ui.notes

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.FolderEntity
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.data.NoteRepository
import com.warden.quicknotes.data.SavedSearchEntity
import com.warden.quicknotes.data.SortMode
import com.warden.quicknotes.data.TagEntity
import com.warden.quicknotes.domain.Markdown
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SmartFolder(val label: String) {
    RECENT_DAY("Son 24 saat"),
    RECENT_WEEK("Son 7 gün"),
    WITH_TASKS("Yapılacak içerenler"),
    WITH_ATTACHMENTS("Ek dosyası olanlar"),
    UNTAGGED("Etiketsiz"),
    LOCKED("Kilitli notlar"),
}

sealed interface NoteFilter {
    val label: String
    data object All : NoteFilter { override val label = "Tüm notlar" }
    data object Favorites : NoteFilter { override val label = "Favoriler" }
    data class Folder(val id: String, override val label: String) : NoteFilter
    data class Tag(val id: String, override val label: String) : NoteFilter
    data class Smart(val type: SmartFolder) : NoteFilter { override val label = type.label }
}

data class SearchState(
    val query: String = "",
    val exact: Boolean = false,
    val caseSensitive: Boolean = false,
    val fromMillis: Long? = null,
    val onlyWithAttachments: Boolean = false,
)

data class NoteListItem(
    val note: NoteEntity,
    val tags: List<TagEntity>,
    val attachments: Int,
    val openTasks: Int,
    val checkDone: Int,
    val checkTotal: Int,
)

data class NotesUi(
    val pinned: List<NoteListItem> = emptyList(),
    val others: List<NoteListItem> = emptyList(),
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NotesViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    val filter = MutableStateFlow<NoteFilter>(NoteFilter.All)
    val search = MutableStateFlow(SearchState())
    var selection by mutableStateOf(setOf<String>())

    val folders: StateFlow<List<FolderEntity>> = c.db.folders().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val tags: StateFlow<List<TagEntity>> = c.db.tags().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val savedSearches: StateFlow<List<SavedSearchEntity>> = c.db.savedSearches().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val enriched = combine(
        c.notes.observeActive(),
        c.notes.observeCrossRefs(),
        c.db.tags().observeAll(),
        c.notes.observeAttachmentCounts(),
        c.tasks.observeOpenCounts(),
    ) { notes, refs, tags, attCounts, taskCounts ->
        val tagById = tags.associateBy { it.id }
        val tagsByNote = refs.groupBy({ it.noteId }, { tagById[it.tagId] }).mapValues { e -> e.value.filterNotNull().sortedBy { it.name.lowercase() } }
        val att = attCounts.associate { it.noteId to it.count }
        val tc = taskCounts.associate { it.noteId to it.count }
        notes.map { n ->
            val cs = Markdown.checkStats(n.content)
            NoteListItem(n, tagsByNote[n.id].orEmpty(), att[n.id] ?: 0, tc[n.id] ?: 0, cs.done, cs.total)
        }
    }

    private val searchHits = search.debounce(150).flatMapLatest { s ->
        if (s.query.isBlank()) flowOf<Set<String>?>(null)
        else kotlinx.coroutines.flow.flow {
            emit(c.notes.search(NoteRepository.SearchOptions(s.query, s.exact, s.caseSensitive)).map { it.id }.toSet())
        }
    }

    val ui: StateFlow<NotesUi> = combine(enriched, filter, search, searchHits, settings) { items, f, s, hits, st ->
        var list = items
        list = when (f) {
            NoteFilter.All -> list
            NoteFilter.Favorites -> list.filter { it.note.favorite }
            is NoteFilter.Folder -> {
                val ids = descendantFolderIds(f.id)
                list.filter { it.note.folderId in ids }
            }
            is NoteFilter.Tag -> {
                val ids = descendantTagIds(f.id)
                list.filter { item -> item.tags.any { it.id in ids } }
            }
            is NoteFilter.Smart -> {
                val now = System.currentTimeMillis()
                when (f.type) {
                    SmartFolder.RECENT_DAY -> list.filter { now - it.note.updatedAt < 24 * 3600_000L }
                    SmartFolder.RECENT_WEEK -> list.filter { now - it.note.updatedAt < 7 * 24 * 3600_000L }
                    SmartFolder.WITH_TASKS -> list.filter { it.openTasks > 0 || it.checkTotal > it.checkDone }
                    SmartFolder.WITH_ATTACHMENTS -> list.filter { it.attachments > 0 }
                    SmartFolder.UNTAGGED -> list.filter { it.tags.isEmpty() }
                    SmartFolder.LOCKED -> list.filter { it.note.locked }
                }
            }
        }
        if (hits != null) list = list.filter { it.note.id in hits && !it.note.locked }
        s.fromMillis?.let { from -> list = list.filter { it.note.updatedAt >= from } }
        if (s.onlyWithAttachments) list = list.filter { it.attachments > 0 }
        val sorted = when (st.sort) {
            SortMode.UPDATED -> list.sortedByDescending { it.note.updatedAt }
            SortMode.CREATED -> list.sortedByDescending { it.note.createdAt }
            SortMode.TITLE -> list.sortedBy { it.note.title.ifBlank { it.note.plainText }.lowercase() }
            SortMode.CUSTOM -> list.sortedWith(compareBy<NoteListItem> { it.note.sortOrder }.thenByDescending { it.note.updatedAt })
        }
        NotesUi(sorted.filter { it.note.pinned }, sorted.filter { !it.note.pinned }, loading = false)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NotesUi())

    private fun descendantFolderIds(root: String): Set<String> {
        val all = folders.value
        val out = mutableSetOf(root)
        var frontier = listOf(root)
        while (frontier.isNotEmpty()) {
            frontier = all.filter { it.parentId in frontier && it.id !in out }.map { it.id }
            out += frontier
        }
        return out
    }

    private fun descendantTagIds(root: String): Set<String> {
        val all = tags.value
        val out = mutableSetOf(root)
        var frontier = listOf(root)
        while (frontier.isNotEmpty()) {
            frontier = all.filter { it.parentId in frontier && it.id !in out }.map { it.id }
            out += frontier
        }
        return out
    }

    fun toggleSelect(id: String) {
        selection = if (id in selection) selection - id else selection + id
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun commitSearchHistory() {
        val q = search.value.query
        viewModelScope.launch { c.settings.addSearchHistory(q) }
    }

    fun saveSearch(name: String) {
        val s = search.value
        val f = filter.value
        viewModelScope.launch {
            c.db.savedSearches().upsert(
                SavedSearchEntity(name = name, query = s.query, tagId = (f as? NoteFilter.Tag)?.id, folderId = (f as? NoteFilter.Folder)?.id)
            )
        }
    }

    fun applySavedSearch(s: SavedSearchEntity) {
        filter.value = when {
            s.tagId != null -> NoteFilter.Tag(s.tagId, tags.value.firstOrNull { it.id == s.tagId }?.name ?: "Etiket")
            s.folderId != null -> NoteFilter.Folder(s.folderId, folders.value.firstOrNull { it.id == s.folderId }?.name ?: "Klasör")
            else -> NoteFilter.All
        }
        search.value = SearchState(query = s.query)
    }

    // --- Toplu işlemler ---
    private fun withSelection(block: suspend (List<String>) -> Unit) {
        val ids = selection.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch { block(ids) }
        clearSelection()
    }

    fun pinSelected(v: Boolean) = withSelection { c.notes.setPinned(it, v) }
    fun favoriteSelected(v: Boolean) = withSelection { c.notes.setFavorite(it, v) }
    fun archiveSelected() = withSelection { c.notes.setArchived(it, true) }
    fun trashSelected() = withSelection { c.notes.moveToTrash(it) }
    fun moveSelected(folderId: String?) = withSelection { c.notes.moveToFolder(it, folderId) }
    fun colorSelected(color: Int) = withSelection { c.notes.setColor(it, color) }
    fun tagSelected(name: String) = withSelection { c.notes.addTagByName(it, name) }
    fun mergeSelected(onDone: (String?) -> Unit) = withSelection { onDone(c.notes.merge(it)) }
    fun duplicateSelected() = withSelection { ids -> ids.forEach { c.notes.duplicate(it) } }
    fun moveToTopSelected() = withSelection { ids ->
        val min = (ui.value.pinned + ui.value.others).minOfOrNull { it.note.sortOrder } ?: 0
        ids.forEachIndexed { i, id -> c.notes.setSortOrder(id, min - ids.size + i) }
    }
}
