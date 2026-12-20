package de.cozy.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Calm background. With [photo] = true: the Mount Fuji photo under a soft night-blue
 * overlay (55 % top, 45 % bottom). Otherwise the 165° gradient night blue -> mauve -> peach.
 */
class CozyBackground(context: Context) : View(context) {
    private val base = Paint()
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val overlay = Paint()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bitmap: Bitmap? = null
    private val dst = Rect()


    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        dst.set(0, 0, w, h)
        overlay.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.argb(140, 38, 43, 71), Color.argb(115, 38, 43, 71)),
            null, Shader.TileMode.CLAMP
        )
        val rad = Math.toRadians(165.0)
        val dx = sin(rad).toFloat()
        val dy = -cos(rad).toFloat()
        val half = (abs(w * dx) + abs(h * dy)) / 2f
        val cx = w / 2f
        val cy = h / 2f
        base.shader = LinearGradient(
            cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half,
            intArrayOf(
                Color.parseColor("#262B47"), Color.parseColor("#3F3D63"),
                Color.parseColor("#7A6283"), Color.parseColor("#C99A8E")
            ),
            floatArrayOf(0f, 0.38f, 0.68f, 1f), Shader.TileMode.CLAMP
        )
        val s = w / 1920f
        glow.shader = RadialGradient(
            1550f * s, 970f * s, 450f * s,
            intArrayOf(Color.argb(71, 246, 217, 194), Color.argb(0, 246, 217, 194)),
            floatArrayOf(0f, 0.65f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val b = bitmap
        if (b != null) {
            canvas.drawBitmap(b, null, dst, bmpPaint)
            canvas.drawRect(0f, 0f, w, h, overlay)
        } else {
            canvas.drawRect(0f, 0f, w, h, base)
            canvas.drawRect(0f, 0f, w, h, glow)
        }
    }
}
