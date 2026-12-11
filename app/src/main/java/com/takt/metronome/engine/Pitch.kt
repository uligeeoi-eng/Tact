package com.takt.metronome.engine

import com.takt.metronome.Clefs
import com.takt.metronome.NoteNames
import com.takt.metronome.OCTAVES_EN
import com.takt.metronome.OCTAVES_UK
import com.takt.metronome.clampTo
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * YIN pitch detection. Fast: the signal is averaged down to ~12 kHz and the search stops at the first minimum.
 * After a call [rms] holds the level (after DC/rumble removal) and [clarity] (0…1) how periodic the sound is (noise ≈ 0).
 */
class PitchDetector {
    var rms = 0f
        private set
    var clarity = 0f
        private set
    private var x = FloatArray(0)
    private var d = FloatArray(0)

    /** Returns the frequency in Hz or 0 when there is no pitch. [gate] is the minimum level. */
    fun detect(buf: FloatArray, len: Int, sr: Int, gate: Float): Float {
        val dec = max(1, (sr / 12000f).roundToInt())
        val n = len / dec
        if (x.size != n) x = FloatArray(n)
        var mean = 0f
        for (i in 0 until n) {
            var a = 0f
            for (k in 0 until dec) a += buf[i * dec + k]
            a /= dec
            x[i] = a
            mean += a
        }
        mean /= n
        var e = 0f
        var px = 0f
        var y = 0f                                           // remove DC and rumble/wind (one-pole high-pass ≈ 19 Hz)
        for (i in 0 until n) {
            val c = x[i] - mean
            y = c - px + .99f * y
            px = c
            x[i] = y
            e += y * y
        }
        rms = sqrt(e / n)
        clarity = 0f
        val minLevel = if (gate > 0f) gate else .0012f
        if (rms < minLevel) return 0f

        val fs = sr.toFloat() / dec
        val w = n shr 1
        val tMin = max(2, floor(fs / 1500f).toInt())
        val tMax = min(w - 2, floor(fs / MIN_HZ).toInt())
        if (d.size < tMax + 2) d = FloatArray(tMax + 2)
        var run = 0f
        var found = -1
        for (tau in 1..tMax + 1) {
            var s = 0f
            for (j in 0 until w) { val v = x[j] - x[j + tau]; s += v * v }
            run += s
            d[tau] = if (run != 0f) s * tau / run else 1f
            if (found < 0) {
                if (tau >= tMin && d[tau] < YIN_T) found = tau
            } else if (d[tau] >= d[tau - 1]) {                 // passed the minimum at tau-1
                val p = tau - 1
                val a = d[p - 1]; val b = d[p]; val c = d[p + 1]
                val den = a - 2 * b + c
                clarity = 1 - b
                return fs / (p + (if (den != 0f) (a - c) / (2 * den) else 0f))
            }
        }
        if (found > 0) { clarity = 1 - d[found]; return fs / found }
        return 0f
    }

    companion object {
        const val YIN_T = .18f
        const val MIN_HZ = 40f
    }
}

/** Note maths and staff geometry. A diatonic number d = octave*7 + step (C…B = 0…6); middle C4 has d = 28. */
object TunerMath {
    const val A4 = 440.0
    val NAMES = arrayOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
    val SOLFEGE = arrayOf("До", "До♯", "Ре", "Ре♯", "Мі", "Фа", "Фа♯", "Соль", "Соль♯", "Ля", "Ля♯", "Сі")
    private val STEP = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
    private val SUP = arrayOf("", "¹", "²", "³", "⁴", "⁵", "⁶", "⁷")
    private val SUB = arrayOf("", "₁", "₂", "₃")

    const val LEDGER_MAX = 3                                 // at most 3 ledger lines; further — only in the other clef
    const val S_MIN = -2 * LEDGER_MAX - 1                    // allowed half-steps from the bottom line: −7 … 15
    const val S_MAX = 8 + 2 * LEDGER_MAX + 1
    const val STAFF_Y0 = 110f
    const val STAFF_GAP = 12f

    fun midiOf(f: Double): Double = 69 + 12 * ln(f / A4) / ln(2.0)

    fun pitchClass(m: Int) = ((m % 12) + 12) % 12
    fun octave(m: Int) = Math.floorDiv(m, 12) - 1

