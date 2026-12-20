package de.cozy.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos
import kotlin.math.sin

/**
 * Current weather from Open-Meteo (free, no account, no key, no tracking).
 * Only the coordinates of the chosen town are sent. Default Berlin; change it by clicking
 * the weather line (town search) or via adb:
 *   am start -n de.cozy.launcher/.MainActivity --ef lat 52.52 --ef lon 13.40 --es place Berlin
 */
object Weather {
    data class Now(val temp: Int, val code: Int, val day: Boolean, val at: Long, val hi: Int, val lo: Int)

    private const val PREFS = "cozy"

    fun setPlace(ctx: Context, lat: Float, lon: Float, place: String?) {
        ctx.getSharedPreferences(PREFS, 0).edit()
            .putFloat("lat", lat).putFloat("lon", lon).putString("place", place ?: "")
            .remove("w_at").apply()
    }

    /** Temperatures are stored in °C; shown in °F if chosen in the settings. */
    fun t(ctx: Context, c: Int): Int = if (Cfg.s(ctx, "unit") == "f") Math.round(c * 9f / 5f + 32f) else c

    fun place(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("place", null) ?: "Berlin"

    /** Look up a town name with the Open-Meteo geocoder; returns (lat, lon, display name) or null. Blocking. */
    fun geocode(name: String): Triple<Float, Float, String>? = try {
        val q = java.net.URLEncoder.encode(name.trim(), "UTF-8")
        val c = (URL("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=de&format=json")
            .openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
        val body = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val r = JSONObject(body).getJSONArray("results").getJSONObject(0)
        Triple(r.getDouble("latitude").toFloat(), r.getDouble("longitude").toFloat(), r.getString("name"))
    } catch (_: Exception) { null }

    fun cached(ctx: Context): Now? {
        val p = ctx.getSharedPreferences(PREFS, 0)
        if (!p.contains("w_at")) return null
        val at = p.getLong("w_at", 0)
        if (System.currentTimeMillis() - at > 3 * 3600_000L) return null // too old, hide
        return Now(p.getInt("w_temp", 0), p.getInt("w_code", 0), p.getBoolean("w_day", true), at,
            p.getInt("w_hi", 0), p.getInt("w_lo", 0))
    }

    /** Blocking; call from a background thread. Returns null on any error. */
    fun fetch(ctx: Context): Now? {
        val p = ctx.getSharedPreferences(PREFS, 0)
        // Default: Berlin
        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=${p.getFloat("lat", 52.52f)}" +
            "&longitude=${p.getFloat("lon", 13.405f)}&current=temperature_2m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto")
        return try {
            val c = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000; setRequestProperty("User-Agent", "CozyLauncher")
            }
            val body = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            val json = JSONObject(body)
            val cur = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val now = Now(Math.round(cur.getDouble("temperature_2m")).toInt(), cur.getInt("weather_code"),
                cur.optInt("is_day", 1) == 1, System.currentTimeMillis(),
                Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0)).toInt(),
                Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0)).toInt())
            p.edit().putInt("w_temp", now.temp).putInt("w_code", now.code)
                .putInt("w_hi", now.hi).putInt("w_lo", now.lo)
                .putBoolean("w_day", now.day).putLong("w_at", now.at).apply()
            now
        } catch (_: Exception) { null }
    }

    /** WMO weather code to a short German description. */
    fun label(code: Int): String = when (code) {
        0 -> "Klar"
        1 -> "Überwiegend klar"
        2 -> "Leicht bewölkt"
        3 -> "Bedeckt"
        45, 48 -> "Nebel"
        51, 53, 55, 56, 57 -> "Nieselregen"
        61, 63, 66, 80, 81 -> "Regen"
        65, 67, 82 -> "Starker Regen"
        71, 73, 77, 85 -> "Schnee"
        75, 86 -> "Starker Schnee"
        95, 96, 99 -> "Gewitter"
        else -> "–"
    }

    enum class Kind { SUN, MOON, PARTLY, PARTLY_NIGHT, CLOUD, FOG, DRIZZLE, RAIN, SNOW, THUNDER }

    fun kind(code: Int, day: Boolean): Kind = when (code) {
        0, 1 -> if (day) Kind.SUN else Kind.MOON
        2 -> if (day) Kind.PARTLY else Kind.PARTLY_NIGHT
        51, 53, 55, 56, 57 -> Kind.DRIZZLE
        3 -> Kind.CLOUD
        45, 48 -> Kind.FOG
        71, 73, 75, 77, 85, 86 -> Kind.SNOW
        95, 96, 99 -> Kind.THUNDER
        in 51..82 -> Kind.RAIN
        else -> Kind.CLOUD
    }
}

