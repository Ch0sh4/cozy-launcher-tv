package de.cozy.launcher

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Calm breathing with the pattern from the settings (4-4, 4-7-8, box or free),
 * for the chosen number of minutes. Optional soft tone at each change. Back ends it.
 */
class BreathActivity : Activity() {

    private class Phase(val kind: Int, val ms: Long) // 0 in, 1 hold full, 2 out, 3 hold empty

    private lateinit var view: BreathView
    private var startAt = 0L
    private var totalMs = 60_000L
    private lateinit var phases: List<Phase>
    private var cycleMs = 8000L
    private var lastPhase = -1L
    private var tone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val secs = when (Cfg.s(this, "breath_pattern")) {
            "478" -> listOf(4, 7, 8, 0)
            "box" -> listOf(4, 4, 4, 4)
            "free" -> listOf(Cfg.i(this, "breath_in"), Cfg.i(this, "breath_hold"), Cfg.i(this, "breath_out"), Cfg.i(this, "breath_hold2"))
            else -> listOf(4, 0, 4, 0)
        }
        phases = secs.mapIndexedNotNull { k, s -> if (s > 0) Phase(k, s * 1000L) else null }
        cycleMs = phases.sumOf { it.ms }.coerceAtLeast(1000)
        totalMs = Cfg.i(this, "breath_minutes") * 60_000L
        tone = Cfg.b(this, "breath_tone")
        val col = Cfg.s(this, "breath_color").let {
            if (it.startsWith("#")) Color.parseColor(it) else Backdrop.accent(this, Backdrop.period(this))
        }
        val root = FrameLayout(this)
        root.addView(CozyBackground(this), FrameLayout.LayoutParams(-1, -1))
        view = BreathView(this, col)
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        startAt = SystemClock.uptimeMillis()
        view.postOnAnimation(frame)
    }

    private val frame = object : Runnable {
        override fun run() {
            val t = SystemClock.uptimeMillis() - startAt
            if (t >= totalMs) { finish(); return }
            var c = t % cycleMs
            var idx = 0
            while (idx < phases.size - 1 && c >= phases[idx].ms) { c -= phases[idx].ms; idx++ }
            val ph = phases[idx]
            val f = (c.toFloat() / ph.ms).coerceIn(0f, 1f)
            val ease = (1 - cos(PI * f).toFloat()) / 2
            view.progress = when (ph.kind) { 0 -> ease; 1 -> 1f; 2 -> 1 - ease; else -> 0f }
            view.label = arrayOf("Einatmen", "Halten", "Ausatmen", "Ruhen")[ph.kind]
            view.secsLeft = ((ph.ms - c) / 1000 + 1).toInt()
            val absolute = (t / cycleMs) * phases.size + idx
            if (absolute != lastPhase) { if (tone && lastPhase >= 0) chime(ph.kind); lastPhase = absolute }
            view.invalidate()
            view.postOnAnimation(this)
        }
    }

    /** A very soft, short bell tone (higher when breathing in). */
    private fun chime(kind: Int) {
        Thread {
            val rate = 22050; val n = (rate * 0.9).toInt()
            val freq = when (kind) { 0 -> 528.0; 2 -> 396.0; else -> 444.0 }
            val pcm = ShortArray(n) { i ->
                val ts = i.toDouble() / rate
                val env = (1 - exp(-ts * 80)) * exp(-ts * 4.5)
                (sin(2 * PI * freq * ts) * env * 0.12 * Short.MAX_VALUE).toInt().toShort()
            }
            @Suppress("DEPRECATION")
            val track = AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC)
            track.write(pcm, 0, n); track.play()
            Thread.sleep(1000); track.release()
        }.start()
    }

    override fun onDestroy() {
        view.removeCallbacks(frame)
        super.onDestroy()
    }

    private class BreathView(context: Context, color: Int) : View(context) {
        var progress = 0f
        var label = "Einatmen"
        var secsLeft = 4
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; this.color = Color.argb(90, 245, 239, 230)
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = Color.parseColor("#F5EFE6"); textAlign = Paint.Align.CENTER
            typeface = try { Typeface.createFromAsset(context.assets, "fonts/zen_maru_light.ttf") } catch (_: Exception) { Typeface.create("sans-serif-light", Typeface.NORMAL) }
        }
        private val kanji = Paint(txt).apply { typeface = try { Typeface.createFromAsset(context.assets, "fonts/shippori_mincho.ttf") } catch (_: Exception) { Typeface.SERIF }; alpha = 200 }

        override fun onDraw(c: Canvas) {
            val s = minOf(width / 1920f, height / 1080f)
            val cx = width / 2f
            val cy = height / 2f - 40f * s
            val r = (140f + 160f * progress) * s
            ring.strokeWidth = 2f * s
            c.drawCircle(cx, cy, 300f * s, ring)
            fill.alpha = (110 + 110 * progress).toInt()
            c.drawCircle(cx, cy, r, fill)
            kanji.textSize = 40f * s
            c.drawText("呼吸", cx, cy + 16f * s, kanji)
            txt.textSize = 40f * s
            c.drawText(label, cx, cy + 400f * s, txt)
            txt.textSize = 26f * s; txt.alpha = 170
            c.drawText("$secsLeft", cx, cy + 446f * s, txt)
            txt.textSize = 22f * s
            c.drawText("Zurück beendet die Atempause", cx, height - 46f * s, txt)
            txt.alpha = 255
        }
    }
}
