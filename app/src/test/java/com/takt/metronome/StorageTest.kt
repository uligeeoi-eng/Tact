package com.takt.metronome

import org.json.JSONObject
import org.junit.Assert
import org.junit.Test

class StorageTest {
    @Test
    fun settingsSurviveARoundTrip() {
        val s = Settings(
            bpm = 133, beats = 7, nv = 8, acc = List(7) { if (it == 0) Acc.F else Acc.P }, sn = 3, sm = listOf(true, false, true),
            sv = .35f, sound = Snd.KICK, voice = true, cnt = Cnt.H, vol = .7f, vis = Vis.RING, vib = true,
            pl = Poly(true, 5, Snd.HAT), tr = Trainer(true, 3, 2), rp = Ramp(true, 7, 3, 180),
            theme = ThemeMode.LIGHT, pal = "teal", lang = "uk", nn = NoteNames.CLS
        )
        val back = sanitize(DEFAULT, JSONObject(s.toJson().toString()))
        Assert.assertEquals(s, back)
    }

    @Test
    fun corruptValuesAreClampedOrIgnored() {
        val o = JSONObject("""{"bpm": 9999, "beats": 99, "vol": 5, "sound": "nope", "acc": ["f", "zzz"], "sn": 2, "sm": [1], "pal": "x", "lang": "xx"}""")
        val s = sanitize(DEFAULT, o)
        Assert.assertEquals(Bpm.MAX, s.bpm)
        Assert.assertEquals(16, s.beats)
        Assert.assertEquals(1f, s.vol, 0f)
        Assert.assertEquals(DEFAULT.sound, s.sound)
        Assert.assertEquals(DEFAULT.sn, s.sn)            // sn/sm are accepted only as a consistent pair
        Assert.assertEquals(DEFAULT.pal, s.pal)
        Assert.assertEquals(DEFAULT.lang, s.lang)
        Assert.assertEquals(s.beats, s.acc.size)         // accent list always matches the metre
    }

    @Test
    fun templateKeepsOnlySongFields() {
        val o = JSONObject("""{"bpm": 90, "beats": 3, "vol": .6, "theme": "light"}""")
        val song = cleanSong(o)
        Assert.assertEquals(90, song.bpm)
        Assert.assertEquals(3, song.beats)
        Assert.assertEquals(DEFAULT.vol, song.vol, 0f)   // not a song field: ignored
        Assert.assertEquals(DEFAULT.theme, song.theme)
    }
}
