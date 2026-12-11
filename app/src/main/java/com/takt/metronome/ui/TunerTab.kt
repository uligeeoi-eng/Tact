package com.takt.metronome.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takt.metronome.AppModel
import com.takt.metronome.Clefs
import com.takt.metronome.engine.TunerMath
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val MARK = "♯"

@Composable
fun TunerTab(model: AppModel) {
    val p = LocalPal.current
    val s = model.s
    val tm = rememberTextMeasurer()
    val bass = remember { PathParser().parsePathString(Clefs.BASS_PATH).toPath() }
    val treble = remember { PathParser().parsePathString(Clefs.TREBLE_PATH).toPath() }

    val hz = model.tunerHz
    val x = if (hz > 0) TunerMath.midiOf(hz) else 0.0
    val m: Int? = if (hz > 0) x.roundToInt() else null
    val cents = if (m != null) ((x - m) * 100).roundToInt() else 0
    val name = if (m != null) TunerMath.noteName(m, s.nn, s.lang) else "—"
    var hzText = if (m != null) model.t("tn_hz", String.format(java.util.Locale.US, "%.1f", hz)) else ""
    if (m != null && s.nn == com.takt.metronome.NoteNames.CLS) hzText = TunerMath.octaveName(TunerMath.octave(m), s.lang) + "\n" + hzText
    val dn = m?.let { TunerMath.diatonic(it) }

    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.weight(1f).aspectRatio(120f / 160f).semantics { contentDescription = model.t("tn_bass") }) {
                    drawStaff(bass, Clefs.BASS_D_BOTTOM, dn?.first, dn?.second == true, p, tm)
                }
                Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(name, size = 48.sp, weight = FontWeight.Bold, align = TextAlign.Center, maxLines = 1)
                    Muted(hzText, size = 13.sp, align = TextAlign.Center)
                }
                Canvas(Modifier.weight(1f).aspectRatio(120f / 160f).semantics { contentDescription = model.t("tn_treble") }) {
                    drawStaff(treble, Clefs.TREBLE_D_BOTTOM, dn?.first, dn?.second == true, p, tm)
                }
            }
            // cents meter
            val ok = m != null && abs(cents) <= 5
            Box(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 10.dp)) {
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    val w = size.width; val h = size.height
                    drawRoundRect(p.tr, Offset.Zero, Size(w, h), CornerRadius(5.dp.toPx()))
                    drawRect(p.ok.copy(alpha = .38f), Offset(w * .46f, 0f), Size(w * .08f, h))
                    drawLine(p.mu, Offset(w / 2, -6.dp.toPx()), Offset(w / 2, h + 6.dp.toPx()), 2.dp.toPx())
                    if (m != null) {
                        val nx = w * (50f + cents.coerceIn(-50, 50)) / 100f
                        drawRoundRect(if (ok) p.ok else p.ac, Offset(nx - 4.dp.toPx(), -6.dp.toPx()), Size(8.dp.toPx(), 22.dp.toPx()), CornerRadius(4.dp.toPx()))
                    }
                }
            }
            Muted(if (m != null) (if (cents > 0) "+" else "") + cents + " ¢" else "", Modifier.fillMaxWidth().height(22.dp), align = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                TButton(model.t(if (model.tunerOn) "tn_off" else "tn_on"), { model.tunerToggle() }, primary = !model.tunerOn)
            }
            if (model.tunerMsg.isNotEmpty()) Muted(model.t(model.tunerMsg), Modifier.fillMaxWidth().padding(top = 8.dp), 13.sp, TextAlign.Center)
        }
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                H2(model.t("tn_hist"))
                TButton(model.t("tn_clear"), { model.clearHistory() }, small = true)
            }
            if (model.hist.isEmpty()) Muted(model.t("tn_hist_empty"), Modifier.padding(bottom = 8.dp), 13.sp)
            History(model, bass, treble, tm)
        }
    }
}

/** Staff with clef and (if it fits within 3 ledger lines) the note. */
private fun DrawScope.drawStaff(clef: Path, dBottom: Int, d: Int?, sharp: Boolean, p: Pal, tm: TextMeasurer) {
    val k = size.width / 120f
    val y0 = TunerMath.STAFF_Y0
    val gap = TunerMath.STAFF_GAP
    val half = gap / 2
    val lineC = p.mu.copy(alpha = .7f)
    for (i in 0..4) drawLine(lineC, Offset(6f * k, (y0 - i * gap) * k), Offset(114f * k, (y0 - i * gap) * k), 1.2f * k)
    scale(k, k, pivot = Offset.Zero) { drawPath(clef, p.tx) }
    if (d == null) return
    val s = d - dBottom
    if (s < TunerMath.S_MIN || s > TunerMath.S_MAX) return
    val y = y0 - s * half
    fun ledger(kk: Int) = drawLine(lineC, Offset(58f * k, (y0 - kk * half) * k), Offset(86f * k, (y0 - kk * half) * k), 1.2f * k)
    var kk = -2
    while (kk >= s) { ledger(kk); kk -= 2 }
    kk = 10
    while (kk <= s) { ledger(kk); kk += 2 }
    rotate(-18f, pivot = Offset(72f * k, y * k)) {
        drawOval(p.ac, Offset((72f - 8f) * k, (y - 5.5f) * k), Size(16f * k, 11f * k))
    }
    if (sharp) {
        val lay = tm.measure(MARK, TextStyle(color = p.tx, fontSize = (22f * k).toSp()))
        drawText(lay, topLeft = Offset(48f * k, (y + 7f) * k - lay.firstBaseline))
    }
}

