package de.cozy.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rest mode composition: Fuji scene, a very large stacked clock on one side, a calm info column
 * (date, weather, moon, sun arc, kō, now playing) on the other. Burn-in protection: the whole
 * composition drifts a little every few minutes and swaps sides now and then. Darker at night.
 *
 * Test extras (via RestPreviewActivity): hour/minute to fake the time, music=true, side=0/1.
 */
class RestView(context: Context, private val w: Int, private val h: Int) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val scale = minOf(w / 1920f, h / 1080f)
    private val ts = Cfg.pct(context, "text_size")
    private fun on(key: String) = Cfg.b(context, key)
    private val cream = Color.parseColor("#F5EFE6")
    private val serif = font("shippori_mincho.ttf", Typeface.SERIF)
    private val light = font("zen_maru_light.ttf", Typeface.SANS_SERIF)
    private fun font(name: String, fb: Typeface) = try { Typeface.createFromAsset(context.assets, "fonts/$name") } catch (_: Exception) { fb }
    private fun px(v: Float) = (v * scale).toInt()

    var fakeHour = -1
    var fakeMinute = -1
    var fakeMusic = false
    var fixedSide = -1
        set(v) { field = v; arrange() }

    private var bgKey = ""
    private var sceneIdx = -1
    private var accent = Scenery.ACCENTS[0]
    private val scenery = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
    private val shade = View(context)
    private val fx = FxView(context, true)
    private val haikuJp = text(25f, serif, 0.92f).apply { letterSpacing = 0.06f }
    private val haikuDe = text(19f, light, 0.78f)
    private val haikuPoet = text(16f, light, 0.6f).apply { letterSpacing = 0.1f }
    private val comp = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val clockSide = FrameLayout(context)
    private val clockRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
    private val infoSide = FrameLayout(context)
    private val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private val clock = StackedClock(context)
    private val tateMonth = vertical(); private val tateDay = vertical()
    private val dateDe = text(40f, light, 0.95f)
    private val koKanji = text(30f, serif, 0.9f)
    private val koText = text(22f, light, 0.8f)
    private val wxArt = WeatherArt(context)
    private val wxTemp = text(48f, serif)
    private val wxLine = text(22f, light, 0.85f)
    private val wxRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val moonIcon = MoonIcon()
    private val moonText = text(22f, light, 0.85f)
    private val sunArc = SunArc(context)
    private val nowBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
    private val nowText = text(24f, light, 0.92f).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }

    private var side = 0
    private var ticks = 0
    private var lastWeatherTry = 0L

    init {
        clipChildren = false
        addView(scenery, LayoutParams(-1, -1))
        addView(shade, LayoutParams(-1, -1))
        addView(fx, LayoutParams(-1, -1))

        // Clock side: tategaki date (read right to left) beside the stacked digits
        val tate = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        tate.addView(tateDay); tate.addView(tateMonth, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(10f) })
        clock.single = Cfg.s(context, "rest_clock") == "line"
        // soft dark glow behind each half, so text stays readable over the snow cap and bright skies
        clockSide.addView(Glow(context), LayoutParams(-1, -1))
        clockSide.addView(clockRow, LayoutParams(-2, -2, Gravity.CENTER))
        infoSide.addView(Glow(context), LayoutParams(-1, -1))
        clockRow.addView(clock, LinearLayout.LayoutParams(-2, -2))
        if (on("rest_tate")) clockRow.addView(tate, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(34f); gravity = Gravity.CENTER_VERTICAL })

        // Info column: groups in the chosen order, each only if switched on
        val koGroup = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        koGroup.addView(koKanji)
        koGroup.addView(koText, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
        wxRow.addView(wxArt, LinearLayout.LayoutParams(px(150f), px(112f)))
        val wxCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        wxCol.addView(wxTemp); wxCol.addView(wxLine, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
        wxRow.addView(wxCol, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(16f) })
        val moonRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        moonRow.addView(ImageView(context).apply { setImageDrawable(moonIcon) }, LinearLayout.LayoutParams(px(34f), px(34f)))
        moonRow.addView(moonText, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(14f) })
        val sky = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        if (on("rest_moon")) sky.addView(moonRow)
        if (on("rest_sun")) sky.addView(sunArc, LinearLayout.LayoutParams(px(380f), px(150f)).apply { topMargin = px(if (on("rest_moon")) 22f else 0f) })
        val haikuGroup = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        haikuGroup.addView(haikuJp)
        haikuGroup.addView(haikuDe, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(8f) })
        haikuGroup.addView(haikuPoet, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
        haikuDe.maxWidth = px(460f); haikuDe.setLineSpacing(px(3f).toFloat(), 1f)
        val groups = mapOf(
            "haiku" to haikuGroup.takeIf { on("rest_haiku") },
            "date" to dateDe.takeIf { on("rest_date") },
            "ko" to koGroup.takeIf { on("rest_ko") },
            "wx" to wxRow.takeIf { on("rest_weather") },
            "sky" to sky.takeIf { sky.childCount > 0 }
        )
        val order = when (Cfg.s(context, "rest_order")) {
            "wx" -> listOf("wx", "date", "ko", "sky", "haiku")
            "sky" -> listOf("sky", "ko", "date", "wx", "haiku")
            "haiku" -> listOf("haiku", "date", "wx", "sky", "ko")
            else -> listOf("date", "ko", "wx", "sky", "haiku")
        }.mapNotNull { groups[it] }
        order.forEachIndexed { i, v ->
            info.addView(v, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(if (i == 0) 0f else 26f) })
            if (i == 0 && order.size > 1) info.addView(rule(), LinearLayout.LayoutParams(px(300f), px(1.5f).coerceAtLeast(1)).apply { topMargin = px(26f) })
        }
        nowBox.addView(text(17f, light, 0.7f).apply { text = "LÄUFT GERADE"; letterSpacing = 0.2f; setSingleLine(true) })
        nowBox.addView(nowText, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
        nowText.maxWidth = px(460f)
        if (on("rest_now")) info.addView(nowBox, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(26f) })
        infoSide.addView(info, LayoutParams(-2, -2, Gravity.CENTER))

        val safeX = (w * 0.05f).toInt(); val safeY = (h * 0.05f).toInt()
        comp.setPadding(safeX, safeY, safeX, safeY)
        addView(comp, LayoutParams(-1, -1))
        // the clock fills about half the picture height
        val size = Cfg.pct(context, "rest_size")
        if (clock.single) { clock.digitHeight = minOf(h * 0.2f * size, w * 0.085f * size); clock.gap = 0f }
        else { clock.digitHeight = h * 0.215f * size; clock.gap = h * 0.06f }
        if (order.isEmpty() && !on("rest_now")) infoSide.visibility = View.GONE
        side = if (Random.nextBoolean()) 0 else 1
        arrange()
    }

    private fun text(sizePx: Float, tf: Typeface, alpha: Float = 1f) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx * scale * ts); typeface = tf; setTextColor(cream); this.alpha = alpha
        includeFontPadding = false
        paintFlags = paintFlags or Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
        setShadowLayer(14f * scale, 0f, 2f * scale, Color.argb(210, 18, 20, 36))
    }

    private fun vertical() = text(34f, serif, 0.85f).apply { gravity = Gravity.CENTER_HORIZONTAL; setLineSpacing(0f, 1.12f) }

    private fun rule() = View(context).apply { setBackgroundColor(Color.argb(70, 245, 239, 230)) }

    private fun arrange() {
        val s = if (fixedSide >= 0) fixedSide else side
        comp.removeAllViews()
        val a = LinearLayout.LayoutParams(0, -1, if (clock.single) 1.4f else 1.15f)
        val b = LinearLayout.LayoutParams(0, -1, 1f)
        if (infoSide.visibility == View.GONE) { comp.addView(clockSide, LinearLayout.LayoutParams(0, -1, 1f)); return }
        if (s == 0) { comp.addView(clockSide, a); comp.addView(infoSide, b) }
        else { comp.addView(infoSide, b); comp.addView(clockSide, a) }
    }

    private fun now(): Calendar = Calendar.getInstance().apply {
        if (fakeHour >= 0) set(Calendar.HOUR_OF_DAY, fakeHour)
        if (fakeMinute >= 0) set(Calendar.MINUTE, fakeMinute)
    }

    private val tick = object : Runnable {
        override fun run() {
            update()
            ticks++
            val driftS = (Cfg.s(context, "rest_drift").toIntOrNull() ?: 3) * 60
            val swapS = (Cfg.s(context, "rest_swap").toIntOrNull() ?: 12) * 60
            if (ticks % driftS == 0) drift()                                      // small shift
            if (swapS > 0 && ticks % swapS == 0 && fixedSide < 0 && infoSide.visibility != View.GONE) swap() // change sides
            handler.postDelayed(this, 1000)
        }
    }

    fun start() { ticks = 0; update(); drift(animate = false); handler.post(tick) }
    fun stop() { handler.removeCallbacks(tick) }
    fun release() { stop() } // the backdrop bitmap is shared through Backdrop's cache

    /** Night factor 0..1: fades in from 21:00 to 21:30, out from 5:30 to 6:00 (like the home screen). */
    private fun nightLevel(c: Calendar): Float {
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return when {
            m >= 21 * 60 && m < 21 * 60 + 30 -> (m - 21 * 60) / 30f
            m >= 21 * 60 + 30 || m < 5 * 60 + 30 -> 1f
            m < 6 * 60 -> (6 * 60 - m) / 30f
            else -> 0f
        }
    }

    private fun update() {
        val c = now()
        val idx = Backdrop.period(context, c)
        val key = Backdrop.key(context, idx, -1, w, h)
        if (key != bgKey) {
            bgKey = key; sceneIdx = idx; accent = Backdrop.accent(context, idx)
            scenery.setImageBitmap(Backdrop.bitmap(context, idx, -1, w, h))
            wxArt.accent = accent; sunArc.accent = accent; clock.invalidate()
        }
        val nightMax = when (Cfg.s(context, "rest_night")) { "off" -> 0f; "light" -> 0.6f; "strong" -> 1.4f; else -> 1f }
        val night = nightLevel(c) * nightMax
        val base = when (Cfg.s(context, "rest_shade")) { "mid" -> 105; "strong" -> 145; else -> 70 }
        shade.setBackgroundColor(Color.argb((base + 110 * night).toInt().coerceAtMost(240), (16 + 14 * night).toInt(), 18, (34 - 14 * night).toInt().coerceAtLeast(0)))
        comp.alpha = (0.95f - 0.33f * night).coerceAtLeast(0.4f)

        clock.set(SimpleDateFormat("HH", Locale.GERMANY).format(c.time), SimpleDateFormat("mm", Locale.GERMANY).format(c.time))
        tateMonth.text = vert(kanjiNum(c.get(Calendar.MONTH) + 1) + "月" + kanjiNum(c.get(Calendar.DAY_OF_MONTH)) + "日")
        tateDay.text = vert(arrayOf("日", "月", "火", "水", "木", "金", "土")[c.get(Calendar.DAY_OF_WEEK) - 1] + "曜日")
        dateDe.text = SimpleDateFormat("EEEE\nd. MMMM yyyy", Locale.GERMANY).format(c.time)
        dateDe.setLineSpacing(px(8f).toFloat(), 1f)

        val ko = Almanac.KO[Almanac.koIndex(c)]
        koKanji.text = "${ko.kanji}  ·  ${Scenery.PERIODS[idx].kanji}"
        koText.text = ko.german

        // weather from the cache; refresh like the home screen (30 min, tries at most every 5 min)
        val wx = Weather.cached(context)
        if (wx == null) wxRow.visibility = View.GONE else {
            wxRow.visibility = View.VISIBLE
            wxArt.kind = Weather.kind(wx.code, wx.day)
            wxTemp.text = "${Weather.t(context, wx.temp)}°"
            wxLine.text = "${Weather.label(wx.code)}\nHoch ${Weather.t(context, wx.hi)}° · Tief ${Weather.t(context, wx.lo)}°\nOpen-Meteo.com"
            wxLine.setLineSpacing(px(4f).toFloat(), 1f)
        }
        val t = System.currentTimeMillis()
        if ((wx == null || t - wx.at > 30 * 60_000L) && t - lastWeatherTry > 5 * 60_000L) {
            lastWeatherTry = t
            Thread { Weather.fetch(context.applicationContext) }.start()
        }

        val age = Almanac.moonAge(c.timeInMillis)
        val (mk, md) = Almanac.moonName(age)
        moonIcon.age = age; moonIcon.color = cream
        moonText.text = "$mk · $md · ${Math.round(Almanac.illumination(age) * 100)} %"

        val prefs = context.getSharedPreferences("cozy", 0)
        val sun = Almanac.sunTimes(c, prefs.getFloat("lat", 52.52f).toDouble(), prefs.getFloat("lon", 13.405f).toDouble())
        sunArc.visibility = if (sun == null) View.GONE else View.VISIBLE
        if (sun != null) sunArc.set(sun.first, sun.second, c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE))

        updateNowPlaying()
        FxView.update(fx, context, true)
        if (on("rest_haiku")) Haiku.of(c).let { hk -> haikuJp.text = hk.jp; haikuDe.text = hk.de; haikuPoet.text = "— ${hk.poet}" }
    }

    private val audio by lazy { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private var lastMusic = 0L

    /**
     * Only shown while media plays. On this low-RAM device Android gives no titles to other apps,
     * so this shows "Musik läuft" (titles appear if a media session is readable).
     */
    private fun updateNowPlaying() {
        val t = System.currentTimeMillis()
        val ours = SoundService.current != null || t - SoundService.stoppedAt < 5000
        val playing = fakeMusic || (!ours && audio.isMusicActive)
        if (playing) lastMusic = t
        if (!playing || !on("rest_now")) { nowBox.visibility = View.GONE; return }
        nowText.text = sessionTitle() ?: "♪  Musik läuft"
        nowBox.visibility = View.VISIBLE
    }

    private fun sessionTitle(): String? = try {
        val m = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
        val list = m.getActiveSessions(android.content.ComponentName(context, MediaListener::class.java))
        val c = list.firstOrNull { it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING }
        val md = c?.metadata
        val title = md?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
        val artist = md?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
        if (title.isNullOrBlank()) null else "♪  " + listOfNotNull(title, artist?.takeIf { it.isNotBlank() }).joinToString(" · ")
    } catch (_: Exception) { null }

    /** Small random shift (up to 2.5 % of the screen), slowly. */
    private fun drift(animate: Boolean = true) {
        val dx = (Random.nextFloat() * 2 - 1) * w * 0.025f
        val dy = (Random.nextFloat() * 2 - 1) * h * 0.025f
        if (animate) comp.animate().translationX(dx).translationY(dy).setDuration(6000).start()
        else { comp.translationX = dx; comp.translationY = dy }
    }

    /** Soft fade, then clock and info change sides. */
    private fun swap() {
        val a = comp.alpha
        comp.animate().alpha(0f).setDuration(2500).withEndAction {
            side = 1 - side; arrange()
            comp.animate().alpha(a).setDuration(3500).start()
        }.start()
    }

    private fun vert(s: String) = s.toCharArray().joinToString("\n")

    private fun kanjiNum(n: Int): String {
        val d = arrayOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九")
        return when {
            n < 10 -> d[n]
            n == 10 -> "十"
            n < 20 -> "十" + d[n % 10]
            else -> d[n / 10] + "十" + d[n % 10]
        }
    }

    /** Elliptical dark glow that fades to nothing well inside its own bounds (no visible edges). */
    private class Glow(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            if (width == 0 || height == 0) return
            val r = width / 2f
            p.shader = android.graphics.RadialGradient(r, r, r,
                intArrayOf(Color.argb(175, 22, 24, 44), Color.argb(140, 22, 24, 44), Color.argb(0, 22, 24, 44)),
                floatArrayOf(0f, 0.6f, 1f), android.graphics.Shader.TileMode.CLAMP)
            c.save(); c.translate(0f, height / 2f - r * height / width); c.scale(1f, height.toFloat() / width)
            c.drawCircle(r, r, r, p)
            c.restore()
        }
    }

    /** Hours above minutes, sized by digit height rather than font size, so it fits any screen. */
    private inner class StackedClock(ctx: Context) : View(ctx) {
        var digitHeight = 230f
        var gap = 60f
        var single = false
        private var top = "00"; private var bottom = "00"
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = serif; color = cream; textAlign = Paint.Align.CENTER }
        private val r = android.graphics.Rect()

        fun set(a: String, b: String) {
            if (a == top && b == bottom) return
            top = a; bottom = b; requestLayout(); invalidate()
        }

        private fun fit() {
            p.textSize = 100f
            p.getTextBounds("0", 0, 1, r)
            p.textSize = 100f * digitHeight / r.height()
        }

        override fun onMeasure(wm: Int, hm: Int) {
            fit()
            if (single) {
                val wd = p.measureText(top) + p.measureText(bottom) + digitHeight * 0.55f
                setMeasuredDimension(wd.toInt() + px(16f), (digitHeight + px(40f)).toInt()); return
            }
            val width = maxOf(p.measureText("00"), p.measureText(top), p.measureText(bottom)) * 1.04f
            setMeasuredDimension(width.toInt() + px(8f), (digitHeight * 2 + gap + px(24f)).toInt())
        }

        override fun onDraw(c: Canvas) {
            fit()
            p.setShadowLayer(14f * scale, 0f, 3f * scale, Color.argb(150, 20, 22, 40))
            val cx = width / 2f
            if (single) {
                val y = px(20f) + digitHeight
                val wa = p.measureText(top); val colon = digitHeight * 0.55f
                val x0 = (width - wa - colon - p.measureText(bottom)) / 2f
                p.textAlign = Paint.Align.LEFT
                p.alpha = 245; c.drawText(top, x0, y, p)
                p.alpha = 225; c.drawText(bottom, x0 + wa + colon, y, p)
                p.textAlign = Paint.Align.CENTER
                p.clearShadowLayer(); p.color = accent; p.alpha = 210
                val cxc = x0 + wa + colon / 2f
                c.drawCircle(cxc, y - digitHeight * 0.68f, digitHeight * 0.045f, p)
                c.drawCircle(cxc, y - digitHeight * 0.28f, digitHeight * 0.045f, p)
                p.color = cream; return
            }
            val y1 = px(12f) + digitHeight
            p.alpha = 245; c.drawText(top, cx, y1, p)
            p.alpha = 215; c.drawText(bottom, cx, y1 + gap + digitHeight, p)
            // a small accent mark between hours and minutes
            p.clearShadowLayer(); p.color = accent; p.alpha = 200
            c.drawCircle(cx, y1 + gap / 2f, gap * 0.09f, p)
            p.color = cream
        }
    }

    /** Arc from sunrise to sunset; the sun sits where the day is. */
    private inner class SunArc(ctx: Context) : View(ctx) {
        var accent = Scenery.ACCENTS[0]
            set(v) { field = v; invalidate() }
        private var rise = 480; private var set = 990; private var nowM = 720
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

        fun set(r: Int, s: Int, n: Int) {
            if (r == rise && s == set && n == nowM) return
            rise = r; set = s; nowM = n; invalidate()
        }

        override fun onDraw(c: Canvas) {
            val lab = 24f * scale
            val base = height - lab - 14f * scale
            val rx = width / 2f - 12f * scale
            val ry = base - 10f * scale
            val cx = width / 2f
            val oval = RectF(cx - rx, base - ry, cx + rx, base + ry)
            val f = ((nowM - rise).toFloat() / (set - rise)).coerceIn(0f, 1f)
            val day = nowM in rise..set
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            // horizon
            p.strokeWidth = 1.5f * scale; p.color = Color.argb(90, 245, 239, 230); p.pathEffect = null
            c.drawLine(0f, base, width.toFloat(), base, p)
            // whole path, dashed
            p.strokeWidth = 2.5f * scale; p.color = Color.argb(110, 245, 239, 230)
            p.pathEffect = DashPathEffect(floatArrayOf(6f * scale, 9f * scale), 0f)
            c.drawArc(oval, 180f, 180f, false, p)
            // travelled part
            p.pathEffect = null; p.color = accent; p.alpha = 220; p.strokeWidth = 3.5f * scale
            if (f > 0f) c.drawArc(oval, 180f, 180f * f, false, p)
            // sun
            val ang = Math.PI * (1 - f)
            val sx = cx + (cos(ang) * rx).toFloat(); val sy = base - (sin(ang) * ry).toFloat()
            p.style = Paint.Style.FILL
            if (day) {
                p.color = accent; p.alpha = 70; c.drawCircle(sx, sy, 20f * scale, p)
                p.alpha = 255; c.drawCircle(sx, sy, 11f * scale, p)
            } else {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * scale; p.color = Color.argb(170, 245, 239, 230)
                c.drawCircle(sx, sy, 9f * scale, p)
            }
            // labels
            p.style = Paint.Style.FILL; p.color = cream; p.alpha = 210; p.typeface = light; p.textSize = 21f * scale
            p.setShadowLayer(8f * scale, 0f, 2f * scale, Color.argb(150, 20, 22, 40))
            p.textAlign = Paint.Align.LEFT; c.drawText("↑ " + Almanac.hm(rise), 0f, height - 4f * scale, p)
            p.textAlign = Paint.Align.RIGHT; c.drawText("↓ " + Almanac.hm(set), width.toFloat(), height - 4f * scale, p)
            p.textAlign = Paint.Align.CENTER; p.alpha = 150
            val len = set - rise
            c.drawText(if (day) "Tag ${len / 60} h ${len % 60} min" else "Nacht", cx, height - 4f * scale, p)
            p.clearShadowLayer()
        }
    }
}
