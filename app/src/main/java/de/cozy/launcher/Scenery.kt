package de.cozy.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * One own flat, woodblock-style scene (Mount Fuji by a lake) in eight seasonal variants,
 * following eight sections of the Japanese solar calendar. Drawn once into a
 * half-resolution bitmap; only the current variant is ever rendered (saves RAM).
 * The clock block (top centre) and the app grid (x 438..1482, y 560..888) stay on calm areas.
 */
object Scenery {
    /** Visible width in design units (height is always 1080); DX centres the 1920 composition. */
    private var W = 1920f
    private var DX = 0f
    private const val H = 1080f
    private const val HORIZON = 900f

    class Period(
        val kanji: String, val romaji: String, val line: String, val accent: Int,
        val sky: List<String>, val light: String, val lightX: Float, val lightY: Float, val lightR: Float,
        val fujiBody: String, val snow: String, val cap: Float,
        val farHills: Int, val nearHills: Int, val lakeTop: String, val lakeBottom: String, val streak: Int
    )

    private fun c(s: String) = Color.parseColor(s)
    private fun a(alpha: Int, s: String): Int { val k = c(s); return Color.argb(alpha, Color.red(k), Color.green(k), Color.blue(k)) }

    val PERIODS = listOf(
        Period("立春", "Risshun", "Frühlingsbeginn · Die Pflaumen blühen", c("#E9B7C9"),
            listOf("#4C5C8A", "#8FA0C4", "#C9C6DA", "#F0DCD8"), "#FFF2E8", 330f, 640f, 70f,
            "#5E6890", "#F5F5F9", 190f, a(150, "#7882A5"), a(205, "#60688C"), "#A9AFCB", "#4F5A86", a(90, "#FFF2E8")),
        Period("春分", "Shunbun", "Kirschblüte · Alles beginnt leise", c("#F2B8C6"),
            listOf("#4E5A8C", "#8F86B0", "#D9A9BC", "#F4D2CF"), "#FBE3DA", 330f, 650f, 80f,
            "#6A6E9C", "#F7EEF0", 130f, a(150, "#78709A"), a(205, "#68608A"), "#B7A0BE", "#5B5F8C", a(90, "#FBE3DA")),
        Period("立夏", "Rikka", "Sommerbeginn · Frisches Grün im Regen", c("#A8D0B4"),
            listOf("#3F5A6E", "#6F8E8C", "#A9C2AE", "#DCE6D2"), "#F2F0DC", 330f, 620f, 60f,
            "#4F6A78", "#EEF2F0", 80f, a(160, "#50786A"), a(215, "#3E6456"), "#8FAFAA", "#34505A", a(80, "#F2F0DC")),
        Period("夏至", "Geshi", "Hochsommer · Lange Abende, leichte Gedanken", c("#8FD0C4"),
            listOf("#3A3864", "#7A5A7E", "#D77E6E", "#F4B784"), "#FFD8A8", 320f, 690f, 95f,
            "#4A3F66", "#F1DDD6", 38f, a(170, "#4A4662"), a(220, "#36404A"), "#B87A72", "#3A3254", a(100, "#FFD8A8")),
        Period("立秋", "Risshū", "Herbstbeginn · Der Mond wird groß", c("#E2C48A"),
            listOf("#232A4C", "#4A4670", "#8E6E86", "#D2A27E"), "#F6EBCB", 360f, 330f, 115f,
            "#3A3A5E", "#E4DCD8", 30f, a(170, "#4A4468"), a(225, "#2E2C48"), "#7E6A80", "#262A4A", a(110, "#F6EBCB")),
        Period("秋分", "Shūbun", "Ahornzeit · Die Tage werden ruhiger", c("#EBA06A"),
            listOf("#3C3456", "#7A5672", "#C9806A", "#EDB774"), "#FFE0A6", 380f, 690f, 85f,
            "#4D3F5E", "#F3E3D6", 62f, a(160, "#6E5468"), a(210, "#5C4256"), "#B38272", "#4B3D5C", a(100, "#FFD696")),
        Period("立冬", "Rittō", "Winterbeginn · Kahle Zweige, klare Luft", c("#B8B0D8"),
            listOf("#2E3456", "#56577E", "#8C86A8", "#C9B8C8"), "#EDE0E6", 330f, 650f, 70f,
            "#45496E", "#EEEDF4", 150f, a(150, "#6A6890"), a(205, "#525278"), "#8C86A8", "#353A5E", a(80, "#EDE0E6")),
        Period("冬至", "Tōji", "Mittwinter · Zeit, langsam zu werden", c("#E8B9A0"),
            listOf("#262B47", "#4A4466", "#9A7488", "#D9A894"), "#F3CDB4", 330f, 640f, 92f,
            "#3B3D5E", "#EEE6E0", 205f, a(150, "#5E5373"), a(200, "#5E5373"), "#8C6E86", "#3A3857", a(90, "#F3CDB4"))
    )

