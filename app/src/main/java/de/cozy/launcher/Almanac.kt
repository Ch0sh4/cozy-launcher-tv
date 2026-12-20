package de.cozy.launcher

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Offline almanac: the 72 kō, the moon phase and sunrise/sunset. */
object Almanac {

    class Ko(val month: Int, val day: Int, val kanji: String, val german: String)

    /** The 72 micro-seasons (略本暦), start dates fixed (±1 day). */
    val KO = listOf(
        Ko(2, 4, "東風解凍", "Der Ostwind löst das Eis"),
        Ko(2, 9, "黄鶯睍睆", "Die Nachtigallen singen"),
        Ko(2, 14, "魚上氷", "Fische steigen durchs Eis"),
        Ko(2, 19, "土脉潤起", "Regen befeuchtet die Erde"),
        Ko(2, 24, "霞始靆", "Erster Frühlingsdunst"),
        Ko(3, 1, "草木萌動", "Gras und Bäume treiben aus"),
        Ko(3, 6, "蟄虫啓戸", "Insekten verlassen ihr Winterquartier"),
        Ko(3, 11, "桃始笑", "Die ersten Pfirsichblüten"),
        Ko(3, 16, "菜虫化蝶", "Raupen werden Schmetterlinge"),
        Ko(3, 21, "雀始巣", "Spatzen bauen Nester"),
        Ko(3, 26, "桜始開", "Die ersten Kirschblüten"),
        Ko(3, 31, "雷乃発声", "Ferner Donner"),
        Ko(4, 5, "玄鳥至", "Die Schwalben kehren zurück"),
        Ko(4, 10, "鴻雁北", "Wildgänse ziehen nach Norden"),
        Ko(4, 15, "虹始見", "Die ersten Regenbögen"),
        Ko(4, 20, "葭始生", "Das erste Schilf sprießt"),
        Ko(4, 25, "霜止出苗", "Kein Frost mehr, der Reis keimt"),
        Ko(4, 30, "牡丹華", "Die Pfingstrosen blühen"),
        Ko(5, 5, "蛙始鳴", "Die Frösche beginnen zu singen"),
        Ko(5, 10, "蚯蚓出", "Regenwürmer kommen hervor"),
        Ko(5, 15, "竹笋生", "Bambussprossen wachsen"),
        Ko(5, 21, "蚕起食桑", "Seidenraupen fressen Maulbeerblätter"),
        Ko(5, 26, "紅花栄", "Die Färberdisteln blühen"),
        Ko(5, 31, "麦秋至", "Der Weizen reift"),
        Ko(6, 5, "蟷螂生", "Gottesanbeterinnen schlüpfen"),
        Ko(6, 10, "腐草為螢", "Glühwürmchen steigen aus dem Gras"),
        Ko(6, 16, "梅子黄", "Die Pflaumen werden gelb"),
        Ko(6, 21, "乃東枯", "Die Braunelle welkt"),
        Ko(6, 26, "菖蒲華", "Die Iris blüht"),
        Ko(7, 1, "半夏生", "Der Krähenfuß sprießt"),
        Ko(7, 7, "温風至", "Warme Winde wehen"),
        Ko(7, 12, "蓮始開", "Die ersten Lotusblüten"),
        Ko(7, 17, "鷹乃学習", "Junge Falken lernen fliegen"),
        Ko(7, 23, "桐始結花", "Die Paulownien tragen Samen"),
        Ko(7, 28, "土潤溽暑", "Feuchte Erde, schwüle Luft"),
        Ko(8, 2, "大雨時行", "Große Regenfälle"),
        Ko(8, 7, "涼風至", "Kühle Winde wehen"),
        Ko(8, 13, "寒蝉鳴", "Die Abendzikaden singen"),
        Ko(8, 18, "蒙霧升降", "Dichter Nebel liegt"),
        Ko(8, 23, "綿柎開", "Die Baumwollkapseln öffnen sich"),
        Ko(8, 28, "天地始粛", "Die Hitze lässt nach"),
        Ko(9, 2, "禾乃登", "Der Reis reift"),
        Ko(9, 7, "草露白", "Weißer Tau auf dem Gras"),
        Ko(9, 12, "鶺鴒鳴", "Die Bachstelzen singen"),
        Ko(9, 17, "玄鳥去", "Die Schwalben ziehen fort"),
        Ko(9, 23, "雷乃収声", "Der Donner verstummt"),
        Ko(9, 28, "蟄虫坏戸", "Insekten verschließen ihr Quartier"),
        Ko(10, 3, "水始涸", "Die Felder werden trocken"),
        Ko(10, 8, "鴻雁来", "Die Wildgänse kehren zurück"),
        Ko(10, 13, "菊花開", "Die Chrysanthemen blühen"),
        Ko(10, 18, "蟋蟀在戸", "Grillen zirpen an der Tür"),
        Ko(10, 23, "霜始降", "Der erste Frost"),
        Ko(10, 28, "霎時施", "Ab und zu leichter Regen"),
        Ko(11, 2, "楓蔦黄", "Ahorn und Efeu färben sich"),
        Ko(11, 7, "山茶始開", "Die Kamelien blühen"),
        Ko(11, 12, "地始凍", "Die Erde beginnt zu frieren"),
        Ko(11, 17, "金盞香", "Die Narzissen duften"),
        Ko(11, 22, "虹蔵不見", "Die Regenbögen verbergen sich"),
        Ko(11, 27, "朔風払葉", "Der Nordwind fegt die Blätter"),
        Ko(12, 2, "橘始黄", "Die Mandarinen werden gelb"),
        Ko(12, 7, "閉塞成冬", "Kalter Himmel, der Winter kommt"),
        Ko(12, 12, "熊蟄穴", "Bären ziehen sich in ihre Höhlen"),
        Ko(12, 16, "鱖魚群", "Die Lachse ziehen in Schwärmen"),
        Ko(12, 21, "乃東生", "Die Braunelle sprießt"),
        Ko(12, 26, "麋角解", "Die Hirsche werfen ihr Geweih ab"),
        Ko(12, 31, "雪下出麦", "Unter dem Schnee keimt der Weizen"),
        Ko(1, 5, "芹乃栄", "Der Wasserfenchel gedeiht"),
        Ko(1, 10, "水泉動", "Die Quellen regen sich"),
        Ko(1, 15, "雉始雊", "Die Fasane beginnen zu rufen"),
        Ko(1, 20, "款冬華", "Die Pestwurz knospt"),
        Ko(1, 25, "水沢腹堅", "Eis bedeckt die Bäche"),
        Ko(1, 30, "鶏始乳", "Die Hühner beginnen zu brüten")
    )

