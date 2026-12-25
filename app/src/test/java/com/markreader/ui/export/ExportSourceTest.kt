package com.markreader.ui.export

import com.markreader.format.PageFormat
import com.markreader.format.ReaderContent
import org.junit.Assert.assertEquals
import org.junit.Test

/** What export renders: the format's source and viewer, never the raw-mode toggle. */
class ExportSourceTest {

    @Test
    fun `markdown exports through the markdown viewer`() {
        assertEquals(
            ExportSource("# Title", PageFormat.Markdown),
            exportSourceFor(
                ReaderContent.Page("# Title", PageFormat.Markdown),
                rawText = "ignored",
            ),
        )
    }

    @Test
    fun `source code and plain text export through the code viewer unchanged`() {
        val code = ReaderContent.Page("fun main() {}\n```\nnot a fence", PageFormat.Code)

        assertEquals(
            ExportSource(code.source, PageFormat.Code),
            exportSourceFor(code, rawText = "ignored"),
        )
    }

    @Test
    fun `spans text exports through the code viewer without fencing`() {
        assertEquals(
            ExportSource("* not a list\n# not a heading", PageFormat.Code),
            exportSourceFor(ReaderContent.Spans("* not a list\n# not a heading"), ""),
        )
    }

    @Test
    fun `a document the format made nothing of falls back to raw text in the code viewer`() {
        assertEquals(
            ExportSource("whatever was read", PageFormat.Code),
            exportSourceFor(rendered = null, rawText = "whatever was read"),
        )
    }
}
