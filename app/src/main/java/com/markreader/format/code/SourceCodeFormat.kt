package com.markreader.format.code

import com.markreader.R
import com.markreader.format.DocumentFormat
import com.markreader.format.FormatCapabilities
import com.markreader.format.PageFormat
import com.markreader.format.ReaderContent

/**
 * Source code, drawn by the shared renderer's Shiki `CodeViewer`.
 *
 * The renderer detects the grammar from the virtual path's filename and first-line shebang,
 * highlights with VS Code Dark+/Light+ themes, and falls back to plain text on oversized files.
 *
 * There is no raw view: the highlighted form is the source, coloured. That is also why the
 * viewer names the format in its chrome instead of claiming to show a "rendered" document.
 */
object SourceCodeFormat : DocumentFormat {

    override val capabilities = FormatCapabilities(
        hasHeadings = false,
        hasRawView = false,
        isMonospaced = true,
        hasEditorPreview = false,
        hasFormattingToolbar = false
    )

    override val nameRes = R.string.viewer_subtitle_source_code

    override val editorPlaceholderRes = R.string.editor_placeholder_text

    /**
     * `text/plain`, not a per-language MIME type. The picker uses this to name a *new* file, and
     * offering `text/x-kotlin` there would have the system suggest an extension for a language
     * the user has not chosen yet.
     */
    override val creationMimeType = "text/plain"

    /** Null: handing source to the page cannot fail. */
    override val renderFailureWarningRes: Int? = null

    override suspend fun load(text: String): ReaderContent =
        ReaderContent.Page(text, PageFormat.Code)
}