    /** Index (0..71) of the kō for this date. */
    fun koIndex(now: Calendar): Int {
        val md = (now.get(Calendar.MONTH) + 1) * 100 + now.get(Calendar.DAY_OF_MONTH)
        var best = KO.size - 1 // before Feb 4: the last kō of the year (from Jan 30)
        var bestMd = -1
        KO.forEachIndexed { i, k ->
            val kmd = k.month * 100 + k.day
            if (kmd <= md && kmd > bestMd) { best = i; bestMd = kmd }
        }
        return best
    }

    // ---------- moon ----------

    private const val SYNODIC = 29.530588853
    private const val NEW_MOON_2000 = 947182440000L // 2000-01-06 18:14 UTC

    /** Moon age in days (0 = new moon). */
    fun moonAge(ms: Long): Double {
        val d = (ms - NEW_MOON_2000) / 86_400_000.0
        return ((d % SYNODIC) + SYNODIC) % SYNODIC
    }

    /** Illuminated fraction 0..1. */
    fun illumination(age: Double) = (1 - cos(2 * Math.PI * age / SYNODIC)) / 2

    fun moonName(age: Double): Pair<String, String> = when {
        age < 1.0 || age >= 28.5 -> "新月" to "Neumond"
        age < 6.4 -> "三日月" to "Zunehmende Sichel"
        age < 8.4 -> "上弦" to "Erstes Viertel"
        age < 13.8 -> "十三夜" to "Zunehmender Mond"
        age < 15.8 -> "満月" to "Vollmond"
        age < 21.1 -> "居待月" to "Abnehmender Mond"
        age < 23.1 -> "下弦" to "Letztes Viertel"
        else -> "有明月" to "Abnehmende Sichel"
    }

