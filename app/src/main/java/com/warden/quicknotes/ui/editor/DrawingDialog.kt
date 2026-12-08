package com.warden.quicknotes.ui.editor

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class PenTool(val label: String, val baseWidth: Float, val alpha: Float) {
    BALLPOINT("Tükenmez", 4f, 1f),
    PENCIL("Kurşun kalem", 2.5f, 0.75f),
    FOUNTAIN("Dolma kalem", 5f, 1f),
    HIGHLIGHTER("Fosforlu", 18f, 0.35f),
    ERASER("Silgi", 24f, 1f),
}

enum class Paper(val label: String) { BLANK("Boş"), LINED("Çizgili"), GRID("Kareli"), DOTTED("Noktalı") }

data class DrawStroke(val points: List<Offset>, val widths: List<Float>, val color: Color, val alpha: Float)

private val palette = listOf(Color(0xFF111111), Color(0xFF2F6FED), Color(0xFFD93025), Color(0xFF188038), Color(0xFFF9AB00), Color(0xFF9334E6), Color(0xFFFFFFFF))

/** Serbest çizim tuvali. Kaydedildiğinde PNG ek olarak nota eklenir. */
@Composable
fun DrawingDialog(onDismiss: () -> Unit, onSave: (File) -> Unit, cacheDir: File) {
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var current by remember { mutableStateOf<DrawStroke?>(null) }
    var tool by remember { mutableStateOf(PenTool.BALLPOINT) }
    var color by remember { mutableStateOf(palette[0]) }
    var widthScale by remember { mutableStateOf(1f) }
    var opacity by remember { mutableStateOf(1f) }
    var paper by remember { mutableStateOf(Paper.BLANK) }
    var stylusOnly by remember { mutableStateOf(false) }
    var ruler by remember { mutableStateOf(false) }
    var shapes by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Vazgeç") }
                    Text("Çizim", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }, enabled = strokes.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Undo, "Son çizgiyi geri al") }
                    IconButton(onClick = {
                        val f = File(cacheDir, "capture").apply { mkdirs() }.let { File(it, "cizim-${System.currentTimeMillis()}.png") }
                        renderToPng(strokes, paper, canvasSize, f)
                        onSave(f)
                    }, enabled = strokes.isNotEmpty()) { Icon(Icons.Default.Done, "Kaydet ve ekle") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PenTool.entries.forEach { t -> FilterChip(tool == t, { tool = t }, { Text(t.label) }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    palette.forEach { c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(c)
                                .border(if (c == color) 3.dp else 1.dp, if (c == color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable(role = Role.RadioButton, onClickLabel = "Renk seç") { color = c }
                        )
                    }
                    Paper.entries.forEach { p -> FilterChip(paper == p, { paper = p }, { Text(p.label) }) }
                    FilterChip(stylusOnly, { stylusOnly = !stylusOnly }, { Text("Yalnızca kalem (avuç içi reddi)") })
                    FilterChip(ruler, { ruler = !ruler }, { Text("Cetvel") })
                    FilterChip(shapes, { shapes = !shapes }, { Text("Şekil düzelt") })
                }
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Kalınlık", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
                    Slider(widthScale, { widthScale = it }, valueRange = 0.3f..4f, modifier = Modifier.weight(1f))
                    Text("Saydamlık", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp).width(72.dp))
                    Slider(opacity, { opacity = it }, valueRange = 0.1f..1f, modifier = Modifier.weight(1f))
                }
                Canvas(
                    Modifier.fillMaxWidth().weight(1f).padding(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(Color.White)
                        .pointerInput(tool, color, widthScale, opacity, stylusOnly, ruler, shapes) {
                            canvasSize = this.size
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                                    if (stylusOnly && down.type == PointerType.Touch) continue
                                    val pts = mutableListOf(down.position)
                                    val ws = mutableListOf(width(tool, widthScale, down.pressure, 0f))
                                    var last = down.position
                                    var lastTime = down.uptimeMillis
                                    down.consume()
                                    if (tool == PenTool.ERASER) eraseAt(strokes, down.position, tool.baseWidth * widthScale)
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) break
                                        val p = ch.position
                                        if (tool == PenTool.ERASER) {
                                            eraseAt(strokes, p, tool.baseWidth * widthScale)
                                        } else {
                                            val dt = max(1L, ch.uptimeMillis - lastTime)
                                            val speed = hypot(p.x - last.x, p.y - last.y) / dt
                                            if (ruler) {
                                                pts.clear(); pts += down.position; pts += p
                                                ws.clear(); ws += width(tool, widthScale, 1f, 0f); ws += width(tool, widthScale, 1f, 0f)
                                            } else {
                                                pts += p
                                                ws += width(tool, widthScale, ch.pressure, speed)
                                            }
                                            current = DrawStroke(pts.toList(), ws.toList(), color, tool.alpha * opacity)
                                        }
                                        last = p
                                        lastTime = ch.uptimeMillis
                                        ch.consume()
                                    }
                                    current?.let { s -> strokes += if (shapes && !ruler) correctShape(s) else s }
                                    current = null
                                }
                            }
                        }
                ) {
                    drawPaper(paper)
                    strokes.forEach { drawStroke(it) }
                    current?.let { drawStroke(it) }
                }
            }
        }
    }
}

