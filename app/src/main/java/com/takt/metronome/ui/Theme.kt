package com.takt.metronome.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.takt.metronome.PALETTES
import kotlin.math.max
import kotlin.math.min

/** Corner radii of the whole UI: small and only two of them. */
object Rad {
    val panel = 6.dp
    val control = 4.dp
}

/** All colours of the UI for one theme + colour scheme. Surfaces are flat: no gradients. */
@Immutable
class Pal(
    val light: Boolean,
    val bg: Color,      // page
    val sf: Color,      // inset: fields, wells
    val sf2: Color,     // raised: cards, bars, buttons
    val tx: Color, val mu: Color,
    val ac: Color, val hi: Color, val lo: Color,
    val ln: Color,      // hairlines
    val on: Color,      // text on the accent
    val act: Color,     // accent used as text
    val ok: Color,
    val tr: Color,      // slider and meter tracks
    val hmu: Color, val hln: Color, val hbd: Color, val hbtnb: Color
)

private fun rgb(v: Int) = Color(0xFF000000.toInt() or v)

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (max(x, y) + .05f) / (min(x, y) + .05f)
}

private fun onColor(c: Color): Color {
    val dark = rgb(0x111214); val white = Color.White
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
    val p = PALETTES[palKey] ?: PALETTES.getValue("mono")
    val i = if (light) 3 else 0
    val ac = rgb(p[i]); val hi = rgb(p[i + 1]); val lo = rgb(p[i + 2])
    return if (!light) {
        val bg = rgb(0x0f1011)
        Pal(
            light = false, bg = bg, sf = rgb(0x121315), sf2 = rgb(0x17181b),
            tx = rgb(0xecedef), mu = rgb(0x8f949c), ac = ac, hi = hi, lo = lo, ln = rgb(0x2c2f34),
            on = onColor(ac), act = textAccent(ac, bg), ok = rgb(0x4ade80), tr = rgb(0x33363b),
            hmu = rgb(0x8f949c), hln = rgb(0x3a3e44), hbd = rgb(0x2c2f34), hbtnb = rgb(0x43474e)
        )
    } else {
        val bg = rgb(0xeeeff0)
        Pal(
            light = true, bg = bg, sf = rgb(0xf6f7f8), sf2 = rgb(0xffffff),
            tx = rgb(0x141517), mu = rgb(0x585d64), ac = ac, hi = hi, lo = lo, ln = rgb(0xcdd0d4),
            on = onColor(ac), act = textAccent(ac, bg), ok = rgb(0x1f7a45), tr = rgb(0xd3d6da),
            hmu = rgb(0x6a6f76), hln = rgb(0xc4c8cd), hbd = rgb(0xcdd0d4), hbtnb = rgb(0xaeb2b8)
        )
    }
}

val LocalPal = staticCompositionLocalOf { makePal(false, "mono") }
