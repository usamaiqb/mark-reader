package com.markreader.ui.reader

import com.markreader.data.ReadingPosition
import kotlin.math.floor

/** What sent the reader somewhere else in the document. Decides what the snackbar says. */
enum class JumpOrigin {
    /** A heading picked from the table of contents. */
    Contents,

    /** A link to another place in the same document. */
    Link,

    /** A search moving to its first match. */
    Search,

    /** The document opened where it was last left, away from the top. */
    Restore,
}

/**
 * A request to put the reader at [position] now, on whichever surface is drawing.
 *
 * Carries an [id] so the same place asked for twice is two requests, and so a surface can say
 * which one it has done.
 */
data class RevealRequest(val position: ReadingPosition, val id: Long)

/**
 * The places the reader jumped away from, so they can go back, and forward again.
 *
 * Plain Kotlin and no views: a place is a [ReadingPosition], which both surfaces can reveal. A
 * jump records where the reader was; going back records where they are now on the forward stack,
 * and the other way round. A new jump clears the forward stack, as a browser does.
 *
 * Two places on the same source line are the same place, so going back and forth between two
 * spots never fills the stack with copies of them.
 */
class JumpHistory(private val maxEntries: Int = MAX_ENTRIES) {

    private val back = ArrayDeque<ReadingPosition>()
    private val forward = ArrayDeque<ReadingPosition>()

    val canGoBack: Boolean get() = back.isNotEmpty()
    val canGoForward: Boolean get() = forward.isNotEmpty()

    /** The reader is about to leave [from] for somewhere else in the document. */
    fun recordJump(from: ReadingPosition) {
        push(back, from)
        forward.clear()
    }

    /** The place to go back to, with [current] kept for going forward. Null with nowhere to go. */
    fun goBack(current: ReadingPosition): ReadingPosition? = step(back, forward, current)

    /** The place to go forward to, with [current] kept for going back. Null with nowhere to go. */
    fun goForward(current: ReadingPosition): ReadingPosition? = step(forward, back, current)

    fun clear() {
        back.clear()
        forward.clear()
    }

    private fun step(
        from: ArrayDeque<ReadingPosition>,
        to: ArrayDeque<ReadingPosition>,
        current: ReadingPosition,
    ): ReadingPosition? {
        // Skips a place the reader is already at: going there would do nothing visible.
        var target = from.removeLastOrNull() ?: return null
        while (sameLine(target, current)) {
            target = from.removeLastOrNull() ?: return null
        }
        push(to, current)
        return target
    }

    private fun push(stack: ArrayDeque<ReadingPosition>, position: ReadingPosition) {
        stack.removeAll { sameLine(it, position) }
        stack.addLast(position)
        while (stack.size > maxEntries) stack.removeFirst()
    }

    private fun sameLine(a: ReadingPosition, b: ReadingPosition): Boolean =
        floor(a.line) == floor(b.line)

    private companion object {
        const val MAX_ENTRIES = 50
    }
}
