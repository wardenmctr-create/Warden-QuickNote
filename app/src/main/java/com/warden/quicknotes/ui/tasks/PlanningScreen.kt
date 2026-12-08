package com.warden.quicknotes.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warden.quicknotes.container
import com.warden.quicknotes.data.HabitCheckEntity
import com.warden.quicknotes.data.HabitEntity
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.data.TaskEntity
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.ui.common.ConfirmDialog
import com.warden.quicknotes.ui.common.EmptyState
import com.warden.quicknotes.ui.common.TextInputDialog
import kotlinx.coroutines.launch
import java.util.Calendar

private val tabs = listOf("Görevler", "Takvim", "Hafta", "Kanban", "Alışkanlıklar")

fun priorityColor(p: Int): Color = when (p) {
    3 -> Color(0xFFD93025)
    2 -> Color(0xFFF29900)
    1 -> Color(0xFF1E8E3E)
    else -> Color.Transparent
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanningScreen(initialTab: Int = 0, onOpenNote: (String) -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val tasks by remember { c.tasks.observeAll() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var creating by remember { mutableStateOf<Pair<String?, Long?>?>(null) } // parentId, varsayılan tarih
    var selectedDay by rememberSaveable { mutableStateOf(Dates.today()) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Planlama") }) },
        floatingActionButton = {
            if (tab != 4) FloatingActionButton(onClick = {
                val dueDefault = if (tab == 1 || tab == 2) Dates.dayKeyToMillis(selectedDay) + 9 * 3600_000L else null
                creating = null to dueDefault
            }) { Icon(Icons.Default.Add, "Yeni görev") }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            val onToggle: (TaskEntity) -> Unit = { t ->
                scope.launch { c.tasks.setStatus(t, if (t.completed) TaskEntity.STATUS_TODO else TaskEntity.STATUS_DONE) }
            }
            when (tab) {
                0 -> TaskListTab(tasks, onToggle, onEdit = { editing = it }, onAddSub = { creating = it.id to null }, onOpenNote = onOpenNote, onQuickAdd = { title ->
                    scope.launch { c.tasks.upsert(TaskEntity(title = title)) }
                })
                1 -> CalendarTab(tasks, selectedDay, { selectedDay = it }, onToggle, { editing = it }, onOpenNote)
                2 -> WeekTab(tasks, selectedDay, { selectedDay = it }, onToggle) { editing = it }
                3 -> KanbanTab(tasks.filter { it.parentId == null }, onEdit = { editing = it }) { t, status -> scope.launch { c.tasks.setStatus(t, status) } }
                4 -> HabitsTab()
            }
        }
    }

    editing?.let { t ->
        TaskEditDialog(
            initial = t,
            onDismiss = { editing = null },
            onDelete = { scope.launch { c.tasks.delete(t.id) }; editing = null },
        ) { scope.launch { c.tasks.upsert(it) }; editing = null }
    }
    creating?.let { (parent, due) ->
        TaskEditDialog(initial = null, parentId = parent, defaultDue = due, onDismiss = { creating = null }) {
            scope.launch { c.tasks.upsert(it) }; creating = null
        }
    }
}

@Composable
private fun TaskListTab(
    tasks: List<TaskEntity>,
    onToggle: (TaskEntity) -> Unit,
    onEdit: (TaskEntity) -> Unit,
    onAddSub: (TaskEntity) -> Unit,
    onOpenNote: (String) -> Unit,
    onQuickAdd: (String) -> Unit,
) {
    var quick by remember { mutableStateOf("") }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val roots = tasks.filter { it.parentId == null }
    val children = tasks.filter { it.parentId != null }.groupBy { it.parentId }
    val today = Dates.today()
    val open = roots.filter { !it.completed }
    val overdue = open.filter { it.dueAt != null && Dates.dayKey(it.dueAt) < today }
    val todayList = open.filter { it.dueAt != null && Dates.dayKey(it.dueAt) == today }
    val upcoming = open.filter { it.dueAt != null && Dates.dayKey(it.dueAt) > today }
    val noDate = open.filter { it.dueAt == null }.sortedByDescending { it.priority }
    val done = roots.filter { it.completed }.sortedByDescending { it.completedAt ?: 0 }

    val errorColor = MaterialTheme.colorScheme.error
    val primaryColor = MaterialTheme.colorScheme.primary
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            OutlinedTextField(
                value = quick, onValueChange = { quick = it },
                placeholder = { Text("Hızlı görev ekle") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (quick.isNotBlank()) { onQuickAdd(quick.trim()); quick = "" } }),
                trailingIcon = { IconButton(onClick = { if (quick.isNotBlank()) { onQuickAdd(quick.trim()); quick = "" } }) { Icon(Icons.Default.Add, "Ekle") } },
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
            val total = roots.size
            if (total > 0) {
                val pct = done.size.toFloat() / total
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("İlerleme: ${done.size}/$total tamamlandı", style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                }
            } else {
                EmptyState("Görev yok", "Hızlı ekleme alanına yazın veya + düğmesiyle tarih, öncelik ve hatırlatıcı içeren görev oluşturun.")
            }
        }
        fun section(title: String, list: List<TaskEntity>, color: Color? = null) {
            if (list.isEmpty()) return
            item(key = "s_$title") {
                Text("$title (${list.size})", style = MaterialTheme.typography.titleSmall, color = color ?: primaryColor, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
            }
            items(list, key = { it.id }) { t -> TaskRow(t, children[t.id].orEmpty(), onToggle, onEdit, onAddSub, onOpenNote) }
        }
        section("Gecikmiş", overdue, errorColor)
        section("Bugün", todayList)
        section("Yaklaşan", upcoming)
        section("Tarihsiz", noDate)
        if (done.isNotEmpty()) {
            item(key = "done_header") {
                Row(Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tamamlanan görev geçmişi (${done.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(if (showDone) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                }
            }
            if (showDone) items(done, key = { "d_" + it.id }) { t -> TaskRow(t, children[t.id].orEmpty(), onToggle, onEdit, onAddSub, onOpenNote) }
        }
    }
}

@Composable
fun TaskRow(
    t: TaskEntity,
    subtasks: List<TaskEntity>,
    onToggle: (TaskEntity) -> Unit,
    onEdit: (TaskEntity) -> Unit,
    onAddSub: ((TaskEntity) -> Unit)?,
    onOpenNote: ((String) -> Unit)?,
    indent: Int = 0,
) {
    var expanded by rememberSaveable(t.id) { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { onEdit(t) }.padding(start = (8 + indent * 24).dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(4.dp).height(32.dp).background(priorityColor(t.priority), RoundedCornerShape(2.dp)))
            Checkbox(checked = t.completed, onCheckedChange = { onToggle(t) }, modifier = Modifier.semantics { contentDescription = "Tamamlandı: ${t.title}" })
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(t.title, style = MaterialTheme.typography.bodyLarge, textDecoration = if (t.completed) TextDecoration.LineThrough else null, color = if (t.completed) cs.onSurfaceVariant else cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    t.dueAt?.let {
                        val late = !t.completed && it < System.currentTimeMillis()
                        Text(Dates.formatDateTime(it), style = MaterialTheme.typography.labelSmall, color = if (late) cs.error else cs.onSurfaceVariant)
                    }
                    if (t.reminderAt != null) Icon(Icons.Default.Alarm, "Hatırlatıcı var", Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                    if (t.repeatRule != TaskEntity.REPEAT_NONE) Icon(Icons.Default.Repeat, Dates.repeatLabel(t.repeatRule), Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                    if (subtasks.isNotEmpty()) Text("${subtasks.count { it.completed }}/${subtasks.size} alt görev", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                    if (t.completed && t.completedAt != null) Text("✓ " + Dates.relative(t.completedAt), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
            if (t.noteId != null && onOpenNote != null) IconButton(onClick = { onOpenNote(t.noteId) }) { Icon(Icons.AutoMirrored.Filled.Notes, "Bağlı notu aç") }
            if (onAddSub != null) IconButton(onClick = { expanded = !expanded }) { Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, "Alt görevler") }
        }
        if (expanded && onAddSub != null) {
            if (subtasks.isNotEmpty()) {
                LinearProgressIndicator(progress = { subtasks.count { it.completed }.toFloat() / subtasks.size }, modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp))
            }
            subtasks.forEach { s -> TaskRow(s, emptyList(), onToggle, onEdit, null, null, indent + 1) }
            TextButton(onClick = { onAddSub(t) }, modifier = Modifier.padding(start = 40.dp)) { Text("+ Alt görev ekle") }
        }
    }
}

@Composable
private fun CalendarTab(
    tasks: List<TaskEntity>,
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    onToggle: (TaskEntity) -> Unit,
    onEdit: (TaskEntity) -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val context = LocalContext.current
    val notes by remember { context.container.notes.observeActive() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var monthOffset by rememberSaveable { mutableStateOf(0) }
    val month = remember(monthOffset) {
        Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, monthOffset) }
    }
    val tasksByDay = remember(tasks) { tasks.filter { it.dueAt != null }.groupBy { Dates.dayKey(it.dueAt!!) } }
    val notesByDay = remember(notes) { notes.filter { !it.locked }.groupBy { Dates.dayKey(it.updatedAt) } }
    val cs = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthOffset-- }) { Icon(Icons.Default.ChevronLeft, "Önceki ay") }
            Text(Dates.formatMonth(month.timeInMillis), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(onClick = { monthOffset++ }) { Icon(Icons.Default.ChevronRight, "Sonraki ay") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = cs.onSurfaceVariant)
            }
        }
        val firstDow = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Pazartesi = 0
        val daysInMonth = month.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = firstDow + daysInMonth
        val rows = (cells + 6) / 7
        val today = Dates.today()
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                for (col in 0 until 7) {
                    val idx = r * 7 + col
                    val day = idx - firstDow + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (day in 1..daysInMonth) {
                            val key = month.get(Calendar.YEAR) * 10000 + (month.get(Calendar.MONTH) + 1) * 100 + day
                            val sel = key == selectedDay
                            val hasTasks = tasksByDay[key]?.any { !it.completed } == true
                            val hasNotes = notesByDay.containsKey(key)
                            Column(
                                Modifier.fillMaxSize().clip(CircleShape)
                                    .background(if (sel) cs.primary else if (key == today) cs.primaryContainer else Color.Transparent)
                                    .clickable { onSelectDay(key) }
                                    .semantics { contentDescription = "$day" + (if (hasTasks) ", görev var" else "") + (if (hasNotes) ", not var" else "") },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("$day", color = if (sel) cs.onPrimary else cs.onSurface, fontWeight = if (key == today) FontWeight.Bold else null)
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (hasTasks) Box(Modifier.size(5.dp).background(if (sel) cs.onPrimary else cs.error, CircleShape))
                                    if (hasNotes) Box(Modifier.size(5.dp).background(if (sel) cs.onPrimary else cs.primary, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
        // Günlük planlayıcı
        val dayMillis = Dates.dayKeyToMillis(selectedDay)
        Text(Dates.formatWeekday(dayMillis), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
        val dayTasks = tasksByDay[selectedDay].orEmpty().sortedBy { it.dueAt }
        if (dayTasks.isEmpty()) Text("Bu gün için görev yok.", color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        dayTasks.forEach { t -> TaskRow(t, emptyList(), onToggle, onEdit, null, onOpenNote) }
        val dayNotes = notesByDay[selectedDay].orEmpty()
        if (dayNotes.isNotEmpty()) {
            Text("Bu gün düzenlenen notlar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
            dayNotes.forEach { n -> NoteLine(n) { onOpenNote(n.id) } }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun NoteLine(n: NoteEntity, onClick: () -> Unit) {
    Text(
        n.title.ifBlank { n.plainText.lineSequence().firstOrNull().orEmpty().ifBlank { "Başlıksız not" } },
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun WeekTab(tasks: List<TaskEntity>, selectedDay: Int, onSelectDay: (Int) -> Unit, onToggle: (TaskEntity) -> Unit, onEdit: (TaskEntity) -> Unit) {
    // Haftanın pazartesisi
    val cal = Calendar.getInstance().apply { timeInMillis = Dates.dayKeyToMillis(selectedDay) }
    val dow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val monday = Dates.addDays(selectedDay, -dow)
    val tasksByDay = remember(tasks) { tasks.filter { it.dueAt != null }.groupBy { Dates.dayKey(it.dueAt!!) } }
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSelectDay(Dates.addDays(selectedDay, -7)) }) { Icon(Icons.Default.ChevronLeft, "Önceki hafta") }
                Text("${Dates.formatDate(Dates.dayKeyToMillis(monday))} – ${Dates.formatDate(Dates.dayKeyToMillis(Dates.addDays(monday, 6)))}", modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { onSelectDay(Dates.addDays(selectedDay, 7)) }) { Icon(Icons.Default.ChevronRight, "Sonraki hafta") }
            }
        }
        for (i in 0..6) {
            val key = Dates.addDays(monday, i)
            val list = tasksByDay[key].orEmpty().sortedBy { it.dueAt }
            item(key = "w_$key") {
                Surface(
                    color = if (key == Dates.today()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(Dates.formatWeekday(Dates.dayKeyToMillis(key)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        if (list.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
                        list.forEach { t -> TaskRow(t, emptyList(), onToggle, onEdit, null, null) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KanbanTab(tasks: List<TaskEntity>, onEdit: (TaskEntity) -> Unit, onMove: (TaskEntity, String) -> Unit) {
    val columns = listOf(TaskEntity.STATUS_TODO to "Yapılacak", TaskEntity.STATUS_DOING to "Devam ediyor", TaskEntity.STATUS_DONE to "Tamamlandı")
    Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        columns.forEachIndexed { ci, (status, label) ->
            val list = tasks.filter { it.status == status }
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.width(280.dp).fillMaxSize()) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
                    Text("$label (${list.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(6.dp))
                    list.forEach { t ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onEdit(t) }) {
                            Column(Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).background(priorityColor(t.priority), CircleShape))
                                    Text(t.title, modifier = Modifier.padding(start = 6.dp).weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                                t.dueAt?.let { Text(Dates.formatDateTime(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Row {
                                    if (ci > 0) IconButton(onClick = { onMove(t, columns[ci - 1].first) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "${columns[ci - 1].second} sütununa taşı") }
                                    Spacer(Modifier.weight(1f))
                                    if (ci < columns.lastIndex) IconButton(onClick = { onMove(t, columns[ci + 1].first) }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "${columns[ci + 1].second} sütununa taşı") }
                                }
                            }
                        }
                    }
                    if (list.isEmpty()) Text("Boş", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(6.dp))
                }
            }
        }
    }
}

@Composable
private fun HabitsTab() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val today = Dates.today()
    val from = Dates.addDays(today, -60)
    val habits by remember { c.tasks.observeHabits() }.collectAsStateWithLifecycle(initialValue = emptyList<HabitEntity>())
    val checks by remember { c.tasks.observeHabitChecks(from) }.collectAsStateWithLifecycle(initialValue = emptyList<HabitCheckEntity>())
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<HabitEntity?>(null) }
    val days = (6 downTo 0).map { Dates.addDays(today, -it) }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Son 7 gün", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { adding = true }) { Text("+ Alışkanlık") }
            }
            if (habits.isEmpty()) EmptyState("Alışkanlık yok", "Su içmek, okumak veya yürüyüş gibi günlük alışkanlıkları ekleyip işaretleyin.")
        }
        items(habits, key = { it.id }) { h ->
            val set = checks.filter { it.habitId == h.id }.map { it.day }.toSet()
            var streak = 0
            var d = if (today in set) today else Dates.addDays(today, -1)
            while (d in set) { streak++; d = Dates.addDays(d, -1) }
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(h.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("🔥 $streak gün", style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = { deleting = h }) { Icon(Icons.Default.Delete, "Alışkanlığı sil") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        days.forEach { day ->
                            val checked = day in set
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(Dates.shortWeekday(Dates.dayKeyToMillis(day)), style = MaterialTheme.typography.labelSmall)
                                Checkbox(checked, { v -> scope.launch { c.tasks.toggleHabit(h.id, day, v) } }, modifier = Modifier.semantics { contentDescription = "${h.name} ${Dates.formatDate(Dates.dayKeyToMillis(day))}" })
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) TextInputDialog("Yeni alışkanlık", label = "Ad", onDismiss = { adding = false }) { scope.launch { c.tasks.addHabit(it) }; adding = false }
    deleting?.let { h ->
        ConfirmDialog("Alışkanlığı sil", "\"${h.name}\" ve tüm işaretleri silinecek.", "Sil", destructive = true, onDismiss = { deleting = null }) {
            scope.launch { c.tasks.deleteHabit(h.id) }; deleting = null
        }
    }
}
