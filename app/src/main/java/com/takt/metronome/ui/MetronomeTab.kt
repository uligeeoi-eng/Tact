package com.takt.metronome.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.takt.metronome.Acc
import com.takt.metronome.AppModel
import com.takt.metronome.Bpm
import com.takt.metronome.NOTE_VALUES
import com.takt.metronome.POLY_PRESETS
import com.takt.metronome.PRESETS
import com.takt.metronome.Settings
import com.takt.metronome.Snd
import com.takt.metronome.Vis
import com.takt.metronome.tempoName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun MetronomeTab(model: AppModel) {
    val s = model.s
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            Hero(model)
            Dots(model)
            Dial(model)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TButton(model.t("tap"), { model.tap() }, Modifier.weight(1f))
            TButton(model.t("stage"), { model.stageOpen = true }, Modifier.weight(1f))
        }
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Select(model.t("beats"), s.beats, (1..16).map { it to "$it" }, { n -> model.update { it.copy(beats = n) } }, Modifier.weight(1f))
                Select(model.t("nv"), s.nv, NOTE_VALUES.map { it to model.t("nv$it") }, { n -> model.update { it.copy(nv = n) } }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Select(model.t("sound"), s.sound, Snd.entries.map { it to model.t("s_${it.key}") }, { v -> model.update { it.copy(sound = v) } }, Modifier.weight(1f))
                Select(model.t("vis"), s.vis, Vis.entries.map { it to model.t("v_${it.key}") }, { v -> model.update { it.copy(vis = v) } }, Modifier.weight(1f))
            }
            SliderRow(model.t("vol"), s.vol, .5f..1f, { v -> model.update { it.copy(vol = (Math.round(v * 20) / 20f)) } }, Modifier.padding(top = 8.dp))
        }
        Details(model.t("sub")) {
            Muted(model.t("sub_p"))
            Chips {
                PRESETS.forEach { pr ->
                    val on = pr.sn == s.sn && pr.sm == s.sm
                    Chip(model.t("ps_${pr.key}"), on) { model.update { it.copy(sn = pr.sn, sm = pr.sm) } }
                }
            }
            Pads(model)
            SliderRow(model.t("sub_vol"), s.sv, .1f..1f, { v -> model.update { it.copy(sv = Math.round(v * 20) / 20f) } })
        }
        Details(model.t("poly")) {
            Muted(model.t("poly_p"))
            SwitchRow(model.t("on"), s.pl.on) { on -> model.update { it.copy(pl = it.pl.copy(on = on)) } }
            Chips {
                POLY_PRESETS.forEach { (a, b) ->
                    Chip("$a:$b", s.pl.on && s.beats == a && s.pl.n == b) {
                        model.update { it.copy(beats = a, pl = it.pl.copy(on = true, n = b)) }
                    }
                }
            }
            RowGap {
                NumField(model.t("poly_n"), s.pl.n, 1, 16, { n -> model.update { it.copy(pl = it.pl.copy(n = n)) } }, Modifier.weight(1f))
                Select(model.t("poly_snd"), s.pl.snd, Snd.entries.map { it to model.t("s_${it.key}") }, { v -> model.update { it.copy(pl = it.pl.copy(snd = v)) } }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Pads(model: AppModel) {
    val p = LocalPal.current
    val s = model.s
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.sm.forEachIndexed { i, on ->
            val shape = RoundedCornerShape(Rad.control)
            Box(
                Modifier.weight(1f).height(48.dp).clip(shape)
                    .background(if (on) p.lo else p.sf, shape)
                    .border(1.dp, if (on) p.lo else p.ln, shape)
                    .semantics { contentDescription = model.t("pad_aria", i + 1) }
                    .then(if (i == 0) Modifier else Modifier.clickable { model.update { st -> st.copy(sm = st.sm.mapIndexed { k, v -> if (k == i) !v else v }) } })
            )
        }
    }
}

// ───────────────────────────────── hero ─────────────────────────────────

/**
 * Geometry of the pendulum picture in pixels, modelled on a classic pyramid (Maelzel) metronome,
 * about 11.4 x 21.6 cm. Every part is a fraction of the case height [bh], so proportions never
 * depend on the screen. "f" is a height above the bottom of the case in fractions of [bh].
 */
private class Geo(val w: Float, val h: Float, dp: Float) {
    val cx = w / 2
    val floor = h - 8 * dp
    /** Case height: the space under the tempo row also holds the feet, the plinth and the rod tip. */
    val bh = (floor - 64 * dp) / 1.12f
    val bottom = floor - .08f * bh                     // under it: plinth and feet
    fun yAt(f: Float) = bottom - f * bh
    val baseW = .54f * bh                              // case width at the bottom
    val topW = .21f * bh                               // and at the top
    fun halfAt(f: Float) = (baseW - (baseW - topW) * f) / 2

    val pivotY = yAt(.14f)
    val rod = pivotY - yAt(1.04f)                      // rod length above the pivot
    val ww = .095f * bh                                // sliding weight: top width
    val wwb = .068f * bh                              // bottom width
    val wh = .085f * bh
    /** As on the real thing the tempo is read at the TOP edge of the weight: between f = .89 and f = .30. */
    private val slowTop = pivotY - yAt(.89f)
    private val fastTop = pivotY - yAt(.30f)
    /** Distance from the pivot to the weight centre, along the arm. */
    val slow = slowTop - wh / 2
    val fast = fastTop - wh / 2
    private fun frac(bpm: Int) = (bpm - Bpm.MIN).toFloat() / (Bpm.MAX - Bpm.MIN)
    fun dist(bpm: Int) = slow - frac(bpm) * (slow - fast)
    /** y of the scale mark for [bpm]: where the top edge of the weight is when the arm is vertical. */
    fun yOf(bpm: Int) = pivotY - dist(bpm) - wh / 2
}

@Composable
private fun Hero(model: AppModel) {
    val p = LocalPal.current
    val s = model.s
    val v = model.vis
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val heroDp = heroHeight(s.vis, cfg.screenHeightDp)
    val shape = RoundedCornerShape(Rad.panel)

    Box(
        Modifier.fillMaxWidth().height(heroDp.dp).clip(shape)
            .background(p.sf, shape)
            .border(1.dp, p.hbd, shape)
            .pointerInput(s.vis) {
                if (s.vis != Vis.PEND) return@pointerInput
                val dp = density.density
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val g = Geo(size.width.toFloat(), size.height.toFloat(), dp)
                    fun along(pos: Offset): Float {
                        val a = Math.toRadians(v.armDeg.toDouble())
                        return ((pos.x - g.cx) * sin(a) - (pos.y - g.pivotY) * cos(a)).toFloat()
                    }
                    val a0 = Math.toRadians(v.armDeg.toDouble())
                    val lateral = ((down.position.x - g.cx) * cos(a0) + (down.position.y - g.pivotY) * sin(a0)).toFloat()
                    val r = g.dist(model.s.bpm)
                    val d0 = along(down.position)
                    if (abs(d0 - r) > g.wh / 2 + 14 * dp || abs(lateral) > g.ww / 2 + 20 * dp) return@awaitEachGesture
                    down.consume()
                    val grab = d0 - r
                    v.dragging = true
                    drag(down.id) { ch ->
                        ch.consume()
                        val w = ((g.slow - (along(ch.position) - grab)) / (g.slow - g.fast)).coerceIn(0f, 1f)
                        model.setBpm(Bpm.MIN + w * (Bpm.MAX - Bpm.MIN).toDouble())
                    }
                    v.dragging = false
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = model.t("a_weight") }) {
            when (s.vis) {
                Vis.PEND -> drawPendulum(s, v.armDeg, v.dragging, p, measurer)
                Vis.RING, Vis.BAR -> paintRingBar(s, v.phase, if (model.playing) v.curBeat else -1, p)
                Vis.OFF -> {}
            }
            val g = v.glow
            if (g > 0f) drawRoundRect(
                p.ac.copy(alpha = min(1f, g * 1.4f)), cornerRadius = CornerRadius(Rad.panel.toPx()),
                style = Stroke(1.5.dp.toPx())
            )
        }
        // tempo + name
        Row(
            Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Text(
                    "${s.bpm}", color = p.tx, fontSize = min(54f, cfg.screenWidthDp * .13f).sp, fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.02).em, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum")
                )
                Txt("BPM", color = p.mu, size = 12.sp, weight = FontWeight.Medium)
            }
            val tshape = RoundedCornerShape(Rad.control)
            Box(
                Modifier.heightIn(min = 40.dp).clip(tshape).border(1.dp, p.hbtnb, tshape)
                    .clickable { model.sheetOpen = true }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Txt("${tempoName(s.bpm)} ▾", size = 15.sp, weight = FontWeight.Medium, maxLines = 1) }
        }
        if (model.playing && v.silent) {
            Box(Modifier.fillMaxWidth().padding(top = 70.dp), contentAlignment = Alignment.TopCenter) {
                Txt(model.t("silence"), color = p.lo, size = 14.sp, weight = FontWeight.Bold)
            }
        }
    }
}

