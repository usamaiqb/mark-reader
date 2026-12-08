package com.markreader.ui.reader

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markreader.data.ReadingPosition
import com.markreader.webview.HeadingItem
import com.markreader.webview.PageCommand
import com.markreader.webview.ReaderEvents
import com.markreader.webview.RendererSettings
import com.markreader.webview.WebViewDocumentHost
import com.markreader.webview.rememberDocumentHost
import kotlinx.coroutines.flow.Flow

/**
 * The reader surface for [com.markreader.format.ReaderContent.Markdown]: the shared renderer,
 * in a WebView.
 *
 * Where [RenderedTextView] draws a document's source as text, this hands that source across to a
 * renderer that styles it — the same one the desktop app runs. So there are no spans here and
 * nothing to reconcile; there is a page, and a document pushed into it.
 *
 * **Deliberately no chrome work.** The WebView goes exactly where the `ScrollView` was, with the
 * same constant top inset. The scroll position is reported out for the progress indicator, and
 * the reading line, a source line, for the reading position. Making the chrome *collapse* over
 * it — nested scroll, which a WebView makes materially harder than the native container that
 * design was written for — is planned separately.
 *
 * Search and the table of contents cross here in both directions, because both belong to the
 * rendering and the rendering is in the page: requests go in through [commands], and the page
 * reports its outline, the heading being read and its match count back out. Compose draws all
 * three — the WebView draws no chrome of its own.
 *
 * The page underneath is usually the Activity's, shared with the editor's preview pane — see
 * [rememberDocumentHost]. What this reader owns either way is its *document*: adopted on the way
 * in, dropped from the path space on the way out.
 */
