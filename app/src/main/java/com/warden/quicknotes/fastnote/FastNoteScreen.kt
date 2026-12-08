package com.warden.quicknotes.fastnote

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.domain.FastNoteGeometry
import com.warden.quicknotes.ui.common.clickableNoRipple
import com.warden.quicknotes.ui.editor.Formatting
import com.warden.quicknotes.ui.editor.SaveStatus
import com.warden.quicknotes.ui.editor.label
import com.warden.quicknotes.ui.security.rememberAuthRequester
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private class GeoHolder(val saved: FastNoteGeometry.Saved?)

@Composable
fun FastNoteScreen(
    vm: FastNoteViewModel,
    settings: AppSettings,
    inMultiWindow: Boolean,
    onClose: () -> Unit,
    onForceClose: () -> Unit,
    onOpenInApp: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    val store = context.container.settings

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth
        val screenH = constraints.maxHeight
        val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val screen = FastNoteGeometry.Screen(
            width = screenW, height = screenH,
            insetLeft = safe.getLeft(density, dir), insetTop = safe.getTop(density),
            insetRight = safe.getRight(density, dir), insetBottom = safe.getBottom(density),
            density = density.density,
        )
        val imeBottom = WindowInsets.ime.getBottom(density)
        val orientation = if (screenW > screenH) "landscape" else "portrait"
        val geoFlow = remember(orientation) { store.geometry(orientation).map { GeoHolder(it) } }
        val holder by geoFlow.collectAsStateWithLifecycle(initialValue = null)
        // Sürükleme sırasında yerel değer; bırakınca kalıcı olarak kaydedilir.
        var local by remember(orientation) { mutableStateOf<FastNoteGeometry.Saved?>(null) }

        if (inMultiWindow) {
            // Serbest / çoklu pencere: boyutu sistem yönetir, kart pencereyi doldurur.
            FastNoteCard(vm, settings, Modifier.fillMaxSize(), onClose, onOpenInApp, handles = null)
        } else {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.fastNoteDim.coerceIn(0f, 0.8f)))
                    .clickableNoRipple(onClose)
                    .semantics { contentDescription = "Fast Note'u kapat" }
            )
            val h = holder ?: return@BoxWithConstraints
            val current = local ?: h.saved
            val rect = FastNoteGeometry.displayRect(screen, current, imeBottom)
            val step = 48f * density.density

            fun persist(s: FastNoteGeometry.Saved) {
                scope.launch { store.saveGeometry(orientation, s) }
            }

            val handles = Handles(
                topModifier = Modifier
                    .pointerInput(screen, orientation) {
                        detectVerticalDragGestures(
                            onDragEnd = { local?.let(::persist) },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                local = FastNoteGeometry.moveBy(screen, local ?: h.saved, dy)
                            },
                        )
                    }
                    .semantics {
                        contentDescription = "Üst tutamaç: pencereyi taşı"
                        customActions = listOf(
                            CustomAccessibilityAction("Yukarı taşı") { FastNoteGeometry.moveBy(screen, local ?: h.saved, -step).also { local = it; persist(it) }; true },
                            CustomAccessibilityAction("Aşağı taşı") { FastNoteGeometry.moveBy(screen, local ?: h.saved, step).also { local = it; persist(it) }; true },
                        )
                    },
                bottomModifier = Modifier
                    .pointerInput(screen, orientation) {
                        detectVerticalDragGestures(
                            onDragEnd = { local?.let(::persist) },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                local = FastNoteGeometry.resizeBy(screen, local ?: h.saved, dy)
                            },
                        )
                    }
                    .semantics {
                        contentDescription = "Alt tutamaç: yüksekliği değiştir"
                        customActions = listOf(
                            CustomAccessibilityAction("Büyüt") { FastNoteGeometry.resizeBy(screen, local ?: h.saved, step).also { local = it; persist(it) }; true },
                            CustomAccessibilityAction("Küçült") { FastNoteGeometry.resizeBy(screen, local ?: h.saved, -step).also { local = it; persist(it) }; true },
                        )
                    },
                onReset = {
                    local = null
                    scope.launch { store.resetGeometry() }
                },
            )
            with(density) {
                FastNoteCard(
                    vm, settings,
                    Modifier.offset { IntOffset(rect.x, rect.y) }.size(rect.width.toDp(), rect.height.toDp()),
                    onClose, onOpenInApp, handles,
                )
            }
        }
    }

    vm.closeProblem?.let { problem ->
        CloseProblemDialog(
            problem = problem,
            onRetry = { vm.closeProblem = null; onClose() },
            onCopy = {
                copyToClipboard(context, (vm.editor.title.text + "\n\n" + vm.editor.content.text).trim())
            },
            onSaveAsCopy = {
                scope.launch { vm.editor.resolveConflictAsCopy(); vm.closeProblem = null }
            },
            onReload = { scope.launch { vm.editor.resolveConflictReload(); vm.closeProblem = null } },
            onDiscard = onForceClose,
            onDismiss = { vm.closeProblem = null },
        )
    }
}

