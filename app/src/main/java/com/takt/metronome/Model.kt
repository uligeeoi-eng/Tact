package com.takt.metronome

import kotlin.math.min

/** Tempo limits (BPM). */
object Bpm {
    const val MIN = 20
    const val MAX = 300
}

/** Accent of a beat: strong, medium, soft, muted. Tapping a beat cycles through them. */
enum class Acc(val key: String, val vol: Float, val pitch: Float) {
    F("f", 1f, 1.25f), MF("mf", .5f, 1f), P("p", .2f, .9f), MUTE("mute", 0f, 1f);

    fun next(): Acc = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(k: Any?): Acc = entries.firstOrNull { it.key == k } ?: MF
    }
}

enum class Wave { SQUARE, TRIANGLE, SINE, NOISE }

/** Click sounds. [freq] Hz, [dur] seconds (exponential decay). */
enum class Snd(val key: String, val wave: Wave, val freq: Float, val dur: Float) {
    CLICK("click", Wave.SQUARE, 1400f, .04f),
    WOOD("wood", Wave.TRIANGLE, 900f, .08f),
    BEEP("beep", Wave.SINE, 1000f, .12f),
    SOFT("soft", Wave.TRIANGLE, 600f, .16f),
    KICK("kick", Wave.SINE, 180f, .16f),
    HAT("hat", Wave.NOISE, 0f, .05f);

    companion object {
        fun of(k: Any?): Snd? = entries.firstOrNull { it.key == k }
    }
}

enum class Vis(val key: String) {
    PEND("pend"), RING("ring"), BAR("bar"), OFF("off");

    companion object { fun of(k: Any?): Vis? = entries.firstOrNull { it.key == k } }
}

enum class Cnt(val key: String) {
    B("b"), H("h");

    companion object { fun of(k: Any?): Cnt? = entries.firstOrNull { it.key == k } }
}

enum class ThemeMode(val key: String) {
    AUTO("auto"), LIGHT("light"), DARK("dark");

    companion object { fun of(k: Any?): ThemeMode? = entries.firstOrNull { it.key == k } }
}

enum class NoteNames(val key: String) {
    SCI("sci"), CLS("cls");

    companion object { fun of(k: Any?): NoteNames? = entries.firstOrNull { it.key == k } }
}

data class Poly(val on: Boolean = false, val n: Int = 2, val snd: Snd = Snd.WOOD)
data class Trainer(val on: Boolean = false, val play: Int = 2, val mute: Int = 1)
data class Ramp(val on: Boolean = false, val step: Int = 5, val every: Int = 4, val target: Int = 140)

/** The whole configuration of the app. Immutable: every change creates a copy, so the audio thread can safely read a snapshot. */
data class Settings(
    val bpm: Int = 100,
    val beats: Int = 4,
    val nv: Int = 4,
    val acc: List<Acc> = listOf(Acc.F, Acc.MF, Acc.MF, Acc.MF),
    val sn: Int = 1,
    val sm: List<Boolean> = listOf(true),
    val sv: Float = .5f,
    val sound: Snd = Snd.CLICK,
    val voice: Boolean = false,
    val cnt: Cnt = Cnt.B,
    val vol: Float = .85f,
    val vis: Vis = Vis.PEND,
    val tint: Boolean = true,
    val pl: Poly = Poly(),
    val vib: Boolean = false,
    val flash: Boolean = false,
    val awake: Boolean = true,
    val tr: Trainer = Trainer(),
    val rp: Ramp = Ramp(),
    val theme: ThemeMode = ThemeMode.DARK,
    val pal: String = "mono",
    val lang: String = "en",
    val nn: NoteNames = NoteNames.SCI
) {
    /** Duration of one beat in seconds. */
    val beatDur: Double get() = 60.0 / bpm * 4.0 / nv

    /** Accent list always has exactly [beats] entries. */
    fun fixed(): Settings {
        if (acc.size == beats) return this
        return copy(acc = List(beats) { i -> acc.getOrNull(i) ?: if (i == 0) Acc.F else Acc.MF })
    }
}

/** A saved template. [dk] is a key of a built-in template (its name is localised, never stored). */
data class Song(val name: String, val dk: String, val s: Settings)

val DEFAULT = Settings()

/** Subdivision presets: n slots, mask says which are audible. */
class Preset(val key: String, val sn: Int, val sm: List<Boolean>)

private fun preset(key: String, mask: String) = Preset(key, mask.length, mask.map { it == '1' })

val PRESETS = listOf(
    preset("none", "1"), preset("eighths", "11"), preset("triplet", "111"), preset("sixteenths", "1111"),
    preset("quint", "11111"), preset("sext", "111111"), preset("sept", "1111111"),
    preset("swing", "101"), preset("dotted", "1001"), preset("gallop", "1011"), preset("revgallop", "1101"),
    preset("pause3", "110"), preset("q3", "10101"), preset("thirty2", "11111111"),
    preset("nonet", "111111111"), preset("dec", "1111111111")
)

val POLY_PRESETS = listOf(3 to 2, 2 to 3, 4 to 3, 3 to 4, 5 to 4, 5 to 3, 7 to 4)
val NOTE_VALUES = listOf(1, 2, 4, 8, 16)
val ALL_SOUNDS = Snd.entries.toList()

