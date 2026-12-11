package com.takt.metronome

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Spoken counting through the system TextToSpeech engine.
 * Missing language → counting switches to English instead of staying silent. A not-yet-ready engine or one glitch
 * never changes the language; only a real "language not supported" or 3 failures in a row do.
 */
class SpeechCounter(
    private val ctx: Context,
    private val onProblem: (String) -> Unit    // translation key of a message for the user
) {
    private var tts: TextToSpeech? = null
    @Volatile var ready = false
        private set
    private var failed = false
    /** Called (on the main thread) when the engine has finished starting. */
    var onReady: (() -> Unit)? = null
    private var curTag = ""
    private var forceEnglish = false
    private var told = false
    private var fails = 0
    private var spokeAt = 0L
    private var counter = 0

    /** Seconds the engine needs to start talking; self-calibrates to the device (speech must start earlier than the beat). */
    @Volatile var lead = VOICE_LEAD_NATIVE.toDouble()
        private set

    /** Creates the engine on first use. */
    fun ensure() {
        if (tts != null || failed) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                tts?.setSpeechRate(1.5f)
                onReady?.invoke()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val t = spokeAt
                        if (t != 0L) {
                            val dt = (SystemClock.elapsedRealtime() - t) / 1000.0 + .03
                            lead = (lead * .7 + dt * .3).coerceIn(.1, .7)
                            spokeAt = 0L
                        }
                        fails = 0
                    }
                    override fun onDone(utteranceId: String?) {}
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { problem(false) }
                    override fun onError(utteranceId: String?, errorCode: Int) { problem(errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) }
                })
            } else {
                failed = true
                onProblem("voice_na")
            }
        }
    }

    val available: Boolean get() = tts != null && !failed

    private fun problem(soft: Boolean) {
        if (soft) return
        if (++fails >= 3) { fails = 0; onProblem("voice_fail") }
    }

    private fun hasLang(tag: String): Boolean {
        val r = tts?.isLanguageAvailable(Locale.forLanguageTag(tag)) ?: return false
        return r >= TextToSpeech.LANG_AVAILABLE
    }

    /** Resets the "counting is in English" fallback (call when the app language changes). */
    fun languageChanged() { forceEnglish = false; told = false }

    /** Says beat [idx] (0-based), or "and" when idx < 0, RIGHT NOW. */
    fun speakNow(lang: String, idx: Int, volume: Float = 1f) {
        val t = tts ?: return
        if (!ready) return
        var key = lang
        if (forceEnglish || (lang != "en" && !hasLang(COUNTING[lang]!!.tag))) key = "en"
        val c = COUNTING[key] ?: COUNTING.getValue("en")
        if (key == "en" && lang != "en" && !told) { told = true; onProblem("voice_en") }
        if (curTag != c.tag) {
            val r = t.setLanguage(Locale.forLanguageTag(c.tag))
            if (r == TextToSpeech.LANG_NOT_SUPPORTED || r == TextToSpeech.LANG_MISSING_DATA) {
                if (key != "en") { forceEnglish = true; speakNow(lang, idx, volume); return }
            } else curTag = c.tag
        }
        val text = if (idx < 0) c.and else c.n[idx.coerceIn(0, c.n.size - 1)]
        val b = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
        if (volume != 0f) spokeAt = SystemClock.elapsedRealtime()
        t.speak(text, TextToSpeech.QUEUE_FLUSH, b, "t${counter++}")
    }

    /** Wakes the engine inside the user's tap (the first utterance is slow). */
    fun warm(lang: String) { ensure(); if (ready) speakNow(lang, 0, 0f) }

    fun stop() { try { tts?.stop() } catch (_: Exception) {} }
    fun shutdown() { try { tts?.shutdown() } catch (_: Exception) {}; tts = null; ready = false }
}
