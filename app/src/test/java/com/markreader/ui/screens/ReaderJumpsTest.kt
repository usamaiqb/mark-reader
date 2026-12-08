package com.markreader.ui.screens

import com.markreader.data.ReadingPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderJumpsTest {

    private var current = ReadingPosition(0f, 0f)
    private val jumps = ReaderJumps(
        scope = CoroutineScope(Dispatchers.Unconfined),
        currentPosition = { current },
        onReveal = { current = it }
    )

    /** Steps back the way the screen does: ask, then the surface answers. */
    private fun goBack() {
        jumps.back()
        assertTrue(jumps.positionRequest.value != null)
        jumps.positionReported()
    }

    private val offered: JumpDirection? get() = jumps.offer.value?.direction

    @Test
    fun `a jump offers the way back, and going back reveals where it started`() {
        current = ReadingPosition(12f, 0.1f)
        jumps.record()
        current = ReadingPosition(300f, 0.6f)

        assertEquals(JumpDirection.Back, offered)
        assertTrue(jumps.canGoBack.value)

        goBack()

        assertEquals(ReadingPosition(12f, 0.1f), jumps.reveal.value?.position)
        assertEquals(ReadingPosition(12f, 0.1f), current)
        assertFalse(jumps.canGoBack.value)
        assertEquals(JumpDirection.Forward, offered)
    }

    @Test
    fun `a search records only its first move, and speaks up when it closes`() {
        current = ReadingPosition(5f, 0f)
        jumps.searchOpened()
        jumps.searchMoved()
        current = ReadingPosition(80f, 0f)
        jumps.searchMoved()
        current = ReadingPosition(160f, 0f)

        assertNull(offered)
        jumps.searchClosed()
        assertEquals(JumpDirection.Back, offered)

        goBack()
        assertEquals(ReadingPosition(5f, 0f), current)
    }

    @Test
    fun `a search that never moved says nothing`() {
        jumps.searchOpened()
        jumps.searchClosed()

        assertNull(offered)
        assertFalse(jumps.canGoBack.value)
    }

    @Test
    fun `a consumed reveal is cleared, and a stale id is not`() {
        jumps.record(from = ReadingPosition(3f, 0f))
        current = ReadingPosition(90f, 0f)
        goBack()
        val id = jumps.reveal.value!!.id

        jumps.onRevealConsumed(id - 1)
        assertEquals(id, jumps.reveal.value?.id)
        jumps.onRevealConsumed(id)
        assertNull(jumps.reveal.value)
    }

    @Test
    fun `a step waits for the surface to say where the reader is`() {
        current = ReadingPosition(10f, 0f)
        jumps.record()
        // The scroll has not rested yet: the last report is still the place before the jump.
        jumps.back()
        assertEquals(ReadingPosition(10f, 0f), current)
        assertNull(jumps.reveal.value)

        current = ReadingPosition(400f, 0f)
        jumps.positionReported()
        assertEquals(ReadingPosition(10f, 0f), current)

        jumps.forward()
        jumps.positionReported()
        assertEquals(ReadingPosition(400f, 0f), current)
    }

    @Test
    fun `a step goes anyway when the surface never answers`() {
        current = ReadingPosition(10f, 0f)
        jumps.record()
        current = ReadingPosition(400f, 0f)

        jumps.back()
        runBlocking { withTimeoutOrNull(STEP_WAIT_MS) { jumps.reveal.first { it != null } } }

        assertEquals(ReadingPosition(10f, 0f), current)
    }

    @Test
    fun `a silent jump can be gone back from, but is not offered`() {
        jumps.record(from = ReadingPosition(0f, 0f), notify = false)

        assertNull(offered)
        assertTrue(jumps.canGoBack.value)
    }

    @Test
    fun `a timed-out offer does not dismiss the one after it`() {
        jumps.record(from = ReadingPosition(3f, 0f))
        val first = jumps.offer.value!!.id
        jumps.record(from = ReadingPosition(9f, 0f))

        jumps.dismissOffer(first)
        assertEquals(JumpDirection.Back, offered)
        jumps.dismissOffer(jumps.offer.value!!.id)
        assertNull(offered)
    }

    @Test
    fun `clearing forgets every place, and the offer`() {
        jumps.record(from = ReadingPosition(0f, 0f))
        jumps.clear()

        assertFalse(jumps.canGoBack.value)
        assertNull(offered)
    }

    private companion object {
        const val STEP_WAIT_MS = 2_000L
    }
}
