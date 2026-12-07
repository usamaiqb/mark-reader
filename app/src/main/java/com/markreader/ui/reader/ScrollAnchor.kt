package com.markreader.ui.reader

import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/*
 * Text positions to scroll positions and back. A search result names an offset, and something
 * has to put it on screen. The reading position names a source line with a fraction, and travels
 * both ways: it is read off the scroll position and put back on open.
 */

/** Where each source line of [text] starts: line n begins at offset `result[n]`. */
internal fun sourceLineStarts(text: CharSequence): IntArray {
    var count = 1
    for (i in text.indices) if (text[i] == '\n') count++
    val starts = IntArray(count)
    var line = 1
    for (i in text.indices) if (text[i] == '\n') starts[line++] = i + 1
    return starts
}

/**
 * The source line at layout height [y], with the fraction of the way through it. Wrapped lines
 * make a source line taller than one layout line, which is what the fraction is for.
 */
internal fun sourceLineAt(lines: LineMetrics, starts: IntArray, y: Int): Float {
    if (starts.isEmpty() || y <= 0) return 0f
    var low = 0
    var high = starts.lastIndex
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (sourceLineTop(lines, starts, mid) <= y) low = mid else high = mid - 1
    }
    val top = sourceLineTop(lines, starts, low)
    val height = sourceLineBottom(lines, starts, low) - top
    val fraction = if (height > 0) ((y - top).toFloat() / height).coerceIn(0f, 1f) else 0f
    return low + fraction
}

/** The layout height of source line [line], the inverse of [sourceLineAt]. */
internal fun layoutYForSourceLine(lines: LineMetrics, starts: IntArray, line: Float): Int {
    if (starts.isEmpty()) return 0
    val index = line.toInt().coerceIn(0, starts.lastIndex)
    val top = sourceLineTop(lines, starts, index)
    val height = sourceLineBottom(lines, starts, index) - top
    return top + (height * (line - index).coerceIn(0f, 1f)).roundToInt()
}

private fun sourceLineTop(lines: LineMetrics, starts: IntArray, index: Int): Int =
    lines.getLineTop(lines.getLineForOffset(starts[index]))

private fun sourceLineBottom(lines: LineMetrics, starts: IntArray, index: Int): Int =
    if (index < starts.lastIndex) {
        sourceLineTop(lines, starts, index + 1)
    } else {
        lines.getLineTop(lines.lineCount)
    }

/** Scroll position that puts [offset] at the top of a single-TextView container. */
internal fun scrollYForOffsetInText(lines: LineMetrics, paddingTop: Int, offset: Int): Int =
    lines.getLineTop(lines.getLineForOffset(offset)) + paddingTop

// ---------- View adapters ----------

/**
 * Scroll position that puts [offset] at the top of the viewport, or null if it
 * cannot be resolved — the view may not be laid out yet. Null means "leave the scroll position
 * alone"; returning 0 here would silently jump to the top of the document.
 */
internal fun resolveScrollY(scrollView: ScrollView, offset: Int): Int? {
    val tv = scrollView.getChildAt(0) as? TextView ?: return null
    val lines = tv.layout?.lineMetrics() ?: return null
    return scrollYForOffsetInText(lines, tv.paddingTop, offset)
}

internal fun computeMaxScrollY(scrollView: ScrollView): Int {
    val child = scrollView.getChildAt(0) ?: return 0
    return (child.height + scrollView.paddingTop + scrollView.paddingBottom - scrollView.height)
        .coerceAtLeast(0)
}
