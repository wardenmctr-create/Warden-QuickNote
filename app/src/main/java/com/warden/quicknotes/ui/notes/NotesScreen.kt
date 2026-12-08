package com.warden.quicknotes.ui.notes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewHeadline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.FolderEntity
import com.warden.quicknotes.data.SortMode
import com.warden.quicknotes.data.ViewMode
import com.warden.quicknotes.fastnote.FastNoteLauncher
import com.warden.quicknotes.ui.common.ColorPickerRow
import com.warden.quicknotes.ui.common.ConfirmDialog
import com.warden.quicknotes.ui.common.EmptyState
import com.warden.quicknotes.ui.common.TextInputDialog
import com.warden.quicknotes.ui.security.rememberAuthRequester
import com.warden.quicknotes.ui.theme.LocalUiPrefs
import com.warden.quicknotes.ui.theme.NoteColors
import com.warden.quicknotes.ui.theme.noteColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    vm: NotesViewModel,
    settings: AppSettings,
    focusSearch: Boolean,
    onOpenNote: (String) -> Unit,
    onNewNote: (folderId: String?) -> Unit,
    onTemplates: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(focusSearch) }
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val selecting = vm.selection.isNotEmpty()
    val auth = rememberAuthRequester()

    fun open(id: String) {
        val all = ui.pinned + ui.others
        val n = all.firstOrNull { it.note.id == id }?.note
        if (n != null && n.locked && !context.container.lock.isNoteUnlocked(n.id)) {
            auth.request("Kilitli notu aç") { context.container.lock.unlockNote(n.id); onOpenNote(n.id) }
        } else onOpenNote(id)
    }

    Scaffold(
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = { Text("${vm.selection.size} seçili") },
                    navigationIcon = { IconButton(onClick = vm::clearSelection) { Icon(Icons.Default.Close, "Seçimi kapat") } },
                    actions = {
                        IconButton(onClick = { vm.pinSelected(true) }) { Icon(Icons.Default.PushPin, "Sabitle") }
                        IconButton(onClick = { dialog = "tag" }) { Icon(Icons.AutoMirrored.Filled.Label, "Etiketle") }
                        IconButton(onClick = { dialog = "move" }) { Icon(Icons.AutoMirrored.Filled.DriveFileMove, "Taşı") }
                        IconButton(onClick = { dialog = "delete" }) { Icon(Icons.Default.Delete, "Çöp kutusuna taşı") }
                        Box {
                            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Default.MoreVert, "Diğer işlemler") }
                            DropdownMenu(moreMenu, { moreMenu = false }) {
                                DropdownMenuItem({ Text("Sabitlemeyi kaldır") }, { moreMenu = false; vm.pinSelected(false) }, leadingIcon = { Icon(Icons.Default.PushPin, null) })
                                DropdownMenuItem({ Text("Favorilere ekle") }, { moreMenu = false; vm.favoriteSelected(true) }, leadingIcon = { Icon(Icons.Default.Star, null) })
                                DropdownMenuItem({ Text("Favorilerden çıkar") }, { moreMenu = false; vm.favoriteSelected(false) })
                                DropdownMenuItem({ Text("Renk") }, { moreMenu = false; dialog = "color" }, leadingIcon = { Icon(Icons.Default.Palette, null) })
                                DropdownMenuItem({ Text("Arşivle") }, { moreMenu = false; vm.archiveSelected() }, leadingIcon = { Icon(Icons.Default.Archive, null) })
                                DropdownMenuItem({ Text("Çoğalt") }, { moreMenu = false; vm.duplicateSelected() }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) })
                                if (vm.selection.size >= 2) DropdownMenuItem({ Text("Birleştir") }, { moreMenu = false; dialog = "merge" }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.CallMerge, null) })
                                if (settings.sort == SortMode.CUSTOM) DropdownMenuItem({ Text("Başa taşı") }, { moreMenu = false; vm.moveToTopSelected() })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text("Notlarım")
                            if (filter != NoteFilter.All) Text(filter.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    },
                    actions = {
                        IconButton(onClick = { searching = !searching; if (!searching) vm.search.value = com.warden.quicknotes.ui.notes.SearchState() }) {
                            Icon(if (searching) Icons.Default.Close else Icons.Default.Search, if (searching) "Aramayı kapat" else "Ara")
                        }
                        IconButton(onClick = {
                            val next = ViewMode.entries[(settings.viewMode.ordinal + 1) % ViewMode.entries.size]
                            scope.launch { context.container.settings.update { it.copy(viewMode = next) } }
                        }) {
                            Icon(
                                when (settings.viewMode) {
                                    ViewMode.CARD -> Icons.Default.ViewAgenda
                                    ViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                                    ViewMode.GRID -> Icons.Default.GridView
                                    ViewMode.COMPACT -> Icons.Default.ViewHeadline
                                },
                                "Görünüm: ${settings.viewMode.label}",
                            )
                        }
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sırala") }
                            DropdownMenu(sortMenu, { sortMenu = false }) {
                                SortMode.entries.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text((if (m == settings.sort) "✓ " else "") + m.label) },
                                        onClick = { sortMenu = false; scope.launch { context.container.settings.update { it.copy(sort = m) } } },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!selecting) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallFloatingActionButton(onClick = onTemplates) { Icon(Icons.Default.BookmarkAdd, "Şablondan oluştur") }
                SmallFloatingActionButton(onClick = { FastNoteLauncher.launch(context) }) { Icon(Icons.Default.FlashOn, "Fast Note") }
                ExtendedFloatingActionButton(
                    onClick = { onNewNote((filter as? NoteFilter.Folder)?.id) },
                    icon = { Icon(Icons.Default.Edit, null) },
                    text = { Text("Yeni not") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (searching) SearchBar(vm, settings, search)
            FilterChips(vm, filter, tags)
            val all = ui.pinned.size + ui.others.size
            if (!ui.loading && all == 0) {
                EmptyState(
                    if (search.query.isNotBlank()) "Sonuç yok" else "Henüz not yok",
                    if (search.query.isNotBlank()) "\"${search.query}\" için eşleşen not bulunamadı. Filtreleri değiştirmeyi deneyin."
                    else "Yeni not düğmesiyle veya hızlı ayarlardaki Fast Note kutucuğuyla ilk notunu yaz.",
                )
            }
            val cells = when (settings.viewMode) {
                ViewMode.GRID -> StaggeredGridCells.Adaptive(160.dp)
                ViewMode.CARD -> StaggeredGridCells.Adaptive(320.dp)
                else -> StaggeredGridCells.Adaptive(520.dp)
            }
            LazyVerticalStaggeredGrid(
                columns = cells,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 180.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                fun section(title: String, list: List<NoteListItem>) {
                    if (list.isEmpty()) return
                    item(key = "h_$title", span = StaggeredGridItemSpan.FullLine) {
                        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                    }
                    items(list, key = { it.note.id }) { item ->
                        NoteItem(
                            item = item,
                            viewMode = settings.viewMode,
                            selected = item.note.id in vm.selection,
                            query = search.query.takeIf { it.isNotBlank() },
                            onClick = { if (selecting) vm.toggleSelect(item.note.id) else { if (search.query.isNotBlank()) vm.commitSearchHistory(); open(item.note.id) } },
                            onLongClick = { vm.toggleSelect(item.note.id) },
                        )
                    }
                }
                section("Sabitlenenler", ui.pinned)
                section(if (ui.pinned.isEmpty()) "" else "Diğer notlar", ui.others)
            }
        }
    }

    when (dialog) {
        "tag" -> TextInputDialog("Etiket ekle", label = "Etiket adı", onDismiss = { dialog = null }) { vm.tagSelected(it); dialog = null }
        "move" -> FolderPickerDialog(folders, onDismiss = { dialog = null }) { vm.moveSelected(it); dialog = null }
        "delete" -> ConfirmDialog("Çöp kutusuna taşı", "${vm.selection.size} not çöp kutusuna taşınacak. Çöp kutusundan geri alınabilir.", "Taşı", onDismiss = { dialog = null }) { vm.trashSelected(); dialog = null }
        "merge" -> ConfirmDialog("Notları birleştir", "${vm.selection.size} not oluşturulma sırasıyla tek notta birleştirilecek. Özgün notlar çöp kutusuna taşınır.", "Birleştir", onDismiss = { dialog = null }) {
            vm.mergeSelected { id -> if (id != null) onOpenNote(id) }
            dialog = null
        }
        "color" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Renk kategorisi") },
            text = {
                val dark = LocalUiPrefs.current.dark
                ColorPickerRow(NoteColors.indices.map { noteColor(it, dark) }, -1, { vm.colorSelected(it); dialog = null }, NoteColors.map { it.name })
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Kapat") } },
        )
    }
}

