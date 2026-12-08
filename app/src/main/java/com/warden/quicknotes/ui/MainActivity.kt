package com.warden.quicknotes.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.fastnote.FastNoteLauncher
import com.warden.quicknotes.ui.editor.EditorScreen
import com.warden.quicknotes.ui.editor.EditorViewModel
import com.warden.quicknotes.ui.library.ArchiveScreen
import com.warden.quicknotes.ui.library.GraphScreen
import com.warden.quicknotes.ui.library.LibraryScreen
import com.warden.quicknotes.ui.library.TemplatesScreen
import com.warden.quicknotes.ui.library.TrashScreen
import com.warden.quicknotes.ui.notes.NotesScreen
import com.warden.quicknotes.ui.notes.NotesViewModel
import com.warden.quicknotes.ui.security.LockScreen
import com.warden.quicknotes.ui.settings.SettingsScreen
import com.warden.quicknotes.ui.tasks.PlanningScreen
import com.warden.quicknotes.ui.theme.WardenTheme
import kotlinx.coroutines.launch

/** Yeni not için tek seferlik başlangıç içeriği (paylaşım menüsü, hazır şablon). */
class MainViewModel : ViewModel() {
    var pendingNew: Pair<String, String>? = null
    var pendingIntent by mutableStateOf<Intent?>(null)
}

class MainActivity : FragmentActivity() {
    private val mainVm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) mainVm.pendingIntent = intent
        setContent {
            val loaded by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val settings = loaded
            if (settings == null) {
                // Ayarlar yüklenmeden içerik gösterilmez (kilit ekranı atlanmasın).
                Surface(Modifier.fillMaxSize()) {}
                return@setContent
            }
            LaunchedEffect(settings.secureScreen) {
                if (settings.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            WardenTheme(settings) {
                val unlocked by container.lock.unlocked.collectAsStateWithLifecycle()
                if (settings.lockEnabled && !unlocked) {
                    LockScreen(onUnlocked = { container.lock.markUnlocked() })
                } else {
                    AppNav(settings, mainVm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mainVm.pendingIntent = intent
    }

    companion object {
        const val ACTION_OPEN_NOTE = "com.warden.quicknotes.OPEN_NOTE"
        const val ACTION_OPEN_TASKS = "com.warden.quicknotes.OPEN_TASKS"
        const val ACTION_NEW_NOTE = "com.warden.quicknotes.NEW_NOTE"
        const val ACTION_SEARCH = "com.warden.quicknotes.SEARCH"
        const val EXTRA_NOTE_ID = "noteId"
    }
}

private object Routes {
    const val HOME = "home"
    const val EDITOR = "editor?id={id}&folder={folder}&template={template}&pending={pending}"
    const val ARCHIVE = "archive"
    const val TRASH = "trash"
    const val TEMPLATES = "templates"
    const val GRAPH = "graph"

    fun editor(id: String? = null, folder: String? = null, template: String? = null, pending: Boolean = false): String =
        "editor?id=${id ?: ""}&folder=${folder ?: ""}&template=${template ?: ""}&pending=$pending"
}

@Composable
private fun AppNav(settings: AppSettings, mainVm: MainViewModel) {
    val nav = rememberNavController()
    val notesVm: NotesViewModel = viewModel()
    var tab by rememberSaveable { mutableStateOf(0) }
    var focusSearch by rememberSaveable { mutableStateOf(false) }
    var planningTab by rememberSaveable { mutableStateOf(0) }
    val motion = !settings.reduceMotion

    // Dış istekler: paylaşım, kısayollar, Fast Note'tan "ana uygulamada aç", bildirimler
    LaunchedEffect(mainVm.pendingIntent) {
        val i = mainVm.pendingIntent ?: return@LaunchedEffect
        mainVm.pendingIntent = null
        when (i.action) {
            Intent.ACTION_SEND -> {
                val text = i.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val subject = i.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
                if (text.isNotBlank() || subject.isNotBlank()) {
                    mainVm.pendingNew = subject to text
                    nav.navigate(Routes.editor(pending = true))
                }
            }
            MainActivity.ACTION_OPEN_NOTE -> {
                val id = i.getStringExtra(MainActivity.EXTRA_NOTE_ID)
                nav.navigate(Routes.editor(id = id))
            }
            MainActivity.ACTION_NEW_NOTE -> nav.navigate(Routes.editor())
            MainActivity.ACTION_SEARCH -> { tab = 0; focusSearch = true }
            MainActivity.ACTION_OPEN_TASKS -> { tab = 2; planningTab = 0 }
            "android.service.quicksettings.action.QS_TILE_PREFERENCES" -> tab = 3
        }
    }

    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { if (motion) fadeIn() else EnterTransition.None },
        exitTransition = { if (motion) fadeOut() else ExitTransition.None },
        popEnterTransition = { if (motion) fadeIn() else EnterTransition.None },
        popExitTransition = { if (motion) fadeOut() else ExitTransition.None },
    ) {
        composable(Routes.HOME) {
            HomeScaffold(
                tab = tab,
                onTab = { tab = it },
                settings = settings,
                notesVm = notesVm,
                focusSearch = focusSearch,
                planningTab = planningTab,
                nav = nav,
                onConsumedSearch = { focusSearch = false },
            )
        }
        composable(
            Routes.EDITOR,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType; defaultValue = "" },
                navArgument("folder") { type = NavType.StringType; defaultValue = "" },
                navArgument("template") { type = NavType.StringType; defaultValue = "" },
                navArgument("pending") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val vm: EditorViewModel = viewModel()
            val args = entry.arguments
            val id = args?.getString("id")?.ifBlank { null }
            val folder = args?.getString("folder")?.ifBlank { null }
            val template = args?.getString("template")?.ifBlank { null }
            val pending = args?.getBoolean("pending") == true
            if (!vm.initialized) {
                val pn = if (pending) mainVm.pendingNew.also { mainVm.pendingNew = null } else null
                if (pn != null) {
                    vm.initialized = true
                    vm.editor.startNew(folder, pn.first, pn.second)
                } else vm.init(id, folder, template, null)
            }
            EditorScreen(
                vm = vm,
                settings = settings,
                onBack = { nav.popBackStack() },
                onOpenNote = { other -> nav.navigate(Routes.editor(id = other)) },
            )
        }
        composable(Routes.ARCHIVE) { ArchiveScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.editor(id = it)) }) }
        composable(Routes.TRASH) { TrashScreen(onBack = { nav.popBackStack() }, trashDays = settings.trashDays) }
        composable(Routes.TEMPLATES) {
            TemplatesScreen(
                onBack = { nav.popBackStack() },
                onUseTemplate = { tplId, builtIn ->
                    if (builtIn != null) {
                        mainVm.pendingNew = "" to builtIn.content
                        nav.navigate(Routes.editor(pending = true)) { popUpTo(Routes.TEMPLATES) { inclusive = true } }
                    } else {
                        nav.navigate(Routes.editor(template = tplId)) { popUpTo(Routes.TEMPLATES) { inclusive = true } }
                    }
                },
                onEdit = { nav.navigate(Routes.editor(id = it)) },
            )
        }
        composable(Routes.GRAPH) { GraphScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.editor(id = it)) }) }
    }
}

