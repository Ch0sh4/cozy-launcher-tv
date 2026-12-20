package de.cozy.launcher

import android.content.Context
import java.io.File
import java.util.Calendar

/**
 * Haiku of the day: classical poems (Bashō, Buson, Issa, Shiki, Ransetsu, all centuries in the
 * public domain), picked by season. The German lines are our own free translations.
 */
object Haiku {
    class H(val jp: String, val de: String, val poet: String)

    private val SPRING = listOf(
        H("古池や 蛙飛び込む 水の音", "Der alte Teich – ein Frosch springt hinein, das Geräusch des Wassers", "Bashō"),
        H("春の海 終日のたり のたりかな", "Das Frühlingsmeer – den ganzen Tag hebt und senkt es sich, hebt und senkt sich", "Buson"),
        H("菜の花や 月は東に 日は西に", "Rapsblüten – der Mond im Osten, die Sonne im Westen", "Buson"),
        H("花の雲 鐘は上野か 浅草か", "Wolken aus Blüten – läutet die Glocke in Ueno oder in Asakusa?", "Bashō"),
        H("雪とけて 村いっぱいの 子どもかな", "Der Schnee ist geschmolzen – das ganze Dorf voller Kinder", "Issa"),
        H("梅一輪 一輪ほどの 暖かさ", "Eine Pflaumenblüte – um eine Blüte wärmer", "Ransetsu"),
        H("雀の子 そこのけそこのけ お馬が通る", "Spatzenkind, geh zur Seite, geh zur Seite – das Pferd kommt", "Issa")
    )
    private val SUMMER = listOf(
        H("閑さや 岩にしみ入る 蝉の声", "Stille – in die Felsen sickert der Gesang der Zikaden", "Bashō"),
        H("夏草や 兵どもが 夢の跡", "Sommergras – was von den Träumen der Krieger blieb", "Bashō"),
        H("五月雨を あつめて早し 最上川", "Den Frühsommerregen sammelnd, eilt er dahin – der Mogami-Fluss", "Bashō"),
        H("五月雨や 大河を前に 家二軒", "Frühsommerregen – vor dem großen Fluss zwei Häuser", "Buson"),
        H("涼風の 曲りくねって 来たりけり", "Die kühle Brise – in Windungen und Kurven kam sie zu mir", "Issa"),
        H("夕立や 草葉をつかむ むら雀", "Sommergewitter – die Spatzen klammern sich an Grashalme", "Buson")
    )
    private val AUTUMN = listOf(
        H("荒海や 佐渡に横たふ 天の河", "Raue See – über Sado hingestreckt die Milchstraße", "Bashō"),
        H("柿くへば 鐘が鳴るなり 法隆寺", "Ich esse eine Kaki – da läutet die Glocke von Hōryū-ji", "Shiki"),
        H("名月や 池をめぐりて 夜もすがら", "Der Vollmond – ich wandere um den Teich, die ganze Nacht", "Bashō"),
        H("秋深き 隣は何を する人ぞ", "Tiefer Herbst – was mag wohl mein Nachbar tun?", "Bashō"),
        H("この道や 行く人なしに 秋の暮", "Dieser Weg – niemand geht ihn mehr, Herbstabend", "Bashō"),
        H("赤とんぼ 筑波に雲も なかりけり", "Rote Libellen – über dem Tsukuba nicht eine Wolke", "Shiki"),
        H("うつくしや 障子の穴の 天の川", "Wie schön – durch das Loch im Papierfenster die Milchstraße", "Issa")
    )
    private val WINTER = listOf(
        H("旅に病んで 夢は枯野を かけ廻る", "Krank auf der Reise – meine Träume streifen über verdorrte Felder", "Bashō"),
        H("是がまあ つひの栖か 雪五尺", "Das also ist mein letztes Zuhause – fünf Fuß Schnee", "Issa"),
        H("いくたびも 雪の深さを 尋ねけり", "Wieder und wieder frage ich, wie tief der Schnee liegt", "Shiki"),
        H("斧入れて 香におどろくや 冬木立", "Die Axt schlägt ein – und überrascht mich der Duft: Winterbäume", "Buson"),
        H("初しぐれ 猿も小蓑を ほしげなり", "Erster Winterregen – auch der Affe wünscht sich wohl einen kleinen Strohmantel", "Bashō")
    )

