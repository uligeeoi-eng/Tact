package com.takt.metronome.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.takt.metronome.AppModel
import com.takt.metronome.ThemeMode
import kotlin.math.max
import kotlin.math.min

@Composable
fun TaktRoot(model: AppModel) {
    val s = model.s
    val sysDark = isSystemInDarkTheme()
    val light = s.theme == ThemeMode.LIGHT || (s.theme == ThemeMode.AUTO && !sysDark)
    val pal = remember(light, s.pal) { makePal(light, s.pal) }
    val view = LocalView.current
    val activity = view.context as? Activity
    val cfg = LocalConfiguration.current

    SideEffect {
        activity?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
        }
    }
    val keepOn = model.playing && s.awake
    LaunchedEffect(keepOn) {
        val w = activity?.window ?: return@LaunchedEffect
        if (keepOn) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    // frame loop: runs only while something moves (playing or fading)
    LaunchedEffect(model.playing) {
        var last = 0L
        while (model.playing || model.vis.glow > 0f || model.vis.overlay > 0f) {
            val t = androidx.compose.runtime.withFrameNanos { it }
            val dt = if (last == 0L) .016f else ((t - last) / 1e9f).coerceIn(0f, .1f)
            last = t
            model.frame(dt)
        }
    }

    BackHandler {
        when {
            model.dialog != null -> model.resolveDialog(false)
            model.sheetOpen -> model.sheetOpen = false
            model.stageOpen -> model.stageOpen = false
            model.tab != 0 -> model.goTab(0)
            model.playing -> activity?.moveTaskToBack(true)
            else -> activity?.finish()
        }
    }

    val scheme = if (light) lightColorScheme(primary = pal.ac, onPrimary = pal.on, surface = pal.sf2, onSurface = pal.tx, background = pal.bg, onBackground = pal.tx)
    else darkColorScheme(primary = pal.ac, onPrimary = pal.on, surface = pal.sf2, onSurface = pal.tx, background = pal.bg, onBackground = pal.tx)

    CompositionLocalProvider(LocalPal provides pal) {
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(pal.bg2, pal.bg)))) {
                val maxW = if (cfg.screenWidthDp >= 700) 620.dp else 480.dp
                Column(
                    Modifier.align(Alignment.TopCenter).widthIn(max = maxW).fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth().imePadding()) {
                        key(model.tab) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                when (model.tab) {
                                    0 -> MetronomeTab(model)
                                    1 -> PracticeTab(model)
                                    2 -> TemplatesTab(model)
                                    3 -> SettingsTab(model)
                                    else -> TunerTab(model)
                                }
                            }
                        }
                    }
                    NavBar(model)
                }
                if (model.stageOpen) StageOverlay(model)
                FlashOverlay(model)
                if (model.sheetOpen) TempoSheet(model)
                DialogHost(model)
                ToastHost(model)
            }
        }
    }
}

@Composable
private fun NavBar(model: AppModel) {
    val p = LocalPal.current
    val cfg = LocalConfiguration.current
    val labelSize = min(10.5f, max(9f, cfg.screenWidthDp * .0285f)).sp
    Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.sf2, p.sf)))) {
        for (i in 0..4) {
            val on = model.tab == i
            val c = if (on) p.act else p.mu
            Column(
                Modifier.weight(1f).clickable { model.goTab(i) }
                    .drawBehind { if (on) drawRect(p.ac, Offset.Zero, Size(size.width, 2.dp.toPx())) }
                    .padding(top = 9.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavIcon(i, c)
                Txt(model.t("n$i"), color = c, size = labelSize, weight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

private val navPaths: Map<String, androidx.compose.ui.graphics.Path> by lazy {
    listOf(
        "M8 21L10 4h4l2 17z", "M12 16l4-9", "M12 9v4l3 2M9 2h6", "M4 6h16M4 12h16M4 18h10",
        "M4 7h10M18 7h2M4 17h2M10 17h10", "M6 11a6 6 0 0 0 12 0M12 17v4"
    ).associateWith { PathParser().parsePathString(it).toPath() }
}

@Composable
private fun NavIcon(i: Int, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val k = size.width / 24f
        val st = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(k, k, pivot = Offset.Zero) {
            fun path(d: String) = drawPath(navPaths.getValue(d), color, style = st)
            when (i) {
                0 -> { path("M8 21L10 4h4l2 17z"); path("M12 16l4-9") }
                1 -> { drawCircle(color, 8f, Offset(12f, 13f), style = st); path("M12 9v4l3 2M9 2h6") }
                2 -> path("M4 6h16M4 12h16M4 18h10")
                3 -> { path("M4 7h10M18 7h2M4 17h2M10 17h10"); drawCircle(color, 2f, Offset(16f, 7f), style = st); drawCircle(color, 2f, Offset(8f, 17f), style = st) }
                else -> { drawRoundRect(color, Offset(9f, 3f), Size(6f, 11f), CornerRadius(3f), style = st); path("M6 11a6 6 0 0 0 12 0M12 17v4") }
            }
        }
    }
}