    /** Scientific (C♯4) or classical Helmholtz (c¹; in Ukrainian — solfège: до¹). */
    fun noteName(m: Int, nn: NoteNames, lang: String): String {
        val pc = pitchClass(m)
        val oct = octave(m)
        if (nn == NoteNames.SCI) return NAMES[pc] + oct
        val n = if (lang == "uk") SOLFEGE[pc] else NAMES[pc]
        if (oct >= 3) return n.lowercase() + SUP[(oct - 3).clampTo(0, 7)]
        return n + SUB[(2 - oct).clampTo(0, 3)]
    }

    fun octaveName(oct: Int, lang: String): String = (if (lang == "uk") OCTAVES_UK else OCTAVES_EN)[oct.clampTo(0, 10)]

    /** Diatonic number of a MIDI note and whether it has a sharp. */
    fun diatonic(m: Int): Pair<Int, Boolean> {
        val pc = pitchClass(m)
        return (octave(m) * 7 + STEP[pc]) to (NAMES[pc].length > 1)
    }

    class Pos(val s: Int, val sharp: Boolean, val treble: Boolean)

    /** Position of a note on the grand staff (treble from C4 up, bass below); null if it needs >3 ledger lines. */
    fun histPos(m: Int): Pos? {
        val (d, sharp) = diatonic(m)
        val treble = d >= 28
        val s = d - (if (treble) Clefs.TREBLE_D_BOTTOM else Clefs.BASS_D_BOTTOM)
        if (s < S_MIN || s > S_MAX) return null
        return Pos(s, sharp, treble)
    }
}

/**
 * Turns raw detector frames into what the tuner shows and into the note history ("melodic dictation").
 * A note is written after ~160 ms of stable pitch. Weak/noisy frames are ignored (they neither confirm nor break a note),
 * a median of 3 and ±0.7-semitone hysteresis survive onset glitches and vibrato; the same note again is written after a fresh attack.
 */
class TunerBrain {
    class Out(val live: Boolean, val hz: Double, val quiet: Boolean, val newNote: Int?)

    private var f = 0.0
    private var seen = -1e9
    private var noise = .0013f
    var gate = .004f
        private set
    private var cand: Int? = null
    private var candAt = 0.0
    private var done = false
    private var gap = true
    private val q = ArrayList<Double>(4)
    private val rr = ArrayList<Float>(5)
    private var re = false
    private var reAt = 0.0
    private var lastM: Int? = null

    fun reset() { f = 0.0; seen = -1e9; cand = null; done = false; gap = true; q.clear(); rr.clear(); re = false; lastM = null; noise = .0013f; gate = .004f }
    fun forgetLast() { lastM = null }

    /** [now] in ms, [hz] raw detector output (0 = none), [r] level, [cl] clarity. */
    fun frame(now: Double, hz: Float, r: Float, cl: Float): Out {
        if (hz > 0f) {
            seen = now
            f = if (f > 0 && abs(12 * ln(hz / f) / ln(2.0)) < 1) (f + hz) / 2 else hz.toDouble()
        }
        val live = now - seen < 600
        if (!live) {                                          // adaptive noise floor: learned only while there is no note
            noise = if (r < noise) noise * .8f + r * .2f else min(.03f, noise + (r - noise) * .01f)
            gate = max(.0012f, noise * 3)
        }
        if (rr.size >= 4 && r > gate * 2 && r > 1.6f * (rr.minOrNull() ?: r)) {     // fresh attack = level jumps vs the last ~160 ms
            re = true; reAt = now; done = false; candAt = now
        }
        rr.add(r); if (rr.size > 4) rr.removeAt(0)
        val note = histFeed(now, hz, live, cl, r)
        return Out(live, if (live) f else 0.0, !live && r < gate, note)
    }

    private fun histFeed(now: Double, hz: Float, live: Boolean, cl: Float, r: Float): Int? {
        if (!live) { gap = true; cand = null; q.clear(); return null }
        if (hz <= 0f || cl < .88f || r < gate * 1.5f) return null
        q.add(TunerMath.midiOf(hz.toDouble())); if (q.size > 3) q.removeAt(0)
        val med = q.sorted()[q.size shr 1]
        var m = cand
        if (m == null || abs(med - m) > .7) m = med.roundToInt()
        if (m != cand) { cand = m; candAt = now; done = false; return null }
        if (done || now - candAt < HOLD_MS) return null
        done = true
        val again = re && now - reAt < 700
        re = false
        if (m == lastM && !gap && !again) return null
        lastM = m; gap = false
        return if (TunerMath.histPos(m) != null) m else null
    }

    companion object { const val HOLD_MS = 160.0 }
}
