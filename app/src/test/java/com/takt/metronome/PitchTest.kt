package com.takt.metronome

import com.takt.metronome.engine.PitchDetector
import com.takt.metronome.engine.TunerBrain
import com.takt.metronome.engine.TunerMath
import org.junit.Assert
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class PitchTest {
    private fun tone(hz: Double, sr: Int): FloatArray =
        FloatArray(4096) { i -> (.3 * sin(2 * PI * hz * i / sr) + .15 * sin(2 * PI * 2 * hz * i / sr)).toFloat() }

    @Test
    fun yinFindsPureAndRichTones() {
        val det = PitchDetector()
        for (sr in intArrayOf(44100, 48000)) {
            for (hz in doubleArrayOf(82.41, 110.0, 261.63, 440.0, 880.0, 1318.5)) {
                val f = det.detect(tone(hz, sr), 4096, sr, .004f)
                Assert.assertTrue("sr=$sr ${hz}Hz -> $f", abs(f - hz) / hz < .01)
            }
        }
    }

    @Test
    fun silenceAndNoiseGiveNoNote() {
        val det = PitchDetector()
        Assert.assertEquals(0f, det.detect(FloatArray(4096), 4096, 44100, .004f), 0f)
        val rnd = java.util.Random(1)
        val noise = FloatArray(4096) { (rnd.nextFloat() * .2f - .1f) }
        val f = det.detect(noise, 4096, 44100, .004f)
        Assert.assertTrue("noise: f=$f clarity=${det.clarity}", f == 0f || det.clarity < .88f)
    }

    @Test
    fun noteNames() {
        Assert.assertEquals("A4", TunerMath.noteName(69, NoteNames.SCI, "en"))
        Assert.assertEquals("C♯5", TunerMath.noteName(73, NoteNames.SCI, "en"))
        Assert.assertEquals("c¹", TunerMath.noteName(60, NoteNames.CLS, "en"))
        Assert.assertEquals("ля¹", TunerMath.noteName(69, NoteNames.CLS, "uk"))
        Assert.assertEquals("c", TunerMath.noteName(48, NoteNames.CLS, "en"))   // small octave
        Assert.assertEquals("C", TunerMath.noteName(36, NoteNames.CLS, "en"))   // great octave
        Assert.assertEquals("C₁", TunerMath.noteName(24, NoteNames.CLS, "en"))  // contra octave
    }

    @Test
    fun staffPositions() {
        val c4 = TunerMath.histPos(60)!!
        Assert.assertTrue(c4.treble && c4.s == -2)           // middle C: first ledger line below the treble staff
        val b3 = TunerMath.histPos(59)!!
        Assert.assertTrue(!b3.treble && b3.s == 9)           // B3: the space above the bass staff
        Assert.assertNull(TunerMath.histPos(110))
    }

    @Test
    fun steadyNoteIsWrittenOnce() {
        val brain = TunerBrain()
        val notes = ArrayList<Int>()
        var now = 0.0
        repeat(40) {
            brain.frame(now, 440f, .05f, .95f).newNote?.let { notes.add(it) }
            now += 40.0
        }
        Assert.assertEquals(listOf(69), notes)
    }
}
