package de.cozy.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.io.File

/**
 * All adjustable settings in one place. Every option is declared once (label, values, default);
 * the settings panel is built from this list, the screens read values with Cfg.s / b / i.
 * Stored in SharedPreferences "cozy_cfg" (weather place and timer state stay in "cozy").
 */
object Cfg {
    const val PREFS = "cozy_cfg"

    sealed class Opt(val key: String, val label: String) {
        var hint: String? = null
    }
    class Choice(key: String, label: String, val values: List<Pair<String, String>>, val def: String) : Opt(key, label)
    class Toggle(key: String, label: String, val def: Boolean) : Opt(key, label)
    class Num(key: String, label: String, val min: Int, val max: Int, val step: Int, val def: Int, val unit: String) : Opt(key, label)
    class Action(key: String, label: String, val value: (Context) -> String = { "" }) : Opt(key, label)

    class Section(val id: String, val kanji: String, val title: String, val opts: List<Opt>)

    private fun ch(vararg v: String): List<Pair<String, String>> = v.map { val p = it.split('|'); p[0] to p[1] }

    val SCENES = Scenery.PERIODS.mapIndexed { i, p -> "$i" to "${p.kanji} ${p.romaji}" }

    val SECTIONS: List<Section> = listOf(
        Section("home", "家", "Startbildschirm", listOf(
            Choice("clock_pos", "Uhr", ch("center|oben mittig", "left|oben links", "right|oben rechts"), "center"),
            Toggle("show_jp_date", "Japanisches Datum", true),
            Toggle("show_de_date", "Deutsches Datum", true),
            Toggle("mid_sekki", "Mitte: Jahreszeit", true),
            Toggle("mid_ko", "Mitte: Mikro-Jahreszeit", true),
            Toggle("mid_holiday", "Mitte: Feiertage", true),
            Toggle("mid_bday", "Mitte: Geburtstage (Datei)", false),
            Action("bday_info", "Geburtstage-Datei", { c -> Birthdays.count(c).let { if (it == 0) "noch leer" else "$it Einträge" } }),
            Num("mid_interval", "Mitte wechselt alle", 5, 60, 5, 12, "s"),
            Toggle("show_now", "Läuft gerade", true),
            Choice("grid_pos", "App-Reihe", ch("middle|mittig", "bottom|unten"), "middle"),
            Choice("bar_pos", "Untere Leiste", ch("right|rechts", "center|mittig", "left|links"), "right"),
            Choice("bar_order", "Reihenfolge der Pillen", ch("stbk|Klänge · Timer · Atem · Kamin", "kstb|Kamin · Klänge · Timer · Atem", "tbsk|Timer · Atem · Klänge · Kamin", "bstk|Atem · Klänge · Timer · Kamin"), "stbk"),
            Toggle("pill_sounds", "Pille Klänge", true),
            Toggle("pill_kamin", "Pille Kamin", true),
            Toggle("pill_timer", "Pille Timer", true),
            Toggle("pill_breath", "Pille Atempause", true),
            Toggle("show_ma", "間 · Raum für Ruhe", true),
            Toggle("show_word", "Wort des Tages", true),
            Choice("text_size", "Textgröße", ch("90|klein", "100|normal", "115|groß", "130|sehr groß"), "100"),
            Choice("dim", "Abenddimmung", ch("off|aus", "light|leicht", "mid|mittel", "strong|stark"), "mid"),
            Num("dim_from", "Dimmen ab", 17 * 2, 23 * 2, 1, 21 * 2, "half"),
            Num("dim_to", "Dimmen bis", 4 * 2, 9 * 2, 1, 6 * 2, "half"),
            Action("reset_home", "Bereich zurücksetzen")
        )),
        Section("apps", "並", "Apps", listOf(
            Num("columns", "Apps pro Reihe", 3, 7, 1, 5, ""),
            Choice("icon_size", "Symbolgröße", ch("80|klein", "100|mittel", "120|groß"), "100"),
            Choice("icon_bg", "Fläche hinter dem Symbol", ch("round|abgerundet", "circle|Kreis", "square|Quadrat", "none|keine (Schimmer)"), "round"),
            Toggle("icon_names", "Namen anzeigen", true),
            Toggle("media_auto", "Medienserver-Apps automatisch zeigen", true),
            Action("reset_apps", "Bereich zurücksetzen")
            // the app list itself is appended at runtime (show/hide, move)
        )),
        Section("bg", "景", "Hintergrund", listOf(
            Choice("bg_mode", "Hintergrund", ch("auto|Jahreszeit automatisch", "scene|feste Szene", "gradient|Farbverlauf", "image|eigenes Bild"), "auto"),
            Choice("bg_scene", "Feste Szene", SCENES, "7"),
            Choice("bg_gradient", "Farbverlauf", ch("dusk|Abendrot", "night|Nachtblau", "mist|Morgennebel", "matcha|Matcha", "sakura|Sakura"), "dusk"),
            Choice("bg_image", "Eigenes Bild", emptyList(), ""), // filled from the folder at runtime
            Choice("accent", "Akzentfarbe", ch("auto|nach Jahreszeit", "#E8B9A0|Pfirsich", "#F2A7BB|Sakura", "#9CCB9A|Matcha", "#8FD0C4|Seeblau", "#E8923A|Ahorn", "#B8B0D8|Glyzinie", "#BFD6EC|Eisblau"), "auto"),
            Toggle("weather_show", "Wetter anzeigen", true),
            Choice("weather_pos", "Wetter-Ecke", ch("right|oben rechts", "left|oben links"), "right"),
            Toggle("show_moon", "Mondphase beim Wetter", true),
            Toggle("show_sun", "Sonnenauf-/-untergang", true),
            Choice("unit", "Temperatur", ch("c|°C", "f|°F"), "c"),
            Action("place", "Ort für das Wetter", { Weather.place(it) }),
            Action("reset_bg", "Bereich zurücksetzen")
        )),
        Section("rest", "憩", "Ruhemodus", listOf(
            Choice("rest_style", "Ruhemodus zeigt", ch("calm|Ruhebild (Uhr, Wetter)", "fire|Kamin"), "calm"),
            Choice("rest_wait", "Startet nach", ch("5|5 Min", "10|10 Min", "15|15 Min", "30|30 Min", "60|1 Std"), "15"),
            Choice("rest_clock", "Uhr", ch("stack|gestapelt", "line|einzeilig"), "stack"),
            Choice("rest_size", "Uhr-Größe", ch("80|kleiner", "100|normal", "115|größer"), "100"),
            Toggle("rest_date", "Datum", true),
            Toggle("rest_tate", "Datum senkrecht (jp.)", true),
            Toggle("rest_ko", "Mikro-Jahreszeit (Kō)", true),
            Toggle("rest_weather", "Wetter", true),
            Toggle("rest_moon", "Mondphase", true),
            Toggle("rest_sun", "Sonnenbogen", true),
            Toggle("rest_now", "Läuft gerade", true),
            Toggle("rest_haiku", "Haiku des Tages", true),
            Choice("rest_order", "Reihenfolge", ch("std|Datum · Kō · Wetter · Himmel", "wx|Wetter · Datum · Kō · Himmel", "sky|Himmel · Kō · Datum · Wetter", "haiku|Haiku · Datum · Wetter · Himmel"), "std"),
            Choice("rest_drift", "Leicht verschieben alle", ch("1|1 Min", "3|3 Min", "5|5 Min", "10|10 Min"), "3"),
            Choice("rest_swap", "Seite wechseln alle", ch("0|nie", "6|6 Min", "12|12 Min", "30|30 Min"), "12"),
            Choice("rest_night", "Nachtdimmung", ch("off|aus", "light|leicht", "mid|mittel", "strong|stark"), "mid"),
            Choice("rest_shade", "Abdunklung tagsüber", ch("light|leicht", "mid|mittel", "strong|stark"), "light"),
            Action("rest_preview", "Vorschau"),
            Action("reset_rest", "Bereich zurücksetzen")
        )),
        Section("greet", "迎", "Begrüßung", listOf(
            Toggle("greet_wake", "Nach dem Ruhemodus", true),
            Toggle("greet_boot", "Nach dem Einschalten", true),
            Choice("greet_len", "Dauer", ch("60|kurz", "100|normal", "160|lang"), "100"),
            Choice("greet_lang", "Sprache", ch("both|japanisch + deutsch", "jp|nur japanisch", "de|nur deutsch"), "both"),
            Action("greet_preview_wake", "Vorschau: nach Ruhemodus"),
            Action("greet_preview_boot", "Vorschau: Start-Animation"),
            Action("reset_greet", "Bereich zurücksetzen")
        )),
        Section("timer", "時", "Timer", listOf(
            Num("timer1", "Dauer 1", 1, 120, 1, 5, "min"),
            Num("timer2", "Dauer 2", 1, 120, 1, 10, "min"),
            Num("timer3", "Dauer 3", 1, 120, 1, 15, "min"),
            Toggle("gong", "Gong am Ende", true),
            Num("gong_vol", "Gong-Lautstärke", 10, 100, 10, 70, "%"),
            Toggle("timer_stops_sound", "Timer beendet Klänge", true),
            Action("gong_test", "Gong anhören"),
            Action("reset_timer", "Bereich zurücksetzen")
        )),
        Section("breath", "息", "Atempause", listOf(
            Choice("breath_pattern", "Muster", ch("44|4 ein · 4 aus", "478|4 ein · 7 halten · 8 aus", "box|Box 4 · 4 · 4 · 4", "free|frei"), "44"),
            Num("breath_in", "Einatmen (frei)", 2, 10, 1, 4, "s"),
            Num("breath_hold", "Halten (frei)", 0, 10, 1, 0, "s"),
            Num("breath_out", "Ausatmen (frei)", 2, 12, 1, 4, "s"),
            Num("breath_hold2", "Leer halten (frei)", 0, 10, 1, 0, "s"),
            Num("breath_minutes", "Gesamtdauer", 1, 10, 1, 1, "min"),
            Choice("breath_color", "Farbe", ch("accent|Akzentfarbe", "#E8B9A0|Pfirsich", "#F2A7BB|Sakura", "#9CCB9A|Matcha", "#8FD0C4|Seeblau", "#B8B0D8|Glyzinie"), "accent"),
            Toggle("breath_tone", "Leiser Ton beim Wechsel", false),
            Action("breath_preview", "Atempause starten"),
            Action("reset_breath", "Bereich zurücksetzen")
        )),
        Section("sound", "音", "Klänge", listOf(
            Toggle("snd_rain", "Regen anbieten", true),
            Toggle("snd_fire", "Kamin anbieten", true),
            Toggle("snd_brook", "Bach anbieten", true),
            Toggle("snd_wind", "Wind anbieten", true),
            Toggle("snd_snow", "Schnee anbieten", true),
            Choice("snd_default", "Standard-Klang", ch("rain|Regen", "fire|Kamin", "brook|Bach", "wind|Wind", "snow|Schnee"), "rain"),
            Num("snd_vol", "Lautstärke", 10, 100, 10, 80, "%"),
            Toggle("snd_ask", "Laufzeit beim Start wählen", true),
            Choice("snd_dur", "Standard-Laufzeit", ch("0|endlos", "15|15 Min", "30|30 Min", "60|60 Min", "custom|eigene"), "0"),
            Num("snd_custom", "Eigene Laufzeit", 5, 240, 5, 45, "min"),
            Action("reset_sound", "Bereich zurücksetzen")
        )),
        Section("fx", "彩", "Effekte", listOf(
            Toggle("fx_rain", "Regen: Tropfen an der Scheibe", true),
            Toggle("fx_fire", "Kamin: Flackern und Funken", true),
            Toggle("fx_brook", "Bach: Lichtreflexe auf dem See", true),
            Toggle("fx_wind", "Wind: ziehende Nebelschleier", true),
            Toggle("fx_snow", "Schnee: fallende Flocken", true),
            Toggle("fx_frost", "Schnee: Frost am Rand", true),
            Toggle("fx_weather", "Echtes Wetter zeigen (ohne Klang)", true),
            Choice("fx_amount", "Stärke", ch("low|wenig", "mid|mittel", "high|viel"), "mid"),
            Toggle("fx_home", "Auf dem Startbildschirm", true),
            Toggle("fx_rest", "Im Ruhemodus", true),
            Toggle("fx_eco", "Öko-Modus (weniger Bilder/s)", false),
            Action("reset_fx", "Bereich zurücksetzen")
        )),
        Section("kamin", "炉", "Kamin", listOf(
            Action("kamin_start", "Kamin anzünden"),
            Toggle("kamin_sound", "Knistern dazu", true),
            Toggle("kamin_clock", "Kleine Uhr über dem Sims", true),
            Choice("kamin_off", "Brennt herunter nach", ch("0|nie", "30|30 Min", "60|1 Std", "120|2 Std"), "0"),
            Choice("kamin_glow", "Feuerschein im Raum", ch("light|sanft", "mid|mittel", "strong|kräftig"), "mid"),
            Toggle("kamin_night", "Nachts dunkler (Abenddimmung)", true),
            Action("reset_kamin", "Bereich zurücksetzen")
        )),
        Section("bed", "眠", "Schlafenszeit", listOf(
            Toggle("bed_on", "Hinweis zur Schlafenszeit", false),
            Num("bed_time", "Uhrzeit", 19 * 2, 23 * 2 + 1, 1, 22 * 2 + 1, "half"),
            Choice("bed_text", "Text", ch("rest|Zeit, zur Ruhe zu kommen", "night|Gute Nacht – schlaf gut", "tea|Noch ein Tee, dann ab ins Bett", "tomorrow|Morgen ist auch noch ein Tag"), "rest"),
            Choice("bed_fade", "Dazu", ch("none|nur der Hinweis", "sound|Klang ausblenden (10 Min)", "kamin|Kamin herunterbrennen", "both|Klang und Kamin"), "both"),
            Action("bed_preview", "Vorschau"),
            Action("reset_bed", "Bereich zurücksetzen")
        )),
        Section("profile", "型", "Profile & Sichern", listOf(
            Choice("profile_pick", "Profil", ch("cozy|Cozy", "minimal|Minimal", "night|Nacht", "own1|Eigenes 1", "own2|Eigenes 2", "own3|Eigenes 3"), "cozy"),
            Action("profile_apply", "Gewähltes Profil anwenden"),
            Action("profile_save", "Aktuelles als gewähltes Eigenes speichern"),
            Action("backup", "Einstellungen sichern (Datei)"),
            Action("restore", "Aus Datei wiederherstellen"),
            Action("reset_all", "Alles zurücksetzen")
        ))
    )

