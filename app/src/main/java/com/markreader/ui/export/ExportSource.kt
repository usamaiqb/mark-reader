package com.markreader.ui.export

import com.markreader.format.PageFormat
import com.markreader.format.ReaderContent

/** The source text and shared-renderer viewer an export passes to the host page. */
data class ExportSource(val text: String, val format: PageFormat)

/**
 * The text and viewer an export renders, for a document the reader has already decided how to draw.
 *
 * Export is "what you see", and what you see is [ReaderContent] — not the file. Asking the format
 * rather than reading the source is what stops a `.kt` file exporting as mis-parsed Markdown prose.
 *
 * It is emphatically *not* what is on screen at the moment the sheet opens. Raw mode shows the
 * source; "Export as PDF — print-ready document" does not offer to print the source, so the mode
 * is not consulted here. [rendered] is the format's own answer, which raw mode leaves untouched.
 *
 * @param rendered what the format made of the document, or null if it made nothing.
 * @param rawText the document's source, which is all there is to fall back on.
 */
fun exportSourceFor(rendered: ReaderContent?, rawText: String): ExportSource = when (rendered) {
    is ReaderContent.Page -> ExportSource(rendered.source, rendered.format)

    // Plain or unrendered text exports through CodeViewer so line structure stays intact.
    is ReaderContent.Spans -> ExportSource(rendered.text.toString(), PageFormat.Code)

    // No producer today; the planned CSV format is the first.
    is ReaderContent.Table,
    null -> ExportSource(rawText, PageFormat.Code)
}
