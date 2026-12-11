## What changed

<!-- One or two sentences. -->

## Why

<!-- The problem this fixes, or the request behind it. -->

## Tests

<!-- Name the tests added or changed. If a test was changed, say why the old one was wrong. -->

## Gates

- [ ] CI is green on this branch (`android.yml`: tests, detekt, release build)
- [ ] `firestore-rules.yml` is green if `docs/firestore.rules` or `rules-test/` changed
- [ ] No test was skipped, removed, or weakened to make the build pass
- [ ] User-facing text is in `strings.xml`, with TalkBack labels where a control has no visible text
- [ ] README test counts and APK names still match what the build produces
- [ ] Content and legal texts are untouched, or the change was requested
