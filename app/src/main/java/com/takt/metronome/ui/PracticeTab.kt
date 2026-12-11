package com.takt.metronome.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takt.metronome.AppModel
import com.takt.metronome.fmtTime

@Composable
fun PracticeTab(model: AppModel) {
    val s = model.s
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card {
            H2(model.t("pt"))
            Muted(model.t("pt_p"))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Muted(model.t("today"))
                    Txt(fmtTime(model.today), size = 30.sp, weight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Muted(model.t("session"))
                    Txt(fmtTime(model.sess), size = 30.sp, weight = FontWeight.Bold)
                }
                TButton(model.t("reset_s"), { model.resetSession() }, small = true)
            }
        }
        Card {
            H2(model.t("tr_t"))
            Muted(model.t("tr_p"))
            SwitchRow(model.t("on"), s.tr.on) { on -> model.update { it.copy(tr = it.tr.copy(on = on)) } }
            RowGap {
                NumField(model.t("tr_play"), s.tr.play, 1, 16, { n -> model.update { it.copy(tr = it.tr.copy(play = n)) } }, Modifier.weight(1f))
                NumField(model.t("tr_mute"), s.tr.mute, 1, 16, { n -> model.update { it.copy(tr = it.tr.copy(mute = n)) } }, Modifier.weight(1f))
            }
        }
        Card {
            H2(model.t("rp_t"))
            Muted(model.t("rp_p"))
            SwitchRow(model.t("on"), s.rp.on) { on -> model.onRampEnabled(on); model.update { it.copy(rp = it.rp.copy(on = on)) } }
            RowGap {
                NumField(model.t("rp_step"), s.rp.step, 1, 30, { n -> model.update { it.copy(rp = it.rp.copy(step = n)) } }, Modifier.weight(1f))
                NumField(model.t("rp_every"), s.rp.every, 1, 32, { n -> model.update { it.copy(rp = it.rp.copy(every = n)) } }, Modifier.weight(1f))
                NumField(model.t("rp_target"), s.rp.target, 20, 300, { n -> model.update { it.copy(rp = it.rp.copy(target = n)) } }, Modifier.weight(1f))
            }
            val info = when {
                !s.rp.on -> ""
                s.bpm == s.rp.target -> model.t("rp_done")
                else -> model.t("rp_info", minOf(model.rampBars + 1, s.rp.every), s.rp.every, if (s.rp.target > s.bpm) minOf(s.bpm + s.rp.step, s.rp.target) else maxOf(s.bpm - s.rp.step, s.rp.target))
            }
            if (info.isNotEmpty()) Muted(info, Modifier.fillMaxWidth().padding(top = 8.dp), 13.sp, TextAlign.Center)
        }
    }
}