/** Tempo names: (exclusive upper bound, name). */
private val NM = listOf(
    60 to "Largo", 66 to "Larghetto", 76 to "Adagio", 108 to "Andante", 120 to "Moderato",
    156 to "Allegro", 176 to "Vivace", 200 to "Presto", 999 to "Prestissimo"
)

class TempoRange(val name: String, val lo: Int, val hi: Int, val descKey: String)

val TEMPO_RANGES: List<TempoRange> = NM.mapIndexed { i, (bound, name) ->
    TempoRange(name, if (i == 0) Bpm.MIN else NM[i - 1].first, min(bound - 1, Bpm.MAX), "td$i")
}

fun tempoName(bpm: Int): String = NM.first { bpm < it.first }.second

/** Colour palettes: [dark ac, hi, lo, light ac, hi, lo] as 0xRRGGBB. */
val PALETTES: LinkedHashMap<String, IntArray> = linkedMapOf(
    "mono" to intArrayOf(0xe6e8eb, 0xffffff, 0x8f949c, 0x1b1d20, 0x000000, 0x6a6f76),
    "orange" to intArrayOf(0xff8a1f, 0xffc247, 0xe0b98a, 0xf26a00, 0xe69500, 0x9a6b2f),
    "blue" to intArrayOf(0x3b9eff, 0x8fd0ff, 0xa9c8e8, 0x0a6ed1, 0x0090e0, 0x3d6a94),
    "green" to intArrayOf(0x2fd18b, 0x8ef0b8, 0xa6d9bd, 0x0d9060, 0x12a150, 0x3d7a5a),
    "teal" to intArrayOf(0x1fd1d1, 0x7aeaea, 0x9fd6d6, 0x0a8f9c, 0x0aa6b8, 0x3b7d85),
    "purple" to intArrayOf(0xa784ff, 0xcbb8ff, 0xc3b6e6, 0x6f42e6, 0x8a5cf0, 0x6a5599),
    "pink" to intArrayOf(0xff5fa8, 0xff9ec9, 0xe8b0c8, 0xd81b78, 0xe8408f, 0xa04a6e),
    "red" to intArrayOf(0xff5a4d, 0xff9a85, 0xe8aaa0, 0xd92b20, 0xe55a2b, 0xa04a42),
    "gold" to intArrayOf(0xffd23f, 0xffe98a, 0xe6d9a8, 0xc99700, 0xd9aa00, 0x8a762a)
)

const val FLASH_MIN_BEAT = .34      // s; beats faster than ~3/s never flash (photosensitivity safety)
const val VOICE_LEAD = .15
const val VOICE_LEAD_NATIVE = .25   // s; speech engine needs this long to start talking
const val HAPTIC_LEAD = .03         // s; the buzz starts this much before the click
const val DISPLAY_LEAD = .02
const val MAX_SONGS = 50

/** Spoken counting per language: BCP-47 tag, word for "and", numbers 1..16. */
class CountWords(val tag: String, val and: String, val n: List<String>)

val COUNTING: Map<String, CountWords> = mapOf(
    "en" to CountWords(
        "en-US", "and",
        listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen")
    ),
    "uk" to CountWords(
        "uk-UA", "і",
        listOf("раз", "два", "три", "чотири", "п’ять", "шість", "сім", "вісім", "дев’ять", "десять", "одинадцять", "дванадцять", "тринадцять", "чотирнадцять", "п’ятнадцять", "шістнадцять")
    )
)

val LANGS = listOf("en" to "English", "uk" to "Українська")

/** Built-in templates; their names come from the translations (song_<dk>). */
val DEFAULT_SONGS: List<Song> = listOf(
    Song("", "c44", DEFAULT.copy(bpm = 80, beats = 4, nv = 4, acc = listOf(Acc.F, Acc.MF, Acc.MF, Acc.MF), sound = Snd.SOFT)),
    Song("", "w34", DEFAULT.copy(bpm = 90, beats = 3, nv = 4, acc = listOf(Acc.F, Acc.MF, Acc.MF), sound = Snd.WOOD)),
    Song("", "p32", DEFAULT.copy(bpm = 70, beats = 3, nv = 4, acc = listOf(Acc.F, Acc.MF, Acc.MF), sound = Snd.WOOD, pl = Poly(true, 2, Snd.SOFT)))
)
val BUILTIN_KEYS = DEFAULT_SONGS.map { it.dk }
val LEGACY_SONG_NAMES = mapOf("Чотири чверті" to "c44", "Вальс 3/4" to "w34", "Три проти двох" to "p32")

/** Copies the "song" part of [src] into [dst] (tempo, metre, accents, subdivision, sound, polyrhythm). */
fun Settings.withSongOf(src: Settings): Settings = copy(
    bpm = src.bpm, beats = src.beats, nv = src.nv, acc = src.acc, sn = src.sn, sm = src.sm,
    sv = src.sv, sound = src.sound, pl = src.pl
).fixed()

fun fmtTime(s: Int): String = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"

fun <T : Comparable<T>> T.clampTo(a: T, b: T): T = if (this < a) a else if (this > b) b else this
