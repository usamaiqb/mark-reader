package com.markreader.format.code

import com.markreader.format.PageFormat
import com.markreader.format.ReaderContent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source code hands its text unchanged to the shared renderer's `CodeViewer`. */
class SourceCodeFormatTest {

    private fun load(text: String): ReaderContent.Page =
        runBlocking { SourceCodeFormat.load(text) } as ReaderContent.Page

    @Test
    fun `source is handed over unchanged for the code viewer`() {
        val source = "fun main() {\n    println(\"hi\")\n}"

        val content = load(source)

        assertSame(source, content.source)
        assertEquals(PageFormat.Code, content.format)
    }

    @Test
    fun `backticks in source are left untouched`() {
        val source = "before\n```\ncode\n```\nafter"

        assertSame(source, load(source).source)
    }

    @Test
    fun `an empty file still loads for the code viewer`() {
        val content = load("")

        assertSame("", content.source)
        assertEquals(PageFormat.Code, content.format)
    }

    @Test
    fun `loading cannot fail, so there is no failure to warn about`() {
        assertNull(SourceCodeFormat.renderFailureWarningRes)
    }

    @Test
    fun `source code is monospaced and offers no markup capabilities`() {
        val capabilities = SourceCodeFormat.capabilities

        assertTrue(capabilities.isMonospaced)
        assertFalse(capabilities.hasHeadings)
        assertFalse(capabilities.hasRawView)
        assertFalse(capabilities.hasEditorPreview)
        assertFalse(capabilities.hasFormattingToolbar)
    }
}
