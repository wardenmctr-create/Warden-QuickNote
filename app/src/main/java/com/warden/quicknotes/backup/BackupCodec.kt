package com.warden.quicknotes.backup

import com.warden.quicknotes.data.AttachmentEntity
import com.warden.quicknotes.data.FolderEntity
import com.warden.quicknotes.data.HabitCheckEntity
import com.warden.quicknotes.data.HabitEntity
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.data.NoteRevisionEntity
import com.warden.quicknotes.data.NoteTagCrossRef
import com.warden.quicknotes.data.SavedSearchEntity
import com.warden.quicknotes.data.TagEntity
import com.warden.quicknotes.data.TaskEntity
import org.json.JSONArray
import org.json.JSONObject

/** Yedek içeriği: okunabilir, taşınabilir JSON. */
data class BackupData(
    val notes: List<NoteEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val noteTags: List<NoteTagCrossRef> = emptyList(),
    val attachments: List<AttachmentEntity> = emptyList(),
    val revisions: List<NoteRevisionEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val habits: List<HabitEntity> = emptyList(),
    val habitChecks: List<HabitCheckEntity> = emptyList(),
    val savedSearches: List<SavedSearchEntity> = emptyList(),
)

object BackupCodec {
    const val FORMAT = "warden-quick-notes-backup"
    const val SCHEMA = 1

