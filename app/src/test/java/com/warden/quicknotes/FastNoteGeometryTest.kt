package com.warden.quicknotes

import com.warden.quicknotes.domain.FastNoteGeometry
import com.warden.quicknotes.domain.FastNoteGeometry.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FastNoteGeometryTest {
    // 360 x 800 dp telefon, yoğunluk 1: durum çubuğu 24, gezinme çubuğu 48
    private val phone = Screen(width = 360, height = 800, insetLeft = 0, insetTop = 24, insetRight = 0, insetBottom = 48, density = 1f)

    @Test
    fun `FN-03 varsayilan pencere yuzde 90 genislik ve 3-5 oran ile ustte acilir`() {
        val r = FastNoteGeometry.defaultRect(phone)
        assertEquals(324, r.width)          // %90
        assertEquals(540, r.height)         // 324 * 5/3
        assertEquals(18, r.x)               // %5 boşluk
        assertEquals(24 + 12, r.y)          // durum çubuğu + 12 dp üst boşluk
    }

    @Test
    fun `yogunluk 3 ile piksel olcekleri dogru`() {
        val s = Screen(1080, 2400, 0, 72, 0, 144, 3f)
        val r = FastNoteGeometry.defaultRect(s)
        assertEquals(972, r.width)
        assertEquals(1620, r.height)
        assertEquals(72 + 36, r.y)
    }

    @Test
    fun `3-5 oran sigmiyorsa sigan yukseklik kullanilir`() {
        val landscape = Screen(800, 360, 0, 24, 0, 0, 1f)
        val r = FastNoteGeometry.defaultRect(landscape)
        assertEquals(720, r.width)
        assertTrue(r.bottom <= 360 - 12)
        assertEquals(360 - 12 - 36, r.height)
    }

    @Test
    fun `FN-04 ust tutamac yalnizca konumu degistirir`() {
        val before = FastNoteGeometry.baseRect(phone, null)
        val saved = FastNoteGeometry.moveBy(phone, null, 100f)
        val after = FastNoteGeometry.baseRect(phone, saved)
        assertEquals(before.width, after.width)
        assertEquals(before.height, after.height)
        assertEquals(before.y + 100, after.y)
    }

    @Test
    fun `FN-04 alt tutamac yalnizca yuksekligi degistirir`() {
        val before = FastNoteGeometry.baseRect(phone, null)
        val saved = FastNoteGeometry.resizeBy(phone, null, -120f)
        val after = FastNoteGeometry.baseRect(phone, saved)
        assertEquals(before.width, after.width)
        assertEquals(before.y, after.y)
        assertEquals(before.height - 120, after.height)
    }

    @Test
    fun `FN-04 pencere sistem alanlari disina tasinamaz`() {
        var s: FastNoteGeometry.Saved? = null
        s = FastNoteGeometry.moveBy(phone, s, 5000f)
        val down = FastNoteGeometry.baseRect(phone, s)
        assertTrue(down.bottom <= 800 - 48 - 12)
        s = FastNoteGeometry.moveBy(phone, s, -5000f)
        val up = FastNoteGeometry.baseRect(phone, s)
        assertEquals(36, up.y)
        val big = FastNoteGeometry.baseRect(phone, FastNoteGeometry.resizeBy(phone, s, 5000f))
        assertTrue(big.bottom <= 800 - 48 - 12)
        val small = FastNoteGeometry.baseRect(phone, FastNoteGeometry.resizeBy(phone, s, -5000f))
        assertEquals(FastNoteGeometry.minHeight(phone), small.height)
    }

    @Test
    fun `FN-06 klavye gecici yerlesimi degistirir, kayitli ayari degistirmez`() {
        val saved = FastNoteGeometry.moveBy(phone, null, 150f)
        val base = FastNoteGeometry.baseRect(phone, saved)
        val withIme = FastNoteGeometry.displayRect(phone, saved, imeBottom = 320)
        assertTrue(withIme.bottom <= 800 - 320 - 12)
        assertTrue(withIme.y >= 36)
        // Klavye kapandığında aynı kayıtlı ayar özgün dikdörtgeni verir
        assertEquals(base, FastNoteGeometry.displayRect(phone, saved, imeBottom = 0))
    }

    @Test
    fun `FN-11 ekran kesigi ve yan paylar dikkate alinir`() {
        val cutout = Screen(400, 800, 40, 30, 20, 0, 1f)
        val r = FastNoteGeometry.defaultRect(cutout)
        assertEquals(306, r.width) // (400-60)*0.9
        assertTrue(r.x >= 40 && r.x + r.width <= 380)
        assertEquals(42, r.y)
    }

    @Test
    fun `kayitli normalize konum farkli ekran boyutunda da ekran icinde kalir`() {
        val saved = FastNoteGeometry.moveBy(phone, null, 10_000f) // en alt
        val tiny = Screen(320, 480, 0, 24, 0, 48, 1f)
        val r = FastNoteGeometry.baseRect(tiny, saved)
        assertTrue(r.y >= 36)
        assertTrue(r.bottom <= 480 - 48 - 12)
    }
}
