package com.warden.quicknotes.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        NoteEntity::class, NoteFts::class, FolderEntity::class, TagEntity::class,
        NoteTagCrossRef::class, AttachmentEntity::class, NoteRevisionEntity::class,
        NoteLinkEntity::class, TaskEntity::class, HabitEntity::class, HabitCheckEntity::class,
        SavedSearchEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun folders(): FolderDao
    abstract fun tags(): TagDao
    abstract fun attachments(): AttachmentDao
    abstract fun revisions(): RevisionDao
    abstract fun links(): LinkDao
    abstract fun tasks(): TaskDao
    abstract fun habits(): HabitDao
    abstract fun savedSearches(): SavedSearchDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "warden_notes.db")
                // WAL: okuma/yazma eşzamanlılığı ve çökme dayanıklılığı.
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
