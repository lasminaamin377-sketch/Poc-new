/*
 * Copyright (c) 2026 Banjarmadu. All rights reserved.
 */

package com.dbx.poc

import kotlin.math.log10

internal const val SR = 48000
internal const val FRAMES = 240 // 5 ms per putaran (dulu 10 ms) supaya tunda lebih pendek
internal const val BLOK_MS = FRAMES * 1000 / SR
internal const val BLOK_NS = FRAMES * 1_000_000_000L / SR

fun clip16(x: Float): Short =
    (if (x > 32767f) 32767f else if (x < -32768f) -32768f else x).toInt().toShort()

/**
 * Penyangga melingkar satu-penulis / satu-pembaca tanpa kunci.
 * Penulis = thread rekam, pembaca = thread mixer.
 */
class ShortRing(minSize: Int) {
    private val cap: Int
    private val mask: Long
    private val buf: ShortArray

    @Volatile private var head = 0L // total yang sudah ditulis
    @Volatile private var tail = 0L // total yang sudah dibaca

    init {
        var c = 1
        while (c < minSize) c = c shl 1
        cap = c
        mask = (c - 1).toLong()
        buf = ShortArray(c)
    }

    fun available(): Int = (head - tail).toInt()

    /** Tulis semua atau tidak sama sekali (supaya potongan tidak terpotong separuh). */
    fun writeAll(src: ShortArray, n: Int): Boolean {
        val h = head
        if (cap - (h - tail).toInt() < n) return false
        for (i in 0 until n) buf[((h + i) and mask).toInt()] = src[i]
        head = h + n
        return true
    }

    fun read(dst: ShortArray, n: Int): Int = read(dst, 0, n)

    fun read(dst: ShortArray, offset: Int, n: Int): Int {
        val t = tail
        val av = (head - t).toInt()
        val k = if (n < av) n else av
        for (i in 0 until k) dst[offset + i] = buf[((t + i) and mask).toInt()]
        tail = t + k
        return k
    }

    fun drop(n: Int) {
        val av = (head - tail).toInt()
        tail += if (n < av) n else av
    }
}

// ---------------------------------------------------------------- lampu LED

private val PEAK_STOPS = floatArrayOf(-70f, -50f, -30f, -14f, -6f, -1f)
private val GR_STOPS = floatArrayOf(0f, 0.5f, 2f, 4f, 7f, 10f)

// mati -> hijau redup -> hijau terang -> kuning -> jingga -> merah
private val LED_COLS = intArrayOf(
    0xFF1A2A1A.toInt(),
    0xFF1E6E2C.toInt(),
    0xFF35F05A.toInt(),
    0xFFFFE600.toInt(),
    0xFFFF8A00.toInt(),
    0xFFFF1E1E.toInt()
)