@Composable
private fun SearchBar(vm: NotesViewModel, settings: AppSettings, search: SearchState) {
    var saveDialog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        OutlinedTextField(
            value = search.query,
            onValueChange = { vm.search.value = search.copy(query = it) },
            placeholder = { Text("Tüm notlarda ara") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (search.query.isNotEmpty()) Row {
                    IconButton(onClick = { saveDialog = true }) { Icon(Icons.Default.BookmarkAdd, "Aramayı kaydet") }
                    IconButton(onClick = { vm.search.value = search.copy(query = "") }) { Icon(Icons.Default.Clear, "Temizle") }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.commitSearchHistory() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(search.exact, { vm.search.value = search.copy(exact = !search.exact) }, { Text("Tam ifade") })
            FilterChip(search.caseSensitive, { vm.search.value = search.copy(caseSensitive = !search.caseSensitive) }, { Text("Büyük/küçük harf") })
            val weekAgo = System.currentTimeMillis() - 7 * 24 * 3600_000L
            FilterChip(search.fromMillis != null, { vm.search.value = search.copy(fromMillis = if (search.fromMillis == null) weekAgo else null) }, { Text("Son 7 gün") })
            FilterChip(search.onlyWithAttachments, { vm.search.value = search.copy(onlyWithAttachments = !search.onlyWithAttachments) }, { Text("Ekli dosyası olan") })
        }
        if (search.query.isEmpty() && settings.searchHistory.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, contentDescription = "Arama geçmişi")
                settings.searchHistory.take(8).forEach { h ->
                    FilterChip(false, { vm.search.value = search.copy(query = h) }, { Text(h) })
                }
            }
        }
    }
    if (saveDialog) TextInputDialog("Aramayı kaydet", initial = search.query, label = "Ad", onDismiss = { saveDialog = false }) {
        vm.saveSearch(it); saveDialog = false
    }
}

