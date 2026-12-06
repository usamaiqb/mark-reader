package com.markreader.ui.reader

import com.markreader.data.ReadingPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JumpHistoryTest {

    private fun at(line: Float) = ReadingPosition(line, 0f)

    @Test
    fun `back returns to where the jump started, and forward to where it went`() {
        val history = JumpHistory()
        history.recordJump(at(10f))

        assertEquals(at(10f), history.goBack(current = at(200f)))
        assertTrue(history.canGoForward)
        assertEquals(at(200f), history.goForward(current = at(10f)))
        assertTrue(history.canGoBack)
    }

    @Test
    fun `nothing to go back to is null`() {
        val history = JumpHistory()

        assertFalse(history.canGoBack)
        assertNull(history.goBack(current = at(5f)))
        assertNull(history.goForward(current = at(5f)))
    }

    @Test
    fun `a new jump clears the way forward`() {
        val history = JumpHistory()
        history.recordJump(at(10f))
        history.goBack(current = at(200f))

        history.recordJump(at(10f))

        assertFalse(history.canGoForward)
    }

    @Test
    fun `places on the same line are one place`() {
        val history = JumpHistory()
        history.recordJump(at(10.2f))
        history.recordJump(at(40f))
        history.recordJump(at(10.8f))

        assertEquals(at(10.8f), history.goBack(current = at(90f)))
        assertEquals(at(40f), history.goBack(current = at(10.8f)))
        assertNull(history.goBack(current = at(40f)))
    }

    @Test
    fun `a place the reader is already at is skipped`() {
        val history = JumpHistory()
        history.recordJump(at(10f))
        history.recordJump(at(50f))

        assertEquals(at(10f), history.goBack(current = at(50.5f)))
    }

    @Test
    fun `the oldest places are dropped past the limit`() {
        val history = JumpHistory(maxEntries = 3)
        for (line in 1..5) history.recordJump(at(line * 10f))

        assertEquals(at(50f), history.goBack(current = at(0f)))
        assertEquals(at(40f), history.goBack(current = at(50f)))
        assertEquals(at(30f), history.goBack(current = at(40f)))
        assertNull(history.goBack(current = at(30f)))
    }
}
