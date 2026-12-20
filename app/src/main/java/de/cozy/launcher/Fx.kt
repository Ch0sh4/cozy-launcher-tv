package de.cozy.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Base for the small animations: draws at a capped frame rate and stops by itself as soon as
 * its window is not visible (other app in front, screen off, rest mode ended).
 * With animations switched off in Android it draws one still frame.
 */
abstract class Animated(ctx: Context) : View(ctx) {
    var fps = 18
    private var last = 0L
    protected var time = 0f
    protected val still: Boolean =
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    init { isFocusable = false; isClickable = false }

    final override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L || still) 0f else ((now - last) / 1000f).coerceAtMost(0.25f)
        last = now; time += dt
        step(dt)
        render(c)
        if (!still && active() && windowVisibility == VISIBLE) postInvalidateDelayed(1000L / fps)
    }

    override fun onWindowVisibilityChanged(v: Int) {
        super.onWindowVisibilityChanged(v)
        last = 0L
        if (v == VISIBLE) invalidate()
    }

    protected open fun active() = true
    protected abstract fun step(dt: Float)
    protected abstract fun render(c: Canvas)

    /** Smooth, organic wobble in -1..1 (sum of incommensurate sines). */
    protected fun wob(t: Float, seed: Float): Float =
        (0.5f * sin(t * 1.7f + seed) + 0.3f * sin(t * 2.9f + seed * 1.3f) + 0.2f * sin(t * 5.3f + seed * 2.1f))
}

/**
 * Overlay effects that belong to the ambient sounds. Particles live in preallocated arrays,
 * nothing is allocated per frame; the only bitmaps are a tiny soft blob and a quarter-size frost edge.
 */
class FxView(ctx: Context, private val forRest: Boolean) : Animated(ctx) {

    var kind: String? = null
        set(v) { if (v != field) { field = v; seeded = false; time = 0f; invalidate() } }
    /** Weather-driven effects (no sound playing) are quieter. */
    var subtle = false
        set(v) { if (v != field) { field = v; seeded = false } }

    private val rnd = Random(SystemClock.uptimeMillis())
    private val baseAmount = when (Cfg.s(ctx, "fx_amount")) { "low" -> 0.55f; "high" -> 1.7f; else -> 1f }
    private val frostOn = Cfg.b(ctx, "fx_frost")
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    private val n = 140
    private val x = FloatArray(n); private val y = FloatArray(n); private val a = FloatArray(n)
    private val b = FloatArray(n); private val v = FloatArray(n); private val ph = FloatArray(n)
    private val ty = FloatArray(n)
    private var count = 0
    private var amount = 1f
    private var seeded = false
    private var s = 1f

    private var blob: Bitmap? = null
    private var frost: Bitmap? = null
    private var glowLow: LinearGradient? = null
    private var glowHigh: LinearGradient? = null

    init { fps = if (Cfg.b(ctx, "fx_eco")) 10 else 15 }

    override fun active() = kind != null

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        s = min(w / 1920f, h / 1080f)
        seeded = false
        glowLow = LinearGradient(0f, h * 0.70f, 0f, h.toFloat(),
            intArrayOf(Color.argb(0, 255, 120, 40), Color.argb(70, 240, 96, 36), Color.argb(130, 200, 52, 28)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        glowHigh = LinearGradient(0f, h * 0.80f, 0f, h.toFloat(),
            intArrayOf(Color.argb(0, 255, 210, 90), Color.argb(80, 255, 180, 70)),
            null, Shader.TileMode.CLAMP)
        frost?.recycle(); frost = null
    }

    private fun seed() {
        seeded = true
        amount = baseAmount * (if (subtle) 0.55f else 1f)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f) return
        count = when (kind) {
            "rain" -> (16 * amount).toInt()
            "fire" -> (12 * amount).toInt()
            "brook" -> (26 * amount).toInt()
            "wind" -> (5 * amount).toInt().coerceAtLeast(3)
            "snow" -> (55 * amount).toInt()
            else -> 0
        }.coerceAtMost(n)
        for (i in 0 until count) respawn(i, w, h, initial = true)
        if (kind == "wind" && blob == null) blob = softBlob()
        if (kind == "snow" && frostOn && frost == null) frost = frostEdge(width / 4, height / 4)
    }

