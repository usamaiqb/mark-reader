package com.markreader.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import com.markreader.format.PageFormat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * The Android implementation of the shared renderer's host contract.
 *
 * The desktop app and this class are the two hosts of one document renderer, which lives in
 * `markreader-desktop` under `src/renderer`, and is vendored here as
 * `assets/renderer/` — see that directory's `MANIFEST.md`. The contract between them is written
 * down in the desktop repo's `src/renderer/host.ts`; the Android side of it is four members,
 * installed as `window.markreader` by `assets/renderer/android-host.js`.
 *
 * The seam is a [WebViewAssetLoader] origin rather than `loadDataWithBaseURL`, and that is the
 * decision everything else follows from. Because the page is served from
 * `https://appassets.androidplatform.net`, document resources can be served from the *same*
 * origin under [RESOURCE_PREFIX] — so a document's text and a document's images travel one seam,
 * `readFile` is a plain `fetch` instead of a second bridge, and [SafPathSpace] is the only thing
 * that has to know a path means a SAF document.
 *
 * **What crosses into Kotlin is ten methods and nothing else.** No file reading, no settings, no
 * window control. Four are lifecycle and navigation — `ready`, `rendered`, `openPath`,
 * `openExternal` — five report what only the page can know, because it is the side holding the
 * rendering: the document's outline, which heading is being read, how many matches a search
 * has, the source line being read, and the line a link inside the document is leaving. Compose
 * draws its table of contents and its search bar from the first three, the reader saves the
 * fourth, and the fifth is a place to jump back to. The tenth, `exported`, is the only *reply*
 * here — see [renderExportHtml].
 *
 * `openPath` deliberately does not read the file on the page's side even though `readFile` could,
 * because SAF permission, the encoding decision, the recents list and the resume position all
 * live out here — a document the page opened by itself would be invisible to all four.
 *
 * ### The security half
 *
 * Option 3 introduces script execution over untrusted document content, which the Markwon reader
 * does not have. The desktop side of that is in the vendored modules — DOMPurify before every
 * `innerHTML`, and a resource handler scoped to the open document. The parts only a host can
 * state are here and in the page:
 *
 * - **The CSP** is a meta tag in `android-host.html`. `default-src 'none'`, no `'unsafe-inline'`
 *   or `'unsafe-eval'` in `script-src`, and no `https:` in `img-src` — the app declares no
 *   `INTERNET` permission and keeps it that way, so remote images do not load on Android though
 *   they do on desktop. An accepted cross-host difference; a document that can fetch a remote URL
 *   can exfiltrate through it.
 * - **The `openExternal` allowlist** is [openExternalUrl], the last of three checks of the same
 *   thing and the only one outside the WebView.
 * - **Navigation** goes nowhere. The page renders documents with script; it never navigates to
 *   one, so [WebViewClient.shouldOverrideUrlLoading] refuses every URL and routes the allowlisted
 *   ones out of the app.
 *
 * ### Using it
 *
 * Construct with an Activity context, adopt what the user picked, then open a path:
 *
 * ```kotlin
 * val host = WebViewDocumentHost(activity, lifecycleScope)
 * host.events = ReaderEvents(onDocumentRendered = { … })
 * host.showDocument(host.paths.adoptDocument(uri, displayName), text)
 * ```
 *
 * The page starts loading on construction, so it is warming while the document is still being
 * read. [destroy] must be called when the owner goes away; the WebView outlives its Activity
 * otherwise. Placing it in Compose chrome, and the scroll behaviour that goes with it, is
 * deliberately not here.
 */
