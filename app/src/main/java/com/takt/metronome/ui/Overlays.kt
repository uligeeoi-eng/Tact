package com.takt.metronome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.takt.metronome.AppModel
import com.takt.metronome.TEMPO_RANGES
import kotlinx.coroutines.delay
import kotlin.math.min

/** Colour wash on every beat (and the optional white flash). Draws only; never intercepts touches. */
@Composable
fun FlashOverlay(model: AppModel) {
    val p = LocalPal.current
    val v = model.vis
    Box(Modifier.fillMaxSize().drawBehind {
        val a = v.overlay
        if (a > 0f) drawRect((when (v.overlayKind) { 2 -> Color.White; 1 -> p.hi; else -> p.lo }).copy(alpha = a.coerceAtMost(1f)))
    })
}

private fun Modifier.swallowTouches(): Modifier = this.clickable(interactionSource = MutableInteractionSource(), indication = null) {}

@Composable
fun StageOverlay(model: AppModel) {
    val p = LocalPal.current
    val cfg = LocalConfiguration.current
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bg2, p.bg))).swallowTouches()
            .windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        val sg = model.songs.getOrNull(model.curSong)
        Txt(if (sg != null) model.songName(sg) else "", color = p.mu, size = 24.sp, align = TextAlign.Center)
        androidx.compose.material3.Text(
            "${model.s.bpm}", color = p.tx, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em, maxLines = 1,
            fontSize = min(cfg.screenWidthDp * .38f, cfg.screenHeightDp * .42f).sp, lineHeight = min(cfg.screenWidthDp * .38f, cfg.screenHeightDp * .42f).sp
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TButton(model.t("back"), { model.stepSong(-1) }, Modifier.weight(1f))
            TButton(model.t(if (model.playing) "stop" else "start"), { model.toggle() }, Modifier.weight(1.4f), primary = true)
            TButton(model.t("next"), { model.stepSong(1) }, Modifier.weight(1f))
        }
        TButton(model.t("close"), { model.stageOpen = false }, Modifier.padding(top = 12.dp))
    }
}

@Composable
fun TempoSheet(model: AppModel) {
    val p = LocalPal.current
    val bpm = model.s.bpm
    Box(
        Modifier.fillMaxSize().background(Color(0x8C000000)).swallowTouches().clickable(interactionSource = MutableInteractionSource(), indication = null) { model.sheetOpen = false },
        contentAlignment = Alignment.BottomCenter
    ) {
        val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(.78f).clip(shape)
                .background(Brush.verticalGradient(listOf(p.sf2, p.sf)), shape).border(1.dp, p.ln, shape)
                .swallowTouches().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp).padding(top = 10.dp, bottom = 14.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).heightIn(min = 4.dp).clip(RoundedCornerShape(2.dp)).background(p.ln).size(40.dp, 4.dp))
            Txt(model.t("tempo"), Modifier.padding(start = 4.dp, top = 10.dp, bottom = 8.dp), size = 18.sp, weight = FontWeight.Bold)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TEMPO_RANGES.forEachIndexed { i, r ->
                    val on = bpm >= r.lo && bpm <= r.hi
                    val rs = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(rs).background(if (on) p.ac.copy(alpha = .16f) else Color.Transparent, rs)
                            .border(1.dp, if (on) p.ac else p.ln, rs)
                            .clickable { model.setBpm(r.lo.toDouble()); model.sheetOpen = false }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Txt(r.name, weight = FontWeight.Bold)
                            Muted(model.t(r.descKey), size = 13.sp)
                        }
                        Txt("${r.lo}–${r.hi}", color = if (on) p.act else p.mu, weight = FontWeight.SemiBold)
                    }
                }
            }
            TButton(model.t("close"), { model.sheetOpen = false }, Modifier.fillMaxWidth().padding(top = 10.dp))
        }
    }
}

@Composable
fun DialogHost(model: AppModel) {
    val d = model.dialog ?: return
    val p = LocalPal.current
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).swallowTouches().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(20.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(p.sf, shape).border(1.dp, p.ln, shape).padding(18.dp)) {
            Txt(d.title, size = 18.sp, weight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            Muted(d.text, Modifier.padding(bottom = 14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (d.no != null) TButton(d.no, { model.resolveDialog(false) }, Modifier.weight(1f))
                TButton(d.yes, { model.resolveDialog(true) }, Modifier.weight(1f), primary = true)
            }
        }
    }
}

@Composable
fun ToastHost(model: AppModel) {
    val t = model.toastMsg ?: return
    val p = LocalPal.current
    LaunchedEffect(t.id) { delay(t.ms); model.dismissToast(t.id) }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 90.dp), contentAlignment = Alignment.BottomCenter) {
        val shape = RoundedCornerShape(12.dp)
        Box(Modifier.padding(horizontal = 16.dp).clip(shape).background(p.tx, shape).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Txt(t.text, color = p.bg, size = 15.sp, align = TextAlign.Center)
        }
    }
}
