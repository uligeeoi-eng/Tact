package com.takt.metronome

/** Translate [key] into [lang] (falls back to English, then to the key itself). {0}, {1} are replaced by [args]. */
fun tr(lang: String, key: String, vararg args: Any?): String {
    var s = (if (lang == "uk") Strings.uk[key] else Strings.en[key]) ?: Strings.en[key] ?: key
    args.forEachIndexed { i, v -> s = s.replace("{$i}", v.toString()) }
    return s
}

/** Octave names for the "classical" note naming (index = scientific octave + 1). */
val OCTAVES_UK = listOf(
    "субконтроктава", "контроктава", "велика октава", "мала октава", "перша октава", "друга октава",
    "третя октава", "четверта октава", "п'ята октава", "шоста октава", "сьома октава"
)
val OCTAVES_EN = listOf(
    "sub-contra octave", "contra octave", "great octave", "small octave", "one-lined octave", "two-lined octave",
    "three-lined octave", "four-lined octave", "five-lined octave", "six-lined octave", "seven-lined octave"
)
