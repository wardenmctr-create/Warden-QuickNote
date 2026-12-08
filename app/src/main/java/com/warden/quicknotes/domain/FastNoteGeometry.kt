package com.warden.quicknotes.domain

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fast Note pencere geometrisi (plan bölüm 2.2 ve 2.3).
 *
 * Tüm ölçüler piksel cinsindendir; kalıcı değerler ise yoğunluktan bağımsız tutulur:
 *  - [Saved.normalizedTop]: üst konum, serbest dikey aralık içinde 0..1 oranı.
 *  - [Saved.heightDp]: kullanıcının alt tutamaçla ayarladığı yükseklik (dp).
 *
 * Klavye (IME) yalnızca geçici yerleşimi etkiler; kalıcı değerler her zaman klavyesiz
 * güvenli alana göre hesaplanır, böylece klavye kayıtlı ayarı ezmez.
 */
object FastNoteGeometry {
    const val WIDTH_FRACTION = 0.9f
    const val ASPECT_HEIGHT_OVER_WIDTH = 5f / 3f
    const val TOP_MARGIN_DP = 12f
    const val BOTTOM_MARGIN_DP = 12f
    const val MIN_HEIGHT_DP = 180f

    data class Saved(val normalizedTop: Float, val heightDp: Float)

    /** Ekran boyutu ve güvenli alan payları (sistem çubukları + ekran kesikleri). */
    data class Screen(
        val width: Int,
        val height: Int,
        val insetLeft: Int,
        val insetTop: Int,
        val insetRight: Int,
        val insetBottom: Int,
        val density: Float,
    )

    data class Rect(val x: Int, val y: Int, val width: Int, val height: Int) {
        val bottom: Int get() = y + height
    }

    private fun Screen.minTop() = insetTop + (TOP_MARGIN_DP * density).roundToInt()
    private fun Screen.maxBottom(imeBottom: Int = 0) =
        height - max(insetBottom, imeBottom) - (BOTTOM_MARGIN_DP * density).roundToInt()

    fun width(screen: Screen): Int {
        val usable = screen.width - screen.insetLeft - screen.insetRight
        return (usable * WIDTH_FRACTION).roundToInt().coerceAtLeast(1)
    }

    private fun x(screen: Screen, width: Int): Int {
        val usable = screen.width - screen.insetLeft - screen.insetRight
        return screen.insetLeft + (usable - width) / 2
    }

    fun minHeight(screen: Screen): Int {
        val available = screen.maxBottom() - screen.minTop()
        return min((MIN_HEIGHT_DP * screen.density).roundToInt(), available.coerceAtLeast(1))
    }

    /** Varsayılan: genişlik x 5/3, ekrana sığmıyorsa sığan yükseklik; üstte konumlanır. */
    fun defaultRect(screen: Screen): Rect {
        val w = width(screen)
        val available = (screen.maxBottom() - screen.minTop()).coerceAtLeast(1)
        val h = min((w * ASPECT_HEIGHT_OVER_WIDTH).roundToInt(), available)
        return Rect(x(screen, w), screen.minTop(), w, h)
    }

    /** Klavyesiz durumda kalıcı ayarlara göre dikdörtgen. */
    fun baseRect(screen: Screen, saved: Saved?): Rect {
        if (saved == null) return defaultRect(screen)
        val w = width(screen)
        val minTop = screen.minTop()
        val maxBottom = screen.maxBottom()
        val available = (maxBottom - minTop).coerceAtLeast(1)
        val h = (saved.heightDp * screen.density).roundToInt().coerceIn(minHeight(screen), available)
        val freeRange = available - h
        val top = minTop + (saved.normalizedTop.coerceIn(0f, 1f) * freeRange).roundToInt()
        return Rect(x(screen, w), top, w, h)
    }

    /**
     * Görüntülenecek dikdörtgen. Klavye açıksa pencere önce yukarı kaydırılır, yetmezse geçici
     * olarak küçültülür. Kalıcı ayar değişmez.
     */
    fun displayRect(screen: Screen, saved: Saved?, imeBottom: Int): Rect {
        val base = baseRect(screen, saved)
        if (imeBottom <= screen.insetBottom) return base
        val minTop = screen.minTop()
        val limit = screen.maxBottom(imeBottom)
        if (base.bottom <= limit) return base
        val overflow = base.bottom - limit
        val newTop = max(minTop, base.y - overflow)
        val newHeight = max(1, min(base.height, limit - newTop))
        return base.copy(y = newTop, height = newHeight)
    }

    /** Üst tutamaç: yalnızca dikey konum. Genişlik ve yükseklik değişmez. */
    fun moveBy(screen: Screen, saved: Saved?, dy: Float): Saved {
        val base = baseRect(screen, saved)
        val minTop = screen.minTop()
        val maxTop = screen.maxBottom() - base.height
        val newTop = (base.y + dy).roundToInt().coerceIn(minTop, max(minTop, maxTop))
        return toSaved(screen, newTop, base.height)
    }

    /** Alt tutamaç: yalnızca yükseklik. 3:5 oranı korunmak zorunda değildir. */
    fun resizeBy(screen: Screen, saved: Saved?, dy: Float): Saved {
        val base = baseRect(screen, saved)
        val maxHeight = screen.maxBottom() - base.y
        val newHeight = (base.height + dy).roundToInt().coerceIn(minHeight(screen), max(minHeight(screen), maxHeight))
        return toSaved(screen, base.y, newHeight)
    }

    private fun toSaved(screen: Screen, top: Int, height: Int): Saved {
        val minTop = screen.minTop()
        val freeRange = (screen.maxBottom() - minTop) - height
        val normalized = if (freeRange <= 0) 0f else ((top - minTop).toFloat() / freeRange).coerceIn(0f, 1f)
        return Saved(normalized, height / screen.density)
    }
}
