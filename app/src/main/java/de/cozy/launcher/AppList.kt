package de.cozy.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Apps on the home screen: every launchable TV app, in the stored order, shown or hidden. */
object AppList {
    class Entry(val label: String, val pkg: String, val intent: Intent?, val shown: Boolean)

    /** Nice names for the known apps; others use the system label. "" = Android settings. */
    private val KNOWN = linkedMapOf(
        "com.netflix.ninja" to "Netflix",
        "com.google.android.youtube.tv" to "YouTube",
        "com.google.android.youtube.tvmusic" to "YouTube Music",
        "com.cbs.ca" to "Paramount+",
        "de.swr.avp.ard.tv" to "ARD",
        "com.zdf.android.mediathek" to "ZDF",
        "tv.twitch.android.app" to "Twitch",
        "" to "Einstellungen",
        // media servers: appear by themselves once installed (setting "Medienserver automatisch zeigen")
        "org.jellyfin.androidtv" to "Jellyfin",
        "com.plexapp.android" to "Plex",
        "org.xbmc.kodi" to "Kodi",
        "tv.emby.embyatv" to "Emby"
    )
    val MEDIA = setOf("org.jellyfin.androidtv", "com.plexapp.android", "org.xbmc.kodi", "tv.emby.embyatv")

    private fun installed(ctx: Context): Map<String, Pair<String, Intent>> {
        val pm = ctx.packageManager
        val out = linkedMapOf<String, Pair<String, Intent>>()
        for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val q = Intent(Intent.ACTION_MAIN).addCategory(cat)
            for (ri in pm.queryIntentActivities(q, 0)) {
                val pkg = ri.activityInfo.packageName
                if (pkg == ctx.packageName || out.containsKey(pkg)) continue
                val launch = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: continue
                out[pkg] = (KNOWN[pkg] ?: ri.loadLabel(pm).toString()) to launch
            }
        }
        out[""] = "Einstellungen" to Intent(Settings.ACTION_SETTINGS)
        return out
    }

    private fun order(ctx: Context, inst: Map<String, *>): List<String> {
        val stored = Cfg.prefs(ctx).getString("apps_order", null)?.split(',')?.filter { it in inst || it.isEmpty() && "" in inst }
        val base = stored ?: KNOWN.keys.filter { it in inst }
        return (base + KNOWN.keys.filter { it in inst && it !in base } + inst.keys.filter { it !in base && it !in KNOWN }).distinct()
    }

    private fun shownSet(ctx: Context): Set<String> =
        Cfg.prefs(ctx).getStringSet("apps_shown", null) ?: KNOWN.keys

    fun all(ctx: Context): List<Entry> {
        val inst = installed(ctx)
        // a newly installed media server is shown once automatically; after that it is a normal app
        if (Cfg.b(ctx, "media_auto")) {
            val p = Cfg.prefs(ctx)
            val seen = p.getStringSet("apps_media_seen", emptySet())!!
            val fresh = MEDIA.filter { it in inst && it !in seen }
            if (fresh.isNotEmpty()) {
                val shown = shownSet(ctx).toMutableSet().apply { addAll(fresh) }
                p.edit().putStringSet("apps_shown", shown).putStringSet("apps_media_seen", seen + fresh).apply()
            }
        }
        val shown = shownSet(ctx)
        return order(ctx, inst).mapNotNull { pkg -> inst[pkg]?.let { Entry(it.first, pkg, it.second, pkg in shown) } }
    }

    fun visible(ctx: Context) = all(ctx).filter { it.shown }

    fun toggle(ctx: Context, pkg: String) {
        val s = shownSet(ctx).toMutableSet()
        if (!s.add(pkg)) s.remove(pkg)
        Cfg.prefs(ctx).edit().putStringSet("apps_shown", s).apply()
    }

    fun move(ctx: Context, pkg: String, dir: Int) {
        val list = all(ctx).map { it.pkg }.toMutableList()
        val i = list.indexOf(pkg); val j = i + dir
        if (i < 0 || j !in list.indices) return
        list[i] = list[j]; list[j] = pkg
        Cfg.prefs(ctx).edit().putString("apps_order", list.joinToString(",")).apply()
    }
}
