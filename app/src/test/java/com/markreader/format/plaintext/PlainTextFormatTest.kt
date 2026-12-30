package com.markreader.format.plaintext

import com.markreader.format.PageFormat
import com.markreader.format.ReaderContent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Plain text hands its source unchanged to the shared renderer's `CodeViewer`. */
class PlainTextFormatTest {

    private fun load(text: String): ReaderContent.Page =
        runBlocking { PlainTextFormat.load(text) } as ReaderContent.Page

    @Test
    fun `the document is handed over without being copied`() {
        val source = "plain text, no markup\nand a second line"

        val content = load(source)

        assertSame(source, content.source)
        assertEquals(PageFormat.Code, content.format)
    }

    @Test
    fun `an empty document still loads`() {
        val content = load("")

        assertSame("", content.source)
        assertEquals(PageFormat.Code, content.format)
    }

    @Test
    fun `rendering is the source, so there is no failure to warn about`() {
        assertNull(PlainTextFormat.renderFailureWarningRes)
    }

    @Test
    fun `no capability survives without markup`() {
        val capabilities = PlainTextFormat.capabilities

        assertFalse(capabilities.hasHeadings)
        assertFalse(capabilities.hasRawView)
        assertFalse(capabilities.hasEditorPreview)
        assertFalse(capabilities.hasFormattingToolbar)
        assertFalse(capabilities.isMonospaced)
    }
}
