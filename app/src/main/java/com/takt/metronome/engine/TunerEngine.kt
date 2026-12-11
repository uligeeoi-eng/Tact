package com.takt.metronome.engine

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.Process
import kotlin.math.max

/**
 * Microphone → pitch. A background thread keeps the last 4096 samples and analyses them ~25 times a second;
 * results are delivered on the main thread. The caller must hold the RECORD_AUDIO permission.
 */
@SuppressLint("MissingPermission")
class TunerEngine(private val onResult: (TunerBrain.Out, Float, Float) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var thread: Thread? = null
    val brain = TunerBrain()

    val isRunning: Boolean get() = running

    /** Returns false if the microphone could not be opened. */
    @Synchronized
    fun start(): Boolean {
        if (running) return true
        val sr = 44100
        val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        if (min <= 0) return false
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, max(min, 16384 * 4))
        } catch (e: Exception) { return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        brain.reset()
        running = true
        val th = Thread({ loop(rec, sr) }, "takt-tuner")
        thread = th
        th.start()
        return true
    }

    @Synchronized
    fun stop() {
        running = false
        try { thread?.join(400) } catch (_: InterruptedException) {}
        thread = null
        main.removeCallbacksAndMessages(null)
    }

    private fun loop(rec: AudioRecord, sr: Int) {
        try { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) } catch (_: Exception) {}
        val win = FloatArray(WINDOW)
        val chunk = FloatArray(sr / 25)                       // ≈ 40 ms
        val det = PitchDetector()
        try {
            rec.startRecording()
            while (running) {
                var got = 0
                while (got < chunk.size && running) {
                    val r = rec.read(chunk, got, chunk.size - got, AudioRecord.READ_BLOCKING)
                    if (r < 0) return
                    got += r
                }
                System.arraycopy(win, chunk.size, win, 0, WINDOW - chunk.size)
                System.arraycopy(chunk, 0, win, WINDOW - chunk.size, chunk.size)
                val hz = det.detect(win, WINDOW, sr, brain.gate)
                val out = brain.frame(System.nanoTime() / 1e6, hz, det.rms, det.clarity)
                val rms = det.rms; val cl = det.clarity
                main.post { if (running) onResult(out, rms, cl) }
            }
        } catch (_: Exception) {
        } finally {
            try { rec.stop() } catch (_: Exception) {}
            rec.release()
        }
    }

    companion object { const val WINDOW = 4096 }
}
