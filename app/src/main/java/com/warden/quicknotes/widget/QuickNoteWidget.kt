package com.warden.quicknotes.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.warden.quicknotes.R
import com.warden.quicknotes.fastnote.FastNoteLauncher
import com.warden.quicknotes.ui.MainActivity

/** Ana ekran hızlı not widget'ı: dokununca Fast Note açılır. Not içeriği widget'ta gösterilmez. */
class QuickNoteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val fast = PendingIntent.getActivity(
            context, 10, FastNoteLauncher.intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context, 11, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_note).apply {
                setOnClickPendingIntent(R.id.widget_fast_note, fast)
                setOnClickPendingIntent(R.id.widget_open_app, open)
            }
            manager.updateAppWidget(id, views)
        }
    }
}
