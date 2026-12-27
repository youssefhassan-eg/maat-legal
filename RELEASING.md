# قائمة النشر · Release checklist

من `main` أخضر لحد وسم منشور. التفاصيل الكاملة (أسماء السرّ، شكل العنوان، الملاحظات) في
`PUBLISH.md`؛ الملف ده الترتيب بس.
From a green `main` to a published tag. The full detail (secret names, title format, notes) is in
`PUBLISH.md`; this file is the order of operations only.

## ١) قبل ما تلمس رقم الإصدار · Before touching the version number

- [ ] آخر تشغيل على `main` أخضر: lint، والاختبارات، والتغطية عدّت الحد الأدنى اللي في
      `tools/coverage-floor.json`.
  The last run on `main` is green: lint, tests, and coverage cleared the floor in
  `tools/coverage-floor.json`.
- [ ] مفيش تغيير في المحتوى القانوني من غير سطر في `CONTENT_SOURCES.md`.
  No legal content change without a line in `CONTENT_SOURCES.md`.
- [ ] تغييرات `.md` لوحدها مابتشغّلش الـCI: `.github/workflows/android.yml` بيتجاهل `**/*.md`،
      فالتوثيق والـREADME بيت راجعوا بالإيد، مش بالرن. متفترضش إن حد فحصهم.
  Markdown-only changes trigger no CI: `.github/workflows/android.yml` ignores `**/*.md`, so docs and
  the README are reviewed by hand, not by a run. Do not assume anything checked them.
- [ ] لو فيه تغيير في شكل مستند: القواعد اللي هتتنشر بتقبل الشكل القديم والجديد، و`rules-test/transition.test.js` أخضر.
  If a document's shape changed: the rules being deployed accept the old shape and the new one, and
  `rules-test/transition.test.js` is green.
- [ ] لو فيه شاشة أو زر جديد: له شرح في `guide/GuideCatalog.kt`، و`GuideGateTest` أخضر، وتجربة قارئ
      شاشة على تليفون حقيقي على نفس البناء مسجلة في `docs/guide-device-check.md`.
  If a screen or a button is new: it has an explanation in `guide/GuideCatalog.kt`, `GuideGateTest` is
  green, and a screen-reader run on a real phone against the same build is written in
  `docs/guide-device-check.md`.
- [ ] لو التغيير بيلمس حفظ أو مزامنة: دورة كاملة على جهازين بنفس الحساب — احفظ على الأول، افتح
      التاني، اتأكد إن اللي اتكتب ظهر، وبعدها احفظ على التاني وارجع للأول. ومن غير نت، الشاشة بتقول
      إن الحفظ محلي لسه، ومفيش رسالة نجاح كاذبة.
  If the change touches saving or sync: one full round on two devices with the same account - save on
  the first, open the second, confirm what was written is there, then save on the second and go back
  to the first. With no connection, the screen says the save is local so far, and there is no false
  success message.
- [ ] أي حقل جديد بيتزامن دخل نفس المسار، ومفيش حقل بيتزامن ناقص من غير سبب مكتوب في الوصف.
  Every new field that syncs went into the same path, and no syncing field is missing without a
  written reason.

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

تفاصيل الحقول و`keys().hasOnly`، وإن النشر بالإيد بـ`workflow_dispatch` مش بالدمج، في القسم ٧.
The field rules and `keys().hasOnly`, and the fact that deploying is done by hand with
`workflow_dispatch` rather than by a merge, are in section 7.

## ٣) رقم الإصدار · The version number

- [ ] `versionCode` و`versionName` في `app/build.gradle.kts`.
  `versionCode` and `versionName` in `app/build.gradle.kts`.
- [ ] رقم الإصدار في `README.md` في نفس الكوميت، وبعده `python3 tools/check-readme-version.py`.
  The same number in `README.md`, in the same commit, then `python3 tools/check-readme-version.py`.

`versionCode` هو اللي بيقارن نفسه بالوسم، فلو الاتنين مختلفين التطبيق بيسكت عن التحديث.
`versionCode` is what the app compares against the tag, so a mismatch keeps the update silent.

### أرقام النسخ الخاصة · Private version numbers

