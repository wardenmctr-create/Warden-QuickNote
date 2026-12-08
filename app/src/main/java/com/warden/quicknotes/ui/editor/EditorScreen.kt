package com.warden.quicknotes.ui.editor

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.warden.quicknotes.backup.ExportFormat
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.DraftStore
import com.warden.quicknotes.data.TaskEntity
import com.warden.quicknotes.data.WorkMode
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.domain.Markdown
import com.warden.quicknotes.fastnote.copyToClipboard
import com.warden.quicknotes.ui.common.ColorPickerRow
import com.warden.quicknotes.ui.common.ConfirmDialog
import com.warden.quicknotes.ui.common.MarkdownView
import com.warden.quicknotes.ui.common.TextInputDialog
import com.warden.quicknotes.ui.common.clickableNoRipple
import com.warden.quicknotes.ui.notes.FolderPickerDialog
import com.warden.quicknotes.ui.security.rememberAuthRequester
import com.warden.quicknotes.ui.tasks.TaskEditDialog
import com.warden.quicknotes.ui.tasks.TaskRow
import com.warden.quicknotes.ui.theme.LocalUiPrefs
import com.warden.quicknotes.ui.theme.NoteColors
import com.warden.quicknotes.ui.theme.noteColor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File

class EditorViewModel(app: Application) : AndroidViewModel(app) {
    val c = app.container
    val editor = NoteEditorController(c, DraftStore.SLOT_EDITOR, viewModelScope)
    var initialized = false
    var recovered by mutableStateOf(false)
    var preview by mutableStateOf(false)

    fun init(noteId: String?, folderId: String?, templateId: String?, sharedText: String?) {
        if (initialized) return
        initialized = true
        viewModelScope.launch {
            if (noteId != null) {
                if (!editor.load(noteId)) editor.startNew(folderId)
                preview = editor.readOnly
            } else {
                // Yeni not: önce yarım kalan bir taslak var mı bak.
                if (editor.recoverDraft()) {
                    recovered = true
                    return@launch
                }
                val tpl = templateId?.let { c.notes.get(it) }
                editor.startNew(folderId, tpl?.title.orEmpty(), tpl?.content ?: sharedText.orEmpty())
            }
        }
    }