class WebViewDocumentHost(
    private val context: Context,
    private val scope: CoroutineScope,
) {

    /**
     * Who is listening, which is whichever reader is on screen — not whoever built this host.
     *
     * The two came apart when the WebView started being held across documents: the host now
     * outlives any one reader, so its callbacks cannot be constructor arguments closing over one
     * composition's lambdas. A reader points these at itself when it attaches and puts them back
     * when it leaves, so a late report from the page after the reader has gone lands in the
     * defaults rather than in a disposed composition.
     *
     * Setting this **replays the renderer verdict**, and that is the whole reason it is a property
     * with a body. The ten-second watch runs once per host; a host warmed at start-up can have
     * already decided the renderer is unusable before any reader exists, and the reader that
     * arrives afterwards has to be told or it waits forever for a page that is never coming.
     */
    var events: ReaderEvents = ReaderEvents()
        set(value) {
            field = value
            if (isRendererUnavailable) {
                value.onRendererUnavailable(rendererWebViewVersion)
            }
        }

    /**
     * The render process died and took this host with it. The owner replaces it; nothing else can.
     *
     * Only load-bearing because the WebView is held. When each document built its own, a dead
     * renderer was cleaned up by the next navigation and the reader recovered on its own — held,
     * the corpse would be handed to every document that followed.
     */
    var onDied: () -> Unit = {}

    private var isRendererUnavailable = false
    private var rendererWebViewVersion: String? = null

    /** The path last pushed into the page, so a *second* document can be recognised as one. */
    private var shownPath: String? = null

    /**
     * When this host started, and when a document was last pushed — the two clocks startup work
     * is measured against.
     *
     * They are logged rather than reported, because the two numbers behave nothing alike and one
     * of them is what the reader can be made to stop paying. **Page ready is fixed per process**:
     * the vendored module graph resolving and executing, paid once per WebView and not once per
     * document. **Render is per document**, and roughly linear in its size. A held WebView takes
     * the first out of the second document's cost entirely, so the pair is what says whether
     * holding one worked.
     */
    private val startedAt = SystemClock.uptimeMillis()
    private var documentPushedAt = 0L

    /**
     * The virtual path space this page resolves documents in — where a surface adopts what it is
     * about to show, and drops it again on the way out.
     *
     * Exposed rather than delegated to. A forwarding pair here said nothing [SafPathSpace] does
     * not say better, and hid the fact that matters: a path means something only to *this* host,
     * because it is this host's asset loader that answers for it. Three surfaces adopt through it
     * — the reader, the editor's preview and export — and each holds its path for a different
     * length of time, which is why the adoption is theirs to scope rather than something this
     * class can wrap.
     *
     * Internal because a virtual path is an implementation detail of the pair, not an app-wide
     * currency; nothing outside this module has any use for one.
     */
    internal val paths = SafPathSpace(context.contentResolver)

    private val assetLoader = WebViewAssetLoader.Builder()
        // The vendored renderer: its modules, its stylesheets, and the host page itself.
        .addPathHandler(ASSETS_PREFIX, WebViewAssetLoader.AssetsPathHandler(context))
        // Document resources, out of the virtual path space.
        .addPathHandler(RESOURCE_PREFIX, DocumentResourceHandler(paths) { miss ->
            Log.i(TAG, "no document resource at $miss")
        })
        // The bundled reading fonts. `res/font/` is unreachable from the page otherwise, which
        // is why the reading-font setting used to stop at the WebView's edge.
        .addPathHandler(FONT_PREFIX, FontResourceHandler(context.resources) { miss ->
            Log.w(TAG, "no bundled font at $miss")
        })
        .build()

    /**
     * Completed by the page's `ready()`, which it calls only after the `DocumentView` exists.
     *
     * Everything sent into the page awaits this. A document pushed before the view has been built
     * would be dropped in silence, which is a miserable thing to diagnose on a device.
     */
    private val pageReady = CompletableDeferred<Unit>()

    private var destroyed = false

    /**
     * The page itself. A [DocumentWebView] rather than a bare [WebView] because the reader scrolls
     * it from Compose rather than letting it scroll itself — see that class.
     */
    internal val webView: DocumentWebView = createWebView().also {
        // Split out from page-ready deliberately. Constructing the first WebView in a process
        // loads the Chromium provider, which is most of a cold start and is paid whether or not
        // the page then loads quickly — so the two halves have to be read apart before anything
        // is optimised against the total.
        Log.i(TAG, "WebView constructed in ${SystemClock.uptimeMillis() - startedAt} ms")
    }

    init {
        webView.loadUrl(PAGE_URL)

        // Watch for a renderer that never starts.
        //
        // Behavioural, deliberately, rather than a version comparison. `ready()` fires only after
        // the whole vendored module graph has resolved and executed, so its absence is the one
        // signal covering every cause at once — a WebView too old for the syntax the renderer is
        // written in, an asset that failed to load, a CSP that refused a module. A hardcoded
        // minimum Chromium version would be a guess about *why*, and it would go stale the moment
        // the shared renderer adopts newer syntax. It will: the floor moved to optional chaining
        // without anyone noticing.
        //
        // The version is read only to make the message specific, never to decide anything.
        scope.launch(Dispatchers.Main) {
            val ready = withTimeoutOrNull(READY_TIMEOUT_MS) { pageReady.await() }
            if (ready == null && !destroyed) {
                val version = runCatching {
                    WebViewCompat.getCurrentWebViewPackage(context)?.versionName
                }.getOrNull()
                Log.e(TAG, "the renderer never reported ready; WebView is $version")
                isRendererUnavailable = true
                rendererWebViewVersion = version
                events.onRendererUnavailable(version)
            }
        }
    }

    // -------------------------------------------------------------------- the document

    /**
     * Reads [virtualPath] and renders it.
     *
     * @param rootPath the folder root, when the document came from an adopted tree. Root-relative
     *   links (`/README.md`) resolve against it.
     * @param preserveScroll holds the reading position, for re-reading the document already shown.
     */
    fun openDocument(
        virtualPath: String,
        rootPath: String? = null,
        preserveScroll: Boolean = false,
    ) {
        scope.launch(Dispatchers.Main) {
            val read = withContext(Dispatchers.IO) {
                runCatching { paths.readText(virtualPath) }
            }
            val text = read.getOrNull()
            if (text == null) {
                events.onDocumentFailed(virtualPath, read.exceptionOrNull())
                return@launch
            }
            // The read is the only thing this door adds. Everything after it — the page-ready
            // await, the find the outgoing document leaves behind, the payload — is [showDocument]
            // to the letter, and was a copy of it until the two disagreed about the find.
            showDocument(virtualPath, text, rootPath = rootPath, preserveScroll = preserveScroll)
        }
    }

    /**
     * Renders [text] as the document at [virtualPath], without reading anything.
     *
     * The counterpart to [openDocument], for the caller that already has the text — which the
     * reader does: it read and decoded the bytes itself, because the encoding, the recents entry
     * and the resume position all hang off that read. Going through [openDocument] would decode
     * the same file a second time, up to `MAX_FILE_BYTES` of it, and leave two copies of the
     * document that could disagree.
     *
     * [virtualPath] still has to name something adopted, because that is what the document's own
     * relative images resolve against.
     */
    fun showDocument(
        virtualPath: String,
        text: String,
        format: PageFormat? = null,
        rootPath: String? = null,
        preserveScroll: Boolean = false,
    ) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()

            // Drop a live find when the document underneath it is being replaced. Matters only
            // because the WebView is held: the page re-runs its query on every render, so a search
            // left open on one document would be re-applied to the next one — a count and a set of
            // highlights for a query the reader is no longer looking at. Re-pushing the *same*
            // path is a reload and keeps its query, which is what a live reload wants.
            if (shownPath != null && shownPath != virtualPath) {
                call("closeFind")
            }
            shownPath = virtualPath

            // Stamped after the await, not before it: what this measures is the render, and a
            // document pushed into a page that is not up yet would otherwise be timed from
            // before the page existed and report the fixed cost twice.
            documentPushedAt = SystemClock.uptimeMillis()
            call(
                "showDocument",
                JSONObject()
                    .put("path", virtualPath)
                    .put("text", text)
                    .put("format", format?.wire ?: JSONObject.NULL)
                    .put("rootPath", rootPath ?: JSONObject.NULL)
                    .put("preserveScroll", preserveScroll),
            )
        }
    }

    /**
     * Room to leave at the top of the document for chrome drawn over the WebView, in CSS pixels
     * (which are dp here, since the host disables zoom).
     *
     * Deliberately *not* an inset applied to the WebView from outside. The chrome collapses as
     * the reader scrolls, and an outer inset would leave a dead band where it used to be; page
     * padding scrolls away with the content, which is what the native reader gets by putting the
     * same inset inside its `ScrollView`.
     */
    fun applyContentInset(topDp: Float) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            call("setContentInset", JSONObject().put("top", topDp))
        }
    }

    /**
     * How much of the top of the WebView the chrome is covering now, in CSS pixels.
     *
     * Not [applyContentInset], though the two start out equal: the inset is the room the expanded
     * chrome needs and does not move, and this follows the chrome as it collapses. The page
     * measures the current heading, the headroom above a revealed one and where a match is
     * centred from below it.
     */
    fun applyCoveredTop(topDp: Float) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            call("setCoveredTop", JSONObject().put("top", topDp))
        }
    }

    // --------------------------------------------------------------- search and outline

    /**
     * Asks the page for something about search or the outline.
     *
     * One method rather than four, because these are the requests that cannot be expressed as
     * state — see [PageCommand]. Nothing comes back from any of them directly: the page owns the
     * match set, since matches are DOM ranges over a rendering only it has, so what it has to say
     * arrives through [onFindStateChanged] and [onOutlineChanged] instead. Those also fire again
     * whenever the document is re-rendered underneath a live query.
     *
     * A [PageCommand.Reveal] naming nothing is ignored by the page, which is what acting on a
     * stale outline looks like.
     */
    fun send(command: PageCommand) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            when (command) {
                is PageCommand.Find -> call("runFind", JSONObject().put("query", command.query))
                is PageCommand.StepFind -> call("stepFind", JSONObject().put("delta", command.delta))
                PageCommand.CloseFind -> call("closeFind")
                is PageCommand.Reveal -> call("revealSlug", JSONObject().put("slug", command.slug))
            }
        }
    }

    /**
     * Puts the reader at source line [line] of the text last shown, or [progress] of the way
     * down when [line] is null. The page holds it there while late images settle.
     */
    fun restorePosition(line: Float?, progress: Float) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            val request = if (line != null) {
                JSONObject().put("line", line.toDouble())
            } else {
                JSONObject().put("progress", progress.toDouble())
            }
            call("restorePosition", request)
        }
    }

    /** Scrolls the page about a screen: down for a [direction] of 1, up for -1. */
    fun scrollPage(direction: Int) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            call("scrollPage", JSONObject().put("direction", direction))
        }
    }

    /** Asks the page to report the reading line now rather than once the scroll rests. */
    fun requestReadingLine() {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            call("reportReadingLine")
        }
    }

    // ------------------------------------------------------------------------ export

    /**
     * Renders [text] as a complete, standalone HTML file: the document as the reader draws it,
     * with the stylesheets and images it needs carried inside.
     *
     * **It does not disturb what is on screen.** The page renders this into a detached container
     * with an engine of its own, so a live find, the reading position and the document itself all
     * survive an export — which they have to, since the export sheet is opened from over the top
     * of the document being read.
     *
     * [virtualPath] is what the document's own relative images resolve against, so it has to name
     * something adopted. It is also the reason export goes through the page at all rather than
     * asking for markup: the images are served out of this host's path space, and only the page
     * is on the other side of that fetch.
     *
     * The single asynchronous *reply* in this class, and the reason the bridge has a
     * request-and-answer method at all. Rendering awaits whichever of highlight.js and KaTeX the
     * document needs, so the page cannot answer through `evaluateJavascript`'s return value — a
     * promise crosses that boundary as an empty object.
     *
     * @param settings the reader settings to render with. Passed rather than assumed, because the
     *   page's own configuration is whatever the last reader to draw applied, and a document
     *   exported from raw mode never had one.
     * @return the file, or null if the page could not render it or did not answer in time.
     */
    suspend fun renderExportHtml(
        virtualPath: String,
        text: String,
        format: PageFormat,
        title: String,
        settings: RendererSettings,
    ): String? = withContext(Dispatchers.Main) {
        // Answered rather than waited on. A WebView that cannot run the renderer never reports
        // ready, so an export asked of one would otherwise spend the whole timeout below arriving
        // at a verdict this host reached ten seconds after it started.
        if (isRendererUnavailable) {
            return@withContext null
        }
        // The timeout covers the page-ready await as well as the reply, for the same reason: a
        // deadline that only starts once the page is up never starts at all on a page that is not.
        withTimeoutOrNull(EXPORT_TIMEOUT_MS) {
            pageReady.await()
            val id = (++lastExportId).toString()
            val reply = CompletableDeferred<String?>()
            exports[id] = reply
            try {
                call(
                    "exportDocument",
                    JSONObject()
                        .put("id", id)
                        .put("path", virtualPath)
                        .put("text", text)
                        .put("format", format.wire)
                        .put("title", title)
                        .put("settings", settings.toJson()),
                )
                reply.await()
            } finally {
                // Runs on the timeout too, which cancels this coroutine rather than returning
                // through it — so an abandoned request does not sit in the map until the page
                // answers a question nobody is listening for.
                exports.remove(id)
            }
        }
    }

    /**
     * Exports waiting on the page, by request id.
     *
     * Main-thread only, like everything else that touches the page: [renderExportHtml] confines
     * itself there and the bridge hops before it answers, so a plain map is honest about the
     * confinement where a concurrent one would imply a freedom that does not exist.
     */
    private val exports = mutableMapOf<String, CompletableDeferred<String?>>()
    private var lastExportId = 0

    /** Applies reader settings. Safe before the first document; the page re-renders if it needs to. */
    fun applySettings(settings: RendererSettings) {
        scope.launch(Dispatchers.Main) {
            pageReady.await()
            call("applyConfig", settings.toJson())
        }
    }

    fun destroy() {
        destroyed = true
        // An export waiting on a page that has just gone — a render process that died under it,
        // or an Activity finishing — would otherwise sit out its whole timeout to learn the same
        // thing. Answering "no" now is what turns that into an error message.
        exports.values.forEach { it.complete(null) }
        exports.clear()
        webView.removeJavascriptInterface(BRIDGE_NAME)
        webView.destroy()
    }

    /**
     * Calls into the page.
     *
     * `JSONObject.quote` produces a quoted, escaped JavaScript string literal, so the payload
     * crosses as a *string* that the page then parses. Interpolating the JSON as an expression
     * would make every document's text a script fragment in this line.
     */
    private fun call(method: String, payload: JSONObject? = null) {
        if (destroyed) {
            return
        }
        val argument = payload?.let { JSONObject.quote(it.toString()) } ?: ""
        webView.evaluateJavascript("window.__mdrPage.$method($argument)", null)
    }

    // -------------------------------------------------------------------- the WebView

    @SuppressLint("SetJavaScriptEnabled") // The point of option 3; see the class comment.
    private fun createWebView(): DocumentWebView {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            // What the three device checks owed before the first option-3 release are run with.
            WebView.setWebContentsDebuggingEnabled(true)
        }

        return DocumentWebView(context).apply {
            // On, and only here. `ExportManager` keeps it false over the file this host renders
            // for it: that WebView lays a finished document out for the printer and has nothing
            // to run, so the two want opposite settings for the same reason.
            settings.javaScriptEnabled = true

            // Everything local is reachable through the asset loader or not at all. The two
            // file-URL settings are no-ops from API 30 but minSdk is 24.
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false

            // The page stores nothing. Reading state is the app's, in DataStore.
            settings.domStorageEnabled = false
            settings.setGeolocationEnabled(false)
            settings.mediaPlaybackRequiresUserGesture = true

            // Pinch zoom was removed from the reader deliberately; the WebView follows.
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false

            // `textZoom` is deliberately left alone: it is where the platform's font-size
            // accessibility setting lands, and pinning it to 100 would discard that.

            // `blockNetworkLoads` is deliberately not set. It would be belt over the braces of
            // having no INTERNET permission at all, and it is one more thing that could turn the
            // asset-loader origin into a blank page on some WebView build.

            webViewClient = HostPageClient()
            webChromeClient = HostPageChromeClient()
            addJavascriptInterface(Bridge(), BRIDGE_NAME)
        }
    }

    private inner class HostPageClient : WebViewClient() {

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

        /**
         * Nothing navigates. The page renders documents into itself, so any URL arriving here is
         * either a link `document.ts` did not claim or something a document tried on its own —
         * neither of which should replace the reader. Allowlisted schemes leave the app; the rest
         * are dropped.
         */
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            openExternalUrl(context, request.url.toString())
            return true
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            // Sub-resource failures are ordinary — a missing image a document references, or a
            // source map nobody shipped. A main-frame failure means no reader at all.
            if (request.isForMainFrame) {
                Log.e(TAG, "host page failed to load: ${error.errorCode}")
            }
        }

        /**
         * Without this the renderer process dying takes the app process with it. A reader holding
         * a WebView for the length of a session has to survive it instead.
         */
        @RequiresApi(Build.VERSION_CODES.O)
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.e(TAG, "the render process died (crashed=${detail.didCrash()})")
            destroy()
            onDied()
            return true
        }
    }

    /**
     * The page's error surface.
     *
     * Uncaught exceptions, rejected promises, CSP violations and a module that failed to load all
     * arrive as console messages, so forwarding them is cheaper and catches strictly more than
     * hooking `window.onerror` and `console.error` inside the page — including failures that
     * happen before any of our own script has run.
     */
    private inner class HostPageChromeClient : WebChromeClient() {
        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
            val text = "${message.message()} (${message.sourceId()}:${message.lineNumber()})"
            when (message.messageLevel()) {
                ConsoleMessage.MessageLevel.ERROR -> Log.e(TAG, text)
                ConsoleMessage.MessageLevel.WARNING -> Log.w(TAG, text)
                else -> Log.i(TAG, text)
            }
            return true
        }
    }

    // --------------------------------------------------------------------- the bridge
    //
    // Injected as `window.__mdrHost`; `android-host.js` builds `window.markreader` on top of it.
    // Every method here runs on a WebView JavaScript thread, never the main one, which is why
    // each one hops before it touches anything.

    private inner class Bridge {

        @JavascriptInterface
        fun ready() = fromHostPage {
            // The one lifecycle milestone this host has, and the only positive signal that the
            // whole vendored module graph resolved and executed. Its absence, with no console
            // error alongside it, is what a module that failed to load looks like.
            Log.i(TAG, "host page ready in ${SystemClock.uptimeMillis() - startedAt} ms")
            pageReady.complete(Unit)
        }

        @JavascriptInterface
        fun rendered(virtualPath: String) = fromHostPage {
            Log.i(TAG, "rendered in ${SystemClock.uptimeMillis() - documentPushedAt} ms")
            events.onDocumentRendered(virtualPath)
        }

        @JavascriptInterface
        fun openPath(virtualPath: String) = fromHostPage { openDocument(virtualPath) }

        @JavascriptInterface
        fun openExternal(url: String) = fromHostPage { openExternalUrl(context, url) }

        /**
         * The document's outline, as JSON — the one report here that is a list rather than a
         * value, and the only reason this bridge parses anything.
         *
         * A malformed entry is skipped rather than failing the whole outline: a table of contents
         * missing one row is still navigation, and there is no user-facing way to say more.
         */
        @JavascriptInterface
        fun outline(json: String) = fromHostPage { events.onOutlineChanged(parseOutline(json)) }

        /** Empty means the document has no headings at all; see `android-host.js`. */
        @JavascriptInterface
        fun activeHeading(slug: String) = fromHostPage {
            events.onActiveHeadingChanged(slug.takeIf { it.isNotEmpty() })
        }

        @JavascriptInterface
        fun findState(index: Int, total: Int) = fromHostPage {
            events.onFindStateChanged(index, total)
        }

        /** The source line at the top of the reading area, once the scroll has rested. */
        @JavascriptInterface
        fun readingLine(virtualPath: String, line: Double) = fromHostPage {
            if (line.isFinite()) events.onReadingLineChanged(virtualPath, line.toFloat())
        }

        /** A link to another place in the document is about to move the reader away from [line]. */
        @JavascriptInterface
        fun jumpedFrom(virtualPath: String, line: Double) = fromHostPage {
            if (line.isFinite()) events.onLinkJump(virtualPath, line.toFloat())
        }

        /**
         * The answer to one [renderExportHtml], by the id it was asked with.
         *
         * Null means the page could not build the file and said so, rather than not replying —
         * the console error is already in logcat, and the caller has a message to show instead of
         * a wait.
         *
         * A reply for an id nothing is waiting on is dropped: that is what a request abandoned by
         * its timeout, or by the export sheet closing, looks like from in here.
         */
        @JavascriptInterface
        fun exported(requestId: String, html: String?) = fromHostPage {
            exports.remove(requestId)?.complete(html)
        }

        /**
         * Hops to the main thread, and refuses to act on anything but the host page.
         *
         * `addJavascriptInterface` exposes the bridge to whatever document is loaded, not to one
         * origin — so the check is what keeps the guarantee that nothing else ever is. It is
         * belt-and-braces given that [shouldOverrideUrlLoading] refuses every navigation, and it
         * is the cheap half of the pair. (`WebViewCompat.addWebMessageListener` scopes by origin
         * natively, but it needs WebView 88, and one of the device checks owed is a deliberately
         * old WebView.)
         */
        private inline fun fromHostPage(crossinline action: () -> Unit) {
            scope.launch(Dispatchers.Main) {
                if (webView.url?.startsWith(PAGE_URL) == true) {
                    action()
                }
            }
        }
    }

    private companion object {

        /**
         * The outline, out of the array `android-host.js` stringifies.
         *
         * Only the three fields the table of contents draws are read. The page also reports the
         * source line each heading came from, which nothing here uses: the reading position is
         * measured off every block, not only the headings.
         */
        fun parseOutline(json: String): List<HeadingItem> {
            val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
            return (0 until array.length()).mapNotNull { headingAt(array, it) }
        }

        /** Null for an entry the table of contents could not act on, which is one with no slug. */
        private fun headingAt(array: JSONArray, index: Int): HeadingItem? {
            val entry = array.optJSONObject(index) ?: return null
            val slug = entry.optString("slug")
            if (slug.isEmpty()) {
                return null
            }
            return HeadingItem(
                text = entry.optString("text"),
                level = entry.optInt("level", 1),
                slug = slug,
            )
        }

        const val TAG = "MarkReaderWebView"

        /** [WebViewAssetLoader]'s default domain. Its `https` origin is the page's own. */
        const val ORIGIN = "https://appassets.androidplatform.net"

        const val PAGE_URL = "$ORIGIN${ASSETS_PREFIX}renderer/android-host.html"

        const val BRIDGE_NAME = "__mdrHost"

        /**
         * How long the page gets to report ready before the renderer is called unusable.
         *
         * Generous on purpose. The spike measured ~1.15 s of fixed cost on a cold process start,
         * and that was not the slowest device anyone owns — a false positive here would drop a
         * working reader into raw text, which is far worse than waiting.
         */
        const val READY_TIMEOUT_MS = 10_000L

        /**
         * How long an export gets, from the request to the finished file.
         *
         * Twice [READY_TIMEOUT_MS], because it covers the same page-ready wait *and* the render
         * behind it — a document already in memory, whichever of highlight.js and KaTeX it needs,
         * and a read of every image it references. Generous for the same reason the other one is:
         * giving up early turns a slow export into a failed one, and the only cost of waiting is
         * that a reader who asked for a file is still waiting for it.
         */
        const val EXPORT_TIMEOUT_MS = 20_000L
    }
}

