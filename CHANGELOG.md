# Changelog

All notable changes to MarkReader are documented in this file.
Format follows [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [1.2.0] - 2026-12-09

### Added
- MarkReader remembers where you were in each file and opens it there again. The position is kept by source line, so it survives rotation, a font change and switching to raw mode. Positions are kept for the 200 most recent files.
- Recent files show how far through each one you read, as a percent beside the file type and when it was opened. Removing a file from the list also forgets its position.
- Jump back after moving within a document. Picking a heading, following a link that moves you, or moving to a search match shows a Jump back pill beside the menu button, which turns to Jump forward after going back. The menu's Jump back tile also returns you after a file opens at its saved place.
- A Keep screen on setting, also a toggle in the reader's menu.
- Page Up and Page Down scroll about a screen in rendered and raw views. The volume keys can do the same, with a setting that is off by default.
- A Language setting picks MarkReader's language within the app, with each language listed in its own name. On Android 13 and later it stays in step with the system's per-app language setting.

### Changed
- The reader's overflow menu is now a sheet of action tiles. It offers only the actions that apply to the open document. The floating button opens this menu instead of the editor, so it is in reach one-handed, and Edit is one of the first tiles.
- Green is the default colour palette, and MarkReader has a new icon and store listing as a document reader for Markdown, code and text files.
- Refreshed the store screenshots.
- Updated GitHub Actions CI dependencies.

### Fixed
- A language picked in the app no longer falls back to English on installs from Google Play. Every translation now ships with the app.
- The border around the reader preview in Settings used a purple-tinted grey from outside the app's palette.

## [1.1.2] - 2026-11-16

### Improved
- The top bar now hides and returns based on how you swipe, not on how far the document has scrolled. Layout changes no longer make it flicker, and swiping sideways across a wide table or code block no longer hides it.
- Updated the document renderer. Search keeps your reading position while you type, and moves only when you press Enter or next/previous. Mermaid diagrams use VS Code's theme, and subgraph titles no longer overlap their edges. Local images written as raw HTML now load like Markdown images.
- A heading picked from the table of contents now lands below the top bar instead of under it.
- Rendered documents get more width on phones. The page margin was being applied twice.
- Search in raw mode and plain-text files runs in the background and highlights every match. It used to stop at 400.
- Rebuilt the settings screen on Material 3 expressive components.

### Fixed
- The editor's Save button was hidden while the keyboard was open. Save is now in the top bar, and leaving with unsaved changes offers Save alongside Discard and Cancel.
- The table of contents and export sheets no longer jump when dragged near full height.
- Search highlights in raw mode now change colour when you switch between light and dark.

### Changed
- Settings shows the version number without the build number.
- Updated GitHub Actions CI dependencies and made the Google Play upload retryable.

## [1.1.1] - 2026-11-05

### Improved
- The editor preview now renders with the same engine as the reader, so the preview shows exactly what you will read. Images stored next to a saved document now appear in the preview.
- PDF and HTML exports now use the same rendering and styling as the reader. Images are embedded in the exported file, and an image that can't be included keeps its alt text.
- Documents open faster: the rendering engine is prepared once when the app starts and reused for every document.

### Fixed
- In raw mode, clearing the search field or closing search now removes the match highlights.
- Exporting a source code file now exports it as code instead of as Markdown text.

### Changed
- Sepia and AMOLED reading themes show as light and dark in the editor preview too, as they already do in rendered documents.
- Refreshed the store description and screenshots.
- Releases are now also uploaded to Google Play's testing track, and CI dependencies were updated.

## [1.1.0] - 2026-10-25

### Added
- Documents now render with the same engine as MarkReader for desktop. Markdown follows VS Code's preview styling, and source files get real syntax highlighting for many more languages, Rust, Ruby and TOML among them.
- Added 16 languages: Belarusian, Bosnian, Bulgarian, Croatian, Czech, French, German, Macedonian, Polish, Portuguese (Brazil), Russian, Serbian, Slovak, Slovenian, Spanish and Ukrainian.
- On Android 13 and later, you can set MarkReader's language separately from the system language in system settings.

### Improved
- Search and the table of contents work on rendered documents. Matches are highlighted in the page, and the table of contents follows the heading you are reading.
- The reading fonts you choose in settings apply to rendered documents.
- Plain-text files show "Plain text" in the mode chip instead of a view mode.

### Fixed
- Opening a non-text file after a Markdown document no longer offers an empty table of contents.

### Changed
- Rendered documents need a recent Android System WebView. If the device's WebView is too old, the reader shows the document source with a warning that names the WebView version.
- Search highlighting in rendered documents needs WebView 105 or newer. Older versions still count matches and move between them.
- Sepia and AMOLED reading themes show as light and dark in rendered documents for now.
- Updated GitHub Actions CI dependencies.

## [1.0.6] - 2026-10-12

### Fixed
- Saving a document now keeps its original text encoding. UTF-16 files, and files with a byte-order mark, used to be rewritten silently as UTF-8. If a file's encoding can't be read reliably, the editor now saves a copy instead of overwriting the original.
- The editor now falls back to a file descriptor when it can't read a document directly, as the viewer already did. Files from more storage providers now open in the editor.

### Improved
- File types are detected in one place, from the file name and its MIME type, with the content used only to overrule them. Unknown files now open as plain text and `.csv` files as CSV, where both used to fall through to Markdown.

### Changed
- Moved all user-facing text into string resources so the app can be translated.
- Updated GitHub Actions CI dependencies.

## [1.0.5] - 2026-10-04

### Improved
- Simplified the viewer's top bar to back, title, search, table of contents and overflow. The reading-surface theme is now a switch in the overflow menu, and the view mode is a menu action. The title still shows the current mode.
- Rebuilt the search bar on the Material 3 search input, which provides proper search semantics, the keyboard search action and theme colours. The bar is also more compact.

### Changed
- Removed pinch-to-zoom in the reader. The font-size setting already covers text size, and reflowable text reads better scaled through it.
- Removed the document-wide "word wrap off" mode. Wrapping can still be toggled per code block.
- Now targets Android 16 (API 36).
- Updated GitHub Actions CI dependencies.

## [1.0.4] - 2026-09-12

### Improved
- Right-to-left documents (Arabic, Hebrew) now derive their text direction from the content instead of the app locale.
- Collapsing the viewer chrome now gives the reader the space back, so immersive reading uses the full screen.

### Fixed
- Stopped the collapsing chrome from resizing the reader's scroll container and causing scroll jumps.
- Empty files can now be opened in the editor, with an Edit action offered from the empty-file state itself.
- Corrected stale navigation and save callbacks in the UI.

### Changed
- Adopted a Gradle version catalog and added detekt and lint configuration, with JVM unit tests for the reader's scroll-anchor and segment-splitting logic.

## [1.0.3] - 2026-08-21

### Added
- Bundled a sans reading font for better on-screen readability.
- Reading progress bar with a percentage badge in the viewer.
- A tappable Rendered/Raw mode pill and a dedicated reader surface-flip button.
- Auto-hiding viewer chrome on scroll and an animated search transition.
- Overhauled search UX: auto-focus, debounced highlighting, jump-to-first-match, and rounded text-hugging match highlights.

### Improved
- Reworked the reader screen with rounded icons, haptic feedback on controls, a restyled table-of-contents sheet, and an expressive export bottom sheet.
- Updated GitHub Actions CI dependencies.

### Fixed
- Stopped scroll stutter on upward scroll and preserved the scroll anchor across line-wrap toggles.
- Hardened file open, read, and save paths: safer error handling, bounded reads with BOM stripping, shared-text handling via cache file, and more reliable persistable URI grants.

## [1.0.2] - 2026-08-02

### Added
- Added a recent files list on the home screen for quicker access to previously opened documents.
- Added a dynamic colors toggle in settings, with preference persistence and viewer UI support.

### Improved
- Updated app descriptions to better highlight note-taking support.
- Updated GitHub Actions dependencies for checkout, Java setup, and release publishing.

## [1.0.1] - 2026-07-14

### Added
- Live reader preview in Settings, rendering sample prose and code with your actual colors, fonts, size, spacing, and alignment, with a light/dark toggle
- GitHub repository link in the About section

### Improved
- Redesigned Settings screen with Material 3 expressive UI: grouped rows with leading icons and animated value badges, a collapsing top app bar, restyled picker sheets, and haptic feedback on selections

## [1.0.0] - 2026-04-08

### Added
- Markdown rendering with full CommonMark support including tables
- Syntax highlighting for code files via Prism4j
- Built-in editor with Edit/Preview tabs for markdown files
- Formatting toolbar for markdown editing (bold, italic, headings, code blocks, links, lists)
- Open files from any file manager via ACTION_VIEW intent
- Save edited files in place or export via Save As
- Create new files from HomeScreen
- Material You design with dynamic color, dark and light theme support
- Edge-to-edge display
