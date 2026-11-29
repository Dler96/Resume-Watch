package com.ssxde.resumewatch

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayInputStream

/**
 * Resume Watch — by SSXDE_Dler
 * The site loads in our own browser; our interface sits around it:
 * player view, Prev / Episodes / Next, and it always remembers the last episode.
 */
class WatchActivity : Activity() {

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_URL = "url" // optional: open this page instead of the last one
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }

    private val bg = Color.parseColor("#0D1117")
    private val panel = Color.parseColor("#161B22")
    private val btnColor = Color.parseColor("#21262D")
    private val line = Color.parseColor("#30363D")
    private val tx = Color.parseColor("#E6EDF3")
    private val dim = Color.parseColor("#8B949E")
    private val blue = Color.parseColor("#58A6FF")
    private val green = Color.parseColor("#238636")

    private lateinit var show: Show
    private lateinit var root: FrameLayout
    private lateinit var column: LinearLayout
    private lateinit var web: WebView
    private lateinit var titleTv: TextView
    private lateinit var subTv: TextView
    private lateinit var progress: ProgressBar
    private lateinit var modeBtn: Button
    private lateinit var adsTv: TextView

    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null
    private var episodes: List<Triple<Int, String, String>> = emptyList() // (n, text, href)
    private val handler = Handler(Looper.getMainLooper())
    private var focusTries = 0
    private var stateActive = -1          // episode the site highlights as playing
    private var pendingResume = false     // reopen at the saved episode on click-only sites
    private var lastAdsShown = -1

    // ------------------------------------------------------------------ lifecycle
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = Store.get(this, intent.getStringExtra(EXTRA_ID))
        if (s == null) { finish(); return }
        show = s
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (!AdBlock.loaded) Thread { AdBlock.load(applicationContext) }.start()

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))

        // ---- top bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        top.addView(iconBtn("←") { finish() })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleTv = tv("", 15f, tx, true).apply { maxLines = 1 }
        subTv = tv("", 11f, dim).apply { maxLines = 1 }
        titles.addView(titleTv)
        titles.addView(subTv)
        top.addView(titles, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(4) })
        modeBtn = smallBtn("") { toggleFocus() }
        top.addView(modeBtn)
        top.addView(iconBtn("⋯") { moreMenu() })
        column.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(blue)
        }
        column.addView(progress, LinearLayout.LayoutParams(MATCH, dp(3)))

        // ---- web
        web = WebView(this)
        setupWeb()
        column.addView(web, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // ---- bottom bar
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(8), dp(6), dp(8), dp(8))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(bigBtn("⏮  Prev", btnColor) { jump(-1) }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(4) })
        row.addView(bigBtn("☰  Episodes", btnColor) { episodeGrid() }, LinearLayout.LayoutParams(0, dp(52), 1.2f).apply { rightMargin = dp(4) })
        row.addView(bigBtn("Next  ⏭", green) { jump(+1) }, LinearLayout.LayoutParams(0, dp(52), 1f))
        bottom.addView(row)
        adsTv = tv("", 11f, dim).apply { gravity = Gravity.CENTER }
        bottom.addView(adsTv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        column.addView(bottom, LinearLayout.LayoutParams(MATCH, WRAP))

        setContentView(root)
        updateHeader()

        val start = intent.getStringExtra(EXTRA_URL) ?: show.lastUrl
        pendingResume = intent.getStringExtra(EXTRA_URL) == null && show.episode >= 0
        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) web.loadUrl(start)
        handler.post(adsTicker)
        handler.postDelayed(stateTicker, 4000)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onPause() {
        if (::web.isInitialized) {
            savePosition()
            web.onPause()
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.onResume()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            customView != null -> exitFullscreen()
            web.canGoBack() -> web.goBack()
            else -> super.onBackPressed()
        }
    }

    // ------------------------------------------------------------------ web setup
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWeb() {
        web.setBackgroundColor(Color.BLACK)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true) // + onCreateWindow=false → pop-up tabs are blocked
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                if (!req.isForMainFrame && AdBlock.isBlocked(req.url.host)) {
                    AdBlock.blockedCount.incrementAndGet()
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }

            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val scheme = req.url.scheme?.lowercase() ?: ""
                if (scheme != "http" && scheme != "https") { // intent://, market:// … ad redirects
                    AdBlock.blockedCount.incrementAndGet()
                    return true
                }
                if (AdBlock.isBlocked(req.url.host)) {
                    AdBlock.blockedCount.incrementAndGet()
                    toast("Blocked an ad redirect")
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                episodes = emptyList()
                stateActive = -1
                focusTries = 0
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                remember(url, view.title)
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(Scripts.CLEAN, null)
                remember(url, view.title)
                scanEpisodes { resumeIfNeeded() }
                handler.postDelayed({ scanEpisodes { resumeIfNeeded() } }, 2500) // late-loading lists
                applyFocus()
                if (show.posUrl == url && show.posSec > 5) view.evaluateJavascript(Scripts.setPos(show.posSec), null)
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                AdBlock.blockedCount.incrementAndGet()
                return false // no pop-up tabs, ever
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                remember(view.url, title)
            }

            override fun onProgressChanged(view: WebView, p: Int) {
                if (p in 30..99) view.evaluateJavascript(Scripts.CLEAN, null) // start early; runs once per page
                progress.progress = p
                progress.visibility = if (p >= 100) View.INVISIBLE else View.VISIBLE
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) { callback.onCustomViewHidden(); return }
                customView = view
                customCb = callback
                root.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                column.visibility = View.GONE
                requestedOrientation = if (show.landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                immersive(true)
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }
        }
    }

    private fun exitFullscreen() {
        customView?.let { root.removeView(it) }
        customView = null
        column.visibility = View.VISIBLE
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        immersive(false)
        customCb?.onCustomViewHidden()
        customCb = null
    }

    @Suppress("DEPRECATION")
    private fun immersive(on: Boolean) {
        window.decorView.systemUiVisibility = if (on) {
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        } else 0
    }

    // ------------------------------------------------------------------ remembering
    private fun remember(url: String?, title: String?) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        if (AdBlock.isBlocked(android.net.Uri.parse(url).host)) return
        val t = title?.takeIf { it.isNotBlank() && !it.startsWith("http") } ?: ""
        show.lastUrl = url
        if (t.isNotEmpty()) show.lastTitle = t
        if (show.name.isBlank() && t.isNotEmpty()) show.name = Store.guessName(t, url)
        val ep = if (stateActive >= 0) stateActive
            else episodes.firstOrNull { it.third.isNotEmpty() && sameUrl(it.third, url) }?.first ?: Store.episodeOf(url, t)
        if (ep >= 0 && stateActive >= 0) show.lastUrl = Store.withEpisode(url, ep) ?: url
        if (ep >= 0) {
            show.episode = ep
            show.watched.add(ep)
        }
        show.updatedAt = System.currentTimeMillis()
        Store.save(this)
        updateHeader()
    }

    private fun savePosition() {
        if (!::web.isInitialized) return
        val url = web.url ?: return
        web.evaluateJavascript(Scripts.GET_POS) { r ->
            val sec = r?.toDoubleOrNull() ?: -1.0
            if (sec > 5) {
                show.posSec = sec
                show.posUrl = url
                Store.save(this)
            }
        }
    }

    private fun updateHeader() {
        titleTv.text = show.name.ifBlank { show.host }
        subTv.text = (if (show.episode >= 0) "Episode ${show.episode}" else show.lastTitle.ifBlank { show.host }) +
            if (show.posSec > 5 && show.posUrl == show.lastUrl) "  •  at ${fmtTime(show.posSec)}" else ""
        modeBtn.text = if (show.focus) "Full page" else "Player view"
    }

    private fun fmtTime(s: Double): String {
        val t = s.toInt()
        return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60) else "%d:%02d".format(t / 60, t % 60)
    }

    private val adsTicker = object : Runnable {
        override fun run() {
            val n = AdBlock.blockedCount.get()
            if (n != lastAdsShown) {
                lastAdsShown = n
                adsTv.text = "🛡 $n ads & pop-ups blocked  •  by SSXDE_Dler"
            }
            handler.postDelayed(this, 1500)
        }
    }

    // ------------------------------------------------------------------ our interface over the site
    private fun applyFocus() {
        web.evaluateJavascript(Scripts.focus(show.focus)) { r ->
            // Player often appears a bit later (after the page's scripts run) → retry for ~20 s
            if (show.focus && r?.contains("none") == true && focusTries < 10) {
                focusTries++
                handler.postDelayed({ applyFocus() }, 2000)
            }
        }
    }

    private fun toggleFocus() {
        show.focus = !show.focus
        Store.save(this)
        focusTries = 0
        applyFocus()
        updateHeader()
        toast(if (show.focus) "Player view — only the video" else "Full page — e.g. to pick another server")
    }

    private fun scanEpisodes(then: (() -> Unit)? = null) {
        web.evaluateJavascript(Scripts.STATE) { r ->
            try {
                val o = org.json.JSONObject(JSONTokener(r).nextValue() as String)
                val arr = o.getJSONArray("e")
                val list = ArrayList<Triple<Int, String, String>>()
                for (i in 0 until arr.length()) {
                    val e = arr.getJSONObject(i)
                    list.add(Triple(e.getInt("n"), "", e.optString("h")))
                }
                episodes = list
                val a = o.optInt("a", -1)
                if (a >= 0 && a != stateActive) {
                    stateActive = a
                    if (!pendingResume) remember(web.url, web.title)
                } else if (a < 0 && stateActive < 0) {
                    val cur = web.url
                    if (show.episode < 0 && cur != null) {
                        list.firstOrNull { it.third.isNotEmpty() && sameUrl(it.third, cur) }?.let {
                            show.episode = it.first
                            show.watched.add(it.first)
                            Store.save(this)
                            updateHeader()
                        }
                    }
                }
            } catch (_: Exception) { }
            then?.invoke()
        }
    }

    /** Keeps watching which episode the site is on (sites that switch episodes without a new link). */
    private val stateTicker = object : Runnable {
        override fun run() {
            if (customView == null) scanEpisodes()
            handler.postDelayed(this, 4000)
        }
    }

    /** Sites whose episode buttons don't change the link: press the saved episode once. */
    private fun resumeIfNeeded() {
        if (!pendingResume) return
        if (episodes.isEmpty()) return
        pendingResume = false
        val want = show.episode
        if (want < 0 || stateActive == want || stateActive < 0) return
        openEpisode(want)
        toast("Continuing at Episode $want")
    }

    private fun openEpisode(n: Int) {
        val e = episodes.firstOrNull { it.first == n }
        when {
            e != null && e.third.isNotEmpty() -> web.loadUrl(e.third)
            e != null -> {
                web.evaluateJavascript(Scripts.click(n), null)
                handler.postDelayed({ scanEpisodes() }, 1200)
                handler.postDelayed({ scanEpisodes() }, 3000)
            }
            else -> Store.withEpisode(web.url ?: show.lastUrl, n)?.let { web.loadUrl(it) }
                ?: toast("Episode $n not found on this page")
        }
    }

    private fun sameUrl(a: String, b: String) = a.trimEnd('/').substringBefore('#') == b.trimEnd('/').substringBefore('#')

    private fun jump(delta: Int) {
        val go = {
            val cur = if (stateActive >= 0) stateActive else show.episode
            val want = cur + delta
            when {
                cur < 0 && episodes.isEmpty() -> toast("No episode list found on this page")
                cur < 0 -> toast("Pick an episode from ☰ Episodes first")
                want < 1 && episodes.none { it.first == want } -> toast("This is the first episode")
                episodes.isNotEmpty() && episodes.none { it.first == want } &&
                    Store.withEpisode(web.url ?: show.lastUrl, want) == null ->
                    toast(if (delta > 0) "That was the last episode" else "This is the first episode")
                else -> openEpisode(want)
            }
        }
        scanEpisodes(go)
    }

    private fun episodeGrid() {
        scanEpisodes {
            if (episodes.isEmpty()) {
                // Sites that switch episodes with ?ep=N: build the grid from the link itself.
                val cur = web.url ?: show.lastUrl
                val p = Store.episodeParam(cur)
                if (p == null) {
                    toast("No episode list found on this page — try Full page")
                    return@scanEpisodes
                }
                val last = maxOf(p.second + 10, show.watched.maxOrNull() ?: 0, 20)
                episodes = (1..last).mapNotNull { n -> Store.withEpisode(cur, n)?.let { Triple(n, "$n", it) } }
            }
            lateinit var dlg: AlertDialog
            val grid = GridLayout(this).apply {
                columnCount = 5
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }
            val size = (resources.displayMetrics.widthPixels - dp(90)) / 5
            for ((n, _, _) in episodes) {
                val isCur = n == (if (stateActive >= 0) stateActive else show.episode)
                val seen = n in show.watched
                val b = Button(this).apply {
                    text = if (seen && !isCur) "✓$n" else "$n"
                    textSize = 14f
                    isAllCaps = false
                    setTextColor(if (isCur) Color.WHITE else if (seen) dim else tx)
                    background = round(if (isCur) green else btnColor, if (isCur) green else line)
                    setOnClickListener { dlg.dismiss(); openEpisode(n) }
                }
                grid.addView(b, GridLayout.LayoutParams().apply {
                    width = size; height = dp(46); setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            val wrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(panel, line)
                addView(tv("  ${show.name.ifBlank { "Episodes" }}  •  ${episodes.size} episodes", 15f, tx, true).apply {
                    setPadding(dp(8), dp(14), dp(8), 0)
                })
                addView(ScrollView(this@WatchActivity).apply { addView(grid) },
                    LinearLayout.LayoutParams(MATCH, (resources.displayMetrics.heightPixels * 0.6).toInt()))
            }
            dlg = AlertDialog.Builder(this).setView(wrap).create()
            dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dlg.show()
        }
    }

    private fun moreMenu() {
        val items = arrayOf(
            "Reload", "Go to the first page I added", "Copy this link", "Rename show",
            if (show.landscape) "Full screen: Landscape → switch to Vertical" else "Full screen: Vertical → switch to Landscape"
        )
        AlertDialog.Builder(this).setItems(items) { _, w ->
            when (w) {
                0 -> web.reload()
                1 -> web.loadUrl(show.startUrl)
                2 -> {
                    getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("link", web.url ?: show.lastUrl))
                    toast("Link copied")
                }
                3 -> MainActivity.renameDialog(this, show) { updateHeader() }
                4 -> {
                    show.landscape = !show.landscape
                    Store.save(this)
                    toast(if (show.landscape) "Full screen will turn sideways" else "Full screen stays upright")
                }
            }
        }.show()
    }

    // ------------------------------------------------------------------ small UI helpers
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(12).toFloat(); setStroke(dp(1), stroke)
    }

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun iconBtn(s: String, onClick: () -> Unit) = TextView(this).apply {
        text = s; textSize = 22f; setTextColor(tx); gravity = Gravity.CENTER
        setPadding(dp(12), dp(4), dp(12), dp(4))
        setOnClickListener { onClick() }
    }

    private fun smallBtn(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; textSize = 12f; isAllCaps = false; setTextColor(blue)
        background = round(btnColor, line); minHeight = dp(34); minimumHeight = dp(34)
        setPadding(dp(10), 0, dp(10), 0)
        setOnClickListener { onClick() }
    }

    private fun bigBtn(s: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = s; textSize = 15f; isAllCaps = false; setTextColor(tx)
        background = round(color, line)
        setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
