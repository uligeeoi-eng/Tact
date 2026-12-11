package com.takt.metronome

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.takt.metronome.engine.AudioEngine
import com.takt.metronome.engine.BeatEvent
import com.takt.metronome.engine.TunerEngine
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class Toast(val text: String, val ms: Long, val id: Int)

class DialogSpec(val title: String, val text: String, val yes: String, val no: String?, val onResult: (Boolean) -> Unit)

/** What the activity must provide: the microphone permission. */
interface PermissionHost {
    fun hasMic(): Boolean
    fun requestMic(cb: (Boolean) -> Unit)
    fun micRationale(): Boolean
}

/** Values that change every frame; the canvas reads them only while drawing, so nothing recomposes 60 times a second. */
class VisualState {
    var glow by mutableFloatStateOf(0f)
    var overlay by mutableFloatStateOf(0f)
    var overlayKind by mutableIntStateOf(0)       // 0 = soft colour, 1 = strong colour, 2 = white flash
    var armDeg by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)
    var curBeat by mutableIntStateOf(-1)
    var silent by mutableStateOf(false)
    var dragging by mutableStateOf(false)

    fun reset() { glow = 0f; overlay = 0f; armDeg = 0f; phase = 0f; curBeat = -1; silent = false }
}

/** Single source of truth of the whole app: settings, templates, timers, tuner, overlays and the link to the audio engine. */
class AppModel(private val app: Application) {
    private val main = Handler(Looper.getMainLooper())
    val store = Store(app)
    val engine = AudioEngine()
    val vis = VisualState()
    var host: PermissionHost? = null

    var s by mutableStateOf(store.loadSettings())
        private set
    var songs by mutableStateOf(store.loadSongs())
        private set
    var curSong by mutableIntStateOf(-1)
    var tab by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
        private set
    var toastMsg by mutableStateOf<Toast?>(null)
        private set
    var sheetOpen by mutableStateOf(false)
    var stageOpen by mutableStateOf(false)
    var dialog by mutableStateOf<DialogSpec?>(null)
        private set
    var today by mutableIntStateOf(0)
        private set
    var sess by mutableIntStateOf(0)
        private set
    var rampBars by mutableIntStateOf(0)
        private set

    // tuner
    var tunerOn by mutableStateOf(false)
        private set
    var tunerHz by mutableDoubleStateOf(0.0)
        private set
    var tunerMsg by mutableStateOf("")
        private set
    val hist = mutableStateListOf<Int>()

    private var foreground = true
    private var toastId = 0
    private var lastEv: BeatEvent = IDLE
    private var testVoiceOnReady = false

    private val tunerEngine = TunerEngine { out, _, _ ->
        tunerHz = out.hz
        tunerMsg = if (out.live) "" else if (out.quiet) "tn_quiet" else "tn_unk"
        out.newNote?.let { hist.add(it); if (hist.size > HIST_MAX) hist.removeAt(0) }
    }

    private val speech = SpeechCounter(app) { key ->
        main.post {
            toast(key, 5000)
            if (key == "voice_na") { update { it.copy(voice = false) }; engine.canSpeak = false }
        }
    }.also { sp ->
        sp.onReady = {
            engine.canSpeak = true
            if (testVoiceOnReady) { testVoiceOnReady = false; sp.speakNow(s.lang, 0) }
        }
    }

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    private val reduceMotion: Boolean
        get() = android.provider.Settings.Global.getFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    fun t(key: String, vararg a: Any?): String = tr(s.lang, key, *a)

    // ───────────────────────── settings ─────────────────────────

    private val saver = Runnable { store.saveSettings(s) }

    /** Applies a change to the settings: the audio thread picks it up within ~5 ms. */
    fun update(f: (Settings) -> Settings) {
        s = f(s).fixed()
        engine.cfg = s
        main.removeCallbacks(saver)
        main.postDelayed(saver, 400)
    }

    fun flush() { main.removeCallbacks(saver); store.saveSettings(s); store.savePractice(dayKey, today) }

    fun setBpm(v: Double) { val n = v.roundToInt().clampTo(Bpm.MIN, Bpm.MAX); if (n != s.bpm) update { it.copy(bpm = n) } }

    fun cycleAccent(i: Int) = update { st -> st.copy(acc = st.acc.mapIndexed { k, a -> if (k == i) a.next() else a }) }

    fun setVoice(on: Boolean) {
        if (on) {
            speech.ensure()
            if (!speech.available) { toast("voice_na", 4000); return }
            if (speech.ready) speech.speakNow(s.lang, 0) else testVoiceOnReady = true
        }
        update { it.copy(voice = on) }
        engine.canSpeak = speech.ready
    }

    fun setVibration(on: Boolean) {
        if (on && !buzz(300)) { toast("vib_na", 5000); return }
        update { it.copy(vib = on) }
    }

    fun setLang(l: String) { speech.languageChanged(); update { it.copy(lang = l) } }

    fun resetSettings() {
        val lang = s.lang
        rampBars = 0
        update { DEFAULT.copy(lang = lang) }
        toast("reset_done")
    }

