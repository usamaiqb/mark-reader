package com.markreader.format

/**
 * Which viewer inside the shared renderer draws a [ReaderContent.Page] document.
 *
 * Wire values match the viewer IDs registered in the vendored `viewer.js` (`FormatResolver`).
 * Sending an explicit format keeps [com.markreader.file.DocumentTypeResolver] as the single
 * authority, including for extensionless files and share intents whose virtual path has no
 * extension for the JS resolver to match.
 */
enum class PageFormat(internal val wire: String) {
    Markdown("markdown"),
    Code("code"),
}