@Composable
fun WebViewReader(
    /** Markdown source. The page renders it; nothing on this side does. */
    source: String,
    /** Lines of [source] before the file's first line; see `ReaderContent.Markdown`. */
    lineOffset: Int,
    /** The document's own URI, adopted into the host's path space so relative images resolve. */
    documentUri: String,
    fileName: String,
    settings: RendererSettings,
    padding: PaddingValues,
    /** Where to put the reader when the document renders. Read once per render, not observed. */
    readingPosition: State<ReadingPosition?>,
    onScroll: (scrollY: Int, maxScrollY: Int) -> Unit,
    /** The line of the file at the top of the reading area, once the scroll has rested. */
    onReadingLineChange: (line: Float) -> Unit,
    /** A link inside the document is about to move the reader away from this line of the file. */
    onLinkJump: (line: Float) -> Unit,
    /** A place to put the reader now, such as one jumped back to. Null when there is none. */
    reveal: RevealRequest?,
    /** The page has been asked to go to [reveal]; pass its id back. */
    onRevealComplete: (id: Long) -> Unit,
    /** Set when the reading line is wanted now, through [onReadingLineChange]. */
    positionRequest: Long?,
    /**
     * This WebView cannot run the renderer, so the caller should draw the document some other
     * way. Carries the WebView version when known.
     */
    onRendererUnavailable: (webViewVersion: String?) -> Unit,
    /**
     * Search and outline requests, from the chrome that draws them.
     *
     * A flow rather than parameters because these are requests, not state: "next match" has no
     * value to hold. Collected for as long as this reader is composed, which is also as long as
     * the page it drives exists.
     */
    commands: Flow<PageCommand>,
    /** Screens to scroll, from Page Up, Page Down and the volume keys. */
    pageSteps: Flow<PageStep>,
    /** The document's outline, as the page rendered it. */
    onOutlineChange: (List<HeadingItem>) -> Unit,
    /** The heading being read, by slug, or null in a document with no headings. */
    onActiveHeadingChange: (slug: String?) -> Unit,
    /** Which match the page's find is on, and how many there are. An index of -1 means none. */
    onFindStateChange: (index: Int, total: Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Chrome drawn over the reader. Pushed into the page as document padding rather than applied
     * here, for the same reason [RenderedTextView] puts it inside its `ScrollView`: the chrome
     * collapses on scroll, and an inset applied from out here would leave a dead band behind
     * when it goes.
     */
    contentTopInset: Dp = 0.dp,
    /**
     * How much of the top of the reader the chrome is covering now. It starts out as
     * [contentTopInset] and shrinks as the chrome collapses, where the inset stays put.
     */
    coveredTop: Dp = contentTopInset,
) {
    // Plain fields rather than snapshot state, for the reason [ReaderContentController] gives at
    // length: this is written from a WebView callback and read from another, and a snapshot write
    // from either would invalidate the composition on every document that renders.
    val restore = remember { ScrollRestore() }
    // The host outlives this composition, so it would otherwise hold whichever callbacks the
    // first composition happened to pass.
    val unavailable by rememberUpdatedState(onRendererUnavailable)
    val outlineChanged by rememberUpdatedState(onOutlineChange)
    val activeHeadingChanged by rememberUpdatedState(onActiveHeadingChange)
    val findStateChanged by rememberUpdatedState(onFindStateChange)
    val readingLineChanged by rememberUpdatedState(onReadingLineChange)
    val linkJumped by rememberUpdatedState(onLinkJump)
    val revealCompleted by rememberUpdatedState(onRevealComplete)

    // Attached rather than constructed with. A held host is shared with every document that comes
    // after this one, so what this reader hands over has to come back when it leaves: a report
    // arriving late would otherwise reach a disposed composition, and through it a ViewModel that
    // has moved on to another document. [rememberDocumentHost] guards the way out.
    val host = rememberDocumentHost {
        ReaderEvents(
            onDocumentRendered = { restore.run() },
            onRendererUnavailable = { unavailable(it) },
            onOutlineChanged = { outlineChanged(it) },
            onActiveHeadingChanged = { activeHeadingChanged(it) },
            onFindStateChanged = { index, total -> findStateChanged(index, total) },
            onReadingLineChanged = { path, line ->
                // Until the restore has run, the page is reporting where a fresh render left it.
                if (path == restore.path && !restore.isArmed) {
                    readingLineChanged((line - restore.lineOffset).coerceAtLeast(0f))
                }
            },
            onLinkJump = { path, line ->
                if (path == restore.path) linkJumped((line - restore.lineOffset).coerceAtLeast(0f))
            },
        )
    }

    restore.host = host
    restore.target = { readingPosition.value }

    // Adopting is what makes a virtual path resolvable, so it happens before the document is
    // pushed — and is undone when the reader leaves, or a closed document stays reachable.
    val virtualPath = remember(host, documentUri, fileName) {
        host.paths.adoptDocument(Uri.parse(documentUri), fileName)
    }
    DisposableEffect(host, virtualPath) {
        onDispose { host.paths.forget(virtualPath) }
    }

    LaunchedEffect(host, virtualPath, source) {
        restore.arm(virtualPath, source, lineOffset)
        host.showDocument(virtualPath, source)
    }

    LaunchedEffect(host, settings) {
        host.applySettings(settings)
    }

    LaunchedEffect(host, contentTopInset) {
        host.applyContentInset(contentTopInset.value)
    }

    LaunchedEffect(host, coveredTop) {
        host.applyCoveredTop(coveredTop.value)
    }

    LaunchedEffect(host, commands) {
        commands.collect { command -> host.send(command) }
    }

    LaunchedEffect(host, pageSteps) {
        pageSteps.collect { step -> host.scrollPage(step.sign) }
    }

    LaunchedEffect(host, positionRequest) {
        if (positionRequest != null) host.requestReadingLine()
    }

    LaunchedEffect(host, reveal) {
        val request = reveal ?: return@LaunchedEffect
        restore.reveal(request.position)
        revealCompleted(request.id)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(padding)
    ) {
        DocumentPageView(host = host, onScroll = onScroll)
    }
}

/**
 * A reading position waiting for a document to exist.
 *
 * Restoring before the page reports pixels scrolls a document of zero height, which lands at the
 * top and reads as the feature simply not working — so the request is armed when a document is
 * pushed and spent on the render that follows, once.
 */
private class ScrollRestore {
    var host: WebViewDocumentHost? = null
    var target: () -> ReadingPosition? = { null }

    /** The document armed for, and how its lines relate to the file's. */
    var path: String? = null
        private set
    var lineOffset: Int = 0
        private set
    private var lineCount: Int = 0

    var isArmed: Boolean = false
        private set

    fun arm(virtualPath: String, source: String, offset: Int) {
        isArmed = true
        path = virtualPath
        lineOffset = offset
        lineCount = source.count { it == '\n' } + 1 - offset
    }

    fun run() {
        if (!isArmed) return
        isArmed = false
        val position = target() ?: return
        if (position.isStart) return
        reveal(position)
    }

    /**
     * Puts the reader at [position] in the document armed for. Before that document renders
     * this does nothing that lasts, but nothing is lost: the render restores [target], which is
     * already the place asked for.
     */
    fun reveal(position: ReadingPosition) {
        val line = position.lineWithin(lineCount)
        host?.restorePosition(line?.plus(lineOffset), position.progress)
    }
}