private const val HG_YT = 100f
private const val HG_G = 12f
private const val HG_H = 224f
private const val HG_DX = 28f
private const val HG_X0 = 24f

/** The history written like a melodic dictation on a grand staff. */
@Composable
private fun History(model: AppModel, bass: Path, treble: Path, tm: TextMeasurer) {
    val p = LocalPal.current
    val scroll = rememberScrollState()
    val hist = model.hist
    val w = maxOf(300f, HG_X0 + hist.size * HG_DX + 24f)
    LaunchedEffect(hist.size) { delay(40); scroll.scrollTo(scroll.maxValue) }
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().height(176.dp).clip(shape).background(p.sf2, shape).border(1.dp, p.ln, shape)) {
        Canvas(Modifier.width((56f * 176f / HG_H).dp).height(176.dp).semantics { contentDescription = model.t("tn_hist") }) {
            val k = size.height / HG_H
            histLines(p, k, 6f, 56f)
            drawLine(p.mu.copy(alpha = .7f), Offset(6f * k, (HG_YT - 4 * HG_G) * k), Offset(6f * k, (HG_YT + 6 * HG_G) * k), 1.2f * k)
            scale(k, k, pivot = Offset.Zero) {
                androidx.compose.ui.graphics.drawscope.translate(0f, HG_YT - TunerMath.STAFF_Y0) { drawPath(treble, p.tx) }
                androidx.compose.ui.graphics.drawscope.translate(0f, HG_YT + 6 * HG_G - TunerMath.STAFF_Y0) { drawPath(bass, p.tx) }
            }
        }
        Box(Modifier.weight(1f).height(176.dp).horizontalScroll(scroll)) {
            Canvas(Modifier.width((w * 176f / HG_H).dp).height(176.dp)) {
                val k = size.height / HG_H
                val line = p.mu.copy(alpha = .7f)
                histLines(p, k, 0f, w)
                hist.forEachIndexed { i, m ->
                    val pos = TunerMath.histPos(m) ?: return@forEachIndexed
                    val x = HG_X0 + i * HG_DX
                    val base = if (pos.treble) HG_YT else HG_YT + 6 * HG_G
                    val y = base - pos.s * 6
                    var kk = -2
                    while (kk >= pos.s) { drawLine(line, Offset((x - 12) * k, (base - kk * 6) * k), Offset((x + 12) * k, (base - kk * 6) * k), 1.2f * k); kk -= 2 }
                    kk = 10
                    while (kk <= pos.s) { drawLine(line, Offset((x - 12) * k, (base - kk * 6) * k), Offset((x + 12) * k, (base - kk * 6) * k), 1.2f * k); kk += 2 }
                    rotate(-18f, pivot = Offset(x * k, y * k)) { drawOval(p.tx, Offset((x - 8) * k, (y - 5.5f) * k), Size(16f * k, 11f * k)) }
                    if (pos.s < 4) drawLine(p.tx, Offset((x + 7) * k, (y - 1) * k), Offset((x + 7) * k, (y - 31) * k), 1.6f * k)
                    else drawLine(p.tx, Offset((x - 7) * k, (y + 1) * k), Offset((x - 7) * k, (y + 31) * k), 1.6f * k)
                    if (pos.sharp) {
                        val lay = tm.measure(MARK, TextStyle(color = p.tx, fontSize = (20f * k).toSp()))
                        drawText(lay, topLeft = Offset((x - 24) * k, (y + 7) * k - lay.firstBaseline))
                    }
                }
            }
        }
    }
}

private fun DrawScope.histLines(p: Pal, k: Float, x1: Float, x2: Float) {
    val c = p.mu.copy(alpha = .7f)
    for (i in 0..4) {
        val y1 = HG_YT - i * HG_G
        val y2 = HG_YT + 6 * HG_G - i * HG_G
        drawLine(c, Offset(x1 * k, y1 * k), Offset(x2 * k, y1 * k), 1.2f * k)
        drawLine(c, Offset(x1 * k, y2 * k), Offset(x2 * k, y2 * k), 1.2f * k)
    }
}