    override fun onCleared() {
        // Ekran kapanırken bekleyen kayıt uygulama kapsamında tamamlanır.
        c.appScope.launch {
            editor.flush()
            if (!editor.isNew) c.notes.snapshotNow(editor.noteId)
        }
        super.onCleared()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    vm: EditorViewModel,
    settings: AppSettings,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val e = vm.editor
    val note = e.loaded
    val prefs = LocalUiPrefs.current
    val cs = MaterialTheme.colorScheme
    val mode = settings.workMode
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var findBar by remember { mutableStateOf(false) }
    var focusMode by remember { mutableStateOf(false) }
    var fontScale by remember(settings.editorFontScale) { mutableStateOf(settings.editorFontScale) }
    var imageEdit by remember { mutableStateOf<String?>(null) }
    var headingMenu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val auth = rememberAuthRequester()

    val tags by remember(e.noteId) { c.notes.observeTagsForNote(e.noteId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val attachments by remember(e.noteId) { c.notes.observeAttachments(e.noteId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val noteTasks by remember(e.noteId) { c.tasks.observeForNote(e.noteId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val backlinks by remember(e.noteId, mode) { if (mode == WorkMode.PRO) c.notes.observeBacklinks(e.noteId) else flowOf(emptyList()) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val folders by remember { c.db.folders().observeAll() }.collectAsStateWithLifecycle(initialValue = emptyList())
    // Ana listede veya Fast Note'ta yapılan meta değişikliklerini izle
    val live by remember(e.noteId) { c.notes.observeNote(e.noteId) }.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(live?.pinned, live?.favorite, live?.locked, live?.readOnly, live?.color, live?.folderId, live?.archived, live?.revision) {
        if (live != null) e.refreshMeta()
    }

    fun back() {
        scope.launch {
            val st = e.flush()
            if (st is SaveStatus.Failed || st is SaveStatus.Conflict) dialog = "saveProblem" else onBack()
        }
    }
    BackHandler { if (findBar) findBar = false else if (focusMode) focusMode = false else back() }

    /** Kayıt gerektiren işlemlerden önce notun veri tabanında olmasını sağlar. */
    fun ensureSaved(action: suspend (String) -> Unit) {
        scope.launch {
            if (e.isNew) {
                if (e.title.text.isBlank() && e.content.text.isBlank()) e.onTitleChange(TextFieldValue("Başlıksız not"))
                e.flush()
            } else e.flush()
            if (!e.isNew) action(e.noteId)
        }
    }

    fun insertAttachmentRef(name: String, id: String, image: Boolean) {
        val ref = if (image) "![${name.replace("]", "")}](att:$id)" else "[${name.replace("]", "")}](att:$id)"
        e.replaceContent(Formatting.insertBlock(e.content, ref))
    }

    // --- Ek seçiciler ---
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) ensureSaved { id ->
            val a = c.notes.importAttachment(id, uri)
            if (a != null) insertAttachmentRef("", a.id, a.mimeType.startsWith("image/")) else Toast.makeText(context, "Dosya eklenemedi", Toast.LENGTH_SHORT).show()
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) ensureSaved { id ->
            val a = c.notes.importAttachment(id, uri)
            if (a != null) insertAttachmentRef(a.fileName, a.id, a.mimeType.startsWith("image/")) else Toast.makeText(context, "Dosya eklenemedi", Toast.LENGTH_SHORT).show()
        }
    }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (ok && f != null && f.length() > 0) ensureSaved { id ->
            val a = c.notes.adoptFile(id, f, "image/jpeg", "Fotoğraf ${Dates.formatDateTime(System.currentTimeMillis())}.jpg")
            insertAttachmentRef("", a.id, true)
        } else f?.delete()
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dialog = "audio" else Toast.makeText(context, "Ses kaydı için mikrofon izni gerekli. Diğer özellikler çalışmaya devam eder.", Toast.LENGTH_LONG).show()
    }
    val exportLaunchers = ExportFormat.entries.associateWith { fmt ->
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(fmt.mime)) { uri: Uri? ->
            if (uri != null) scope.launch {
                e.flush()
                val n = c.notes.get(e.noteId) ?: return@launch
                runCatching { context.contentResolver.openOutputStream(uri)?.use { c.exporter.write(n, fmt, it) } }
                    .onSuccess { Toast.makeText(context, "Dışa aktarıldı", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "Dışa aktarma başarısız: ${it.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    Scaffold(
        topBar = {
            if (!focusMode) TopAppBar(
                navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kaydet ve geri dön") } },
                title = {},
                actions = {
                    IconButton(onClick = e::undo, enabled = e.canUndo && !vm.preview) { Icon(Icons.AutoMirrored.Filled.Undo, "Geri al") }
                    IconButton(onClick = e::redo, enabled = e.canRedo && !vm.preview) { Icon(Icons.AutoMirrored.Filled.Redo, "İleri al") }
                    IconButton(onClick = { if (!e.readOnly) vm.preview = !vm.preview }) {
                        Icon(if (vm.preview) Icons.Default.Edit else Icons.Default.Visibility, if (vm.preview) "Düzenle" else "Önizleme")
                    }
                    IconButton(onClick = { ensureSaved { c.notes.setFavorite(listOf(it), note?.favorite != true) } }) {
                        Icon(if (note?.favorite == true) Icons.Default.Star else Icons.Default.StarBorder, if (note?.favorite == true) "Favorilerden çıkar" else "Favorilere ekle", tint = if (note?.favorite == true) Color(0xFFF5B400) else cs.onSurface)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Diğer") }
                        EditorMenu(
                            expanded = menu,
                            onDismiss = { menu = false },
                            pinned = note?.pinned == true,
                            locked = note?.locked == true,
                            readOnly = note?.readOnly == true,
                            isTemplate = note?.isTemplate == true,
                            mode = mode,
                            onAction = { action ->
                                menu = false
                                when (action) {
                                    "pin" -> ensureSaved { c.notes.setPinned(listOf(it), note?.pinned != true) }
                                    "archive" -> ensureSaved { c.notes.setArchived(listOf(it), true); onBack() }
                                    "trash" -> dialog = "trash"
                                    "duplicate" -> ensureSaved { id -> c.notes.duplicate(id)?.let(onOpenNote) }
                                    "lock" -> ensureSaved { id ->
                                        if (note?.locked == true) auth.request("Kilidi kaldır") { scope.launch { c.notes.setLocked(id, false) } }
                                        else if (c.lock.hasPin()) { c.notes.setLocked(id, true); c.lock.unlockNote(id) }
                                        else dialog = "needPin"
                                    }
                                    "readonly" -> ensureSaved { id -> c.notes.setReadOnly(id, note?.readOnly != true); vm.preview = note?.readOnly != true }
                                    "template" -> ensureSaved { id -> c.notes.setTemplate(id, note?.isTemplate != true) }
                                    "split" -> scope.launch {
                                        e.flush()
                                        val (res, newId) = c.notes.split(e.noteId, e.content.selection.start, e.title.text, e.content.text, (c.notes.get(e.noteId)?.revision ?: 0))
                                        if (newId != null) { e.load(e.noteId); onOpenNote(newId) }
                                        else Toast.makeText(context, if (res is com.warden.quicknotes.data.SaveResult.Skipped) "İmleç notun sonunda; bölünecek içerik yok" else "Not bölünemedi", Toast.LENGTH_SHORT).show()
                                    }
                                    "share" -> scope.launch {
                                        e.flush()
                                        val n = c.notes.get(e.noteId)
                                        val text = if (n != null) c.exporter.render(n, ExportFormat.TXT) else e.title.text + "\n\n" + Markdown.toPlainText(e.content.text)
                                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, e.title.text), "Notu paylaş"))
                                    }
                                    "shareFile" -> ensureSaved { id ->
                                        val n = c.notes.get(id) ?: return@ensureSaved
                                        val dir = File(context.cacheDir, "share").apply { mkdirs() }
                                        val f = File(dir, c.exporter.fileName(n, ExportFormat.MARKDOWN))
                                        f.outputStream().use { c.exporter.write(n, ExportFormat.MARKDOWN, it) }
                                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
                                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Dosya olarak paylaş"))
                                    }
                                    "print" -> ensureSaved { id ->
                                        val n = c.notes.get(id) ?: return@ensureSaved
                                        c.exporter.print(context, n.title, c.exporter.render(n, ExportFormat.HTML))
                                    }
                                    "copy" -> copyToClipboard(context, (e.title.text + "\n\n" + e.content.text).trim())
                                    "export" -> dialog = "export"
                                    "history" -> ensureSaved { dialog = "history" }
                                    "toc" -> dialog = "toc"
                                    "find" -> { vm.preview = false; findBar = true }
                                    "color" -> dialog = "color"
                                    "folder" -> dialog = "folder"
                                    "tag" -> dialog = "tag"
                                    "task" -> ensureSaved { dialog = "task" }
                                    "context" -> dialog = "context"
                                    "focus" -> focusMode = true
                                    "zoomIn" -> fontScale = (fontScale + 0.15f).coerceAtMost(2.2f)
                                    "zoomOut" -> fontScale = (fontScale - 0.15f).coerceAtLeast(0.7f)
                                    "info" -> dialog = "info"
                                }
                            },
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (!vm.preview && !e.readOnly) Column(Modifier.navigationBarsPadding().imePadding()) {
                HorizontalDivider()
                if (!focusMode) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    fun apply(f: (TextFieldValue) -> TextFieldValue) = e.replaceContent(f(e.content))
                    IconButton(onClick = { apply { Formatting.wrap(it, "**") } }) { Icon(Icons.Default.FormatBold, "Kalın") }
                    IconButton(onClick = { apply { Formatting.wrap(it, "*") } }) { Icon(Icons.Default.FormatItalic, "İtalik") }
                    IconButton(onClick = { apply { Formatting.wrap(it, "<u>", "</u>") } }) { Icon(Icons.Default.FormatUnderlined, "Altı çizili") }
                    IconButton(onClick = { apply { Formatting.wrap(it, "~~") } }) { Icon(Icons.Default.FormatStrikethrough, "Üstü çizili") }
                    IconButton(onClick = { apply { Formatting.wrap(it, "==") } }) { Icon(Icons.Default.BorderColor, "Vurgula") }
                    Box {
                        IconButton(onClick = { headingMenu = true }) { Icon(Icons.Default.Title, "Başlık seviyesi") }
                        DropdownMenu(headingMenu, { headingMenu = false }) {
                            (1..4).forEach { l -> DropdownMenuItem({ Text("Başlık $l") }, { headingMenu = false; apply { Formatting.heading(it, l) } }) }
                            DropdownMenuItem({ Text("Üst simge x²") }, { headingMenu = false; apply { Formatting.wrap(it, "^", "^", "2") } })
                            DropdownMenuItem({ Text("Alt simge x₂") }, { headingMenu = false; apply { Formatting.wrap(it, "~", "~", "2") } })
                            DropdownMenuItem({ Text("Satır içi kod") }, { headingMenu = false; apply { Formatting.wrap(it, "`") } })
                            DropdownMenuItem({ Text("Tarih/saat ekle") }, { headingMenu = false; apply { Formatting.insertInline(it, Dates.formatDateTime(System.currentTimeMillis())) } })
                        }
                    }
                    IconButton(onClick = { apply { Formatting.toggleLinePrefix(it, "- ") } }) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, "Madde işaretli liste") }
                    IconButton(onClick = { apply { Formatting.toggleLinePrefix(it, "", numbered = true) } }) { Icon(Icons.Default.FormatListNumbered, "Numaralı liste") }
                    IconButton(onClick = { apply { Formatting.toggleLinePrefix(it, "- [ ] ") } }) { Icon(Icons.Default.CheckBox, "Onay kutusu") }
                    IconButton(onClick = { apply { Formatting.indent(it, false) } }) { Icon(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Girintiyi artır") }
                    IconButton(onClick = { apply { Formatting.indent(it, true) } }) { Icon(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Girintiyi azalt") }
                    IconButton(onClick = { apply { Formatting.toggleLinePrefix(it, "> ") } }) { Icon(Icons.Default.FormatQuote, "Alıntı") }
                    IconButton(onClick = { apply { Formatting.insertBlock(it, "---") } }) { Icon(Icons.Default.HorizontalRule, "Yatay ayırıcı") }
                    IconButton(onClick = { dialog = "weblink" }) { Icon(Icons.Default.Link, "Web bağlantısı") }
                    if (mode != WorkMode.SIMPLE) {
                        IconButton(onClick = { apply { Formatting.insertBlock(it, "```\n\n```", 4) } }) { Icon(Icons.Default.Code, "Kod bloğu") }
                        IconButton(onClick = { apply { Formatting.insertBlock(it, Formatting.TABLE_TEMPLATE, 2) } }) { Icon(Icons.Default.TableChart, "Tablo") }
                        IconButton(onClick = { apply { Formatting.insertBlock(it, "$$\n\n$$", 3) } }) { Icon(Icons.Default.Functions, "Matematik formülü") }
                        IconButton(onClick = { apply { Formatting.insertBlock(it, "+++ Bölüm\n\n+++", 10) } }) { Icon(Icons.Default.UnfoldLess, "Katlanabilir bölüm") }
                        IconButton(onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }) { Icon(Icons.Default.Image, "Görsel veya video ekle") }
                        IconButton(onClick = {
                            val dir = File(context.cacheDir, "capture").apply { mkdirs() }
                            val f = File(dir, "foto-${System.currentTimeMillis()}.jpg")
                            cameraFile = f
                            runCatching { takePicture.launch(FileProvider.getUriForFile(context, context.packageName + ".files", f)) }
                                .onFailure { Toast.makeText(context, "Kamera açılamadı", Toast.LENGTH_SHORT).show() }
                        }) { Icon(Icons.Default.PhotoCamera, "Kameradan fotoğraf") }
                        IconButton(onClick = { pickFile.launch(arrayOf("*/*")) }) { Icon(Icons.Default.AttachFile, "Dosya veya PDF ekle") }
                        IconButton(onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) dialog = "audio"
                            else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }) { Icon(Icons.Default.Mic, "Ses kaydet") }
                        IconButton(onClick = { dialog = "draw" }) { Icon(Icons.Default.Brush, "Çizim") }
                    }
                    if (mode == WorkMode.PRO) IconButton(onClick = { dialog = "notelink" }) { Icon(Icons.Default.AddLink, "Nota bağlantı") }
                }
                FooterStatus(e, fontScale)
            }
        },
    ) { padding ->
        val bg = noteColor(note?.color ?: 0, prefs.dark).takeIf { it != Color.Unspecified } ?: cs.surface
        Surface(color = bg, modifier = Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (findBar) FindReplaceBar(
                    content = e.content.text,
                    onReplace = { e.replaceContent(TextFieldValue(it, TextRange(e.content.selection.start.coerceAtMost(it.length)))) },
                    onFind = { s, en -> e.onContentChange(e.content.copy(selection = TextRange(s, en))); runCatching { focus.requestFocus() } },
                    onClose = { findBar = false },
                )
                if (focusMode) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { focusMode = false }) { Text("Odak modundan çık") }
                }
                ConflictBanner(vm, e)
                if (vm.recovered) Text("Kaydedilmemiş taslak geri yüklendi.", color = cs.primary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

                val scroll = rememberScrollState()
                Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp)) {
                    if (note?.readOnly == true) Text("Salt okunur mod", style = MaterialTheme.typography.labelMedium, color = cs.tertiary)
                    if (vm.preview || e.readOnly) {
                        if (e.title.text.isNotBlank()) Text(e.title.text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 8.dp))
                        MarkdownView(
                            source = e.content.text,
                            fontScale = fontScale,
                            onToggleCheck = { line ->
                                if (note?.readOnly == true) return@MarkdownView
                                e.replaceContent(TextFieldValue(Markdown.toggleCheck(e.content.text, line)))
                            },
                            onLink = { link -> handleLink(context, link, onOpenNote) { scope.launch { e.flush() } } },
                            onImageClick = { imageEdit = it },
                        )
                    } else {
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            if (e.title.text.isEmpty()) Text("Başlık", style = MaterialTheme.typography.headlineSmall, color = cs.onSurfaceVariant.copy(alpha = 0.6f))
                            BasicTextField(
                                value = e.title, onValueChange = e::onTitleChange, singleLine = true,
                                textStyle = MaterialTheme.typography.headlineSmall.copy(color = cs.onSurface),
                                cursorBrush = SolidColor(cs.primary),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Başlık" },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().clickableNoRipple { runCatching { focus.requestFocus() } }) {
                            if (e.content.text.isEmpty()) Text("Notunu buraya yaz…", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant.copy(alpha = 0.6f))
                            val base = MaterialTheme.typography.bodyLarge
                            BasicTextField(
                                value = e.content,
                                onValueChange = { e.onContentChange(Formatting.continueList(e.content, it)) },
                                textStyle = base.copy(color = cs.onSurface, fontSize = base.fontSize * fontScale, lineHeight = base.lineHeight * fontScale),
                                cursorBrush = SolidColor(cs.primary),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Not metni (Markdown)" },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // Etiketler
                    if (tags.isNotEmpty() || !e.isNew) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.forEach { t ->
                            InputChip(selected = false, onClick = {}, label = { Text("#${t.name}") }, trailingIcon = {
                                Icon(Icons.Default.Close, "Etiketi kaldır", Modifier.clickableNoRipple { scope.launch { c.notes.removeTag(e.noteId, t.id) } })
                            })
                        }
                        TextButton(onClick = { dialog = "tag" }) { Text("+ Etiket") }
                    }
                    // Ekler
                    val unreferenced = attachments.filter { a -> a.id !in Markdown.attachmentIds(e.content.text) }
                    if (unreferenced.isNotEmpty()) {
                        Text("Ekler", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                        unreferenced.forEach { a ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { com.warden.quicknotes.ui.common.AttachmentChip(a.id, a.fileName) }
                                IconButton(onClick = { scope.launch { c.notes.deleteAttachment(a.id) } }) { Icon(Icons.Default.Delete, "Eki sil") }
                            }
                        }
                    }
                    // Nota bağlı görevler
                    if (noteTasks.isNotEmpty()) {
                        Text("Görevler ve hatırlatıcılar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                        noteTasks.filter { it.parentId == null }.forEach { t ->
                            TaskRow(t, noteTasks.filter { it.parentId == t.id }, onToggle = {
                                scope.launch { c.tasks.setStatus(it, if (it.completed) TaskEntity.STATUS_TODO else TaskEntity.STATUS_DONE) }
                            }, onEdit = { dialog = "task:" + it.id }, onAddSub = null, onOpenNote = null)
                        }
                    }
                    // Geri bağlantılar
                    if (backlinks.isNotEmpty()) {
                        Text("Bu nota bağlantı veren notlar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                        backlinks.forEach { b ->
                            TextButton(onClick = { scope.launch { e.flush(); onOpenNote(b.id) } }) { Text("← " + b.title.ifBlank { "Başlıksız not" }) }
                        }
                    }
                    Spacer(Modifier.height(120.dp))
                }
            }
        }
    }

    // --- İletişim kutuları ---
    when (val d = dialog) {
        "trash" -> ConfirmDialog("Çöp kutusuna taşı", "Not çöp kutusuna taşınacak. Çöp kutusundan geri alınabilir.", "Taşı", onDismiss = { dialog = null }) {
            dialog = null
            ensureSaved { c.notes.moveToTrash(listOf(it)); onBack() }
            if (e.isNew && e.title.text.isBlank() && e.content.text.isBlank()) onBack()
        }
        "needPin" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Önce PIN belirleyin") },
            text = { Text("Not kilitlemek için Ayarlar > Gizlilik ve güvenlik bölümünden bir PIN oluşturun. Not kilidi bir erişim kilididir; içerik ayrıca şifrelenmez.") },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Tamam") } },
        )
        "export" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Dışa aktar") },
            text = {
                Column {
                    ExportFormat.entries.forEach { f ->
                        TextButton(onClick = {
                            dialog = null
                            ensureSaved { id ->
                                val n = c.notes.get(id) ?: return@ensureSaved
                                exportLaunchers.getValue(f).launch(c.exporter.fileName(n, f))
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(f.label, modifier = Modifier.fillMaxWidth()) }
                    }
                    TextButton(onClick = {
                        dialog = null
                        ensureSaved { id -> c.notes.get(id)?.let { c.exporter.print(context, it.title, c.exporter.render(it, ExportFormat.HTML)) } }
                    }, modifier = Modifier.fillMaxWidth()) { Text("PDF (yazdırma hizmeti ile)", modifier = Modifier.fillMaxWidth()) }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Kapat") } },
        )
        "history" -> RevisionHistoryDialog(e.noteId, onDismiss = { dialog = null }) { r ->
            dialog = null
            e.onTitleChange(TextFieldValue(r.title))
            e.replaceContent(TextFieldValue(r.content))
            Toast.makeText(context, "Sürüm geri yüklendi. Geri almak için ↶ kullanın.", Toast.LENGTH_LONG).show()
        }
        "toc" -> TocDialog(e.content.text, onDismiss = { dialog = null }, onJump = { line ->
            dialog = null
            vm.preview = false
            val offset = e.content.text.split('\n').take(line).sumOf { it.length + 1 }
            e.onContentChange(e.content.copy(selection = TextRange(offset.coerceAtMost(e.content.text.length))))
            runCatching { focus.requestFocus() }
        }, onInsert = {
            dialog = null
            e.replaceContent(TextFieldValue("## İçindekiler\n" + tocMarkdown(e.content.text) + "\n\n" + e.content.text))
        })
        "color" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Not rengi") },
            text = { ColorPickerRow(NoteColors.indices.map { noteColor(it, prefs.dark) }, note?.color ?: 0, { i -> dialog = null; ensureSaved { c.notes.setColor(listOf(it), i) } }, NoteColors.map { it.name }) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Kapat") } },
        )
        "folder" -> FolderPickerDialog(folders, onDismiss = { dialog = null }) { f ->
            dialog = null
            e.folderId = f
            ensureSaved { c.notes.moveToFolder(listOf(it), f) }
        }
        "tag" -> TextInputDialog("Etiket ekle", label = "Etiket adı", onDismiss = { dialog = null }) { name ->
            dialog = null
            ensureSaved { c.notes.addTagByName(listOf(it), name) }
        }
        "context" -> TextInputDialog("Bağlam etiketi", initial = note?.contextLabel ?: "", label = "Örn. Test edilen uygulama", onDismiss = { dialog = null }) { label ->
            dialog = null
            e.contextLabel = label
            ensureSaved { c.notes.setContextLabel(it, label.trim()) }
        }
        "task" -> TaskEditDialog(initial = null, noteId = e.noteId, onDismiss = { dialog = null }) { t ->
            dialog = null
            scope.launch { c.tasks.upsert(t) }
        }
        "weblink" -> WebLinkDialog(e.content.text.substring(e.content.selection.min, e.content.selection.max), onDismiss = { dialog = null }) { text, url ->
            dialog = null
            e.replaceContent(Formatting.insertInline(e.content, "[$text]($url)"))
        }
        "notelink" -> NoteLinkPickerDialog(e.noteId, onDismiss = { dialog = null }) { t ->
            dialog = null
            e.replaceContent(Formatting.insertInline(e.content, "[[note:${t.id}|${t.title.ifBlank { "Not" }.replace("]", "")}]]"))
        }
        "audio" -> AudioRecorderDialog(onDismiss = { dialog = null }) { f ->
            ensureSaved { id ->
                val a = c.notes.adoptFile(id, f, "audio/mp4", "Ses kaydı ${Dates.formatDateTime(System.currentTimeMillis())}.m4a")
                insertAttachmentRef(a.fileName, a.id, false)
            }
        }
        "draw" -> DrawingDialog(onDismiss = { dialog = null }, cacheDir = context.cacheDir, onSave = { f ->
            dialog = null
            ensureSaved { id ->
                val a = c.notes.adoptFile(id, f, "image/png", "Çizim.png")
                insertAttachmentRef("Çizim", a.id, true)
            }
        })
        "info" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Not bilgisi") },
            text = {
                val text = e.content.text
                val plain = Markdown.toPlainText(text)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Kelime: ${Markdown.wordCount(plain)}")
                    Text("Karakter: ${plain.length} (boşluksuz ${plain.count { !it.isWhitespace() }})")
                    Text("Satır: ${text.lines().size}")
                    note?.let {
                        Text("Oluşturulma: ${Dates.formatDateTime(it.createdAt)}")
                        Text("Son düzenleme: ${Dates.formatDateTime(it.updatedAt)}")
                        Text("Revizyon: ${it.revision}")
                        if (it.contextLabel.isNotBlank()) Text("Bağlam: ${it.contextLabel}")
                    }
                    Text("Ekler: ${attachments.size}")
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Kapat") } },
        )
        "saveProblem" -> {
            val st = e.status
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (st is SaveStatus.Conflict) "Not başka yerde değişti" else "Not kaydedilemedi") },
                text = {
                    Text(
                        if (st is SaveStatus.Conflict) "Bu not Fast Note veya başka bir ekranda değiştirildi. Yazdıklarınız ezilmedi."
                        else "İçeriğiniz korunuyor. ${(st as? SaveStatus.Failed)?.message ?: ""}"
                    )
                },
                confirmButton = {
                    if (st is SaveStatus.Conflict) TextButton(onClick = { dialog = null; scope.launch { e.resolveConflictAsCopy() } }) { Text("Ayrı not olarak kaydet") }
                    else TextButton(onClick = { dialog = null; back() }) { Text("Tekrar dene") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { copyToClipboard(context, (e.title.text + "\n\n" + e.content.text).trim()) }) { Text("Kopyala") }
                        if (st is SaveStatus.Conflict) TextButton(onClick = { dialog = null; scope.launch { e.resolveConflictReload() } }) { Text("Güncel sürüm") }
                    }
                },
            )
        }
        else -> if (d != null && d.startsWith("task:")) {
            val t = noteTasks.firstOrNull { it.id == d.removePrefix("task:") }
            if (t == null) dialog = null else TaskEditDialog(initial = t, onDismiss = { dialog = null }, onDelete = { scope.launch { c.tasks.delete(t.id) }; dialog = null }) {
                dialog = null; scope.launch { c.tasks.upsert(it) }
            }
        }
    }
    imageEdit?.let { id ->
        ImageEditDialog(id, onDismiss = { imageEdit = null }) {
            imageEdit = null
            scope.launch {
                c.notes.deleteAttachment(id)
                val cleaned = e.content.text.lines().filterNot { it.contains("(att:$id)") }.joinToString("\n")
                e.replaceContent(TextFieldValue(cleaned))
            }
        }
    }
}