    fun of(now: Calendar): H {
        val list = when (now.get(Calendar.MONTH)) {
            2, 3, 4 -> SPRING
            5, 6, 7 -> SUMMER
            8, 9, 10 -> AUTUMN
            else -> WINTER
        }
        return list[(now.get(Calendar.YEAR) * 400 + now.get(Calendar.DAY_OF_YEAR)) % list.size]
    }
}

/**
 * Birthdays from a small text file on the stick (geburtstage.txt in the app folder), one per line:
 * "24.12. Oma Erna" or "03.07.1990 Anna". Lines starting with # are ignored.
 */
object Birthdays {
    fun file(ctx: Context) = File(Cfg.dir(ctx, ""), "geburtstage.txt")

    private class B(val day: Int, val month: Int, val year: Int?, val name: String)

    private fun read(ctx: Context): List<B> = try {
        val re = Regex("""^\s*(\d{1,2})\.(\d{1,2})\.?(\d{4})?\s+(.+?)\s*$""")
        file(ctx).takeIf { it.exists() }?.readLines()?.mapNotNull { l ->
            if (l.trimStart().startsWith("#")) return@mapNotNull null
            re.find(l)?.destructured?.let { (d, m, y, n) -> B(d.toInt(), m.toInt(), y.toIntOrNull(), n) }
        } ?: emptyList()
    } catch (_: Exception) { emptyList() }

    fun count(ctx: Context) = read(ctx).size

    /** "Heute: Anna (36)" / "Morgen: Oma Erna", or null. */
    fun line(ctx: Context, now: Calendar): String? {
        val all = read(ctx)
        if (all.isEmpty()) return null
        fun on(c: Calendar) = all.filter { it.day == c.get(Calendar.DAY_OF_MONTH) && it.month == c.get(Calendar.MONTH) + 1 }
        fun names(list: List<B>, c: Calendar) = list.joinToString(", ") { b ->
            b.name + (b.year?.let { " (${c.get(Calendar.YEAR) - it})" } ?: "")
        }
        on(now).takeIf { it.isNotEmpty() }?.let { return "Heute: ${names(it, now)}" }
        val t = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        on(t).takeIf { it.isNotEmpty() }?.let { return "Morgen: ${names(it, t)}" }
        return null
    }
}

/** A gentle reminder at bedtime; can let the fireplace burn down and the sound fade out. */
object Bedtime {
    /** Set when the bedtime came: an open fireplace burns down from then on. */
    @Volatile var fireOutAt = 0L

    val TEXTS = mapOf(
        "rest" to ("おやすみの時間" to "Zeit, zur Ruhe zu kommen"),
        "night" to ("おやすみなさい" to "Gute Nacht – schlaf gut"),
        "tea" to ("もう一杯のお茶" to "Noch ein Tee, dann ab ins Bett"),
        "tomorrow" to ("明日もある" to "Morgen ist auch noch ein Tag")
    )

    fun text(ctx: Context) = TEXTS[Cfg.s(ctx, "bed_text")] ?: TEXTS.getValue("rest")

    /** True once per evening, in the minute the bedtime is reached (or up to 30 min after it). */
    fun due(ctx: Context, now: Calendar = Calendar.getInstance()): Boolean {
        if (!Cfg.b(ctx, "bed_on")) return false
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val at = Cfg.i(ctx, "bed_time") * 30
        if (m < at || m > at + 30) return false
        val day = now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR)
        val p = ctx.getSharedPreferences("cozy", 0)
        if (p.getInt("bed_day", 0) == day) return false
        p.edit().putInt("bed_day", day).apply()
        return true
    }

    /** What happens with fireplace and sound when the bedtime comes. */
    fun act(ctx: Context) {
        val mode = Cfg.s(ctx, "bed_fade")
        val now = System.currentTimeMillis()
        if (mode == "kamin" || mode == "both") fireOutAt = now
        if ((mode == "sound" || mode == "both") && SoundService.current != null) {
            val end = now + 10 * 60_000L
            if (SoundService.endsAt == 0L || SoundService.endsAt > end) SoundService.endsAt = end
        }
    }
}
