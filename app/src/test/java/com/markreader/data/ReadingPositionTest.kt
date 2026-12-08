package com.markreader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingPositionTest {

    private fun entry(uri: String, at: Long) = SavedPosition(uri, ReadingPosition(1f, 0.1f), at)

    @Test
    fun `a new position goes first and replaces the file's old one`() {
        val entries = listOf(entry("a", 2), entry("b", 1))
        val recorded = ReadingPositionCodec.record(entries, entry("b", 3))
        assertEquals(listOf("b", "a"), recorded.map { it.uri })
        assertEquals(3L, recorded.first().savedAt)
    }

    @Test
    fun `the oldest file is dropped past the cap`() {
        val full = (0 until MAX_ENTRIES).map { entry("file$it", (MAX_ENTRIES - it).toLong()) }
        val recorded = ReadingPositionCodec.record(full, entry("new", 1000))
        assertEquals(MAX_ENTRIES, recorded.size)
        assertEquals("new", recorded.first().uri)
        assertFalse(recorded.any { it.uri == "file${MAX_ENTRIES - 1}" })
    }

    @Test
    fun `a line the document no longer has falls back to progress`() {
        val position = ReadingPosition(line = 40.5f, progress = 0.8f)
        assertEquals(40.5f, position.lineWithin(41))
        assertNull(position.lineWithin(40))
    }

    @Test
    fun `progress shows as a percent only once it rounds to one`() {
        assertNull(ReadingPosition(0f, 0f).progressPercent)
        // A file that fits on one screen saves no progress, however far down its line is.
        assertNull(ReadingPosition(12f, 0f).progressPercent)
        assertNull(ReadingPosition(1f, 0.004f).progressPercent)
        assertEquals(1, ReadingPosition(1f, 0.005f).progressPercent)
        assertEquals(42, ReadingPosition(30f, 0.42f).progressPercent)
        assertEquals(100, ReadingPosition(90f, 1f).progressPercent)
    }

    @Test
    fun `the top has nothing to restore`() {
        assertTrue(ReadingPosition(0f, 0f).isStart)
        // As saved on a device for a file that fits on one screen.
        assertTrue(ReadingPosition(1.278583816599621E-8f, 0f).isStart)
        assertFalse(ReadingPosition(0.5f, 0f).isStart)
        assertFalse(ReadingPosition(0f, 0.01f).isStart)
    }
}
