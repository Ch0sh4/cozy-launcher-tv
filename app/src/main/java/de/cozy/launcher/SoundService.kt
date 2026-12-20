package de.cozy.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Calm ambient sounds, generated in the app (no recordings, so no licences needed):
 * rain, fireplace, brook, wind. Runs as a foreground service so it keeps playing in other apps.
 */
class SoundService : Service() {

    companion object {
        val KINDS = linkedMapOf("rain" to "Regen", "fire" to "Kamin", "brook" to "Bach", "wind" to "Wind", "snow" to "Schnee")
        @Volatile var current: String? = null
        @Volatile var stoppedAt = 0L
        /** 0..1, from the settings; read live by the generator. */
        @Volatile var volume = -1f
        /** When the sound fades out by itself (0 = endless). */
        @Volatile var endsAt = 0L

        fun play(ctx: Context, kind: String, minutes: Int = 0) {
            val i = Intent(ctx, SoundService::class.java).putExtra("kind", kind).putExtra("minutes", minutes)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            if (current == null) return
            ctx.startService(Intent(ctx, SoundService::class.java).putExtra("stop", true))
        }
    }

    @Volatile private var running = false
    @Volatile private var fadingOut = false
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra("stop", false) == true) {
            fadingOut = true
            return START_NOT_STICKY
        }
        val kind = intent?.getStringExtra("kind") ?: return START_NOT_STICKY
        volume = Cfg.i(this, "snd_vol") / 100f
        val min = intent.getIntExtra("minutes", 0)
        endsAt = if (min > 0) System.currentTimeMillis() + min * 60_000L else 0L
        startForeground(7, notification(KINDS[kind] ?: kind))
        stopWorker()
        current = kind
        fadingOut = false
        running = true
        worker = Thread { generate(kind) }.apply { priority = Thread.NORM_PRIORITY + 1; start() }
        return START_NOT_STICKY
    }

    private fun notification(label: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("sounds", "Klänge", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "sounds")
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setContentTitle("音 Klänge · $label").setSmallIcon(android.R.drawable.ic_media_play).build()
    }

    private fun stopWorker() {
        running = false
        worker?.join(1500)
        worker = null
    }

    override fun onDestroy() {
        stopWorker(); current = null
        super.onDestroy()
    }

    private fun generate(kind: String) {
        val rate = 22050
        val buf = ShortArray(rate / 10)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), rate))
            .build()
        track.play()
        val rnd = Random(System.nanoTime())
        // filter state
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0
        var brown = 0.0
        var lp = 0.0; var lp2 = 0.0
        var bpY1 = 0.0; var bpY2 = 0.0; var bpX1 = 0.0; var bpX2 = 0.0
        var drop = 0.0; var dropDecay = 0.0
        var crackle = 0.0; var crackleDecay = 0.0; var crackleTone = 0.0; var cracklePhase = 0.0
        var t = 0L
        var gain = 0.0
        val fadeIn = 1.0 / (rate * 2.5)
        var fadeOut = 1.0 / (rate * 3.0)
        var tinkle = 0.0; var tinkleTone = 0.0; var tinklePhase = 0.0
        while (running) {
            // timed end: fade out gently over the last 20 seconds
            val end = endsAt
            if (end > 0 && !fadingOut && System.currentTimeMillis() >= end - 20_000) { fadeOut = 1.0 / (rate * 20.0); fadingOut = true }
            for (i in buf.indices) {
                val white = rnd.nextDouble() * 2 - 1
                // pink noise (Paul Kellet)
                b0 = 0.99886 * b0 + white * 0.0555179; b1 = 0.99332 * b1 + white * 0.0750759
                b2 = 0.96900 * b2 + white * 0.1538520; b3 = 0.86650 * b3 + white * 0.3104856
                b4 = 0.55000 * b4 + white * 0.5329522; b5 = -0.7616 * b5 - white * 0.0168980
                val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
                b6 = white * 0.115926
                brown = (brown + white * 0.02) * 0.998
                val sec = t.toDouble() / rate
                val v = when (kind) {
                    "rain" -> {
                        lp += (pink - lp) * 0.35
                        if (rnd.nextDouble() < 0.0009) { drop = 0.5 + rnd.nextDouble() * 0.5; dropDecay = 0.985 + rnd.nextDouble() * 0.01 }
                        drop *= dropDecay
                        val hp = white - lp2; lp2 += (white - lp2) * 0.5
                        lp * 0.9 + hp * drop * 0.25
                    }
                    "fire" -> {
                        if (rnd.nextDouble() < 0.0006) {
                            crackle = 0.6 + rnd.nextDouble() * 0.4; crackleDecay = 0.90 + rnd.nextDouble() * 0.07
                            crackleTone = 900 + rnd.nextDouble() * 2500
                        }
                        crackle *= crackleDecay
                        cracklePhase += 2 * PI * crackleTone / rate
                        val rumble = brown * 3.2 * (0.75 + 0.25 * sin(2 * PI * 0.13 * sec))
                        rumble + crackle * (white * 0.6 + sin(cracklePhase) * 0.4) * 0.5
                    }
                    "brook" -> {
                        // band-pass around ~1.2 kHz, gently modulated
                        val f0 = 900 + 500 * sin(2 * PI * 0.07 * sec) + 200 * sin(2 * PI * 0.31 * sec)
                        val w0 = 2 * PI * f0 / rate; val alpha = sin(w0) / (2 * 1.4)
                        val a0 = 1 + alpha
                        val y = (alpha * white - alpha * bpX2 - (-2 * kotlin.math.cos(w0)) * bpY1 - (1 - alpha) * bpY2) / a0
                        bpX2 = bpX1; bpX1 = white; bpY2 = bpY1; bpY1 = y
                        if (rnd.nextDouble() < 0.0015) { drop = 0.4 + rnd.nextDouble() * 0.4; dropDecay = 0.994; crackleTone = 400 + rnd.nextDouble() * 900; cracklePhase = 0.0 }
                        drop *= dropDecay; crackleTone *= 1.00012; cracklePhase += 2 * PI * crackleTone / rate
                        y * 1.6 * (0.7 + 0.3 * sin(2 * PI * 0.19 * sec)) + sin(cracklePhase) * drop * 0.12 + pink * 0.15
                    }
                    "snow" -> { // muffled hush of falling snow, now and then a faint icy tinkle
                        lp += (pink - lp) * 0.04; lp2 += (lp - lp2) * 0.08
                        if (rnd.nextDouble() < 0.00012) { tinkle = 0.25 + rnd.nextDouble() * 0.25; tinkleTone = 2400 + rnd.nextDouble() * 2200 }
                        tinkle *= 0.9993; tinklePhase += 2 * PI * tinkleTone / rate
                        lp2 * 5.0 * (0.75 + 0.25 * sin(2 * PI * 0.05 * sec)) + sin(tinklePhase) * tinkle * 0.08
                    }
                    else -> { // wind
                        val f0 = 380 + 260 * sin(2 * PI * 0.045 * sec) + 120 * sin(2 * PI * 0.11 * sec)
                        val w0 = 2 * PI * f0 / rate; val alpha = sin(w0) / (2 * 3.0)
                        val a0 = 1 + alpha
                        val x = brown * 6
                        val y = (alpha * x - alpha * bpX2 - (-2 * kotlin.math.cos(w0)) * bpY1 - (1 - alpha) * bpY2) / a0
                        bpX2 = bpX1; bpX1 = x; bpY2 = bpY1; bpY1 = y
                        val gust = 0.55 + 0.45 * sin(2 * PI * 0.06 * sec) * sin(2 * PI * 0.023 * sec + 1)
                        (y * 2.4 + brown * 1.2) * gust
                    }
                }
                gain = if (fadingOut) (gain - fadeOut).coerceAtLeast(0.0) else (gain + fadeIn).coerceAtMost(1.0)
                buf[i] = (v * gain * 0.4 * volume.coerceIn(0f, 1f) * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
                t++
            }
            track.write(buf, 0, buf.size)
            if (fadingOut && gain <= 0.0) break
        }
        track.stop(); track.release()
        stoppedAt = System.currentTimeMillis()
        if (fadingOut) { current = null; endsAt = 0L; stopForeground(true); stopSelf() }
    }
}