/**
 * The reports a surface wants from the page it is driving — the reader, or the editor's preview
 * pane, which wants exactly one of them.
 *
 * One object rather than six properties on the host, so a surface attaches and detaches in a single
 * assignment — there is no window in which half of the outgoing surface's callbacks are still
 * installed. Every one defaults to doing nothing, which is what a host with nothing on screen
 * should do with a report that arrives late.
 */
class ReaderEvents(
    /** A document is on screen. Fires for links followed inside a document as well as for opens. */
    val onDocumentRendered: (virtualPath: String) -> Unit = {},
    /** A document could not be read. `cause` is null when the path resolved to nothing. */
    val onDocumentFailed: (virtualPath: String, cause: Throwable?) -> Unit = { _, _ -> },
    /**
     * The page never reported ready, so this WebView cannot run the renderer at all. Carries the
     * WebView's version name when it is known, for a message worth reading.
     */
    val onRendererUnavailable: (webViewVersion: String?) -> Unit = {},
    /** The document's outline, as the page rendered it. Re-reported on every render. */
    val onOutlineChanged: (outline: List<HeadingItem>) -> Unit = {},
    /** The heading being read, by slug, or null in a document with no headings. */
    val onActiveHeadingChanged: (slug: String?) -> Unit = {},
    /**
     * The result of the last find: which match is current, and how many there are. `index` is -1
     * when there are none.
     */
    val onFindStateChanged: (index: Int, total: Int) -> Unit = { _, _ -> },
    /** The 0-based source line at the top of the reading area, once the scroll has rested. */
    val onReadingLineChanged: (virtualPath: String, line: Float) -> Unit = { _, _ -> },
    /**
     * A link to another place in the document is about to move the reader away from a source
     * line of the text the page was given, as for [onReadingLineChanged].
     */
    val onLinkJump: (virtualPath: String, line: Float) -> Unit = { _, _ -> },
)