private class Handles(val topModifier: Modifier, val bottomModifier: Modifier, val onReset: () -> Unit)

@Composable
private fun HandleBar(modifier: Modifier) {
    // Görünen çizgi ince, dokunma alanı 28dp yüksekliğinde ve tam genişlikte.
    Box(modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(44.dp).height(5.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(3.dp)))
    }
}

@Composable
private fun FastNoteCard(
    vm: FastNoteViewModel,
    settings: AppSettings,
    modifier: Modifier,
    onClose: () -> Unit,
    onOpenInApp: () -> Unit,
    handles: Handles?,
) {
    val editor = vm.editor
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val cs = MaterialTheme.colorScheme

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = cs.surface,
        tonalElevation = 3.dp,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            if (handles != null) HandleBar(handles.topModifier)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Fast Note", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.showPicker = !vm.showPicker }) {
                    Icon(if (vm.showPicker) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.History, contentDescription = if (vm.showPicker) "Düzenleyiciye dön" else "Notlar")
                }
                IconButton(onClick = {
                    scope.launch {
                        editor.flush()
                        editor.startNew()
                        vm.showPicker = false
                    }
                }) { Icon(Icons.Default.Add, contentDescription = "Yeni not") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Diğer") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Ana uygulamada aç") }, leadingIcon = { Icon(Icons.Default.OpenInFull, null) }, onClick = { menu = false; onOpenInApp() })
                        DropdownMenuItem(text = { Text("Tarih/saat ekle") }, onClick = {
                            menu = false
                            editor.replaceContent(Formatting.insertInline(editor.content, Dates.formatDateTime(System.currentTimeMillis())))
                        })
                        DropdownMenuItem(text = { Text("Metni kopyala") }, onClick = {
                            menu = false
                            copyToClipboard(context, (editor.title.text + "\n\n" + editor.content.text).trim())
                        })
                        if (handles != null) DropdownMenuItem(text = { Text("Pencereyi varsayılana döndür") }, onClick = { menu = false; handles.onReset() })
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Kaydet ve kapat") }
            }
            HorizontalDivider()

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (vm.showPicker) {
                    NotePicker(
                        onPick = { note ->
                            scope.launch {
                                editor.flush()
                                editor.load(note.id)
                                vm.showPicker = false
                            }
                        },
                    )
                } else {
                    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                        if (vm.recovered) {
                            Text("Kaydedilmemiş taslak geri yüklendi.", style = MaterialTheme.typography.labelMedium, color = cs.primary, modifier = Modifier.padding(top = 6.dp))
                        }
                        val textStyle = TextStyle(color = cs.onSurface)
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            if (editor.title.text.isEmpty()) Text("Başlık (isteğe bağlı)", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant.copy(alpha = 0.7f))
                            BasicTextField(
                                value = editor.title,
                                onValueChange = editor::onTitleChange,
                                singleLine = true,
                                readOnly = editor.readOnly,
                                textStyle = MaterialTheme.typography.titleMedium.merge(textStyle),
                                cursorBrush = SolidColor(cs.primary),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Başlık" },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val scroll = rememberScrollState()
                        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).clickableNoRipple { focus.requestFocus() }) {
                            if (editor.content.text.isEmpty()) Text("Notunu buraya yaz…", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant.copy(alpha = 0.7f))
                            BasicTextField(
                                value = editor.content,
                                onValueChange = { editor.onContentChange(Formatting.continueList(editor.content, it)) },
                                readOnly = editor.readOnly,
                                textStyle = MaterialTheme.typography.bodyLarge.merge(textStyle).let { it.copy(fontSize = it.fontSize * settings.editorFontScale) },
                                cursorBrush = SolidColor(cs.primary),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Not metni" },
                            )
                        }
                    }
                }
            }

            if (!vm.showPicker) {
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { editor.replaceContent(Formatting.wrap(editor.content, "**")) }) { Icon(Icons.Default.FormatBold, "Kalın") }
                    IconButton(onClick = { editor.replaceContent(Formatting.wrap(editor.content, "*")) }) { Icon(Icons.Default.FormatItalic, "İtalik") }
                    IconButton(onClick = { editor.replaceContent(Formatting.wrap(editor.content, "<u>", "</u>")) }) { Icon(Icons.Default.FormatUnderlined, "Altı çizili") }
                    IconButton(onClick = { editor.replaceContent(Formatting.toggleLinePrefix(editor.content, "- ")) }) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, "Liste") }
                    IconButton(onClick = { editor.replaceContent(Formatting.toggleLinePrefix(editor.content, "- [ ] ")) }) { Icon(Icons.Default.CheckBox, "Onay kutusu") }
                    IconButton(onClick = editor::undo, enabled = editor.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Geri al") }
                    IconButton(onClick = editor::redo, enabled = editor.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "İleri al") }
                    Spacer(Modifier.weight(1f))
                    val st = editor.status
                    Text(
                        st.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (st is SaveStatus.Failed || st is SaveStatus.Conflict) cs.error else cs.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp).semantics { contentDescription = "Kayıt durumu: ${st.label}" },
                    )
                }
            }
            if (handles != null) HandleBar(handles.bottomModifier)
        }
    }

    LaunchedEffect(Unit) {
        if (!vm.showPicker) runCatching { focus.requestFocus() }
    }
}