private fun heroHeight(vis: Vis, screenH: Int): Float =
    if (vis == Vis.OFF) 92f else (screenH * .33f).coerceIn(236f, 400f)

/** A pyramid metronome with the cover off, as a flat line drawing: case, scale plate, rod, sliding weight, key. */
private fun DrawScope.drawPendulum(s: Settings, armDeg: Float, dragging: Boolean, p: Pal, tm: TextMeasurer) {
    val dp = density
    val g = Geo(size.width, size.height, dp)
    val cx = g.cx
    val bh = g.bh
    val line = Stroke(1.5f * dp)

    /** A shape symmetric about the middle: half widths at the lower and the upper y. */
    fun trapezoid(y0: Float, half0: Float, y1: Float, half1: Float) = Path().apply {
        moveTo(cx - half0, y0); lineTo(cx - half1, y1); lineTo(cx + half1, y1); lineTo(cx + half0, y0); close()
    }
    fun solid(path: Path, fill: Color) { drawPath(path, fill); drawPath(path, p.hbtnb, style = line) }

    // winding key on the right side (drawn first: the case covers the root of its shaft)
    val keyY = g.yAt(.30f)
    val side = cx + g.halfAt(.30f)
    drawLine(p.hbtnb, Offset(side - 2 * dp, keyY), Offset(side + .050f * bh, keyY), .022f * bh)
    drawRoundRect(p.hbtnb, Offset(side + .050f * bh, keyY - .050f * bh), Size(.028f * bh, .100f * bh), CornerRadius(.014f * bh))

    // feet, plinth, pyramid case and its cap
    val feetY = g.floor - .02f * bh
    for (x in floatArrayOf(cx - .24f * bh, cx + .19f * bh)) drawRect(p.hbtnb, Offset(x, feetY), Size(.05f * bh, g.floor - feetY))
    solid(trapezoid(feetY, .285f * bh, g.bottom, .280f * bh), p.sf2)
    solid(trapezoid(g.bottom, g.halfAt(0f), g.yAt(1f), g.halfAt(1f)), p.sf2)
    solid(trapezoid(g.yAt(1f), g.halfAt(1f), g.yAt(1.03f), .045f * bh), p.sf2)

    // scale plate behind the rod
    val plate = trapezoid(g.yAt(.22f), .178f * bh, g.yAt(.93f), .113f * bh)
    drawPath(plate, p.sf)
    drawPath(plate, p.ln, style = line)

    // scale: marks every 20 BPM, numbers alternate left and right of the rod
    val size10 = (9f * bh / 200f).coerceAtLeast(7f * dp)
    val style = TextStyle(color = p.mu, fontSize = size10.toSp(), fontFeatureSettings = "tnum")
    var b = 40
    var left = true
    while (b <= Bpm.MAX) {
        val y = g.yOf(b)
        val sign = if (left) -1f else 1f
        val lay = tm.measure(b.toString(), style)
        // numbers stay clear of the weight as it slides past
        val x = if (left) cx - g.ww / 2 - dp - lay.size.width else cx + g.ww / 2 + dp
        drawText(lay, topLeft = Offset(x, y - lay.size.height / 2f))
        drawLine(p.hmu, Offset(cx + sign * 2 * dp, y), Offset(cx + sign * 4 * dp, y), 1 * dp)
        left = !left
        b += 20
    }

    // rod and weight swing around the pivot
    rotate(armDeg, pivot = Offset(cx, g.pivotY)) {
        drawLine(p.tx, Offset(cx, g.pivotY - g.rod), Offset(cx, g.pivotY), 2.5f * dp, StrokeCap.Round)
        val cy = g.pivotY - g.dist(s.bpm)
        val top = cy - g.wh / 2
        val weight = trapezoid(top + g.wh, g.wwb / 2, top, g.ww / 2)
        drawPath(weight, p.ac)
        drawCircle(p.on, .011f * bh, Offset(cx, cy))
        if (dragging) drawPath(trapezoid(top + g.wh + 4 * dp, g.wwb / 2 + 4 * dp, top - 4 * dp, g.ww / 2 + 4 * dp), p.ac, style = line)
    }

    // pivot axle
    val pc = Offset(cx, g.pivotY)
    drawCircle(p.sf2, .032f * bh, pc)
    drawCircle(p.tx, .032f * bh, pc, style = line)
    drawCircle(p.tx, .010f * bh, pc)
}