أي بناء بيتثبت على جهاز حد برقم `versionCode` بيتسجل هنا، لأن التطبيق بيقارن رقم التاج برقمه هو:
إصدار عام برقم أقل من أو يساوي رقم اتثبت، زرار التحديث مايظهرش عليه.
Every build installed on anyone's device is logged here with its `versionCode`, because the app
compares the tag number with its own: a public release at or below an installed number shows no
update.

| `versionCode` | إيه هو · What it is | التاريخ · Date |
|---|---|---|
| 45 | بناء تجريبي للدكتور على `test/v45-testbuild` · test build for the doctor | ١٦ ديسمبر ٢٠٢٦ · 16 Dec 2026 |
| 46 | لم يُثبَّت: بناء فشل قبل الرفع · never installed: the build failed before upload | ١٧ ديسمبر ٢٠٢٦ · 17 Dec 2026 |
| 47 | بناء تجريبي على الفرع المرشح `build/v47-testbuild` · test build from the candidate branch | ١٧ ديسمبر ٢٠٢٦ · 17 Dec 2026 |
| 48 | الإصدار العام ١.١.١ · the public 1.1.1 release | ١٧ ديسمبر ٢٠٢٦ · 17 Dec 2026 |
| 49 | الإصدار العام ١.١.٢ · the public 1.1.2 release | ١٧ ديسمبر ٢٠٢٦ · 17 Dec 2026 |
| 50 | الإصدار العام ١.١.٣ · the public 1.1.3 release | ١٨ ديسمبر ٢٠٢٦ · 18 Dec 2026 |
| 51 | الإصدار العام ١.١.٤ · the public 1.1.4 release | ٢٣ ديسمبر ٢٠٢٦ · 23 Dec 2026 |
| 52 | الإصدار العام ١.١.٥ · the public 1.1.5 release | ٢٧ ديسمبر ٢٠٢٦ · 27 Dec 2026 |

**القاعدة · The rule:** أي إصدار عام لازم `versionCode` أعلى من أعلى رقم في الجدول ده، يعني **٤٨ على
الأقل** بعد ٤٧. الرقم بيتحدد وقت النشر، والجدول بيتحدّث في نفس الكوميت اللي بيرفع الرقم.
Any public release must carry a `versionCode` above the highest number in this table — **48 or more**
after 47. The number is chosen at release time, and the table is updated in the same commit that
raises it.

## ٤) الوسم · The tag

- [ ] الوسم على كوميت في `main`، واسمه `vNN` و`NN` هو `versionCode` بالظبط.
  The tag sits on a commit in `main`, named `vNN` where `NN` is exactly `versionCode`.
- [ ] `git push origin vNN` — الدفع هو اللي بيبني ويوقّع وينشر، مفيش نسخ ملفات بإيد.
  `git push origin vNN` — the push builds, signs and publishes; nothing is copied by hand.

## ٥) بعد ما التشغيل يخلص · After the run finishes

- [ ] تشغيل الوسم أخضر بالكامل، وفيه خطوة «The tag matches versionCode» عدّت.
  The tag run is fully green, including the "The tag matches versionCode" step.
- [ ] الإصدار فيه ملف واحد (APK موحّد) بلابل عربي واضح + سطر `SHA-256` بتاعه، وأصل البصمة بلابل عربي.
  The release has one file (a universal APK) with a clear Arabic label plus its `SHA-256` line, and the checksum asset carries an Arabic label too.
- [ ] `releases/latest` بيفتح على النسخة الجديدة، ومعلَّم Latest.
  `releases/latest` opens on the new version and is marked Latest.
- [ ] إشعار التحديث اتبعت، أو الخطوة قالت إن السرّ مش موجود.
  The update notification went out, or its step said the secret is missing.
- [ ] ملاحظات الإصدار بتقول أي تغيير في المزامنة أو الأوفلاين، لأن اللي على نسخة قديمة لازم يعرف
      إن بياناته هتتنقل إزاي.
  The release notes say what changed in sync or offline behaviour, because someone on an older
  version needs to know how their data will move.

## ٦) اللي مابيدخلش المستودع · What never enters the repository

