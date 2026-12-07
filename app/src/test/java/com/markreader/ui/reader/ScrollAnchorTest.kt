package com.markreader.ui.reader

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** A layout of uniform lines: [charsPerLine] characters and [lineHeight] pixels each. */
private class FakeLines(
    private val charsPerLine: Int = 10,
    private val lineHeight: Int = 20,
    override val lineCount: Int = 100
) : LineMetrics {
    override fun getLineForOffset(offset: Int): Int = offset / charsPerLine
    override fun getLineTop(line: Int): Int = line * lineHeight
}

/** The anchor math: an offset to a scroll position, and a source line both ways. */
class ScrollAnchorTest {

    // Three source lines. The second, offsets 6 to 29, wraps onto two layout lines.
    private val text = "short\n" + "x".repeat(23) + "\nend"
    private val starts = sourceLineStarts(text)

    /** Layout lines that start at 0, 6, 16 and 30, each 20 pixels tall. */
    private val wrapped = object : LineMetrics {
        private val lineStarts = intArrayOf(0, 6, 16, 30)
        override val lineCount = lineStarts.size
        override fun getLineForOffset(offset: Int): Int = lineStarts.indexOfLast { it <= offset }
        override fun getLineTop(line: Int): Int = line * 20
    }

    @Test
    fun `line starts follow each newline`() {
        assertArrayEquals(intArrayOf(0, 6, 30), starts)
        assertArrayEquals(intArrayOf(0), sourceLineStarts(""))
        assertArrayEquals(intArrayOf(0, 2), sourceLineStarts("a\n"))
    }

    @Test
    fun `the top of the text is line zero`() {
        assertEquals(0f, sourceLineAt(wrapped, starts, 0), 0f)
        assertEquals(0f, sourceLineAt(wrapped, starts, -40), 0f)
    }

    @Test
    fun `a wrapped line counts its fraction across both layout lines`() {
        // Line 1 runs from 20 to 60, so 30 is a quarter of the way in.
        assertEquals(1.25f, sourceLineAt(wrapped, starts, 30), 0.001f)
    }

    @Test
    fun `the last line runs to the bottom of the layout`() {
        assertEquals(2.5f, sourceLineAt(wrapped, starts, 70), 0.001f)
    }

    @Test
    fun `a line goes back to the height it was read at`() {
        for (y in listOf(0, 10, 20, 30, 45, 60, 70)) {
            assertEquals(y, layoutYForSourceLine(wrapped, starts, sourceLineAt(wrapped, starts, y)))
        }
    }

    @Test
    fun `a line past the end resolves to the end of the text`() {
        assertEquals(80, layoutYForSourceLine(wrapped, starts, 9f))
    }

    @Test
    fun `a TextView resolves through its top padding`() {
        assertEquals(56, scrollYForOffsetInText(FakeLines(), paddingTop = 16, offset = 25))
    }

    @Test
    fun `an offset in the first line resolves to the padding alone`() {
        assertEquals(16, scrollYForOffsetInText(FakeLines(), paddingTop = 16, offset = 3))
    }
}