private fun mixColor(a: Int, b: Int, t: Float): Int {
    fun ch(s: Int): Int {
        val x = (a shr s) and 0xFF
        val y = (b shr s) and 0xFF
        return (x + (y - x) * t).toInt()
    }
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private fun ramp(v: Float, stops: FloatArray): Int {
    if (v <= stops[0]) return LED_COLS[0]
    for (i in 1 until stops.size) {
        if (v <= stops[i]) {
            val t = (v - stops[i - 1]) / (stops[i] - stops[i - 1])
            return mixColor(LED_COLS[i - 1], LED_COLS[i], t)
        }
    }
    return LED_COLS[LED_COLS.size - 1]
}

/** Puncak dalam dBFS -> warna lampu. */
fun ledColorPeak(db: Float): Int = ramp(db, PEAK_STOPS)

/** Seberapa besar limiter menekan (dB) -> warna lampu. */
fun ledColorGr(reductionDb: Float): Int = ramp(reductionDb, GR_STOPS)

/** Kekuatan cahaya (0..1) dari dBFS, untuk pendar di sekitar lampu. */
fun ledGlowPeak(db: Float): Float = ((db + 60f) / 50f).coerceIn(0f, 1f)

fun peakToDb(p: Int): Float = if (p <= 0) -100f else 20f * log10(p / 32768f)


import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

val EQ16_FREQS = floatArrayOf(25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f, 1000f, 1600f, 2500f, 4000f, 6300f, 10000f, 16000f, 20000f)
val EQ16_LABELS = arrayOf("25", "40", "63", "100", "160", "250", "400", "630", "1k", "1.6k", "2.5k", "4k", "6.3k", "10k", "16k", "20k")

class BiquadFilter {
    @Volatile var b0 = 1f; @Volatile var b1 = 0f; @Volatile var b2 = 0f
    @Volatile var a1 = 0f; @Volatile var a2 = 0f
    private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f

    fun setParams(freq: Float, gainDb: Float, q: Float, type: Int) {
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = (2.0 * PI * freq / SR).toFloat()
        val cs = cos(w0); val sn = sin(w0); val alpha = sn / (2f * q)
        val nb0: Float; val nb1: Float; val nb2: Float; val na0: Float; val na1: Float; val na2: Float
        if (type == 1) { // lowshelf
            val sq = 2f * sqrt(a) * alpha
            nb0 = a * ((a + 1f) - (a - 1f) * cs + sq); nb1 = 2f * a * ((a - 1f) - (a + 1f) * cs); nb2 = a * ((a + 1f) - (a - 1f) * cs - sq)
            na0 = (a + 1f) + (a - 1f) * cs + sq; na1 = -2f * ((a - 1f) + (a + 1f) * cs); na2 = (a + 1f) + (a - 1f) * cs - sq
        } else if (type == 2) { // highshelf
            val sq = 2f * sqrt(a) * alpha
            nb0 = a * ((a + 1f) + (a - 1f) * cs + sq); nb1 = -2f * a * ((a - 1f) + (a + 1f) * cs); nb2 = a * ((a + 1f) + (a - 1f) * cs - sq)
            na0 = (a + 1f) - (a - 1f) * cs + sq; na1 = 2f * ((a - 1f) - (a + 1f) * cs); na2 = (a + 1f) - (a - 1f) * cs - sq
        } else { // peaking
            nb0 = 1f + alpha * a; nb1 = -2f * cs; nb2 = 1f - alpha * a
            na0 = 1f + alpha / a; na1 = -2f * cs; na2 = 1f - alpha / a
        }
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0
    }

    fun process(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }
}

class Eq16Bank {
    private val filters = Array(16) { BiquadFilter() }
    init { updateAll(FloatArray(16)) }
    fun updateAll(gainsDb: FloatArray) {
        for (i in 0 until 16) {
            val g = if (i < gainsDb.size) gainsDb[i] else 0f
            val tp = if (i == 0) 1 else if (i == 15) 2 else 0
            filters[i].setParams(EQ16_FREQS[i], g, 2.1f, tp)
        }
    }
    fun process(inp: Float): Float {
        var x = inp
        for (i in 0 until 16) x = filters[i].process(x)
        return x
    }
}

/** Input 1 FX: EQ 16-Pita Stereo + Loudness + Clarity + Stereo Widener */
class Input1Dsp {
    val eqL = Eq16Bank()
    val eqR = Eq16Bank()
    @Volatile var loud = 0f
    @Volatile var clar = 0f
    @Volatile var wide = 0f
    private var lpL = 0f; private var lpR = 0f
    private val wBufL = FloatArray(640); private val wBufR = FloatArray(640)
    private var wIdx = 0

    fun processStereo(inL: Float, inR: Float, outLR: FloatArray) {
        var l = eqL.process(inL)
        var r = eqR.process(inR)
        val ld = loud; val cl = clar; val wd = wide
        if (ld > 0.001f) {
            l = l * (1f + ld * 0.35f) + tanh(l * (1f + ld)) * 0.12f * ld
            r = r * (1f + ld * 0.35f) + tanh(r * (1f + ld)) * 0.12f * ld
        }
        if (cl > 0.001f) {
            lpL = lpL * 0.75f + l * 0.25f; lpR = lpR * 0.75f + r * 0.25f
            l += (l - lpL) * (cl * 0.85f); r += (r - lpR) * (cl * 0.85f)
        }
        wBufL[wIdx] = l; wBufR[wIdx] = r
        val tapL = wBufR[(wIdx + 320) % 640]; val tapR = wBufL[(wIdx + 320) % 640]
        wIdx = (wIdx + 1) % 640
        val mid = (l + r) * 0.5f
        val side = (l - r) * 0.5f * (1f + wd * 0.8f) + (tapL - tapR) * (wd * 0.35f)
        outLR[0] = mid + side
        outLR[1] = mid - side
    }
}

/** Input 2 FX: EQ 16-Pita Mono + Alesis MidiVerb 4 Engine */
class Input2Dsp {
    val eq = Eq16Bank()
    @Volatile var preset = 1
    @Volatile var revMix = 0.25f
    @Volatile var revDecay = 0.55f
    private val dlyL = FloatArray(4800); private val dlyR = FloatArray(5300)
    private var idxL = 0; private var idxR = 0
    private var ap1 = 0f; private var ap2 = 0f; private var lpL = 0f; private var lpR = 0f

    fun processMonoToStereo(monoIn: Float, outLR: FloatArray) {
        val x = eq.process(monoIn)
        val mix = revMix; val dec = revDecay; val pr = preset
        val fb = 0.35f + dec * 0.52f
        val damp = if (pr == 2) 0.55f else if (pr == 0) 0.25f else 0.35f
        val apIn = x + 0.5f * ap1; ap1 = x - 0.5f * ap1
        val apOut = apIn + 0.5f * ap2; ap2 = apIn - 0.5f * ap2
        val tL = dlyL[idxL]; val tR = dlyR[idxR]
        lpL = lpL * damp + tL * (1f - damp)
        lpR = lpR * damp + tR * (1f - damp)
        dlyL[idxL] = apOut + lpR * fb
        dlyR[idxR] = apOut + lpL * fb
        idxL = (idxL + 1) % dlyL.size
        idxR = (idxR + 1) % dlyR.size
        val dry = 1f - mix * 0.4f
        outLR[0] = x * dry + lpL * mix
        outLR[1] = x * dry + lpR * mix
    }
}