    private val all: Map<String, Opt> by lazy { SECTIONS.flatMap { it.opts }.associateBy { it.key } }

    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences(PREFS, 0)

    fun s(ctx: Context, key: String): String {
        val o = all[key] as? Choice
        return prefs(ctx).getString(key, o?.def ?: "") ?: (o?.def ?: "")
    }
    fun b(ctx: Context, key: String): Boolean = prefs(ctx).getBoolean(key, (all[key] as? Toggle)?.def ?: false)
    fun i(ctx: Context, key: String): Int = prefs(ctx).getInt(key, (all[key] as? Num)?.def ?: 0)
    fun pct(ctx: Context, key: String): Float = (s(ctx, key).toIntOrNull() ?: 100) / 100f

    fun put(ctx: Context, key: String, v: Any) {
        val e = prefs(ctx).edit()
        when (v) { is String -> e.putString(key, v); is Boolean -> e.putBoolean(key, v); is Int -> e.putInt(key, v) }
        e.apply()
    }

    fun resetSection(ctx: Context, id: String) {
        val e = prefs(ctx).edit()
        SECTIONS.first { it.id == id }.opts.forEach { e.remove(it.key) }
        if (id == "apps") { e.remove("apps_order"); e.remove("apps_shown") }
        e.apply()
    }

