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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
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
            val shape = RoundedCornerShape(10.dp)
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

/** Geometry of the pendulum in pixels. Distances are measured along the arm from the pivot (bottom centre). */
private class Geo(val w: Float, val h: Float, dp: Float) {
    val cx = w / 2
    val armH = h - 62 * dp
    val wt = 12 * dp
    val wb = 76 * dp
    val wh = 28 * dp
    val ww = 42 * dp
    val travel = armH - wt - wb
    val slow = armH - wt - wh / 2
    val fast = slow - travel
    fun dist(bpm: Int) = slow - (bpm - Bpm.MIN).toFloat() / (Bpm.MAX - Bpm.MIN) * travel
    /** y (hero coordinates) of the weight centre when the arm is vertical: the scale is printed along it. */
    fun yOf(bpm: Int) = (h - armH) + wt + (bpm - Bpm.MIN).toFloat() / (Bpm.MAX - Bpm.MIN) * travel + wh / 2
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
    val shape = RoundedCornerShape(30.dp)

    Box(
        Modifier.fillMaxWidth().height(heroDp.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(p.h1, p.h2)), shape)
            .border(1.dp, p.hbd, shape)
            .pointerInput(s.vis) {
                if (s.vis != Vis.PEND) return@pointerInput
                val dp = density.density
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val g = Geo(size.width.toFloat(), size.height.toFloat(), dp)
                    fun along(pos: Offset): Float {
                        val a = Math.toRadians(v.armDeg.toDouble())
                        return ((pos.x - g.cx) * sin(a) - (pos.y - g.h) * cos(a)).toFloat()
                    }
                    val a0 = Math.toRadians(v.armDeg.toDouble())
                    val lateral = ((down.position.x - g.cx) * cos(a0) + (down.position.y - g.h) * sin(a0)).toFloat()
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
                p.ac.copy(alpha = min(1f, g * 1.4f)), cornerRadius = CornerRadius(30.dp.toPx()),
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
                    "${s.bpm}", color = p.hbpm, fontSize = min(54f, cfg.screenWidthDp * .13f).sp, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.04).em, maxLines = 1
                )
                Txt("BPM", color = p.ac, size = 12.sp, weight = FontWeight.Bold)
            }
            val tshape = RoundedCornerShape(20.dp)
            Box(
                Modifier.heightIn(min = 40.dp).clip(tshape).background(p.hbtn, tshape).border(1.dp, p.hbtnb, tshape)
                    .clickable { model.sheetOpen = true }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Txt("${tempoName(s.bpm)} ▾", color = p.hi, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1) }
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

private val WOOD_TOP = Color(0xFF86532C)
private val WOOD_MID = Color(0xFF62381B)
private val WOOD_BOT = Color(0xFF3F2312)