- `app/google-services.json`، وأي `.jks`، و`local.properties`، وأي توكن أو كلمة مرور.
  `app/google-services.json`, any `.jks`, `local.properties`, and any token or password.

## ٧) تفاصيل توافق القواعد والحقول · The rules and field detail

تغيير `docs/firestore.rules` على main بيشغّل **اختبارات** القواعد بس: الخطوة `rules-tests` في
`.github/workflows/firestore-rules.yml` بتحمّل القواعد على المحاكي، وتشغّل الاختبارات، وتتأكد إن قاعدة
مكسورة بتفشّلهم. **النشر مش تلقائي:** الـjob اللي بينشر اسمه `rules`، وعنده
`if: github.event_name == 'workflow_dispatch'`، وبينشر لما حد يشغّل الـworkflow بالإيد ويختار `deploy`.
يعني دمج القواعد على main مابيوصّلهاش للمشروع، والنسخ اللي على تليفونات الطلبة مابتتغيّرش لوحدها.
A change to `docs/firestore.rules` on main runs the rules **tests** only: the `rules-tests` step in
`.github/workflows/firestore-rules.yml` loads the rules on the emulator, runs the tests, and proves a
broken rule fails them. **Deploying is not automatic:** the publishing job is `rules`, it carries
`if: github.event_name == 'workflow_dispatch'`, and it deploys only when someone runs the workflow by
hand and picks `deploy`. So merging rules does not put them on the project, and the builds already on
students' phones never update themselves.

**ترتيب النشر · The order**

1. القواعد الأول: الدمج على main بيشغّل الاختبارات، وبعدها حد يشغّل الـworkflow بالإيد بـ`deploy`
   ويتأكد إن التشغيل أخضر، وبعد كده تتأكد إن القواعد فعلًا على المشروع.
2. بعدها الإصدار اللي بيكتب الحقل الجديد.
3. تراجع: القواعد ممكن تترجع في دقايق بنفس الـworkflow، النسخة المنزّلة لأ. فأي غلط في القواعد بيمنع
   كل النسخ المنزّلة من الكتابة، وده أخطر من إن حقل جديد يتأجل إصدار.
   Rules first: the merge to main runs the tests, then someone runs the workflow by hand with
   `deploy`, the run has to be green, and only then are the rules actually on the project. Then the
   release that writes the new field. A rules change can be reverted in minutes through the same
   workflow; a shipped build cannot. A rules mistake blocks every installed build from writing, which
   is worse than delaying a field by one release.

**إزاي نضيف حقل جديد من غير ما نكسر نسخة قديمة · Adding a field without breaking an old build**

1. الحقل الجديد يتضاف لقايمة `keys().hasOnly(...)` بتاعت `create` و`diff().affectedKeys().hasOnly(...)`
   بتاعت `update` في نفس الكوميت، والقواعد تندمج وتتطبق الأول.
   Add the field to the `keys().hasOnly(...)` list on `create` and to `diff().affectedKeys().hasOnly(...)`
   on `update` in the same commit, and merge the rules first.
2. الحقل يبقى **اختياري**: ممنوع `hasAll` أو `data.field` من غير `get(field, default)` على حقل
   النسخ القديمة مابتكتبهوش، وإلا كل نسخة قديمة بتترفض.
   Keep it **optional**: no `hasAll` and no bare `data.field` on a field old builds never write,
   otherwise every old build is refused.
3. بعد ما القواعد تبقى لايف، ينزل الإصدار اللي بيكتب الحقل.
   Ship the build that writes it only after the rules are live.
4. الحقل بيفضل في القايمة لحد ما يعدّي إصدار كامل من غير ما أي نسخة مدعومة تكتبه. مسحه بدري معناه
   رفض كتابة من نسخة لسه على تليفون حد.
   Keep the field in the list for one full release after the last supported build that writes it.
   Removing it early rejects a write from a build somebody still has.
5. الحقل اللي بيتشال من التطبيق بيتشال من القواعد في إصدار لاحق، مش في نفس الإصدار.
   A field the app stops writing is removed from the rules one release later, not in the same one.

**قاعدة `keys().hasOnly` · The `hasOnly` rule**

