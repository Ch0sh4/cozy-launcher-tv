package de.cozy.launcher

import android.app.Activity
import android.os.Bundle
import android.service.dreams.DreamService
import android.util.DisplayMetrics
import android.view.View

/** Rest mode / screensaver: see RestView. Any key ends it. */
class CozyDream : DreamService() {
    private var rest: RestView? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val m = DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }
        if (Cfg.s(this, "rest_style") == "fire") {
            setContentView(FireplaceView(this, inDream = true).apply {
                val off = Cfg.s(this@CozyDream, "kamin_off").toIntOrNull() ?: 0
                if (off > 0) outAt = System.currentTimeMillis() + off * 60_000L
            })
            return
        }
        rest = RestView(this, m.widthPixels, m.heightPixels).also { setContentView(it) }
    }

    override fun onDreamingStarted() { super.onDreamingStarted(); rest?.start() }
    override fun onDreamingStopped() { rest?.stop(); RestState.wokeAt = android.os.SystemClock.elapsedRealtime(); super.onDreamingStopped() }
    override fun onDetachedFromWindow() { rest?.release(); rest = null; super.onDetachedFromWindow() }
}

/**
 * Direct start of the rest mode for testing (adb shell am start -n de.cozy.launcher/.RestPreviewActivity
 * --ei hour 23 --ez music true --ei side 1). Any key closes it.
 */
class RestPreviewActivity : Activity() {
    private var rest: RestView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val m = DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }
        if (Cfg.s(this, "rest_style") == "fire" || intent.getBooleanExtra("fire", false)) {
            setContentView(FireplaceView(this, inDream = true))
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            return
        }
        rest = RestView(this, m.widthPixels, m.heightPixels).apply {
            fakeHour = intent.getIntExtra("hour", -1)
            fakeMinute = intent.getIntExtra("minute", -1)
            fakeMusic = intent.getBooleanExtra("music", false)
            fixedSide = intent.getIntExtra("side", -1)
        }
        setContentView(rest)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    override fun onResume() { super.onResume(); rest?.start() }
    override fun onPause() { rest?.stop(); super.onPause() }
    override fun onDestroy() { rest?.release(); super.onDestroy() }
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        RestState.wokeAt = android.os.SystemClock.elapsedRealtime(); finish(); return true
    }
}

/** When the rest mode ended, so the home screen can greet (same process). */
object RestState { @Volatile var wokeAt = 0L }
