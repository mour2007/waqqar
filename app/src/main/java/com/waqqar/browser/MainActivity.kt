package com.waqqar.browser

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.*
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import android.app.Activity
import com.google.zxing.integration.android.IntentIntegrator
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

class MainActivity : Activity() {
    private val peach = Color.rgb(255, 190, 174)
    private val black = Color.rgb(8, 8, 10)
    private val panel = Color.rgb(29, 27, 29)
    private lateinit var root: LinearLayout
    private lateinit var webFrame: FrameLayout
    private lateinit var address: EditText
    private lateinit var tabLabel: TextView
    private lateinit var prefs: android.content.SharedPreferences
    private val tabs = mutableListOf<BrowserTab>()
    private var active = 0
    private var dark = true
    private var searchEngine = "Google"
    private var blockedCount = 0
    private val history = mutableListOf<String>()
    private val bookmarks = mutableListOf<String>()
    private val voiceRequestCode = 7412

    data class BrowserTab(val web: WebView, val incognito: Boolean, var title: String = "New tab")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("waqqar", MODE_PRIVATE)
        dark = prefs.getBoolean("dark", true)
        searchEngine = prefs.getString("engine", "Google") ?: "Google"
        history.addAll(prefs.getStringSet("history", emptySet()) ?: emptySet())
        bookmarks.addAll(prefs.getStringSet("bookmarks", emptySet()) ?: emptySet())
        buildShell()
        addTab(false)
    }

    private fun bg(color: Int, radius: Float, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = radius; if (stroke != Color.TRANSPARENT) setStroke(1, stroke) }

    private fun label(text: String, size: Float = 15f, color: Int = peach): TextView = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); gravity = Gravity.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun button(text: String, action: () -> Unit): TextView = label(text, 18f).apply {
        background = bg(0xCC282326.toInt(), 28f, 0x55FFFFFF); setPadding(15, 10, 15, 10)
        setOnClickListener { action() }
    }

    private fun buildShell() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (dark) black else 0xFFFFF4F0.toInt()) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(16, 12, 16, 8) }
        val brand = TextView(this).apply { text = "WAQQAR"; textSize = 21f; letterSpacing = .16f; typeface = Typeface.create("serif", Typeface.BOLD); setTextColor(if (dark) peach else black) }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        tabLabel = label("1 tab", 12f, if (dark) peach else black).apply { setPadding(12, 8, 12, 8); background = bg(if (dark) panel else 0xFFFFDDD4.toInt(), 22f); setOnClickListener { showTabs() } }
        top.addView(tabLabel)
        root.addView(top)

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12, 7, 12, 9) }
        address = EditText(this).apply {
            hint = "Search or enter address"; textSize = 14f; singleLine = true; imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(if (dark) Color.WHITE else black); setHintTextColor(0xFF999094.toInt()); setPadding(16, 0, 12, 0)
            background = bg(if (dark) 0xFF242124.toInt() else Color.WHITE, 25f, 0x55FFFFFF)
            setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) { navigate(text.toString()); true } else false }
        }
        bar.addView(address, LinearLayout.LayoutParams(0, 48, 1f))
        val go = button("↵") { navigate(address.text.toString()) }
        val mic = button("🎙") { startVoice() }
        bar.addView(go); bar.addView(mic)
        root.addView(bar)

        webFrame = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        root.addView(webFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(8, 8, 8, 12); background = bg(if (dark) 0xEE171518.toInt() else 0xEEFBE8E2.toInt(), 26f, 0x33FFFFFF) }
        val actions = listOf("‹" to { goBack() }, "›" to { goForward() }, "＋" to { addTab(false) }, "☆" to { addBookmark() }, "⋯" to { showMenu() })
        actions.forEach { (symbol, fn) -> bottom.addView(button(symbol, fn), LinearLayout.LayoutParams(0, 48, 1f)) }
        root.addView(bottom)
        setContentView(root)
    }

    private fun configureWeb(web: WebView, incognito: Boolean) {
        web.setBackgroundColor(Color.WHITE)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.settings.setSupportMultipleWindows(false)
        web.settings.cacheMode = if (incognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        if (incognito) { web.clearCache(true); web.clearHistory(); web.settings.setGeolocationEnabled(false) }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("http://") || url.startsWith("https://")) return false
                return try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))); true } catch (_: Exception) { true }
            }
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val host = request?.url?.host?.lowercase(Locale.ROOT) ?: return null
                if (isAdOrTracker(host)) {
                    blockedCount++
                    return WebResourceResponse("text/plain", "utf-8", 204, "No Content", mapOf("Access-Control-Allow-Origin" to "*"), "".byteInputStream())
                }
                return super.shouldInterceptRequest(view, request)
            }
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) { address.setText(url ?: "") }
            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    address.setText(url)
                    tabs.getOrNull(active)?.title = view?.title ?: url
                    if (tabs.getOrNull(active)?.incognito == false) { history.remove(url); history.add(0, url); persistLists() }
                }
            }
        }
        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType); addRequestHeader("User-Agent", userAgent)
                    setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType)); setDescription("Downloading with WAQQAR")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(url, contentDisposition, mimeType))
                }
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                toast("Download started")
            } catch (e: Exception) { toast("Download failed: ${e.message}") }
        }
    }

    private fun isAdOrTracker(host: String): Boolean {
        val domains = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "googletagmanager.com", "google-analytics.com", "facebook.net", "connect.facebook.net", "adsystem.com", "adnxs.com", "taboola.com", "outbrain.com", "scorecardresearch.com", "hotjar.com")
        return domains.any { host == it || host.endsWith(".$it") }
    }

    private fun addTab(incognito: Boolean) {
        val web = WebView(this); configureWeb(web, incognito)
        tabs.add(BrowserTab(web, incognito)); active = tabs.lastIndex
        showActive(); web.loadUrl("https://www.google.com")
    }

    private fun showActive() {
        if (tabs.isEmpty()) { addTab(false); return }
        webFrame.removeAllViews(); val tab = tabs[active]
        (tab.web.parent as? android.view.ViewGroup)?.removeView(tab.web)
        webFrame.addView(tab.web, FrameLayout.LayoutParams(-1, -1))
        tabLabel.text = "${tabs.size} tab${if (tabs.size == 1) "" else "s"}${if (tab.incognito) " · ◉" else ""}"
        address.setText(tab.web.url ?: "")
    }

    private fun navigate(input: String) {
        val q = input.trim(); if (q.isEmpty()) return
        val url = when {
            q.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) -> q
            q.contains(".") && !q.contains(" ") -> "https://$q"
            else -> searchUrl(q)
        }
        tabs[active].web.loadUrl(url)
    }

    private fun searchUrl(q: String): String {
        val encoded = URLEncoder.encode(q, "UTF-8")
        return when (searchEngine) {
            "Bing" -> "https://www.bing.com/search?q=$encoded"
            "DuckDuckGo" -> "https://duckduckgo.com/?q=$encoded"
            "Yahoo" -> "https://search.yahoo.com/search?p=$encoded"
            else -> "https://www.google.com/search?q=$encoded"
        }
    }

    private fun goBack() { if (tabs[active].web.canGoBack()) tabs[active].web.goBack() else toast("No previous page") }
    private fun goForward() { if (tabs[active].web.canGoForward()) tabs[active].web.goForward() else toast("No next page") }
    private fun addBookmark() {
        val url = tabs[active].web.url ?: return toast("Open a page first")
        if (!bookmarks.contains(url)) { bookmarks.add(0, url); persistLists(); toast("Added to bookmarks") } else toast("Already bookmarked")
    }

    private fun persistLists() { prefs.edit().putStringSet("history", history.toSet()).putStringSet("bookmarks", bookmarks.toSet()).apply() }
    private fun showTabs() {
        val names = tabs.mapIndexed { i, t -> "${i + 1}. ${if (t.incognito) "Incognito · " else ""}${t.title}" }.toMutableList()
        names.add("＋ New tab"); names.add("◉ New incognito tab")
        AlertDialog.Builder(this).setTitle("Open tabs").setItems(names.toTypedArray()) { _, which ->
            when (which) { tabs.size -> addTab(false); tabs.size + 1 -> addTab(true); else -> { active = which; showActive() } }
        }.setNegativeButton("Close active") { _, _ -> closeTab() }.show()
    }

    private fun closeTab() {
        if (tabs.isEmpty()) return
        val old = tabs.removeAt(active); old.web.stopLoading(); old.web.destroy()
        if (tabs.isEmpty()) addTab(false) else { active = (active - 1).coerceAtLeast(0); showActive() }
    }

    private fun showMenu() {
        val options = arrayOf("Bookmarks", "History", "Downloads", "Translate page", "Scan QR code", "Passwords", "Search engine", "Ad & tracker blocking", "Dark / light mode", "Language: العربية / English", "Settings")
        AlertDialog.Builder(this).setTitle("WAQQAR · Browse Beyond").setItems(options) { _, which ->
            when (which) {
                0 -> showSaved("Bookmarks", bookmarks)
                1 -> showSaved("History", history)
                2 -> showDownloads()
                3 -> translatePage()
                4 -> scanQr()
                5 -> passwordDialog()
                6 -> chooseEngine()
                7 -> toast("Blocking active · $blockedCount requests blocked in this session")
                8 -> toggleTheme()
                9 -> toast("Arabic/English browser content is supported; interface localization is planned for the next build")
                10 -> settingsDialog()
            }
        }.show()
    }

    private fun showSaved(title: String, list: MutableList<String>) {
        if (list.isEmpty()) return toast("Nothing here yet")
        AlertDialog.Builder(this).setTitle(title).setItems(list.toTypedArray()) { _, which -> navigate(list[which]) }
            .setNeutralButton("Clear") { _, _ -> list.clear(); persistLists(); toast("$title cleared") }.show()
    }

    private fun showDownloads() {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query())
        val entries = mutableListOf<String>()
        if (cursor != null) {
            val titleCol = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE)
            val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            while (cursor.moveToNext()) {
                val title = if (titleCol >= 0) cursor.getString(titleCol) else "Download"
                val status = if (statusCol >= 0) cursor.getInt(statusCol) else -1
                val state = when (status) { DownloadManager.STATUS_SUCCESSFUL -> "Complete"; DownloadManager.STATUS_FAILED -> "Failed"; DownloadManager.STATUS_RUNNING -> "Downloading"; DownloadManager.STATUS_PAUSED -> "Paused"; else -> "Pending" }
                entries.add("$title · $state")
            }
            cursor.close()
        }
        if (entries.isEmpty()) entries.add("No downloads yet")
        AlertDialog.Builder(this).setTitle("Downloads").setItems(entries.toTypedArray()) { _, _ -> }.setPositiveButton("Close", null).show()
    }

    private fun translatePage() {
        val url = tabs[active].web.url ?: return toast("Open a page first")
        navigate("https://translate.google.com/translate?sl=auto&tl=ar&u=${URLEncoder.encode(url, "UTF-8")}")
    }

    private fun scanQr() {
        try { IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE).setPrompt("Scan a QR code").setBeepEnabled(false).setOrientationLocked(false).initiateScan() }
        catch (_: Exception) { toast("QR scanner unavailable") }
    }

    @Deprecated("ZXing callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null && !result.contents.isNullOrBlank()) navigate(result.contents)
        if (requestCode == voiceRequestCode && resultCode == RESULT_OK) {
            val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (!words.isNullOrEmpty()) navigate(words[0])
        }
    }

    private fun startVoice() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
            }
            startActivityForResult(intent, voiceRequestCode)
        } catch (_: Exception) { toast("Voice recognition is not available on this device") }
    }

    private fun chooseEngine() {
        val engines = arrayOf("Google", "Bing", "DuckDuckGo", "Yahoo")
        AlertDialog.Builder(this).setTitle("Default search engine").setSingleChoiceItems(engines, engines.indexOf(searchEngine)) { d, which ->
            searchEngine = engines[which]; prefs.edit().putString("engine", searchEngine).apply(); d.dismiss(); toast("Search engine: $searchEngine")
        }.setNegativeButton("Cancel", null).show()
    }

    private fun toggleTheme() {
        dark = !dark; prefs.edit().putBoolean("dark", dark).apply()
        val currentTab = tabs.getOrNull(active)
        val current = currentTab?.web?.url
        (currentTab?.web?.parent as? android.view.ViewGroup)?.removeView(currentTab.web)
        buildShell(); currentTab?.let { webFrame.addView(it.web, FrameLayout.LayoutParams(-1, -1)); address.setText(current ?: "") }
        tabLabel.text = "${tabs.size} tabs"
    }

    private fun settingsDialog() {
        AlertDialog.Builder(this).setTitle("WAQQAR settings")
            .setMessage("Search engine: $searchEngine\nTheme: ${if (dark) "Dark" else "Light"}\nAd/tracker filter: enabled\nPrivate tabs: no history or cache persistence\n\nBuild: 1.0.0")
            .setPositiveButton("Search engine") { _, _ -> chooseEngine() }
            .setNeutralButton("Clear browsing data") { _, _ ->
                history.clear(); persistLists(); tabs.filter { it.incognito }.forEach { it.web.clearCache(true) }
                toast("History cleared. Close private tabs to discard their session data.")
            }.setNegativeButton("Close", null).show()
    }

    private fun passwordDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 8, 22, 4) }
        val site = EditText(this).apply { hint = "Website / account" }
        val secret = EditText(this).apply { hint = "Password"; inputType = 129 }
        layout.addView(site); layout.addView(secret)
        AlertDialog.Builder(this).setTitle("Encrypted password vault").setMessage("Saved locally using Android Keystore AES-GCM encryption.")
            .setView(layout).setPositiveButton("Save") { _, _ ->
                if (site.text.isNotBlank() && secret.text.isNotBlank()) {
                    try { val value = encrypt(secret.text.toString()); prefs.edit().putString("pw_${site.text}", value).apply(); toast("Encrypted password saved") }
                    catch (e: Exception) { toast("Could not encrypt password: ${e.message}") }
                }
            }.setNeutralButton("View saved names") { _, _ ->
                val names = prefs.all.keys.filter { it.startsWith("pw_") }.map { it.removePrefix("pw_") }
                AlertDialog.Builder(this).setTitle("Saved accounts").setItems(names.toTypedArray()) { _, i ->
                    val encrypted = prefs.getString("pw_${names[i]}", "") ?: ""
                    try { val decoded = decrypt(encrypted); AlertDialog.Builder(this).setMessage("${names[i]}\n\n$decoded").setPositiveButton("OK", null).show() }
                    catch (_: Exception) { toast("Unable to decrypt entry") }
                }.setPositiveButton("Close", null).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun getKey(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("waqqar_aes", null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder("waqqar_aes", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, getKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(cipher.iv + encrypted, android.util.Base64.NO_WRAP)
    }
    private fun decrypt(value: String): String {
        val raw = android.util.Base64.decode(value, android.util.Base64.NO_WRAP); val iv = raw.copyOfRange(0, 12); val data = raw.copyOfRange(12, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    override fun onBackPressed() { if (tabs.isNotEmpty() && tabs[active].web.canGoBack()) goBack() else super.onBackPressed() }
    override fun onDestroy() { tabs.forEach { it.web.stopLoading(); it.web.destroy() }; super.onDestroy() }
}