    fun onRampEnabled(on: Boolean) { if (on) rampBars = 0 }

    private fun buzz(ms: Long): Boolean {
        val v = vibrator ?: return false
        if (!v.hasVibrator()) return false
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        return true
    }

    // ───────────────────────── toast & dialog ─────────────────────────

    fun toast(key: String, ms: Long = 2400, vararg a: Any?) { toastMsg = Toast(t(key, *a), ms, ++toastId) }
    fun toastText(text: String, ms: Long = 2400) { toastMsg = Toast(text, ms, ++toastId) }

    fun dismissToast(id: Int) { if (toastMsg?.id == id) toastMsg = null }

    fun ask(title: String, text: String, yes: String, no: String?, cb: (Boolean) -> Unit) { dialog = DialogSpec(title, text, yes, no, cb) }
    fun resolveDialog(yes: Boolean) { val d = dialog ?: return; dialog = null; d.onResult(yes) }

    // ───────────────────────── playback ─────────────────────────

    fun toggle() { if (playing) stop() else start() }

    fun start() {
        if (playing) return
        val k = dayKey
        if (k != curDayKey) { curDayKey = k; today = store.practice(k) }
        if (s.voice) { speech.ensure(); if (speech.ready) speech.speakNow(s.lang, 0, 0f) }
        engine.foreground = foreground
        engine.canSpeak = speech.ready
        engine.start(s)
        lastEv = IDLE
        vis.reset()
        playing = true
        tickAt = System.currentTimeMillis(); lastSave = tickAt
        main.removeCallbacks(ticker); main.postDelayed(ticker, 1000)
        MetronomeService.start(app)
    }

    fun stop() {
        if (!playing) return
        tick()
        store.savePractice(curDayKey, today)
        playing = false
        main.removeCallbacks(ticker)
        engine.stop()
        speech.stop()
        lastEv = IDLE
        vis.reset()
        MetronomeService.stop(app)
        flush()
    }

    // ───────────────────────── per-frame loop ─────────────────────────

    /** Called by the UI every frame while the app is visible. [dt] in seconds. */
    fun frame(dt: Float) {
        val sch = engine.scheduler
        if (playing && sch != null) {
            val now = engine.now() + DISPLAY_LEAD
            drainRamp()
            if (s.vib) for (e in sch.events) {                       // the motor needs a few ms to spin up
                if (e.t > now + HAPTIC_LEAD) break
                if (!e.vb && !e.mu && e.a != Acc.MUTE) {
                    e.vb = true
                    buzz(min(if (e.a == Acc.F) 90L else if (e.a == Acc.MF) 60L else 40L, (e.d * 500).toLong()))
                }
            }
            while (true) {
                val e = sch.events.peek() ?: break
                if (e.t > now) break
                sch.events.poll()
                fire(e)
            }
            if (s.voice) {
                while (true) {                                         // speech is started earlier than the beat: the engine needs time
                    val sp = sch.speech.peek() ?: break
                    if (sp.t - speech.lead > now) break
                    sch.speech.poll()
                    if (now - sp.t < .6) speech.speakNow(s.lang, sp.idx)
                }
            } else sch.speech.clear()
            val ev = lastEv
            if (s.vis == Vis.PEND && !reduceMotion) {
                val frac = ((now - ev.t) / ev.d).coerceIn(0.0, 1.0)
                vis.armDeg = (26 * cos(PI * (ev.c + frac))).toFloat()
            }
            vis.phase = ((now - ev.bs) / ev.bd).coerceIn(0.0, 1.0).toFloat()
        }
        val k = .88f.pow(dt * 60f)
        vis.glow = if (vis.glow * k < .004f) 0f else vis.glow * k
        vis.overlay = if (vis.overlay * k < .004f) 0f else vis.overlay * k
    }

    private fun fire(e: BeatEvent) {
        lastEv = e
        val flash = s.flash && e.d >= FLASH_MIN_BEAT && !reduceMotion
        vis.curBeat = e.i
        vis.silent = e.mu
        vis.glow = if (e.mu) 0f else if (flash) .7f else .3f
        vis.overlay = if (e.mu) 0f else if (flash) .7f else if (s.tint && !reduceMotion) .3f else 0f
        vis.overlayKind = if (flash) 2 else if (e.a == Acc.F) 1 else 0
    }

    /** The tempo ramp changes the tempo inside the audio thread; the UI follows. */
    fun drainRamp() {
        val sch = engine.scheduler ?: return
        var changed = false
        while (true) {
            val r = sch.ramp.poll() ?: break
            if (r.bpm != s.bpm) { s = s.copy(bpm = r.bpm); changed = true }
            if (r.targetHit) toast("target_hit", 2400, r.bpm)
        }
        if (rampBars != sch.rampBars) rampBars = sch.rampBars
        if (changed) { engine.cfg = s; main.removeCallbacks(saver); main.postDelayed(saver, 400) }
    }

    // ───────────────────────── practice timer ─────────────────────────

