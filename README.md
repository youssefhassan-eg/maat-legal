# Maat

[![Android CI](https://github.com/youssefhassan-eg/maat-legal/actions/workflows/android.yml/badge.svg)](https://github.com/youssefhassan-eg/maat-legal/actions/workflows/android.yml)
[![Firestore rules](https://github.com/youssefhassan-eg/maat-legal/actions/workflows/firestore-rules.yml/badge.svg)](https://github.com/youssefhassan-eg/maat-legal/actions/workflows/firestore-rules.yml)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)

An Egyptian legal reference for Android, in Arabic, built so that a screen reader can carry the whole app.

The app opens on the home screen with no account at all. One account, made once, opens the parts that keep a record: lessons, exams, assignments, messages, calls and the teacher tools. Everything the reference does, the law, the search, the saved articles, the notes, the memos, the definitions and the precedents, works with no connection.

I am Yousef Hassan, a law student at Cairo University. I wrote Maat because the law I needed to study every day was scattered across PDFs, chat groups, scanned books and half-finished websites, and none of it was readable with a screen reader. A blind law student is expected to read the same article, with the same number, as everyone else. This app is my answer to that.

## The problem I built it for

Egyptian statutes are public, but they are not usable. The text of an article sits in a file nobody can search, the article number is remembered wrongly, and the same law appears in three versions with no way to tell which one is current. When a student needs article 447 of the Civil Code before a lecture, or a lawyer needs to check the wording while drafting, the answer should take seconds, not a walk through a search engine.

The second problem is worse. The tools that do exist assume the reader can see a table, a colour-coded highlight or a scanned page. For a reader who depends on TalkBack, that is not an inconvenience; it is a closed door. I built Maat from the first screen so that door stays open.

## What it does

- **The law itself.** 32 laws and 5,630 articles across 12 sections, from the Constitution and the Civil Code to criminal procedure, investment, tax and labour law, each article with its number and its law. Beside them an international section: 8 treaties and 107 articles, among them Camp David and the Egypt-Israel peace treaty, each with its source and a note on whether the text is official.
- **Search on the device.** The whole reference is indexed on the phone, so a search for a phrase or an article number answers in the same way whether the phone is online or not.
- **Saved articles and notes.** An article can be kept with a note, and the note stays with it.
- **Memos.** An article's text and source can go straight into a memo draft, so a memo starts from the text rather than from a retyped copy.
- **Definitions and precedents.** Legal terms with their meaning, and judicial precedents, searchable like the rest of the reference.
- **Audio.** Recording and playback for study, with the recorder cleaned up and kept on the device.
- **One account, and the reason for it.** An account is made once: an email address and a password, a name, gender, date of birth, and whether the reader is blind or sighted. It needs a connection once, while it is made. The app itself opens on the home screen without it, and the account opens the course, the messages, the calls and the teacher tools. The reason it exists is usage statistics, how many people use Maat and how many of them are students and how many are lawyers, and the same account keeps progress and grades and lets a lesson resume on another device.
- **A course section.** Lessons, exams, a question bank, assignments and a student file, plus messages, calls and a teacher's tools. This is the part that goes back to the network.
- **A guide inside the app.** A five-screen tour on the first launch, skippable at any moment, that gets a new reader to open a law, search it, save it and listen to a lecture. Under Settings there is the full guide, ordered by task: every screen, every button, the path to it, what is announced, and what to do when something goes wrong. Both can be replayed, and a check fails the build when a screen or a button has no explanation.
- **A theme and a text size that follow the reader.** Light or dark, and text from 90% to 150% of the phone's own size without clipping.
- **Updates inside the app.** Maat reads its own releases, compares the tag with its own build number and installs the update from the one file the release carries, which works on every device.

## What it looks like

Rendered from the app's own layouts by the test suite, at a 360 dp phone width, not mocked up.

| Home, dark | Home, light | An article |
| --- | --- | --- |
| <img src="docs/screenshots/home-dark.png" width="240" alt="Home screen in the dark theme: the greeting, suggested searches, a search field with a microphone at the bottom, and the menu at the top."> | <img src="docs/screenshots/home-light.png" width="240" alt="The same home screen in the light theme."> | <img src="docs/screenshots/article.png" width="240" alt="Article 1 of the Labour Code: the law name and article number as the title, a note that a second version of the text differs, the article text, and a button to add the article to favourites."> |

## Who it is for

Law students who need an article before a lecture or an exam; practising lawyers who need to check a text and its number while working; and, first among them, readers who use a screen reader and have been told for years that a legal reference is not for them.

## How it works without internet

The content ships inside the app as JSON files under `assets`, and the app indexes it locally in SQLite the first time it runs.

After the account is made, nothing about reading a law, searching it, saving an article, keeping a note, drafting a memo, opening a definition or reading a precedent goes to a server, and all of it works with the phone offline.

The account is the one step that needs the network: it is created or signed into once, with a connection. What is stored on it, and why, is written out in [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

The course section is what returns to the network. Lessons, exams, submissions, messages and calls sync when there is a connection, and the lessons, the exams and the question bank stay readable offline between syncs.

## Screen-reader accessibility

- Every control has a spoken description and every image a text description. Nothing is conveyed by colour alone.
- Focus order follows reading order, and each screen has exactly one way back: the top bar's arrow, never two.
- Touch targets are never smaller than 48dp (48dp on the Compose screens, 56dp on the XML ones), and text expands up to 150% of the phone's own size without clipping.
- The result of a save, a copy or a failure is announced when it happens, instead of being left to guesswork.
- No screen depends on an image to be understood.

Accessibility here is not a claim in a document. The build runs 1094 tests across 153 test files on every push, and most of them drive a real screen: a screen that loses its spoken description, or a button that becomes unreachable, fails the build before it reaches anyone.

## Screen sizes

The layout follows the window width class, not one phone's numbers: compact below 600dp, medium
from 600dp, expanded from 840dp. Nothing is sized in pixels. The launch logo, the menu width and
the widest the home page may get are dimension resources with a value per class, so a phone, a
tablet in portrait and a tablet in landscape each get their own share of the screen. On a tablet
the menu opens with every row showing, because the space is there, and the home page is centred
inside a readable column instead of stretching edge to edge.

## Install

Maat is not on Google Play. Builds are downloaded from the [Releases](https://github.com/youssefhassan-eg/maat-legal/releases) page and installed by hand.

- One file for every phone: download `app-universal-release.apk` (37.1 MB). It carries the code for every architecture, so it installs on a 64-bit phone and a 32-bit phone alike, and there is no per-architecture file to choose between.
- Install over the version you already have; your data stays as it is. If Android refuses the install, allow installs from the source you downloaded from.

Each file has a `.sha256` next to it. Comparing the two is how you know the download arrived whole.

## Releases

Every version is built and published from the [Releases](https://github.com/youssefhassan-eg/maat-legal/releases) page: one tag per release, `vNN`, sitting on the commit that built it, with the tag number equal to the app's own `versionCode`. Each release carries the APK, its checksum, and notes that say what changed in that version and nothing that is not in it.

The published version is v50, and the v50 tag sits on the commit that built it.

A build that fails a test, a lint check or an accessibility check is never published.

The publishing steps are in [PUBLISH.md](PUBLISH.md).

## Building from source

Requirements: JDK 17, Android SDK 36, and Gradle 8.11.1 or the included `./gradlew`.

```bash
./gradlew assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`.

Tests run on GitHub Actions on every push to `main`: 1094 tests in 153 test files, most of them driving a real screen under Robolectric.

`app/google-services.json` is not in the repository because it is Firebase client configuration. To build the course section locally, add your own file for the package `com.maat.legal`. The GitHub Actions build reads it from the `GOOGLE_SERVICES_JSON_BASE64` secret; without it the build fails at `assembleDebug`, because the `com.google.gms.google-services` plugin needs the file, so do not disable that secret in the repository.

The code is a single Android application module, `:app`, in Kotlin: 316 **Kotlin files** and 49,136 lines under `app/src/main`.

## Sources and licenses

The content is taken from the published texts of the laws themselves; [CONTENT_SOURCES.md](CONTENT_SOURCES.md) lists the source of each law, so any article can be traced back to the text it came from.

- **Court of Cassation rulings** come from the Memory and Knowledge for Studies centre, <https://mksegypt.org>, with thanks for their welcome and their help with the texts.
- **The eleven constitutional rulings in the app** come from the official Supreme Constitutional Court site, <https://www.sccourt.gov.eg>, and each ruling carries its own link to its page.

The three Arabic font families in `app/src/main/res/font/` are under the SIL Open Font License 1.1, and each licence text is in [`licenses/`](licenses):

- **Tajawal** is the default family (Boutros International), <https://github.com/google/fonts/tree/main/ofl/tajawal>.
- **Amiri** is the "Amiri" option in settings (the Amiri Project Authors), <https://github.com/google/fonts/tree/main/ofl/amiri>.
- **Noto Naskh Arabic** is the "Naskh" option in settings (the Noto Project Authors), <https://github.com/notofonts/NotoNaskhArabic>.

The code is under Apache-2.0: see [LICENSE](LICENSE) and [NOTICE](NOTICE). The name "Maat" and the feather logo belong to the project owner and are not covered by the licence.

## Corrections and a star

In a legal app, a wrong text or a wrong article number is worse than any other defect. If an article is missing, a number is in the wrong place, or a text does not match the original, write to **yousefjooa70@gmail.com** with the law and the article number; it will be corrected and noted in the next release.

If Maat is useful to you, put a star on the [repository](https://github.com/youssefhassan-eg/maat-legal). A star is how the next student who needs this, and cannot see a scanned page, finds it.

## Credits

The idea for Maat, the design and the visual identity are Samira's. The features, the development and the engineering are mine.
