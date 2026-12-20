package de.cozy.launcher

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Simple countdown timer: an alarm in the system, a soft synthesized gong at the end. */
object CozyTimer {
    private const val PREFS = "cozy"
    private const val KEY_END = "timer_end"

    fun end(ctx: Context): Long = ctx.getSharedPreferences(PREFS, 0).getLong(KEY_END, 0L)
        .let { if (it > System.currentTimeMillis()) it else 0L }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, GongReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT)

    fun start(ctx: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        ctx.getSharedPreferences(PREFS, 0).edit().putLong(KEY_END, at).apply()
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .setExact(AlarmManager.RTC_WAKEUP, at, pending(ctx))
    }

    fun cancel(ctx: Context) {
        ctx.getSharedPreferences(PREFS, 0).edit().remove(KEY_END).apply()
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(ctx))
    }

    fun clear(ctx: Context) = ctx.getSharedPreferences(PREFS, 0).edit().remove(KEY_END).apply()
}

class GongReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        CozyTimer.clear(ctx)
        if (Cfg.b(ctx, "timer_stops_sound")) SoundService.stop(ctx) // the timer also ends the ambient sounds, softly
        if (!Cfg.b(ctx, "gong")) return
        val result = goAsync()
        Thread {
            try { playGong(ctx) } finally { result.finish() }
        }.start()
    }

    companion object {
    fun playGong(ctx: Context) {
        val vol = Cfg.i(ctx, "gong_vol") / 100.0
        val rate = 22050
        val secs = 4.5
        val n = (rate * secs).toInt()
        val pcm = ShortArray(n)
        // Two soft strikes, a bowl-like mix of partials with a slow decay
        val partials = doubleArrayOf(196.0, 392.5, 590.0, 784.0)
        val amps = doubleArrayOf(0.55, 0.25, 0.12, 0.06)
        for (i in 0 until n) {
            val t = i.toDouble() / rate
            var v = 0.0
            for (strike in doubleArrayOf(0.0, 2.0)) {
                val ts = t - strike
                if (ts < 0) continue
                val env = (1 - exp(-ts * 60)) * exp(-ts * 1.6) * (if (strike > 0) 0.7 else 1.0)
                for (k in partials.indices) v += amps[k] * env * sin(2 * PI * partials[k] * ts) * exp(-ts * k * 0.6)
            }
            pcm[i] = (v * 0.5 * vol * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        @Suppress("DEPRECATION")
        val track = AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC)
        track.write(pcm, 0, n)
        track.play()
        Thread.sleep((secs * 1000).toLong() + 200)
        track.release()
    }
    }
}
