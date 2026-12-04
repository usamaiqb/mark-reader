# Known issues

## A document shows its source with a WebView warning

**Symptom:** a Markdown document opens as source text, with a warning that names the WebView
version.

**Cause:** the renderer needs Android System WebView (Chromium) 80 or later. Devices that never
update the WebView stay on the version their ROM shipped. For example, Android 7 ships version 52.

**Fix:** update Android System WebView. A higher `minSdk` does not help: the WebView updates
separately from Android, and only Android 11 and later ship 80 or newer.

## Search finds matches but does not highlight them

**Symptom:** in a rendered document, search counts matches and moves between them, but paints no
highlight.

**Cause:** the renderer paints matches with the CSS Custom Highlight API, which needs Chromium 105.

**Fix:** update Android System WebView. There is deliberately no fallback, because a fallback that
changes the DOM interferes with text selection.

## Remote images do not load

**Symptom:** an image with an `http` or `https` URL does not show. The desktop app shows it.

**Cause:** the app has no `INTERNET` permission. This is intentional: a document that can fetch a
remote URL can send data out through it.

**Fix:** none.

## Relative images do not load

**Symptom:** an image such as `![](images/chart.png)` does not show.

**Cause:** the app opens one document at a time. Android grants no access to the other files in
that folder. `SafPathSpace.adoptTree` can serve a folder, but nothing calls it yet.

**Fix:** none yet. It needs the user to grant a folder, which is planned with the library feature
([#52](https://github.com/usamaiqb/mark-reader/issues/52)).

## Sepia and AMOLED documents look light and dark

**Symptom:** with the Sepia or AMOLED reader theme, a rendered document uses the normal light or
dark colours.

**Cause:** the renderer has only VS Code's light and dark palettes.

**Fix:** none yet. The palettes belong in the desktop repo's renderer
([#51](https://github.com/usamaiqb/mark-reader/issues/51)).

## Mermaid diagrams export as source

**Symptom:** a PDF or HTML export shows a diagram's Mermaid source instead of the diagram.

**Cause:** the export file has no script, and only the live page draws diagrams.

**Fix:** none yet ([#100](https://github.com/usamaiqb/mark-reader/issues/100)).