@Composable
private fun HomeScaffold(
    tab: Int,
    onTab: (Int) -> Unit,
    settings: AppSettings,
    notesVm: NotesViewModel,
    focusSearch: Boolean,
    planningTab: Int,
    nav: NavHostController,
    onConsumedSearch: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == 0, { onTab(0) }, { Icon(Icons.AutoMirrored.Filled.Notes, null) }, label = { Text("Notlar") })
                NavigationBarItem(tab == 1, { onTab(1) }, { Icon(Icons.Default.Folder, null) }, label = { Text("Klasörler") })
                NavigationBarItem(tab == 2, { onTab(2) }, { Icon(Icons.Default.CalendarMonth, null) }, label = { Text("Planlama") })
                NavigationBarItem(tab == 3, { onTab(3) }, { Icon(Icons.Default.Settings, null) }, label = { Text("Ayarlar") })
            }
        },
    ) { padding ->
        Box(Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding).fillMaxSize()) {
            when (tab) {
                0 -> {
                    NotesScreen(
                        vm = notesVm,
                        settings = settings,
                        focusSearch = focusSearch,
                        onOpenNote = { nav.navigate(Routes.editor(id = it)) },
                        onNewNote = { folder -> nav.navigate(Routes.editor(folder = folder)) },
                        onTemplates = { nav.navigate(Routes.TEMPLATES) },
                    )
                    if (focusSearch) LaunchedEffect(Unit) { onConsumedSearch() }
                }
                1 -> LibraryScreen(
                    notesVm = notesVm,
                    workMode = settings.workMode,
                    onShowNotes = { onTab(0) },
                    onArchive = { nav.navigate(Routes.ARCHIVE) },
                    onTrash = { nav.navigate(Routes.TRASH) },
                    onTemplates = { nav.navigate(Routes.TEMPLATES) },
                    onGraph = { nav.navigate(Routes.GRAPH) },
                )
                2 -> PlanningScreen(initialTab = planningTab, onOpenNote = { nav.navigate(Routes.editor(id = it)) })
                3 -> SettingsScreen(settings)
            }
        }
    }

    if (!settings.onboardingDone) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Warden Quick_Notes'a hoş geldiniz") },
            text = {
                Column {
                    Text("Uygulamayı değil, notunu aç.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "\nFast Note ile yaptığınız işi bırakmadan not alırsınız: hızlı ayarlar paneline \"Fast Note\" kutucuğunu ekleyin, dokunun, yazın ve kapatın. " +
                            "Özel bir izin (diğer uygulamaların üzerinde gösterme) gerekmez.\n\nNotlarınız yalnızca bu cihazda saklanır; hesap veya internet gerekmez."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { context.container.settings.update { it.copy(onboardingDone = true) } }
                    if (Build.VERSION.SDK_INT >= 33) FastNoteLauncher.requestAddTile(context) {}
                    else Toast.makeText(context, "Hızlı ayarları düzenleyip Fast Note kutucuğunu ekleyin", Toast.LENGTH_LONG).show()
                }) { Text("Kutucuğu ekle") }
            },
            dismissButton = {
                TextButton(onClick = { scope.launch { context.container.settings.update { it.copy(onboardingDone = true) } } }) { Text("Daha sonra") }
            },
        )
    }
}
