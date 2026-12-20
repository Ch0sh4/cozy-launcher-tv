package de.cozy.launcher

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Settings panel over the home screen, driven only by the remote:
 * up/down choose, right/OK enters a section, left/right change a value, OK toggles or runs,
 * Back goes up a level and finally closes. After each change the panel turns see-through
 * for a moment, so the change can be seen live on the screen behind it.
 */
class SettingsPanel(private val host: MainActivity, private val scale: Float, private val serif: Typeface, private val light: Typeface) :
    FrameLayout(host) {

    private val cream = Color.parseColor("#F5EFE6")
    private val ink = Color.parseColor("#2B3150")
    private fun px(v: Float) = (v * scale).toInt()

    private val box = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private val secCol = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private val optCol = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private val optScroll = ScrollView(host).apply { isVerticalScrollBarEnabled = false; isFocusable = false }
    private val hint = text(18f, light, 0.7f)
    private val note = text(19f, light, 0.85f)

    private var col = 0
    var sec = 0; private set
    private var row = 0

    private class Row(val opt: Cfg.Opt?, val app: AppList.Entry?, val label: String, val value: String)
    private var rows = listOf<Row>()

    init {
        isClickable = true
        box.background = GradientDrawable().apply {
            setColor(Color.argb(232, 20, 22, 40))
            cornerRadii = floatArrayOf(px(28f).toFloat(), px(28f).toFloat(), 0f, 0f, 0f, 0f, px(28f).toFloat(), px(28f).toFloat())
            setStroke(1, Color.argb(50, 245, 239, 230))
        }
        box.setPadding(px(40f), px(44f), px(36f), px(34f))
        box.addView(text(34f, serif).apply { text = "設 · Anpassen" })
        box.addView(note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8f) })
        val cols = LinearLayout(host).apply { orientation = LinearLayout.HORIZONTAL }
        cols.addView(secCol, LinearLayout.LayoutParams(px(250f), -1))
        optScroll.addView(optCol, FrameLayout.LayoutParams(-1, -2))
        cols.addView(optScroll, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = px(18f) })
        box.addView(cols, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = px(22f) })
        box.addView(hint, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14f) })
        addView(box, LayoutParams(px(860f), -1, Gravity.END))
        render()
    }

    private fun text(size: Float, tf: Typeface, alpha: Float = 1f) = TextView(host).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale); typeface = tf; setTextColor(cream); this.alpha = alpha
        includeFontPadding = false; paintFlags = paintFlags or Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
    }

    private val section get() = Cfg.SECTIONS[sec]

    private fun buildRows() {
        val s = section
        val list = s.opts.map { Row(it, null, it.label, Cfg.label(host, it)) }.toMutableList()
        if (s.id == "apps") {
            val reset = list.removeAt(list.lastIndex)
            AppList.all(host).forEach { a -> list += Row(null, a, a.label, if (a.shown) "sichtbar" else "ausgeblendet") }
            list += reset
        }
        rows = list
        row = row.coerceIn(0, rows.lastIndex)
    }

    fun render() {
        buildRows()
        secCol.removeAllViews()
        Cfg.SECTIONS.forEachIndexed { i, s ->
            val t = text(24f, light).apply {
                text = "${s.kanji}  ${s.title}"; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setPadding(px(16f), px(10f), px(12f), px(10f))
            }
            val active = i == sec
            t.background = if (active) pill(if (col == 0) Color.argb(240, 245, 239, 230) else Color.argb(60, 245, 239, 230)) else null
            t.setTextColor(if (active && col == 0) ink else cream)
            t.alpha = if (active || col == 0) 1f else 0.6f
            secCol.addView(t, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(4f) })
        }
        optCol.removeAllViews()
        rows.forEachIndexed { i, r ->
            val line = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(px(16f), px(11f), px(16f), px(11f))
            }
            val sel = col == 1 && i == row
            val isApp = r.app != null
            val l = text(if (isApp) 22f else 23f, light).apply {
                text = (if (isApp) "   " else "") + r.label; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            }
            val v = text(22f, if (r.opt is Cfg.Action) light else serif, 0.9f).apply {
                text = when {
                    r.opt is Cfg.Action && r.value.isEmpty() -> "›"
                    r.opt is Cfg.Choice || r.opt is Cfg.Num -> "‹  ${r.value}  ›"
                    else -> r.value
                }
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.END
            }
            if (isApp && !r.app!!.shown) { l.alpha = 0.5f; v.alpha = 0.5f }
            // labels get the room they need; short values (toggles, actions) need little
            val short = r.opt is Cfg.Action && r.value.isEmpty() || r.opt is Cfg.Toggle || isApp
            line.addView(l, LinearLayout.LayoutParams(0, -2, if (short) 3f else 1.25f))
            line.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = px(12f) })
            if (sel) { line.background = pill(Color.argb(240, 245, 239, 230)); l.setTextColor(ink); v.setTextColor(ink) }
            if (isApp && (i == 0 || rows[i - 1].app == null)) {
                optCol.addView(text(18f, light, 0.6f).apply { text = "APPS · OK zeigen/ausblenden · ◀ ▶ verschieben"; letterSpacing = 0.05f },
                    LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(14f); leftMargin = px(16f); bottomMargin = px(4f) })
            }
            optCol.addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(2f) })
        }
        hint.text = if (col == 0) "▲▼ Bereich wählen · ▶ / OK öffnen · Zurück schließt"
            else when (val o = rows.getOrNull(row)?.opt) {
                null -> "OK zeigen/ausblenden · ◀ ▶ Reihenfolge · Zurück"
                is Cfg.Action -> "OK ausführen · Zurück zu den Bereichen"
                is Cfg.Toggle -> "OK oder ◀ ▶ umschalten · Zurück zu den Bereichen"
                else -> "◀ ▶ ändern · Zurück zu den Bereichen" + (o.hint?.let { " · $it" } ?: "")
            }
        if (col == 1) optScroll.post {
            val idx = optCol.indexOfChild(findRowView())
            optCol.getChildAt(idx)?.let { v ->
                val y = v.top - optScroll.height / 3
                optScroll.smoothScrollTo(0, y.coerceAtLeast(0))
            }
        } else optScroll.scrollTo(0, 0)
    }

    private fun findRowView(): View? {
        var n = -1
        for (k in 0 until optCol.childCount) {
            val c = optCol.getChildAt(k)
            if (c is LinearLayout) { n++; if (n == row) return c }
        }
        return null
    }

    private fun pill(color: Int) = GradientDrawable().apply { cornerRadius = 999f; setColor(color) }

    fun showNote(t: String?) { note.text = t ?: ""; note.visibility = if (t.isNullOrEmpty()) View.GONE else View.VISIBLE }

    /** Panel see-through for a moment so the change is visible behind it. */
    private fun peek() {
        box.animate().cancel()
        box.alpha = 0.22f
        host.handlerPost(PEEK_TOKEN, 1900) { box.animate().alpha(1f).setDuration(350).start() }
    }

    private val PEEK_TOKEN = Any()

    fun key(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return true
        val code = e.keyCode
        if (box.alpha < 1f && code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) {
            box.animate().cancel(); box.alpha = 1f
        }
        when (code) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (col == 1) { col = 0; render() } else host.closeSettings()
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (col == 0) { sec = (sec - 1 + Cfg.SECTIONS.size) % Cfg.SECTIONS.size; row = 0; host.onSectionShown(section.id) }
                else row = (row - 1 + rows.size) % rows.size
                render()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (col == 0) { sec = (sec + 1) % Cfg.SECTIONS.size; row = 0; host.onSectionShown(section.id) }
                else row = (row + 1) % rows.size
                render()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (col == 0) { col = 1; row = 0; render() } else change(+1, false)
            KeyEvent.KEYCODE_DPAD_LEFT -> if (col == 1) change(-1, false)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A ->
                if (col == 0) { col = 1; row = 0; render() } else change(+1, true)
            KeyEvent.KEYCODE_HOME -> return false
        }
        return true
    }

    private fun change(dir: Int, ok: Boolean) {
        val r = rows.getOrNull(row) ?: return
        val app = r.app
        if (app != null) {
            if (ok) AppList.toggle(host, app.pkg)
            else { AppList.move(host, app.pkg, dir); row = (row + dir).coerceIn(0, rows.lastIndex).let { if (rows[it].app != null) it else row } }
            host.onSettingChanged("apps"); render(); peek(); return
        }
        when (val o = r.opt) {
            is Cfg.Toggle -> Cfg.put(host, o.key, !Cfg.b(host, o.key))
            is Cfg.Choice -> {
                val vals = Cfg.values(host, o)
                if (vals.isEmpty()) { showNote("Noch keine Bilder im Ordner hintergrund (vom PC aus befüllen)."); return }
                val i = vals.indexOfFirst { it.first == Cfg.s(host, o.key) }
                Cfg.put(host, o.key, vals[((if (i < 0) 0 else i) + dir + vals.size) % vals.size].first)
            }
            is Cfg.Num -> {
                val v = Cfg.i(host, o.key)
                val n = v + dir * o.step
                Cfg.put(host, o.key, if (n > o.max) o.min else if (n < o.min) o.max else n)
            }
            is Cfg.Action -> { if (ok) host.onSettingAction(o.key); render(); return }
            null -> return
        }
        host.onSettingChanged(r.opt.key)
        render(); peek()
    }
}
