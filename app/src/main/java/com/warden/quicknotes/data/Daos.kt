package com.warden.quicknotes.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archived = 0 AND isTemplate = 0")
    fun observeActive(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archived = 1 AND isTemplate = 0 ORDER BY updatedAt DESC")
    fun observeArchived(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isTemplate = 1 ORDER BY title")
    fun observeTemplates(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND isTemplate = 0 ORDER BY pinned DESC, updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observe(id: String): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE id IN (:ids)")
    suspend fun getMany(ids: List<String>): List<NoteEntity>

    @Query("SELECT * FROM notes")
    suspend fun all(): List<NoteEntity>

    @Query("SELECT id, title FROM notes WHERE deletedAt IS NULL AND isTemplate = 0 ORDER BY title")
    fun observeTitles(): Flow<List<NoteTitle>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(note: NoteEntity)

    @Upsert
    suspend fun upsert(note: NoteEntity)

    @Upsert
    suspend fun upsertAll(notes: List<NoteEntity>)

    /** Yalnızca beklenen revizyon eşleşirse günceller. Etkilenen satır sayısını döner. */
    @Query(
        """UPDATE notes SET title = :title, content = :content, plainText = :plainText,
           updatedAt = :updatedAt, revision = revision + 1
           WHERE id = :id AND revision = :expectedRevision"""
    )
    suspend fun updateContentIfRevision(
        id: String, title: String, content: String, plainText: String,
        updatedAt: Long, expectedRevision: Long,
    ): Int

    @Query("UPDATE notes SET pinned = :value, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setPinned(ids: List<String>, value: Boolean, now: Long)

    @Query("UPDATE notes SET favorite = :value WHERE id IN (:ids)")
    suspend fun setFavorite(ids: List<String>, value: Boolean)

    @Query("UPDATE notes SET archived = :value, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setArchived(ids: List<String>, value: Boolean, now: Long)

    @Query("UPDATE notes SET deletedAt = :deletedAt WHERE id IN (:ids)")
    suspend fun setDeleted(ids: List<String>, deletedAt: Long?)

    @Query("UPDATE notes SET folderId = :folderId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<String>, folderId: String?, now: Long)

    @Query("UPDATE notes SET color = :color WHERE id IN (:ids)")
    suspend fun setColor(ids: List<String>, color: Int)

    @Query("UPDATE notes SET locked = :value WHERE id = :id")
    suspend fun setLocked(id: String, value: Boolean)

    @Query("UPDATE notes SET readOnly = :value WHERE id = :id")
    suspend fun setReadOnly(id: String, value: Boolean)

    @Query("UPDATE notes SET isTemplate = :value WHERE id = :id")
    suspend fun setTemplate(id: String, value: Boolean)

    @Query("UPDATE notes SET contextLabel = :label WHERE id = :id")
    suspend fun setContextLabel(id: String, label: String)

    @Query("UPDATE notes SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: String, order: Long)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    suspend fun deletePermanently(ids: List<String>)

    @Query("SELECT id FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun trashOlderThan(before: Long): List<String>

    @Query(
        """SELECT notes.* FROM notes JOIN notes_fts ON notes.rowid = notes_fts.rowid
           WHERE notes_fts MATCH :query AND notes.deletedAt IS NULL AND notes.isTemplate = 0"""
    )
    suspend fun search(query: String): List<NoteEntity>

    @Query("SELECT COUNT(*) FROM notes WHERE deletedAt IS NULL")
    suspend fun count(): Int
}

data class NoteTitle(val id: String, val title: String)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun all(): List<FolderEntity>

    @Upsert
    suspend fun upsert(folder: FolderEntity)

    @Upsert
    suspend fun upsertAll(folders: List<FolderEntity>)

    @Delete
    suspend fun delete(folder: FolderEntity)

    @Query("UPDATE folders SET parentId = :newParent WHERE parentId = :oldParent")
    suspend fun reparent(oldParent: String, newParent: String?)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun all(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): TagEntity?

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Upsert
    suspend fun upsertAll(tags: List<TagEntity>)

    @Delete
    suspend fun delete(tag: TagEntity)

    @Query("SELECT * FROM note_tags")
    fun observeCrossRefs(): Flow<List<NoteTagCrossRef>>

    @Query("SELECT * FROM note_tags")
    suspend fun allCrossRefs(): List<NoteTagCrossRef>

    @Query("SELECT tags.* FROM tags JOIN note_tags ON tags.id = note_tags.tagId WHERE note_tags.noteId = :noteId ORDER BY tags.name")
    fun observeForNote(noteId: String): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToNote(refs: List<NoteTagCrossRef>)

    @Query("DELETE FROM note_tags WHERE noteId = :noteId AND tagId = :tagId")
    suspend fun removeFromNote(noteId: String, tagId: String)

    @Query("DELETE FROM note_tags WHERE tagId = :tagId")
    suspend fun removeTagEverywhere(tagId: String)

    @Query("DELETE FROM note_tags WHERE noteId IN (:noteIds)")
    suspend fun removeAllForNotes(noteIds: List<String>)
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE noteId = :noteId ORDER BY createdAt")
    fun observeForNote(noteId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE noteId = :noteId")
    suspend fun forNote(noteId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE noteId IN (:noteIds)")
    suspend fun forNotes(noteIds: List<String>): List<AttachmentEntity>

    @Query("SELECT * FROM attachments")
    suspend fun all(): List<AttachmentEntity>

    @Query("SELECT noteId, COUNT(*) AS count FROM attachments GROUP BY noteId")
    fun observeCounts(): Flow<List<NoteCount>>

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun get(id: String): AttachmentEntity?

    @Upsert
    suspend fun upsert(attachment: AttachmentEntity)

    @Upsert
    suspend fun upsertAll(list: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM attachments WHERE noteId IN (:noteIds)")
    suspend fun deleteForNotes(noteIds: List<String>)

    @Query("SELECT COALESCE(SUM(size), 0) FROM attachments")
    suspend fun totalSize(): Long
}

data class NoteCount(val noteId: String, val count: Int)

@Dao
interface RevisionDao {
    @Query("SELECT * FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun observeForNote(noteId: String): Flow<List<NoteRevisionEntity>>

    @Query("SELECT * FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC LIMIT 1")
    suspend fun latest(noteId: String): NoteRevisionEntity?

    @Query("SELECT * FROM note_revisions")
    suspend fun all(): List<NoteRevisionEntity>

    @Insert
    suspend fun insert(revision: NoteRevisionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<NoteRevisionEntity>)

    @Query(
        """DELETE FROM note_revisions WHERE noteId = :noteId AND id NOT IN
           (SELECT id FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC LIMIT :keep)"""
    )
    suspend fun prune(noteId: String, keep: Int)

    @Query("DELETE FROM note_revisions WHERE noteId IN (:noteIds)")
    suspend fun deleteForNotes(noteIds: List<String>)
}

@Dao
interface LinkDao {
    @Query("DELETE FROM note_links WHERE sourceNoteId = :sourceId")
    suspend fun clearFrom(sourceId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(links: List<NoteLinkEntity>)

    @Query(
        """SELECT notes.* FROM notes JOIN note_links ON notes.id = note_links.sourceNoteId
           WHERE note_links.targetNoteId = :noteId AND notes.deletedAt IS NULL"""
    )
    fun observeBacklinks(noteId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM note_links")
    fun observeAll(): Flow<List<NoteLinkEntity>>

    @Query("SELECT * FROM note_links")
    suspend fun all(): List<NoteLinkEntity>

    @Query("DELETE FROM note_links WHERE sourceNoteId IN (:ids) OR targetNoteId IN (:ids)")
    suspend fun deleteForNotes(ids: List<String>)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY CASE WHEN dueAt IS NULL THEN 1 ELSE 0 END, dueAt, priority DESC, createdAt")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE noteId = :noteId ORDER BY createdAt")
    fun observeForNote(noteId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun all(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE reminderAt IS NOT NULL AND status != 'DONE'")
    suspend fun withPendingReminders(): List<TaskEntity>

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :id OR parentId = :id")
    suspend fun delete(id: String)

    @Query("SELECT noteId, COUNT(*) AS count FROM tasks WHERE noteId IS NOT NULL AND status != 'DONE' GROUP BY noteId")
    fun observeOpenCounts(): Flow<List<NoteCount>>
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY createdAt")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habit_checks WHERE day >= :fromDay")
    fun observeChecks(fromDay: Int): Flow<List<HabitCheckEntity>>

    @Query("SELECT * FROM habits")
    suspend fun allHabits(): List<HabitEntity>

    @Query("SELECT * FROM habit_checks")
    suspend fun allChecks(): List<HabitCheckEntity>

    @Query("SELECT * FROM habit_checks WHERE habitId = :habitId ORDER BY day DESC")
    suspend fun checksFor(habitId: String): List<HabitCheckEntity>

    @Upsert
    suspend fun upsertHabit(habit: HabitEntity)

    @Upsert
    suspend fun upsertHabits(list: List<HabitEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChecks(list: List<HabitCheckEntity>)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabit(id: String)

    @Query("DELETE FROM habit_checks WHERE habitId = :habitId")
    suspend fun deleteChecksFor(habitId: String)

    @Query("DELETE FROM habit_checks WHERE habitId = :habitId AND day = :day")
    suspend fun uncheck(habitId: String, day: Int)
}

@Dao
interface SavedSearchDao {
    @Query("SELECT * FROM saved_searches ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedSearchEntity>>

    @Query("SELECT * FROM saved_searches")
    suspend fun all(): List<SavedSearchEntity>

    @Upsert
    suspend fun upsert(s: SavedSearchEntity)

    @Upsert
    suspend fun upsertAll(list: List<SavedSearchEntity>)

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun delete(id: String)
}