private fun handleLink(context: android.content.Context, link: String, onOpenNote: (String) -> Unit, beforeNavigate: () -> Unit) {
    when {
        link.startsWith("note:") -> { beforeNavigate(); onOpenNote(link.removePrefix("note:")) }
        link.startsWith("http://") || link.startsWith("https://") || link.startsWith("mailto:") ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                .onFailure { Toast.makeText(context, "Bağlantı açılamadı", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
private fun ConflictBanner(vm: EditorViewModel, e: NoteEditorController) {
    val st = e.status
    val scope = rememberCoroutineScope()
    if (st is SaveStatus.Conflict) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.padding(10.dp)) {
                Text("Bu not başka bir yerde (ör. Fast Note) değişti. Yazdıklarınız ezilmedi.", style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(onClick = { scope.launch { e.resolveConflictAsCopy() } }) { Text("Ayrı not olarak kaydet") }
                    TextButton(onClick = { scope.launch { e.resolveConflictReload(); vm.recovered = false } }) { Text("Güncel sürümü yükle") }
                }
            }
        }
    }
    if (st is SaveStatus.Failed) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            Text("Kaydedilemedi: ${st.message}. İçerik korunuyor; menüden metni kopyalayabilirsiniz.", modifier = Modifier.padding(10.dp))
        }
    }
}

