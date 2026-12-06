package com.markreader.ui.screens

import androidx.annotation.StringRes
import com.markreader.R
import com.markreader.data.ReadingPosition
import com.markreader.ui.reader.JumpHistory
import com.markreader.ui.reader.JumpOrigin
import com.markreader.ui.reader.RevealRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Which way a snackbar offers to go. */
enum class JumpDirection { Back, Forward }

/** A snackbar after a jump: what happened, and the way back (or forward) it offers. */
data class JumpNotice(@param:StringRes val messageRes: Int, val offer: JumpDirection)

/**
 * The reader's jumps in one document: where they came from, going back and forward, and the
 * snackbar that offers it.
 *
 * Its own class rather than more of the view model, which records into it when a jump starts and
 * leaves the rest here. [currentPosition] is where the reader was when the scroll last rested;
 * [onReveal] is told where a jump back or forward is going before the surface gets there, so a
 * surface drawn in the meantime starts there too.
 *
 * **Going back asks first.** A surface reports where the reader is only once the scroll rests, so
 * right after a jump — exactly when the snackbar invites a tap — [currentPosition] is still the
 * place before it. Going back from there would keep the wrong place for going forward, or find
 * the place to go back to already "current" and do nothing. So a step asks the surface for the
 * line now through [positionRequest], and runs when [positionReported] says it has answered, or
 * after [POSITION_WAIT_MS] with whatever is known.
 */
class ReaderJumps(
    private val scope: CoroutineScope,
    private val currentPosition: () -> ReadingPosition,
    private val onReveal: (ReadingPosition) -> Unit,
) {
    private val history = JumpHistory()
    private var nextRevealId = 0L

    /** Whether the search open now has moved the reader yet; see [searchMoved]. */
    private var hasSearchMoved = false

    private val _reveal = MutableStateFlow<RevealRequest?>(null)

    /** A place for the surface to go now. Cleared through [onRevealConsumed]. */
    val reveal: StateFlow<RevealRequest?> = _reveal.asStateFlow()

    private val _positionRequest = MutableStateFlow<Long?>(null)

    /** Set while a step waits to hear where the reader is: the surface should report its line now. */
    val positionRequest: StateFlow<Long?> = _positionRequest.asStateFlow()
    private var nextPositionRequestId = 0L
    private var pendingStep: (() -> Unit)? = null
    private var pendingStepTimeout: Job? = null

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    // Conflated: a notice nobody saw in time is replaced by the newer one, never queued behind it.
    private val noticeQueue = Channel<JumpNotice>(Channel.CONFLATED)
    val notices: Flow<JumpNotice> = noticeQueue.receiveAsFlow()

    /** The reader is about to leave [from] for [origin]'s target. */
    fun record(origin: JumpOrigin, from: ReadingPosition = currentPosition(), notify: Boolean = true) {
        history.recordJump(from)
        _canGoBack.value = true
        if (notify) noticeQueue.trySend(JumpNotice(messageFor(origin), JumpDirection.Back))
    }

    /** A link inside the document is leaving source line [line]. */
    fun linkFollowed(line: Float) {
        record(JumpOrigin.Link, ReadingPosition(line, currentPosition().progress))
    }

    /** The search bar opened. Its first move records where the reader was; see [searchMoved]. */
    fun searchOpened() {
        hasSearchMoved = false
    }

    /**
     * The search moved the reader to a match. Only the first move of a search is a jump: the place
     * to go back to is where the reader was before searching, not the match before this one.
     * Silent until the bar closes, so a snackbar does not come up under the reader's typing.
     */
    fun searchMoved() {
        if (hasSearchMoved) return
        hasSearchMoved = true
        record(JumpOrigin.Search, notify = false)
    }

    /** The search bar closed. If the search moved the reader, now offer the way back. */
    fun searchClosed() {
        if (hasSearchMoved && history.canGoBack) {
            noticeQueue.trySend(JumpNotice(messageFor(JumpOrigin.Search), JumpDirection.Back))
        }
        hasSearchMoved = false
    }

    fun back() = afterPositionReport {
        val target = history.goBack(currentPosition())
        if (target != null) {
            go(target)
            noticeQueue.trySend(JumpNotice(R.string.jump_notice_back, JumpDirection.Forward))
        }
    }

    fun forward() = afterPositionReport {
        val target = history.goForward(currentPosition())
        if (target != null) {
            go(target)
            noticeQueue.trySend(JumpNotice(R.string.jump_notice_forward, JumpDirection.Back))
        }
    }

    /** The surface reported where the reader is. Runs a step that was waiting to hear it. */
    fun positionReported() {
        pendingStepTimeout?.cancel()
        pendingStepTimeout = null
        _positionRequest.value = null
        val step = pendingStep ?: return
        pendingStep = null
        step()
        _canGoBack.value = history.canGoBack
    }

    private fun afterPositionReport(step: () -> Unit) {
        pendingStep = step
        _positionRequest.value = ++nextPositionRequestId
        pendingStepTimeout?.cancel()
        pendingStepTimeout = scope.launch {
            delay(POSITION_WAIT_MS)
            positionReported()
        }
    }

    fun onRevealConsumed(id: Long) {
        if (_reveal.value?.id == id) _reveal.value = null
    }

    /** Another document opened: nothing here is a place in it. */
    fun clear() {
        pendingStepTimeout?.cancel()
        pendingStep = null
        _positionRequest.value = null
        history.clear()
        hasSearchMoved = false
        _reveal.value = null
        _canGoBack.value = false
    }

    private fun go(target: ReadingPosition) {
        onReveal(target)
        _reveal.value = RevealRequest(target, ++nextRevealId)
    }

    private companion object {
        /** How long a step waits for the surface to say where the reader is before going anyway. */
        const val POSITION_WAIT_MS = 300L
    }

    private fun messageFor(origin: JumpOrigin): Int = when (origin) {
        JumpOrigin.Contents -> R.string.jump_notice_contents
        JumpOrigin.Link -> R.string.jump_notice_link
        JumpOrigin.Search -> R.string.jump_notice_search
        JumpOrigin.Restore -> R.string.jump_notice_restore
    }
}
