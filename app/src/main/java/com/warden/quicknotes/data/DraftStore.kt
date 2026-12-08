package com.warden.quicknotes.data

import android.content.Context

/**
 * Kurtarma günlüğü. Her düzenlemede taslak küçük bir dosyaya yazılır; veri tabanına başarıyla
 * kaydedildiğinde temizlenir. Süreç kayıt tamamlanmadan öldürülürse bir sonraki açılışta
 * taslak geri getirilir. Her düzenleyici (Fast Note / ana editör) kendi yuvasını kullanır.
 */
class DraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("draft_journal", Context.MODE_PRIVATE)

    data class Draft(
        val noteId: String,
        val title: String,
        val content: String,
        val baseRevision: Long,
        val isNew: Boolean,
        val savedAt: Long,
    )

    fun write(slot: String, draft: Draft) {
        prefs.edit()
            .putString("$slot.id", draft.noteId)
            .putString("$slot.title", draft.title)
            .putString("$slot.content", draft.content)
            .putLong("$slot.rev", draft.baseRevision)
            .putBoolean("$slot.new", draft.isNew)
            .putLong("$slot.at", draft.savedAt)
            .apply()
    }

    fun read(slot: String): Draft? {
        val id = prefs.getString("$slot.id", null) ?: return null
        return Draft(
            noteId = id,
            title = prefs.getString("$slot.title", "") ?: "",
            content = prefs.getString("$slot.content", "") ?: "",
            baseRevision = prefs.getLong("$slot.rev", 0),
            isNew = prefs.getBoolean("$slot.new", false),
            savedAt = prefs.getLong("$slot.at", 0),
        )
    }

    fun clear(slot: String, noteId: String? = null) {
        if (noteId != null && prefs.getString("$slot.id", null) != noteId) return
        prefs.edit()
            .remove("$slot.id").remove("$slot.title").remove("$slot.content")
            .remove("$slot.rev").remove("$slot.new").remove("$slot.at")
            .apply()
    }

    companion object {
        const val SLOT_FAST_NOTE = "fastnote"
        const val SLOT_EDITOR = "editor"
    }
}
