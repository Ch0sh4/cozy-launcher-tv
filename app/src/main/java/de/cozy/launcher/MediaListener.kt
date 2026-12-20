package de.cozy.launcher

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.service.notification.NotificationListenerService

/**
 * Only needed so the launcher may read which media is playing (MediaSessionManager).
 * It does not read or keep any notifications.
 */
class MediaListener : NotificationListenerService()

/** Line icons in a 24-unit view box, stroke 1.6, for the "now playing" controls. */
class MediaIcon(private val kind: Int) : Drawable() {
    companion object { const val PREV = 0; const val PLAY = 1; const val PAUSE = 2; const val NEXT = 3 }

    var color = 0xFFF5EFE6.toInt()
        set(v) { field = v; invalidateSelf() }
    var playing = false
        set(v) { field = v; invalidateSelf() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f
        c.save()
        c.translate(b.exactCenterX() - 12f * s, b.exactCenterY() - 12f * s)
        c.scale(s, s)
        p.color = color; p.strokeWidth = 1.6f
        val path = Path()
        val k = if (kind == PLAY && playing) PAUSE else kind
        when (k) {
            PREV -> { path.moveTo(18f, 6f); path.lineTo(10f, 12f); path.lineTo(18f, 18f); path.close(); path.moveTo(6f, 6f); path.lineTo(6f, 18f) }
            NEXT -> { path.moveTo(6f, 6f); path.lineTo(14f, 12f); path.lineTo(6f, 18f); path.close(); path.moveTo(18f, 6f); path.lineTo(18f, 18f) }
            PLAY -> { path.moveTo(8f, 5f); path.lineTo(19f, 12f); path.lineTo(8f, 19f); path.close() }
            else -> { path.moveTo(9f, 5f); path.lineTo(9f, 19f); path.moveTo(15f, 5f); path.lineTo(15f, 19f) }
        }
        c.drawPath(path, p)
        c.restore()
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
