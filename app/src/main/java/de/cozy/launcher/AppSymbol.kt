package de.cozy.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.sin

/**
 * Own calm category symbols (24-unit view box, stroke 1.7, round ends): film, video, music,
 * broadcast TV, live stream, media server, settings. They deliberately do not imitate any
 * company's logo. At rest drawn in the season accent; focused dark ink on cream.
 */
class AppSymbol(private val key: String) : Drawable() {
    var focused = false
        set(v) { field = v; invalidateSelf() }
    var accent = Color.parseColor("#E8B9A0")
        set(v) { field = v; invalidateSelf() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    companion object {
        /** Package (or "settings") to symbol key; null = no own symbol, use the app's icon. */
        fun keyFor(pkg: String): String? = when (pkg) {
            "com.netflix.ninja", "com.cbs.ca" -> "film"
            "com.google.android.youtube.tv" -> "video"
            "com.google.android.youtube.tvmusic" -> "music"
            "de.swr.avp.ard.tv", "com.zdf.android.mediathek" -> "tv"
            "tv.twitch.android.app" -> "live"
            "" -> "settings"
            "org.jellyfin.androidtv", "com.plexapp.android", "org.xbmc.kodi", "tv.emby.embyatv" -> "media"
            else -> null
        }

    }

    override fun draw(c: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f * 0.86f
        c.save()
        c.translate(b.exactCenterX() - 12f * s, b.exactCenterY() - 12f * s)
        c.scale(s, s)
        p.color = if (focused) Color.parseColor("#2B3150") else accent
        p.strokeWidth = 1.7f
        p.style = Paint.Style.STROKE
        // two-tone: a soft tinted body under the line drawing
        fun soft(path: Path) {
            val a = p.alpha
            p.style = Paint.Style.FILL; p.alpha = if (focused) 38 else 58
            c.drawPath(path, p)
            p.style = Paint.Style.STROKE; p.alpha = a
        }
        fun solid(path: Path) { p.style = Paint.Style.FILL; c.drawPath(path, p); p.style = Paint.Style.STROKE }
        fun circlePath(cx: Float, cy: Float, r: Float) = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        when (key) {
            "film" -> { // clapperboard
                val board = Path().apply { addRoundRect(RectF(3.5f, 9f, 20.5f, 20f), 2f, 2f, Path.Direction.CW) }
                soft(board); c.drawPath(board, p)
                c.drawPath(Path().apply { moveTo(3.5f, 9f); lineTo(4f, 5.5f); lineTo(20f, 3.5f); lineTo(20.5f, 7f); close() }, p)
                for (x in floatArrayOf(8f, 12.5f, 17f)) c.drawLine(x, 5f, x - 1.5f, 8.6f, p)
            }
            "video" -> { // play mark in a circle
                soft(circlePath(12f, 12f, 9f))
                c.drawCircle(12f, 12f, 9f, p)
                solid(Path().apply { moveTo(10f, 8.5f); lineTo(15.5f, 12f); lineTo(10f, 15.5f); close() })
            }
            "music" -> { // two beamed notes
                solid(circlePath(7f, 18f, 2.6f)); solid(circlePath(17f, 16f, 2.6f))
                c.drawPath(Path().apply { moveTo(9.6f, 18f); lineTo(9.6f, 6f); lineTo(19.6f, 4f); lineTo(19.6f, 16f) }, p)
            }
            "tv" -> { // television with antenna
                val body = Path().apply { addRoundRect(RectF(3f, 8f, 21f, 20f), 2.5f, 2.5f, Path.Direction.CW) }
                soft(body); c.drawPath(body, p)
                c.drawLine(8f, 3.5f, 12f, 8f, p); c.drawLine(16f, 3.5f, 12f, 8f, p)
            }
            "live" -> { // broadcast waves
                solid(circlePath(12f, 12f, 2.2f))
                for (r in floatArrayOf(5.5f, 9.5f)) {
                    val box = RectF(12f - r, 12f - r, 12f + r, 12f + r)
                    c.drawArc(box, -45f, 90f, false, p); c.drawArc(box, 135f, 90f, false, p)
                }
            }
            "media" -> { // own media server: a small film frame with a play mark on a stand
                val frame = Path().apply { addRoundRect(android.graphics.RectF(3f, 5f, 21f, 17f), 2.5f, 2.5f, Path.Direction.CW) }
                soft(frame); c.drawPath(frame, p)
                for (x in listOf(5.5f, 18.5f)) for (y in listOf(7.5f, 11f, 14.5f)) c.drawPoint(x, y, p)
                solid(Path().apply { moveTo(10.5f, 8.5f); lineTo(14.5f, 11f); lineTo(10.5f, 13.5f); close() })
                c.drawLine(9f, 20.5f, 15f, 20.5f, p); c.drawLine(12f, 17f, 12f, 20.5f, p)
            }
            else -> { // settings gear
                val path = Path()
                val teeth = 8
                for (i in 0 until teeth * 4) {
                    val a = Math.PI * 2 * i / (teeth * 4) - Math.PI / 2
                    val rr = if ((i / 2) % 2 == 0) 9f else 7f
                    val x = 12f + (cos(a) * rr).toFloat(); val y = 12f + (sin(a) * rr).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close(); soft(path); c.drawPath(path, p); c.drawCircle(12f, 12f, 3f, p)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
