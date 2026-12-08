<div align="center">

<img src="assets/icon.svg" width="160" height="160" alt="MarkReader icon">

# MarkReader

An offline document reader for Android

<p align="center">
  <a href="https://github.com/usamaiqb/mark-reader/actions/workflows/ci.yml"><img src="https://github.com/usamaiqb/mark-reader/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/usamaiqb/mark-reader/releases"><img src="https://img.shields.io/github/downloads/usamaiqb/mark-reader/total?logo=github&logoColor=white&label=Downloads" alt="Downloads" /></a>
  <a href="https://f-droid.org/packages/com.markreader/"><img src="https://img.shields.io/f-droid/v/com.markreader?logo=fdroid&logoColor=white&label=F-Droid" alt="F-Droid" /></a>
  <a href="https://www.gnu.org/licenses/gpl-3.0"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg" alt="License: GPL v3" /></a>
</p>

</div>

Open Markdown, source code and text files, and read them cleanly rendered, with tables, math and diagrams. Write Markdown notes in the built-in editor, with live preview. No ads, no tracking, no accounts, and no internet access.

Also available on [desktop](https://github.com/usamaiqb/markreader-desktop).

<p align="center">
  <a href="https://f-droid.org/packages/com.markreader/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80" /></a>
</p>

Download the latest APK from the [Releases](https://github.com/usamaiqb/mark-reader/releases) page.

> GitHub, F-Droid and Google Play builds are signed with the same key. SHA-256 certificate fingerprint:
> `1E:09:59:11:C0:34:28:52:0E:8B:60:F7:B9:DB:F4:55:BF:38:58:18:51:6D:9C:15:90:49:68:71:C8:3D:5F:89`

## Help test on Google Play

We're working on getting MarkReader published on Google Play. The app is already available there in **closed testing**, and we need real users trying it out to get it fully published.

1. Join the [Google Group](https://groups.google.com/g/mr-testers) (approval may take a few minutes)
2. Once approved, [opt in as a tester](https://play.google.com/apps/testing/com.markreader)
3. Install the app from Google Play and open it a few times over the next two weeks

<p align="center">
  <a href="https://play.google.com/apps/testing/com.markreader"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play (testing)" height="80" /></a>
</p>

Thank you! This helps us reach far more users than F-Droid and GitHub alone.

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Home Screen" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Markdown Viewer" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Code, Math and Tables" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="Mermaid Diagrams" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="200" alt="Table of Contents" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="200" alt="Reader Settings" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="200" alt="Code Viewer in Dark Theme" />
</p>

## Features

### Reading

- **Markdown rendering** - The same engine as MarkReader for desktop, styled after VS Code's Markdown preview, with tables, task lists and fenced code blocks
- **Math and diagrams** - LaTeX math with KaTeX, and Mermaid diagrams
- **Front matter** - YAML front matter is shown as a table above the document
- **Syntax highlighting** - Source files and code blocks highlighted for dozens of languages, including Kotlin, Python, JavaScript, Rust, Ruby, Java, C/C++, HTML, CSS, JSON, YAML and TOML
- **Rendered or raw** - Switch any Markdown file between its rendered view and its source
- **Search and outline** - Find text in a document and jump between headings from the table of contents
- **Export and share** - Export a document as PDF or HTML, or share its source

### Editing

- **Built-in editor** - Write notes and edit Markdown with a live preview tab
- **Formatting toolbar** - Bold, italic, strikethrough, code, links, lists and quotes while you type
- **Save and Save As** - Save in place, or save a copy to a new location
- **New files** - Start a note or a file from scratch

### App

- **Open from anywhere** - Open files from any file manager through the standard open and share actions
- **Reader themes** - Light, dark, AMOLED and sepia, with your choice of reading font, code font, size, line height and alignment
- **Material You** - Material 3 with dynamic color, plus Light, Dark and System themes
- **Fully private** - Files are read on your device and never leave it

## Requirements

- Android 7.0 (Nougat) or higher
- Android System WebView 80 or higher, to show rendered documents. See [Known issues](docs/KNOWN_ISSUES.md)

<details>
<summary><h2>Permissions</h2></summary>

MarkReader requests no permissions. Files are opened through Android's standard content URI system, so no storage permission is needed.

MarkReader has no internet permission.

</details>

## Building

Requires JDK 17 or higher and the Android SDK (API 36).

```bash
git clone https://github.com/usamaiqb/mark-reader.git
cd mark-reader
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. See [CHANGELOG.md](CHANGELOG.md) for version history.

## Translations

<!-- translations:start -->
| Language | Progress |
| --- | --- |
| English | ████████████ 100% (source) |
| Беларуская | ██████████░░ 87% |
| Български | ██████████░░ 87% |
| Bosanski | ██████████░░ 87% |
| Čeština | ██████████░░ 87% |
| Deutsch | ██████████░░ 87% |
| Español | ██████████░░ 87% |
| Français | ██████████░░ 87% |
| Hrvatski | ██████████░░ 87% |
| Македонски | ██████████░░ 87% |
| Polski | ██████████░░ 87% |
| Português (Brasil) | ██████████░░ 87% |
| Русский | ██████████░░ 87% |
| Slovenčina | ██████████░░ 87% |
| Slovenščina | ██████████░░ 87% |
| Српски | ██████████░░ 87% |
| Українська | ██████████░░ 87% |
<!-- translations:end -->

Translations are welcome! Add or improve one in `app/src/main/res/values-<locale>/strings.xml` and open a pull request.

## Contributing

Contributions are welcome. Use [Issues](https://github.com/usamaiqb/mark-reader/issues) for bugs and questions. Before you open a pull request, read [CONTRIBUTING.md](.github/CONTRIBUTING.md) and [ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Credits

- [markdown-it](https://github.com/markdown-it/markdown-it) - Markdown rendering
- [highlight.js](https://github.com/highlightjs/highlight.js) - Syntax highlighting
- [KaTeX](https://github.com/KaTeX/KaTeX) - Math
- [Mermaid](https://github.com/mermaid-js/mermaid) - Diagrams
- [DOMPurify](https://github.com/cure53/DOMPurify) - HTML sanitising
- [yaml](https://github.com/eemeli/yaml) - Front matter
- [Visual Studio Code](https://github.com/microsoft/vscode) - Markdown preview styling
- [Merriweather](https://github.com/SorkinType/Merriweather), [Merriweather Sans](https://github.com/SorkinType/Merriweather-Sans) and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) - Bundled fonts

License notices are in [licenses/THIRD_PARTY_LICENSES.md](licenses/THIRD_PARTY_LICENSES.md).

## License

[GNU General Public License v3.0](LICENSE). See the [Privacy Policy](PRIVACY_POLICY.md) for how the app handles data.
