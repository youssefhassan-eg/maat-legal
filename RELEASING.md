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
- [ ] لو فيه تغيير في شكل مستند: القواعد اللي هتتنشر بتقبل الشكل القديم والجديد، و`rules-test/transition.test.js` أخضر.
  If a document's shape changed: the rules being deployed accept the old shape and the new one, and
  `rules-test/transition.test.js` is green.

## ٢) قواعد Firestore · Firestore rules

الترتيب ده ثابت، وأي عكس له بيكسر نسخة شغالة عند الناس:

1. انشر القواعد اللي بتقبل **الشكل القديم والشكل الجديد** الأول. `rules-test/transition.test.js` هو
   الإثبات: بيكتب الشكلين تحت نفس القواعد والاتنين لازم يعدّوا.
2. بعدها نزّل النسخة اللي بتكتب الشكل الجديد.
3. قفل الشكل القديم **قرار مؤجل** مش موعد: القواعد تفضل تقبل الشكلين لحد ما يتقرر نقفلهم، والقفل
   بيحصل في إصدار كبير بعد ١.١. مفيش تاريخ ثابت، والسبب إن مفيش قياس لنسبة النسخ القديمة اللي لسه
   شغالة؛ أول ما يبقى فيه قياس، القرار يتاخد على الرقم مش على التاريخ. والقفل نفسه كوميت لوحده،
   وبعده نشر القواعد.

يعني القواعد بتتقدّم التطبيق دايمًا، ومابترجعش وراه: قاعدة بتشترط حقل جديد لازم تسيبه اختياري لحد ما
النسخة القديمة تختفي، وإلا النسخة اللي لسه ما اتحدّثتش بتفشل كتابتها من غير ما حد يحس.

The order is fixed, and reversing it breaks a version people are still running:

1. Deploy rules that accept **both the old shape and the new shape** first. `rules-test/transition.test.js`
   is the proof: it writes both shapes under the same rules and both must pass.
2. Then ship the version that writes the new shape.
3. Closing the old shape is a **deferred decision**, not a date: the rules keep accepting both shapes
   until it is decided to close them, and closing happens in a major release after 1.1. There is no
   fixed date, because there is no measurement of how many old versions are still running; once there
   is one, the decision is taken on the number, not on a calendar. The close itself is its own commit,
   followed by the rules deploy.

So the rules always move ahead of the app and never behind it: a rule that needs a new field must
leave it optional until the old version is gone, otherwise the version that has not been updated yet
fails its write without anyone noticing.

## ٣) رقم الإصدار · The version number

- [ ] `versionCode` و`versionName` في `app/build.gradle.kts`.
  `versionCode` and `versionName` in `app/build.gradle.kts`.
- [ ] رقم الإصدار في `README.md` في نفس الكوميت، وبعده `python3 tools/check-readme-version.py`.
  The same number in `README.md`, in the same commit, then `python3 tools/check-readme-version.py`.

`versionCode` هو اللي بيقارن نفسه بالوسم، فلو الاتنين مختلفين التطبيق بيسكت عن التحديث.
`versionCode` is what the app compares against the tag, so a mismatch keeps the update silent.

## ٤) الوسم · The tag

- [ ] الوسم على كوميت في `main`، واسمه `vNN` و`NN` هو `versionCode` بالظبط.
  The tag sits on a commit in `main`, named `vNN` where `NN` is exactly `versionCode`.
- [ ] `git push origin vNN` — الدفع هو اللي بيبني ويوقّع وينشر، مفيش نسخ ملفات بإيد.
  `git push origin vNN` — the push builds, signs and publishes; nothing is copied by hand.

## ٥) بعد ما التشغيل يخلص · After the run finishes

- [ ] تشغيل الوسم أخضر بالكامل، وفيه خطوة «The tag matches versionCode» عدّت.
  The tag run is fully green, including the "The tag matches versionCode" step.
- [ ] الإصدار فيه ملف لكل معمارية + سطر `SHA-256` بتاعه.
  The release has one file per ABI plus its `SHA-256` line.
- [ ] `releases/latest` بيفتح على النسخة الجديدة، ومعلَّم Latest.
  `releases/latest` opens on the new version and is marked Latest.
- [ ] إشعار التحديث اتبعت، أو الخطوة قالت إن السرّ مش موجود.
  The update notification went out, or its step said the secret is missing.

## ٦) اللي مابيدخلش المستودع · What never enters the repository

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
