package com.warden.quicknotes.fastnote

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.DraftStore
import com.warden.quicknotes.ui.MainActivity
import com.warden.quicknotes.ui.editor.NoteEditorController
import com.warden.quicknotes.ui.editor.SaveStatus
import com.warden.quicknotes.ui.theme.WardenTheme
import kotlinx.coroutines.launch

class FastNoteViewModel(app: Application) : AndroidViewModel(app) {
    val c = app.container
    val editor = NoteEditorController(c, DraftStore.SLOT_FAST_NOTE, viewModelScope)
    var recovered by mutableStateOf(false)
    var closeProblem by mutableStateOf<SaveStatus?>(null)
    var showPicker by mutableStateOf(false)
    var closing by mutableStateOf(false)

    init {
        viewModelScope.launch { recovered = editor.recoverDraft() }
    }
}

/**
 * Fast Note penceresi. Overlay izni gerektirmez: saydam bir Activity, önceki uygulamanın üzerinde
 * küçük bir not penceresi çizer. Önceki uygulama arka planda görünür ancak odak bu penceredir.
 * Kapatınca görev kaldırılır ve kullanıcı önceki uygulamaya döner.
 */
class FastNoteActivity : FragmentActivity() {
    private val vm: FastNoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            if (container.settings.current().secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vm.showPicker) vm.showPicker = false else closeSafely()
            }
        })
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            WardenTheme(settings) {
                FastNoteScreen(
                    vm = vm,
                    settings = settings,
                    inMultiWindow = isInMultiWindowMode,
                    onClose = ::closeSafely,
                    onForceClose = ::forceClose,
                    onOpenInApp = ::openInApp,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Kutucuğa art arda dokunma: ikinci pencere veya yeni boş not oluşturulmaz, mevcut taslak sürer.
        setIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        // Uygulama değiştirildiğinde bekleyen kayıt tamamlanır (süreç öldürülürse taslak günlüğü korur).
        if (!vm.closing) container.appScope.launch { vm.editor.flush() }
    }

    private fun closeSafely() {
        if (vm.closing) return
        vm.closing = true
        lifecycleScope.launch {
            val st = vm.editor.flush()
            if (st is SaveStatus.Failed || st is SaveStatus.Conflict) {
                // Kayıt başarısız: kapatma başarı gibi gösterilmez, içerik korunur.
                vm.closing = false
                vm.closeProblem = st
                return@launch
            }
            if (!vm.editor.isNew) container.notes.snapshotNow(vm.editor.noteId)
            finishAndRemoveTask()
        }
    }

    private fun forceClose() {
        vm.closing = true
        finishAndRemoveTask()
    }

    private fun openInApp() {
        if (vm.closing) return
        vm.closing = true
        lifecycleScope.launch {
            val st = vm.editor.flush()
            if (st is SaveStatus.Failed || st is SaveStatus.Conflict) {
                vm.closing = false
                vm.closeProblem = st
                return@launch
            }
            val i = Intent(this@FastNoteActivity, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_NOTE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!vm.editor.isNew) i.putExtra(MainActivity.EXTRA_NOTE_ID, vm.editor.noteId)
            startActivity(i)
            finishAndRemoveTask()
        }
    }
}
