# Contributing

Read [ARCHITECTURE.md](../docs/ARCHITECTURE.md) before you change the reader, the WebView host or
export.

## Setup

Install JDK 17 or later (CI uses 21) and the Android SDK with API 36.

```bash
./gradlew assembleDebug      # APK in app/build/outputs/apk/debug/
./gradlew installDebug       # installs com.markreader.debug, beside the released app
```

## Checks

Run what CI runs before you open a PR:

```bash
./gradlew test lint detekt assembleRelease
```

- **detekt gates on zero findings.** There is no baseline, and you must not add one. Never run
  `detektBaseline`. Fix the finding, or state the exemption and its reason in
  `config/detekt/detekt.yml`.
- **`assembleRelease` runs R8 without signing.** It catches shrinking problems on every PR.

Also do these when you change:

| Change | Do this |
| --- | --- |
| `app/src/main/assets/renderer/` | Follow "Re-vendoring" in its `MANIFEST.md`. Then open a document with math, Mermaid and code on a device |
| A string | Delete a string from every `values-*/strings.xml`, or lint fails. A new string can land before its translations |
| Touch or scroll behaviour | Test on a device with imperfect gestures. See [Test on a device](#test-on-a-device) |

## Test on a device

- **Open a document from adb.** A share intent needs no file permission:

  ```bash
  adb shell "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '## probe' -n com.markreader.debug/com.markreader.MainActivity"
  ```

  Keep the quotes on the device side. Otherwise the device shell reads `#` as a comment.
- **Use imperfect gestures.** Send `input motionevent DOWN`, several `MOVE` and `UP`, with some
  movement on the other axis. A perfect `input swipe` tests only your own assumptions.
- **Read the scroll position from the app.** Log `WebView.scrollY`. `uiautomator dump` exposes
  the whole document to accessibility, so it shows "at the top" after any scroll.
- **Test an old WebView** on an `x86_64` AOSP emulator image. A Play Store image updates the
  WebView. `adb push` does not give the app access to a file, so create the document with the
  app's Save As. Read the result with `adb logcat -s MarkReaderWebView`.

## Writing docs and comments

Keep docs few and short.

- Put a fact next to the code it describes, in that file's comment. Use a doc only for facts
  that span files.
- Write each fact once. Link to it from other places.
- Say what the code does and why. Do not write history, changing numbers or line numbers.
- When you change code, update or delete the text that describes it.
- Use short sentences, the active voice, and one term for one thing
  ([ASD-STE100](https://www.asd-ste100.org) writing rules).
- Write steps as commands. Use lists and tables, not long paragraphs.

| Content | Place |
| --- | --- |
| How the parts fit together | `docs/ARCHITECTURE.md` |
| A platform problem: symptom, cause, fix | `docs/KNOWN_ISSUES.md` |
| A procedure | `.github/CONTRIBUTING.md` |
| Rules for coding agents | `AGENTS.md` |

## Pull requests

PR titles use [Conventional Commits](https://www.conventionalcommits.org) (`feat:`, `fix:`,
`docs:`, `refactor:`, `perf:`, `test:`, `build:`, `ci:`, `chore:`, `revert:`, `style:`). The
title becomes the squashed commit on `main`, and its type sets the release-note label.

`main` requires two checks: `Test, lint & build` and `Conventional Commit title`. If you rename
either one, update the branch ruleset.

## Release

Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`. It builds the signed APK and bundle,
creates a GitHub Release with notes from the PR labels, and uploads the bundle to Google Play.

1. Create `release/vX.Y.Z` from an up-to-date `main`.
2. In `app/build.gradle.kts`, add 1 to `versionCode` and set `versionName` to `X.Y.Z`.
3. Add `## [X.Y.Z] - YYYY-MM-DD` to the top of `CHANGELOG.md`.
4. Write the F-Droid and Play notes in
   `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, in 500 characters or fewer.
5. Push the branch, and open a PR titled `chore(release): vX.Y.Z`. Release Checks
   (`release-checks.yml`) validates the versions, both changelogs and the store listing.
6. After the PR merges, tag `main` and push the tag:

   ```bash
   git checkout main && git pull origin main
   git tag -a vX.Y.Z -m "Release vX.Y.Z"
   git push origin vX.Y.Z
   ```

If the Play upload fails, run `play-upload.yml` by hand. It uses the release run's bundle, which
is kept for 7 days.

**One key signs every build.** Play App Signing holds the key that signs the GitHub and F-Droid
APK, so installs from any source update each other. Never accept Play's offer to upgrade the app
signing key.