private fun DrawScope.drawPendulum(s: Settings, armDeg: Float, dragging: Boolean, p: Pal, tm: TextMeasurer) {
    val dp = density
    val g = Geo(size.width, size.height, dp)
    val h = g.h
    val cx = g.cx

    // wooden body (trapezoid) with scale
    val bh = .667f * h
    val bw = .587f * h
    val bBottom = h + 2 * dp
    val bTop = bBottom - bh
    val bLeft = cx - bw / 2
    val body = Path().apply {
        moveTo(bLeft + bw * .27f, bTop); lineTo(bLeft + bw * .73f, bTop); lineTo(bLeft + bw, bBottom); lineTo(bLeft, bBottom); close()
    }
    clipPath(body) {
        drawRect(Brush.verticalGradient(0f to WOOD_TOP, .55f to WOOD_MID, 1f to WOOD_BOT, startY = bTop, endY = bBottom), Offset(bLeft, bTop), Size(bw, bh))
        drawRect(
            Brush.horizontalGradient(
                0f to Color(0x8C000000), .15f to Color.Transparent, .33f to Color(0x1FFFE2B4), .52f to Color.Transparent,
                .8f to Color(0x33000000), 1f to Color(0x94000000), startX = bLeft, endX = bLeft + bw
            ), Offset(bLeft, bTop), Size(bw, bh)
        )
        val slotTop = bTop + 16 * dp
        val slotBot = bBottom - 34 * dp
        drawRoundRect(Color(0xFFC79A4E), Offset(cx - 8 * dp, slotTop - 2 * dp), Size(16 * dp, slotBot - slotTop + 4 * dp), CornerRadius(8 * dp))
        drawRoundRect(Color(0xFF0B0603), Offset(cx - 6 * dp, slotTop), Size(12 * dp, slotBot - slotTop), CornerRadius(6 * dp))
        // ticks every 20 BPM on both sides of the slot
        val tickLen = 46f * dp * .36f
        val tick = Color(0xB3FFECC8)
        var b = Bpm.MIN
        while (b <= Bpm.MAX) {
            val y = g.yOf(b)
            if (y >= slotTop && y <= slotBot) {
                drawLine(tick, Offset(cx - 23 * dp, y), Offset(cx - 23 * dp + tickLen, y), 1.5f * dp)
                drawLine(tick, Offset(cx + 23 * dp - tickLen, y), Offset(cx + 23 * dp, y), 1.5f * dp)
            }
            b += 20
        }
        // numerals
        val k = bh / 200f
        val style = TextStyle(color = Color(0xD9FFECC8), fontSize = (10f * k).toSp(), fontWeight = FontWeight.SemiBold)
        for (n in intArrayOf(60, 100, 140, 180, 220, 260, 300)) {
            val lay = tm.measure(n.toString(), style)
            drawText(lay, topLeft = Offset(bLeft + 62 * k - lay.size.width, g.yOf(n) + 3.5f * k - lay.firstBaseline))
        }
    }

    // base
    val baseW = .787f * h
    val base = Path().apply {
        addRoundRect(RoundRect(cx - baseW / 2, h - 16 * dp, cx + baseW / 2, h + 1f, CornerRadius(8 * dp), CornerRadius(8 * dp), CornerRadius.Zero, CornerRadius.Zero))
    }
    drawPath(base, Brush.verticalGradient(listOf(Color(0xFF8F5A31), Color(0xFF4B2A14)), startY = h - 16 * dp, endY = h))

    // arm + weight
    rotate(armDeg, pivot = Offset(cx, h)) {
        val aw = 5 * dp
        drawRect(
            Brush.horizontalGradient(0f to Color(0xFF767C86), .45f to Color(0xFFECEFF4), 1f to Color(0xFF69707A), startX = cx - aw / 2, endX = cx + aw / 2),
            Offset(cx - aw / 2, h - g.armH), Size(aw, g.armH)
        )
        val wy = h - g.dist(s.bpm) - g.wh / 2
        val wx = cx - g.ww / 2
        val ac = if (dragging) lerp(p.ac, Color.White, .18f) else p.ac
        val wp = Path().apply {
            addRoundRect(RoundRect(wx, wy, wx + g.ww, wy + g.wh, CornerRadius(7 * dp), CornerRadius(7 * dp), CornerRadius(9 * dp), CornerRadius(9 * dp)))
        }
        drawPath(Path().apply { addPath(wp, Offset(0f, 3 * dp)) }, Color(0x59000000))
        drawPath(wp, Brush.verticalGradient(0f to lerp(ac, Color.White, .4f), .55f to ac, 1f to lerp(ac, Color.Black, .25f), startY = wy, endY = wy + g.wh))
        drawLine(Color(0x8CFFFFFF), Offset(wx + 4 * dp, wy + 1.2f * dp), Offset(wx + g.ww - 4 * dp, wy + 1.2f * dp), 1.2f * dp)
        drawCircle(
            Brush.radialGradient(listOf(lerp(ac, Color.White, .4f), lerp(ac, Color.Black, .35f)), center = Offset(cx - 1.5f * dp, wy + g.wh / 2 - 1.5f * dp), radius = 5 * dp),
            4 * dp, Offset(cx, wy + g.wh / 2)
        )
    }

    // pivot
    val pc = Offset(cx, h - 3 * dp)
    drawCircle(Color(0xFF4A2C14), 26 * dp, pc)
    drawCircle(Brush.radialGradient(0f to Color(0xFFF6DC9A), .55f to Color(0xFFBD8D41), 1f to Color(0xFF6E4C1D), center = Offset(pc.x - 7 * dp, pc.y - 8 * dp), radius = 34 * dp), 23 * dp, pc)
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
        dot(pos(i.toFloat() / n, false), rad, if (a == Acc.MUTE) p.hmu else p.hi, i == bi, a == Acc.MUTE)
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
            val shape = RoundedCornerShape(5.dp)
            Box(
                Modifier.weight(1f).height(40.dp)
                    .semantics { contentDescription = model.t("beat_aria", i + 1, model.t("acc_${a.key}")) }
                    .clickable { model.cycleAccent(i) },
                contentAlignment = Alignment.Center
            ) {
                val hh = when (a) { Acc.F -> 22; Acc.MF -> 14; Acc.P -> 8; Acc.MUTE -> 6 }.dp
                val m = Modifier.fillMaxWidth().height(hh)
                if (a == Acc.MUTE) Box(m.border(2.dp, if (on) p.hi else p.mu, shape))
                else Box(m.background((if (on) p.hi else p.ac).copy(alpha = if (a == Acc.P && !on) .5f else 1f), shape))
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
    drawCircle(
        Brush.radialGradient(listOf(p.k1, p.k2), center = Offset(120f * k, 85.2f * k), radius = 162.4f * k),
        116f * k, c
    )
    drawCircle(p.ln, 116f * k, c, style = Stroke(2f * k))
    rotate(bpm * 6f, pivot = c) {
        for (i in 0 until 60) {
            val long = i % 5 == 0
            val zero = i == 0
            val len = if (zero) 28f else if (long) 20f else 12f
            rotate(i * 6f, pivot = c) {
                drawLine(
                    if (zero) p.ac else if (long) p.tx else p.mu,
                    Offset(120f * k, (120f - 111f) * k), Offset(120f * k, (120f - 111f + len) * k),
                    (if (zero) 5f else if (long) 3f else 2f) * k, StrokeCap.Round
                )
            }
        }
    }
    drawCircle(
        Brush.radialGradient(listOf(p.k1, p.k2), center = Offset(104f * k, 88f * k), radius = 128f * k),
        80f * k, c
    )
    drawCircle(p.ln, 80f * k, c, style = Stroke(2f * k))
    if (side != 0) {
        val tl = Offset(c.x - 80f * k, c.y - 80f * k)
        drawArc(p.ac.copy(alpha = .2f), if (side < 0) 90f else 270f, 180f, true, tl, Size(160f * k, 160f * k))
    }
    val st = TextStyle(color = p.mu, fontSize = (28f * k).toSp(), fontWeight = FontWeight.SemiBold)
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
        drawCircle(p.ac.copy(alpha = .22f), sz * .62f, Offset(sz / 2, sz / 2))
        drawCircle(
            Brush.radialGradient(0f to lerp(p.ac, Color.White, .35f), .55f to p.ac, 1f to lerp(p.ac, Color.Black, .2f), center = Offset(sz * .35f, sz * .28f), radius = sz * .9f),
            sz / 2, Offset(sz / 2, sz / 2)
        )
        if (playing) {
            val a = sz * .30f
            drawRoundRect(p.on, Offset((sz - a) / 2, (sz - a) / 2), Size(a, a), CornerRadius(3.dp.toPx()))
        } else {
            val iw = sz * .32f; val ih = sz * .38f
            val left = (sz - iw) / 2 + .1f * iw; val topY = (sz - ih) / 2
            drawPath(Path().apply { moveTo(left, topY); lineTo(left + iw, sz / 2); lineTo(left, topY + ih); close() }, p.on)
        }
    }
}
