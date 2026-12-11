package com.takt.metronome.engine

import com.takt.metronome.Snd
import com.takt.metronome.Wave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Tiny sample-accurate synthesiser: a fixed pool of voices (no allocation while playing).
 * Sounds are triggered with a sample offset inside the block that is rendered next.
 * Port of the WebAudio sounds of the original app: square / triangle / sine / kick sweep / filtered noise "hat".
 */
class Synth(private val sr: Int) {
    private class Voice {
        @JvmField var active = false
        @JvmField var delay = 0
        @JvmField var wave = Wave.SINE
        @JvmField var kick = false
        @JvmField var phase = 0.0
        @JvmField var freq = 0.0
        @JvmField var freqMul = 1.0
        @JvmField var gain = 0.0
        @JvmField var gainMul = 1.0
        @JvmField var left = 0
        // hat: noise position and high-pass biquad
        @JvmField var npos = 0
        @JvmField var b0 = 0.0
        @JvmField var b1 = 0.0
        @JvmField var b2 = 0.0
        @JvmField var a1 = 0.0
        @JvmField var a2 = 0.0
        @JvmField var z1 = 0.0
        @JvmField var z2 = 0.0
    }

    private val voices = Array(48) { Voice() }
    private var next = 0
    private val noise = FloatArray((sr * .08).roundToInt()).also {
        var seed = 0x2545F491L
        for (i in it.indices) {                      // xorshift: cheap, deterministic white noise
            seed = seed xor (seed shl 13) xor (seed ushr 7)
            seed = seed xor (seed shl 17)
            it[i] = ((seed and 0xFFFFFF).toInt() / 8388607.5f) - 1f
        }
    }

    /** Starts a sound [offset] samples after the start of the next rendered block. [level] is the final linear level. */
    fun trigger(offset: Int, level: Float, pitch: Float, snd: Snd) {
        if (level <= 0f) return
        var v = voices.firstOrNull { !it.active }
        if (v == null) { v = voices[next]; next = (next + 1) % voices.size }   // steal the oldest
        v.active = true
        v.delay = max(0, offset)
        v.wave = snd.wave
        v.phase = 0.0
        v.z1 = 0.0; v.z2 = 0.0; v.npos = 0
        v.kick = snd == Snd.KICK
        val dur = snd.dur.toDouble()
        if (snd.wave == Wave.NOISE) {
            val f0 = 6000.0 * pitch
            val w0 = 2 * PI * f0 / sr
            val q = 10.0.pow(1.0 / 20.0)             // WebAudio default Q = 1 dB for high-pass
            val alpha = sin(w0) / (2 * q)
            val c = cos(w0)
            val a0 = 1 + alpha
            v.b0 = (1 + c) / 2 / a0; v.b1 = -(1 + c) / a0; v.b2 = (1 + c) / 2 / a0
            v.a1 = -2 * c / a0; v.a2 = (1 - alpha) / a0
            v.gain = level.toDouble()
            v.gainMul = (.001 / v.gain).pow(1.0 / (dur * sr))
            v.left = noise.size
        } else {
            v.freq = snd.freq * pitch.toDouble()
            v.freqMul = if (v.kick) (40.0 / v.freq).pow(1.0 / (dur * sr)) else 1.0
            v.gain = max(level * (if (snd.wave == Wave.SQUARE) .5 else 1.0), .0002)
            v.gainMul = (.001 / v.gain).pow(1.0 / (dur * sr))
            v.left = ((dur + .02) * sr).roundToInt()
        }
    }

    /** Adds all voices into [out] (which must be zeroed by the caller). */
    fun render(out: FloatArray, n: Int) {
        for (v in voices) {
            if (!v.active) continue
            if (v.delay >= n) { v.delay -= n; continue }
            var i = v.delay
            v.delay = 0
            when (v.wave) {
                Wave.NOISE -> while (i < n && v.left > 0) {
                    val x = noise[v.npos++].toDouble()
                    val y = v.b0 * x + v.z1
                    v.z1 = v.b1 * x - v.a1 * y + v.z2
                    v.z2 = v.b2 * x - v.a2 * y
                    out[i++] += (y * v.gain).toFloat()
                    v.gain *= v.gainMul
                    v.left--
                }
                else -> {
                    val twoPi = 2 * PI
                    while (i < n && v.left > 0) {
                        val dt = v.freq / sr
                        val p = v.phase
                        val s = when (v.wave) {
                            Wave.SQUARE -> {
                                var q = if (p < .5) 1.0 else -1.0
                                q += blep(p, dt) - blep((p + .5) % 1.0, dt)
                                q
                            }
                            Wave.TRIANGLE -> if (p < .25) 4 * p else if (p < .75) 2 - 4 * p else 4 * p - 4
                            else -> sin(twoPi * p)
                        }
                        out[i++] += (s * v.gain).toFloat()
                        var np = p + dt
                        if (np >= 1.0) np -= 1.0
                        v.phase = np
                        v.gain *= v.gainMul
                        if (v.kick) v.freq *= v.freqMul
                        v.left--
                    }
                }
            }
            if (v.left <= 0) v.active = false
        }
    }

    /** PolyBLEP correction: removes the harshest aliasing of the naive square wave. */
    private fun blep(t: Double, dt: Double): Double = when {
        t < dt -> { val x = t / dt; x + x - x * x - 1.0 }
        t > 1.0 - dt -> { val x = (t - 1.0) / dt; x * x + x + x + 1.0 }
        else -> 0.0
    }
}

/**
 * Master stage: gain 3 and a look-ahead peak limiter (≈ the compressor of the original: -1 dB, ratio 20,
 * 100 ms release). Converts to 16-bit PCM.
 */
class Limiter(sr: Int) {
    private val look = 64
    private val ring = FloatArray(look)
    private var pos = 0
    private var env = 0f
    private var gain = 1f
    private val relK = exp(-1.0 / (.1 * sr)).toFloat()
    private val atkK = exp(-1.0 / (.0007 * sr)).toFloat()
    private val thr = .891f      // -1 dBFS

    fun process(buf: FloatArray, out: ShortArray, n: Int) {
        for (i in 0 until n) {
            val x = buf[i] * MASTER
            val ax = abs(x)
            env = if (ax > env) ax else env * relK                    // instant attack: the delay line gives the look-ahead
            val target = if (env > thr) thr * (env / thr).pow(1f / 20f) / env else 1f
            gain = if (target < gain) target + (gain - target) * atkK else target + (gain - target) * relK
            val d = ring[pos]
            ring[pos] = x
            pos = if (pos + 1 == look) 0 else pos + 1
            var y = d * gain
            if (y > 1f) y = 1f else if (y < -1f) y = -1f
            out[i] = (y * 32767f).toInt().toShort()
        }
    }

    companion object { const val MASTER = 3f }
}
