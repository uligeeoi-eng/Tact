package com.takt.metronome

import com.takt.metronome.engine.BeatEvent
import com.takt.metronome.engine.BeatScheduler
import com.takt.metronome.engine.Limiter
import com.takt.metronome.engine.Synth
import org.junit.Assert
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/** The audio core runs without a device: the scheduler and the synthesiser only work on plain arrays. */
class EngineTest {
    private val sr = 48000
    private val block = 256

    /** Renders [seconds] of audio and returns the beats that were scheduled. */
    private fun run(sch: BeatScheduler, synth: Synth, seconds: Int, startFrame: Long = 0): Pair<List<BeatEvent>, Long> {
        val out = FloatArray(block)
        val beats = ArrayList<BeatEvent>()
        var frames = startFrame
        while (frames < startFrame + sr.toLong() * seconds) {
            sch.renderBlock(frames.toDouble() / sr, block)
            java.util.Arrays.fill(out, 0f)
            synth.render(out, block)
            while (true) { beats.add(sch.events.poll() ?: break) }
            frames += block
        }
        return beats to frames
    }

    private fun scheduler(s: Settings): Pair<BeatScheduler, Synth> {
        val synth = Synth(sr)
        val sch = BeatScheduler(synth, sr)
        sch.cfg = s
        sch.start(0.0)
        return sch to synth
    }

    @Test
    fun beatIntervalIsExact() {
        val (sch, synth) = scheduler(Settings(bpm = 120))
        val (beats, _) = run(sch, synth, 6)
        Assert.assertTrue("beats in 6 s: ${beats.size}", beats.size in 11..13)
        val worst = beats.zipWithNext { a, b -> abs(b.t - a.t - .5) }.max()
        Assert.assertTrue("interval error $worst", worst < 1e-6)
    }

    @Test
    fun accentsFollowThePattern() {
        val (sch, synth) = scheduler(Settings(bpm = 120, beats = 3, acc = listOf(Acc.F, Acc.P, Acc.MUTE)))
        val (beats, _) = run(sch, synth, 4)
        Assert.assertEquals(Acc.F, beats[0].a)
        Assert.assertEquals(Acc.P, beats[1].a)
        Assert.assertEquals(Acc.MUTE, beats[2].a)
        Assert.assertEquals(Acc.F, beats[3].a)
        Assert.assertEquals(0, beats[3].i)
    }

    @Test
    fun tempoChangeIsHeardWithinOneBeat() {
        val (sch, synth) = scheduler(Settings(bpm = 120))
        val (_, frames) = run(sch, synth, 3)
        sch.cfg = sch.cfg.copy(bpm = 240)
        val (beats, _) = run(sch, synth, 3, frames)
        val intervals = beats.zipWithNext { a, b -> b.t - a.t }.drop(1)
        Assert.assertTrue("intervals after the change: $intervals", intervals.all { abs(it - .25) < 1e-6 })
    }

    @Test
    fun rhythmTrainerSilencesBars() {
        val s = Settings(bpm = 240, beats = 2, acc = listOf(Acc.F, Acc.MF), tr = Trainer(true, 1, 1))
        val (sch, synth) = scheduler(s)
        val (beats, _) = run(sch, synth, 4)
        // bar 0 sounds, bar 1 is silent, bar 2 sounds …
        Assert.assertTrue(!beats[0].mu && !beats[1].mu)
        Assert.assertTrue(beats[2].mu && beats[3].mu)
        Assert.assertTrue(!beats[4].mu)
    }

    @Test
    fun tempoRampReachesTheTargetExactly() {
        val s = Settings(bpm = 100, beats = 2, acc = listOf(Acc.F, Acc.MF), rp = Ramp(true, 5, 2, 112))
        val (sch, synth) = scheduler(s)
        val out = FloatArray(block)
        var frames = 0L
        val seen = ArrayList<Int>()
        while (frames < sr * 40L) {
            sch.renderBlock(frames.toDouble() / sr, block)
            java.util.Arrays.fill(out, 0f); synth.render(out, block)
            while (true) { val r = sch.ramp.poll() ?: break; if (seen.lastOrNull() != r.bpm) seen.add(r.bpm) }
            while (sch.events.poll() != null) { /* drain */ }
            frames += block
        }
        Assert.assertTrue("seen $seen", seen.containsAll(listOf(105, 110, 112)) && seen.last() == 112)
        Assert.assertEquals(112, sch.cfg.bpm)
    }

    @Test
    fun everySoundIsAudibleAndFinite() {
        for (snd in Snd.entries) {
            val synth = Synth(sr)
            synth.trigger(10, 1f, 1f, snd)
            val out = FloatArray(4096)
            synth.render(out, out.size)
            var peak = 0f
            for (v in out) { Assert.assertTrue(v.isFinite()); peak = max(peak, abs(v)) }
            Assert.assertTrue("${snd.key} peak $peak", peak > .01f)
        }
    }

    @Test
    fun limiterNeverExceedsFullScale() {
        val synth = Synth(sr)
        val lim = Limiter(sr)
        val sch = BeatScheduler(synth, sr)
        sch.cfg = Settings(bpm = 200, vol = 1f)
        sch.start(0.0)
        val mix = FloatArray(block)
        val pcm = ShortArray(block)
        var peak = 0f
        var nonZero = 0
        var frames = 0L
        while (frames < sr * 3L) {
            sch.renderBlock(frames.toDouble() / sr, block)
            java.util.Arrays.fill(mix, 0f); synth.render(mix, block); lim.process(mix, pcm, block)
            for (v in pcm) { peak = max(peak, abs(v / 32768f)); if (v.toInt() != 0) nonZero++ }
            while (sch.events.poll() != null) { /* drain */ }
            frames += block
        }
        Assert.assertTrue("peak $peak", peak <= 1f && peak > .5f)
        Assert.assertTrue("non-zero samples $nonZero", nonZero > 1000)
    }
}
