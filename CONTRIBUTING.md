# Contributing

Maat is an Android app for Egyptian law students who use a screen reader. That shapes every rule below: a screen that cannot be reached or heard is a broken screen, and it fails the build the same way a crash does.

## Before you start

- JDK 17
- Android SDK 36 (`compileSdk 36`, `minSdk 24`)
- The Gradle wrapper in the repo (`./gradlew`), Gradle 8.11.1
- A `google-services.json` for a Firebase project of your own, or a debug build that does not sign in. The app needs an account to reach the law texts, search, and notes; the build itself does not need the real project's config.

See [README.md](README.md#building-from-source) for the exact steps, and `app/libs/README.md` for the native speech-denoising files the build fetches.

## Build and test

```bash
./gradlew assembleDebug          # debug APK
./gradlew testDebugUnitTest      # the whole unit suite, most of it Robolectric
./gradlew detekt                 # static analysis, thresholds in detekt.yml
./gradlew lint                   # Android lint
cd rules-test && npm ci && npm test   # Firestore rules, needs the emulator (see below)
```

The rules tests run against the Firebase emulator and are the only place the security rules are exercised. CI runs them in `.github/workflows/firestore-rules.yml` whenever `docs/firestore.rules` or `rules-test/` changes.

## What CI checks on every pull request

- `tools/check-readme-version.py`: the README names the version the app actually is.
- `tools/check-laws.py`: every law file in `assets/laws` has the right structure and counts, no repeated article numbers, and no extraction artifact left behind by a printed page. The step runs the tool's own self-test first (a new error has to fail the run), then the real check. The written exceptions in `tools/check-laws-baseline.json` each name one file, one article and one reason, and are printed in the log; an error that is not listed there fails the run.
- Lint, then Detekt. Detekt thresholds are exact: a method at the cyclomatic limit or one line over the length limit fails.
- The unit suite. Test counts in the README are the counts CI reports, not an estimate.
- A debug APK, an unsigned release bundle, and the baseline-profile check.

A pull request is merged only when that run is green.

## Rules for a change

- **Never weaken a test to make a build pass.** Do not add `@Ignore`, do not loosen an assertion, do not widen a tolerance. If a test is wrong, say in the pull request why it is wrong and what the correct behaviour is.
- **User-facing text lives in `strings.xml`.** A control with no visible text needs a content description that says what it does, not what it is.
- **Detekt fixes are mechanical.** Extracting a method to get under a threshold is fine; changing behaviour to get under a threshold is not.
- **Content and legal texts are editorial.** Do not edit them in a code change.
- **Commits** follow [COMMIT-STYLE.md](COMMIT-STYLE.md).
- **Rules changes** change `docs/firestore.rules` and `rules-test/` in the same pull request, and are deployed deliberately (see [docs/rules.md](docs/rules.md)). Merging is not deploying.

## Accessibility checks before you open a pull request

- Every new screen reads top to bottom with TalkBack, in that order.
- Nothing is reachable only by a gesture without a spoken equivalent.
- The font scale range works: 90% to 150%, and the choice survives a restart.
- Layout holds on a 390 dp phone and on a tablet.

## Releases

Only the maintainer publishes. The process is in [RELEASING.md](RELEASING.md) and [PUBLISH.md](PUBLISH.md): a tag `vNN` equal to the `versionCode`, a signed release built by CI, three APKs (two ABIs and one universal) with SHA-256 files, and release notes in English describing what changed for the person using the app.