    private fun respawn(i: Int, w: Float, h: Float, initial: Boolean) {
        when (kind) {
            "rain" -> { // a drop on the window pane: sits, then sometimes slides down
                x[i] = rnd.nextFloat() * w; y[i] = if (initial) rnd.nextFloat() * h else rnd.nextFloat() * h * 0.6f
                a[i] = (4f + rnd.nextFloat() * 10f) * s; v[i] = 0f; ty[i] = y[i]; ph[i] = if (initial) 1f else 0f
            }
            "fire" -> { // spark rising from the bottom
                x[i] = rnd.nextFloat() * w; y[i] = h + rnd.nextFloat() * (if (initial) h * 0.3f else 20f * s)
                v[i] = (35f + rnd.nextFloat() * 55f) * s; a[i] = (1.4f + rnd.nextFloat() * 1.8f) * s
                ph[i] = rnd.nextFloat() * 6f; b[i] = 0f
            }
            "brook" -> { // glint on the lake
                x[i] = rnd.nextFloat() * w; y[i] = h * (0.80f + rnd.nextFloat() * 0.14f)
                a[i] = (14f + rnd.nextFloat() * 46f) * s; ph[i] = if (initial) rnd.nextFloat() * PI.toFloat() else 0f
                v[i] = 0.5f + rnd.nextFloat() * 0.9f
            }
            "wind" -> { // slow mist veil
                a[i] = (500f + rnd.nextFloat() * 500f) * s; b[i] = (70f + rnd.nextFloat() * 90f) * s
                x[i] = if (initial) rnd.nextFloat() * w else -a[i]; y[i] = h * (0.35f + rnd.nextFloat() * 0.5f)
                v[i] = (14f + rnd.nextFloat() * 26f) * s; ph[i] = 22f + rnd.nextFloat() * 34f
            }
            "snow" -> {
                x[i] = rnd.nextFloat() * w; y[i] = if (initial) rnd.nextFloat() * h else -10f * s
                a[i] = (1.5f + rnd.nextFloat() * 3.2f) * s; v[i] = (18f + a[i] / s * 9f) * s; ph[i] = rnd.nextFloat() * 6f
            }
        }
    }

    override fun step(dt: Float) {
        if (kind == null) return
        if (!seeded) seed()
        val w = width.toFloat(); val h = height.toFloat()
        for (i in 0 until count) when (kind) {
            "rain" -> {
                ph[i] = (ph[i] + dt * 0.8f).coerceAtMost(1f)
                if (v[i] == 0f && rnd.nextFloat() < dt * 0.06f) v[i] = (40f + rnd.nextFloat() * 90f) * s
                if (v[i] > 0f) { y[i] += v[i] * dt; x[i] += sin(time * 3f + i) * 4f * s * dt; if (rnd.nextFloat() < dt * 0.5f) v[i] = 0f }
                ty[i] += (y[i] - ty[i]) * min(1f, dt * 0.35f)
                if (y[i] - a[i] > h) respawn(i, w, h, false)
            }
            "fire" -> {
                y[i] -= v[i] * dt; ph[i] += dt; b[i] += dt; x[i] += sin(ph[i] * 2.2f) * 18f * s * dt
                if (y[i] < h * 0.55f || b[i] > 5f) respawn(i, w, h, false)
            }
            "brook" -> {
                ph[i] += dt * v[i]; x[i] += 6f * s * dt
                if (ph[i] > PI.toFloat()) respawn(i, w, h, false)
            }
            "wind" -> { x[i] += v[i] * dt; if (x[i] > w + a[i]) respawn(i, w, h, false) }
            "snow" -> {
                y[i] += v[i] * dt; ph[i] += dt * 0.9f; x[i] += sin(ph[i]) * 14f * s * dt
                if (y[i] > h + 10f) respawn(i, w, h, false)
            }
        }
    }

