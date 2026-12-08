package com.warden.quicknotes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.warden.quicknotes.data.NoteRepository
import com.warden.quicknotes.data.SaveResult
import com.warden.quicknotes.data.TaskEntity
import com.warden.quicknotes.data.newId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** Gerçek Room/SQLite ile depo davranışı (Robolectric). */
@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val c get() = context.container

    @Test
    fun `bos yeni not kayit olusturmaz`() = runBlocking {
        val id = newId()
        assertEquals(SaveResult.Skipped, c.notes.save(id, "", "", 0, isNew = true))
        assertNull(c.notes.get(id))
    }

    @Test
    fun `FN-08 ayni not kimligi ve revizyon artisi`() = runBlocking {
        val id = newId()
        val r1 = c.notes.save(id, "", "Fast Note'tan", 0, isNew = true) as SaveResult.Saved
        assertEquals(1, r1.revision)
        val r2 = c.notes.save(id, "Başlık", "Ana düzenleyiciden", r1.revision, isNew = false) as SaveResult.Saved
        assertEquals(2, r2.revision)
        val n = c.notes.get(id)!!
        assertEquals("Ana düzenleyiciden", n.content)
        assertEquals("Ana düzenleyiciden", n.plainText)
    }

    @Test
    fun `eski kopya yeni icerigi sessizce ezemez`() = runBlocking {
        val id = newId()
        c.notes.save(id, "", "v1", 0, isNew = true)
        // Ana düzenleyici revizyon 1'den kaydeder
        c.notes.save(id, "", "ana düzenleyici", 1, isNew = false)
        // Fast Note hâlâ revizyon 1'i biliyor: çakışma
        val res = c.notes.save(id, "", "fast note", 1, isNew = false)
        assertTrue(res is SaveResult.Conflict)
        assertEquals("ana düzenleyici", c.notes.get(id)!!.content)
        // Yerel içerik ayrı nota kaydedilebilir
        val copy = c.notes.saveConflictCopy((res as SaveResult.Conflict).current, "", "fast note")
        assertEquals("fast note", c.notes.get(copy)!!.content)
    }

    @Test
    fun `tam metin arama Turkce ve onek ile calisir`() = runBlocking {
        val id = c.notes.createNote("Alışveriş", "Süt, **ekmek** ve çikolata")
        c.notes.createNote("Başka", "ilgisiz")
        val hits = c.notes.search(NoteRepository.SearchOptions("ekme"))
        assertTrue(hits.any { it.id == id })
        assertTrue(c.notes.search(NoteRepository.SearchOptions("çikolata")).any { it.id == id })
        assertTrue(c.notes.search(NoteRepository.SearchOptions("Ekmek ve", exactPhrase = true)).any { it.id == id })
        assertTrue(c.notes.search(NoteRepository.SearchOptions("EKMEK", caseSensitive = true)).none { it.id == id })
    }

    @Test
    fun `cop kutusu, geri yukleme, birlestirme, bolme ve cogaltma`() = runBlocking {
        val a = c.notes.createNote("A", "birinci")
        val b = c.notes.createNote("B", "ikinci")
        c.notes.moveToTrash(listOf(a))
        assertNotNull(c.notes.get(a)!!.deletedAt)
        c.notes.restore(listOf(a))
        assertNull(c.notes.get(a)!!.deletedAt)
        val merged = c.notes.merge(listOf(a, b))!!
        val m = c.notes.get(merged)!!
        assertTrue(m.content.contains("birinci") && m.content.contains("ikinci"))
        assertNotNull(c.notes.get(a)!!.deletedAt)
        val (res, second) = c.notes.split(merged, m.content.indexOf("---"), m.title, m.content, m.revision)
        assertTrue(res is SaveResult.Saved)
        assertTrue(c.notes.get(second!!)!!.content.contains("ikinci"))
        val dup = c.notes.duplicate(merged)!!
        assertEquals(c.notes.get(merged)!!.content, c.notes.get(dup)!!.content)
        c.notes.deletePermanently(listOf(dup))
        assertNull(c.notes.get(dup))
    }

    @Test
    fun `not baglantilari ve geri baglantilar`() = runBlocking {
        val target = c.notes.createNote("Hedef", "")
        val source = c.notes.createNote("Kaynak", "bkz. [[note:$target|Hedef]]")
        val links = c.db.links().all()
        assertTrue(links.any { it.sourceNoteId == source && it.targetNoteId == target })
    }

    @Test
    fun `sifreli tam yedek ekleriyle geri yuklenir ve butunluk dogrulanir`() = runBlocking {
        val id = c.notes.createNote("Yedekli not", "içerik")
        val f = File(context.cacheDir, "ek.txt").apply { writeText("ek içeriği") }
        val att = c.notes.adoptFile(id, f, "text/plain", "ek.txt")
        c.notes.addTagByName(listOf(id), "önemli")
        c.tasks.upsert(TaskEntity(title = "Görev", noteId = id))

        val out = ByteArrayOutputStream()
        c.backup.writeBackup(out, "parola123".toCharArray())
        val bytes = out.toByteArray()

        // Veri ve ek silinsin, sonra yedekten dönsün
        c.notes.deletePermanently(listOf(id))
        assertNull(c.notes.get(id))
        val report = c.backup.restore(ByteArrayInputStream(bytes), "parola123".toCharArray())
        assertTrue(report.notes >= 1)
        assertEquals("içerik", c.notes.get(id)!!.content)
        assertEquals("ek içeriği", c.notes.fileFor(c.notes.attachment(att.id)!!).readText())
        assertTrue(c.db.tags().all().any { it.name == "önemli" })

        // Bozuk yedek reddedilir
        val broken = bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 0x55).toByte() }
        val failed = runCatching { c.backup.restore(ByteArrayInputStream(broken), "parola123".toCharArray()) }
        assertTrue(failed.isFailure)
    }

    @Test
    fun `tekrarlanan gorev tamamlaninca sonraki tarihe tasinir ve gecmise yazilir`() = runBlocking {
        val due = System.currentTimeMillis() + 3600_000L
        val t = TaskEntity(title = "Haftalık rapor", dueAt = due, repeatRule = TaskEntity.REPEAT_WEEKLY)
        c.tasks.upsert(t)
        c.tasks.setStatus(t, TaskEntity.STATUS_DONE)
        val all = c.db.tasks().all().filter { it.title == "Haftalık rapor" }
        assertEquals(2, all.size)
        val open = all.single { !it.completed }
        assertEquals(due + 7 * 24 * 3600_000L, open.dueAt)
        assertTrue(all.single { it.completed }.completedAt != null)
    }
}
