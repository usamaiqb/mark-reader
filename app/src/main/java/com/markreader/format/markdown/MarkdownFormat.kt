package com.markreader.format.markdown

import com.markreader.R
import com.markreader.format.DocumentFormat
import com.markreader.format.FormatCapabilities
import com.markreader.format.PageFormat
import com.markreader.format.ReaderContent

/**
 * Markdown, handed to the shared renderer as source.
 *
 * Both surfaces that draw Markdown are the page — the reader and the editor's preview — and the
 * page owns its own rendering, so there is nothing here to build, cache or invalidate.
 */
object MarkdownFormat : DocumentFormat {

    override val capabilities = FormatCapabilities(
        hasHeadings = true,
        hasRawView = true,
        isMonospaced = false,
        hasEditorPreview = true,
        hasFormattingToolbar = true
    )

    override val nameRes = R.string.viewer_subtitle_markdown

    override val editorPlaceholderRes = R.string.editor_placeholder_markdown

    override val creationMimeType = "text/markdown"

    /** Null: handing source to the page cannot fail. */
    override val renderFailureWarningRes: Int? = null

    /** The source, unchanged. The page renders it; nothing on this side does. */
    override suspend fun load(text: String): ReaderContent =
        ReaderContent.Page(text, PageFormat.Markdown)
}
