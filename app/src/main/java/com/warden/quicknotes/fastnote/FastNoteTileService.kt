package com.warden.quicknotes.fastnote

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.warden.quicknotes.R
import com.warden.quicknotes.container
import com.warden.quicknotes.data.FastNoteMethod
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** Hızlı ayarlar paneli kutucuğu (API 24+). Ana not listesini açmadan Fast Note'u açar. */
class FastNoteTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = getString(R.string.fast_note)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) subtitle = "Yeni not"
            icon = Icon.createWithResource(this@FastNoteTileService, R.drawable.ic_tile_fastnote)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        // Kilitli ekranda önce cihaz doğrulaması istenir; özel notlar kilit ekranında gösterilmez.
        if (isLocked) unlockAndRun { launchFastNote() } else launchFastNote()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchFastNote() {
        val intent = FastNoteLauncher.intent(this)
        val options = FastNoteLauncher.options(this)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, options)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

object FastNoteLauncher {
    fun intent(context: Context): Intent =
        Intent(context, FastNoteActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun freeformSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)

    /**
     * Serbest pencere seçiliyse ve cihaz bildiriyorsa başlangıç sınırları verilir. Sistem bunu yok
     * sayabilir; bu durumda Activity normal saydam diyalog düzenine döner (kullanıcı boş ekranla
     * bırakılmaz).
     */
    fun options(context: Context): Bundle? {
        val method = runBlocking { withTimeoutOrNull(300) { context.container.settings.current().fastNoteMethod } } ?: FastNoteMethod.DIALOG
        if (method != FastNoteMethod.FREEFORM || !freeformSupported(context)) return null
        val dm = context.resources.displayMetrics
        val w = (dm.widthPixels * 0.9f).roundToInt()
        val h = (w * 5f / 3f).roundToInt().coerceAtMost((dm.heightPixels * 0.85f).roundToInt())
        val left = (dm.widthPixels - w) / 2
        val top = (dm.heightPixels * 0.06f).roundToInt()
        return ActivityOptions.makeBasic().setLaunchBounds(Rect(left, top, left + w, top + h)).toBundle()
    }

    fun launch(context: Context) {
        context.startActivity(intent(context), options(context))
    }

    /** Android 13+: kullanıcıdan kutucuğu hızlı ayarlara eklemesi istenir (onaysız eklenmez). */
    @RequiresApi(33)
    fun requestAddTile(context: Context, onResult: (Int) -> Unit) {
        val sbm = context.getSystemService(StatusBarManager::class.java)
        sbm.requestAddTileService(
            ComponentName(context, FastNoteTileService::class.java),
            context.getString(R.string.fast_note),
            Icon.createWithResource(context, R.drawable.ic_tile_fastnote),
            context.mainExecutor,
        ) { onResult(it) }
    }
}
