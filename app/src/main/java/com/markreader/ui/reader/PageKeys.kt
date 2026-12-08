package com.markreader.ui.reader

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester

/** A screen's worth of scrolling, down or up, asked for by a key. */
enum class PageStep(val sign: Int) {
    Down(1),
    Up(-1),
}

/**
 * How much of the visible reading area one [PageStep] moves: a little less than all of it, so the
 * last lines of one screen are still in view at the top of the next and the eye can find its place.
 */
const val PAGE_STEP_SHARE = 0.9f

/**
 * The step a key asks for, or null for a key the reader leaves alone.
 *
 * Page Up and Page Down always scroll. The volume keys scroll only when [volumeKeysScroll] is on,
 * because taking them means they no longer change the volume while a document is open.
 */
fun pageStepFor(keyCode: Int, volumeKeysScroll: Boolean): PageStep? = when (keyCode) {
    KeyEvent.KEYCODE_PAGE_DOWN -> PageStep.Down
    KeyEvent.KEYCODE_PAGE_UP -> PageStep.Up
    KeyEvent.KEYCODE_VOLUME_DOWN -> if (volumeKeysScroll) PageStep.Down else null
    KeyEvent.KEYCODE_VOLUME_UP -> if (volumeKeysScroll) PageStep.Up else null
    else -> null
}

/**
 * Key events from the Activity, offered to the screen on show before any view sees them.
 *
 * At the Activity because nothing below it sees every key. A focused WebView takes Page Down and
 * scrolls by its own idea of a page, which the chrome drawn over it does not enter into; and a
 * volume key reaches no view at all when nothing has focus, which is most of the time in a reader.
 */
class KeyInterceptor {
    /** Returns true for an event it has handled, which then goes no further. Null when no screen wants keys. */
    var handler: ((KeyEvent) -> Boolean)? = null

    fun dispatch(event: KeyEvent): Boolean = handler?.invoke(event) == true
}

/**
 * The Activity's [KeyInterceptor]. Null outside the Activity's content, where no keys are taken.
 *
 * A local rather than a parameter for the reason `LocalReaderHostHolder` gives: one
 * Activity-scoped service with one consumer, three navigation layers down.
 */
@Suppress("CompositionLocalAllowlist")
val LocalKeyInterceptor = staticCompositionLocalOf<KeyInterceptor?> { null }

/**
 * Turns key events into [PageStep]s for [onStep], and returns whether the event was one of them.
 *
 * Both halves of a key press are taken, so the release of a volume key the reader scrolled with
 * does not reach the system. A held key steps once: a smooth scroll restarted from wherever the
 * last one had got to would fall short by a different amount each time.
 */
fun handlePageKey(event: KeyEvent, volumeKeysScroll: Boolean, onStep: (PageStep) -> Unit): Boolean {
    val step = pageStepFor(event.keyCode, volumeKeysScroll) ?: return false
    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
        onStep(step)
    }
    return true
}

/**
 * Takes the page keys for as long as this is composed and [enabled], and hands each step to
 * [onStep]. Disabled, for example while there is no document to scroll, every key goes on as usual.
 *
 * It also puts focus on [focus], the reading area, when it starts taking keys and whenever
 * [holdFocus] comes back on. Android spends the first navigation key after a touch, Page Up and
 * Page Down among them, on leaving touch mode: when no view has focus it focuses the first one that
 * can take it and consumes the key before the Activity sees it. That view is the WebView, which
 * then focuses the page's first link or button and scrolls to it. With focus already on the
 * reading area there is nothing to assign, and the key goes on to [LocalKeyInterceptor].
 * [holdFocus] is off while something else needs focus, such as the search field.
 */
@Composable
fun PageKeyHandler(
    enabled: Boolean,
    volumeKeysScroll: Boolean,
    focus: FocusRequester,
    holdFocus: Boolean,
    onStep: (PageStep) -> Unit
) {
    val interceptor = LocalKeyInterceptor.current ?: return
    val isEnabled by rememberUpdatedState(enabled)
    val volumeKeys by rememberUpdatedState(volumeKeysScroll)
    val step by rememberUpdatedState(onStep)
    LaunchedEffect(enabled && holdFocus) {
        if (enabled && holdFocus) focus.requestFocus()
    }
    DisposableEffect(interceptor) {
        val handler: (KeyEvent) -> Boolean = { event ->
            isEnabled && handlePageKey(event, volumeKeys, step)
        }
        interceptor.handler = handler
        onDispose {
            // A screen composed after this one may have taken the keys already.
            if (interceptor.handler === handler) interceptor.handler = null
        }
    }
}