@Composable
private fun FooterStatus(e: NoteEditorController, fontScale: Float) {
    val plain = e.content.text
    val words = remember(plain) { Markdown.wordCount(plain) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$words kelime · ${plain.length} karakter" + if (fontScale != 1f) " · %${(fontScale * 100).toInt()}" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        val st = e.status
        Text(st.label, style = MaterialTheme.typography.labelSmall, color = if (st is SaveStatus.Failed || st is SaveStatus.Conflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EditorMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    pinned: Boolean,
    locked: Boolean,
    readOnly: Boolean,
    isTemplate: Boolean,
    mode: WorkMode,
    onAction: (String) -> Unit,
) {
    DropdownMenu(expanded, onDismiss, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        @Composable fun item(label: String, key: String) = DropdownMenuItem({ Text(label) }, { onAction(key) })
        item(if (pinned) "Sabitlemeyi kaldır" else "Sabitle", "pin")
        item("Renk", "color")
        item("Klasöre taşı", "folder")
        item("Etiket ekle", "tag")
        item("Görev / hatırlatıcı ekle", "task")
        item("Bul ve değiştir", "find")
        if (mode != WorkMode.SIMPLE) item("İçindekiler", "toc")
        item("Sürüm geçmişi", "history")
        item("Paylaş (metin)", "share")
        item("Dosya olarak paylaş", "shareFile")
        item("Dışa aktar…", "export")
        item("Yazdır / PDF", "print")
        item("Metni kopyala", "copy")
        item("Çoğalt", "duplicate")
        item("İmleçten ikiye böl", "split")
        item(if (readOnly) "Salt okunur modu kapat" else "Salt okunur yap", "readonly")
        item(if (locked) "Not kilidini kaldır" else "Notu kilitle", "lock")
        if (mode != WorkMode.SIMPLE) item(if (isTemplate) "Şablonlardan çıkar" else "Şablon olarak kaydet", "template")
        item("Bağlam etiketi", "context")
        item("Yazıyı büyüt", "zoomIn")
        item("Yazıyı küçült", "zoomOut")
        item("Odak modu", "focus")
        item("Not bilgisi ve sayaçlar", "info")
        item("Arşivle", "archive")
        item("Çöp kutusuna taşı", "trash")
    }
}