/** The "ring" and "bar" pictures: the bar as a circle or a line with a moving cursor. */
private fun DrawScope.paintRingBar(s: Settings, ph: Float, bi: Int, p: Pal) {
    val dp = density
    val w = size.width; val h = size.height
    val n = s.beats
    val m = if (s.pl.on) s.pl.n else 0
    val ring = s.vis == Vis.RING
    val top = 66 * dp
    val cx = w / 2; val cy = (h + top) / 2
    val r0 = min(w, h - top) / 2 - 14 * dp
    val l = 16 * dp; val t = w - 32 * dp; val y1 = h - 84 * dp; val y2 = h - 40 * dp

    fun pos(f: Float, second: Boolean): Offset {
        if (ring) {
            val r = if (second) r0 * .66f else r0
            val a = (-PI / 2 + 2 * PI * f).toFloat()
            return Offset(cx + r * cos(a), cy + r * sin(a))
        }
        return Offset(l + t * f, if (second) y2 else y1)
    }
    fun dot(o: Offset, r: Float, c: Color, big: Boolean, hollow: Boolean) {
        val rr = (if (big) r * 1.4f else r)
        if (hollow) drawCircle(c, rr, o, style = Stroke(2 * dp)) else drawCircle(c, rr, o)
    }

    val line = Stroke(2 * dp)
    if (ring) {
        drawCircle(p.hln, r0, Offset(cx, cy), style = line)
        if (m > 0) drawCircle(p.hln, r0 * .66f, Offset(cx, cy), style = line)
    } else {
        drawLine(p.hln, Offset(l, y1), Offset(l + t, y1), 2 * dp)
        if (m > 0) drawLine(p.hln, Offset(l, y2), Offset(l + t, y2), 2 * dp)
    }
    for (i in 0 until n) {
        s.sm.forEachIndexed { j, on ->
            if (j > 0 && on) dot(pos((i + j.toFloat() / s.sn) / n, false), 2.5f * dp, p.hmu, false, false)
        }
        val a = s.acc.getOrNull(i) ?: Acc.MF
        val rad = when (a) { Acc.F -> 9f; Acc.MF -> 6.5f; Acc.P -> 4.5f; Acc.MUTE -> 4f } * dp
        dot(pos(i.toFloat() / n, false), rad, if (i == bi && a != Acc.MUTE) p.ac else p.hmu, i == bi, a == Acc.MUTE)
    }
    for (j in 0 until m) {
        val f = j.toFloat() / m
        dot(pos(f, true), 6 * dp, p.lo, ph >= f && ph - f < .12f, false)
    }
    if (ring) {
        val a = (-PI / 2 + 2 * PI * ph).toFloat()
        val u = cos(a); val vv = sin(a)
        val r1 = (if (m > 0) r0 * .66f else r0) - 14 * dp
        drawLine(p.ac, Offset(cx + r1 * u, cy + r1 * vv), Offset(cx + (r0 + 8 * dp) * u, cy + (r0 + 8 * dp) * vv), 3 * dp)
    } else {
        drawLine(p.ac, Offset(l + t * ph, y1 - 18 * dp), Offset(l + t * ph, (if (m > 0) y2 else y1) + 18 * dp), 3 * dp)
    }
}