    private val dayKey: String get() = Store.today()
    private var curDayKey = dayKey
    private var tickAt = 0L
    private var tickFrac = 0L
    private var lastSave = 0L

    init { today = store.practice(curDayKey) }

    private val ticker = object : Runnable {
        override fun run() { tick(); main.postDelayed(this, 1000) }
    }

    private fun addPractice(ms: Long) {
        tickFrac += ms
        val sec = (tickFrac / 1000).toInt()
        tickFrac -= sec * 1000L
        sess += sec; today += sec
    }

    private fun tick() {
        if (!playing) return
        drainRamp()
        val n = System.currentTimeMillis()
        val prev = tickAt
        var ms = max(0L, n - prev)
        tickAt = n
        val k = dayKey
        if (k != curDayKey) {                                       // midnight passed while playing
            val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val before = min(ms, max(0L, midnight - prev))
            addPractice(before)
            store.savePractice(curDayKey, today)
            curDayKey = k; today = store.practice(k); lastSave = n
            ms -= before
        }
        addPractice(ms)
        if (n - lastSave > 5000) { lastSave = n; store.savePractice(curDayKey, today) }
    }

    fun resetSession() { sess = 0 }

    // ───────────────────────── tap tempo ─────────────────────────

    private var taps = ArrayList<Long>()

    /** Average of the last 7 taps; outliers (>35% from the median) are dropped. */
    fun tap() {
        val now = System.nanoTime() / 1_000_000
        if (taps.isNotEmpty() && now - taps.last() > 2000) taps.clear()
        taps.add(now)
        while (taps.size > 7) taps.removeAt(0)
        if (taps.size > 1) {
            val iv = taps.zipWithNext { a, b -> (b - a).toDouble() }
            val median = iv.sorted()[iv.size shr 1]
            val good = iv.filter { abs(it - median) <= median * .35 }
            setBpm(60000.0 / good.average())
        } else toast("tap_more")
    }

    // ───────────────────────── templates ─────────────────────────

    fun songName(sg: Song): String = if (sg.dk.isNotEmpty()) t("song_${sg.dk}") else sg.name

    fun saveSong(name: String) {
        if (songs.size >= MAX_SONGS) { toast("too_many", 4000, MAX_SONGS); return }
        val n = name.trim().ifEmpty { t("song_none") }
        songs = songs + Song(n, "", DEFAULT.withSongOf(s))
        store.saveSongs(songs)
        toast("saved", 2400, n)
    }

    fun loadSong(i: Int, announce: Boolean = false) {
        val sg = songs.getOrNull(i) ?: return
        curSong = i
        update { it.withSongOf(sg.s) }
        if (announce) toast("loaded", 2400, songName(sg))
    }

    fun removeSong(i: Int) {
        if (i !in songs.indices) return
        songs = songs.filterIndexed { k, _ -> k != i }
        curSong = -1
        store.saveSongs(songs)
    }

    fun stepSong(d: Int) {
        if (songs.isEmpty()) { toast("save_first"); return }
        loadSong(((if (curSong < 0) 0 else curSong) + d + songs.size) % songs.size)
    }

    // ───────────────────────── tuner ─────────────────────────

    fun goTab(i: Int) {
        tab = i
        if (i != 4) tunerStop()
    }

    fun tunerToggle() { if (tunerOn) tunerStop() else tunerStart(false) }

    private fun tunerStart(skipAsk: Boolean) {
        val h = host ?: return
        if (tunerOn) return
        if (h.hasMic()) { openMic(); return }
        if (skipAsk) { requestMic(); return }
        ask(t("p_mic_t"), t("p_mic_x"), t("allow"), t("not_now")) { yes -> if (yes) requestMic() }
    }

    private fun requestMic() {
        host?.requestMic { granted -> if (granted) openMic() else micDenied() }
    }

    private fun micDenied() {
        if (host?.micRationale() == true) {
            ask(t("p_denied_t"), t("p_denied_x"), t("again"), t("cancel")) { yes -> if (yes) tunerStart(true) }
        } else ask(t("p_blocked_t"), t("p_blocked_x"), t("ok"), null) {}
    }

    private fun openMic() {
        if (tab != 4) return
        if (tunerEngine.start()) { tunerOn = true; tunerMsg = "" } else toast("err_open", 4000)
    }

    fun tunerStop() {
        if (!tunerOn) return
        tunerEngine.stop()
        tunerOn = false; tunerHz = 0.0; tunerMsg = ""
    }

    fun clearHistory() { hist.clear(); tunerEngine.brain.forgetLast() }

    // ───────────────────────── lifecycle ─────────────────────────

    fun onForeground(fg: Boolean) {
        foreground = fg
        engine.foreground = fg
        if (!fg) { tunerStop(); flush() } else if (playing) { drainRamp() }
    }

    companion object {
        const val HIST_MAX = 64
        private val IDLE = BeatEvent(0.0, .6, Acc.F, -1, -1, false, 0.0, 2.4)
    }
}