    override fun render(c: Canvas) {
        val k = kind ?: return
        val w = width.toFloat(); val h = height.toFloat()
        when (k) {
            "rain" -> for (i in 0 until count) {
                val f = ph[i]
                if (ty[i] < y[i] - a[i]) { // the wet trail a sliding drop leaves
                    stroke.color = Color.argb((38 * f).toInt(), 200, 215, 235); stroke.strokeWidth = a[i] * 0.55f
                    c.drawLine(x[i], ty[i], x[i], y[i] - a[i] * 0.5f, stroke)
                }
                p.color = Color.argb((46 * f).toInt(), 205, 220, 240); c.drawCircle(x[i], y[i], a[i], p)
                stroke.color = Color.argb((60 * f).toInt(), 16, 20, 36); stroke.strokeWidth = a[i] * 0.22f
                c.drawArc(x[i] - a[i], y[i] - a[i], x[i] + a[i], y[i] + a[i], 20f, 140f, false, stroke)
                p.color = Color.argb((150 * f).toInt(), 255, 255, 255)
                c.drawCircle(x[i] - a[i] * 0.35f, y[i] - a[i] * 0.38f, a[i] * 0.28f, p)
            }
            "fire" -> {
                val f1 = 0.72f + 0.28f * wob(time * 1.3f, 1f)
                val f2 = 0.6f + 0.4f * wob(time * 2.1f, 4f)
                p.shader = glowLow; p.alpha = (255 * f1 * min(1f, amount)).toInt(); c.drawRect(0f, h * 0.7f, w, h, p)
                p.shader = glowHigh; p.alpha = (255 * f2 * min(1f, amount)).toInt(); c.drawRect(0f, h * 0.8f, w, h, p)
                p.shader = null; p.alpha = 255
                for (i in 0 until count) {
                    val life = (b[i] / 4f).coerceIn(0f, 1f)
                    val al = ((1f - life) * 230).toInt()
                    p.color = if (life < 0.35f) Color.argb(al, 255, 214, 110) else if (life < 0.7f) Color.argb(al, 250, 140, 50) else Color.argb(al, 210, 70, 40)
                    c.drawCircle(x[i], y[i], a[i] * (1f - life * 0.5f), p)
                }
            }
            "brook" -> for (i in 0 until count) {
                val al = sin(ph[i]).let { it * it }
                stroke.color = Color.argb((150 * al).toInt(), 250, 244, 228); stroke.strokeWidth = 2.2f * s
                c.drawLine(x[i] - a[i] / 2, y[i], x[i] + a[i] / 2, y[i], stroke)
            }
            "wind" -> blob?.let { bm ->
                for (i in 0 until count) {
                    bmpPaint.alpha = (ph[i] * min(1.3f, amount)).toInt().coerceIn(0, 255)
                    r.set(x[i] - a[i] / 2, y[i] - b[i] / 2, x[i] + a[i] / 2, y[i] + b[i] / 2)
                    c.drawBitmap(bm, null, r, bmpPaint)
                }
            }
            "snow" -> {
                frost?.let { bmpPaint.alpha = (255 * min(1f, time / 25f)).toInt(); r.set(0f, 0f, w, h); c.drawBitmap(it, null, r, bmpPaint) }
                for (i in 0 until count) {
                    p.color = Color.argb(if (a[i] > 3.5f * s) 170 else 215, 250, 252, 255)
                    c.drawCircle(x[i], y[i], a[i], p)
                }
            }
        }
    }

