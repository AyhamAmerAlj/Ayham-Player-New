@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.ayham.player.data

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * يلتقط طاقة الصوت (بدقة 50ms) بزمن العرض الفعلي لكل مقطع صوتي أثناء التشغيل، بدون أي تأثير على الصوت.
 * يُستعمل لمطابقة أوقات الكلام مع أوقات الترجمة (مزامنة تلقائية).
 */
class SpeechTap(delegate: AudioSink) : ForwardingAudioSink(delegate) {
    @Volatile var enabled = false
    @Volatile private var pcm16 = false
    @Volatile private var channels = 2
    val energy = ConcurrentHashMap<Long, Float>()
    @Volatile var lastSinkUs = Long.MIN_VALUE
    @Volatile var lastWall = 0L
    private var lastPoll = 0L

    fun clearData() { energy.clear(); lastSinkUs = Long.MIN_VALUE }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        pcm16 = inputFormat.pcmEncoding == C.ENCODING_PCM_16BIT
        channels = max(1, inputFormat.channelCount)
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (enabled && pcm16) {
            runCatching {
                val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                val n = b.remaining() / 2
                if (n > 0) {
                    val step = max(channels, n / 192)
                    var sum = 0.0; var cnt = 0; var i = 0
                    val base = b.position()
                    while (i < n) { val v = b.getShort(base + i * 2).toInt(); sum += v.toDouble() * v; cnt++; i += step }
                    val rms = (sqrt(sum / max(1, cnt)) / 32768.0).toFloat()
                    energy.merge(presentationTimeUs / 50_000L, rms) { a, c -> max(a, c) }
                    if (energy.size > 80_000) energy.clear()
                }
            }
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastPoll > 250) {
                lastPoll = now
                val p = getCurrentPositionUs(false)
                if (p != AudioSink.CURRENT_POSITION_NOT_SET) { lastSinkUs = p; lastWall = now }
            }
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }
}

/** مطابقة كلام الفيلم (من الصوت) مع أوقات ظهور الترجمة لإيجاد الإزاحة الدقيقة. */
object AutoSync {
    class Result(val offsetMs: Long, val confidence: Float)

    /** عدد ثواني الصوت الملتقطة فعليًا (لتقرير جاهزية التحليل). */
    fun coverageSec(tap: SpeechTap): Int = tap.energy.size / 20

