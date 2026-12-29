package de.kevinmenden.genetikfa.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.kevinmenden.genetikfa.data.HighlightEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLDecoder

/**
 * Steuert die WebView des Readers (Gegenstück zu `ReaderController.swift`): Kapitel laden,
 * Reader-Skript einspielen, Markierungen setzen, Auswahl melden. Das Buch wird über eine
 * eigene Adresse aus dem App-Speicher geliefert; ins Netz lädt die Seite nichts.
 */
class ReaderController(context: Context, private val bookRoot: File) {
    data class Selection(val quote: String, val prefix: String, val suffix: String, val progression: Double)

    sealed interface PendingScroll {
        data class Progression(val value: Double) : PendingScroll
        data class Fragment(val id: String) : PendingScroll
        data class Highlight(val id: String) : PendingScroll
        data class Find(val query: String) : PendingScroll
    }

    var currentHref by mutableStateOf<String?>(null)
        private set
    var selection by mutableStateOf<Selection?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var progression by mutableDoubleStateOf(0.0)
        private set
    /** Anzahl gesetzter Markierungen im aktuellen Kapitel (zum Prüfen in Tests und CI) */
    var placedHighlights by mutableStateOf(0)
        private set

    var onTapHighlight: ((String) -> Unit)? = null
    var onProgression: ((String, Double) -> Unit)? = null
    var onHighlightsPlaced: ((Int, Int) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private val script = ReaderAssets.script(context)
    private var pendingScroll: PendingScroll? = null
    private var highlights: List<HighlightEntity> = emptyList()
    private var fontCss: String = ReaderFont.SERIF.css

    @SuppressLint("SetJavaScriptEnabled")
    val webView: WebView = ReaderWebView(context).apply {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.builtInZoomControls = false
        settings.setSupportZoom(false)
        settings.loadsImagesAutomatically = true
        isVerticalScrollBarEnabled = true
        overScrollMode = View.OVER_SCROLL_NEVER
        addJavascriptInterface(Bridge(), "GFAAndroid")
        webViewClient = Client()
    }

    // Steuerung

    fun load(href: String, scroll: PendingScroll? = null) {
        val file = href.substringBefore('#')
        val target = scroll ?: href.substringAfter('#', "").takeIf { it.isNotEmpty() }?.let { PendingScroll.Fragment(it) }
        if (file == currentHref && !isLoading) {
            target?.let { perform(it) }
            return
        }
        pendingScroll = target
        currentHref = file
        selection = null
        isLoading = true
        placedHighlights = 0
        webView.loadUrl(BASE + file.split('/').joinToString("/") { Uri.encode(it) })
    }

    fun setHighlights(list: List<HighlightEntity>) {
        highlights = list
        if (!isLoading) pushHighlights()
    }

    fun scrollToHighlight(id: String) = perform(PendingScroll.Highlight(id))

    fun clearSelection() {
        selection = null
        js("window.gfa && gfa.clearSelection()")
    }

    fun setTextZoom(percent: Int) {
        webView.settings.textZoom = percent
    }

    fun setFont(font: ReaderFont) {
        fontCss = font.css
        js("window.gfa && gfa.setFont(${JsonPrimitive(fontCss)})")
    }

    fun find(query: String) {
        if (query.isBlank()) webView.clearMatches() else webView.findAllAsync(query)
    }

    fun findNext(forward: Boolean) = webView.findNext(forward)

    fun destroy() {
        webView.stopLoading()
        webView.removeJavascriptInterface("GFAAndroid")
        webView.destroy()
    }

    // intern

    private fun js(code: String) = webView.evaluateJavascript(code, null)

    private fun pushHighlights() {
        val forChapter = highlights.filter { it.href == currentHref }
        val payload = buildJsonArray {
            for (h in forChapter) add(buildJsonObject {
                put("id", h.id); put("quote", h.quote); put("prefix", h.prefix); put("suffix", h.suffix)
                put("progression", h.progression); put("color", h.color)
                put("note", h.noteText.isNotBlank() || h.strokesJson != null)
            })
        }
        js("window.gfa && gfa.setHighlights($payload)")
    }

    private fun perform(scroll: PendingScroll) {
        when (scroll) {
            is PendingScroll.Progression -> js("window.gfa && gfa.scrollToProgression(${scroll.value})")
            is PendingScroll.Fragment -> js("window.gfa && gfa.scrollToFragment(${JsonPrimitive(scroll.id)})")
            is PendingScroll.Highlight -> js("window.gfa && gfa.scrollToHighlight(${JsonPrimitive(scroll.id)})")
            is PendingScroll.Find -> find(scroll.query)
        }
    }

    private fun handle(msg: JsonObject) {
        fun str(key: String) = (msg[key] as? JsonPrimitive)?.content ?: ""
        fun num(key: String) = (msg[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        when (str("type")) {
            "ready" -> Log.d(TAG, "Skript bereit")
            "highlightsPlaced" -> {
                placedHighlights = num("count").toInt()
                Log.d(TAG, "Markierungen gesetzt: ${num("count").toInt()}/${num("total").toInt()}")
                onHighlightsPlaced?.invoke(num("count").toInt(), num("total").toInt())
            }
            "selection" -> {
                val quote = str("quote")
                selection = if (quote.isEmpty()) null else Selection(quote, str("prefix"), str("suffix"), num("progression"))
            }
            "tapHighlight" -> str("id").takeIf { it.isNotEmpty() }?.let { onTapHighlight?.invoke(it) }
            "scroll" -> {
                progression = num("progression")
                currentHref?.let { onProgression?.invoke(it, progression) }
            }
        }
    }

    private fun didFinishLoading() {
        isLoading = false
        js("window.gfa && gfa.setFont(${JsonPrimitive(fontCss)})")
        pushHighlights()
        val pending = pendingScroll
        pendingScroll = null
        if (pending != null) {
            // kurz warten, bis Bilder und Layout stehen
            main.postDelayed({ perform(pending) }, 150)
        } else {
            progression = 0.0
        }
    }

    /** Datei aus dem Buchordner, nur innerhalb des Ordners */
    private fun serve(path: String): WebResourceResponse {
        val rel = URLDecoder.decode(path.removePrefix("/"), "UTF-8")
        val root = bookRoot.canonicalFile
        val file = File(root, rel).canonicalFile
        if (!file.path.startsWith(root.path + File.separator) || !file.isFile) return notFound()
        val mime = mimeType(file.name)
        val encoding = if (mime.startsWith("text/") || mime.contains("xml") || mime == "application/javascript") "utf-8" else null
        return WebResourceResponse(mime, encoding, FileInputStream(file))
    }

    private inner class Bridge {
        @JavascriptInterface
        fun postMessage(json: String) {
            val msg = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return
            main.post { handle(msg) }
        }
    }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val url = request.url
            return if (url.host == HOST) serve(url.encodedPath ?: "/") else notFound()
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            if (url.host == HOST) {
                // Interne Links (Fußnoten, Querverweise) als Kapitelwechsel
                val rel = URLDecoder.decode((url.encodedPath ?: "/").removePrefix("/"), "UTF-8")
                load(if (url.fragment != null) "$rel#${url.fragment}" else rel)
                return true
            }
            // Externe Links im Browser öffnen
            if (url.scheme == "http" || url.scheme == "https" || url.scheme == "mailto") {
                runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            return true
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (Uri.parse(url).host != HOST) return
            view.evaluateJavascript(script, null)
            Log.d(TAG, "Kapitel geladen: $currentHref")
            didFinishLoading()
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.w(TAG, "Renderprozess beendet")
            // WebView ist danach unbrauchbar; der Reader muss neu geöffnet werden
            isLoading = false
            return true
        }
    }

    companion object {
        private const val TAG = "Reader"
        /** Eigene Adresse für das Buch (.invalid gibt es garantiert nicht im Netz) */
        const val HOST = "buch.genetikfa.invalid"
        const val BASE = "https://$HOST/"

        private fun notFound() = WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

        fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
            "xhtml", "xht" -> "application/xhtml+xml"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js" -> "application/javascript"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "xml", "opf", "ncx" -> "application/xml"
            else -> "application/octet-stream"
        }
    }
}

/** Schriften im Reader */
enum class ReaderFont(val key: String, val label: String, val css: String) {
    SERIF("serif", "Serif", "'Noto Serif', Georgia, serif"),
    SANS("sans", "Sans", "'Roboto', 'Noto Sans', sans-serif"),
    PUBLISHER("publisher", "Wie im Buch", "inherit");

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: SERIF }
}