// ───────────────────────────────── accents ─────────────────────────────────

@Composable
private fun Dots(model: AppModel) {
    val p = LocalPal.current
    val s = model.s
    val cur = model.vis.curBeat
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.acc.forEachIndexed { i, a ->
            val on = model.playing && cur == i
            val shape = RoundedCornerShape(2.dp)
            Box(
                Modifier.weight(1f).height(40.dp)
                    .semantics { contentDescription = model.t("beat_aria", i + 1, model.t("acc_${a.key}")) }
                    .clickable { model.cycleAccent(i) },
                contentAlignment = Alignment.Center
            ) {
                val hh = when (a) { Acc.F -> 22; Acc.MF -> 14; Acc.P -> 8; Acc.MUTE -> 6 }.dp
                val m = Modifier.fillMaxWidth().height(hh)
                if (a == Acc.MUTE) Box(m.border(1.dp, if (on) p.ac else p.mu, shape))
                else Box(m.background(if (on) p.ac else p.mu.copy(alpha = if (a == Acc.P) .35f else .6f), shape))
            }
        }
    }
}

// ───────────────────────────────── dial ─────────────────────────────────

@Composable
private fun Dial(model: AppModel) {
    val p = LocalPal.current
    val cfg = LocalConfiguration.current
    val tm = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    var side by remember { mutableIntStateOf(0) }
    val heroDp = heroHeight(model.s.vis, cfg.screenHeightDp)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), contentAlignment = Alignment.TopCenter) {
        val sizeDp = min(min(maxWidth.value, 380f), max(170f, cfg.screenHeightDp - heroDp - 220f)).dp
        Box(
            Modifier.size(sizeDp).semantics { contentDescription = model.t("a_wheel") }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val rad = size.width / 2f
                        val d0 = down.position - c
                        val dist = hypot(d0.x, d0.y)
                        if (dist > rad || dist < rad * .17f) return@awaitEachGesture
                        down.consume()
                        if (dist > rad * 80f / 120f) {                      // outer ring: rotate
                            fun ang(o: Offset) = (atan2(o.y - c.y, o.x - c.x) * 180 / PI)
                            var last = ang(down.position)
                            var value = model.s.bpm.toDouble()
                            drag(down.id) { ch ->
                                ch.consume()
                                val a = ang(ch.position)
                                var d = a - last
                                if (d > 180) d -= 360
                                if (d < -180) d += 360
                                last = a
                                value = (value + d / 6).coerceIn(Bpm.MIN.toDouble(), Bpm.MAX.toDouble())
                                model.setBpm(value)
                            }
                        } else {                                               // inner halves: ±1, hold = repeat
                            val dir = if (d0.x < 0) -1 else 1
                            side = dir
                            model.setBpm(model.s.bpm + dir.toDouble())
                            val job = scope.launch {
                                delay(420)
                                while (true) { model.setBpm(model.s.bpm + dir.toDouble()); delay(80) }
                            }
                            waitForUpOrCancellation()
                            job.cancel()
                            side = 0
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) { drawDial(model.s.bpm, side, p, tm) }
            Canvas(Modifier.fillMaxSize()) {
                val g = model.vis.glow
                if (g > 0f) drawCircle(p.ac.copy(alpha = min(1f, g * 3)), 116f * size.width / 240f, style = Stroke(5f * size.width / 240f))
            }
            PlayButton(model, sizeDp * .32f, Modifier.align(Alignment.Center))
        }
    }
}

