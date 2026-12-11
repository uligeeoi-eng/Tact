package com.takt.metronome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takt.metronome.AppModel
import com.takt.metronome.Cnt
import com.takt.metronome.LANGS
import com.takt.metronome.NoteNames
import com.takt.metronome.PALETTES
import com.takt.metronome.ThemeMode

@Composable
fun SettingsTab(model: AppModel) {
    val s = model.s
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card {
            SwitchRow(model.t("voice"), s.voice) { model.setVoice(it) }
            Select(
                model.t("cnt_l"), s.cnt, Cnt.entries.map { it to model.t("cnt_${it.key}") },
                { v -> model.update { it.copy(cnt = v) } }, Modifier.padding(vertical = 6.dp)
            )
            SwitchRow(model.t("vib"), s.vib) { model.setVibration(it) }
            SwitchRow(model.t("tint"), s.tint) { on -> model.update { it.copy(tint = on) } }
            SwitchRow(model.t("flash"), s.flash) { on -> model.update { it.copy(flash = on) } }
            SwitchRow(model.t("awake"), s.awake) { on -> model.update { it.copy(awake = on) } }
        }
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Select(
                    model.t("theme"), s.theme, ThemeMode.entries.map { it to model.t("th_${it.key}") },
                    { v -> model.update { it.copy(theme = v) } }, Modifier.weight(1f)
                )
                Select(model.t("lang"), s.lang, LANGS, { v -> model.setLang(v) }, Modifier.weight(1f))
            }
            Select(
                model.t("nn"), s.nn, NoteNames.entries.map { it to model.t("nn_${it.key}") },
                { v -> model.update { it.copy(nn = v) } }, Modifier.fillMaxWidth().padding(top = 12.dp)
            )
        }
        Card {
            H2(model.t("pal") + ": " + model.t("pal_${s.pal}"))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                PALETTES.forEach { (key, c) ->
                    val col = Color(0xFF000000.toInt() or (if (p.light) c[3] else c[0]))
                    val on = key == s.pal
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(col, CircleShape)
                            .border(if (on) 3.dp else 1.dp, if (on) p.tx else p.ln, CircleShape)
                            .semantics { contentDescription = model.t("pal_$key") }
                            .clickable { model.update { it.copy(pal = key) } }
                    )
                }
            }
        }
        Muted(model.t("bg_note"), Modifier.fillMaxWidth(), 13.sp, TextAlign.Center)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TButton(model.t("reset"), { model.resetSettings() })
        }
    }
}