    /**
     * offsetUs = (زمن المشغّل بالميكروثانية) ← (زمن المقاطع الصوتية)، أي ptUs - offsetUs = موضع التشغيل.
     * يرجع الإزاحة d بحيث تُعرض الترجمة بعد d (موجب = متأخرة) ليتطابق الكلام، أو null إن لم تكفِ الثقة.
     */
    fun analyze(energy: Map<Long, Float>, offsetUs: Long, cues: List<SubTools.Cue>): Result? {
        if (energy.size < 2400 || cues.size < 25) return null // ≥ 2 دقيقة صوت و25 سطر ترجمة
        // سلسلة الطاقة على شبكة 200ms (4 خانات) بزمن المشغّل
        val coarse = HashMap<Long, FloatArray>() // idx200 -> [sum,count]
        for ((bk, e) in energy) {
            val ms = (bk * 50_000L - offsetUs) / 1000L
            if (ms < 0) continue
            val idx = ms / 200L
            val arr = coarse.getOrPut(idx) { FloatArray(2) }
            arr[0] += ln(e + 1e-4f); arr[1] += 1f
        }
        if (coarse.size < 400) return null
        val keys = coarse.keys.sorted()
        // نأخذ آخر 6 دقائق كحد أقصى
        val maxIdx = keys.last()
        val minIdx = max(keys.first(), maxIdx - 1800)
        val n = (maxIdx - minIdx + 1).toInt()
        val z = FloatArray(n); val valid = BooleanArray(n)
        var cntV = 0; var mean = 0.0
        for (i in 0 until n) { val a = coarse[minIdx + i]; if (a != null && a[1] > 0) { z[i] = a[0] / a[1]; valid[i] = true; cntV++; mean += z[i] } }
        if (cntV < 400) return null
        mean /= cntV
        // قص القيم الشاذة ثم توحيد
        val sorted = z.filterIndexed { i, _ -> valid[i] }.sorted()
        val lo = sorted[(sorted.size * 0.05).toInt()]; val hi = sorted[(sorted.size * 0.95).toInt()]
        var m2 = 0.0; var sd = 0.0
        for (i in 0 until n) if (valid[i]) { z[i] = z[i].coerceIn(lo, hi); m2 += z[i] }
        m2 /= cntV
        for (i in 0 until n) if (valid[i]) { sd += (z[i] - m2) * (z[i] - m2) }
        sd = sqrt(sd / cntV)
        if (sd < 1e-3) return null
        for (i in 0 until n) z[i] = if (valid[i]) ((z[i] - m2) / sd).toFloat() else 0f
        // مؤشر الترجمة (نسبة تغطية كل خانة 200ms) مع هامش ±R ثانية
        val R = 180_000L / 200L // ±180s
        val sLen = (n + 2 * R).toInt()
        val s = FloatArray(sLen)
        val base = minIdx - R
        for (c in cues) {
            val a = max(0L, c.s / 200L - base).toInt(); val b = min(sLen - 1L, (c.e / 200L) - base).toInt()
            if (b < 0 || a >= sLen) continue
            for (k in max(a, 0)..b) s[k] = 1f
        }
        var sMean = 0.0; for (v in s) sMean += v; sMean /= sLen
        for (k in 0 until sLen) s[k] = (s[k] - sMean).toFloat()
        fun corrAt(d: Int): Float { // إزاحة d خانات: كلام الصوت عند i يقابل ترجمة عند i-d
            var acc = 0f; var c = 0
            for (i in 0 until n) if (valid[i]) { val k = i - d + R.toInt(); if (k in 0 until sLen) { acc += z[i] * s[k]; c++ } }
            return if (c < cntV / 2) -1f else acc / c
        }
        val span = R.toInt()
        val scores = FloatArray(2 * span + 1)
        var best = -2f; var bestD = 0
        for (d in -span..span) { val sc = corrAt(d); scores[d + span] = sc; if (sc > best) { best = sc; bestD = d } }
        // أفضل قمة أخرى خارج ±3 ثوانٍ
        var second = -2f
        for (d in -span..span) if (abs(d - bestD) > 15 && scores[d + span] > second) second = scores[d + span]
        val sdS = sqrt(s.fold(0.0) { a, v -> a + v * v } / sLen).toFloat()
        val norm = if (sdS > 1e-4f) sdS else 1f
        val conf = (best - second) / norm
        if (best / norm < 0.08f || conf < 0.03f) return null
        // تحسين دقيق بدقة 50ms حول القمة
        val fineZ = HashMap<Long, Float>()
        for ((bk, e) in energy) { val ms = (bk * 50_000L - offsetUs) / 1000L; if (ms >= minIdx * 200L && ms < (maxIdx + 1) * 200L) fineZ[ms / 50L] = ln(e + 1e-4f) }
        if (fineZ.size < 1200) return Result(bestD * 200L, conf)
        var fm = 0.0; for (v in fineZ.values) fm += v; fm /= fineZ.size
        var fsd = 0.0; for (v in fineZ.values) fsd += (v - fm) * (v - fm); fsd = sqrt(fsd / fineZ.size)
        if (fsd < 1e-3) return Result(bestD * 200L, conf)
        val cuesSorted = cues.sortedBy { it.s }
        fun speaking(tMs: Long, dMs: Long): Boolean { // هل تُعرض ترجمة عند tMs لو أُزيحت dMs؟
            val q = tMs - dMs
            var lo2 = 0; var hi2 = cuesSorted.size - 1; var idx = -1
            while (lo2 <= hi2) { val mid = (lo2 + hi2) ushr 1; if (cuesSorted[mid].s <= q) { idx = mid; lo2 = mid + 1 } else hi2 = mid - 1 }
            for (j in idx downTo max(0, idx - 3)) if (q >= cuesSorted[j].s && q < cuesSorted[j].e) return true
            return false
        }
        var bestMs = bestD * 200L; var bestSc = -1e9
        var dMs = bestD * 200L - 400L
        while (dMs <= bestD * 200L + 400L) {
            var acc = 0.0; var cc = 0
            for ((i50, v) in fineZ) { acc += ((v - fm) / fsd) * (if (speaking(i50 * 50L, dMs)) 1.0 else -1.0); cc++ }
            val sc = acc / cc
            if (sc > bestSc) { bestSc = sc; bestMs = dMs }
            dMs += 50L
        }
        return Result(bestMs, conf)
    }
}