    /** UI accent per section (focus frame, pill dots), matching the mockup. */
    val ACCENTS = listOf("#D98BA6", "#F2A7BB", "#9CCB9A", "#F4B97A", "#D7B98E", "#E8923A", "#B8B0D8", "#BFD6EC").map { c(it) }

    /** Index of the current section (dates fixed, ±1 day is fine). */
    fun periodFor(now: Calendar = Calendar.getInstance()): Int {
        val md = (now.get(Calendar.MONTH) + 1) * 100 + now.get(Calendar.DAY_OF_MONTH)
        return when {
            md in 204..319 -> 0
            md in 320..504 -> 1
            md in 505..620 -> 2
            md in 621..806 -> 3
            md in 807..922 -> 4
            md in 923..1106 -> 5
            md in 1107..1220 -> 6
            else -> 7
        }
    }

    fun render(index: Int, outW: Int, outH: Int): Bitmap {
        val per = PERIODS[index.coerceIn(0, 7)]
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val s = outH / H
        W = outW / s
        DX = (W - 1920f) / 2f
        cv.scale(s, s)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Sky and light (sun or moon)
        p.shader = LinearGradient(0f, 0f, 0f, HORIZON, per.sky.map { c(it) }.toIntArray(),
            floatArrayOf(0f, 0.42f, 0.75f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, HORIZON + 2f, p); p.shader = null
        if (index == 4 || index == 7) stars(cv, p, if (index == 4) 70 else 40, 3)
        cv.save(); cv.translate(DX, 0f)
        glow(cv, p, per.lightX, per.lightY, per.lightR * 3.6f, a(120, per.light))
        p.color = c(per.light); cv.drawCircle(per.lightX, per.lightY, per.lightR, p)

        // Cloud bands (softer and wider in spring and in the rainy early summer)
        val bandA = when (index) { 1 -> 70; 2 -> 80; else -> 46 }
        band(cv, p, 120f, 520f, 640f, bandA); band(cv, p, 260f, 562f, 720f, bandA - 6); band(cv, p, 1180f, 330f, 640f, bandA - 6)

        cv.restore()
        hills(cv, p, 800f, per.farHills, 0)
        cv.save(); cv.translate(DX, 0f)
        val fuji = fuji(cv, p, 1600f, 470f, HORIZON, 560f, per.fujiBody, per.snow, per.cap)
        cv.restore()
        if (index == 2 || index == 6) mist(cv, p, 760f, if (index == 2) 70 else 55)
        hills(cv, p, 860f, per.nearHills, 1)

        // Lake with reflection and light streaks
        p.shader = LinearGradient(0f, HORIZON, 0f, H, c(per.lakeTop), c(per.lakeBottom), Shader.TileMode.CLAMP)
        cv.drawRect(0f, HORIZON, W, H, p); p.shader = null
        cv.save(); cv.clipRect(0f, HORIZON, W, H); cv.translate(DX, 0f); cv.scale(1f, -0.55f, 0f, HORIZON)
        p.color = a(70, per.fujiBody); cv.drawPath(fuji, p); cv.restore()
        cv.save(); cv.translate(DX, 0f)
        p.color = per.streak
        cv.drawRoundRect(per.lightX - 130f, 935f, per.lightX + 140f, 941f, 3f, 3f, p)
        cv.drawRoundRect(per.lightX - 70f, 968f, per.lightX + 90f, 973f, 3f, 3f, p)
        p.color = Color.argb(55, 245, 239, 230)
        cv.drawRoundRect(900f, 1010f, 1240f, 1015f, 3f, 3f, p)
        cv.drawRoundRect(1420f, 950f, 1700f, 955f, 3f, 3f, p)
        cv.restore()

        // Seasonal details
        when (index) {
            0 -> { umeBranch(cv, p, true); right(cv) { umeBranch(cv, p, false) } }
            1 -> { sakuraBranch(cv, p, true, 1); right(cv) { sakuraBranch(cv, p, false, 2) }; petals(cv, p, 45, 3) }
            2 -> { hydrangea(cv, p, 150f, 880f, 4); right(cv) { hydrangea(cv, p, 1790f, 880f, 5) }; rain(cv, p) }
            3 -> { fireflies(cv, p, 50, 6) }
            4 -> { susuki(cv, p, 30f, 7); right(cv) { susuki(cv, p, 1640f, 8) } }
            5 -> { mapleBranch(cv, p, true, 9); right(cv) { mapleBranch(cv, p, false, 10) }; leavesOnWater(cv, p, 11) }
            6 -> { bareBranch(cv, p, true); right(cv) { bareBranch(cv, p, false) }; cv.save(); cv.translate(DX, 0f); birds(cv, p); cv.restore() }
            7 -> { right(cv) { pineBranch(cv, p) }; snowfall(cv, p, 170, 12) }
        }

        // Soft dark overlay for legibility (darker at the top for the clock)
        p.shader = LinearGradient(0f, 0f, 0f, H,
            intArrayOf(Color.argb(100, 28, 32, 54), Color.argb(35, 28, 32, 54), Color.argb(80, 28, 32, 54)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p); p.shader = null
        return bmp
    }

    // ------------------------------------------------------------------ helpers

    /** Draws an element anchored to the right screen edge (designed for x up to 1920). */
    private inline fun right(cv: Canvas, block: () -> Unit) {
        cv.save(); cv.translate(W - 1920f, 0f); block(); cv.restore()
    }

    private fun glow(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, color: Int) {
        p.shader = RadialGradient(x, y, r, intArrayOf(color, color and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, r, p); p.shader = null
    }

    private fun band(cv: Canvas, p: Paint, x: Float, y: Float, w: Float, alpha: Int) {
        p.color = Color.argb(alpha, 245, 239, 230); cv.drawRoundRect(x, y, x + w, y + 12f, 6f, 6f, p)
    }

    private fun mist(cv: Canvas, p: Paint, y: Float, alpha: Int) {
        p.shader = LinearGradient(0f, y - 60f, 0f, y + 80f,
            intArrayOf(Color.argb(0, 240, 240, 244), Color.argb(alpha, 240, 240, 244), Color.argb(0, 240, 240, 244)),
            null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, y - 60f, W, y + 80f, p); p.shader = null
    }

    private fun hills(cv: Canvas, p: Paint, y: Float, color: Int, variant: Int) {
        p.color = color
        cv.save(); cv.scale(W / 1920f, 1f)
        cv.drawPath(Path().apply {
            moveTo(0f, y)
            if (variant == 0) {
                cubicTo(240f, y - 70f, 420f, y - 40f, 620f, y - 10f)
                cubicTo(820f, y + 20f, 980f, y - 40f, 1180f, y - 20f)
                cubicTo(1380f, y, 1700f, y - 40f, 1920f, y - 10f)
            } else {
                cubicTo(200f, y - 40f, 380f, y - 30f, 560f, y + 2f)
                cubicTo(760f, y + 36f, 900f, y - 10f, 1100f, y + 10f)
                cubicTo(1350f, y + 30f, 1650f, y - 30f, 1920f, y)
            }
            lineTo(1920f, HORIZON + 2f); lineTo(0f, HORIZON + 2f); close()
        }, p)
        cv.restore()
    }

    /** Mount Fuji with a jagged snow cap; returns its outline for the reflection. */
    private fun fuji(cv: Canvas, p: Paint, px: Float, py: Float, base: Float, half: Float,
                     body: String, snowCol: String, capDepth: Float): Path {
        val plateau = half * 0.13f
        val path = Path().apply {
            moveTo(px - half, base)
            cubicTo(px - half * 0.55f, base - (base - py) * 0.35f, px - half * 0.25f, py + (base - py) * 0.2f, px - plateau, py + 8f)
            lineTo(px + plateau, py + 8f)
            cubicTo(px + half * 0.25f, py + (base - py) * 0.2f, px + half * 0.55f, base - (base - py) * 0.35f, px + half, base)
            close()
        }
        p.color = c(body); cv.drawPath(path, p)
        val capY = py + capDepth
        val jag = (capDepth * 0.18f).coerceIn(8f, 30f)
        val clip = Path().apply {
            moveTo(px - half, py - 20f); lineTo(px + half, py - 20f); lineTo(px + half, capY)
            var x = px + half; var up = true
            while (x > px - half) { x -= 26f; lineTo(x, if (up) capY - jag else capY + jag * 0.3f); up = !up }
            close()
        }
        cv.save(); cv.clipPath(clip); p.color = c(snowCol); cv.drawPath(path, p); cv.restore()
        return path
    }

    private fun stroke(cv: Canvas, p: Paint, color: Int, width: Float, path: Path) {
        p.style = Paint.Style.STROKE; p.strokeWidth = width; p.strokeCap = Paint.Cap.ROUND; p.color = color
        cv.drawPath(path, p); p.style = Paint.Style.FILL
    }

    private fun stars(cv: Canvas, p: Paint, n: Int, seed: Int) {
        val rnd = Random(seed)
        repeat(n) {
            p.color = Color.argb(60 + rnd.nextInt(110), 245, 239, 230)
            cv.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * 520f, 1.2f + rnd.nextFloat() * 1.8f, p)
        }
    }

    private fun dots(cv: Canvas, p: Paint, cx: Float, cy: Float, spread: Float, n: Int, colors: IntArray, rMin: Float, rVar: Float, rnd: Random) {
        repeat(n) {
            p.color = colors[rnd.nextInt(colors.size)]
            cv.drawCircle(cx + (rnd.nextFloat() - 0.5f) * spread * 2, cy + (rnd.nextFloat() - 0.5f) * spread, rMin + rnd.nextFloat() * rVar, p)
        }
    }

    private val wood = Color.argb(225, 56, 42, 58)

    private fun umeBranch(cv: Canvas, p: Paint, left: Boolean) {
        val rnd = Random(if (left) 21 else 22)
        val ume = intArrayOf(c("#FFFFFF"), c("#F7E3EA"), c("#E9B7C9"), c("#D98BA8"))
        val spots = if (left) {
            stroke(cv, p, wood, 11f, Path().apply { moveTo(-20f, 120f); lineTo(140f, 90f); lineTo(230f, 140f); lineTo(380f, 110f); lineTo(470f, 170f) })
            stroke(cv, p, wood, 6f, Path().apply { moveTo(230f, 140f); lineTo(260f, 230f); lineTo(330f, 270f) })
            listOf(140f to 90f, 230f to 140f, 380f to 110f, 470f to 170f, 300f to 125f, 260f to 230f, 330f to 270f)
        } else {
            stroke(cv, p, wood, 9f, Path().apply { moveTo(1940f, 70f); lineTo(1800f, 110f); lineTo(1720f, 90f); lineTo(1650f, 140f) })
            listOf(1800f to 110f, 1720f to 90f, 1650f to 140f)
        }
        for ((x, y) in spots) dots(cv, p, x, y, 26f, 6, ume, 7f, 6f, rnd)
    }

    private fun sakuraBranch(cv: Canvas, p: Paint, left: Boolean, seed: Int) {
        val rnd = Random(seed)
        val path = if (left) Path().apply { moveTo(-20f, 60f); cubicTo(160f, 90f, 300f, 60f, 470f, 150f); moveTo(200f, 85f); quadTo(260f, 180f, 240f, 260f) }
        else Path().apply { moveTo(1940f, 200f); cubicTo(1800f, 190f, 1720f, 150f, 1640f, 80f) }
        stroke(cv, p, wood, 10f, path)
        val pinks = intArrayOf(c("#F6CFD8"), c("#EFB5C4"), c("#FBE4EA"), c("#E9A3B6"))
        val spots = if (left) listOf(470f to 150f, 380f to 100f, 300f to 75f, 240f to 260f, 230f to 180f, 120f to 80f)
        else listOf(1640f to 80f, 1700f to 130f, 1790f to 175f, 1870f to 195f)
        spots.forEach { (x, y) -> dots(cv, p, x, y, 45f, 14, pinks, 9f, 12f, rnd) }
    }

    private fun petals(cv: Canvas, p: Paint, n: Int, seed: Int) {
        val rnd = Random(seed)
        repeat(n) {
            val x = rnd.nextFloat() * W; val y = rnd.nextFloat() * H
            if ((x - DX) in 380f..1540f && y in 80f..900f) return@repeat
            p.color = Color.argb(170 + rnd.nextInt(60), 246, 207, 216)
            cv.save(); cv.rotate(rnd.nextFloat() * 180f, x, y); cv.drawOval(x - 7f, y - 4f, x + 7f, y + 4f, p); cv.restore()
        }
    }

    private fun hydrangea(cv: Canvas, p: Paint, x: Float, y: Float, seed: Int) {
        val rnd = Random(seed)
        p.color = Color.argb(230, 46, 78, 64)
        for (i in 0 until 7) {
            cv.save(); cv.rotate(-60f + i * 20f, x, y + 40f)
            cv.drawOval(x - 22f, y - 30f, x + 22f, y + 60f, p); cv.restore()
        }
        val blues = intArrayOf(c("#8FA6D8"), c("#A79AD6"), c("#C2B5E6"), c("#7E92C9"), c("#B7C8EC"))
        for ((dx, dy) in listOf(-60f to -30f, 20f to -60f, 80f to -10f, -10f to 10f)) {
            dots(cv, p, x + dx, y + dy, 40f, 26, blues, 6f, 7f, rnd)
        }
    }

    private fun rain(cv: Canvas, p: Paint) {
        val rnd = Random(30)
        repeat(90) {
            val x = rnd.nextFloat() * W; val y = rnd.nextFloat() * 860f
            if ((x - DX) in 400f..1520f && y in 60f..900f) return@repeat
            stroke(cv, p, Color.argb(60, 230, 238, 240), 2f, Path().apply { moveTo(x, y); lineTo(x - 6f, y + 26f) })
        }
    }

    private fun fireflies(cv: Canvas, p: Paint, n: Int, seed: Int) {
        val rnd = Random(seed)
        repeat(n) {
            val x = rnd.nextFloat() * W; val y = 760f + rnd.nextFloat() * 300f
            if ((x - DX) in 420f..1500f && y < 900f) return@repeat
            glow(cv, p, x, y, 16f, Color.argb(150, 240, 232, 140))
            p.color = Color.argb(230, 250, 244, 180); cv.drawCircle(x, y, 2.6f, p)
        }
    }

    private fun susuki(cv: Canvas, p: Paint, x0: Float, seed: Int) {
        val rnd = Random(seed)
        repeat(16) {
            val x = x0 + rnd.nextFloat() * 260f
            val h = 260f + rnd.nextFloat() * 220f
            val tipX = x + 40f + rnd.nextFloat() * 70f; val tipY = H - h
            stroke(cv, p, Color.argb(230, 40, 38, 62), 3f, Path().apply { moveTo(x, H); quadTo(x + 5f, H - h * 0.6f, tipX, tipY) })
            p.color = Color.argb(200, 214, 196, 160)
            cv.save(); cv.rotate(25f + rnd.nextFloat() * 20f, tipX, tipY); cv.drawOval(tipX - 9f, tipY, tipX + 9f, tipY + 70f, p); cv.restore()
        }
    }

    private fun leaf(cv: Canvas, p: Paint, x: Float, y: Float, s: Float, rot: Float) {
        cv.save(); cv.rotate(rot, x, y)
        val path = Path()
        for (i in 0 until 5) {
            val a1 = Math.toRadians(-90.0 + i * 72.0); val a2 = Math.toRadians(-90.0 + i * 72.0 + 36.0)
            val ox = x + (cos(a1) * s).toFloat(); val oy = y + (sin(a1) * s).toFloat()
            if (i == 0) path.moveTo(ox, oy) else path.lineTo(ox, oy)
            path.lineTo(x + (cos(a2) * s * 0.42f).toFloat(), y + (sin(a2) * s * 0.42f).toFloat())
        }
        path.close(); cv.drawPath(path, p); cv.restore()
    }

    private fun mapleBranch(cv: Canvas, p: Paint, left: Boolean, seed: Int) {
        val rnd = Random(seed)
        val path = if (left) Path().apply { moveTo(-20f, 40f); cubicTo(150f, 70f, 280f, 50f, 420f, 130f) }
        else Path().apply { moveTo(1940f, 150f); cubicTo(1800f, 140f, 1710f, 110f, 1620f, 60f) }
        stroke(cv, p, wood, 9f, path)
        val reds = intArrayOf(c("#C2452D"), c("#D9622F"), c("#E58A3A"), c("#B73A35"))
        val spots = if (left) listOf(420f to 130f, 340f to 90f, 250f to 65f, 150f to 60f)
        else listOf(1620f to 60f, 1700f to 100f, 1790f to 130f, 1870f to 145f)
        spots.forEach { (sx, sy) ->
            repeat(12) {
                p.color = reds[rnd.nextInt(reds.size)]
                leaf(cv, p, sx + (rnd.nextFloat() - 0.5f) * 110f, sy + (rnd.nextFloat() - 0.3f) * 70f, 16f + rnd.nextFloat() * 8f, rnd.nextFloat() * 70f)
            }
        }
    }

    private fun leavesOnWater(cv: Canvas, p: Paint, seed: Int) {
        val rnd = Random(seed)
        repeat(18) {
            val x = rnd.nextFloat() * W
            if ((x - DX) in 430f..1490f) return@repeat
            p.color = if (rnd.nextBoolean()) Color.argb(210, 214, 98, 47) else Color.argb(210, 194, 69, 45)
            leaf(cv, p, x, 930f + rnd.nextFloat() * 140f, 12f, rnd.nextFloat() * 70f)
        }
    }

    private fun bareBranch(cv: Canvas, p: Paint, left: Boolean) {
        val col = Color.argb(200, 34, 32, 52)
        if (left) {
            stroke(cv, p, col, 9f, Path().apply { moveTo(-20f, 90f); quadTo(200f, 70f, 420f, 150f) })
            stroke(cv, p, col, 4f, Path().apply { moveTo(150f, 82f); lineTo(190f, 20f); moveTo(260f, 92f); lineTo(330f, 40f); moveTo(320f, 112f); lineTo(360f, 190f); moveTo(390f, 138f); lineTo(470f, 120f) })
        } else {
            stroke(cv, p, col, 9f, Path().apply { moveTo(1940f, 60f); quadTo(1760f, 80f, 1600f, 40f) })
            stroke(cv, p, col, 4f, Path().apply { moveTo(1820f, 68f); lineTo(1790f, 140f); moveTo(1700f, 64f); lineTo(1650f, 120f); moveTo(1650f, 50f); lineTo(1620f, 0f) })
        }
    }

    private fun birds(cv: Canvas, p: Paint) {
        for ((x, y, s) in listOf(Triple(520f, 460f, 18f), Triple(575f, 432f, 13f), Triple(610f, 470f, 10f))) {
            stroke(cv, p, Color.argb(170, 38, 43, 71), 4f, Path().apply {
                moveTo(x - s, y - s * 0.3f); quadTo(x - s * 0.4f, y - s * 0.7f, x, y)
                quadTo(x + s * 0.4f, y - s * 0.7f, x + s, y - s * 0.3f)
            })
        }
    }

    private fun pineBranch(cv: Canvas, p: Paint) {
        stroke(cv, p, Color.argb(160, 30, 33, 55), 7f, Path().apply { moveTo(1930f, 40f); cubicTo(1800f, 70f, 1700f, 120f, 1620f, 110f) })
        p.color = Color.argb(160, 30, 33, 55)
        for ((x, y) in listOf(1640f to 108f, 1700f to 98f, 1770f to 76f, 1840f to 60f)) {
            val path = Path()
            for (i in -3..3) {
                val ang = Math.toRadians(90.0 + i * 18.0); val len = 46f - abs(i) * 5f
                path.moveTo(x, y)
                path.lineTo(x + (cos(ang) * len).toFloat() - 3f, y + (sin(ang) * len).toFloat())
                path.lineTo(x + (cos(ang) * len).toFloat() + 3f, y + (sin(ang) * len).toFloat())
                path.close()
            }
            cv.drawPath(path, p)
            p.color = Color.argb(220, 238, 240, 245); cv.drawOval(x - 20f, y + 18f, x + 20f, y + 30f, p) // snow
            p.color = Color.argb(160, 30, 33, 55)
        }
    }

    private fun snowfall(cv: Canvas, p: Paint, n: Int, seed: Int) {
        val rnd = Random(seed)
        repeat(n) {
            p.color = Color.argb(110 + rnd.nextInt(120), 245, 247, 252)
            cv.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * H, 1.8f + rnd.nextFloat() * 3.2f, p)
        }
    }
}
