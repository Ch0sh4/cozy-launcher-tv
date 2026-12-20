package de.cozy.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Calendar

/**
 * The picture behind home screen and rest mode, chosen in the settings:
 * season scene (automatic or fixed), a calm colour gradient, or an own image from the app folder
 * (/sdcard/Android/data/de.cozy.launcher/files/hintergrund/). Bitmaps are cached per key.
 */
object Backdrop {
    private var cacheKey = ""
    private var cacheBmp: Bitmap? = null

    private val GRADIENTS = mapOf(
        "dusk" to listOf("#262B47", "#4A4466", "#9A7488", "#E3B49B"),
        "night" to listOf("#12142A", "#1E2242", "#2E3158", "#43406A"),
        "mist" to listOf("#5D6788", "#8E95B0", "#C2C3D3", "#E7E1E3"),
        "matcha" to listOf("#23332E", "#3D5A4C", "#6F8E78", "#B9C9A8"),
        "sakura" to listOf("#3A3256", "#7A5A86", "#D79AB2", "#F4D4D8")
    )

    /** Season index used for the scene and the automatic accent. */
    fun period(ctx: Context, now: Calendar = Calendar.getInstance(), override: Int = -1): Int = when {
        override in 0..7 -> override
        Cfg.s(ctx, "bg_mode") == "scene" -> Cfg.s(ctx, "bg_scene").toIntOrNull() ?: Scenery.periodFor(now)
        else -> Scenery.periodFor(now)
    }

    fun accent(ctx: Context, period: Int): Int {
        val a = Cfg.s(ctx, "accent")
        return if (a.startsWith("#")) Color.parseColor(a) else Scenery.ACCENTS[period]
    }

    fun key(ctx: Context, period: Int, override: Int, w: Int, h: Int): String {
        val mode = if (override in 0..7) "scene" else Cfg.s(ctx, "bg_mode")
        return when (mode) {
            "gradient" -> "g:" + Cfg.s(ctx, "bg_gradient")
            "image" -> Cfg.s(ctx, "bg_image").let { if (it.isEmpty() || Cfg.images(ctx).none { f -> f.name == it }) "s:$period" else "i:$it" }
            else -> "s:$period"
        } + "@${w}x$h"
    }

    /** Returns a bitmap shared through the cache: never recycle it. */
    fun bitmap(ctx: Context, period: Int, override: Int, w: Int, h: Int): Bitmap {
        val k = key(ctx, period, override, w, h)
        cacheBmp?.let { if (k == cacheKey && !it.isRecycled) return it }
        val bmp = when {
            k.startsWith("g:") -> gradient(k.substring(2).substringBefore('@'), w, h)
            k.startsWith("i:") -> image(ctx, k.substring(2).substringBefore('@'), w, h) ?: Scenery.render(period, w, h)
            else -> Scenery.render(period, w, h)
        }
        // the old picture is not recycled: another screen (rest mode) may still show it; GC frees it
        cacheKey = k; cacheBmp = bmp
        return bmp
    }

    /** Forget the cached picture (keeps the current one alive for views still showing it). */
    fun invalidate() { cacheKey = "" }

    private fun gradient(name: String, w: Int, h: Int): Bitmap {
        val cols = (GRADIENTS[name] ?: GRADIENTS.getValue("dusk")).map { Color.parseColor(it) }.toIntArray()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), cols, floatArrayOf(0f, 0.4f, 0.75f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        // a soft glow low on the horizon
        p.shader = RadialGradient(w * 0.32f, h * 0.72f, h * 0.55f, Color.argb(70, 255, 236, 214), Color.argb(0, 255, 236, 214), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        return bmp
    }

    /** Own image, scaled to cover the screen (centre crop), decoded at a fitting size. */
    private fun image(ctx: Context, name: String, w: Int, h: Int): Bitmap? = try {
        val f = java.io.File(Cfg.dir(ctx, "hintergrund"), name)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2
        val src = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: throw Exception()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sc = maxOf(w / src.width.toFloat(), h / src.height.toFloat())
        val c = Canvas(bmp)
        c.translate((w - src.width * sc) / 2f, (h - src.height * sc) / 2f); c.scale(sc, sc)
        c.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        src.recycle()
        bmp
    } catch (_: Exception) { null }
}
