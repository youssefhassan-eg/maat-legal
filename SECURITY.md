# Security

Maat is an Android app with a Firebase backend. The app ships Firestore security rules (`docs/firestore.rules`) and a small worker (`worker/`). A mistake in any of them can expose one person's account, messages, or calls to someone else.

## Reporting a problem

Do not open a public issue. Send a private report to **yousefjooa70@gmail.com** with:

- what you found, and where (screen, rule path, endpoint)
- how to reproduce it
- what an attacker could do with it
- your name or handle if you want credit

You will get an answer within seven days. If the problem is confirmed, it is fixed before the details are published, and the fix is described in the release notes in functional terms.

## What is in scope

- the Android app in this repository
- `docs/firestore.rules` and the data model it protects
- `worker/` (push notification delivery)
- the GitHub Actions workflows in `.github/workflows/`

## What is not in scope

- the content of the legal texts, which is editorial
- problems that need a rooted device or a modified build
- denial of service by volume

## Please do not

- access, change, or delete another person's data while testing
- run automated scanning against production Firebase
- publish details of an unreported problem

## Supported versions

The current release on the [Releases page](https://github.com/youssefhassan-eg/maat-legal/releases) is supported. Older builds are not patched; the app updates itself in place.
