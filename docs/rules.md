# Firestore rules

The rules in [`firestore.rules`](firestore.rules) are the only thing standing between one account and another. They are not a formality: a rule that is too wide lets one student read another's messages, a rule that is too narrow stops a teacher from publishing a lecture.

## How they are tested

`rules-test/` runs the rules against the Firebase emulator with the real client calls the app makes. Each test file covers one area:

| File | Area |
| --- | --- |
| `accounts.test.js` | account documents, the account code, and what a suspended account may do |
| `teachers-directory.test.js` | the teacher card a student reads |
| `messages.test.js` | conversations and messages between a student and a teacher |
| `calls.test.js` | call members, presence, and who may end a call |
| `connections.test.js` | the connections a person is allowed to see |
| `submissions.test.js` | submissions, their attachments, and the error reports |

Run them with:

```bash
cd rules-test
npm ci
npm test
```

CI runs the same suite in `.github/workflows/firestore-rules.yml`.

## The repo copy and the deployed copy

The rules that are live in Firebase are published deliberately, not on every merge. A change can be merged, tested, and still held back from production while the app versions in the field catch up: a rule that requires a newer field will reject writes from an older build, so it goes live only once no build in use would fail it.

That means the file in this repository can be ahead of what is deployed. When they differ, the difference is deliberate and is described in the pull request that changed the file. `rules-test/` tests the repository copy, which is the copy that will be deployed.

## Changing a rule

1. Change `firestore.rules` and `rules-test/` in the same pull request, with a test that fails before the change and passes after.
2. Keep the rule as narrow as the app allows. Prefer a field check over a collection-wide allow.
3. Note in the pull request whether the change is safe for builds already installed. If it is not, say which version it has to wait for.