@Composable
private fun NotePicker(onPick: (NoteEntity) -> Unit) {
    val context = LocalContext.current
    val notes by remember { context.container.notes.observeRecent(500) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by context.container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val appUnlocked by context.container.lock.unlocked.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val auth = rememberAuthRequester()
    val appLocked = settings.lockEnabled && !appUnlocked

    if (appLocked) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Lock, contentDescription = null)
            Text("Eski notları görmek için kilidi açın.", modifier = Modifier.padding(vertical = 8.dp))
            TextButton(onClick = { auth.request("Notları göster") { context.container.lock.markUnlocked() } }) { Text("Kilidi aç") }
        }
        return
    }

    val filtered = remember(notes, query) {
        val q = query.trim()
        val list = if (q.isEmpty()) notes else notes.filter { !it.locked && (it.title.contains(q, true) || it.plainText.contains(q, true)) }
        list.sortedWith(compareByDescending<NoteEntity> { it.pinned }.thenByDescending { it.updatedAt })
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Notlarda ara") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        LazyColumn(Modifier.fillMaxSize()) {
            if (filtered.isEmpty()) item { Text("Not bulunamadı", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(filtered, key = { it.id }) { n ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            if (n.locked && !context.container.lock.isNoteUnlocked(n.id)) {
                                auth.request("Kilitli notu aç") { context.container.lock.unlockNote(n.id); onPick(n) }
                            } else onPick(n)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (n.pinned) Icon(Icons.Default.PushPin, contentDescription = "Sabitlenmiş", modifier = Modifier.size(16.dp).padding(end = 2.dp), tint = MaterialTheme.colorScheme.primary)
                    if (n.locked) Icon(Icons.Default.Lock, contentDescription = "Kilitli", modifier = Modifier.size(16.dp))
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        Text(
                            if (n.locked) (n.title.ifBlank { "Kilitli not" }) else n.title.ifBlank { n.plainText.lineSequence().firstOrNull().orEmpty().ifBlank { "Başlıksız not" } },
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                        )
                        if (!n.locked && n.title.isNotBlank() && n.plainText.isNotBlank()) {
                            Text(n.plainText.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(Dates.relative(n.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CloseProblemDialog(
    problem: SaveStatus,
    onRetry: () -> Unit,
    onCopy: () -> Unit,
    onSaveAsCopy: () -> Unit,
    onReload: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    if (problem is SaveStatus.Conflict) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Not başka yerde değişti") },
            text = { Text("Bu not siz yazarken ana uygulamada değiştirildi. Yazdıklarınız ezilmedi. Nasıl devam edilsin?") },
            confirmButton = { TextButton(onClick = onSaveAsCopy) { Text("Ayrı not olarak kaydet") } },
            dismissButton = { TextButton(onClick = onReload) { Text("Güncel sürümü aç") } },
        )
        return
    }
    val msg = (problem as? SaveStatus.Failed)?.message ?: ""
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Not kaydedilemedi") },
        text = {
            Column {
                Text("İçeriğiniz kaybolmadı ve taslak olarak tutuluyor. $msg")
                if (confirmDiscard) Text("Kapatırsanız taslak bir sonraki açılışta geri getirilmeye çalışılır, ancak kayıt garanti edilemez.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onRetry) { Text("Tekrar dene") } },
        dismissButton = {
            Row {
                TextButton(onClick = onCopy) { Text("Kopyala") }
                TextButton(onClick = { if (confirmDiscard) onDiscard() else confirmDiscard = true }) {
                    Text(if (confirmDiscard) "Yine de kapat" else "Kapat…", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Not", text))
    Toast.makeText(context, "Panoya kopyalandı", Toast.LENGTH_SHORT).show()
}
