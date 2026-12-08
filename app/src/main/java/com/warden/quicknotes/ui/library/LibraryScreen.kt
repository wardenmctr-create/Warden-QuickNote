package com.warden.quicknotes.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warden.quicknotes.container
import com.warden.quicknotes.data.FolderEntity
import com.warden.quicknotes.data.TagEntity
import com.warden.quicknotes.data.WorkMode
import com.warden.quicknotes.ui.common.ColorPickerRow
import com.warden.quicknotes.ui.common.ConfirmDialog
import com.warden.quicknotes.ui.common.TextInputDialog
import com.warden.quicknotes.ui.notes.NoteFilter
import com.warden.quicknotes.ui.notes.NotesViewModel
import com.warden.quicknotes.ui.notes.SmartFolder
import com.warden.quicknotes.ui.notes.folderTree
import com.warden.quicknotes.ui.theme.LocalUiPrefs
import com.warden.quicknotes.ui.theme.NoteColors
import com.warden.quicknotes.ui.theme.noteColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    notesVm: NotesViewModel,
    workMode: WorkMode,
    onShowNotes: () -> Unit,
    onArchive: () -> Unit,
    onTrash: () -> Unit,
    onTemplates: () -> Unit,
    onGraph: () -> Unit,
) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val folders by notesVm.folders.collectAsStateWithLifecycle()
    val tags by notesVm.tags.collectAsStateWithLifecycle()
    val saved by notesVm.savedSearches.collectAsStateWithLifecycle()
    val notes by remember { c.notes.observeActive() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val countByFolder = remember(notes) { notes.groupingBy { it.folderId }.eachCount() }
    var dialog by remember { mutableStateOf<String?>(null) }
    var targetFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var targetTag by remember { mutableStateOf<TagEntity?>(null) }
    val dark = LocalUiPrefs.current.dark

    fun show(f: NoteFilter) {
        notesVm.filter.value = f
        onShowNotes()
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Klasörler") }) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                ListItem(headlineContent = { Text("Tüm notlar") }, supportingContent = { Text("${notes.size} not") }, leadingContent = { Icon(Icons.Default.Description, null) }, modifier = Modifier.clickable { show(NoteFilter.All) })
                ListItem(headlineContent = { Text("Favoriler") }, leadingContent = { Icon(Icons.Default.Star, null) }, modifier = Modifier.clickable { show(NoteFilter.Favorites) })
                ListItem(headlineContent = { Text("Arşiv") }, leadingContent = { Icon(Icons.Default.Archive, null) }, modifier = Modifier.clickable(onClick = onArchive))
                ListItem(headlineContent = { Text("Çöp kutusu") }, leadingContent = { Icon(Icons.Default.Delete, null) }, modifier = Modifier.clickable(onClick = onTrash))
                if (workMode != WorkMode.SIMPLE) ListItem(headlineContent = { Text("Şablonlar") }, leadingContent = { Icon(Icons.Default.BookmarkAdded, null) }, modifier = Modifier.clickable(onClick = onTemplates))
                if (workMode == WorkMode.PRO) ListItem(headlineContent = { Text("Bilgi grafiği") }, supportingContent = { Text("Notlar arası bağlantılar") }, leadingContent = { Icon(Icons.Default.Hub, null) }, modifier = Modifier.clickable(onClick = onGraph))
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Klasörler ve defterler", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { targetFolder = null; dialog = "newFolder" }) { Icon(Icons.Default.CreateNewFolder, "Yeni klasör") }
                }
                if (folders.isEmpty()) Text("Henüz klasör yok.", modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(folderTree(folders), key = { it.first.id }) { (f, depth) ->
                var menu by remember { mutableStateOf(false) }
                val color = noteColor(f.color, dark)
                ListItem(
                    headlineContent = { Text(f.name) },
                    supportingContent = { Text("${countByFolder[f.id] ?: 0} not" + if (f.notebook) " · defter" else "") },
                    leadingContent = {
                        Box(
                            Modifier.size(36.dp).background(if (color == Color.Unspecified) MaterialTheme.colorScheme.primaryContainer else color, RoundedCornerShape(if (f.notebook) 4.dp else 10.dp)),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) { Icon(if (f.notebook) Icons.Default.Book else Icons.Default.Folder, null, modifier = Modifier.size(20.dp)) }
                    },
                    trailingContent = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Klasör işlemleri") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("Alt klasör ekle") }, { menu = false; targetFolder = f; dialog = "newFolder" })
                                DropdownMenuItem({ Text("Yeniden adlandır") }, { menu = false; targetFolder = f; dialog = "rename" })
                                DropdownMenuItem({ Text("Renk / kapak") }, { menu = false; targetFolder = f; dialog = "folderColor" })
                                DropdownMenuItem({ Text(if (f.notebook) "Klasöre dönüştür" else "Deftere dönüştür") }, { menu = false; scope.launch { c.db.folders().upsert(f.copy(notebook = !f.notebook)) } })
                                DropdownMenuItem({ Text("Sil") }, { menu = false; targetFolder = f; dialog = "deleteFolder" })
                            }
                        }
                    },
                    modifier = Modifier.padding(start = (depth * 20).dp).clickable { show(NoteFilter.Folder(f.id, f.name)) },
                )
            }
            item {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Etiketler", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { targetTag = null; dialog = "newTag" }) { Text("+ Etiket") }
                }
            }
            val tagTree = buildList {
                fun walk(parent: String?, depth: Int) {
                    tags.filter { it.parentId == parent }.forEach { t -> add(t to depth); if (depth < 6) walk(t.id, depth + 1) }
                }
                walk(null, 0)
                tags.filter { t -> none { it.first.id == t.id } }.forEach { add(it to 0) }
            }
            items(tagTree, key = { "t_" + it.first.id }) { (t, depth) ->
                var menu by remember { mutableStateOf(false) }
                ListItem(
                    headlineContent = { Text("#" + t.name) },
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Label, null) },
                    trailingContent = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Etiket işlemleri") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("Alt etiket ekle") }, { menu = false; targetTag = t; dialog = "newTag" })
                                DropdownMenuItem({ Text("Yeniden adlandır") }, { menu = false; targetTag = t; dialog = "renameTag" })
                                DropdownMenuItem({ Text("Sil") }, { menu = false; targetTag = t; dialog = "deleteTag" })
                            }
                        }
                    },
                    modifier = Modifier.padding(start = (depth * 20).dp).clickable { show(NoteFilter.Tag(t.id, "#" + t.name)) },
                )
            }
            item {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                Text("Akıllı klasörler", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp))
            }
            items(SmartFolder.entries) { s ->
                ListItem(headlineContent = { Text(s.label) }, leadingContent = { Icon(Icons.Default.AutoAwesome, null) }, modifier = Modifier.clickable { show(NoteFilter.Smart(s)) })
            }
            if (saved.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                    Text("Kayıtlı aramalar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp))
                }
                items(saved, key = { "s_" + it.id }) { s ->
                    ListItem(
                        headlineContent = { Text(s.name) },
                        supportingContent = { Text("\"${s.query}\"") },
                        trailingContent = { IconButton(onClick = { scope.launch { c.db.savedSearches().delete(s.id) } }) { Icon(Icons.Default.Delete, "Kayıtlı aramayı sil") } },
                        modifier = Modifier.clickable { notesVm.applySavedSearch(s); onShowNotes() },
                    )
                }
            }
        }
    }

    when (dialog) {
        "newFolder" -> TextInputDialog(if (targetFolder != null) "${targetFolder!!.name} içinde yeni klasör" else "Yeni klasör", label = "Ad", onDismiss = { dialog = null }) { name ->
            scope.launch { c.db.folders().upsert(FolderEntity(name = name.trim(), parentId = targetFolder?.id)) }
            dialog = null
        }
        "rename" -> targetFolder?.let { f ->
            TextInputDialog("Yeniden adlandır", initial = f.name, onDismiss = { dialog = null }) { scope.launch { c.db.folders().upsert(f.copy(name = it.trim())) }; dialog = null }
        }
        "folderColor" -> targetFolder?.let { f ->
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Klasör rengi / defter kapağı") },
                text = { ColorPickerRow(NoteColors.indices.map { noteColor(it, dark) }, f.color, { i -> scope.launch { c.db.folders().upsert(f.copy(color = i)) }; dialog = null }, NoteColors.map { it.name }) },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Kapat") } },
            )
        }
        "deleteFolder" -> targetFolder?.let { f ->
            ConfirmDialog("Klasörü sil", "\"${f.name}\" silinecek. İçindeki notlar silinmez, klasörsüz notlara taşınır; alt klasörler üst klasöre bağlanır.", "Sil", destructive = true, onDismiss = { dialog = null }) {
                scope.launch {
                    val ids = notes.filter { it.folderId == f.id }.map { it.id }
                    c.notes.moveToFolder(ids, f.parentId)
                    c.db.folders().reparent(f.id, f.parentId)
                    c.db.folders().delete(f)
                }
                dialog = null
            }
        }
        "newTag" -> TextInputDialog(if (targetTag != null) "#${targetTag!!.name} altında etiket" else "Yeni etiket", label = "Ad", onDismiss = { dialog = null }) { name ->
            scope.launch {
                val clean = name.trim().removePrefix("#")
                if (c.db.tags().findByName(clean) == null) c.db.tags().upsert(TagEntity(name = clean, parentId = targetTag?.id))
            }
            dialog = null
        }
        "renameTag" -> targetTag?.let { t ->
            TextInputDialog("Etiketi yeniden adlandır", initial = t.name, onDismiss = { dialog = null }) { scope.launch { c.db.tags().upsert(t.copy(name = it.trim().removePrefix("#"))) }; dialog = null }
        }
        "deleteTag" -> targetTag?.let { t ->
            ConfirmDialog("Etiketi sil", "#${t.name} tüm notlardan kaldırılacak. Notlar silinmez.", "Sil", destructive = true, onDismiss = { dialog = null }) {
                scope.launch {
                    c.db.tags().removeTagEverywhere(t.id)
                    tags.filter { it.parentId == t.id }.forEach { c.db.tags().upsert(it.copy(parentId = t.parentId)) }
                    c.db.tags().delete(t)
                }
                dialog = null
            }
        }
    }
}
