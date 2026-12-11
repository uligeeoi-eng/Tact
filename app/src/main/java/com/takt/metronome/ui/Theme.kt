package com.takt.metronome.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import com.takt.metronome.PALETTES
import kotlin.math.max
import kotlin.math.min

/** All colours of the UI for one theme + colour scheme. */
@Immutable
class Pal(
    val light: Boolean,
    val bg: Color, val bg2: Color, val sf: Color, val sf2: Color, val tx: Color, val mu: Color,
    val ac: Color, val hi: Color, val lo: Color, val ln: Color, val on: Color, val act: Color,
    val k1: Color, val k2: Color, val ok: Color, val tr: Color,
    val hmu: Color, val hln: Color, val h1: Color, val h2: Color, val hbd: Color, val hbpm: Color,
    val hbtn: Color, val hbtnb: Color
)

private fun rgb(v: Int) = Color(0xFF000000.toInt() or v)

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (max(x, y) + .05f) / (min(x, y) + .05f)
}

private fun onColor(c: Color): Color {
    val dark = rgb(0x1a0e00); val white = Color.White
    return if (contrast(dark, c) >= contrast(white, c)) dark else white
}

/** Accent that can be used as TEXT: darkened until WCAG contrast ≥ 4.5 on the page background. */
private fun textAccent(ac: Color, bg: Color): Color {
    var c = ac
    var k = 0
    while (contrast(c, bg) < 4.5f && k++ < 20) c = lerp(ac, Color.Black, (k * .05f).coerceAtMost(1f))
    return c
}

fun makePal(light: Boolean, palKey: String): Pal {
    val p = PALETTES[palKey] ?: PALETTES.getValue("orange")
    val i = if (light) 3 else 0
    val ac = rgb(p[i]); val hi = rgb(p[i + 1]); val lo = rgb(p[i + 2])
    return if (!light) {
        val bg = rgb(0x121316)
        Pal(
            false, bg, rgb(0x1d1e24), rgb(0x1c1d22), rgb(0x27282f), rgb(0xf1f2f5), rgb(0x9a9ea9),
            ac, hi, lo, rgb(0x31333b), onColor(ac), textAccent(ac, bg),
            rgb(0x3a3b43), rgb(0x17181b), rgb(0x4ade80), rgb(0x34363e),
            rgb(0x9da0ab), rgb(0x3a3c45), rgb(0x07080b), rgb(0x1a1b21), rgb(0x33353d), rgb(0xfff3e4),
            Color(1f, 1f, 1f, .06f), rgb(0x4a4c56)
        )
    } else {
        val bg = rgb(0xe6e3dd)
        Pal(
            true, bg, rgb(0xf3f1ed), rgb(0xfbfaf8), rgb(0xf1eee9), rgb(0x1c1a17), rgb(0x67625a),
            ac, hi, lo, rgb(0xd8d3ca), onColor(ac), textAccent(ac, bg),
            rgb(0xfffefc), rgb(0xe3ded5), rgb(0x1f7a45), rgb(0xd6d1c8),
            rgb(0x6f6a62), rgb(0xd6d1c8), rgb(0xfdfcfa), rgb(0xece8e1), rgb(0xd3cdc3), rgb(0x1c1a17),
            Color(.16f, .12f, .06f, .05f), rgb(0xc9c3b8)
        )
    }
}

val LocalPal = staticCompositionLocalOf { makePal(false, "orange") }