    // ---------- sun (NOAA sunrise equation, zenith 90.833°) ----------

    /** Returns sunrise and sunset in minutes after local midnight, or null in polar day/night. */
    fun sunTimes(now: Calendar, lat: Double, lon: Double): Pair<Int, Int>? {
        val n = now.get(Calendar.DAY_OF_YEAR)
        val tzHours = TimeZone.getDefault().getOffset(now.timeInMillis) / 3_600_000.0
        fun calc(rising: Boolean): Double? {
            val lngHour = lon / 15
            val t = n + ((if (rising) 6 else 18) - lngHour) / 24
            val m = 0.9856 * t - 3.289
            var l = m + 1.916 * sin(Math.toRadians(m)) + 0.020 * sin(Math.toRadians(2 * m)) + 282.634
            l = (l % 360 + 360) % 360
            var ra = Math.toDegrees(atan(0.91764 * tan(Math.toRadians(l))))
            ra = (ra % 360 + 360) % 360
            ra += floor(l / 90) * 90 - floor(ra / 90) * 90
            ra /= 15
            val sinDec = 0.39782 * sin(Math.toRadians(l))
            val cosDec = cos(asin(sinDec))
            val cosH = (cos(Math.toRadians(90.833)) - sinDec * sin(Math.toRadians(lat))) / (cosDec * cos(Math.toRadians(lat)))
            if (cosH > 1 || cosH < -1) return null
            var h = if (rising) 360 - Math.toDegrees(acos(cosH)) else Math.toDegrees(acos(cosH))
            h /= 15
            val tLocal = h + ra - 0.06571 * t - 6.622
            val ut = ((tLocal - lngHour) % 24 + 24) % 24
            return ((ut + tzHours) % 24 + 24) % 24
        }
        val r = calc(true) ?: return null
        val s = calc(false) ?: return null
        return Math.round(r * 60).toInt() to Math.round(s * 60).toInt()
    }

    fun hm(min: Int) = "%d:%02d".format(min / 60, min % 60)
}

/** Small line moon showing the current phase (24-unit view box, stroke 1.6). */
class MoonIcon : Drawable() {
    var age = 14.0
        set(v) { field = v; invalidateSelf() }
    var color = 0xFFF5EFE6.toInt()
        set(v) { field = v; invalidateSelf() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f
        c.save(); c.translate(b.exactCenterX() - 12f * s, b.exactCenterY() - 12f * s); c.scale(s, s)
        val r = 8.5f
        p.color = color
        // lit part: half disc on the lit side + an elliptic terminator
        val f = Almanac.illumination(age).toFloat()
        val waxing = age < 29.530588853 / 2
        p.style = Paint.Style.FILL; p.alpha = 200
        val lit = Path()
        val oval = RectF(12f - r, 12f - r, 12f + r, 12f + r)
        lit.arcTo(oval, if (waxing) -90f else 90f, 180f)
        val k = (1 - 2 * f) * r // terminator half-width
        val term = RectF(12f - kotlin.math.abs(k), 12f - r, 12f + kotlin.math.abs(k), 12f + r)
        val sweep = if ((k > 0) == waxing) -180f else 180f
        lit.arcTo(term, if (waxing) 90f else -90f, sweep)
        lit.close()
        if (f > 0.02f) c.drawPath(lit, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.alpha = 255
        c.drawCircle(12f, 12f, r, p)
        c.restore()
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
