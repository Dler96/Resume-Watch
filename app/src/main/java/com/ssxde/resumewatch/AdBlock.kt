package com.ssxde.resumewatch

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/** Blocks ad / pop-up / scam / judi servers inside the watch browser. */
object AdBlock {
    private val SOURCES = listOf(
        "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/gambling/hosts",
        "https://urlhaus.abuse.ch/downloads/hostfile/",
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/pro.txt",
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/popupads.txt"
    )

    /** Pop-up / pop-under networks common on free streaming sites. */
    private val SEED = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "popads.net", "popcash.net", "propellerads.com", "adsterra.com", "exoclick.com",
        "juicyads.com", "trafficjunky.net", "trafficstars.com", "plugrush.com", "adcash.com",
        "hilltopads.net", "clickadu.com", "galaksion.com", "a-ads.com", "mgid.com", "onclickads.net",
        "onclkds.com", "admaven.com", "ad-maven.com", "monetag.com", "highperformanceformat.com",
        "profitablegatecpm.com", "taboola.com", "outbrain.com", "revcontent.com", "zeydoo.com",
        "acint.net", "pushails.com", "realsrv.com", "magsrv.com", "tsyndicate.com",
        "484r.com", "dd133.com", "hai8g.com", "bblaa.com", "richpush.co", "evadav.com", "rollerads.com"
    )
    private val KEYWORDS = listOf(
        "casino", "mega888", "918kiss", "pussy888", "scr888", "judi", "togel", "sbobet",
        "joker123", "slotgacor", "xnxx", "pornhub", "popunder", "clickunder"
    )

    @Volatile private var hosts: Set<String> = SEED
    @Volatile var loaded = false
        private set
    val blockedCount = AtomicInteger(0)

    private fun file(ctx: Context) = File(ctx.filesDir, "adblock.txt")

    fun size() = hosts.size

    fun load(ctx: Context) {
        val s = HashSet<String>(SEED)
        val f = file(ctx)
        if (f.exists()) f.bufferedReader().useLines { it.forEach { l -> if (l.isNotBlank()) s.add(l.trim()) } }
        hosts = s
        loaded = true
    }

    fun update(ctx: Context, progress: (String) -> Unit) {
        val s = HashSet<String>()
        for ((i, u) in SOURCES.withIndex()) {
            progress("Downloading list ${i + 1}/${SOURCES.size}…")
            var c: HttpURLConnection? = null
            try {
                c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000
                c.readTimeout = 90_000
                c.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { l -> parse(l)?.let { s.add(it) } }
                }
            } catch (_: Exception) {
            } finally {
                c?.disconnect()
            }
        }
        if (s.isNotEmpty()) file(ctx).writeText(s.joinToString("\n"))
        load(ctx)
        progress(if (s.isEmpty()) "Download failed — check internet" else "Ad list: ${size()} servers")
    }

    private fun parse(raw: String): String? {
        val line = raw.substringBefore('#').trim().lowercase()
        if (line.isEmpty()) return null
        val p = line.split(Regex("\\s+"))
        val d = if (p.size >= 2 && (p[0] == "0.0.0.0" || p[0] == "127.0.0.1")) p[1] else p[0]
        if (!d.contains('.') || d == "localhost" || d.length > 253) return null
        return d.trim('.')
    }

    fun isBlocked(hostRaw: String?): Boolean {
        val h = hostRaw?.lowercase()?.trimEnd('.') ?: return false
        if (h.isEmpty()) return false
        val hs = hosts
        var d = h
        while (true) {
            if (d in hs) return true
            val i = d.indexOf('.')
            if (i < 0 || d.indexOf('.', i + 1) < 0) break
            d = d.substring(i + 1)
        }
        return KEYWORDS.any { h.contains(it) }
    }
}