    fun resetAll(ctx: Context) {
        val keep = prefs(ctx).all.filterKeys { it.startsWith("profile_own") }
        val e = prefs(ctx).edit().clear()
        keep.forEach { (k, v) -> if (v is String) e.putString(k, v) }
        e.apply()
    }

    /** Everything except stored profiles, as JSON. */
    fun export(ctx: Context): JSONObject {
        val j = JSONObject()
        prefs(ctx).all.forEach { (k, v) -> if (!k.startsWith("profile_own")) j.put(k, if (v is Set<*>) v.joinToString("\n") else v) }
        return j
    }

    fun import(ctx: Context, j: JSONObject, keepProfiles: Boolean = true) {
        val keep = if (keepProfiles) prefs(ctx).all.filterKeys { it.startsWith("profile_own") } else emptyMap()
        val e = prefs(ctx).edit().clear()
        keep.forEach { (k, v) -> if (v is String) e.putString(k, v) }
        j.keys().forEach { k ->
            when (val v = j.get(k)) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is String -> if (k == "apps_shown") e.putStringSet(k, v.split("\n").filter { it.isNotEmpty() }.toSet()) else e.putString(k, v)
                is Long -> e.putInt(k, v.toInt())
            }
        }
        e.apply()
    }

    /** Built-in profiles are small sets of differences from the defaults. */
    fun applyProfile(ctx: Context, id: String): Boolean {
        if (id.startsWith("own")) {
            val raw = prefs(ctx).getString("profile_$id", null) ?: return false
            import(ctx, JSONObject(raw)); put(ctx, "profile_pick", id); return true
        }
        val apps = prefs(ctx).getString("apps_order", null)
        val shown = prefs(ctx).getStringSet("apps_shown", null)
        val place = Weather.place(ctx)
        resetAll(ctx)
        val e = prefs(ctx).edit()
        if (apps != null) e.putString("apps_order", apps)
        if (shown != null) e.putStringSet("apps_shown", shown)
        when (id) {
            "minimal" -> {
                e.putBoolean("show_jp_date", false); e.putBoolean("mid_ko", false); e.putBoolean("mid_sekki", false)
                e.putBoolean("mid_holiday", false); e.putBoolean("show_ma", false); e.putBoolean("show_word", false)
                e.putBoolean("show_moon", false); e.putBoolean("show_sun", false); e.putString("icon_bg", "none")
                e.putString("grid_pos", "bottom"); e.putBoolean("rest_tate", false); e.putBoolean("rest_ko", false)
                e.putBoolean("rest_moon", false); e.putBoolean("rest_sun", false); e.putString("rest_clock", "line")
            }
            "night" -> {
                e.putString("dim", "strong"); e.putInt("dim_from", 19 * 2); e.putString("rest_night", "strong")
                e.putString("rest_shade", "strong"); e.putString("bg_mode", "gradient"); e.putString("bg_gradient", "night")
                e.putString("greet_len", "60"); e.putString("accent", "#B8B0D8")
            }
        }
        e.putString("profile_pick", id)
        e.apply()
        android.util.Log.d("Cozy", "profile $id applied, place $place")
        return true
    }

    fun saveProfile(ctx: Context, id: String) {
        if (!id.startsWith("own")) return
        put(ctx, "profile_$id", export(ctx).toString())
    }

    // ---------- files (app folder on the stick, no storage permission needed) ----------

    fun dir(ctx: Context, sub: String): File = File(ctx.getExternalFilesDir(null), sub).apply { mkdirs() }
    fun backupFile(ctx: Context) = File(dir(ctx, ""), "cozy-einstellungen.json")
    fun images(ctx: Context): List<File> = dir(ctx, "hintergrund").listFiles { f ->
        f.isFile && f.name.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") }
    }?.sortedBy { it.name.lowercase() } ?: emptyList()

    fun label(ctx: Context, o: Opt): String = when (o) {
        is Toggle -> if (b(ctx, o.key)) "an" else "aus"
        is Num -> {
            val v = i(ctx, o.key)
            when (o.unit) {
                "half" -> "%d:%02d Uhr".format(v / 2, (v % 2) * 30)
                "min" -> "$v Min"
                "" -> "$v"
                else -> "$v ${o.unit}"
            }
        }
        is Choice -> {
            val v = s(ctx, o.key)
            if (o.key == "bg_image") (if (v.isEmpty()) "kein Bild im Ordner" else v)
            else o.values.firstOrNull { it.first == v }?.second ?: v
        }
        is Action -> o.value(ctx)
    }

    /** Values of a choice, including runtime ones (images in the folder). */
    fun values(ctx: Context, o: Choice): List<Pair<String, String>> =
        if (o.key == "bg_image") images(ctx).map { it.name to it.name } else o.values
}
