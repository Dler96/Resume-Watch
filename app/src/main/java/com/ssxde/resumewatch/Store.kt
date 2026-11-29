package com.ssxde.resumewatch

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Resume Watch — by SSXDE_Dler */
class Show(
    val id: String,
    var name: String,
    val startUrl: String,
    var lastUrl: String,
    var lastTitle: String,
    var updatedAt: Long,
    var episode: Int = -1,
    var posSec: Double = 0.0,
    var posUrl: String = "",
    val watched: MutableSet<Int> = mutableSetOf(),
    var focus: Boolean = false,
    var landscape: Boolean = false
) {
    val host: String get() = Uri.parse(lastUrl).host?.removePrefix("www.") ?: ""
}

object Store {
    private var cache: MutableList<Show>? = null

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("resumewatch", Context.MODE_PRIVATE)

    @Synchronized
    fun all(ctx: Context): MutableList<Show> {
        cache?.let { return it }
        val list = ArrayList<Show>()
        try {
            val arr = JSONArray(sp(ctx).getString("shows", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val w = mutableSetOf<Int>()
                o.optJSONArray("w")?.let { for (k in 0 until it.length()) w.add(it.getInt(k)) }
                list.add(
                    Show(
                        o.getString("id"), o.optString("name"), o.optString("start"),
                        o.optString("last"), o.optString("title"), o.optLong("at"),
                        o.optInt("ep", -1), o.optDouble("pos", 0.0), o.optString("posUrl"),
                        w, o.optBoolean("focus", false), o.optBoolean("land", false)
                    )
                )
            }
        } catch (_: Exception) { }
        cache = list
        return list
    }

    @Synchronized
    fun save(ctx: Context) {
        val arr = JSONArray()
        for (s in all(ctx)) {
            arr.put(
                JSONObject().put("id", s.id).put("name", s.name).put("start", s.startUrl)
                    .put("last", s.lastUrl).put("title", s.lastTitle).put("at", s.updatedAt)
                    .put("ep", s.episode).put("pos", s.posSec).put("posUrl", s.posUrl)
                    .put("w", JSONArray(s.watched.toList())).put("focus", s.focus).put("land", s.landscape)
            )
        }
        sp(ctx).edit().putString("shows", arr.toString()).apply()
    }

    fun get(ctx: Context, id: String?): Show? = all(ctx).firstOrNull { it.id == id }

    fun create(ctx: Context, url: String): Show {
        val s = Show(UUID.randomUUID().toString(), "", url, url, "", System.currentTimeMillis())
        s.episode = episodeOf(url, "")
        all(ctx).add(0, s)
        save(ctx)
        return s
    }

    fun delete(ctx: Context, id: String) {
        all(ctx).removeAll { it.id == id }
        save(ctx)
    }

    fun sorted(ctx: Context): List<Show> = all(ctx).sortedByDescending { it.updatedAt }

    // ---------------------------------------------------------------- episode helpers
    private val EP = Regex(
        "(?i)(?:episode|episod|eps|ep|tập|bölüm|capitulo|cap)[\\s._:#-]*(\\d{1,4})(?!\\d)"
    )
    private val TRAIL_NUM = Regex("[-_/](\\d{1,4})(?:[-_/.]|\\.html?)?$")

    /** Episode number from the page title or link, or -1. */
    private val EP_PARAMS = listOf("ep", "episode", "eps", "e", "epi", "chapter")

    /** Episode number in the link's ?ep=7 style parameter, or -1. */
    fun episodeParam(url: String): Pair<String, Int>? {
        val u = Uri.parse(url)
        for (k in EP_PARAMS) {
            val v = try { u.getQueryParameter(k) } catch (_: Exception) { null }
            val n = v?.toIntOrNull()
            if (n != null && n in 0..9999) return k to n
        }
        return null
    }

    /** Same link with the episode parameter changed (?ep=7 → ?ep=8). */
    fun withEpisode(url: String, n: Int): String? {
        val (key, _) = episodeParam(url) ?: return null
        val u = Uri.parse(url)
        val b = u.buildUpon().clearQuery()
        for (name in u.queryParameterNames) {
            if (name == key) b.appendQueryParameter(name, n.toString())
            else for (v in u.getQueryParameters(name)) b.appendQueryParameter(name, v)
        }
        return b.build().toString()
    }

    fun episodeOf(url: String, title: String): Int {
        episodeParam(url)?.let { return it.second }
        EP.find(title)?.let { return it.groupValues[1].toInt() }
        val path = Uri.parse(url).path ?: url
        EP.find(path)?.let { return it.groupValues[1].toInt() }
        TRAIL_NUM.find(path.trimEnd('/'))?.let { return it.groupValues[1].toInt() }
        return -1
    }

    /** Show name from a page title like "Watch One Piece Episode 7 - SiteName". */
    fun guessName(title: String, url: String): String {
        var t = title.split(" | ", " - ", " – ", " — ").firstOrNull()?.trim() ?: ""
        t = t.replace(EP, "").replace(Regex("(?i)\\b(watch|online|free|sub|dub|english|full|hd)\\b"), "")
            .replace(Regex("\\s{2,}"), " ").trim(' ', '-', ':', '|')
        if (t.length < 2) t = Uri.parse(url).host?.removePrefix("www.") ?: "Show"
        return t.take(60)
    }

    fun ago(t: Long): String {
        val m = (System.currentTimeMillis() - t) / 60000
        return when {
            m < 1 -> "just now"
            m < 60 -> "${m}m ago"
            m < 1440 -> "${m / 60}h ago"
            else -> "${m / 1440}d ago"
        }
    }
}
