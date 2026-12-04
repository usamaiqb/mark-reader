# MarkReader Android

Offline Android reader for Markdown and source code, with an editor. Kotlin, Jetpack Compose and
Material 3. GPL-3.0, on F-Droid as `com.markreader`.

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md): read it before you change the reader, the
  WebView host or export.
- [`.github/CONTRIBUTING.md`](.github/CONTRIBUTING.md): setup, checks, device testing, release,
  and the rules for docs and comments.
- [`docs/KNOWN_ISSUES.md`](docs/KNOWN_ISSUES.md): platform problems.

## Rules

- **Never add the `INTERNET` permission.** The security model depends on it. See "Security" in
  ARCHITECTURE.md.
- **Do not edit the generated files in `app/src/main/assets/renderer/`.** The desktop repo
  (`../../rust/markreader-desktop`) owns them. Document presentation changes go there. See
  `MANIFEST.md` in that folder.
- **Do not rename files in `ui/expressive/`, or change them to satisfy detekt.** The two
  exemptions in `detekt.yml` for that folder are deliberate, and state why.
- **detekt gates on zero findings.** Never run `detektBaseline`, and never add a baseline.
- **A deleted string takes its translations with it**, in every `values-*` folder.
- **Test gestures with imperfect input on a device.** See "Test on a device" in CONTRIBUTING.md.
- **Keep docs few and short.** Follow "Writing docs and comments" in CONTRIBUTING.md for every
  doc and code comment. Do not add new docs.
