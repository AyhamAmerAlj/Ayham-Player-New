package com.ayham.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.sin

/** مناسبة الكرسمس: من 25/12/2026 إلى 1/1/2027 (23:59) بتوقيت بغداد، ثم تختفي كل مظاهرها تلقائيًا. */
object XmasSeason {
    private val tz = TimeZone.getTimeZone("Asia/Baghdad")
    private fun at(y: Int, m: Int, d: Int, h: Int, mi: Int, s: Int) =
        Calendar.getInstance(tz).apply { set(y, m, d, h, mi, s); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val start get() = at(2026, Calendar.DECEMBER, 25, 0, 0, 0)
    private val end get() = at(2027, Calendar.JANUARY, 1, 23, 59, 59)
    private val newYear get() = at(2027, Calendar.JANUARY, 1, 0, 0, 0)
    val active: Boolean get() = System.currentTimeMillis() in start..end

    /** نص الشريط: عدّ تنازلي لرأس السنة، وبعد منتصف الليل تهنئة السنة الجديدة. */
    fun banner(ar: Boolean): String {
        val left = newYear - System.currentTimeMillis()
        if (left <= 0) return if (ar) "🎆 سنة جديدة سعيدة 2027" else "🎆 Happy New Year 2027"
        val d = left / 86_400_000L
        val h = (left / 3_600_000L) % 24
        val m = (left / 60_000L) % 60
        return if (ar) "🎄 كل عام وأنتم بخير  ·  باقي " + (if (d > 0) "$d يوم و " else "") + "$h ساعة و $m دقيقة لرأس السنة"
        else "🎄 Merry Christmas  ·  " + (if (d > 0) "${d}d " else "") + "${h}h ${m}m to New Year"
    }
}

private class Flake(val x: Float, val y: Float, val r: Float, val speed: Float, val amp: Float, val freq: Float, val ph: Float, val a: Float, val layer: Int)

/** ثلج واقعي بثلاث طبقات عمق (بعيد صغير وخافت، قريب كبير وضبابي) مع رياح وتمايل، يُرسم فقط بدون إعادة تركيب. */
@Composable
fun SnowOverlay() {
    val n = if (Perf.on) 34 else 80
    val flakes = remember {
        val rnd = java.util.Random(2026)
        List(n) { i ->
            val layer = when { i % 5 == 0 -> 2; i % 5 in 1..2 -> 1; else -> 0 }
            val base = when (layer) { 2 -> 5.2f; 1 -> 3.0f; else -> 1.6f }
            Flake(
                rnd.nextFloat(), rnd.nextFloat(), base * (0.8f + rnd.nextFloat() * 0.5f),
                when (layer) { 2 -> 0.11f; 1 -> 0.075f; else -> 0.05f } * (0.85f + rnd.nextFloat() * 0.3f),
                (14 + rnd.nextFloat() * 26) * (layer + 1), 0.4f + rnd.nextFloat() * 0.9f, rnd.nextFloat() * 6.28f,
                when (layer) { 2 -> 0.55f; 1 -> 0.75f; else -> 0.9f }, layer,
            )
        }
    }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        val step = if (Perf.on) 50_000_000L else 33_000_000L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last == 0L) last = now
                if (now - last >= step) { t += (now - last) / 1e9f; last = now }
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val tt = t
        // رياح خفيفة تتبدل ببطء
        val wind = sin(tt * 0.23f) * 40f + sin(tt * 0.61f) * 14f
        for (f in flakes) {
            val yy = ((f.y + tt * f.speed) % 1f) * (h + 40f) - 20f
            val xx = (((f.x * w + sin(tt * f.freq + f.ph) * f.amp + wind * (f.layer + 1) * 0.5f) % w) + w) % w
            val c = Offset(xx, yy)
            val rr = f.r * (w / 1280f).coerceIn(0.7f, 2.2f)
            if (f.layer == 2) {
                drawCircle(Color.White.copy(alpha = 0.10f), rr * 2.1f, c)
                drawCircle(Color.White.copy(alpha = f.a * 0.55f), rr, c)
            } else {
                drawCircle(Color.White.copy(alpha = f.a * (if (f.layer == 1) 0.85f else 0.7f)), rr, c)
            }
        }
    }
}

/** شريط التهنئة والعدّ التنازلي بزجاج شفاف. */
@Composable
fun XmasBanner(ar: Boolean, modifier: Modifier = Modifier) {
    if (!XmasSeason.active) return
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); tick++ } }
    val txt = remember(tick) { XmasSeason.banner(ar) }
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape).xmasGlass(shape).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { RText(txt, 14, Color.White, bold = true, maxLines = 1) }
}

private fun Modifier.xmasGlass(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.background(Brush.verticalGradient(listOf(Color(0xFFBFE6FF).copy(alpha = 0.22f), Color(0xFFBFE6FF).copy(alpha = 0.07f))), shape)
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.3f))), shape)
