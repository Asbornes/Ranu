package id.ranu.download

import android.app.AlertDialog
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.*
import kotlin.concurrent.thread

private class Session {
    var url = ""
    var video: Video? = null
    var type = "MP4"
    var size: Size? = null
    var caption: Caption? = null
    var sub = "SRT"
    var bitrate = "192"
    var busy = false
    var status = ""
    var error = ""
    var inspecting = false
    var generation = 0
    var tab = 0
    var updateStarted = false
    var lastClip = ""
    var change: (() -> Unit)? = null
    val main = Handler(Looper.getMainLooper())

    fun run(label: String, work: () -> (() -> Unit)) {
        if (busy) return
        busy = true
        status = label
        change?.invoke()
        thread {
            val result = runCatching(work)
            main.post {
                busy = false
                result.onSuccess { it() }.onFailure {
                    status = "Gagal. " + (it.message?.takeLast(600) ?: "Coba lagi.")
                }
                change?.invoke()
            }
        }
    }
    fun progress(message: String) = main.post { status = message; change?.invoke() }
}
class MainActivity : Activity() {
    private lateinit var s: Session
    private lateinit var page: LinearLayout
    private lateinit var field: EditText
    private lateinit var inspect: Button
    private lateinit var options: LinearLayout
    private lateinit var status: TextView
    private val images = java.util.concurrent.Executors.newFixedThreadPool(2)
    private var cachedPreview: Pair<String,android.graphics.Bitmap>? = null
    private var historyGeneration = 0
    private val tabs = mutableListOf<Button>()
    private lateinit var downloadPage: LinearLayout
    private lateinit var history: LinearLayout
    private lateinit var cancel: Button
    private val pending = Runnable { analyze(false) }
    private var hadTransfer = false
    private lateinit var preferencesPage: LinearLayout
    private lateinit var historyRows: LinearLayout
    private lateinit var progress: ProgressBar
    private lateinit var scroll: ScrollView
    private var historyItems = emptyList<Saved>()
    private var search = ""
    private var source = "Semua"
    private var clipboardChecked = false
    private var awaitingStartup = true
    private val dark get() = when (settings.getString("theme","Ikuti Sistem")) {
        "Gelap" -> true
        "Terang" -> false
        else -> resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    private val forest get() = if (dark) 0xff247660.toInt() else 0xff12745d.toInt()
    private val ink get() = if (dark) 0xffe8f4ef.toInt() else 0xff172c25.toInt()
    private val paper get() = if (dark) 0xff111b18.toInt() else 0xfff3f7f5.toInt()
    private val surface get() = if (dark) 0xff202f29.toInt() else Color.WHITE
    private val muted get() = if (dark) 0xffabc0b6.toInt() else 0xff50665c.toInt()
    private val lime get() = if (dark) 0xff30483d.toInt() else 0xffdcf4e9.toInt()
    private var rendered: Video? = null
    private var previousBusy: Boolean? = null
    private val ctx: Context get() = applicationContext
    private fun dp(n: Int) = (resources.displayMetrics.density*n+0.5f).toInt()
    private fun bg(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun stack() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun LinearLayout.space(v: View, top: Int = 0) {
        addView(v, LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(top) })
    }
    private fun label(str: String, size: Int, color: Int = ink, bold: Boolean = false) =
        TextView(this).apply {
            text = str; textSize = size.toFloat(); setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    private fun button(str: String, primary: Boolean = true, action: () -> Unit) = Button(this).apply {
        text = str; isAllCaps = false; minHeight = dp(48)
        setTextColor(if (primary) Color.WHITE else ink)
        background = bg(forest,14)
        backgroundTintList = ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(Color.rgb(170,184,173), if (primary) forest else lime))
        setOnClickListener { action() }
    }
    override fun onCreate(state: Bundle?) {
        setTheme(if (dark) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
        super.onCreate(state)
        s = lastNonConfigurationInstance as? Session ?: Session().apply {
            url = state?.getString("link") ?: intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        }
        window.statusBarColor = forest
        window.navigationBarColor = forest
        val root = stack().apply { setBackgroundColor(paper) }
        scroll = ScrollView(this)
        page = stack().apply { setPadding(dp(16),dp(18),dp(16),dp(24)); isFocusableInTouchMode = true }
        scroll.addView(page)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        val hero = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ranu) },dp(36),dp(36))
            addView(label("  Ranu",26,ink,true))
        }
        page.space(hero)
        val tabRow = LinearLayout(this).apply {
            setBackgroundColor(surface)
            setPadding(dp(6),dp(6),dp(6),dp(6))
        }
        for ((index,name) in listOf("Unduh","Riwayat","Pengaturan").withIndex()) {
            val tab = button(name,false) {
                s.tab = index
                showTab()
                scroll.scrollTo(0,0)
            }
            tabs.add(tab)
            tabRow.addView(tab,LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd = dp(4) })
        }
        root.space(tabRow)
        downloadPage = stack()
        history = stack()
        page.space(downloadPage)
        page.space(history)
        preferencesPage = stack(); page.space(preferencesPage)
        val inputCard = stack().apply {
            background = bg(surface,16)
            setPadding(dp(14),dp(12),dp(14),dp(12))
        }
        downloadPage.space(inputCard,16)
        inputCard.space(label("Tempel tautan video",16,ink,true))
        field = EditText(this).apply {
            setSingleLine(); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            hint = "Tempel tautan video di sini"; setText(s.url)
            setTextColor(ink); setTextSize(16f); setSelectAllOnFocus(true)
        }
        field.background = bg(paper,10)
        field.setPadding(dp(14),dp(12),dp(14),dp(12))
        inputCard.space(field,8)
        status = label("",14,muted).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        inputCard.space(status,8)
        progress = ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal)
        progress.progressTintList = ColorStateList.valueOf(forest)
        downloadPage.space(progress,8)
        options = stack(); downloadPage.space(options,8)
        inspect = button("Unduh sekarang") {
            val v = s.video
            when {
                s.url.isBlank() -> popup("Tempel tautan video terlebih dahulu.")
                link() == null -> invalidLink()
                v != null -> download(v)
                s.error.isNotBlank() -> { popup(s.error); analyze(false) }
                s.inspecting -> popup("Tautan sedang diperiksa. Tunggu pratinjau muncul.")
                else -> analyze(true)
            }
        }
        downloadPage.space(inspect,8)
        cancel = button("Batalkan unduhan",false) { DownloadService.active?.let { DownloadService.cancel(it) } }
        downloadPage.space(cancel)
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(t: CharSequence?,start: Int,count: Int,after: Int) {}
            override fun onTextChanged(t: CharSequence?,start: Int,before: Int,count: Int) {
                if (DownloadService.active != null) return
                s.url = t.toString()
                s.generation++; s.inspecting = false; s.video = null; s.error = ""; s.status = ""
                DownloadService.status = ""
                schedule()
                refresh()
            }
            override fun afterTextChanged(t: android.text.Editable?) {}
        })
        DownloadService.changed = ::refresh
        s.change = ::refresh
        showTab()
        if (!s.updateStarted && DownloadService.active == null) {
            s.updateStarted = true
            val session = s
            val app = ctx
            session.run("Memeriksa pembaruan mesin unduh…") {
                val ok = runCatching { Engine.update(app) }.isSuccess
                val finish: () -> Unit = {
                    session.status = if (ok) "" else "Pembaruan belum tersedia. Menggunakan mesin yang terpasang."
                }
                finish
            }
        }
        refresh()
    }
    override fun onRetainNonConfigurationInstance(): Any = s
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("link", s.url) }
    override fun onDestroy() {
        s.main.removeCallbacks(pending)
        images.shutdownNow()
        s.change = null
        DownloadService.changed = null
        super.onDestroy()
    }
    private fun popup(message: String) {
        AlertDialog.Builder(this).setMessage(message).setPositiveButton("Tutup",null).show()
    }
    private fun invalidLink() {
        val dialog = AlertDialog.Builder(this).setTitle("Tautan tidak valid")
            .setMessage("Tempel alamat video yang lengkap, diawali https:// atau http://.")
            .setNegativeButton("Tutup",null)
            .setPositiveButton("Ganti tautan") { _,_ ->
                field.requestFocus()
                field.selectAll()
                getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(field,1)
            }.create()
        dialog.show()
        dialog.window?.setGravity(android.view.Gravity.BOTTOM)
    }
    private fun schedule() {
        s.main.removeCallbacks(pending)
        if (link() != null) s.main.postDelayed(pending,550)
    }
    private fun link(): String? {
        return extractLink(s.url)
    }
    private fun extractLink(input: String): String? {
        val text = Regex("""https?://[^\s<>"]+""",RegexOption.IGNORE_CASE).find(input)?.value?.trimEnd('.',',',')') ?: return null
        return text.takeIf { runCatching { !java.net.URI(it).host.isNullOrBlank() }.getOrDefault(false) }
    }
    private fun analyze(explicit: Boolean) {
        val url = link() ?: return
        if (s.inspecting || s.busy) return
        s.main.removeCallbacks(pending)
        val session = s
        val app = ctx
        val generation = session.generation
        session.inspecting = true
        session.status = "Menyiapkan pratinjau…"
        refresh()
        thread {
            val result = runCatching { Engine.inspect(app,url) }
            session.main.post {
                if (generation != session.generation) return@post
                session.inspecting = false
                result.onSuccess { v ->
                    session.video = v; session.size = null; session.caption = null
                    session.type = if (v.hasVideo) "MP4" else "MP3"
                    session.error = ""; session.status = ""
                }.onFailure {
                    session.error = friendlyError(it); session.status = session.error
                    if (explicit && !isDestroyed && !isFinishing) popup(session.error)
                }
                session.change?.invoke()
            }
        }
    }
    override fun onStart() {
        super.onStart()
        clipboardChecked = false
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || clipboardChecked || !::field.isInitialized) return
        clipboardChecked = true
        if (!settings.getBoolean("clipboard",false) || DownloadService.active != null ||
            intent.action == Intent.ACTION_SEND) return
        val clip = getSystemService(android.content.ClipboardManager::class.java).primaryClip ?: return
        if (clip.itemCount == 0) return
        val url = extractLink(clip.getItemAt(0).text?.toString().orEmpty()) ?: return
        if (s.lastClip == url || link() == url) return
        s.lastClip = url
        field.setText(url)
        s.tab = 0
        showTab()
    }
    private fun settingsCard(title: String): LinearLayout {
        val card = stack().apply {
            setPadding(dp(16),dp(14),dp(16),dp(14))
            background = bg(surface,16)
            space(label(title,17,ink,true))
        }
        preferencesPage.space(card,12)
        return card
    }
    private fun toggle(card: LinearLayout, title: String, key: String) {
        card.space(Switch(this).apply {
            text = title
            setTextColor(ink)
            minHeight = dp(48)
            isChecked = settings.getBoolean(key,false)
            setOnCheckedChangeListener { _, value ->
                settings.edit().putBoolean(key,value).apply()
                if (key == "wifi" && value && !onWifi()) DownloadService.active?.let { DownloadService.cancel(it) }
                if (key == "clipboard" && value) clipboardChecked = false
            }
        },6)
    }
    private fun drawSettings() {
        preferencesPage.removeAllViews()
        preferencesPage.space(label("Pengaturan",24,ink,true),16)
        val storage = settingsCard("Lokasi penyimpanan")
        val folder = settings.getString("folder",null)
        storage.space(label(folder?.let { android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(it)) } ?: "Download/Ranu",15,muted),8)
        storage.space(button("Pilih folder",false) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),42)
        },8)
        if (folder != null) storage.space(button("Gunakan Download/Ranu",false) {
            settings.edit().remove("folder").apply()
            drawSettings()
        },6)
        toggle(settingsCard("Otomatisasi & clipboard"),"Deteksi Tautan Otomatis","clipboard")
        toggle(settingsCard("Jaringan & batasan data"),"Unduh Hanya Lewat Wi-Fi","wifi")
        val manage = settingsCard("Penyimpanan & riwayat")
        manage.space(button("Bersihkan Cache",false) {
            val app = ctx
            thread {
                val result = runCatching {
                    val dirs = app.cacheDir.listFiles().orEmpty().filter { it.isDirectory && it.name.startsWith("ranu-") }
                    for (dir in dirs) {
                        if (dir.name != "ranu-" + DownloadService.active?.id) check(dir.deleteRecursively())
                    }
                }
                runOnUiThread { if (!isDestroyed) popup(if (result.isSuccess) "Cache unduhan sudah dibersihkan." else "Sebagian cache gagal dibersihkan.") }
            }
        },8)
        manage.space(button("Hapus Semua Riwayat",false) {
            AlertDialog.Builder(this).setTitle("Hapus semua riwayat?")
                .setMessage("Semua catatan akan dihapus. File video dan audio tetap tersimpan di perangkat.")
                .setNegativeButton("Batal",null).setPositiveButton("Hapus riwayat") { _,_ ->
                    Library.clear(this); historyItems = emptyList(); popup("Riwayat sudah dikosongkan.")
                }.show()
        },6)
        val appearance = settingsCard("Tampilan & informasi aplikasi")
        val theme = settings.getString("theme","Ikuti Sistem") ?: "Ikuti Sistem"
        appearance.space(button("Tema · " + theme,false) {
            val modes = arrayOf("Terang","Gelap","Ikuti Sistem")
            AlertDialog.Builder(this).setTitle("Tema aplikasi").setSingleChoiceItems(modes,modes.indexOf(theme)) { dialog, i ->
                settings.edit().putString("theme",modes[i]).apply()
                dialog.dismiss()
                recreate()
            }.show()
        },8)
        appearance.space(label("Ranu 1.2",14,muted),10)
    }
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request,result,data)
        if (request != 42 || result != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            require(flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
            contentResolver.takePersistableUriPermission(uri,flags)
            settings.edit().putString("folder",uri.toString()).apply()
            drawSettings()
        }.onFailure { popup("Folder ini tidak memberi izin menulis. Pilih folder lain.") }
    }
    private fun showTab() {
        tabs.forEachIndexed { index, tab ->
            val selected = index == s.tab
            tab.isSelected = selected
            tab.backgroundTintList = ColorStateList.valueOf(if (selected) forest else surface)
            tab.setTextColor(if (selected) Color.WHITE else ink)
        }
        downloadPage.visibility = if (s.tab == 0) View.VISIBLE else View.GONE
        history.visibility = if (s.tab == 1) View.VISIBLE else View.GONE
        preferencesPage.visibility = if (s.tab == 2) View.VISIBLE else View.GONE
        if (s.tab == 1) drawHistory()
        if (s.tab == 2) drawSettings()
    }
    private fun refresh() {
        val job = DownloadService.active
        val busy = s.busy || job != null
        field.isEnabled = job == null; inspect.isEnabled = !busy
        if (awaitingStartup && !s.busy) {
            awaitingStartup = false
            if (s.video == null && !s.inspecting) schedule()
        }
        progress.visibility = if (job != null) View.VISIBLE else View.GONE
        val pct = Regex("""(\d+)%""").find(DownloadService.status)?.groupValues?.get(1)?.toIntOrNull()
        progress.isIndeterminate = pct == null
        if (pct != null) progress.progress = pct
        cancel.visibility = if (job != null) View.VISIBLE else View.GONE
        cancel.isEnabled = job != null && !job.saving && !job.cancelled
        status.text = DownloadService.status.ifBlank {
            s.status.ifBlank {
                when {
                    s.video != null -> "Tautan terdeteksi"
                    s.url.isNotBlank() && link() == null -> "Tautan tidak valid"
                    else -> ""
                }
            }
        }
        status.visibility = if (status.text.isBlank()) View.GONE else View.VISIBLE
        if (s.video !== rendered || previousBusy != busy) {
            rendered = s.video; previousBusy = busy
            drawOptions()
        }
        if (hadTransfer && job == null && s.tab == 1) drawHistory()
        hadTransfer = job != null
    }
    private fun <T> pick(box: LinearLayout, name: String, values: List<T>, current: T, apply: (T) -> Unit) {
        box.space(label(name,14,muted,true),12)
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,values.map { it.toString() })
        spinner.setSelection(values.indexOf(current).coerceAtLeast(0))
        spinner.isEnabled = !s.busy && DownloadService.active == null
        spinner.minimumHeight = dp(48)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(p: AdapterView<*>?) {}
            override fun onItemSelected(p: AdapterView<*>?,v: View?,pos: Int,id: Long) {
                if (spinner.isAttachedToWindow && !s.busy) apply(values[pos])
            }
        }
        box.space(spinner)
    }
    private fun drawOptions() {
        options.removeAllViews()
        val v = s.video ?: return
        val box = stack().apply {
            background = bg(surface,16); setPadding(dp(16),dp(16),dp(16),dp(14))
        }
        options.space(box)
        val summary = LinearLayout(this)
        val cover = stack()
        val metadata = stack().apply { setPadding(dp(10),0,0,0) }
        summary.addView(cover)
        summary.addView(metadata,LinearLayout.LayoutParams(0,-2,1f))
        box.space(summary)
        showThumbnail(cover,v)
        metadata.space(label(v.title,19,ink,true))
        if (v.author.isNotBlank()) metadata.space(label(v.author,14,muted),4)
        val details = label("",14,muted,true)
        metadata.space(details,8)
        fun estimate() {
            val bytes = when (s.type) {
                in Engine.videoTypes -> v.estimates[s.size ?: v.sizes.firstOrNull()]
                "FLAC","WAV" -> null
                else -> v.duration * s.bitrate.toLong() * 125
            }
            val length = if (v.duration > 0) "%d:%02d · ".format(v.duration/60,v.duration%60) else ""
            details.text = length + if (bytes != null && bytes > 0)
                "Sekitar " + android.text.format.Formatter.formatShortFileSize(this,bytes) else "Ukuran belum tersedia"
        }
        estimate()
        val types = (if (v.hasVideo) Engine.videoTypes else emptyList()) + (if (v.hasAudio) Engine.audioTypes else emptyList())
        pick(box,"Format keluaran",types,s.type) { if (s.type != it) { s.type = it; drawOptions() } }
        if (s.type in Engine.videoTypes) {
            val names = listOf("Terbaik yang tersedia") + v.sizes.map { it.toString() }
            pick(box,"Resolusi",names,s.size?.toString() ?: names.first()) { value -> s.size = v.sizes.find { it.toString() == value }; estimate() }
        } else if (s.type !in listOf("FLAC","WAV")) {
            pick(box,"Bitrate target (kbps)",listOf("96","128","192","256","320"),s.bitrate) { s.bitrate = it; estimate() }
        }
        if (v.captions.isEmpty()) box.space(label("Video ini tidak menyediakan subtitle.",14,muted),12)
        else {
            val names = listOf("Tanpa subtitle") + v.captions.map { it.toString() }
            pick(box,"Subtitle",names,s.caption?.toString() ?: names.first()) { value ->
                val next = v.captions.find { it.toString() == value }
                if (s.caption != next) { s.caption = next; drawOptions() }
            }
            if (s.caption != null) pick(box,"Format berkas subtitle",listOf("SRT","VTT"),s.sub) { s.sub = it }
        }
    }
    private fun download(v: Video) {
        if (settings.getBoolean("wifi",false) && !onWifi()) { popup("Sambungkan ke Wi-Fi untuk mengunduh."); return }
        val job = Transfer(v,s.type,s.size,s.caption,s.sub,s.bitrate)
        DownloadService.active = job
        DownloadService.status = "Menyiapkan unduhan…"
        runCatching { startForegroundService(Intent(this,DownloadService::class.java)) }
            .onFailure { DownloadService.active = null; DownloadService.status = friendlyError(it) }
        refresh()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),1)
    }
    private fun showThumbnail(box: LinearLayout, video: Video) {
        if (!video.thumbnail.startsWith("https://") && !video.thumbnail.startsWith("http://")) return
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Pratinjau " + video.title
            visibility = View.GONE
        }
        box.addView(image, LinearLayout.LayoutParams(dp(94),dp(118)).apply { bottomMargin = dp(12) })
        fun display(bitmap: android.graphics.Bitmap) {
            image.setImageBitmap(bitmap)
            image.visibility = View.VISIBLE
        }
        cachedPreview?.takeIf { it.first == video.thumbnail }?.let { display(it.second); return }
        images.execute {
            val bitmap = runCatching {
                val conn = java.net.URL(video.thumbnail).openConnection()
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                val bytes = conn.getInputStream().use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        check(output.size() + n <= 8 * 1024 * 1024)
                        output.write(buffer,0,n)
                    }
                    output.toByteArray()
                }
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                opts.inJustDecodeBounds = false
                opts.inSampleSize = 1
                while (maxOf(opts.outWidth,opts.outHeight) / opts.inSampleSize > 1024) opts.inSampleSize *= 2
                android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
            }.getOrNull()
            runOnUiThread {
                if (bitmap != null && !isDestroyed && s.video === video) {
                    cachedPreview = video.thumbnail to bitmap
                    display(bitmap)
                }
            }
        }
    }

    private fun drawHistory() {
        val generation = ++historyGeneration
        thread {
            val result = runCatching { Library.list(ctx) }
            runOnUiThread {
                if (isDestroyed || generation != historyGeneration) return@runOnUiThread
                history.removeAllViews()
                history.space(label("Riwayat unduhan",22,ink,true),18)
                result.onFailure { history.space(label("Riwayat gagal dibaca.",15,muted),12) }
                result.onSuccess { entries ->
                    historyItems = entries
                    val query = EditText(this).apply { hint = "Cari video yang sudah diunduh"; setSingleLine(); setText(search) }
                    history.space(query,8)
                    val filters = Spinner(this)
                    val sources = listOf("Semua") + entries.map { it.source }.filter { it.isNotEmpty() }.distinct()
                    filters.adapter = ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,sources)
                    if (source !in sources) source = "Semua"
                    filters.setSelection(sources.indexOf(source))
                    history.space(filters)
                    historyRows = stack(); history.space(historyRows)
                    query.addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(t:CharSequence?,start:Int,count:Int,after:Int) {}
                        override fun afterTextChanged(t:android.text.Editable?) {}
                        override fun onTextChanged(t:CharSequence?,start:Int,before:Int,count:Int) { search=t.toString(); filterHistory() }
                    })
                    filters.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onNothingSelected(p:AdapterView<*>?) {}
                        override fun onItemSelected(p:AdapterView<*>?,v:View?,pos:Int,id:Long) { source=sources[pos]; filterHistory() }
                    }
                    filterHistory()
                }
            }
        }
    }
    private fun filterHistory() {
        historyRows.removeAllViews()
        val matches = historyItems.filter { it.name.contains(search,true) && (source == "Semua" || it.source == source) }
        if (matches.isEmpty()) historyRows.space(label(if (historyItems.isEmpty()) "Belum ada riwayat unduhan." else "Tidak ada hasil.",16,muted),12)
        matches.forEach(::historyCard)
    }
    private fun historyCard(item: Saved) {
        val card = stack().apply {
            setPadding(dp(16),dp(14),dp(16),dp(12))
            background = bg(surface,16)
        }
        fun open() {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri,item.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                .onFailure { popup("Berkas tidak dapat dibuka. Periksa aplikasi pemutar di HP.") }
        }
        val row = LinearLayout(this)
        val info = stack()
        card.space(row)
        if (item.mime.startsWith("video/")) {
            val image = ImageView(this).apply {
                visibility = View.GONE
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "Putar " + item.name
                setOnClickListener { open() }
            }
            row.addView(image,LinearLayout.LayoutParams(dp(78),dp(96)).apply { marginEnd = dp(10) })
            images.execute {
                val bmp = runCatching { contentResolver.loadThumbnail(item.uri,android.util.Size(480,240),null) }.getOrNull()
                runOnUiThread {
                    if (bmp != null && image.isAttachedToWindow) {
                        image.setImageBitmap(bmp)
                        image.visibility = View.VISIBLE
                    }
                }
            }
        }
        row.addView(info,LinearLayout.LayoutParams(0,-2,1f))
        val title = label(item.name,17,ink,true)
        title.setOnClickListener { open() }
        info.space(title)
        if (item.source.isNotBlank()) info.space(label(item.source,14,muted),4)
        val actions = LinearLayout(this)
        actions.addView(button("Buka",false) { open() })
        actions.addView(button("Hapus",false) {
            AlertDialog.Builder(this).setTitle("Hapus berkas dari perangkat?")
                .setMessage(item.name).setNegativeButton("Batal",null)
                .setPositiveButton("Hapus") { _,_ ->
                    runCatching { deleteOutput(item.uri); Library.remove(this,item.uri) }
                        .onFailure { popup("Berkas gagal dihapus.") }
                    drawHistory()
                }.show()
        })
        info.space(actions,8)
        historyRows.space(card,10)
    }
}