- على `create`: `request.resource.data.keys().hasOnly([...])` = القايمة الكاملة للحقول المسموحة،
  والحقل اللي مش فيها بيترفض المستند كله.
  On `create`: the full list of allowed fields; a document carrying anything else is refused whole.
- على `update`: `request.resource.data.diff(resource.data).affectedKeys().hasOnly([...])` — الحقول
  اللي المستند مش لميسها مش بتتحسب. استخدام `keys()` على `update` بيرفض مستند قديم فيه حقل مش في
  القايمة حتى لو التحديث مالوش علاقة بيه.
  On `update`: only the fields the write touches are counted. Using `keys()` on `update` refuses an
  old document that carries a field outside the list, even when the update has nothing to do with it.
- القايمة بتاعة `create` وبتاعة `update` بيتحركوا مع بعض في نفس الكوميت. حقل في واحدة وناسي في
  التانية معناه إما مستند جديد بيترفض، أو تحديث بيترفض.
  The `create` list and the `update` list move together in the same commit. A field in one and missing
  from the other means either a new document or an update gets refused.
- الحقل اللي بيتكتب مرة واحدة (زي `createdAt`) بيبقى في `create` بس، ومش في `update`.
  A write-once field (`createdAt`) is in `create` only, never in `update`.

**سجل الحقول · Field log** — كل حقل جديد بيتسجل هنا وقت إضافته: اسمه، وأول `versionCode` بيكتبه،
والإصدار اللي بيتشال فيه.
Every new field is logged here when it is added: its name, the first `versionCode` that writes it, and
the release it is removed in.

| الحقل · Field | المجموعة · Collection | أول `versionCode` · First build | يتشال في · Removed in |
|---|---|---|---|
| — | — | — | — |

## ٨) البصمة المسبقة · The Baseline Profile

- الملف `app/src/main/baseline-prof.txt` هو البصمة، وبيتحمّل مع التطبيق عشان أول تشغيل وأول فتح
  للشاشات يبقوا أسرع.
  `app/src/main/baseline-prof.txt` is the profile, shipped inside the app so the first run and the
  first opening of a screen are faster.
- الـCI بيفحص وجودها جوه الحزمة وجوه الـAPK في خطوتين: «The Baseline Profile is inside the release
  bundle» و«The Baseline Profile is inside the release APK»، والفحص نفسه بـ
  `python3 tools/check-baseline-profile.py --strict`. الخطوة بتفشل لو البصمة مش متحزّمة، فمفيش إصدار
  بيطلع من غيرها.
  CI checks that it is packed into the bundle and into the APK in two steps: "The Baseline Profile is
  inside the release bundle" and "The Baseline Profile is inside the release APK", both running
  `python3 tools/check-baseline-profile.py --strict`. The step fails when the profile is not packed,
  so no release goes out without it.
- لو الخطوة وقعت، السبب دايمًا واحد من تلاتة: الملف اتشال، أو اسمه اتغيّر، أو اتشال من اللي بيتحزّم.
  رجّع الملف زي ما كان، ومتنشرش نسخة من غيره.
  When the step fails the cause is always one of three: the file was deleted, it was renamed, or it
  stopped being packaged. Put the file back as it was, and do not ship a build without it.
- البصمة مش سرّ ومش فيها بيانات مستخدمين: هي أسماء دوال ومسارات من الكود.
  The profile is not a secret and holds no user data: it is class and method names from the code.

## حاجات بتفشل النشر عن قصد · What fails a release on purpose

- توكن App Check بتاع الديبج موجود جوه نسخة الإصدار.
  A debug App Check token inside a release build.
- النسخة المرفوعة مش نسخة release (debuggable، أو `BUILD_TYPE=debug`).
  The uploaded file is not a release build (debuggable, or `BUILD_TYPE=debug`).
- رقم الوسم مش زي `versionCode`.
  The tag does not match `versionCode`.
- رقم الإصدار في `README.md` مش زي اللي في `build.gradle.kts`.
  The README version differs from `build.gradle.kts`.
- البصمة المسبقة مش متحزّمة جوه الحزمة أو جوه الـAPK.
  The Baseline Profile is not packed into the bundle or into the APK.