    fun encode(d: BackupData): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("schema", SCHEMA)
        root.put("notes", JSONArray(d.notes.map { n ->
            JSONObject().apply {
                put("id", n.id); put("title", n.title); put("content", n.content); put("contentFormat", n.contentFormat)
                put("createdAt", n.createdAt); put("updatedAt", n.updatedAt); putOpt("folderId", n.folderId)
                put("color", n.color); put("pinned", n.pinned); put("favorite", n.favorite); put("archived", n.archived)
                putOpt("deletedAt", n.deletedAt); put("locked", n.locked); put("readOnly", n.readOnly)
                put("isTemplate", n.isTemplate); put("contextLabel", n.contextLabel); put("sortOrder", n.sortOrder); put("revision", n.revision)
            }
        }))
        root.put("folders", JSONArray(d.folders.map { f ->
            JSONObject().apply {
                put("id", f.id); putOpt("parentId", f.parentId); put("name", f.name); put("color", f.color)
                put("icon", f.icon); put("sortOrder", f.sortOrder); put("notebook", f.notebook)
            }
        }))
        root.put("tags", JSONArray(d.tags.map { t ->
            JSONObject().apply { put("id", t.id); put("name", t.name); putOpt("parentId", t.parentId); put("color", t.color) }
        }))
        root.put("noteTags", JSONArray(d.noteTags.map { JSONObject().apply { put("noteId", it.noteId); put("tagId", it.tagId) } }))
        root.put("attachments", JSONArray(d.attachments.map { a ->
            JSONObject().apply {
                put("id", a.id); put("noteId", a.noteId); put("mimeType", a.mimeType); put("fileName", a.fileName)
                put("storageKey", a.storageKey); put("size", a.size); put("checksum", a.checksum); put("createdAt", a.createdAt)
            }
        }))
        root.put("revisions", JSONArray(d.revisions.map { r ->
            JSONObject().apply {
                put("noteId", r.noteId); put("revision", r.revision); put("title", r.title); put("content", r.content); put("createdAt", r.createdAt)
            }
        }))
        root.put("tasks", JSONArray(d.tasks.map { t ->
            JSONObject().apply {
                put("id", t.id); putOpt("noteId", t.noteId); putOpt("parentId", t.parentId); put("title", t.title)
                put("details", t.details); put("status", t.status); putOpt("completedAt", t.completedAt); put("priority", t.priority)
                putOpt("dueAt", t.dueAt); putOpt("reminderAt", t.reminderAt); put("repeatRule", t.repeatRule)
                put("createdAt", t.createdAt); put("sortOrder", t.sortOrder)
            }
        }))
        root.put("habits", JSONArray(d.habits.map { h ->
            JSONObject().apply { put("id", h.id); put("name", h.name); put("createdAt", h.createdAt); put("archived", h.archived) }
        }))
        root.put("habitChecks", JSONArray(d.habitChecks.map { JSONObject().apply { put("habitId", it.habitId); put("day", it.day) } }))
        root.put("savedSearches", JSONArray(d.savedSearches.map { s ->
            JSONObject().apply {
                put("id", s.id); put("name", s.name); put("query", s.query); putOpt("tagId", s.tagId); putOpt("folderId", s.folderId); put("createdAt", s.createdAt)
            }
        }))
        return root.toString()
    }

    fun decode(json: String): BackupData {
        val root = JSONObject(json)
        require(root.optString("format") == FORMAT) { "Bu bir Warden Quick_Notes yedeği değil" }
        require(root.optInt("schema") <= SCHEMA) { "Yedek, uygulamanın bu sürümünden daha yeni" }
        fun arr(name: String) = root.optJSONArray(name) ?: JSONArray()
        fun <T> JSONArray.map(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }
        fun JSONObject.str(k: String): String? = if (isNull(k) || !has(k)) null else getString(k)
        fun JSONObject.lng(k: String): Long? = if (isNull(k) || !has(k)) null else getLong(k)

        return BackupData(
            notes = arr("notes").map { o ->
                NoteEntity(
                    id = o.getString("id"), title = o.optString("title"), content = o.optString("content"),
                    contentFormat = o.optString("contentFormat", NoteEntity.FORMAT_MARKDOWN),
                    plainText = "", createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"),
                    folderId = o.str("folderId"), color = o.optInt("color"), pinned = o.optBoolean("pinned"),
                    favorite = o.optBoolean("favorite"), archived = o.optBoolean("archived"), deletedAt = o.lng("deletedAt"),
                    locked = o.optBoolean("locked"), readOnly = o.optBoolean("readOnly"), isTemplate = o.optBoolean("isTemplate"),
                    contextLabel = o.optString("contextLabel"), sortOrder = o.optLong("sortOrder"), revision = o.optLong("revision"),
                )
            },
            folders = arr("folders").map { o ->
                FolderEntity(o.getString("id"), o.str("parentId"), o.getString("name"), o.optInt("color"), o.optString("icon"), o.optLong("sortOrder"), o.optBoolean("notebook"))
            },
            tags = arr("tags").map { o -> TagEntity(o.getString("id"), o.getString("name"), o.str("parentId"), o.optInt("color")) },
            noteTags = arr("noteTags").map { o -> NoteTagCrossRef(o.getString("noteId"), o.getString("tagId")) },
            attachments = arr("attachments").map { o ->
                AttachmentEntity(o.getString("id"), o.getString("noteId"), o.optString("mimeType"), o.optString("fileName"), o.getString("storageKey"), o.optLong("size"), o.optString("checksum"), o.optLong("createdAt"))
            },
            revisions = arr("revisions").map { o ->
                NoteRevisionEntity(0, o.getString("noteId"), o.optLong("revision"), o.optString("title"), o.optString("content"), o.optLong("createdAt"))
            },
            tasks = arr("tasks").map { o ->
                TaskEntity(
                    id = o.getString("id"), noteId = o.str("noteId"), parentId = o.str("parentId"), title = o.optString("title"),
                    details = o.optString("details"), status = o.optString("status", TaskEntity.STATUS_TODO), completedAt = o.lng("completedAt"),
                    priority = o.optInt("priority"), dueAt = o.lng("dueAt"), reminderAt = o.lng("reminderAt"),
                    repeatRule = o.optString("repeatRule", TaskEntity.REPEAT_NONE), createdAt = o.optLong("createdAt"), sortOrder = o.optLong("sortOrder"),
                )
            },
            habits = arr("habits").map { o -> HabitEntity(o.getString("id"), o.getString("name"), o.optLong("createdAt"), o.optBoolean("archived")) },
            habitChecks = arr("habitChecks").map { o -> HabitCheckEntity(o.getString("habitId"), o.getInt("day")) },
            savedSearches = arr("savedSearches").map { o ->
                SavedSearchEntity(o.getString("id"), o.getString("name"), o.optString("query"), o.str("tagId"), o.str("folderId"), o.optLong("createdAt"))
            },
        )
    }
}
