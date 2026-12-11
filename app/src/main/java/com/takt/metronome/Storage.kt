package com.takt.metronome

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Persistent storage: one SharedPreferences file with the same three kinds of records as the original app. */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("takt", Context.MODE_PRIVATE)

    fun loadSettings(): Settings = sanitize(DEFAULT, parseObject(p.getString("takt.state", null))).fixed()
    fun saveSettings(s: Settings) { p.edit().putString("takt.state", s.toJson().toString()).apply() }

    fun loadSongs(): List<Song> {
        val raw = p.getString("takt.songs", null)
        val arr = try { if (raw == null) null else JSONArray(raw) } catch (e: Exception) { null } ?: return DEFAULT_SONGS
        val out = ArrayList<Song>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val so = o.optJSONObject("s") ?: continue
            val name = o.optString("name", "").take(40)
            val dk = o.optString("dk", "").let { if (it in BUILTIN_KEYS) it else (LEGACY_SONG_NAMES[name] ?: "") }
            out.add(Song(name, dk, cleanSong(so)))
        }
        return out
    }

    fun saveSongs(songs: List<Song>) {
        val arr = JSONArray()
        songs.forEach { sg -> arr.put(JSONObject().put("name", sg.name).put("dk", sg.dk).put("s", sg.s.toSongJson())) }
        p.edit().putString("takt.songs", arr.toString()).apply()
    }

    fun practice(day: String): Int = p.getInt("takt.practice.$day", 0)
    fun savePractice(day: String, sec: Int) { p.edit().putInt("takt.practice.$day", sec).apply() }

    companion object {
        fun today(): String = LocalDate.now().toString()     // LOCAL date, not UTC
    }
}

private fun parseObject(raw: String?): JSONObject? = try { if (raw == null) null else JSONObject(raw) } catch (e: Exception) { null }

private fun JSONObject.num(k: String): Double? = (opt(k) as? Number)?.toDouble()?.takeIf { it.isFinite() }
private fun JSONObject.bool(k: String): Boolean? = opt(k) as? Boolean

/** Turns anything into a FULL template (all song keys), filling gaps from the defaults. */
fun cleanSong(raw: JSONObject): Settings = DEFAULT.withSongOf(sanitize(DEFAULT, raw))

/** Accepts anything, returns ONLY valid fields: a corrupt record cannot break the app. */
fun sanitize(base: Settings, o: JSONObject?): Settings {
    if (o == null) return base
    var s = base
    o.num("bpm")?.let { s = s.copy(bpm = Math.round(it.clampTo(Bpm.MIN.toDouble(), Bpm.MAX.toDouble())).toInt()) }
    o.num("beats")?.let { s = s.copy(beats = Math.round(it.clampTo(1.0, 16.0)).toInt()) }
    o.num("vol")?.let { s = s.copy(vol = it.clampTo(.5, 1.0).toFloat()) }
    o.num("sv")?.let { s = s.copy(sv = it.clampTo(.1, 1.0).toFloat()) }
    o.num("nv")?.toInt()?.let { if (it in NOTE_VALUES) s = s.copy(nv = it) }
    Snd.of(o.opt("sound"))?.let { s = s.copy(sound = it) }
    Vis.of(o.opt("vis"))?.let { s = s.copy(vis = it) }
    Cnt.of(o.opt("cnt"))?.let { s = s.copy(cnt = it) }
    ThemeMode.of(o.opt("theme"))?.let { s = s.copy(theme = it) }
    NoteNames.of(o.opt("nn"))?.let { s = s.copy(nn = it) }
    (o.opt("pal") as? String)?.let { if (it in PALETTES) s = s.copy(pal = it) }
    (o.opt("lang") as? String)?.let { l -> if (LANGS.any { it.first == l }) s = s.copy(lang = l) }
    o.bool("voice")?.let { s = s.copy(voice = it) }
    o.bool("tint")?.let { s = s.copy(tint = it) }
    o.bool("vib")?.let { s = s.copy(vib = it) }
    o.bool("flash")?.let { s = s.copy(flash = it) }
    o.bool("awake")?.let { s = s.copy(awake = it) }

    o.optJSONArray("acc")?.let { a ->
        if (a.length() > 0) s = s.copy(acc = List(minOf(a.length(), 16)) { i -> Acc.of(a.opt(i)) })
    }
    val sn = o.num("sn")
    val sm = o.optJSONArray("sm")
    if (sn != null && sn == Math.floor(sn) && sn in 1.0..16.0 && sm != null && sm.length() == sn.toInt()) {
        s = s.copy(sn = sn.toInt(), sm = List(sm.length()) { i ->
            if (i == 0) true else when (val x = sm.opt(i)) { is Boolean -> x; is Number -> x.toDouble() != 0.0; else -> false }
        })
    }
    o.optJSONObject("pl")?.let { p ->
        var r = s.pl
        p.bool("on")?.let { r = r.copy(on = it) }
        p.num("n")?.let { r = r.copy(n = Math.round(it).toInt().coerceIn(1, 16)) }
        Snd.of(p.opt("snd"))?.let { r = r.copy(snd = it) }
        s = s.copy(pl = r)
    }
    o.optJSONObject("tr")?.let { p ->
        var r = s.tr
        p.bool("on")?.let { r = r.copy(on = it) }
        p.num("play")?.let { r = r.copy(play = Math.round(it).toInt().coerceIn(1, 16)) }
        p.num("mute")?.let { r = r.copy(mute = Math.round(it).toInt().coerceIn(1, 16)) }
        s = s.copy(tr = r)
    }
    o.optJSONObject("rp")?.let { p ->
        var r = s.rp
        p.bool("on")?.let { r = r.copy(on = it) }
        p.num("step")?.let { r = r.copy(step = Math.round(it).toInt().coerceIn(1, 30)) }
        p.num("every")?.let { r = r.copy(every = Math.round(it).toInt().coerceIn(1, 32)) }
        p.num("target")?.let { r = r.copy(target = Math.round(it).toInt().coerceIn(Bpm.MIN, Bpm.MAX)) }
        s = s.copy(rp = r)
    }
    return s.fixed()
}

fun Settings.toSongJson(): JSONObject = JSONObject()
    .put("bpm", bpm).put("beats", beats).put("nv", nv)
    .put("acc", JSONArray(acc.map { it.key }))
    .put("sn", sn).put("sm", JSONArray(sm.map { if (it) 1 else 0 }))
    .put("sv", sv.toDouble()).put("sound", sound.key)
    .put("pl", JSONObject().put("on", pl.on).put("n", pl.n).put("snd", pl.snd.key))

fun Settings.toJson(): JSONObject = toSongJson()
    .put("voice", voice).put("cnt", cnt.key).put("vol", vol.toDouble()).put("vis", vis.key).put("tint", tint)
    .put("vib", vib).put("flash", flash).put("awake", awake)
    .put("tr", JSONObject().put("on", tr.on).put("play", tr.play).put("mute", tr.mute))
    .put("rp", JSONObject().put("on", rp.on).put("step", rp.step).put("every", rp.every).put("target", rp.target))
    .put("theme", theme.key).put("pal", pal).put("lang", lang).put("nn", nn.key)
