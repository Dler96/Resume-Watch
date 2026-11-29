package com.ssxde.resumewatch

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Resume Watch — by SSXDE_Dler */
class MainActivity : Activity() {

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private val URL_RE = Regex("https?://\\S+")

        fun renameDialog(ctx: Context, show: Show, done: () -> Unit) {
            val e = EditText(ctx).apply {
                setText(show.name)
                setSelection(text.length)
                setTextColor(Color.parseColor("#E6EDF3"))
            }
            val wrap = FrameLayout(ctx).apply {
                val p = (20 * ctx.resources.displayMetrics.density).toInt()
                setPadding(p, p / 2, p, 0)
                addView(e)
            }
            AlertDialog.Builder(ctx).setTitle("Show name").setView(wrap)
                .setPositiveButton("Save") { _, _ ->
                    show.name = e.text.toString().trim()
                    Store.save(ctx)
                    done()
                }
                .setNegativeButton("Cancel", null).show()
        }
    }

    private val bg = Color.parseColor("#0D1117")
    private val panel = Color.parseColor("#161B22")
    private val btnColor = Color.parseColor("#21262D")
    private val line = Color.parseColor("#30363D")
    private val tx = Color.parseColor("#E6EDF3")
    private val dim = Color.parseColor("#8B949E")
    private val blue = Color.parseColor("#58A6FF")
    private val green = Color.parseColor("#238636")
    private val red = Color.parseColor("#F85149")

    private lateinit var content: LinearLayout
    private lateinit var input: EditText
    private var adStatus: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (!AdBlock.loaded) Thread { AdBlock.load(applicationContext) }.start()

        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(40))
        }
        outer.addView(tv("Resume Watch", 28f, blue, true))
        outer.addView(tv("Beta v1.0 • Never lose your episode again — by SSXDE_Dler", 12f, dim))

        // ---- paste box
        val box = panel()
        box.addView(tv("Add a show", 16f, tx, true))
        box.addView(tv("Paste the link of any episode page. Tip: in your browser tap Share → Resume Watch.", 12f, dim))
        input = EditText(this).apply {
            hint = "https://…"
            setHintTextColor(dim)
            setTextColor(tx)
            textSize = 15f
            isSingleLine = true
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            background = round(btnColor, line)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnEditorActionListener { _, _, _ -> openTyped(); true }
        }
        box.addView(input, lp(10))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("📋  Paste", btnColor) { pasteClipboard() }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { rightMargin = dp(6) })
        row.addView(btn("▶  Watch", green) { openTyped() }, LinearLayout.LayoutParams(0, dp(50), 1.3f))
        box.addView(row, lp(8))
        outer.addView(box, lp(16))

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        outer.addView(content, lp(6))
        scroll.addView(outer)
        setContentView(scroll)

        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    // ------------------------------------------------------------------ list
    private fun render() {
        content.removeAllViews()
        val shows = Store.sorted(this)
        if (shows.isNotEmpty()) {
            content.addView(tv("Continue watching", 16f, tx, true), lp(18))
            for (s in shows) content.addView(showCard(s), lp(8))
        } else {
            content.addView(tv("Your shows will appear here with the episode you stopped at.", 13f, dim), lp(18))
        }

        content.addView(tv("Ad & pop-up blocker", 16f, tx, true), lp(24))
        val st = tv(
            "${AdBlock.size()} ad servers on the list • ${AdBlock.blockedCount.get()} blocked this session",
            12f, dim
        )
        adStatus = st
        content.addView(st, lp(2))
        content.addView(btn("⬇  Update ad list (recommended once)", btnColor) {
            st.text = "Starting…"
            val app = applicationContext
            Thread {
                AdBlock.update(app) { m -> runOnUiThread { st.text = m } }
            }.start()
        }, lp(8))

        content.addView(tv("How it works", 16f, tx, true), lp(24))
        content.addView(tv(
            "• The site opens inside Resume Watch, and every page you go to is remembered.\n" +
                "• Player view hides the site's clutter. Use Full page if you need to pick another video server.\n" +
                "• ⏮ Prev / Next ⏭ / ☰ Episodes use the site's own episode links. ✓ = watched.\n" +
                "• If the video plays on the page itself, the minute you stopped at is remembered too.",
            13f, dim
        ), lp(4))
        content.addView(tv("Resume Watch Beta v1.0 • by SSXDE_Dler", 11f, dim), lp(24))
    }

    private fun showCard(s: Show): View {
        val p = panel()
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(tv(s.name.ifBlank { s.host }, 17f, tx, true).apply { maxLines = 2 })
        left.addView(tv(
            (if (s.episode >= 0) "Continue: Episode ${s.episode}" else "Continue: " + s.lastTitle.ifBlank { "last page" }.take(50)),
            14f, blue
        ).apply { maxLines = 1 })
        left.addView(tv(
            "${s.host}  •  ${Store.ago(s.updatedAt)}" + if (s.watched.isNotEmpty()) "  •  ${s.watched.size} watched" else "",
            11f, dim
        ))
        head.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(TextView(this).apply {
            text = "▶"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(green) }
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
        p.addView(head)
        p.setOnClickListener { open(s) }
        p.setOnLongClickListener { showMenu(s); true }
        return p
    }

    private fun showMenu(s: Show) {
        val items = arrayOf("Rename", "Start again from the first page I added", "Copy last link", "Delete")
        AlertDialog.Builder(this).setTitle(s.name.ifBlank { s.host }).setItems(items) { _, w ->
            when (w) {
                0 -> renameDialog(this, s) { render() }
                1 -> open(s, s.startUrl)
                2 -> {
                    getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("link", s.lastUrl))
                    toast("Link copied")
                }
                3 -> AlertDialog.Builder(this).setMessage("Delete ${s.name.ifBlank { s.host }}?")
                    .setPositiveButton("Delete") { _, _ -> Store.delete(this, s.id); render() }
                    .setNegativeButton("Cancel", null).show()
            }
        }.show()
    }

    // ------------------------------------------------------------------ opening links
    private fun pasteClipboard() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val t = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this).toString() else ""
        val url = URL_RE.find(t)?.value
        if (url == null) toast("No link in clipboard") else input.setText(url)
    }

    private fun openTyped() {
        var t = input.text.toString().trim()
        if (t.isEmpty()) { toast("Paste a link first"); return }
        val found = URL_RE.find(t)?.value
        t = found ?: if (t.contains('.') && !t.contains(' ')) "https://$t" else ""
        if (t.isEmpty()) { toast("That doesn't look like a link"); return }
        input.setText("")
        addAndOpen(t)
    }

    private fun handleShare(i: Intent?) {
        if (i == null) return
        val url = when (i.action) {
            Intent.ACTION_SEND -> URL_RE.find(i.getStringExtra(Intent.EXTRA_TEXT) ?: "")?.value
            Intent.ACTION_VIEW -> i.dataString
            else -> null
        } ?: return
        setIntent(Intent(this, MainActivity::class.java)) // don't re-add on rotation
        addAndOpen(url)
    }

    /** Same site + same show already saved? Continue it; otherwise add a new show. */
    private fun addAndOpen(url: String) {
        val host = android.net.Uri.parse(url).host?.removePrefix("www.") ?: ""
        val ep = Store.episodeOf(url, "")
        val base = url.substringBefore('?').replace(Regex("(?i)(episode|ep)[-_]?\\d+.*$"), "")
        val existing = Store.all(this).firstOrNull {
            it.host == host && base.length > host.length + 10 &&
                it.lastUrl.substringBefore('?').startsWith(base)
        }
        if (existing != null) {
            open(existing, url)
            toast("Continuing ${existing.name.ifBlank { host }}" + if (ep >= 0) " — Episode $ep" else "")
        } else {
            open(Store.create(this, url))
        }
    }

    private fun open(s: Show, url: String? = null) {
        val i = Intent(this, WatchActivity::class.java).putExtra(WatchActivity.EXTRA_ID, s.id)
        if (url != null) i.putExtra(WatchActivity.EXTRA_URL, url)
        startActivity(i)
    }

    // ------------------------------------------------------------------ helpers
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(14).toFloat(); setStroke(dp(1), stroke)
    }

    private fun panel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(panel, line)
        setPadding(dp(16), dp(14), dp(16), dp(14))
    }

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun btn(s: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = s; textSize = 15f; isAllCaps = false; setTextColor(tx)
        background = round(color, line)
        setOnClickListener { onClick() }
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
