package com.markreader.ui.reader

import android.text.Layout

/**
 * The part of a laid-out [Layout] the anchor math in `ScrollAnchor.kt` reads.
 *
 * A seam rather than a direct call so the math can be exercised without inflating anything: what
 * it has to get right is a layout that is *absent*, which is awkward to stage with real views and
 * easy to get wrong — returning 0 instead of null once sent the viewer to the top of the document.
 *
 * Only what is read: the reading position needs [lineCount] to find the bottom of the last line,
 * which `getLineTop(lineCount)` gives.
 */
internal interface LineMetrics {
    val lineCount: Int
    fun getLineForOffset(offset: Int): Int
    fun getLineTop(line: Int): Int
}

private class LayoutLineMetrics(private val layout: Layout) : LineMetrics {
    override val lineCount: Int get() = layout.lineCount
    override fun getLineForOffset(offset: Int): Int = layout.getLineForOffset(offset)
    override fun getLineTop(line: Int): Int = layout.getLineTop(line)
}

internal fun Layout.lineMetrics(): LineMetrics = LayoutLineMetrics(this)
