package de.cozy.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The cozy home screen. Everything is built from the settings (Cfg) and rebuilt live when a
 * setting changes; the settings panel (設 pill) sits on top of it.
 */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val cream = Color.parseColor("#F5EFE6")
    private val ink = Color.parseColor("#2B3150")
    // Shippori Mincho (clock, kanji) and Zen Maru Gothic (UI), both SIL OFL, licences in assets/licenses
    private val serif by lazy { font("shippori_mincho.ttf", Typeface.SERIF) }
    private val light by lazy { font("zen_maru_light.ttf", Typeface.SANS_SERIF) }
    private fun font(name: String, fallback: Typeface): Typeface =
        try { Typeface.createFromAsset(assets, "fonts/$name") } catch (_: Exception) { fallback }

    private var scale = 1f
    private var textScale = 1f
    private var iconScale = 1f
    private var screenW = 1920
    private var screenH = 1080
    private var accent = Color.parseColor("#E8B9A0")
    private var sceneOverride = -1

    private lateinit var root: FrameLayout
    private lateinit var scenery: ImageView
    private lateinit var dim: View
    private var fx: FxView? = null

    private fun px(v: Float) = (v * scale).toInt()
    private fun vOff() = ((screenH - 1080f * scale) / 2f).toInt()
    private fun safeX() = (screenW * 0.05f).toInt()
    private fun safeY() = (screenH * 0.05f).toInt()
    private fun TextView.size(v: Float) = setTextSize(TypedValue.COMPLEX_UNIT_PX, v * scale * textScale)
    private fun reduceMotion() =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    fun handlerPost(token: Any, delay: Long, f: () -> Unit) {
        handler.removeCallbacksAndMessages(token)
        handler.postAtTime(f, token, SystemClock.uptimeMillis() + delay)
    }

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = updateClock()
    }

    private val tick = object : Runnable {
        override fun run() {
            updateTimer(); fallbackNowPlaying(); refreshWeather(); rotateAlmanac(); updateDim(); updateSoundLabel()
            fx?.let { FxView.update(it, this@MainActivity, false) }
            if (Bedtime.due(this@MainActivity)) { Bedtime.act(this@MainActivity); showBedtime() }
            handler.postDelayed(this, 1000)
        }
    }

    // ---------- lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val real = android.util.DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }
        screenW = real.widthPixels; screenH = real.heightPixels
        // Uniform scale so the layout never distorts (16:9, 21:9, 4:3; 720p to 4K)
        scale = minOf(screenW / 1920f, screenH / 1080f)
        sceneOverride = intent?.getIntExtra("scene", -1) ?: -1
        root = FrameLayout(this).apply { clipChildren = false }
        setContentView(root)
        build()
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    override fun onResume() {
        super.onResume()
        updateClock()
        maybeGreet()
        registerReceiver(timeReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED)
        })
        buildGrid()
        handler.post(tick)
        startMediaWatch()
        if (settings != null) settings?.render()
    }

    override fun onPause() {
        super.onPause()
        stopMediaWatch()
        handler.removeCallbacks(tick)
        try { unregisterReceiver(timeReceiver) } catch (_: IllegalArgumentException) {}
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // A preview extra shows one season variant; a plain HOME press returns to the current one.
        sceneOverride = intent?.getIntExtra("scene", -1) ?: -1
        if (intent?.hasExtra("lat") == true) {
            Weather.setPlace(this, intent.getFloatExtra("lat", 52.52f), intent.getFloatExtra("lon", 13.405f), intent.getStringExtra("place"))
            refreshWeather(force = true)
        }
        wxOverride = intent?.getIntExtra("wx", -1) ?: -1 // preview of the weather motifs
        when (intent?.getStringExtra("greet")) {
            "boot" -> handler.postDelayed({ playGreeting(true) }, 300)
            "wake" -> handler.postDelayed({ playGreeting(false) }, 300)
        }
        intent?.getStringExtra("wxfx")?.let { FxView.testWeather = it.takeIf { k -> k != "real" }; fx?.let { v -> FxView.update(v, this, false) } }
        // test hook: --es sound rain|fire|brook|wind|snow|off --ei sndmin 15
        intent?.getStringExtra("sound")?.let { k ->
            if (k == "off") SoundService.stop(this) else SoundService.play(this, k, intent.getIntExtra("sndmin", 0))
            handler.postDelayed({ fx?.let { FxView.update(it, this, false) }; updateSoundLabel() }, 300)
        }
        intent?.getIntExtra("slot", -1)?.takeIf { it in 0..2 }?.let { almanacSlot = it; almanacTicks = -60 }
        if (intent?.getBooleanExtra("settings", false) == true) openSettings(intent.getIntExtra("section", 0))
        else if (settings != null && intent?.hasCategory(Intent.CATEGORY_HOME) == true) closeSettings()
        refreshWeather()
        hideChoosers()
        updateClock()
        if (settings == null) tiles.firstOrNull()?.requestFocus()
    }

    @Deprecated("Home screen ignores Back")
    override fun onBackPressed() {
        if (chooser.visibility == View.VISIBLE) { hideChoosers(); timerPill?.requestFocus() }
        if (soundChooser.visibility == View.VISIBLE || durChooser.visibility == View.VISIBLE) { hideChoosers(); soundPill?.requestFocus() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (greeting) { if (event.action == KeyEvent.ACTION_DOWN) endGreeting(250); return true }
        settings?.let { if (it.key(event)) return true }
        return super.dispatchKeyEvent(event)
    }

    // ---------- building ----------

    private val tiles = mutableListOf<View>()
    private val pillDots = mutableListOf<View>()
    private val repaint = mutableListOf<() -> Unit>()

    /** (Re)builds every view from the settings. Keeps the settings panel and its position. */
    private fun build() {
        val focusedTile = tiles.indexOfFirst { it.hasFocus() }
        root.removeAllViews()
        tiles.clear(); pillDots.clear(); repaint.clear(); mediaIcons.clear(); mediaButtons.clear()
        textScale = Cfg.pct(this, "text_size")
        iconScale = Cfg.pct(this, "icon_size")
        shownBg = ""

        scenery = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        root.addView(scenery, FrameLayout.LayoutParams(-1, -1))
        fx = FxView(this, false).also { FxView.update(it, this, false) }
        root.addView(fx, FrameLayout.LayoutParams(-1, -1))
        buildHeader()
        buildGridArea()
        buildFooter()
        dim = View(this).apply { setBackgroundColor(dimColor()); alpha = 0f; isClickable = false; isFocusable = false }
        root.addView(dim, FrameLayout.LayoutParams(-1, -1))
        restPreviewHolder = FrameLayout(this)
        root.addView(restPreviewHolder, FrameLayout.LayoutParams(-1, -1))
        buildGreeting()
        settings?.let { root.addView(it, FrameLayout.LayoutParams(-1, -1)) }

        updateClock()
        buildGrid(if (focusedTile >= 0) focusedTile else 0)
        updateTimer(); updateSoundLabel(); updateDim(); refreshWeather()
        refreshNowPlaying()
    }

    private fun dimColor(): Int = when (Cfg.s(this, "dim")) {
        "light" -> Color.argb(70, 40, 22, 10)
        "strong" -> Color.argb(175, 30, 16, 8)
        else -> Color.argb(120, 40, 22, 10)
    }

    /** Evening dimming: warmer and darker in the chosen hours (30-minute fades). */
    private fun updateDim() {
        if (Cfg.s(this, "dim") == "off") { dim.alpha = 0f; return }
        val c = Calendar.getInstance()
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) + c.get(Calendar.SECOND) / 60f
        val from = Cfg.i(this, "dim_from") * 30f
        val to = Cfg.i(this, "dim_to") * 30f
        val level = when {
            m >= from && m < from + 30 -> (m - from) / 30f
            m >= from + 30 || m < to - 30 -> 1f
            m < to -> (to - m) / 30f
            else -> 0f
        }
        if (kotlin.math.abs(dim.alpha - level) > 0.004f) dim.alpha = level
    }

    // ---------- background ----------

    private var shownBg = ""

    private fun applyBackground(now: Calendar) {
        val period = Backdrop.period(this, now, sceneOverride)
        accent = Backdrop.accent(this, period)
        val key = Backdrop.key(this, period, sceneOverride, screenW, screenH)
        if (key == shownBg) return
        shownBg = key
        scenery.setImageBitmap(Backdrop.bitmap(this, period, sceneOverride, screenW, screenH))
        pillDots.forEach { (it.background as GradientDrawable).setColor(accent) }
        repaint.forEach { it() }
    }

    // ---------- header ----------

    private lateinit var jpDay: TextView
    private lateinit var time: TextView
    private lateinit var date: TextView
    private lateinit var seasonRow: LinearLayout
    private lateinit var seasonKanji: TextView
    private lateinit var seasonText: TextView
    private lateinit var moonText: TextView
    private lateinit var moonRow: View
    private lateinit var sunRow: LinearLayout
    private lateinit var sunText: TextView
    private var wordText: TextView? = null
    private val moonIcon = MoonIcon()
    private var headGravity = Gravity.CENTER_HORIZONTAL
    private var sekkiLine = ""
    private var sekkiKanji = ""
    private var almanacSlot = 0
    private var almanacTicks = 0
    private var slotCount = 1

    private fun text(sizePx: Float, tf: Typeface, alpha: Float = 1f) = TextView(this).apply {
        size(sizePx); typeface = tf; setTextColor(cream); this.alpha = alpha
        gravity = headGravity; includeFontPadding = false
        paintFlags = paintFlags or Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
        setShadowLayer(10f * scale, 0f, 2f * scale, Color.argb(160, 20, 22, 40))
    }

    private fun clockSide() = Cfg.s(this, "clock_pos")

    /** Weather sits in its chosen corner unless the clock is there; then it moves to the other one. */
    private fun weatherSide(): String {
        val w = Cfg.s(this, "weather_pos")
        return if (w == clockSide()) (if (w == "left") "right" else "left") else w
    }

    private fun buildHeader() {
        val side = clockSide()
        headGravity = when (side) { "left" -> Gravity.START; "right" -> Gravity.END; else -> Gravity.CENTER_HORIZONTAL }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = headGravity }
        jpDay = text(26f, serif, 0.85f).apply { letterSpacing = 0.4f }
        time = text(150f, serif)
        date = text(34f, light, 0.92f)
        seasonRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; alpha = 0.85f }
        seasonKanji = text(28f, serif)
        seasonText = text(22f, light)
        seasonRow.addView(seasonKanji)
        seasonRow.addView(seasonText, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(14f) })
        if (Cfg.b(this, "show_jp_date")) col.addView(jpDay)
        col.addView(time, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(4f) })
        if (Cfg.b(this, "show_de_date")) col.addView(date, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(2f) })
        col.addView(seasonRow, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(14f) })
        col.addView(buildNowPlaying(), LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(14f) })
        val lp = if (side == "center") FrameLayout.LayoutParams(-1, -2).apply { topMargin = vOff() + px(96f) }
            else FrameLayout.LayoutParams(-2, -2, Gravity.TOP or (if (side == "left") Gravity.START else Gravity.END)).apply {
                leftMargin = safeX(); rightMargin = safeX(); topMargin = safeY() + px(20f)
            }
        root.addView(col, lp)

        // Weather: decorative motif in a top corner, moon and sun lines below it
        val wSide = weatherSide()
        val sky = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        sky.addView(buildWeather())
        fun skyLine(icon: Drawable): Pair<LinearLayout, TextView> {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; alpha = 0.85f }
            row.addView(ImageView(this).apply { setImageDrawable(icon) }, LinearLayout.LayoutParams(px(24f * textScale), px(24f * textScale)))
            val t = text(19f, light)
            row.addView(t, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(10f) })
            return row to t
        }
        val (mRow, mText) = skyLine(moonIcon)
        moonText = mText; moonRow = mRow
        val (sRow, sText) = skyLine(WeatherIcon().apply { kind = Weather.Kind.SUN; color = cream })
        sunRow = sRow; sunText = sText
        if (Cfg.b(this, "show_moon")) sky.addView(mRow, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
        if (Cfg.b(this, "show_sun")) sky.addView(sRow, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
        root.addView(sky, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or (if (wSide == "left") Gravity.START else Gravity.END)).apply {
            rightMargin = safeX(); leftMargin = safeX(); topMargin = safeY()
        })
    }

    /** The middle line rotates through the chosen items: sekki, (holiday), micro-season (kō). */
    private fun showAlmanac(now: Calendar = Calendar.getInstance()) {
        val ko = Almanac.KO[Almanac.koIndex(now)]
        val holiday = Extras.holidayLine(now)
        val slots = mutableListOf<String>()
        if (Cfg.b(this, "mid_sekki")) slots += "sekki"
        if (Cfg.b(this, "mid_holiday") && holiday != null) slots += "holiday"
        val bday = if (Cfg.b(this, "mid_bday")) Birthdays.line(this, now) else null
        if (bday != null) slots += "bday"
        if (Cfg.b(this, "mid_ko")) slots += "ko"
        seasonRow.visibility = if (slots.isEmpty()) View.GONE else View.VISIBLE
        if (slots.isEmpty()) { updateSky(now); return }
        slotCount = slots.size
        val kind = slots[almanacSlot % slots.size]
        // kanji always in Shippori Mincho (Zen Maru lacks some rare kō kanji), German in Zen Maru
        seasonKanji.text = when (kind) { "ko" -> ko.kanji; "holiday" -> "祝"; "bday" -> "誕"; else -> sekkiKanji }
        seasonText.text = when (kind) {
            "holiday" -> holiday
            "bday" -> "Geburtstag · $bday"
            "ko" -> ko.german
            else -> sekkiLine
        }
        updateSky(now)
        wordText?.text = Extras.wordShort(now)
    }

    /** Small lines under the weather: moon phase and sunrise/sunset. */
    private fun updateSky(now: Calendar) {
        val age = Almanac.moonAge(now.timeInMillis)
        val (moonKanji, moonDe) = Almanac.moonName(age)
        moonIcon.age = age; moonIcon.color = cream
        moonText.text = "$moonKanji · $moonDe"
        val prefs = getSharedPreferences("cozy", 0)
        val sun = Almanac.sunTimes(now, prefs.getFloat("lat", 52.52f).toDouble(), prefs.getFloat("lon", 13.405f).toDouble())
        sunRow.visibility = if (sun == null) View.GONE else View.VISIBLE
        if (sun != null) sunText.text = "↑ ${Almanac.hm(sun.first)}   ↓ ${Almanac.hm(sun.second)}"
    }

    private fun rotateAlmanac() {
        if (++almanacTicks < Cfg.i(this, "mid_interval")) return
        almanacTicks = 0
        if (slotCount < 2) return
        val next = (almanacSlot + 1) % slotCount
        if (reduceMotion()) { almanacSlot = next; showAlmanac(); return }
        val views = listOf(seasonText, seasonKanji)
        views.forEach { it.animate().alpha(0f).setDuration(600).start() }
        handler.postDelayed({
            almanacSlot = next; showAlmanac()
            views.forEach { it.animate().alpha(1f).setDuration(800).start() }
        }, 650)
    }

    private fun updateClock() {
        val now = Calendar.getInstance()
        val jp = arrayOf("日曜日", "月曜日", "火曜日", "水曜日", "木曜日", "金曜日", "土曜日")
        jpDay.text = "${now.get(Calendar.MONTH) + 1}月${now.get(Calendar.DAY_OF_MONTH)}日 ${jp[now.get(Calendar.DAY_OF_WEEK) - 1]}"
        time.text = SimpleDateFormat("HH:mm", Locale.GERMANY).format(now.time)
        date.text = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(now.time)
        val per = Scenery.PERIODS[Backdrop.period(this, now, sceneOverride)]
        seasonKanji.text = per.kanji
        sekkiKanji = per.kanji
        sekkiLine = "${per.romaji} · ${per.line}"
        applyBackground(now)
        showAlmanac(now)
    }

    // ---------- weather ----------

    private lateinit var weatherChip: LinearLayout
    private lateinit var weatherText: TextView
    private val weatherIcon by lazy { WeatherArt(this) }
    private var weatherLoading = false
    private var wxOverride = -1
    private var lastWeatherTry = 0L

    private fun buildWeather(): View {
        (weatherIcon.parent as? android.view.ViewGroup)?.removeView(weatherIcon)
        weatherChip = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            isFocusable = true; isClickable = true; visibility = View.GONE
            setPadding(px(14f), px(10f), px(14f), px(12f))
            contentDescription = "Wetter, Ort ändern"
        }
        weatherText = text(22f, light, 0.92f)
        weatherChip.addView(weatherIcon, LinearLayout.LayoutParams(px(260f), px(195f)))
        weatherChip.addView(weatherText, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(4f) })
        fun paint(has: Boolean) {
            weatherChip.background = if (has) GradientDrawable().apply {
                cornerRadius = 24f * scale; setColor(Color.argb(90, 28, 32, 54)); setStroke(px(2f).coerceAtLeast(2), accent)
            } else null
            weatherIcon.accent = accent
        }
        paint(false)
        repaint += { paint(weatherChip.hasFocus()) }
        weatherChip.setOnFocusChangeListener { _, has -> paint(has) }
        weatherChip.setOnClickListener { askPlace() }
        return weatherChip
    }

    private fun showWeather(w: Weather.Now?) {
        if (w == null || !Cfg.b(this, "weather_show")) { weatherChip.visibility = View.GONE; return }
        weatherIcon.kind = if (wxOverride in Weather.Kind.values().indices) Weather.Kind.values()[wxOverride] else Weather.kind(w.code, w.day)
        weatherText.text = "${Weather.t(this, w.temp)}° · ${Weather.label(w.code)}\n${Weather.t(this, w.hi)}° / ${Weather.t(this, w.lo)}° · ${Weather.place(this)}\nOpen-Meteo.com"
        weatherText.gravity = Gravity.CENTER_HORIZONTAL
        weatherChip.visibility = View.VISIBLE
    }

    /** Shows the cached value and refreshes every 30 minutes (only while the home screen is visible). */
    private fun refreshWeather(force: Boolean = false) {
        val cached = Weather.cached(this)
        showWeather(cached)
        val now = System.currentTimeMillis()
        val stale = cached == null || now - cached.at > 30 * 60_000L
        if (weatherLoading || !(force || stale) || (!force && now - lastWeatherTry < 5 * 60_000L)) return
        weatherLoading = true; lastWeatherTry = now
        Thread {
            val w = Weather.fetch(applicationContext)
            handler.post { weatherLoading = false; if (w != null) showWeather(w) }
        }.start()
    }

    private fun askPlace() {
        val input = android.widget.EditText(this).apply {
            setText(Weather.place(this@MainActivity)); setSelectAllOnFocus(true)
            setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Ort für das Wetter")
            .setView(input)
            .setPositiveButton("Übernehmen") { _, _ ->
                val name = input.text.toString()
                Thread {
                    val g = Weather.geocode(name)
                    handler.post {
                        if (g == null) {
                            android.widget.Toast.makeText(this, "Ort „$name“ nicht gefunden", android.widget.Toast.LENGTH_LONG).show()
                        } else {
                            Weather.setPlace(this, g.first, g.second, g.third)
                            android.widget.Toast.makeText(this, "Wetter für ${g.third}", android.widget.Toast.LENGTH_SHORT).show()
                            refreshWeather(force = true)
                            settings?.render()
                        }
                    }
                }.start()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    // ---------- now playing ----------

    private lateinit var nowRow: LinearLayout
    private lateinit var nowText: TextView
    private val mediaIcons = mutableListOf<MediaIcon>()
    private val mediaButtons = mutableListOf<View>()
    private var controller: android.media.session.MediaController? = null
    private var sessionManager: android.media.session.MediaSessionManager? = null

    private val controllerCallback = object : android.media.session.MediaController.Callback() {
        override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) = refreshNowPlaying()
        override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = refreshNowPlaying()
        override fun onSessionDestroyed() { pickController() }
    }
    private val sessionsListener = android.media.session.MediaSessionManager.OnActiveSessionsChangedListener { pickController() }

    private fun buildNowPlaying(): View {
        nowRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        nowText = text(22f, light, 0.92f).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = px(760f)
        }
        nowRow.addView(nowText)
        listOf(MediaIcon.PREV, MediaIcon.PLAY, MediaIcon.NEXT).forEachIndexed { i, kind ->
            val icon = MediaIcon(kind)
            mediaIcons += icon
            val b = ImageView(this).apply {
                setImageDrawable(icon); isFocusable = true; isClickable = true
                setPadding(px(9f), px(9f), px(9f), px(9f))
                background = mediaBg(false)
                contentDescription = arrayOf("Zurück", "Wiedergabe/Pause", "Weiter")[i]
                setOnFocusChangeListener { v, has -> v.background = mediaBg(has); icon.color = if (has) ink else cream }
                setOnClickListener {
                    val t = controller?.transportControls
                    if (t == null) {
                        sendMediaKey(when (kind) {
                            MediaIcon.PREV -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                            MediaIcon.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
                            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                        })
                        if (kind == MediaIcon.PLAY) { icon.playing = !icon.playing; if (!icon.playing) lastMusic = System.currentTimeMillis() }
                        return@setOnClickListener
                    }
                    when (kind) {
                        MediaIcon.PREV -> t.skipToPrevious()
                        MediaIcon.NEXT -> t.skipToNext()
                        else -> if (icon.playing) t.pause() else t.play()
                    }
                }
            }
            mediaButtons += b
            nowRow.addView(b, LinearLayout.LayoutParams(px(46f), px(46f)).apply { leftMargin = px(if (i == 0) 22f else 10f) })
        }
        repaint += { mediaButtons.forEach { it.background = mediaBg(it.hasFocus()) } }
        return nowRow
    }

    private fun mediaBg(focused: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        if (focused) { setColor(Color.argb(238, 245, 239, 230)); setStroke(px(2f).coerceAtLeast(2), accent) }
        else { setColor(Color.argb(110, 28, 32, 54)); setStroke(px(1.5f).coerceAtLeast(1), Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent))) }
    }

    private var lastMusic = 0L
    private val audio by lazy { getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }

    private fun sendMediaKey(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun hideNowRow() {
        if (nowRow.hasFocus()) tiles.firstOrNull()?.requestFocus()
        nowRow.visibility = View.GONE
    }

    /**
     * Fallback for low-RAM devices, where Android does not allow notification listeners:
     * no title is available, so show "Musik läuft" while audio plays (and 2 min after a pause).
     */
    private fun fallbackNowPlaying() {
        if (controller != null) return
        if (!Cfg.b(this, "show_now")) { hideNowRow(); return }
        val now = System.currentTimeMillis()
        // our own ambient sounds are not "music"
        if (SoundService.current != null || now - SoundService.stoppedAt < 5000) { lastMusic = 0; hideNowRow(); return }
        val playing = audio.isMusicActive
        if (playing) lastMusic = now
        if (playing || now - lastMusic < 120_000 && lastMusic > 0) {
            nowText.text = if (playing) "♪  Musik läuft" else "♪  Musik pausiert"
            mediaIcons[1].playing = playing
            nowRow.visibility = View.VISIBLE
        } else hideNowRow()
    }

    private fun listenerComponent() = ComponentName(this, MediaListener::class.java)

    private fun startMediaWatch() {
        val m = getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
        sessionManager = m
        try { m.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent()) } catch (_: SecurityException) { return }
        pickController()
    }

    private fun stopMediaWatch() {
        try { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
        controller?.unregisterCallback(controllerCallback); controller = null
    }

    private fun pickController() {
        val list = try { sessionManager?.getActiveSessions(listenerComponent()) } catch (_: SecurityException) { null } ?: emptyList()
        val best = list.firstOrNull { it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull { it.metadata != null }
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(controllerCallback)
            controller = best
            best?.registerCallback(controllerCallback, handler)
        }
        refreshNowPlaying()
    }

    private fun refreshNowPlaying() {
        val c = controller
        if (c == null) { fallbackNowPlaying(); return }
        val md = c.metadata
        val title = md?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        val artist = md?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val st = c.playbackState?.state
        val active = st == android.media.session.PlaybackState.STATE_PLAYING ||
            st == android.media.session.PlaybackState.STATE_PAUSED || st == android.media.session.PlaybackState.STATE_BUFFERING
        if (title.isNullOrBlank() || !active || !Cfg.b(this, "show_now")) { hideNowRow(); return }
        nowText.text = "♪  " + listOfNotNull(title, artist?.takeIf { it.isNotBlank() }).joinToString(" · ")
        mediaIcons[1].playing = st != android.media.session.PlaybackState.STATE_PAUSED
        nowRow.visibility = View.VISIBLE
    }

    // ---------- apps: symbol on a soft plate, name below (no tiles) ----------

    private lateinit var gridArea: FrameLayout
    private lateinit var grid: LinearLayout

    private fun buildGridArea() {
        // The apps live in a band between header and footer, so nothing can overlap;
        // if they do not fit, the whole grid is scaled down a little.
        gridArea = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        val bottom = Cfg.s(this, "grid_pos") == "bottom"
        gridArea.addView(grid, FrameLayout.LayoutParams(-2, -2, (if (bottom) Gravity.BOTTOM else Gravity.CENTER_VERTICAL) or Gravity.CENTER_HORIZONTAL))
        root.addView(gridArea, FrameLayout.LayoutParams(-1, -1).apply {
            topMargin = vOff() + px(if (clockSide() == "center") 490f else 430f)
            bottomMargin = safeY() + px(if (Cfg.s(this@MainActivity, "bar_pos") == "center" && (Cfg.b(this@MainActivity, "show_ma") || Cfg.b(this@MainActivity, "show_word"))) 150f else 96f)
        })
    }

    private fun plateSize() = px(124f * iconScale)
    private fun itemWidth() = plateSize() + px(56f)

    private fun buildGrid(keep: Int = tiles.indexOfFirst { it.hasFocus() }.coerceAtLeast(0)) {
        grid.removeAllViews(); tiles.clear()
        repaint.removeAll { it is TileRepaint }
        val entries = AppList.visible(this)
        val gap = px(30f)
        val fit = ((screenW - 2 * safeX() + gap) / (itemWidth() + gap)).coerceAtLeast(1)
        val cols = Cfg.i(this, "columns").coerceIn(1, fit)
        var row: LinearLayout? = null
        entries.forEachIndexed { i, app ->
            if (i % cols == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
                grid.addView(row, LinearLayout.LayoutParams(-2, -2).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    if (i > 0) topMargin = px(26f)
                })
            }
            val tile = makeTile(app)
            row!!.addView(tile, LinearLayout.LayoutParams(itemWidth(), -2).apply { if (i % cols != 0) leftMargin = gap })
            tiles += tile
        }
        grid.scaleX = 1f; grid.scaleY = 1f
        grid.post {
            val avail = gridArea.height; val need = grid.height
            if (avail > 0 && need > avail) {
                val s = avail / need.toFloat()
                grid.pivotY = if (Cfg.s(this, "grid_pos") == "bottom") need.toFloat() else need / 2f
                grid.pivotX = grid.width / 2f
                grid.scaleX = s; grid.scaleY = s
            }
        }
        if (settings == null) tiles.getOrNull(keep)?.requestFocus() ?: tiles.firstOrNull()?.requestFocus()
    }

    private class TileRepaint(val f: () -> Unit) : () -> Unit { override fun invoke() = f() }

    /** At rest: greyscale, tinted towards the accent (for apps without an own symbol). */
    private fun restFilter(): ColorFilter {
        val m = ColorMatrix().apply { setSaturation(0f) }
        val r = 0.5f + 0.5f * Color.red(accent) / 255f
        val g = 0.5f + 0.5f * Color.green(accent) / 255f
        val b = 0.5f + 0.5f * Color.blue(accent) / 255f
        m.postConcat(ColorMatrix().apply { setScale(r, g, b, 1f) })
        return ColorMatrixColorFilter(m)
    }

    private fun plateBg(focused: Boolean): Drawable? {
        val shape = Cfg.s(this, "icon_bg")
        val size = plateSize().toFloat()
        if (shape == "none") return GradientDrawable().apply {
            this.shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = size * 0.5f
            colors = if (focused) intArrayOf(Color.argb(235, 245, 239, 230), Color.argb(150, 245, 239, 230), Color.argb(0, 245, 239, 230))
                else intArrayOf(Color.argb(70, 22, 25, 44), Color.argb(40, 22, 25, 44), Color.argb(0, 22, 25, 44))
        }
        return GradientDrawable().apply {
            when (shape) {
                "circle" -> this.shape = GradientDrawable.OVAL
                "square" -> cornerRadius = size * 0.06f
                else -> cornerRadius = size * 0.26f
            }
            if (focused) { setColor(Color.argb(242, 245, 239, 230)); setStroke(px(3f).coerceAtLeast(2), accent) }
            else {
                setColor(Color.argb(125, 24, 27, 48))
                setStroke(px(1.5f).coerceAtLeast(1), Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }
        }
    }

    private fun makeTile(app: AppList.Entry): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            isFocusable = true; isClickable = true; clipChildren = false; clipToPadding = false
            contentDescription = app.label
        }
        val plate = FrameLayout(this).apply { clipChildren = false }
        val symKey = AppSymbol.keyFor(app.pkg)
        val sym = symKey?.let { AppSymbol(it) }
        val img = ImageView(this).apply {
            setImageDrawable(sym ?: artFor(app.pkg))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val inner = (plateSize() * (if (sym != null) 0.66f else 0.58f)).toInt()
        plate.addView(img, FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
        tile.addView(plate, LinearLayout.LayoutParams(plateSize(), plateSize()))
        val label = TextView(this).apply {
            text = app.label; size(21f); typeface = light; setTextColor(cream)
            gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            paintFlags = paintFlags or Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
            setShadowLayer(10f * scale, 0f, 2f * scale, Color.argb(170, 20, 22, 40))
        }
        if (Cfg.b(this, "icon_names")) tile.addView(label, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14f) })

        fun paint(has: Boolean) {
            plate.background = plateBg(has)
            if (sym != null) { sym.accent = accent; sym.focused = has }
            else img.colorFilter = if (has) null else restFilter()
            img.alpha = if (has) 1f else 0.92f
            label.alpha = if (has) 1f else 0.82f
        }
        paint(false)
        repaint += TileRepaint { paint(tile.hasFocus()) }
        tile.setOnFocusChangeListener { _, has ->
            paint(has)
            plate.animate().scaleX(if (has) 1.1f else 1f).scaleY(if (has) 1.1f else 1f)
                .translationZ(if (has) 10f * scale else 0f).setDuration(180).start()
            label.animate().translationY(if (has) px(6f).toFloat() else 0f).setDuration(180).start()
        }
        tile.setOnClickListener { app.intent?.let { start(it) } }
        return tile
    }

    private fun artFor(pkg: String): Drawable? = try {
        packageManager.getApplicationIcon(pkg)
    } catch (_: PackageManager.NameNotFoundException) { null }

    private fun start(i: Intent) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            if (i.action == Settings.ACTION_SETTINGS) {
                try { startActivity(Intent().setComponent(ComponentName("com.android.tv.settings",
                    "com.android.tv.settings.MainSettings")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
        }
    }

    // ---------- footer ----------

    private var timerPill: LinearLayout? = null
    private var soundPill: LinearLayout? = null
    private var timerLabel: TextView? = null
    private var soundLabel: TextView? = null
    private lateinit var chooser: LinearLayout
    private lateinit var soundChooser: LinearLayout
    private var doneUntil = 0L

    private fun pill(kanji: String, label: String, desc: String): Pair<LinearLayout, TextView> {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            isFocusable = true; isClickable = true
            setPadding(px(18f), px(12f), px(24f), px(12f))
            background = pillBg(false)
            contentDescription = desc
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
        }
        pillDots += dot
        val k = text(24f, serif).apply { text = kanji }
        val l = text(20f, light, 0.9f).apply { text = label }
        pill.addView(dot, LinearLayout.LayoutParams(px(22f), px(22f)))
        if (kanji.isNotEmpty()) pill.addView(k, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(14f) })
        pill.addView(l, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = px(12f) })
        fun paint(has: Boolean) {
            pill.background = pillBg(has)
            k.setTextColor(if (has) ink else cream); l.setTextColor(if (has) ink else cream)
            val sh = if (has) 0f else 10f * scale
            k.setShadowLayer(sh, 0f, 2f * scale, Color.argb(150, 20, 22, 40))
            l.setShadowLayer(sh, 0f, 2f * scale, Color.argb(150, 20, 22, 40))
        }
        repaint += { paint(pill.hasFocus()) }
        pill.setOnFocusChangeListener { _, has -> paint(has) }
        return pill to l
    }

    private fun buildFooter() {
        val barPos = Cfg.s(this, "bar_pos")
        val barGravity = Gravity.BOTTOM or when (barPos) { "left" -> Gravity.START; "center" -> Gravity.CENTER_HORIZONTAL; else -> Gravity.END }

        // Pills in the chosen order; the 設 pill (settings) is always last
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val (sounds, sLabel) = pill("音", "Klänge", "Klänge")
        val (timer, tLabel) = pill("時", "Timer", "Timer")
        val breathMin = Cfg.i(this, "breath_minutes")
        val (breath, _) = pill("息", "Atempause · $breathMin Min", "Atempause, $breathMin Minuten")
        val (kamin, _) = pill("炉", "Kamin", "Kamin-Modus")
        kamin.setOnClickListener { startActivity(Intent(this, FireplaceActivity::class.java)) }
        val (cfg, _) = pill("設", "Anpassen", "Cozy anpassen")
        soundPill = sounds; soundLabel = sLabel; timerPill = timer; timerLabel = tLabel
        val byKey = mapOf('s' to (sounds to "pill_sounds"), 't' to (timer to "pill_timer"), 'b' to (breath to "pill_breath"), 'k' to (kamin to "pill_kamin"))
        val order = Cfg.s(this, "bar_order").let { if ('k' in it) it else it + "k" }.mapNotNull { byKey[it] }.filter { Cfg.b(this, it.second) }.map { it.first }
        (order + cfg).forEachIndexed { i, v -> bar.addView(v, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = px(20f) }) }
        // left/right at the ends of the bar stay in the bar (instead of jumping up into the apps)
        (order + cfg).forEach { it.id = View.generateViewId() }
        (order + cfg).first().let { it.nextFocusLeftId = it.id }
        cfg.nextFocusRightId = cfg.id
        root.addView(bar, FrameLayout.LayoutParams(-2, -2, barGravity).apply {
            rightMargin = safeX(); leftMargin = safeX(); bottomMargin = safeY()
        })
        breath.setOnClickListener { startActivity(Intent(this, BreathActivity::class.java)) }
        cfg.setOnClickListener { openSettings(0) }
        timer.setOnClickListener {
            when {
                CozyTimer.end(this) > 0 -> { CozyTimer.cancel(this); updateTimer() }
                chooser.visibility == View.VISIBLE -> hideChoosers()
                else -> { hideChoosers(); chooser.visibility = View.VISIBLE; chooser.getChildAt(1)?.requestFocus() ?: chooser.getChildAt(0)?.requestFocus() }
            }
        }

        // 間 line and word of the day: on the side opposite the pills (above them when centred)
        val showMa = Cfg.b(this, "show_ma"); val showWord = Cfg.b(this, "show_word")
        wordText = null
        if (showMa || showWord) {
            val left = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; alpha = 0.75f }
            val ma = text(20f, serif).apply { text = "間 · Raum für Ruhe"; letterSpacing = 0.08f }
            if (showMa) left.addView(ma)
            if (showMa && showWord) left.addView(View(this).apply { setBackgroundColor(Color.argb(110, 245, 239, 230)) },
                LinearLayout.LayoutParams(px(1.5f).coerceAtLeast(1), px(22f)).apply { leftMargin = px(22f); rightMargin = px(22f) })
            if (showWord) {
                val w = text(20f, serif).apply {
                    letterSpacing = 0.04f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    text = Extras.wordShort(Calendar.getInstance())
                }
                wordText = w; left.addView(w)
            }
            val lg = when (barPos) { "left" -> Gravity.END; "center" -> Gravity.CENTER_HORIZONTAL; else -> Gravity.START }
            root.addView(left, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or lg).apply {
                leftMargin = safeX(); rightMargin = safeX()
                bottomMargin = safeY() + px(if (barPos == "center") 80f else 10f)
            })
            // never runs into the pills: limit the word to the free width beside them
            // re-checked whenever the pills change width (e.g. a running sound with its countdown)
            fun fit() {
                val free = if (barPos == "center") screenW - 2 * safeX() - (if (showMa) ma.width + px(46f) else 0)
                    else screenW - 2 * safeX() - bar.width - px(50f) - (if (showMa) ma.width + px(46f) else 0)
                wordText?.let { w ->
                    w.visibility = if (free < px(160f)) View.GONE else View.VISIBLE
                    if (w.maxWidth != free) w.maxWidth = free.coerceAtLeast(px(160f))
                }
            }
            bar.addOnLayoutChangeListener { _, l, _, r, _, ol, _, orr, _ -> if (r - l != orr - ol) left.post { fit() } }
            left.post { fit() }
        }

        // Duration chooser (above the bar)
        chooser = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE }
        listOf("timer1", "timer2", "timer3").map { Cfg.i(this, it) }.distinct().sorted().forEachIndexed { i, min ->
            val (opt, _) = pill("", "$min Min", "$min Minuten")
            opt.setOnClickListener {
                CozyTimer.start(this, min); hideChoosers(); timerPill?.requestFocus(); updateTimer()
            }
            opt.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && ev.action == KeyEvent.ACTION_DOWN) { hideChoosers(); timerPill?.requestFocus(); true } else false
            }
            chooser.addView(opt, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = px(16f) })
        }
        root.addView(chooser, FrameLayout.LayoutParams(-2, -2, barGravity).apply {
            rightMargin = safeX(); leftMargin = safeX(); bottomMargin = safeY() + px(76f)
        })

        // Sound chooser: only the offered sounds, the default one first in focus
        soundChooser = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE }
        val offered = SoundService.KINDS.entries.filter { Cfg.b(this, "snd_${it.key}") }.map { it.key to it.value }
        var defaultView: View? = null
        (offered + ("off" to "Aus")).forEachIndexed { i, (key, label) ->
            val (opt, _) = pill("", label, label)
            if (key == Cfg.s(this, "snd_default")) defaultView = opt
            opt.setOnClickListener {
                when {
                    key == "off" -> { SoundService.stop(this); hideChoosers(); soundPill?.requestFocus() }
                    Cfg.b(this, "snd_ask") -> showDurations(key)
                    else -> { SoundService.play(this, key, defaultSoundMinutes()); hideChoosers(); soundPill?.requestFocus() }
                }
                updateSoundLabel()
            }
            opt.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && ev.action == KeyEvent.ACTION_DOWN) { hideChoosers(); soundPill?.requestFocus(); true } else false
            }
            soundChooser.addView(opt, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = px(16f) })
        }
        root.addView(soundChooser, FrameLayout.LayoutParams(-2, -2, barGravity).apply {
            rightMargin = safeX(); leftMargin = safeX(); bottomMargin = safeY() + px(76f)
        })
        // Duration chooser for a sound (endless or minutes), same place as the sound chooser
        durChooser = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE }
        root.addView(durChooser, FrameLayout.LayoutParams(-2, -2, barGravity).apply {
            rightMargin = safeX(); leftMargin = safeX(); bottomMargin = safeY() + px(76f)
        })
        sounds.setOnClickListener {
            val open = soundChooser.visibility == View.VISIBLE
            hideChoosers()
            if (!open) { soundChooser.visibility = View.VISIBLE; (defaultView ?: soundChooser.getChildAt(0))?.requestFocus() }
        }
    }

    private lateinit var durChooser: LinearLayout

    private fun defaultSoundMinutes(): Int = Cfg.s(this, "snd_dur").let { if (it == "custom") Cfg.i(this, "snd_custom") else it.toIntOrNull() ?: 0 }

    private fun showDurations(kind: String) {
        hideChoosers()
        durChooser.removeAllViews()
        val mins = (listOf(0, 15, 30, 60, Cfg.i(this, "snd_custom"))).distinct().sorted()
        var focus: View? = null
        mins.forEachIndexed { i, m ->
            val label = if (m == 0) "endlos" else if (m % 60 == 0) "${m / 60} Std" else "$m Min"
            val (opt, _) = pill("", if (i == 0) "${SoundService.KINDS[kind]} · $label" else label, label)
            if (m == defaultSoundMinutes()) focus = opt
            opt.setOnClickListener { SoundService.play(this, kind, m); hideChoosers(); soundPill?.requestFocus(); updateSoundLabel() }
            opt.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && ev.action == KeyEvent.ACTION_DOWN) { hideChoosers(); soundPill?.requestFocus(); true } else false
            }
            durChooser.addView(opt, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = px(16f) })
        }
        durChooser.visibility = View.VISIBLE
        (focus ?: durChooser.getChildAt(0)).requestFocus()
    }

    private fun updateSoundLabel() {
        val k = SoundService.current
        val end = SoundService.endsAt
        soundLabel?.text = when {
            k == null -> "Klänge"
            end > 0 -> {
                val left = ((end - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                "Klänge · ${SoundService.KINDS[k]} · %d:%02d".format(left / 60, left % 60)
            }
            else -> "Klänge · ${SoundService.KINDS[k]}"
        }
    }

    private fun hideChoosers() {
        if (::durChooser.isInitialized) durChooser.visibility = View.GONE
        if (::chooser.isInitialized) chooser.visibility = View.GONE
        if (::soundChooser.isInitialized) soundChooser.visibility = View.GONE
    }

    private fun updateTimer() {
        val l = timerLabel ?: return
        val end = CozyTimer.end(this)
        val now = System.currentTimeMillis()
        if (end > 0) {
            val left = ((end - now) / 1000).coerceAtLeast(0)
            l.text = "Timer · %d:%02d".format(left / 60, left % 60)
            doneUntil = end + 15_000
        } else if (now < doneUntil) {
            l.text = "Timer · Zeit ist um"
        } else {
            l.text = "Timer"
        }
    }

    private fun pillBg(focused: Boolean) = GradientDrawable().apply {
        cornerRadius = 999f
        if (focused) { setColor(Color.argb(238, 245, 239, 230)); setStroke(px(2f).coerceAtLeast(2), accent) }
        else { setColor(Color.argb(140, 28, 32, 54)); setStroke(1, Color.argb(41, 245, 239, 230)) }
    }

    // ---------- settings ----------

    private var settings: SettingsPanel? = null
    private var restPreviewHolder: FrameLayout? = null
    private var restPreview: RestView? = null
    private var restPreviewFire: FireplaceView? = null

    private fun openSettings(section: Int) {
        if (settings != null) return
        hideChoosers()
        // show the real system wait time (it can also be changed in the Android settings)
        try {
            val min = Settings.System.getInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT) / 60_000
            if (min in listOf(5, 10, 15, 30, 60)) Cfg.put(this, "rest_wait", min.toString())
        } catch (_: Exception) {}
        val p = SettingsPanel(this, scale, serif, light)
        settings = p
        root.addView(p, FrameLayout.LayoutParams(-1, -1))
        repeat(section.coerceIn(0, Cfg.SECTIONS.lastIndex)) { p.key(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)) }
        p.showNote(null)
        onSectionShown(Cfg.SECTIONS[p.sec].id)
    }

    fun closeSettings() {
        val p = settings ?: return
        root.removeView(p); settings = null
        showRestPreview(false)
        tiles.firstOrNull()?.requestFocus()
    }

    fun onSectionShown(id: String) { showRestPreview(id == "rest") }

    private fun showRestPreview(on: Boolean) {
        restPreview?.release(); restPreview = null; restPreviewFire = null
        restPreviewHolder?.removeAllViews()
        restPreviewHolder?.background = null
        if (!on) return
        // a framed miniature of the whole rest screen, left of the panel, so everything stays visible
        val fire = Cfg.s(this, "rest_style") == "fire"
        val r: View = if (fire) FireplaceView(this, inDream = true).also { restPreviewFire = it }
            else RestView(this, screenW, screenH).apply { setBackgroundColor(Color.rgb(16, 17, 32)) }.also { restPreview = it }
        val holder = restPreviewHolder ?: return
        holder.setBackgroundColor(Color.argb(200, 14, 15, 28))
        val s = (screenW - safeX() - px(860f) - px(60f)) / screenW.toFloat()
        r.pivotX = 0f; r.pivotY = screenH / 2f
        r.scaleX = s; r.scaleY = s
        r.translationX = safeX().toFloat()
        r.clipToOutline = true
        r.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, 28f / s * scale)
        }
        holder.addView(r, FrameLayout.LayoutParams(screenW, screenH))
        holder.addView(text(20f, light, 0.8f).apply { text = "憩 · Vorschau Ruhemodus"; letterSpacing = 0.08f },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
                leftMargin = safeX(); topMargin = (screenH / 2f - screenH * s / 2f).toInt() - px(44f)
            })
        restPreview?.start()
    }

    /** A setting changed: rebuild what depends on it (the whole screen is cheap enough). */
    fun onSettingChanged(key: String) {
        when (key) {
            "rest_wait" -> settings?.showNote(applyRestWait())
            "snd_vol" -> SoundService.volume = Cfg.i(this, "snd_vol") / 100f
        }
        if (key == "bg_mode" || key == "bg_scene" || key == "bg_gradient" || key == "bg_image") Backdrop.invalidate()
        if (key.startsWith("rest_")) { showRestPreview(true); return }
        if (key.startsWith("kamin_") || key.startsWith("bed_")) return
        if (key.startsWith("greet_") || key.startsWith("breath_") && key != "breath_minutes" || key.startsWith("gong") || key == "timer_stops_sound") return
        build()
        if (settings?.let { Cfg.SECTIONS[it.sec].id } == "rest") showRestPreview(true)
    }

    fun onSettingAction(key: String) {
        val p = settings
        when {
            key.startsWith("reset_") && key != "reset_all" -> {
                Cfg.resetSection(this, key.removePrefix("reset_")); Backdrop.invalidate()
                p?.showNote("Bereich auf Standard zurückgesetzt."); onSettingChanged("reset")
            }
            key == "reset_all" -> { Cfg.resetAll(this); Backdrop.invalidate(); p?.showNote("Alles auf Standard zurückgesetzt."); onSettingChanged("reset") }
            key == "place" -> askPlace()
            key == "rest_preview" -> startActivity(Intent(this, RestPreviewActivity::class.java))
            key == "greet_preview_wake" -> previewGreeting(false)
            key == "greet_preview_boot" -> previewGreeting(true)
            key == "gong_test" -> Thread { GongReceiver.playGong(this) }.start()
            key == "bed_preview" -> { p?.visibility = View.INVISIBLE; showBedtime { p?.visibility = View.VISIBLE } }
            key == "bday_info" -> p?.showNote("Datei: ${Birthdays.file(this).path} · Zeilen wie „24.12. Oma Erna“ oder „03.07.1990 Anna“")
            key == "kamin_start" -> startActivity(Intent(this, FireplaceActivity::class.java))
            key == "breath_preview" -> startActivity(Intent(this, BreathActivity::class.java))
            key == "profile_apply" -> {
                val id = Cfg.s(this, "profile_pick")
                if (Cfg.applyProfile(this, id)) { Backdrop.invalidate(); p?.showNote("Profil angewendet."); onSettingChanged("profile") }
                else p?.showNote("Dieses eigene Profil ist noch leer – erst speichern.")
            }
            key == "profile_save" -> {
                val id = Cfg.s(this, "profile_pick")
                if (id.startsWith("own")) { Cfg.saveProfile(this, id); p?.showNote("Gespeichert als „Eigenes ${id.last()}“.") }
                else p?.showNote("Bitte oben „Eigenes 1–3“ wählen, dann speichern.")
            }
            key == "backup" -> {
                val f = Cfg.backupFile(this)
                try { f.writeText(Cfg.export(this).toString(2)); p?.showNote("Gesichert: ${f.path}") }
                catch (e: Exception) { p?.showNote("Sichern fehlgeschlagen.") }
            }
            key == "restore" -> {
                val f = Cfg.backupFile(this)
                if (!f.exists()) p?.showNote("Keine Sicherung gefunden (${f.name}).")
                else try {
                    Cfg.import(this, org.json.JSONObject(f.readText())); Backdrop.invalidate()
                    p?.showNote("Einstellungen wiederhergestellt."); onSettingChanged("restore")
                } catch (_: Exception) { p?.showNote("Datei konnte nicht gelesen werden.") }
            }
        }
    }

    /** Sets how long the TV waits before the rest mode starts (needs the system write permission). */
    private fun applyRestWait(): String {
        val min = Cfg.s(this, "rest_wait").toIntOrNull() ?: 15
        return if (Settings.System.canWrite(this)) {
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, min * 60_000)
            "Ruhemodus startet jetzt nach $min Minuten."
        } else "Für die Wartezeit fehlt die Systemfreigabe „Systemeinstellungen ändern“."
    }

    private fun previewGreeting(boot: Boolean) {
        val p = settings
        p?.visibility = View.INVISIBLE
        playGreeting(boot, force = true, done = { p?.visibility = View.VISIBLE })
    }

    // ---------- greeting (after the rest mode and after a device start) ----------

    private lateinit var greetBox: FrameLayout
    private lateinit var greetJp: BigText
    private lateinit var greetDe: TextView
    private lateinit var greetRule: View
    private lateinit var greetCol: LinearLayout
    private var greeting = false
    private var greetDone: (() -> Unit)? = null

    private fun buildGreeting() {
        greetBox = FrameLayout(this).apply { visibility = View.INVISIBLE; isClickable = false; isFocusable = false; clipChildren = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false }
        greetCol = col
        greetJp = BigText(132f * scale)
        greetRule = View(this)
        greetDe = text(40f, light, 0.92f).apply { letterSpacing = 0.06f; gravity = Gravity.CENTER_HORIZONTAL }
        col.addView(greetJp)
        col.addView(greetRule, LinearLayout.LayoutParams(px(140f), px(2f).coerceAtLeast(2)).apply { topMargin = px(34f) })
        col.addView(greetDe, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(30f) })
        greetBox.addView(col, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        root.addView(greetBox, FrameLayout.LayoutParams(-1, -1))
    }

    /** Woken from the rest mode a moment ago, or first appearance after a device start? */
    private fun maybeGreet() {
        val up = SystemClock.elapsedRealtime()
        val wake = RestState.wokeAt
        if (wake > 0 && up - wake < 5000) { RestState.wokeAt = 0; playGreeting(false); return }
        val prefs = getSharedPreferences("cozy", 0)
        val bootMin = (System.currentTimeMillis() - up) / 60_000
        if (up < 15 * 60_000L && kotlin.math.abs(prefs.getLong("bootMin", 0) - bootMin) > 2) {
            prefs.edit().putLong("bootMin", bootMin).apply()
            playGreeting(true)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // the dream ends while the home screen stays resumed: check again shortly after focus returns
        if (hasFocus) handler.postDelayed({ if (!greeting) maybeGreet() }, 200)
    }

    /**
     * Greeting in large Shippori Mincho, then a soft fade into the home screen.
     * After a device start the scene rises out of the dark and the greeting stays a little longer.
     * Any key skips; with animations switched off only a short static greeting.
     */
    /** The bedtime reminder: same calm overlay as the greeting, a little longer. */
    private fun showBedtime(done: (() -> Unit)? = null) {
        val (jp, de) = Bedtime.text(this)
        playGreeting(false, force = true, done = done, texts = listOf(jp, de), lengthFactor = 1.8f)
    }

    private fun playGreeting(boot: Boolean, force: Boolean = false, done: (() -> Unit)? = null,
                             texts: List<String>? = null, lengthFactor: Float? = null) {
        if (!force && !Cfg.b(this, if (boot) "greet_boot" else "greet_wake")) return
        val parts = texts ?: Extras.greeting(Calendar.getInstance()).split(" · ")
        val lang = Cfg.s(this, "greet_lang")
        greetJp.text = if (lang == "de") parts.getOrElse(1) { "" } else parts[0]
        greetDe.text = if (lang == "both") parts.getOrElse(1) { "" } else ""
        greetDe.visibility = if (lang == "both") View.VISIBLE else View.GONE
        greetJp.forceLayout(); greetDe.forceLayout(); greetCol.forceLayout(); greetCol.requestLayout()
        greetRule.setBackgroundColor(accent)
        greetBox.setBackgroundColor(if (boot) Color.rgb(16, 17, 32) else Color.argb(235, 18, 20, 38))
        handler.removeCallbacksAndMessages(GREET_TOKEN)
        greetBox.animate().cancel()
        greetBox.alpha = 1f; greetBox.visibility = View.VISIBLE; greeting = true
        greetDone = done
        val f = lengthFactor ?: Cfg.pct(this, "greet_len")
        val views = listOf(greetJp, greetRule, greetDe)
        if (reduceMotion()) {
            views.forEach { it.alpha = 1f; it.translationY = 0f }
            handler.postAtTime({ endGreeting(300) }, GREET_TOKEN, SystemClock.uptimeMillis() + (1200 * f).toLong())
            return
        }
        views.forEachIndexed { i, v ->
            v.alpha = 0f; v.translationY = px(18f).toFloat()
            v.animate().alpha(if (v === greetDe) 0.92f else 1f).translationY(0f)
                .setStartDelay(((if (boot) 600L else 150L) + i * 220L)).setDuration(1000).start()
        }
        handler.postAtTime({ endGreeting(((if (boot) 1600 else 1100) * minOf(f, 1.2f)).toLong()) }, GREET_TOKEN,
            SystemClock.uptimeMillis() + ((if (boot) 4200 else 2600) * f).toLong())
    }

    private fun endGreeting(ms: Long) {
        if (!greeting) return
        greeting = false
        handler.removeCallbacksAndMessages(GREET_TOKEN)
        greetBox.animate().cancel()
        val done = greetDone; greetDone = null
        greetBox.animate().alpha(0f).setStartDelay(0).setDuration(ms).withEndAction {
            greetBox.visibility = View.INVISIBLE; done?.invoke()
        }.start()
    }

    private val GREET_TOKEN = Any()

    /** Large single-line text drawn directly (TextView measured CJK at this size too narrow on the stick). */
    private inner class BigText(private val sizePx: Float) : View(this@MainActivity) {
        var text = ""
            set(v) { field = v; requestLayout(); invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = serif; color = cream; textSize = sizePx; textAlign = Paint.Align.CENTER
            letterSpacing = 0.1f
            setShadowLayer(14f * scale, 0f, 3f * scale, Color.argb(160, 20, 22, 40))
        }
        override fun onMeasure(wm: Int, hm: Int) {
            val fm = p.fontMetrics
            setMeasuredDimension((p.measureText(text) + sizePx * 0.4f).toInt(), (fm.descent - fm.ascent + sizePx * 0.1f).toInt())
        }
        override fun onDraw(c: Canvas) {
            val fm = p.fontMetrics
            c.drawText(text, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2f, p)
        }
    }
}
