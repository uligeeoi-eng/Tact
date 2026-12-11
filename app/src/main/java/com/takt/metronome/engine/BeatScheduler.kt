package com.takt.metronome.engine

import com.takt.metronome.Acc
import com.takt.metronome.Settings
import com.takt.metronome.clampTo
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.pow
import kotlin.math.roundToInt

/** A beat for the picture/vibration. Times are in seconds of the audio timeline. */
class BeatEvent(
    @JvmField val t: Double, d: Double, @JvmField val a: Acc, @JvmField val i: Int,
    @JvmField val c: Int, @JvmField val mu: Boolean, bs: Double, bd: Double
) {
    @Volatile @JvmField var d: Double = d      // beat length (tempo may change inside the beat)
    @Volatile @JvmField var bs: Double = bs    // start of the bar
    @Volatile @JvmField var bd: Double = bd    // bar length
    @JvmField var vb = false                   // vibration already fired
}

/** Spoken word to be started at time [t] (idx < 0 → "and"). */
class SpeakEvent(@JvmField val t: Double, @JvmField val idx: Int)

/** Tempo ramp changed the tempo (or just moved to the next bar). */
class RampEvent(@JvmField val bpm: Int, @JvmField val targetHit: Boolean)

/**
 * Beat scheduler. Position is a PHASE inside the beat (frac), so any change (tempo, volume, subdivision,
 * polyrhythm…) is heard in the next block (~5 ms), never one beat or one bar later.
 * Called by the audio thread once per block; creates sounds only inside that block.
 */
class BeatScheduler(private val synth: Synth, private val sr: Int) {
    @Volatile @JvmField var cfg: Settings = Settings()
    @Volatile @JvmField var foreground = true
    @Volatile @JvmField var canSpeak = false

    val events = ConcurrentLinkedQueue<BeatEvent>()
    val speech = ConcurrentLinkedQueue<SpeakEvent>()
    val ramp = ConcurrentLinkedQueue<RampEvent>()
    val barCount = AtomicInteger(0)
    @Volatile @JvmField var rampBars = 0

    private var schedTime = 0.0
    private var frac = 0.0
    private var beat = 0
    private var bar = 0
    private var barDone = 0
    private var evCount = 0
    private var curEv: BeatEvent? = null

    fun start(firstBlockTime: Double) {
        schedTime = firstBlockTime + .03
        frac = 0.0; beat = 0; bar = 0; barDone = 0; evCount = 0; rampBars = 0
        curEv = null
        events.clear(); speech.clear(); ramp.clear()
    }

    /** Creates everything that falls into the block [blockStart, blockStart + n / sr). */
    fun renderBlock(blockStart: Double, n: Int) {
        val end = blockStart + n.toDouble() / sr
        if (schedTime < blockStart - .05) schedTime = blockStart          // was stalled: do not burst
        while (schedTime < end - 1e-9) {
            val s = cfg
            if (beat >= s.beats) beat = 0
            val d = s.beatDur
            val f1 = minOf(1.0, frac + (end - schedTime) / d)
            slice(s, blockStart, schedTime, d, frac, f1)
            schedTime += (f1 - frac) * d
            if (f1 < 1.0) { frac = f1; break }
            frac = 0.0
            if (++beat >= s.beats) {
                beat = 0
                bar++
                if (bar > barDone) { barDone = bar; onBar() }
            }
        }
    }

    private fun onBar() {
        val r = cfg.rp
        if (r.on && cfg.bpm != r.target) {
            if (++rampBars >= r.every) {
                rampBars = 0
                val bpm = cfg.bpm
                var nb = bpm + (if (r.target > bpm) 1 else -1) * r.step
                var hit = false
                if ((r.target - bpm) * (r.target - nb) <= 0) { nb = r.target; hit = true }
                nb = nb.clampTo(com.takt.metronome.Bpm.MIN, com.takt.metronome.Bpm.MAX)
                cfg = cfg.copy(bpm = nb)
                ramp.add(RampEvent(nb, hit))
            } else ramp.add(RampEvent(cfg.bpm, false))
        }
        barCount.incrementAndGet()
    }

    private fun level(v: Float, vol: Float) = v * 2.5f * vol.pow(1.2f)

    private fun fire(blockStart: Double, time: Double, v: Float, pitch: Float, s: Settings, snd: com.takt.metronome.Snd) {
        if (v <= 0f) return
        val off = ((time - blockStart) * sr).roundToInt()
        synth.trigger(off, level(v, s.vol), pitch, snd)
    }

    /** Sounds, picture and voice for positions [a, b) of the current beat (t0 = time of position a). */
    private fun slice(s: Settings, blockStart: Double, t0: Double, d: Double, a: Double, b: Double) {
        val accent = s.acc.getOrNull(beat) ?: Acc.MF
        val silent = s.tr.on && bar % (s.tr.play + s.tr.mute) >= s.tr.play
        fun at(f: Double) = t0 + (f - a) * d

        if (!silent) {
            for (i in s.sm.indices) {
                if (!s.sm[i]) continue
                val f = i.toDouble() / s.sn
                if (f >= a && f < b) {
                    if (i > 0) fire(blockStart, at(f), s.sv, .8f, s, s.sound)
                    else fire(blockStart, at(f), accent.vol, accent.pitch, s, s.sound)
                }
            }
            if (s.pl.on) for (j in 0 until s.pl.n) {
                val f = j.toDouble() * s.beats / s.pl.n - beat       // 2nd voice: position inside THIS beat
                if (f >= a && f < b) fire(blockStart, at(f), .9f, if (j > 0) 1f else 1.15f, s, s.pl.snd)
            }
        }

        if (a == 0.0) {                                               // the beat starts in this slice
            val ev = BeatEvent(t0, d, accent, beat, evCount++, silent, t0, s.beats * d)
            curEv = ev
            if (foreground) events.add(ev)
            if (s.voice && !silent && foreground && canSpeak) {
                val half = s.cnt == com.takt.metronome.Cnt.H
                if ((if (half) d / 2 else d) >= .37) {
                    speech.add(SpeakEvent(t0, beat))
                    if (half) speech.add(SpeakEvent(t0 + d / 2, -1))
                }
            }
        }
        curEv?.let { it.d = d; it.bs = it.t - it.i * d; it.bd = s.beats * d }     // tempo may change inside the beat
    }
}
