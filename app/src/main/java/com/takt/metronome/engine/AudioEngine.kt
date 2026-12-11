package com.takt.metronome.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Process
import com.takt.metronome.Settings
import kotlin.math.max

/**
 * The metronome's sound card: a high-priority thread renders the sound in small blocks (~5 ms) straight into a
 * low-latency [AudioTrack]. Every click starts on an exact sample, so timing does not depend on UI, timers or the garbage collector.
 */
class AudioEngine {
    @Volatile private var track: AudioTrack? = null
    @Volatile private var thread: Thread? = null
    @Volatile private var running = false
    @Volatile var scheduler: BeatScheduler? = null
        private set
    @Volatile private var sr = 48000
    private val ts = AudioTimestamp()

    @Volatile var cfg: Settings = Settings()
        set(v) { field = v; scheduler?.cfg = v }

    @Volatile var foreground = true
        set(v) { field = v; scheduler?.foreground = v }

    @Volatile var canSpeak = false
        set(v) { field = v; scheduler?.canSpeak = v }

    val isRunning: Boolean get() = running

    @Synchronized
    fun start(settings: Settings) {
        if (running) return
        cfg = settings
        val rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).takeIf { it > 0 } ?: 48000
        sr = rate
        val synth = Synth(rate)
        val sch = BeatScheduler(synth, rate)
        sch.cfg = cfg; sch.foreground = foreground; sch.canSpeak = canSpeak
        scheduler = sch

        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(max(minBuf, BLOCK * 2 * 8))
            .build()
        t.setBufferSizeInFrames(minOf(t.bufferCapacityInFrames, BLOCK * 4))
        track = t
        running = true
        val th = Thread({ loop(t, synth, sch, rate) }, "takt-audio")
        th.priority = Thread.MAX_PRIORITY
        thread = th
        th.start()
    }

    @Synchronized
    fun stop() {
        if (!running && thread == null) return
        running = false
        try { thread?.join(500) } catch (_: InterruptedException) {}
        thread = null
        track = null
        scheduler = null
    }

    private fun loop(t: AudioTrack, synth: Synth, sch: BeatScheduler, rate: Int) {
        try { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (_: Exception) {}
        val limiter = Limiter(rate)
        val mix = FloatArray(BLOCK)
        val pcm = ShortArray(BLOCK)
        var frames = 0L
        var lastUnderruns = 0
        sch.start(0.0)
        try {
            var started = false
            while (running) {
                sch.renderBlock(frames.toDouble() / rate, BLOCK)
                java.util.Arrays.fill(mix, 0f)
                synth.render(mix, BLOCK)
                limiter.process(mix, pcm, BLOCK)
                var off = 0
                while (off < BLOCK && running) {
                    val w = t.write(pcm, off, BLOCK - off, AudioTrack.WRITE_BLOCKING)
                    if (w < 0) return
                    off += w
                }
                frames += BLOCK
                if (!started) { t.play(); started = true }
                val u = t.underrunCount                       // glitch → grow the safety buffer a little
                if (u != lastUnderruns) {
                    lastUnderruns = u
                    t.setBufferSizeInFrames(minOf(t.bufferCapacityInFrames, t.bufferSizeInFrames + BLOCK))
                }
            }
        } catch (_: Exception) {
        } finally {
            try { t.pause(); t.flush() } catch (_: Exception) {}
            try { t.release() } catch (_: Exception) {}
        }
    }

    /** Seconds of the audio timeline that are being heard RIGHT NOW (hardware-accurate when the device reports it). */
    fun now(): Double {
        val t = track ?: return 0.0
        return try {
            if (t.getTimestamp(ts)) {
                val frames = ts.framePosition + (System.nanoTime() - ts.nanoTime) * sr / 1e9
                frames / sr
            } else (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL).toDouble() / sr
        } catch (_: Exception) { 0.0 }
    }

    companion object { const val BLOCK = 256 }
}