    /** 96×48 soft white blob, stretched for the mist veils. */
    private fun softBlob(): Bitmap {
        val bm = Bitmap.createBitmap(96, 48, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val g = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(48f, 24f, 48f, intArrayOf(Color.argb(255, 236, 232, 240), Color.argb(110, 236, 232, 240), Color.argb(0, 236, 232, 240)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        c.scale(1f, 0.5f, 48f, 24f); c.drawCircle(48f, 24f, 48f, g)
        return bm
    }

    /** Icy rim with a few crystal branches, drawn once at quarter size. */
    private fun frostEdge(w: Int, h: Int): Bitmap? {
        if (w <= 0 || h <= 0) return null
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val rad = max(w, h) * 0.62f
        val g = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w / 2f, h / 2f, rad, intArrayOf(0, 0, Color.argb(120, 214, 232, 250)), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), g)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f; color = Color.argb(150, 235, 245, 255) }
        val rr = Random(7)
        fun branch(x0: Float, y0: Float, ang: Double, len: Float, depth: Int) {
            if (depth == 0 || len < 2f) return
            val x1 = x0 + (kotlin.math.cos(ang) * len).toFloat(); val y1 = y0 + (sin(ang) * len).toFloat()
            c.drawLine(x0, y0, x1, y1, line)
            branch(x1, y1, ang + 0.6, len * 0.62f, depth - 1)
            branch(x1, y1, ang - 0.6, len * 0.62f, depth - 1)
            branch(x1, y1, ang + rr.nextDouble(-0.2, 0.2), len * 0.7f, depth - 1)
        }
        repeat(34) {
            val side = rr.nextInt(4)
            val (x0, y0, ang) = when (side) {
                0 -> Triple(rr.nextFloat() * w, 0f, PI / 2)
                1 -> Triple(rr.nextFloat() * w, h.toFloat(), -PI / 2)
                2 -> Triple(0f, rr.nextFloat() * h, 0.0)
                else -> Triple(w.toFloat(), rr.nextFloat() * h, PI)
            }
            branch(x0, y0, ang + rr.nextDouble(-0.5, 0.5), 5f + rr.nextFloat() * 6f, 4)
        }
        return bm
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        blob?.recycle(); blob = null; frost?.recycle(); frost = null
    }

    companion object {
        /** Which effect belongs to the running sound (null = none). */
        fun kindNow(ctx: Context, forRest: Boolean): String? {
            if (!Cfg.b(ctx, if (forRest) "fx_rest" else "fx_home")) return null
            val k = SoundService.current ?: return null
            return k.takeIf { Cfg.b(ctx, "fx_$it") }
        }

        /** Effect of the real weather outside (rain, snow, fog), used while no sound plays. */
        /** Test hook (adb extra "wxfx"): pretend the weather is rain/snow/fog. */
        @Volatile var testWeather: String? = null

        fun weatherKind(ctx: Context, forRest: Boolean): String? {
            testWeather?.let { return it.takeIf { k -> k != "none" } }
            if (!Cfg.b(ctx, "fx_weather") || !Cfg.b(ctx, if (forRest) "fx_rest" else "fx_home")) return null
            val w = Weather.cached(ctx) ?: return null
            if (System.currentTimeMillis() - w.at > 3 * 3600_000L) return null
            return when (Weather.kind(w.code, w.day)) {
                Weather.Kind.DRIZZLE, Weather.Kind.RAIN, Weather.Kind.THUNDER -> "rain"
                Weather.Kind.SNOW -> "snow"
                Weather.Kind.FOG -> "wind"
                else -> null
            }?.takeIf { Cfg.b(ctx, "fx_$it") }
        }

        /** Sets the effect of a view: the sound's effect, else the weather's (quieter). */
        fun update(v: FxView, ctx: Context, forRest: Boolean) {
            val s = kindNow(ctx, forRest)
            if (s != null) { v.subtle = false; v.kind = s; return }
            val w = if (SoundService.current == null) weatherKind(ctx, forRest) else null
            v.subtle = w != null; v.kind = w
        }
    }
}
