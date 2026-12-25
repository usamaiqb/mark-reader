# Architecture

MarkReader is an offline Android reader for Markdown and source code, with an editor. It uses
Kotlin, Jetpack Compose and Material 3. A WebView draws Markdown, source code and plain text with
the document renderer of [MarkReader Desktop](https://github.com/usamaiqb/markreader-desktop).

This page is a map. Each file's header comment explains the details.

## File layout

```
app/src/main/java/com/markreader/
  MainActivity.kt          the only Activity: open and share intents, the held WebView
  file/                    reads and writes files. No UI and no renderer
    DocumentSource.kt      URI to bounded bytes, and permissions
    TextCodec.kt           bytes to text and back, with the same encoding
    DocumentTypeResolver.kt  the only place that decides what a document is
  format/                  what a document is, not how it looks
    FormatRegistry.kt      DocumentType to DocumentFormat, an exhaustive `when`
    DocumentFormat.kt      load(text) returns ReaderContent
    ReaderContent.kt       the shapes the reader can draw
    FormatCapabilities.kt  what the chrome can offer for a format
    markdown/, code/, plaintext/
  webview/                 the Android host of the shared renderer
    WebViewDocumentHost.kt  window.markreader, the page bridges, navigation
    ReaderHostHolder.kt    one WebView for the Activity's life
    SafPathSpace.kt        virtual paths for SAF documents
    DocumentResourceHandler.kt  serves document text and images to the page
    FontResourceHandler.kt  serves the bundled fonts to the page
    ReaderRendererSettings.kt  preferences as renderer settings
    ExternalLinks.kt       the schemes that open outside the app
  ui/reader/               the reading surfaces
    WebViewReader.kt       the page in the reader
    WebViewPreview.kt      the page in the editor's preview tab
    DocumentPageView.kt    the container each surface puts the page in
    ReaderContentView.kt   the TextView for raw mode and plain text
    ChromeDragObserver.kt  shows and hides the top bar from touches
  ui/export/               PDF and HTML export
  ui/screens/              Home, Viewer, Editor, Settings and their view models
  ui/expressive/           the Material 3 expressive components the screens share
  ui/theme/, ui/navigation/
  data/                    preferences and recent files
app/src/main/assets/renderer/  ← built in markreader-desktop. See MANIFEST.md there
app/src/main/res/font/     bundled fonts, for Compose, the TextView and the page
```

## Two drawing surfaces

| Content | Surface |
| --- | --- |
| Markdown, source code, plain text and CSV (`MarkdownViewer` and `CodeViewer`) | The page, in a WebView |
| Raw mode, binary files and the old-WebView fallback | The app's `TextView` in a `ScrollView` |

`ReaderContent` makes the choice, so the compiler checks it. Search and the outline run in the
surface that draws. `ViewerViewModel.usesPageFind` makes that one decision.

A theme or font change re-renders nothing. The page restyles from its `RendererSettings`, and
the `TextView` from its style. The one exception is `repaintSearchHighlights`: raw-mode search
highlights are spans in palette colours, so they must be painted again.

## One page, three users

`ReaderHostHolder` holds one WebView for the life of the Activity. It warms the page after the
first frame. The reader, the editor preview and export all use this one page.

- **Use the Activity, not the application.** A WebView with the application context breaks text
  selection.
- **Put the page in a container that the surface owns** (`DocumentPageView`), never directly in
  an `AndroidView`. During a navigation animation, the outgoing surface otherwise resizes the page
  under the incoming one.
- **Only a surface that draws claims the page's callbacks.** The reader and the preview use
  `rememberDocumentHost`, which attaches their `ReaderEvents`. Export uses
  `rememberPageRenderer`, which attaches nothing. Otherwise an export blanks the reader's outline.
- **Page state is not a render argument.** The reader sets the content inset to its chrome
  height. The preview must set it back.

The page reports to the app through `__mdrHost`: the outline, the active heading, the match
count and export results. The app commands the page through `__mdrPage`. See
`WebViewDocumentHost.kt` and `assets/renderer/android-host.js`.

## The shared renderer

Desktop owns the renderer. This app is one of its hosts.

- **Do not edit the generated files in `assets/renderer/`.** Change them in the desktop repo,
  then copy them in again. `MANIFEST.md` lists the three files written here, and the procedure.
- **Share document presentation; keep platform integration here.** Palettes, document kinds and
  document CSS belong in the desktop repo, in `document-overrides.css`. Chrome insets, fonts and
  SAF belong here.
- **`markdown.css` and `highlight.css` are verbatim VS Code files.** They must stay
  byte-identical to upstream.
- **`ReaderContent.Page` carries source and a `PageFormat`, not HTML.** The renderer is
  JavaScript in the page, routing to `MarkdownViewer` or `CodeViewer`. Kotlin cannot produce
  rendered HTML without a second renderer implementation.
- **The renderer files are committed, not generated.** F-Droid rebuilds the APK and compares it
  with ours, so the build must not run `npm install`. For the same reason, keep
  `dependenciesInfo { includeInApk = false }` in `app/build.gradle.kts`.
- **The bundled fonts stay in `res/font/`.** `FontResourceHandler` serves them by `R.font` id
  under `/__mdr_fonts/`. Their `@font-face` rules are in `android-host.html`, because desktop
  bundles no fonts.

## Security

The page renders untrusted HTML. No layer is sufficient alone.

| Layer | Where | Stops |
| --- | --- | --- |
| No `INTERNET` permission | `AndroidManifest.xml` | Any network request, so a document cannot send data out |
| CSP | `android-host.html` | Inline and injected scripts. `connect-src` is `'self'`, because `readFile` is a same-origin fetch |
| Sanitizer | `sanitizer.js` (desktop) | Scripts, frames, forms and `javascript:` URLs in document HTML |
| Resource handler | `DocumentResourceHandler.kt`, `SafPathSpace.kt` | Reads of anything except the documents the user opened |
| Navigation | `WebViewDocumentHost.kt`, `ExternalLinks.kt` | Page navigation. Only allowlisted schemes open in another app |

JavaScript is on in the reader's WebView only. The print WebView in `ExportManager` keeps it
off.

## Export

The page builds a standalone HTML file in a detached container, with its own engine. It never
prints the live page, so a search, the reading position and the document are not changed by an
export.

- Stylesheets are inlined, and images become `data:` URIs.
- A resource that cannot be read loses its `src` and keeps its alt text. An
  `appassets.androidplatform.net` URL must never leave the app.
- The bundled fonts are named, not embedded. Every font stack ends in a generic family.
- Export asks the format what the document is (`exportSourceFor`), not the view mode.

## The top bar

The top bar reacts to touches, not to scroll positions. A position cannot tell a finger from a
relayout. The only position fact used is "at the top".

`chromeDragObserver` reads pointer events in the `Initial` pass and consumes nothing.
`ChromeDragTracker` ignores movement where `|dx| > |dy|`, so a swipe across a wide table does not
hide the bar. Do not take the gesture into Compose: the header comment in `ChromeDragObserver.kt`
explains why that breaks sideways scrolling.

## Rules for UI strings

- A commit that deletes a string also deletes its translations. `ExtraTranslation` is a lint
  error.
- A new string can land before its translations. `MissingTranslation` is a warning
  (`app/lint.xml`).
- The app language follows the device, or the language picked in Settings. Android 13 and later
  store that language, and also offer it in system settings. See `data/AppLanguage.kt`.