private fun DrawScope.drawDial(bpm: Int, side: Int, p: Pal, tm: TextMeasurer) {
    val k = size.width / 240f
    val c = Offset(120f * k, 120f * k)
    drawCircle(p.sf2, 116f * k, c)
    drawCircle(p.hbtnb, 116f * k, c, style = Stroke(1.5f * k))
    rotate(bpm * 6f, pivot = c) {
        for (i in 0 until 60) {
            val long = i % 5 == 0
            val zero = i == 0
            val len = if (zero) 28f else if (long) 20f else 12f
            rotate(i * 6f, pivot = c) {
                drawLine(
                    if (zero) p.ac else if (long) p.mu else p.hln,
                    Offset(120f * k, (120f - 111f) * k), Offset(120f * k, (120f - 111f + len) * k),
                    (if (zero) 4f else if (long) 2f else 1.5f) * k, StrokeCap.Butt
                )
            }
        }
    }
    drawCircle(p.sf, 80f * k, c)
    drawCircle(p.ln, 80f * k, c, style = Stroke(1.5f * k))
    if (side != 0) {
        val tl = Offset(c.x - 80f * k, c.y - 80f * k)
        drawArc(p.ac.copy(alpha = .2f), if (side < 0) 90f else 270f, 180f, true, tl, Size(160f * k, 160f * k))
    }
    val st = TextStyle(color = p.mu, fontSize = (28f * k).toSp(), fontWeight = FontWeight.Normal)
    for ((txt, x) in listOf("−" to 120f - 58f, "+" to 120f + 58f)) {
        val lay = tm.measure(txt, st)
        drawText(lay, topLeft = Offset(x * k - lay.size.width / 2f, 130f * k - lay.firstBaseline))
    }
    val tri = Path().apply { moveTo(108f * k, 2f * k); lineTo(132f * k, 2f * k); lineTo(120f * k, 20f * k); close() }
    drawPath(tri, p.ac)
}

@Composable
private fun PlayButton(model: AppModel, sizeDp: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val p = LocalPal.current
    val playing = model.playing
    Canvas(
        modifier.size(sizeDp).clip(androidx.compose.foundation.shape.CircleShape)
            .semantics { contentDescription = model.t(if (playing) "stop" else "start") }
            .clickable { model.toggle() }
    ) {
        val sz = size.width
        drawCircle(p.ac, sz / 2, Offset(sz / 2, sz / 2))
        if (playing) {
            val a = sz * .30f
            drawRoundRect(p.on, Offset((sz - a) / 2, (sz - a) / 2), Size(a, a), CornerRadius(1.dp.toPx()))
        } else {
            val iw = sz * .32f; val ih = sz * .38f
            val left = (sz - iw) / 2 + .1f * iw; val topY = (sz - ih) / 2
            drawPath(Path().apply { moveTo(left, topY); lineTo(left + iw, sz / 2); lineTo(left, topY + ih); close() }, p.on)
        }
    }
}