/** Gemeinsames Reader-Skript aus Shared/ (als Assets eingebunden) */
object ReaderAssets {
    @Volatile private var cached: String? = null

    fun script(context: Context): String = cached ?: run {
        val js = context.assets.open("reader.js").bufferedReader().readText()
        val css = context.assets.open("reader.css").bufferedReader().readText()
        js.replace("__CSS__", JsonPrimitive(css).toString()).also { cached = it }
    }
}

/**
 * WebView ohne das Kontextmenü des Systems bei Textauswahl (Kopieren, Teilen, Websuche):
 * Stattdessen erscheint die eigene Leiste zum Markieren. Die Auswahlgriffe bleiben.
 */
private class ReaderWebView(context: Context) : WebView(context) {
    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionMode(Quiet(callback), type)

    override fun startActionMode(callback: ActionMode.Callback): ActionMode? = super.startActionMode(Quiet(callback))

    private class Quiet(private val inner: ActionMode.Callback) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            inner.onCreateActionMode(mode, menu)
            menu.clear()
            return true
        }
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            inner.onPrepareActionMode(mode, menu)
            menu.clear()
            return true
        }
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem) = inner.onActionItemClicked(mode, item)
        override fun onDestroyActionMode(mode: ActionMode) = inner.onDestroyActionMode(mode)
    }
}
