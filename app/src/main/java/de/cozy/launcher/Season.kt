package de.cozy.launcher

import java.util.Calendar

/** The 24 Japanese solar terms (sekki), approximate start dates. */
object Season {
    private data class Term(val month: Int, val day: Int, val kanji: String, val name: String)

    private val terms = listOf(
        Term(1, 5, "小寒", "Kleine Kälte"),
        Term(1, 20, "大寒", "Große Kälte"),
        Term(2, 4, "立春", "Frühlingsbeginn"),
        Term(2, 19, "雨水", "Regenwasser"),
        Term(3, 5, "啓蟄", "Erwachen der Insekten"),
        Term(3, 20, "春分", "Frühlings-Tagundnachtgleiche"),
        Term(4, 4, "清明", "Klares Licht"),
        Term(4, 20, "穀雨", "Getreideregen"),
        Term(5, 5, "立夏", "Sommerbeginn"),
        Term(5, 21, "小満", "Kleine Fülle"),
        Term(6, 6, "芒種", "Grannensaat"),
        Term(6, 21, "夏至", "Sommersonnenwende"),
        Term(7, 7, "小暑", "Kleine Hitze"),
        Term(7, 22, "大暑", "Große Hitze"),
        Term(8, 7, "立秋", "Herbstbeginn"),
        Term(8, 23, "処暑", "Ende der Hitze"),
        Term(9, 7, "白露", "Weißer Tau"),
        Term(9, 23, "秋分", "Herbst-Tagundnachtgleiche"),
        Term(10, 8, "寒露", "Kalter Tau"),
        Term(10, 23, "霜降", "Reiffall"),
        Term(11, 7, "立冬", "Winterbeginn"),
        Term(11, 22, "小雪", "Kleiner Schnee"),
        Term(12, 7, "大雪", "Großer Schnee"),
        Term(12, 21, "冬至", "Wintersonnenwende")
    )

    private fun mood(month: Int): String = when (month) {
        12, 1, 2 -> "Zeit, langsam zu werden"
        3, 4, 5 -> "Alles beginnt leise"
        6, 7, 8 -> "Lange Abende, leichte Gedanken"
        else -> "Die Tage werden ruhiger"
    }

    /** Returns kanji and German line for today. */
    fun today(now: Calendar = Calendar.getInstance()): Pair<String, String> {
        val year = now.get(Calendar.YEAR)
        val today = dayStart(now)
        val dated = (listOf(year - 1, year, year + 1)).flatMap { y ->
            terms.map { t -> t to Calendar.getInstance().apply { clear(); set(y, t.month - 1, t.day) }.timeInMillis }
        }.sortedBy { it.second }
        val current = dated.last { it.second <= today }
        val next = dated.first { it.second > today }
        val days = ((next.second - today) / 86_400_000L).toInt()
        val m = now.get(Calendar.MONTH) + 1
        return if (days in 1..3) {
            val inDays = if (days == 1) "morgen" else "in $days Tagen"
            next.first.kanji to "${next.first.name} $inDays · ${mood(m)}"
        } else {
            current.first.kanji to "${current.first.name} · ${mood(m)}"
        }
    }

    private fun dayStart(c: Calendar): Long = Calendar.getInstance().apply {
        clear(); set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}
