package com.takt.metronome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.takt.metronome.AppModel
import kotlinx.coroutines.delay

@Composable
fun TemplatesTab(model: AppModel) {
    val p = LocalPal.current
    var name by remember { mutableStateOf("") }
    var sure by remember { mutableIntStateOf(-1) }       // template whose ✕ is waiting for the second tap
    LaunchedEffect(sure) { if (sure >= 0) { delay(3000); sure = -1 } }

    fun save() { model.saveSong(name); name = "" }

    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextInput(name, { name = it }, model.t("song_ph"), { save() }, Modifier.weight(1f))
            TButton(model.t("save_cur"), { save() })
        }
        if (model.songs.isEmpty()) {
            Muted(model.t("songs_empty"), Modifier.fillMaxWidth().padding(top = 8.dp), 13.sp, TextAlign.Center)
        }
        model.songs.forEachIndexed { i, sg ->
            val shape = RoundedCornerShape(Rad.panel)
            val cur = i == model.curSong
            Row(
                Modifier.fillMaxWidth().clip(shape).background(p.sf2, shape).border(if (cur) 2.dp else 1.dp, if (cur) p.ac else p.ln, shape),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier.weight(1f).clickable { sure = -1; model.loadSong(i, true) }.padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 44.dp)
                ) {
                    Txt(model.songName(sg), weight = FontWeight.Bold, maxLines = 1)
                    val st = sg.s
                    Muted(model.t("song_detail", st.bpm, st.beats, st.nv) + if (st.pl.on) ", ${st.beats}:${st.pl.n}" else "", size = 13.sp)
                }
                val armed = sure == i
                Row(
                    Modifier.heightIn(min = 52.dp).width(if (armed) 96.dp else 56.dp).clickable {
                        if (armed) { sure = -1; model.removeSong(i) } else sure = i
                    }.semantics { contentDescription = if (armed) model.t("rm_sure") else model.t("rm_aria", model.songName(sg)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Txt(if (armed) model.t("rm_confirm") else "✕", Modifier.weight(1f), color = if (armed) p.act else p.mu, weight = FontWeight.Bold, align = TextAlign.Center)
                }
            }
        }
    }
}
