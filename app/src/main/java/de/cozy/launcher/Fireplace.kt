package de.cozy.launcher

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * A small decorative fireplace in a woodcut style: flat colours, dark outlines, hatching.
 * Everything is vector drawing (no video, no large bitmaps); only the flames, glow, embers
 * and sparks change from frame to frame. The fire can burn down to embers after a while.
 */
class FireplaceView(ctx: Context, private val inDream: Boolean = false) : Animated(ctx) {

    private val ink = Color.rgb(26, 16, 14)
    private val rnd = Random(SystemClock.uptimeMillis())
    private val serif = try { Typeface.createFromAsset(ctx.assets, "fonts/shippori_mincho.ttf") } catch (_: Exception) { Typeface.SERIF }
    private val light = try { Typeface.createFromAsset(ctx.assets, "fonts/zen_maru_light.ttf") } catch (_: Exception) { Typeface.SANS_SERIF }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND; color = ink }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER }

    // static shapes, built once per size
    private var s = 1f; private var ox = 0f; private var oy = 0f
    private val wallHatch = Path(); private val stonesA = Path(); private val stonesB = Path(); private val stonesC = Path()
    private val stoneLines = Path(); private val opening = Path(); private val backBricks = Path()
    private val mantel = RectF(); private val mantelGrain = Path(); private val brackets = Path()
    private val hearth = RectF(); private val floorLines = Path()
    private val logBack = Path(); private val logFront1 = Path(); private val logFront2 = Path(); private val logRings = Path(); private val logBark = Path()
    private val vase = Path(); private val twigs = Path()
    private var wallShader: Shader? = null
    private var roomGlow: Shader? = null
    private var boxGlow: Shader? = null
    private val flame = Path()

    // sparks
    private val sx = FloatArray(10); private val sy = FloatArray(10); private val sv = FloatArray(10); private val sl = FloatArray(10)

    private val showClock = Cfg.b(ctx, "kamin_clock")
    private val glowK = when (Cfg.s(ctx, "kamin_glow")) { "light" -> 0.6f; "strong" -> 1.35f; else -> 1f }
    private val startedAt = System.currentTimeMillis()
    /** When the fire starts burning down (0 = never). */
    var outAt = 0L

    init { fps = if (Cfg.b(ctx, "fx_eco")) 10 else 15 }

    private fun X(v: Float) = ox + v * s
    private fun Y(v: Float) = oy + v * s

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        s = min(w / 1920f, h / 1080f); ox = (w - 1920f * s) / 2f; oy = (h - 1080f * s) / 2f
        val r = Random(11)
        wallShader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.rgb(52, 34, 30), Color.rgb(24, 16, 16), Shader.TileMode.CLAMP)
        roomGlow = RadialGradient(X(960f), Y(760f), 1000f * s,
            intArrayOf(Color.argb(150, 255, 150, 70), Color.argb(60, 240, 110, 50), Color.argb(0, 240, 110, 50)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        boxGlow = RadialGradient(X(960f), Y(830f), 330f * s,
            intArrayOf(Color.argb(230, 255, 170, 80), Color.argb(120, 200, 70, 30), Color.argb(0, 120, 30, 20)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)

        // woodcut hatching on the wall
        wallHatch.reset()
        var yy = 30f
        while (yy < 1080f) {
            var xx = r.nextFloat() * 60f
            while (xx < 1920f) {
                val len = 40f + r.nextFloat() * 120f
                if (!(xx + len > 520f && xx < 1400f && yy > 280f)) { wallHatch.moveTo(X(xx), Y(yy)); wallHatch.lineTo(X(xx + len), Y(yy + r.nextFloat() * 3f - 1.5f)) }
                xx += len + 30f + r.nextFloat() * 90f
            }
            yy += 26f + r.nextFloat() * 10f
        }

        // stone surround: irregular rounded stones around the opening
        listOf(stonesA, stonesB, stonesC, stoneLines, opening, backBricks).forEach { it.reset() }
        val left = 560f; val right = 1360f; val top = 345f; val bottom = 880f
        val oL = 730f; val oR = 1190f; val oT = 560f
        var row = 0; yy = top
        while (yy < bottom) {
            val hgt = 52f + r.nextFloat() * 22f
            var xx = left - (if (row % 2 == 0) 0f else 40f)
            while (xx < right) {
                val wd = 80f + r.nextFloat() * 70f
                val x0 = maxOf(xx, left); val x1 = minOf(xx + wd, right); val y1 = minOf(yy + hgt, bottom)
                val inOpening = x1 > oL + 4 && x0 < oR - 4 && y1 > oT - 30f
                if (!inOpening && x1 - x0 > 20f) {
                    val rect = RectF(X(x0 + 3f), Y(yy + 3f), X(x1 - 3f), Y(y1 - 3f))
                    val rad = (10f + r.nextFloat() * 10f) * s
                    when (r.nextInt(3)) { 0 -> stonesA; 1 -> stonesB; else -> stonesC }.addRoundRect(rect, rad, rad, Path.Direction.CW)
                    stoneLines.addRoundRect(rect, rad, rad, Path.Direction.CW)
                    if (r.nextFloat() < 0.5f) { // chisel marks
                        val cx = rect.left + rect.width() * (0.25f + r.nextFloat() * 0.5f); val cy = rect.top + rect.height() * 0.4f
                        stoneLines.moveTo(cx, cy); stoneLines.lineTo(cx + 14f * s, cy + 6f * s)
                    }
                }
                xx += wd
            }
            yy += hgt; row++
        }
        // arched opening
        opening.moveTo(X(oL), Y(bottom)); opening.lineTo(X(oL), Y(oT + 40f))
        opening.quadTo(X(960f), Y(oT - 70f), X(oR), Y(oT + 40f)); opening.lineTo(X(oR), Y(bottom)); opening.close()
        yy = oT; row = 0
        while (yy < bottom) { // soot-dark bricks inside
            backBricks.moveTo(X(oL + 20f), Y(yy)); backBricks.lineTo(X(oR - 20f), Y(yy))
            var xx = oL + (if (row % 2 == 0) 40f else 80f)
            while (xx < oR - 20f) { backBricks.moveTo(X(xx), Y(yy)); backBricks.lineTo(X(xx), Y(yy + 36f)); xx += 90f }
            yy += 36f; row++
        }

        // mantel beam with grain, two brackets
        mantel.set(X(500f), Y(290f), X(1420f), Y(345f))
        mantelGrain.reset()
        repeat(7) { i ->
            val gy = 298f + i * 6.5f
            mantelGrain.moveTo(X(512f + r.nextFloat() * 40f), Y(gy))
            mantelGrain.cubicTo(X(800f), Y(gy + r.nextFloat() * 6f - 3f), X(1100f), Y(gy + r.nextFloat() * 6f - 3f), X(1400f - r.nextFloat() * 40f), Y(gy))
        }
        mantelGrain.addOval(RectF(X(700f), Y(305f), X(760f), Y(325f)), Path.Direction.CW)
        brackets.reset()
        for (bx in listOf(560f, 1320f)) {
            brackets.moveTo(X(bx), Y(345f)); brackets.lineTo(X(bx + 40f), Y(345f)); brackets.lineTo(X(bx + 40f), Y(368f))
            brackets.quadTo(X(bx + 20f), Y(372f), X(bx), Y(395f)); brackets.close()
        }

        hearth.set(X(470f), Y(880f), X(1450f), Y(935f))
        floorLines.reset()
        yy = 950f
        while (yy < 1090f) { floorLines.moveTo(X(-200f), Y(yy)); floorLines.lineTo(X(2120f), Y(yy)); yy += 28f + (yy - 950f) * 0.25f }
        var fx = -200f
        while (fx < 2120f) { val y0 = 950f + r.nextInt(4) * 28f; floorLines.moveTo(X(fx), Y(y0)); floorLines.lineTo(X(fx + 6f), Y(y0 + 28f)); fx += 140f + r.nextFloat() * 120f }

        // logs: back log, two front logs crossed, end rings
        fun log(p: Path, x0: Float, y0: Float, x1: Float, y1: Float, th: Float) {
            p.reset()
            val dx = x1 - x0; val dy = y1 - y0; val l = kotlin.math.sqrt(dx * dx + dy * dy); val nx = -dy / l * th / 2; val ny = dx / l * th / 2
            p.moveTo(X(x0 + nx), Y(y0 + ny)); p.lineTo(X(x1 + nx), Y(y1 + ny))
            p.quadTo(X(x1 + dx / l * th * 0.3f), Y(y1 + dy / l * th * 0.3f), X(x1 - nx), Y(y1 - ny))
            p.lineTo(X(x0 - nx), Y(y0 - ny)); p.close()
        }
        log(logBack, 780f, 842f, 1140f, 832f, 48f)
        log(logFront1, 770f, 872f, 1060f, 852f, 44f)
        log(logFront2, 900f, 858f, 1160f, 876f, 42f)
        logRings.reset(); logBark.reset()
        for ((cx, cy, rr) in listOf(Triple(770f, 872f, 22f), Triple(1160f, 876f, 21f))) {
            logRings.addOval(RectF(X(cx - rr * 0.75f), Y(cy - rr), X(cx + rr * 0.75f), Y(cy + rr)), Path.Direction.CW)
            logRings.addOval(RectF(X(cx - rr * 0.45f), Y(cy - rr * 0.6f), X(cx + rr * 0.45f), Y(cy + rr * 0.6f)), Path.Direction.CW)
            logRings.addOval(RectF(X(cx - rr * 0.18f), Y(cy - rr * 0.25f), X(cx + rr * 0.18f), Y(cy + rr * 0.25f)), Path.Direction.CW)
        }
        repeat(9) { i ->
            val bx = 820f + i * 36f
            logBark.moveTo(X(bx), Y(858f + (i % 3) * 4f)); logBark.lineTo(X(bx + 22f), Y(856f + (i % 3) * 4f))
        }

        // vase with twigs on the mantel
        vase.reset(); twigs.reset()
        vase.moveTo(X(1240f), Y(290f)); vase.quadTo(X(1226f), Y(250f), X(1244f), Y(228f)); vase.lineTo(X(1272f), Y(228f))
        vase.quadTo(X(1290f), Y(250f), X(1276f), Y(290f)); vase.close()
        twigs.moveTo(X(1258f), Y(230f)); twigs.quadTo(X(1250f), Y(170f), X(1218f), Y(120f))
        twigs.moveTo(X(1258f), Y(230f)); twigs.quadTo(X(1275f), Y(160f), X(1310f), Y(118f))
        twigs.moveTo(X(1236f), Y(160f)); twigs.lineTo(X(1214f), Y(150f))
        twigs.moveTo(X(1281f), Y(158f)); twigs.lineTo(X(1302f), Y(146f))

        for (i in sx.indices) { sx[i] = 960f; sy[i] = 2000f; sl[i] = 99f }
    }

    /** 1 = full fire; drops to embers within 3 minutes after outAt. */
    private fun intensity(): Float {
        if (outAt <= 0L) return 1f
        val t = System.currentTimeMillis() - outAt
        return if (t <= 0) 1f else (1f - t / 180_000f).coerceIn(0.18f, 1f)
    }

    private fun nightDim(): Float {
        if (Cfg.s(context, "dim") == "off" || !Cfg.b(context, "kamin_night")) return 0f
        val c = Calendar.getInstance()
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val from = Cfg.i(context, "dim_from") * 30; val to = Cfg.i(context, "dim_to") * 30
        return if (m >= from || m < to) 0.38f else 0f
    }

    private var bedCheck = 0f
    private var bedShownAt = -100f

    override fun step(dt: Float) {
        // bedtime: show the reminder and burn down (checked about once a second)
        bedCheck += dt
        if (bedCheck > 1f) {
            bedCheck = 0f
            if (!inDream && Bedtime.due(context)) { Bedtime.act(context); bedShownAt = time }
            val f = Bedtime.fireOutAt
            if (f > 0 && (outAt == 0L || f < outAt) && f > startedAt) outAt = f
        }
        val k = intensity()
        for (i in sx.indices) {
            sl[i] += dt
            if (sl[i] > 2.6f) {
                if (rnd.nextFloat() < dt * 1.6f * k) { sx[i] = 860f + rnd.nextFloat() * 200f; sy[i] = 800f; sv[i] = 60f + rnd.nextFloat() * 80f; sl[i] = 0f }
                continue
            }
            sy[i] -= sv[i] * dt; sx[i] += sin(time * 3f + i) * 30f * dt
        }
    }

    override fun render(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val k = intensity()
        val flick = 0.78f + 0.22f * wob(time * 1.6f, 2f)

        fill.shader = wallShader; c.drawRect(0f, 0f, w, h, fill); fill.shader = null
        line.strokeWidth = 2f * s; line.color = Color.argb(70, 12, 8, 8); c.drawPath(wallHatch, line)

        // floor and hearth
        fill.color = Color.rgb(40, 26, 22); c.drawRect(0f, Y(940f), w, h, fill)
        line.color = Color.argb(150, 14, 9, 8); line.strokeWidth = 2.5f * s; c.drawPath(floorLines, line)

        // stone surround
        fill.color = Color.rgb(96, 82, 76); c.drawPath(stonesA, fill)
        fill.color = Color.rgb(84, 70, 66); c.drawPath(stonesB, fill)
        fill.color = Color.rgb(108, 92, 84); c.drawPath(stonesC, fill)
        line.color = ink; line.strokeWidth = 3.2f * s; c.drawPath(stoneLines, line)

        // firebox
        fill.color = Color.rgb(16, 10, 9); c.drawPath(opening, fill)
        fill.shader = boxGlow; fill.alpha = (255 * flick * k).toInt().coerceIn(0, 255)
        c.save(); c.clipPath(opening); c.drawRect(X(700f), Y(450f), X(1220f), Y(900f), fill)
        fill.shader = null; fill.alpha = 255
        line.color = Color.argb(160, 8, 4, 4); line.strokeWidth = 2.2f * s; c.drawPath(backBricks, line)

        // embers bed
        for (i in 0 until 7) {
            val e = 0.6f + 0.4f * wob(time * (1.1f + i * 0.13f), i * 1.7f)
            fill.color = Color.argb((200 * e * (0.4f + 0.6f * k)).toInt().coerceIn(0, 255), 255, (90 + 60 * e).toInt(), 30)
            val cx = 820f + i * 46f
            c.drawOval(X(cx - 30f), Y(866f), X(cx + 30f), Y(884f), fill)
        }
        // back log, flames, front logs
        fill.color = Color.rgb(78, 50, 34); c.drawPath(logBack, fill)
        line.color = ink; line.strokeWidth = 3f * s; c.drawPath(logBack, line)
        drawFlames(c, k)
        for (p in listOf(logFront1, logFront2)) { fill.color = Color.rgb(92, 60, 40); c.drawPath(p, fill); c.drawPath(p, line) }
        fill.color = Color.rgb(196, 160, 112); c.drawPath(logRings, fill)
        line.strokeWidth = 2f * s; c.drawPath(logRings, line); c.drawPath(logBark, line)
        c.restore()
        line.strokeWidth = 4f * s; c.drawPath(opening, line)

        // hearth slab
        fill.color = Color.rgb(74, 62, 58); c.drawRect(hearth, fill); line.strokeWidth = 3.2f * s; c.drawRect(hearth, line)

        // mantel
        fill.color = Color.rgb(104, 66, 38); c.drawRect(mantel, fill); c.drawPath(brackets, fill)
        line.strokeWidth = 3.2f * s; c.drawRect(mantel, line); c.drawPath(brackets, line)
        line.strokeWidth = 1.6f * s; line.color = Color.argb(150, 40, 22, 12); c.drawPath(mantelGrain, line)
        line.color = ink

        // decorations: vase with twigs, two candles
        fill.color = Color.rgb(150, 120, 96); c.drawPath(vase, fill); line.strokeWidth = 2.6f * s; c.drawPath(vase, line); c.drawPath(twigs, line)
        for ((cx, ch) in listOf(640f to 70f, 690f to 48f)) {
            fill.color = Color.rgb(236, 224, 200); c.drawRect(X(cx - 12f), Y(290f - ch), X(cx + 12f), Y(290f), fill)
            line.strokeWidth = 2.4f * s; c.drawRect(X(cx - 12f), Y(290f - ch), X(cx + 12f), Y(290f), line)
            val fw = wob(time * 2.4f, cx) * 2.5f
            fill.color = Color.argb(230, 255, 200, 90)
            c.drawOval(X(cx - 6f + fw), Y(290f - ch - 26f), X(cx + 6f + fw), Y(290f - ch - 4f), fill)
            fill.color = Color.argb((60 * flick).toInt(), 255, 190, 90)
            c.drawCircle(X(cx + fw), Y(290f - ch - 14f), 30f * s, fill)
        }

        // sparks
        for (i in sx.indices) if (sl[i] < 2.6f) {
            fill.color = Color.argb(((1f - sl[i] / 2.6f) * 230).toInt(), 255, 190, 90)
            c.drawCircle(X(sx[i]), Y(sy[i]), 2.4f * s, fill)
        }

        // warm light over the whole room
        fill.shader = roomGlow; fill.alpha = (255 * flick * glowK * (0.35f + 0.65f * k) * 0.8f).toInt().coerceIn(0, 255)
        c.drawRect(0f, 0f, w, h, fill); fill.shader = null; fill.alpha = 255

        if (showClock) {
            val now = Calendar.getInstance()
            txt.typeface = serif; txt.textSize = 64f * s; txt.color = Color.argb(225, 245, 232, 210)
            txt.setShadowLayer(8f * s, 0f, 2f * s, Color.argb(180, 10, 6, 4))
            c.drawText(SimpleDateFormat("HH:mm", Locale.GERMANY).format(now.time), X(960f), Y(255f), txt)
            txt.typeface = light; txt.textSize = 20f * s; txt.color = Color.argb(170, 245, 232, 210)
            c.drawText(SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(now.time), X(960f), Y(196f), txt)
        }
        if (!inDream && time < 6f) {
            txt.typeface = light; txt.textSize = 20f * s; txt.color = Color.argb((170 * (1f - time / 6f)).toInt().coerceIn(0, 255), 245, 232, 210)
            txt.clearShadowLayer(); c.drawText("炉 Kamin · Zurück beendet", X(960f), Y(1050f), txt)
        }
        if (time - bedShownAt < 25f) {
            val (jp, de) = Bedtime.text(context)
            val al = (minOf(1f, (time - bedShownAt) / 2f, (25f - (time - bedShownAt)) / 3f) * 230).toInt().coerceIn(0, 255)
            txt.clearShadowLayer(); txt.typeface = serif; txt.textSize = 40f * s; txt.color = Color.argb(al, 245, 232, 210)
            c.drawText(jp, X(960f), Y(1000f), txt)
            txt.typeface = light; txt.textSize = 22f * s; c.drawText(de, X(960f), Y(1040f), txt)
        }
        val dim = nightDim()
        if (dim > 0f) { fill.color = Color.argb((255 * dim).toInt(), 6, 3, 3); c.drawRect(0f, 0f, w, h, fill) }
    }

    /** Three layers of flame tongues (red, orange, yellow), each a few curves moved by smooth noise. */
    private fun drawFlames(c: Canvas, k: Float) {
        val colors = intArrayOf(Color.argb(235, 196, 62, 36), Color.argb(240, 238, 132, 44), Color.argb(245, 255, 212, 106))
        val counts = intArrayOf(6, 5, 4)
        val spans = floatArrayOf(330f, 270f, 190f)
        val heights = floatArrayOf(250f, 190f, 120f)
        val base = 852f
        for (L in 0..2) {
            flame.reset()
            val n = counts[L]
            for (i in 0 until n) {
                val seed = L * 10f + i * 2.3f
                val bx = 960f - spans[L] / 2 + spans[L] * (i + 0.5f) / n + wob(time * 0.6f, seed) * 8f
                val bw = spans[L] / n * 1.5f
                val hh = heights[L] * (0.62f + 0.38f * (0.5f + 0.5f * wob(time * 1.9f, seed + 1f))) * (if (i == 0 || i == n - 1) 0.7f else 1f) * k
                val tip = bx + wob(time * 2.3f, seed + 5f) * 26f
                flame.moveTo(X(bx - bw / 2), Y(base))
                flame.cubicTo(X(bx - bw / 2), Y(base - hh * 0.45f), X(tip - bw * 0.22f), Y(base - hh * 0.78f), X(tip), Y(base - hh))
                flame.cubicTo(X(tip + bw * 0.22f), Y(base - hh * 0.78f), X(bx + bw / 2), Y(base - hh * 0.45f), X(bx + bw / 2), Y(base))
                flame.close()
            }
            fill.color = colors[L]; c.drawPath(flame, fill)
            if (L == 0) { line.color = Color.argb(150, 70, 14, 8); line.strokeWidth = 2.4f * s; c.drawPath(flame, line); line.color = ink }
        }
    }
}

/** Full-screen fireplace. Crackling from the ambient sounds; can burn down after a while. Back ends it. */
class FireplaceActivity : Activity() {
    private var startedSound = false
    private lateinit var view: FireplaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        view = FireplaceView(this)
        setContentView(view)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val off = Cfg.s(this, "kamin_off").toIntOrNull() ?: 0
        val timerEnd = CozyTimer.end(this)
        view.outAt = listOfNotNull(
            if (off > 0) System.currentTimeMillis() + off * 60_000L else null,
            if (timerEnd > 0) timerEnd else null
        ).minOrNull() ?: 0L
        if (view.outAt > 0) {
            // after burning down, the screen may sleep again
            view.postDelayed({ window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) },
                view.outAt - System.currentTimeMillis() + 180_000L)
        }
    }

    override fun onResume() {
        super.onResume()
        if (Cfg.b(this, "kamin_sound") && SoundService.current != "fire") {
            val min = if (view.outAt > 0) (((view.outAt - System.currentTimeMillis()) / 60_000L) + 3).toInt().coerceAtLeast(1) else 0
            SoundService.play(this, "fire", min); startedSound = true
        }
    }

    override fun onPause() {
        super.onPause()
        if (startedSound) { SoundService.stop(this); startedSound = false }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) { finish(); return true }
        return super.onKeyDown(keyCode, event)
    }
}