@Composable
private fun FilterChips(vm: NotesViewModel, filter: NoteFilter, tags: List<com.warden.quicknotes.data.TagEntity>) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(filter == NoteFilter.All, { vm.filter.value = NoteFilter.All }, { Text("Tümü") })
        FilterChip(filter == NoteFilter.Favorites, { vm.filter.value = NoteFilter.Favorites }, { Text("Favoriler") })
        if (filter is NoteFilter.Folder || filter is NoteFilter.Smart) FilterChip(true, { vm.filter.value = NoteFilter.All }, { Text(filter.label) })
        tags.filter { it.parentId == null }.take(12).forEach { t ->
            val sel = filter is NoteFilter.Tag && filter.id == t.id
            FilterChip(sel, { vm.filter.value = if (sel) NoteFilter.All else NoteFilter.Tag(t.id, "#" + t.name) }, { Text("#" + t.name) })
        }
    }
}

@Composable
fun FolderPickerDialog(folders: List<FolderEntity>, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Klasöre taşı") },
        text = {
            LazyColumn {
                item { TextButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth()) { Text("Klasör yok", modifier = Modifier.fillMaxWidth()) } }
                items(folderTree(folders)) { (f, depth) ->
                    TextButton(onClick = { onPick(f.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text("  ".repeat(depth) + (if (f.notebook) "📓 " else "📁 ") + f.name, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Klasörleri ağaç sırasına dizer (alt klasörler girintili). */
fun folderTree(folders: List<FolderEntity>): List<Pair<FolderEntity, Int>> {
    val out = mutableListOf<Pair<FolderEntity, Int>>()
    val ids = folders.map { it.id }.toSet()
    fun walk(parent: String?, depth: Int) {
        folders.filter { it.parentId == parent || (depth == 0 && parent == null && it.parentId != null && it.parentId !in ids) }
            .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
            .forEach { f ->
                if (out.any { it.first.id == f.id }) return@forEach
                out += f to depth
                if (depth < 8) walk(f.id, depth + 1)
            }
    }
    walk(null, 0)
    return out
}
