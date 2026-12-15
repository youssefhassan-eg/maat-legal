# Changelog

What changed for the person using the app. The same notes are on the [Releases page](https://github.com/youssefhassan-eg/maat-legal/releases), with the APKs and their SHA-256 files.

## v44

- An international law section: the two Camp David frameworks of 1978 and the Egypt–Israel peace treaty of 1979 with its first and third annexes and the agreed minutes. Each document carries its source and says plainly whether the text is official; the Arabic Camp David text is marked as a published translation, and the official English text from the United Nations file sits next to it in the same section. The treaty's second annex is a map with no text, and the app says so instead of leaving a gap.
- Parts of a document are named the way the document names them: الديباجة, البند أ, المادة الأولى من الملحق الأول. "المادة" is only put in front of a bare number.
- An English document is read with an English voice by the screen reader, in the article screen and in the search and favourites rows.
- The assistant answers in more detail: the rule first, then the conditions and the exceptions one by one, then a short practical note, normally five to ten short paragraphs. The text is plain, with no markdown, one idea per paragraph, so it reads well aloud, and the answer is no longer cut off partway.
- The assistant names the law and the article inside the sentence, with the full name of the law, and says so plainly when it is not sure of a number instead of guessing one.
- Every screen is held by a test that opens it: a screen that breaks or drops out of its path stops the build before it reaches anyone.
- In the admin dashboard, an answer from an earlier load no longer lands on a newer one, so the codes and the teacher emails stop showing the wrong list.
- A test that failed on its own now fails only for a real reason, so the build stops failing on nothing.
- The law texts are checked by the build itself: a missing article, a repeated number, or a leftover from a printed page stops the run, and the one known exception is written down with its reason instead of being skipped silently.

## v43

- The نسخ font now ships as the real Noto Naskh Arabic with its licence, instead of the broken file the app was falling back from, and the build refuses any file in the font folder that is not a real font.
- The install-anywhere package is smaller: it no longer carries the x86 libraries no phone uses.
- The recorder downloads its denoise model the first time a teacher opens the screen instead of carrying it inside the app, so the app itself is smaller; recording works exactly as before when the download fails, and the model's line never covers the recording state or the microphone permission line.
- A suspended account can read but cannot write: submissions, messages and settings are refused.
- A student's study place (governorate, university, faculty) changes only from the account, and only together with a line in its change log.
- The privacy policy now lists what actually leaves the phone and where it goes, including calls and voice search.
- The Firestore emulator log is out of the repository.

## v42

- The update asks before it downloads: when the app opens and a newer version is published, it asks yes or no, and "no" closes the question and leaves the app as it is. The question comes back on every open until the app is actually updated.
- A visible install button with a retry: when the download finishes the row says "Install version N" and stays a button; if the file is missing or unreadable it says so and offers to download it again, and a failed attempt can be tried again.
- The install permission is explained: a line saying what to turn on and a button that opens that settings page, instead of a message that leaves you stuck.
- A failure says what actually happened instead of a general "could not update".
- Teacher cards write again, whether or not the card carries an address.

## v41

- Text size runs from 90% to 150% of the phone's own size, and the size you pick survives a restart and follows you to another device.
- The main menu on a phone is split: the everyday rows stay visible, and a "rest of the list" row opens the ones below it, so nothing sits past the fold unnoticed.
- The question bank answers the way a question is asked: the framing words are dropped, a question counts when it matches half the words or more, and the closest ones come first. When nothing matches, the same text opens the article search instead.
- Screens lay themselves out by the width of the device, from a small phone to a tablet, instead of one fixed size, and the logo on the loading screen no longer takes half the phone screen.
- Calls: a decline that did not reach the server is retried, and a call ended by its last member is retried and remembered if the write does not land, so nobody is left ringing or stuck in a call with no one else in it. Audio status lines are no longer spoken after the call is over, a caller who hangs up while ringing is told when the end did not land, a voice engine that cannot start no longer crashes the app, returning to a call restores the mute you had, and when your only audio leg drops the presence heartbeat stops so the other side can leave instead of sitting in silence.

## v40

- Calls keep going when one side drops: the person still on the call hears who left and gets a control to bring them back.
- The three call tests that were parked now run in the build instead of being skipped.
- A failed or weak call line says what actually happened instead of a general message.
- Lesson text corrections.
- A universal APK now ships next to the two architecture-specific ones.

## v39

- Students see every approved teacher by name, with the teacher's faculty underneath, and tapping a teacher opens the conversation, with the call button inside it.

## v38

- Calls try the newest device token first, move to the next token when the push service refuses one, and drop a token that comes back unregistered.

## v37

- A call no longer drops after two minutes: the presence writes were being refused, so each side decided the other had left.

## v36

- Group calls for up to three people, each with its own audio path, an entry and exit tone, and a line saying who joined and who left.

## v35

- The account code is fourteen digits followed by the account type in the same text, as written on the screen and as read aloud.

## v34

- Ten review fixes: the rules require a message's sender to match the account's address and stop the address from changing; error reports carry fields, limits, and a server timestamp; the account-code status line is drawn after verification; section headings are marked as headings; lists have stable keys; the heading check no longer passes on the status bar; tests wait for the screen instead of sleeping.

## v33

- The student picker works with TalkBack: the row itself takes the tap, a double tap flips the mark, and each tap says "selected" or "not selected".

## v32

- One entry point for sign-in and account creation, one dialog, clearer sign-in errors with autofill, and a show-password button.

## v31

- One entry point for sign-in and account creation, and the dialog opens once instead of repeating.

## v30

- The app requires an account: after the first sign-in, the laws, search, and notes work without a connection.

Earlier versions are on the Releases page.
