package ph.donic.kuhavideo

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.yausername.youtubedl_android.YoutubeDL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        const val GCASH_PKG = "com.globe.gcash.android"
        const val PAYPAL_URL = "https://www.paypal.com/qrcodes/p2pqrc/ANNU2JEXGS5HJ"
    }

    // ---------- Colors (from the design) ----------
    private val BG = Color.parseColor("#0B0F17")
    private val CARD = Color.parseColor("#151B26")
    private val BORDER = Color.parseColor("#2A3344")
    private val DIV = Color.parseColor("#1A2130")
    private val INK = Color.parseColor("#F4F6FA")
    private val SOFT = Color.parseColor("#C9D1DE")
    private val MUTED = Color.parseColor("#9AA4B5")
    private val FAINT = Color.parseColor("#7D889B")
    private val ACCENT = Color.parseColor("#E11D48")
    private val ACCENT_L = Color.parseColor("#FF8A96")
    private val AUDIO_L = Color.parseColor("#7DD3FC")
    private val TILE_V = Color.parseColor("#2A1520")
    private val TILE_A = Color.parseColor("#10283A")
    private val CHIP = Color.parseColor("#232C3B")

    private val ui = Handler(Looper.getMainLooper())
    private val bg = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("kuha", MODE_PRIVATE) }

    private lateinit var root: FrameLayout
    private var page = "home"
    private var filter = "all"
    private var abr = 320
    private var playlist = false
    private var ytVersion = ""
    private var updating = false
    private var updateNote = ""

    // home refs
    private var urlEdit: EditText? = null
    private var activeCard: LinearLayout? = null
    private var activeTitle: TextView? = null
    private var activeHead: TextView? = null
    private var activeMeta: TextView? = null
    private var activeBar: ProgressBar? = null
    private var activeIcon: ImageView? = null
    private var activeTile: FrameLayout? = null
    private var shownHistoryVersion = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT <= 28) android.os.StrictMode.setVmPolicy(android.os.StrictMode.VmPolicy.Builder().build())
        window.statusBarColor = BG
        window.navigationBarColor = BG
        abr = prefs.getInt("abr", 320)
        playlist = prefs.getBoolean("playlist", false)
        DLQueue.restore(this)
        root = FrameLayout(this).apply { setBackgroundColor(BG); fitsSystemWindows = true }
        setContentView(root)
        show("home")
        if (savedInstanceState == null && intent?.action != Intent.ACTION_SEND) showSplash()
        askPermissions()
        bg.execute {
            val ok = Engine.init(this)
            ytVersion = if (ok) try { YoutubeDL.getInstance().versionName(applicationContext) ?: "" } catch (_: Exception) { "" } else ""
            if (ok && DLQueue.next() != null && !DownloadService.running) ui.post { DownloadService.kick(this) }
            ui.post { if (page == "settings") show("settings") }
        }
        handleShare(intent)
    }

    // ---------- opening screen: Powered by DoNic Apps ----------
    private fun showSplash() {
        val decor = window.decorView as? ViewGroup ?: return
        val sp = FrameLayout(this).apply { setBackgroundColor(BG); isClickable = true; isFocusable = true }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)
        }
        val box = FrameLayout(this).apply {
            background = round(ACCENT, 28); layoutParams = LinearLayout.LayoutParams(dp(96), dp(96))
            elevation = dp(14).toFloat()
            if (Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = ACCENT; outlineAmbientShadowColor = ACCENT }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_logo); imageTintList = ColorStateList.valueOf(Color.WHITE)
                layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER)
            })
        }
        col.addView(box)
        col.addView(text("ASD", 34f, INK, bold = true).apply { gravity = Gravity.CENTER; letterSpacing = 0.03f; setPadding(0, dp(20), 0, 0) })
        col.addView(text("All Site Downloader", 15f, MUTED).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
        val track = FrameLayout(this).apply {
            background = round(CHIP, 2)
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(3)).apply { topMargin = dp(32) }
        }
        val fill = View(this).apply { background = round(ACCENT, 2); layoutParams = FrameLayout.LayoutParams(dp(120), -1); pivotX = 0f; scaleX = 0f }
        track.addView(fill); col.addView(track)
        sp.addView(col)
        val bot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(64) }
        }
        bot.addView(text("POWERED BY", 11f, FAINT).apply { gravity = Gravity.CENTER; letterSpacing = 0.3f })
        bot.addView(TextView(this).apply {
            text = android.text.Html.fromHtml("DoNic <font color='#FF8A96'>Apps</font>", android.text.Html.FROM_HTML_MODE_LEGACY)
            textSize = 17f; setTextColor(INK); typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0)
        })
        sp.addView(bot)
        decor.addView(sp, ViewGroup.LayoutParams(-1, -1))
        box.scaleX = 0.6f; box.scaleY = 0.6f; box.alpha = 0f
        box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(450).setInterpolator(android.view.animation.OvershootInterpolator(1.6f)).start()
        bot.alpha = 0f; bot.animate().alpha(1f).setStartDelay(250).setDuration(400).start()
        fill.animate().scaleX(1f).setStartDelay(150).setDuration(1150).start()
        ui.postDelayed({
            sp.animate().alpha(0f).setDuration(300).withEndAction { decor.removeView(sp) }.start()
        }, 1500)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleShare(intent) }

    private fun handleShare(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val urls = extractUrls(i.getStringExtra(Intent.EXTRA_TEXT) ?: return)
        if (urls.isNotEmpty()) urlEdit?.setText(urls.joinToString("\n"))
        i.action = null
    }

    private fun extractUrls(text: String): List<String> =
        Regex("""https?://\S+""").findAll(text).map { it.value.trimEnd('.', ',', ')', ']', '"', '\'') }.distinct().toList()

    private fun askPermissions() {
        val need = mutableListOf<String>()
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) need += Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) need += Manifest.permission.POST_NOTIFICATIONS
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (page != "home") show("home") else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ---------- small view helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun round(color: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun text(t: String, size: Float, color: Int = INK, bold: Boolean = false, semi: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        typeface = when { bold -> Typeface.create("sans-serif", Typeface.BOLD); semi -> Typeface.create("sans-serif-medium", Typeface.NORMAL); else -> Typeface.create("sans-serif", Typeface.NORMAL) }
    }
    private fun icon(res: Int, color: Int, size: Int = 22) = ImageView(this).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(color)
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }
    private fun iconButton(res: Int, desc: String, color: Int = SOFT, onClick: () -> Unit) = FrameLayout(this).apply {
        contentDescription = desc; isClickable = true; isFocusable = true
        background = getDrawable(android.R.drawable.list_selector_background)
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        addView(icon(res, color).apply { layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER) })
        setOnClickListener { onClick() }
    }
    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun fmtSize(b: Long): String = when {
        b >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", b / 1e9)
        b >= 1_000_000 -> String.format(Locale.US, "%.0f MB", b / 1e6)
        b > 0 -> String.format(Locale.US, "%.0f KB", b / 1e3)
        else -> ""
    }
    private fun header(title: String) = row().apply {
        layoutParams = lp(-1, dp(48))
        addView(iconButton(R.drawable.ic_back, "Back") { show("home") })
        addView(text(title, 24f, bold = true).apply { setPadding(dp(4), 0, 0, 0) })
    }

    // ---------- pages ----------
    private fun show(p: String) {
        page = p
        root.removeAllViews()
        urlEdit = null; activeCard = null
        when (p) {
            "home" -> buildHome()
            "downloads" -> buildDownloads()
            "settings" -> buildSettings()
        }
        refresh()
    }

    private fun buildHome() {
        val c = col().apply { setPadding(dp(20), dp(12), dp(20), dp(24)) }
        // top bar
        val top = row().apply { layoutParams = lp(-1, dp(48)) }
        val logo = FrameLayout(this).apply {
            background = round(ACCENT, 10); layoutParams = lp(dp(34), dp(34))
            addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_logo); layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER) })
        }
        top.addView(logo)
        top.addView(text("ASD", 22f, bold = true).apply { setPadding(dp(10), 0, 0, 0); letterSpacing = 0.03f; layoutParams = lp(0, -2, 1f) })
        top.addView(iconButton(R.drawable.ic_tray, "Downloads") { show("downloads") })
        top.addView(iconButton(R.drawable.ic_settings, "Settings") { show("settings") })
        c.addView(top)

        // centre
        val mid = col().apply { gravity = Gravity.CENTER_VERTICAL; layoutParams = lp(-1, 0, 1f) }
        mid.addView(text("Paste a link", 34f, bold = true))
        mid.addView(text("YouTube, Facebook, TikTok, Instagram, X and 1,000+ more sites.", 15f, MUTED).apply { setPadding(0, dp(8), 0, dp(22)); setLineSpacing(0f, 1.2f) })
        mid.addView(text("Link", 13f, MUTED).apply { setPadding(0, 0, 0, dp(8)) })
        val field = row().apply { background = round(CARD, 16, BORDER); setPadding(dp(16), dp(6), dp(6), dp(6)) }
        val edit = EditText(this).apply {
            hint = "https://"; setHintTextColor(FAINT); setTextColor(INK); textSize = 16f; background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 4; imeOptions = EditorInfo.IME_ACTION_DONE
            layoutParams = lp(0, -2, 1f); minHeight = dp(44); setPadding(0, 0, dp(8), 0)
            contentDescription = "Link"
        }
        urlEdit = edit
        field.addView(edit)
        val paste = row().apply {
            background = round(CHIP, 12); setPadding(dp(14), 0, dp(14), 0); layoutParams = lp(-2, dp(44))
            isClickable = true; contentDescription = "Paste"
            addView(icon(R.drawable.ic_clip, INK, 16))
            addView(text("Paste", 14f, semi = true).apply { setPadding(dp(6), 0, 0, 0) })
            setOnClickListener { pasteClipboard() }
        }
        field.addView(paste)
        mid.addView(field)

        val btns = row().apply { setPadding(0, dp(22), 0, 0) }
        btns.addView(bigButton(true).apply { layoutParams = lp(0, dp(116), 1f).apply { marginEnd = dp(6) } })
        btns.addView(bigButton(false).apply { layoutParams = lp(0, dp(116), 1f).apply { marginStart = dp(6) } })
        mid.addView(btns)
        c.addView(mid)

        // active download card (only while something is in the queue)
        val card = col().apply { background = round(CARD, 18, BORDER); setPadding(dp(14), dp(14), dp(14), dp(10)); visibility = View.GONE }
        val headRow = row()
        activeHead = text("", 13f, SOFT, semi = true).apply { layoutParams = lp(0, -2, 1f) }
        headRow.addView(activeHead)
        headRow.addView(text("See all", 13f, ACCENT_L, semi = true).apply { setPadding(dp(8), dp(4), 0, dp(4)); setOnClickListener { show("downloads") } })
        card.addView(headRow)
        val body = row().apply { setPadding(0, dp(10), 0, 0) }
        activeTile = FrameLayout(this).apply { background = round(TILE_V, 12); layoutParams = lp(dp(44), dp(44)) }
        activeIcon = icon(R.drawable.ic_video, ACCENT_L).apply { layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER) }
        activeTile!!.addView(activeIcon)
        body.addView(activeTile)
        val info = col().apply { layoutParams = lp(0, -2, 1f); setPadding(dp(12), 0, dp(4), 0) }
        activeTitle = text("", 14f, semi = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        activeBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; progressTintList = ColorStateList.valueOf(ACCENT); progressBackgroundTintList = ColorStateList.valueOf(CHIP)
            layoutParams = lp(-1, dp(6)).apply { topMargin = dp(6); bottomMargin = dp(6) }
        }
        activeMeta = text("", 12f, MUTED).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        info.addView(activeTitle); info.addView(activeBar); info.addView(activeMeta)
        body.addView(info)
        body.addView(iconButton(R.drawable.ic_close, "Cancel download", MUTED) {
            DLQueue.jobs.firstOrNull { it.status == DLQueue.Status.RUNNING }?.let { DLQueue.cancel(it); DLQueue.save(this) }
        })
        card.addView(body)
        activeCard = card
        c.addView(card)
        root.addView(c, FrameLayout.LayoutParams(-1, -1))
    }

    private fun bigButton(video: Boolean): LinearLayout = col().apply {
        background = if (video) round(ACCENT, 20) else round(CARD, 20, BORDER)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        isClickable = true; isFocusable = true
        contentDescription = if (video) "Download video" else "Download audio"
        addView(icon(if (video) R.drawable.ic_video else R.drawable.ic_music, if (video) Color.WHITE else ACCENT_L, 28))
        addView(View(this@MainActivity).apply { layoutParams = lp(1, 0, 1f) })
        addView(text(if (video) "Video" else "Audio", 20f, if (video) Color.WHITE else INK, bold = true))
        addView(text(if (video) "MP4 · 1080p" else "MP3 · $abr kbps", 12f, if (video) Color.WHITE else MUTED, semi = video))
        setOnClickListener { enqueue(!video) }
    }

    private fun pasteClipboard() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val t = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
        val urls = extractUrls(t)
        if (urls.isEmpty()) { Toast.makeText(this, "No link in clipboard", Toast.LENGTH_SHORT).show(); return }
        val cur = urlEdit?.text?.toString()?.trim() ?: ""
        urlEdit?.setText((if (cur.isEmpty()) "" else cur + "\n") + urls.joinToString("\n"))
        urlEdit?.setSelection(urlEdit?.text?.length ?: 0)
    }

    private fun enqueue(audio: Boolean) {
        val urls = extractUrls(urlEdit?.text?.toString() ?: "")
        if (urls.isEmpty()) { Toast.makeText(this, "Paste a link first", Toast.LENGTH_SHORT).show(); return }
        prefs.edit().putBoolean("lastAudio", audio).apply()
        val n = DLQueue.add(this, urls, audio, 1080, playlist, abr)
        urlEdit?.setText("")
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken, 0)
        DownloadService.kick(this)
        Toast.makeText(this, if (n == 1) "Added to downloads" else if (n > 1) "$n links added" else "Already in the queue", Toast.LENGTH_SHORT).show()
        refresh()
    }

    // ---------- Downloads ----------
    private var listBox: LinearLayout? = null
    private var chipViews = mutableListOf<Pair<String, TextView>>()

    private fun buildDownloads() {
        val c = col().apply { setPadding(dp(16), dp(12), dp(16), dp(16)) }
        c.addView(header("Downloads"))
        val chips = row().apply { setPadding(dp(4), dp(12), 0, dp(8)) }
        chipViews.clear()
        for (f in listOf("all", "video", "audio")) {
            val tv = text("", 13f, semi = true).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), 0, dp(16), 0)
                layoutParams = lp(-2, dp(36)).apply { marginEnd = dp(8) }
                setOnClickListener { filter = f; renderList() }
            }
            chipViews += f to tv; chips.addView(tv)
        }
        c.addView(chips)
        val box = col()
        listBox = box
        c.addView(ScrollView(this).apply { layoutParams = lp(-1, 0, 1f); addView(box) })
        c.addView(text("Saved in Download / All Site Download.", 12f, FAINT).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) })
        root.addView(c, FrameLayout.LayoutParams(-1, -1))
        renderList()
    }

    private fun renderList() {
        val box = listBox ?: return
        shownHistoryVersion = DLQueue.historyVersion
        box.removeAllViews()
        val all = History.load(this)
        val counts = mapOf("all" to all.size, "video" to all.count { !it.mime.startsWith("audio") }, "audio" to all.count { it.mime.startsWith("audio") })
        chipViews.forEach { (f, tv) ->
            tv.text = f.replaceFirstChar { it.uppercase() } + " · " + counts[f]
            val on = f == filter
            tv.background = if (on) round(INK, 18) else round(BG, 18, BORDER)
            tv.setTextColor(if (on) BG else SOFT)
        }
        // queue: waiting, running, failed
        val pending = DLQueue.jobs.filter { it.status != DLQueue.Status.DONE }
        if (pending.isNotEmpty()) {
            box.addView(text("IN PROGRESS", 12f, FAINT, semi = true).apply { setPadding(dp(4), dp(8), 0, dp(4)); letterSpacing = 0.04f })
            pending.forEach { box.addView(jobRow(it)) }
            box.addView(text("SAVED", 12f, FAINT, semi = true).apply { setPadding(dp(4), dp(16), 0, dp(4)); letterSpacing = 0.04f })
        }
        val items = all.filter { when (filter) { "video" -> !it.mime.startsWith("audio"); "audio" -> it.mime.startsWith("audio"); else -> true } }
        if (items.isEmpty()) box.addView(text("Nothing here yet.", 14f, MUTED).apply { setPadding(dp(4), dp(16), 0, 0) })
        items.forEach { box.addView(fileRow(it)) }
    }

    private fun tile(audio: Boolean, error: Boolean = false) = FrameLayout(this).apply {
        background = round(if (audio) TILE_A else TILE_V, 12); layoutParams = lp(dp(48), dp(48))
        addView(icon(if (error) R.drawable.ic_alert else if (audio) R.drawable.ic_music else R.drawable.ic_video,
            if (error) ACCENT_L else if (audio) AUDIO_L else ACCENT_L).apply { layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER) })
    }

    private fun fileRow(it: Item): View {
        val audio = it.mime.startsWith("audio")
        val r = row().apply {
            setPadding(dp(4), dp(10), 0, dp(10)); background = GradientDrawable().apply { setColor(BG) }
            isClickable = true; setOnClickListener { _ -> open(it, false) }
        }
        r.addView(tile(audio))
        val info = col().apply { layoutParams = lp(0, -2, 1f); setPadding(dp(12), 0, dp(4), 0) }
        info.addView(text(it.name.substringBeforeLast('.').replace(Regex("""\s*\[[^\]]+\]$"""), ""), 15f, semi = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        val meta = (if (audio) "Audio · MP3" else "Video · MP4") + (fmtSize(it.size).let { s -> if (s.isEmpty()) "" else " · $s" })
        info.addView(text(meta, 12f, MUTED).apply { setPadding(0, dp(3), 0, 0) })
        r.addView(info)
        lateinit var more: FrameLayout
        more = iconButton(R.drawable.ic_more, "More options", MUTED) {
            PopupMenu(this, more).apply {
                menu.add(0, 1, 0, "Open"); menu.add(0, 2, 1, "Share"); menu.add(0, 3, 2, "Delete")
                setOnMenuItemClickListener { m ->
                    when (m.itemId) { 1 -> open(it, false); 2 -> open(it, true); 3 -> delete(it) }
                    true
                }
            }.show()
        }
        r.addView(more)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(r)
            addView(View(this@MainActivity).apply { setBackgroundColor(DIV); layoutParams = lp(-1, dp(1)) })
        }
    }

    private fun jobRow(j: DLQueue.Job): View {
        val err = j.status == DLQueue.Status.ERROR
        val r = row().apply {
            setPadding(dp(4), dp(10), 0, dp(10))
            if (err) { isClickable = true; setOnClickListener { showError(j) } }
        }
        r.addView(tile(j.audio, err))
        val info = col().apply { layoutParams = lp(0, -2, 1f); setPadding(dp(12), 0, dp(4), 0) }
        val host = try { Uri.parse(j.url).host?.removePrefix("www.")?.removePrefix("m.") ?: "" } catch (_: Exception) { "" }
        info.addView(text(j.title.ifEmpty { host.ifEmpty { j.url } }, 15f, semi = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        val st = when (j.status) {
            DLQueue.Status.WAITING -> "Waiting"
            DLQueue.Status.RUNNING -> j.detail.ifBlank { "Starting..." }
            DLQueue.Status.ERROR -> j.detail.ifBlank { "Failed" }
            DLQueue.Status.CANCELED -> "Stopped"
            DLQueue.Status.DONE -> "Done"
        }
        info.addView(text(st, 12f, if (err) ACCENT_L else MUTED).apply { setPadding(0, dp(3), 0, 0); maxLines = 3 })
        r.addView(info)
        if (j.status == DLQueue.Status.ERROR || j.status == DLQueue.Status.CANCELED) {
            r.addView(iconButton(R.drawable.ic_refresh, "Retry", SOFT) { DLQueue.retry(this, j); DownloadService.kick(this); renderList() })
            r.addView(iconButton(R.drawable.ic_close, "Remove", MUTED) { DLQueue.remove(this, j); renderList() })
        } else r.addView(iconButton(R.drawable.ic_close, "Cancel", MUTED) { DLQueue.cancel(j); DLQueue.save(this); renderList() })
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(r); addView(View(this@MainActivity).apply { setBackgroundColor(DIV); layoutParams = lp(-1, dp(1)) })
        }
    }

    private fun showError(j: DLQueue.Job) {
        val msg = j.raw.ifBlank { j.detail } + "\n\nLink: " + j.url
        android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Download error")
            .setMessage(msg)
            .setPositiveButton("Copy") { _, _ ->
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("ASD error", msg))
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun open(it: Item, share: Boolean) {
        try {
            val uri = Uri.parse(it.uri)
            val i = if (share) Intent(Intent.ACTION_SEND).apply { type = it.mime; putExtra(Intent.EXTRA_STREAM, uri) }
            else Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, it.mime) }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(if (share) Intent.createChooser(i, "Share") else i)
        } catch (e: Exception) {
            Toast.makeText(this, "Can't open this file. Find it in Download / All Site Download.", Toast.LENGTH_LONG).show()
        }
    }

    private fun delete(it: Item) {
        try { contentResolver.delete(Uri.parse(it.uri), null, null) } catch (_: Exception) { }
        try { if (it.uri.startsWith("file:")) java.io.File(Uri.parse(it.uri).path ?: "").delete() } catch (_: Exception) { }
        History.remove(this, it)
        renderList()
        Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
    }

    // ---------- Settings ----------
    private fun buildSettings() {
        val c = col().apply { setPadding(dp(16), dp(12), dp(16), dp(16)) }
        c.addView(header("Settings"))
        fun section(t: String) = text(t, 12f, FAINT, semi = true).apply { letterSpacing = 0.04f; setPadding(dp(4), dp(18), 0, dp(8)) }
        fun group() = col().apply { background = round(CARD, 18, BORDER) }
        fun divider() = View(this).apply { setBackgroundColor(Color.parseColor("#222A38")); layoutParams = lp(-1, dp(1)) }
        fun twoLine(title: String, sub: String) = col().apply {
            layoutParams = lp(0, -2, 1f)
            addView(text(title, 15f, semi = true)); addView(text(sub, 12f, MUTED).apply { setPadding(0, dp(2), 0, 0) })
        }

        c.addView(section("DOWNLOADS"))
        val g1 = group()
        g1.addView(row().apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(twoLine("Video quality", "Always the best up to 1080p")); addView(text("1080p", 14f, SOFT, semi = true))
        })
        g1.addView(divider())
        val aq = col().apply { setPadding(dp(16), dp(14), dp(16), dp(14)) }
        aq.addView(text("Audio quality (MP3)", 15f, semi = true))
        val chips = row().apply { setPadding(0, dp(10), 0, 0) }
        listOf(128, 192, 320).forEachIndexed { i, k ->
            val on = k == abr
            chips.addView(text("$k kbps", 13f, if (on) Color.WHITE else SOFT, semi = true).apply {
                gravity = Gravity.CENTER; background = if (on) round(ACCENT, 12) else round(CARD, 12, BORDER)
                layoutParams = lp(0, dp(44), 1f).apply { if (i > 0) marginStart = dp(8) }
                setOnClickListener { abr = k; prefs.edit().putInt("abr", k).apply(); show("settings") }
            })
        }
        aq.addView(chips)
        g1.addView(aq)
        g1.addView(divider())
        g1.addView(row().apply {
            setPadding(dp(16), dp(14), dp(16), dp(14)); isClickable = true
            addView(twoLine("Full playlist", "Download every video in a playlist link"))
            addView(android.widget.Switch(this@MainActivity).apply {
                isChecked = playlist; contentDescription = "Full playlist"
                thumbTintList = ColorStateList.valueOf(SOFT)
                trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(ACCENT, BORDER))
                setOnCheckedChangeListener { _, ch -> playlist = ch; prefs.edit().putBoolean("playlist", ch).apply() }
            })
        })
        c.addView(g1)

        c.addView(section("APP"))
        val g2 = group()
        g2.addView(row().apply {
            setPadding(dp(16), dp(14), dp(12), dp(14)); isClickable = true
            val sub = when { updating -> "Updating..."; updateNote.isNotEmpty() -> updateNote; ytVersion.isNotEmpty() -> "Fixes sites that stopped working · yt-dlp $ytVersion"; else -> "Fixes sites that stopped working" }
            addView(twoLine("Update downloader", sub))
            addView(icon(R.drawable.ic_refresh, MUTED, 20))
            setOnClickListener { update() }
        })
        g2.addView(divider())
        g2.addView(row().apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(text("Save to", 15f, semi = true).apply { layoutParams = lp(0, -2, 1f) })
            addView(text("Download / All Site Download", 13f, MUTED))
        })
        c.addView(g2)

        c.addView(section("SUPPORT"))
        val g3 = group().apply { setPadding(dp(16), dp(16), dp(16), dp(16)) }
        val sup = row().apply { gravity = Gravity.TOP }
        sup.addView(FrameLayout(this).apply {
            background = round(TILE_V, 12); layoutParams = lp(dp(44), dp(44))
            addView(icon(R.drawable.ic_heart, ACCENT_L).apply { layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER) })
        })
        sup.addView(col().apply {
            layoutParams = lp(0, -2, 1f); setPadding(dp(12), 0, 0, 0)
            addView(text("Support ASD", 15f, semi = true))
            addView(text("ASD is free and has no ads. If it saves you time, you can buy DoNic Apps a coffee.", 12f, MUTED).apply { setPadding(0, dp(2), 0, 0); setLineSpacing(0f, 1.15f) })
        })
        g3.addView(sup)
        g3.addView(row().apply {
            setPadding(0, dp(14), 0, 0)
            addView(pill("GCash", true) { showGcash() }.apply { layoutParams = lp(0, dp(44), 1f).apply { marginEnd = dp(4) } })
            addView(pill("PayPal", false) { showPaypal() }.apply { layoutParams = lp(0, dp(44), 1f).apply { marginStart = dp(4) } })
        })
        c.addView(g3)

        c.addView(View(this).apply { layoutParams = lp(1, 0, 1f) })
        c.addView(text("ASD $appVersion · Public videos only. Download only what you own or have permission to save.", 12f, FAINT).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.2f); setPadding(0, dp(16), 0, 0) })
        root.addView(ScrollView(this).apply { isFillViewport = true; addView(c, ViewGroup.LayoutParams(-1, -1)) }, FrameLayout.LayoutParams(-1, -1))
    }

    // ---------- Support (donations) ----------
    private val appVersion by lazy {
        try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    }

    private fun pill(t: String, filled: Boolean, onClick: () -> Unit) = text(t, 14f, if (filled) Color.WHITE else INK, bold = true).apply {
        gravity = Gravity.CENTER; contentDescription = t
        background = if (filled) round(ACCENT, 12) else round(CARD, 12, BORDER)
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun showGcash() = showQrSheet(
        title = "Donate with GCash",
        sub = "Save the QR, then in GCash tap QR and upload the saved picture. Works with Maya and bank apps too (InstaPay). Any amount helps.",
        qr = R.drawable.donate_gcash, qrDesc = "GCash QR code", label = "DoNic Apps · GCash",
        fileName = "ASD GCash QR.png", openLabel = "Open GCash"
    ) { openGcash() }

    private fun showPaypal() = showQrSheet(
        title = "Donate with PayPal",
        sub = "Scan this QR with the PayPal app on another phone, or tap Open PayPal. Any amount helps.",
        qr = R.drawable.donate_paypal, qrDesc = "PayPal QR code", label = "DoNic Apps · PayPal",
        fileName = "ASD PayPal QR.png", openLabel = "Open PayPal"
    ) { openUrl(PAYPAL_URL) }

    private fun showQrSheet(title: String, sub: String, qr: Int, qrDesc: String, label: String, fileName: String, openLabel: String, onOpen: () -> Unit) {
        val d = android.app.Dialog(this)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val r = dp(24).toFloat()
        val bottomPad = dp(22)
        val sheet = col().apply {
            background = GradientDrawable().apply { setColor(CARD); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
            setPadding(dp(20), dp(10), dp(20), bottomPad)
            setOnApplyWindowInsetsListener { v, ins ->
                val nav = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
                          else @Suppress("DEPRECATION") ins.systemWindowInsetBottom
                v.setPadding(dp(20), dp(10), dp(20), bottomPad + nav); ins
            }
        }
        sheet.addView(View(this).apply {
            background = round(BORDER, 2)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) }
        })
        sheet.addView(text(title, 20f, bold = true))
        sheet.addView(text(sub, 13f, MUTED).apply { setPadding(0, dp(4), 0, 0); setLineSpacing(0f, 1.2f) })
        sheet.addView(FrameLayout(this).apply {
            background = round(Color.WHITE, 16); setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(216), dp(216)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(18) }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(qr); contentDescription = qrDesc; scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = FrameLayout.LayoutParams(-1, -1)
            })
        })
        sheet.addView(text(label, 14f, semi = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) })
        sheet.addView(row().apply {
            setPadding(0, dp(16), 0, 0)
            addView(pill("Save QR", false) { saveQr(qr, fileName) }.apply { layoutParams = lp(0, dp(48), 1f).apply { marginEnd = dp(4) } })
            addView(pill(openLabel, true) { onOpen() }.apply { layoutParams = lp(0, dp(48), 1f).apply { marginStart = dp(4) } })
        })
        sheet.addView(text("Thank you for supporting ASD ♥", 12f, FAINT).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) })
        d.setContentView(sheet)
        d.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            decorView.setPadding(0, 0, 0, 0)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.55f)
            setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        d.show()
    }

    private var savingQr = false

    private fun saveQr(res: Int, fileName: String) {
        if (savingQr) return  // ignore double taps
        savingQr = true
        // Own thread: the shared `bg` queue can be busy for a long time (engine setup, yt-dlp update).
        Thread {
            var pending: Uri? = null
            val msg = try {
                if (Build.VERSION.SDK_INT >= 29) {
                    val coll = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val rel = android.os.Environment.DIRECTORY_PICTURES + "/ASD/"
                    val exists = contentResolver.query(coll, arrayOf(android.provider.MediaStore.Images.Media._ID),
                        "${android.provider.MediaStore.Images.Media.DISPLAY_NAME}=? AND ${android.provider.MediaStore.Images.Media.RELATIVE_PATH}=?",
                        arrayOf(fileName, rel), null)?.use { it.count > 0 } ?: false
                    if (!exists) {
                        val v = android.content.ContentValues().apply {
                            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
                            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, rel)
                            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                        }
                        val uri = contentResolver.insert(coll, v) ?: throw IllegalStateException("no uri")
                        pending = uri
                        contentResolver.openOutputStream(uri)!!.use { out -> resources.openRawResource(res).use { it.copyTo(out) } }
                        v.clear(); v.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                        contentResolver.update(uri, v, null, null)
                        pending = null
                    }
                    "QR saved in Pictures / ASD"
                } else {
                    if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                        ui.post { requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1) }
                        "Allow storage, then tap Save QR again"
                    } else {
                        @Suppress("DEPRECATION")
                        val dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "ASD")
                        dir.mkdirs()
                        val f = java.io.File(dir, fileName)
                        if (!f.exists()) f.outputStream().use { out -> resources.openRawResource(res).use { it.copyTo(out) } }
                        android.media.MediaScannerConnection.scanFile(this, arrayOf(f.absolutePath), arrayOf("image/png"), null)
                        "QR saved in Pictures / ASD"
                    }
                }
            } catch (e: Exception) {
                pending?.let { try { contentResolver.delete(it, null, null) } catch (_: Exception) { } }
                "Couldn't save the QR. Take a screenshot instead."
            }
            ui.post { savingQr = false; Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
        }.start()
    }

    private fun openGcash() {
        val i = packageManager.getLaunchIntentForPackage(GCASH_PKG)
        if (i != null) try { startActivity(i); return } catch (_: Exception) { }
        Toast.makeText(this, "GCash isn't installed. You can scan the QR with Maya or your bank app.", Toast.LENGTH_LONG).show()
    }

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_: Exception) { Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show() }
    }

    private fun update() {
        if (updating) return
        if (DownloadService.running) { Toast.makeText(this, "Wait for downloads to finish first", Toast.LENGTH_SHORT).show(); return }
        updating = true; updateNote = ""; show("settings")
        bg.execute {
            try {
                Engine.init(this)
                val r = YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel._STABLE)
                ytVersion = YoutubeDL.getInstance().versionName(applicationContext) ?: ytVersion
                updateNote = (if (r == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) "Already up to date" else "Updated") + " · yt-dlp $ytVersion"
            } catch (e: Exception) {
                updateNote = "Update failed. Check your internet."
            }
            updating = false
            ui.post { if (page == "settings") show("settings") }
        }
    }

    // ---------- live refresh ----------
    private val tick = object : Runnable { override fun run() { refresh(); ui.postDelayed(this, 500) } }
    override fun onResume() { super.onResume(); ui.post(tick) }
    override fun onPause() { super.onPause(); ui.removeCallbacks(tick) }

    private var lastJobSig = ""
    private fun refresh() {
        when (page) {
            "home" -> {
                val card = activeCard ?: return
                val jobs = DLQueue.jobs.filter { it.status == DLQueue.Status.WAITING || it.status == DLQueue.Status.RUNNING }
                val running = jobs.firstOrNull { it.status == DLQueue.Status.RUNNING } ?: jobs.firstOrNull()
                if (running == null) { card.visibility = View.GONE; return }
                card.visibility = View.VISIBLE
                activeHead?.text = "Downloading · ${jobs.size} in queue"
                val host = try { Uri.parse(running.url).host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
                activeTitle?.text = running.title.ifEmpty { host }
                activeMeta?.text = if (running.status == DLQueue.Status.WAITING) "Waiting" else running.detail.ifBlank { "Starting..." }
                val bar = activeBar!!
                if (running.progress <= 0f) bar.isIndeterminate = true else { bar.isIndeterminate = false; bar.progress = (running.progress * 10).toInt() }
                activeTile?.background = round(if (running.audio) TILE_A else TILE_V, 12)
                activeIcon?.setImageResource(if (running.audio) R.drawable.ic_music else R.drawable.ic_video)
                activeIcon?.imageTintList = ColorStateList.valueOf(if (running.audio) AUDIO_L else ACCENT_L)
            }
            "downloads" -> {
                val sig = DLQueue.jobs.joinToString { "${it.id}:${it.status}:${it.detail}:${it.title}" }
                if (sig != lastJobSig || shownHistoryVersion != DLQueue.historyVersion) { lastJobSig = sig; renderList() }
            }
        }
    }
}
