# قائمة النشر · Release checklist

من `main` أخضر لحد وسم منشور. التفاصيل الكاملة (أسماء السرّ، شكل العنوان، الملاحظات) في
`PUBLISH.md`؛ الملف ده الترتيب بس.
From a green `main` to a published tag. The full detail (secret names, title format, notes) is in
`PUBLISH.md`; this file is the order of operations only.

## ١) قبل ما تلمس رقم الإصدار · Before touching the version number

- [ ] آخر تشغيل على `main` أخضر: lint، والاختبارات، وتغطية اتكتبت.
  The last run on `main` is green: lint, tests, and coverage was written.
- [ ] مفيش تغيير في المحتوى القانوني من غير سطر في `CONTENT_SOURCES.md`.
  No legal content change without a line in `CONTENT_SOURCES.md`.

## ٢) رقم الإصدار · The version number

- [ ] `versionCode` و`versionName` في `app/build.gradle.kts`.
  `versionCode` and `versionName` in `app/build.gradle.kts`.
- [ ] رقم الإصدار في `README.md` في نفس الكوميت، وبعده `python3 tools/check-readme-version.py`.
  The same number in `README.md`, in the same commit, then `python3 tools/check-readme-version.py`.

`versionCode` هو اللي بيقارن نفسه بالوسم، فلو الاتنين مختلفين التطبيق بيسكت عن التحديث.
`versionCode` is what the app compares against the tag, so a mismatch keeps the update silent.

## ٣) الوسم · The tag

- [ ] الوسم على كوميت في `main`، واسمه `vNN` و`NN` هو `versionCode` بالظبط.
  The tag sits on a commit in `main`, named `vNN` where `NN` is exactly `versionCode`.
- [ ] `git push origin vNN` — الدفع هو اللي بيبني ويوقّع وينشر، مفيش نسخ ملفات بإيد.
  `git push origin vNN` — the push builds, signs and publishes; nothing is copied by hand.

## ٤) بعد ما التشغيل يخلص · After the run finishes

- [ ] تشغيل الوسم أخضر بالكامل، وفيه خطوة «The tag matches versionCode» عدّت.
  The tag run is fully green, including the "The tag matches versionCode" step.
- [ ] الإصدار فيه ملف لكل معمارية + سطر `SHA-256` بتاعه.
  The release has one file per ABI plus its `SHA-256` line.
- [ ] `releases/latest` بيفتح على النسخة الجديدة، ومعلَّم Latest.
  `releases/latest` opens on the new version and is marked Latest.
- [ ] إشعار التحديث اتبعت، أو الخطوة قالت إن السرّ مش موجود.
  The update notification went out, or its step said the secret is missing.

## ٥) اللي مابيدخلش المستودع · What never enters the repository

- `app/google-services.json`، وأي `.jks`، و`local.properties`، وأي توكن أو كلمة مرور.
  `app/google-services.json`, any `.jks`, `local.properties`, and any token or password.

## حاجات بتفشل النشر عن قصد · What fails a release on purpose

- توكن App Check بتاع الديبج موجود جوه نسخة الإصدار.
  A debug App Check token inside a release build.
- النسخة المرفوعة مش نسخة release (debuggable، أو `BUILD_TYPE=debug`).
  The uploaded file is not a release build (debuggable, or `BUILD_TYPE=debug`).
- رقم الوسم مش زي `versionCode`.
  The tag does not match `versionCode`.
- رقم الإصدار في `README.md` مش زي اللي في `build.gradle.kts`.
  The README version differs from `build.gradle.kts`.
