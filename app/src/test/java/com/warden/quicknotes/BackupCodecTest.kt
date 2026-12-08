package com.warden.quicknotes

import com.warden.quicknotes.backup.BackupCodec
import com.warden.quicknotes.backup.BackupData
import com.warden.quicknotes.data.FolderEntity
import com.warden.quicknotes.data.NoteEntity
import com.warden.quicknotes.data.NoteRepository
import com.warden.quicknotes.data.NoteTagCrossRef
import com.warden.quicknotes.data.TagEntity
import com.warden.quicknotes.data.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupCodecTest {
    @Test
    fun `yedek kodlama gidis donus kayipsiz`() {
        val note = NoteEntity(id = "n1", title = "Başlık \"tırnak\"", content = "satır1\nsatır2 🙂", folderId = "f1", pinned = true, locked = true, deletedAt = 5L, revision = 7)
        val data = BackupData(
            notes = listOf(note),
            folders = listOf(FolderEntity(id = "f1", name = "İş", notebook = true)),
            tags = listOf(TagEntity(id = "t1", name = "acil")),
            noteTags = listOf(NoteTagCrossRef("n1", "t1")),
            tasks = listOf(TaskEntity(id = "k1", noteId = "n1", title = "Ara", dueAt = 100L, reminderAt = 90L, repeatRule = TaskEntity.REPEAT_WEEKLY, priority = 3)),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(data))
        assertEquals(note.copy(plainText = ""), decoded.notes.single())
        assertEquals(data.folders, decoded.folders)
        assertEquals(data.tags, decoded.tags)
        assertEquals(data.noteTags, decoded.noteTags)
        assertEquals(data.tasks, decoded.tasks)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `yabanci json reddedilir`() {
        BackupCodec.decode("{\"format\":\"baska\"}")
    }

    @Test
    fun `FTS sorgusu guvenli olusturulur`() {
        assertEquals("\"merhaba\"* \"dünya\"*", NoteRepository.buildFtsQuery("merhaba, dünya", false))
        assertEquals("\"tam ifade\"", NoteRepository.buildFtsQuery("tam \"ifade", true).replace("  ", " "))
        assertEquals("", NoteRepository.buildFtsQuery("  ", false))
    }
}
