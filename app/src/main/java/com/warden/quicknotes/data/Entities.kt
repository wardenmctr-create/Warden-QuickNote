package com.warden.quicknotes.data

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Entity(
    tableName = "notes",
    indices = [Index("folderId"), Index("updatedAt"), Index("deletedAt")]
)
data class NoteEntity(
    @PrimaryKey val id: String = newId(),
    val title: String = "",
    /** Kaynak içerik. Biçim [contentFormat] ile belirtilir (şimdilik "markdown"). */
    val content: String = "",
    val contentFormat: String = FORMAT_MARKDOWN,
    /** Arama indeksi için türetilmiş düz metin. Kaynak biçim değildir. */
    val plainText: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val folderId: String? = null,
    val color: Int = 0,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val archived: Boolean = false,
    val deletedAt: Long? = null,
    /** Erişim kilidi: içerik önizlemede gösterilmez, açmak için doğrulama gerekir. */
    val locked: Boolean = false,
    val readOnly: Boolean = false,
    val isTemplate: Boolean = false,
    val contextLabel: String = "",
    val sortOrder: Long = 0,
    /** Her başarılı kayıtta artar. Eski bir kopyanın yeni içeriği ezmesini engeller. */
    val revision: Long = 0,
) {
    companion object {
        const val FORMAT_MARKDOWN = "markdown"
    }
}

@Fts4(contentEntity = NoteEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "notes_fts")
data class NoteFts(
    val title: String,
    val plainText: String,
)

@Entity(tableName = "folders", indices = [Index("parentId")])
data class FolderEntity(
    @PrimaryKey val id: String = newId(),
    val parentId: String? = null,
    val name: String,
    val color: Int = 0,
    val icon: String = "",
    val sortOrder: Long = 0,
    /** Defter olarak gösterilsin mi (kapak rengiyle). */
    val notebook: Boolean = false,
)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val parentId: String? = null,
    val color: Int = 0,
)

@Entity(tableName = "note_tags", primaryKeys = ["noteId", "tagId"], indices = [Index("tagId")])
data class NoteTagCrossRef(
    val noteId: String,
    val tagId: String,
)

@Entity(tableName = "attachments", indices = [Index("noteId")])
data class AttachmentEntity(
    @PrimaryKey val id: String = newId(),
    val noteId: String,
    val mimeType: String,
    val fileName: String,
    /** filesDir/attachments altındaki dosya adı. Büyük BLOB veri tabanına yazılmaz. */
    val storageKey: String,
    val size: Long,
    val checksum: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "note_revisions", indices = [Index("noteId")])
data class NoteRevisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: String,
    val revision: Long,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "note_links", primaryKeys = ["sourceNoteId", "targetNoteId"], indices = [Index("targetNoteId")])
data class NoteLinkEntity(
    val sourceNoteId: String,
    val targetNoteId: String,
)

@Entity(tableName = "tasks", indices = [Index("noteId"), Index("parentId"), Index("dueAt")])
data class TaskEntity(
    @PrimaryKey val id: String = newId(),
    val noteId: String? = null,
    val parentId: String? = null,
    val title: String,
    val details: String = "",
    val status: String = STATUS_TODO,
    val completedAt: Long? = null,
    /** 0 = yok, 1 = düşük, 2 = orta, 3 = yüksek */
    val priority: Int = 0,
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    val repeatRule: String = REPEAT_NONE,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Long = 0,
) {
    val completed: Boolean get() = status == STATUS_DONE

    companion object {
        const val STATUS_TODO = "TODO"
        const val STATUS_DOING = "DOING"
        const val STATUS_DONE = "DONE"
        const val REPEAT_NONE = "NONE"
        const val REPEAT_DAILY = "DAILY"
        const val REPEAT_WEEKLY = "WEEKLY"
        const val REPEAT_MONTHLY = "MONTHLY"
    }
}

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val archived: Boolean = false,
)

@Entity(tableName = "habit_checks", primaryKeys = ["habitId", "day"])
data class HabitCheckEntity(
    val habitId: String,
    /** Yerel tarih, yyyyMMdd biçiminde tamsayı. */
    val day: Int,
)

@Entity(tableName = "saved_searches")
data class SavedSearchEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val query: String,
    val tagId: String? = null,
    val folderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Liste ekranları için hafif projeksiyon. */
data class NoteWithTags(
    val note: NoteEntity,
    val tags: List<TagEntity>,
    val attachmentCount: Int,
    val openTasks: Int,
    val doneTasks: Int,
)