private fun width(tool: PenTool, scale: Float, pressure: Float, speed: Float): Float {
    val p = if (pressure <= 0f) 1f else pressure.coerceIn(0.2f, 1.5f)
    return when (tool) {
        PenTool.FOUNTAIN -> tool.baseWidth * scale * p * (1.4f - min(speed, 2f) * 0.4f)
        PenTool.PENCIL, PenTool.BALLPOINT -> tool.baseWidth * scale * (0.6f + 0.4f * p)
        else -> tool.baseWidth * scale
    }
}

private fun eraseAt(strokes: MutableList<DrawStroke>, p: Offset, radius: Float) {
    strokes.removeAll { s -> s.points.any { hypot(it.x - p.x, it.y - p.y) < radius + (s.widths.firstOrNull() ?: 4f) } }
}

/** Basit şekil düzeltme: düz çizgi, dikdörtgen veya elips. */
private fun correctShape(s: DrawStroke): DrawStroke {
    val pts = s.points
    if (pts.size < 6) return s
    val first = pts.first()
    val lastP = pts.last()
    val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
    val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
    val diag = hypot(maxX - minX, maxY - minY)
    if (diag < 30f) return s
    val w = s.widths.average().toFloat()
    val closed = hypot(first.x - lastP.x, first.y - lastP.y) < diag * 0.2f
    if (!closed) {
        // Neredeyse düz mü?
        val len = hypot(lastP.x - first.x, lastP.y - first.y)
        val maxDev = pts.maxOf { distToLine(it, first, lastP) }
        return if (len > 0 && maxDev < len * 0.06f) s.copy(points = listOf(first, lastP), widths = listOf(w, w)) else s
    }
    val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2
    val rx = (maxX - minX) / 2; val ry = (maxY - minY) / 2
    // Elips denklemine uzaklık; köşelere yakın noktalar varsa dikdörtgen
    val ellipseErr = pts.map { abs(((it.x - cx) / rx).let { a -> a * a } + ((it.y - cy) / ry).let { b -> b * b } - 1f) }.average()
    val shape = if (ellipseErr < 0.25) {
        (0..64).map { i ->
            val a = i / 64.0 * 2 * Math.PI
            Offset(cx + rx * kotlin.math.cos(a).toFloat(), cy + ry * kotlin.math.sin(a).toFloat())
        }
    } else {
        listOf(Offset(minX, minY), Offset(maxX, minY), Offset(maxX, maxY), Offset(minX, maxY), Offset(minX, minY))
    }
    return s.copy(points = shape, widths = List(shape.size) { w })
}

private fun distToLine(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len = hypot(dx, dy)
    if (len == 0f) return hypot(p.x - a.x, p.y - a.y)
    return abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / len
}

private fun DrawScope.drawPaper(paper: Paper) {
    val line = Color(0xFFCFD8E6)
    val step = 32.dp.toPx()
    when (paper) {
        Paper.BLANK -> Unit
        Paper.LINED -> { var y = step; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step } }
        Paper.GRID -> {
            var y = step; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step }
            var x = step; while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
        }
        Paper.DOTTED -> {
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) { drawCircle(line, 2f, Offset(x, y)); x += step }
                y += step
            }
        }
    }
}

private fun DrawScope.drawStroke(s: DrawStroke) {
    if (s.points.size == 1) {
        drawCircle(s.color.copy(alpha = s.alpha), s.widths.first() / 2, s.points.first())
        return
    }
    // Değişken kalınlık için parça parça çizim
    val uniform = s.widths.distinct().size == 1
    if (uniform) {
        val path = Path().apply {
            moveTo(s.points.first().x, s.points.first().y)
            s.points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, s.color.copy(alpha = s.alpha), style = Stroke(s.widths.first(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    } else {
        for (i in 1 until s.points.size) {
            drawLine(s.color.copy(alpha = s.alpha), s.points[i - 1], s.points[i], s.widths[i], cap = StrokeCap.Round)
        }
    }
}

private fun renderToPng(strokes: List<DrawStroke>, paper: Paper, size: IntSize, out: File) {
    val w = max(1, size.width); val h = max(1, size.height)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.WHITE)
    val linePaint = Paint().apply { color = 0xFFCFD8E6.toInt(); strokeWidth = 1f; isAntiAlias = true }
    val step = 32f * (w / 400f).coerceIn(1f, 4f)
    when (paper) {
        Paper.LINED -> { var y = step; while (y < h) { canvas.drawLine(0f, y, w.toFloat(), y, linePaint); y += step } }
        Paper.GRID -> {
            var y = step; while (y < h) { canvas.drawLine(0f, y, w.toFloat(), y, linePaint); y += step }
            var x = step; while (x < w) { canvas.drawLine(x, 0f, x, h.toFloat(), linePaint); x += step }
        }
        Paper.DOTTED -> { var y = step; while (y < h) { var x = step; while (x < w) { canvas.drawCircle(x, y, 2f, linePaint); x += step }; y += step } }
        Paper.BLANK -> Unit
    }
    val paint = Paint().apply { isAntiAlias = true; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    for (s in strokes) {
        paint.color = s.color.copy(alpha = s.alpha).toArgb()
        if (s.points.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(s.points[0].x, s.points[0].y, s.widths[0] / 2, paint)
            paint.style = Paint.Style.STROKE
            continue
        }
        for (i in 1 until s.points.size) {
            paint.strokeWidth = s.widths[i]
            canvas.drawLine(s.points[i - 1].x, s.points[i - 1].y, s.points[i].x, s.points[i].y, paint)
        }
    }
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
}