/** Line weather icons in a 24-unit view box, stroke 1.6, same style as the media icons. */
class WeatherIcon : Drawable() {
    var kind = Weather.Kind.CLOUD
        set(v) { field = v; invalidateSelf() }
    var color = 0xFFF5EFE6.toInt()
        set(v) { field = v; invalidateSelf() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    private fun cloud(c: Canvas, dx: Float = 0f, dy: Float = 0f) {
        val path = Path().apply {
            moveTo(7f + dx, 18f + dy)
            cubicTo(4f + dx, 18f + dy, 3f + dx, 15f + dy, 5f + dx, 13.5f + dy)
            cubicTo(5f + dx, 10f + dy, 9f + dx, 9f + dy, 10.5f + dx, 11f + dy)
            cubicTo(11.5f + dx, 7.5f + dy, 17.5f + dx, 7.5f + dy, 17.5f + dx, 12f + dy)
            cubicTo(20.5f + dx, 12f + dy, 21f + dx, 18f + dy, 17.5f + dx, 18f + dy)
            close()
        }
        c.drawPath(path, p)
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f
        c.save()
        c.translate(b.exactCenterX() - 12f * s, b.exactCenterY() - 12f * s)
        c.scale(s, s)
        p.color = color; p.strokeWidth = 1.6f
        when (kind) {
            Weather.Kind.SUN -> {
                c.drawCircle(12f, 12f, 4f, p)
                for (i in 0 until 8) {
                    val a = Math.PI / 4 * i
                    c.drawLine(12f + (cos(a) * 7).toFloat(), 12f + (sin(a) * 7).toFloat(),
                        12f + (cos(a) * 9.5).toFloat(), 12f + (sin(a) * 9.5).toFloat(), p)
                }
            }
            Weather.Kind.MOON -> {
                c.drawPath(Path().apply {
                    moveTo(15f, 4.5f)
                    cubicTo(9f, 5f, 7f, 13f, 11f, 17f); cubicTo(14f, 20f, 18.5f, 19f, 20f, 16f)
                    cubicTo(14f, 17f, 10.5f, 10f, 15f, 4.5f); close()
                }, p)
            }
            Weather.Kind.PARTLY -> {
                c.drawArc(RectF(10f, 3f, 20f, 13f), 160f, 230f, false, p)
                cloud(c, -1f, 2f)
            }
            Weather.Kind.PARTLY_NIGHT -> {
                c.drawPath(Path().apply {
                    moveTo(17f, 3f); cubicTo(13f, 3.5f, 12f, 8.5f, 14.5f, 11f); cubicTo(16.5f, 13f, 19.5f, 12.5f, 21f, 10.5f)
                    cubicTo(17f, 11f, 15f, 6.5f, 17f, 3f)
                }, p)
                cloud(c, -1f, 2f)
            }
            Weather.Kind.DRIZZLE -> {
                cloud(c, 0f, -3f)
                for (x in floatArrayOf(8f, 12f, 16f)) c.drawLine(x, 18.5f, x - 0.5f, 20f, p)
            }
            Weather.Kind.CLOUD -> cloud(c, 0f, 0f)
            Weather.Kind.FOG -> {
                cloud(c, 0f, -3f)
                c.drawLine(5f, 19f, 19f, 19f, p); c.drawLine(7f, 22f, 17f, 22f, p)
            }
            Weather.Kind.RAIN -> {
                cloud(c, 0f, -3f)
                c.drawLine(8f, 18f, 7f, 21f, p); c.drawLine(12f, 18f, 11f, 21f, p); c.drawLine(16f, 18f, 15f, 21f, p)
            }
            Weather.Kind.SNOW -> {
                cloud(c, 0f, -3f)
                for (x in floatArrayOf(8f, 12f, 16f)) { c.drawPoint(x, 19f, p); c.drawPoint(x - 1f, 22f, p) }
                p.strokeWidth = 2.2f
                for (x in floatArrayOf(8f, 12f, 16f)) { c.drawPoint(x, 19.5f, p); c.drawPoint(x - 1f, 22f, p) }
            }
            Weather.Kind.THUNDER -> {
                cloud(c, 0f, -3f)
                c.drawPath(Path().apply { moveTo(12.5f, 16f); lineTo(10.5f, 19.5f); lineTo(13f, 19.5f); lineTo(11f, 23f) }, p)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Large flat weather motif in the woodblock style of the scenery, slightly transparent so it
 * reads as part of the picture. Clear sky shows only a soft halo (the scene already has its own sun/moon).
 */
class WeatherArt(context: android.content.Context) : android.view.View(context) {
    var kind = Weather.Kind.CLOUD
        set(v) { field = v; invalidate() }
    var accent = 0xFFE8B9A0.toInt()
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun a(alpha: Int, c: Int) = (alpha shl 24) or (c and 0xFFFFFF)
    private val cream = 0xF5EFE6
    private val mauve = 0xC9C0DA

    private fun cloud(c: Canvas, x: Float, y: Float, w: Float, color: Int) {
        p.style = Paint.Style.FILL; p.color = color
        val h = w * 0.34f
        // One merged outline, so the transparent cloud has no visible overlaps
        val shape = Path().apply { addRoundRect(RectF(x, y + h * 0.35f, x + w, y + h), h * 0.32f, h * 0.32f, Path.Direction.CW) }
        shape.op(Path().apply { addCircle(x + w * 0.32f, y + h * 0.42f, h * 0.42f, Path.Direction.CW) }, Path.Op.UNION)
        shape.op(Path().apply { addCircle(x + w * 0.6f, y + h * 0.25f, h * 0.55f, Path.Direction.CW) }, Path.Op.UNION)
        c.drawPath(shape, p)
    }

    override fun onDraw(c: Canvas) {
        val s = width / 200f
        c.save(); c.scale(s, s)
        p.strokeCap = Paint.Cap.ROUND
        val back = a(95, mauve)
        val front = a(170, cream)
        when (kind) {
            Weather.Kind.SUN -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = a(150, cream)
                c.drawCircle(120f, 60f, 34f, p)
                p.strokeWidth = 4f; p.color = a(120, accent)
                for (i in 0 until 12) {
                    val ang = Math.PI / 6 * i
                    c.drawLine(120f + (cos(ang) * 46).toFloat(), 60f + (sin(ang) * 46).toFloat(),
                        120f + (cos(ang) * 58).toFloat(), 60f + (sin(ang) * 58).toFloat(), p)
                }
            }
            Weather.Kind.MOON -> {
                p.style = Paint.Style.FILL; p.color = a(185, cream)
                c.drawPath(Path().apply {
                    moveTo(140f, 18f); cubicTo(95f, 22f, 85f, 88f, 130f, 104f); cubicTo(150f, 110f, 168f, 102f, 176f, 88f)
                    cubicTo(132f, 92f, 112f, 50f, 140f, 18f); close()
                }, p)
                p.color = a(140, cream)
                c.drawCircle(70f, 30f, 3f, p); c.drawCircle(90f, 70f, 2.4f, p); c.drawCircle(185f, 40f, 2.4f, p)
            }
            Weather.Kind.PARTLY, Weather.Kind.PARTLY_NIGHT -> {
                p.style = Paint.Style.FILL
                p.color = a(130, if (kind == Weather.Kind.PARTLY) accent else cream)
                c.drawCircle(130f, 45f, 30f, p)
                cloud(c, 40f, 40f, 150f, front)
            }
            Weather.Kind.CLOUD -> { cloud(c, 70f, 10f, 125f, back); cloud(c, 15f, 42f, 160f, front) }
            Weather.Kind.FOG -> {
                p.style = Paint.Style.FILL
                for ((i, y) in floatArrayOf(30f, 58f, 86f).withIndex()) {
                    p.color = a(150 - i * 30, cream); c.drawRoundRect(20f + i * 18f, y, 190f - i * 10f, y + 12f, 6f, 6f, p)
                }
            }
            Weather.Kind.DRIZZLE, Weather.Kind.RAIN -> {
                cloud(c, 70f, 0f, 120f, back); cloud(c, 20f, 25f, 160f, front)
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f; p.color = a(150, accent)
                val len = if (kind == Weather.Kind.RAIN) 20f else 9f
                for (x in floatArrayOf(55f, 85f, 115f, 145f)) c.drawLine(x, 92f, x - 6f, 92f + len, p)
                if (kind == Weather.Kind.RAIN) for (x in floatArrayOf(70f, 100f, 130f)) c.drawLine(x, 118f, x - 5f, 134f, p)
            }
            Weather.Kind.SNOW -> {
                cloud(c, 70f, 0f, 120f, back); cloud(c, 20f, 25f, 160f, front)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f; p.color = a(190, cream)
                for ((x, y) in listOf(55f to 104f, 92f to 118f, 128f to 102f, 160f to 120f, 75f to 136f, 140f to 138f)) {
                    for (k in 0 until 3) {
                        val ang = Math.PI / 3 * k
                        c.drawLine(x - (cos(ang) * 6).toFloat(), y - (sin(ang) * 6).toFloat(), x + (cos(ang) * 6).toFloat(), y + (sin(ang) * 6).toFloat(), p)
                    }
                }
            }
            Weather.Kind.THUNDER -> {
                cloud(c, 70f, 0f, 120f, a(120, 0x9A92B8)); cloud(c, 20f, 25f, 160f, a(170, 0xD9D2E6))
                p.style = Paint.Style.FILL; p.color = a(210, accent)
                c.drawPath(Path().apply { moveTo(105f, 88f); lineTo(88f, 118f); lineTo(102f, 118f); lineTo(92f, 145f); lineTo(122f, 108f); lineTo(108f, 108f); lineTo(118f, 88f); close() }, p)
            }
        }
        c.restore()
    }
}
