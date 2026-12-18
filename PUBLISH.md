# النشر · Publishing

خطوات نشر نسخة جديدة من ماعت، لمن يملك الكتابة على المستودع. لا شيء في هذا الملف يُنفَّذ تلقائيًا.

Steps for publishing a new Maat build, for whoever has write access to the repository. Nothing in this file runs on its own.

---

## ١) السرّ اللازم لبناء قسم الطالب · The secret the student section needs

في المستودع: Settings ← Secrets and variables ← Actions ← New repository secret

In the repository: Settings → Secrets and variables → Actions → New repository secret

- الاسم: `GOOGLE_SERVICES_JSON_BASE64`

  Name: `GOOGLE_SERVICES_JSON_BASE64`

- القيمة: ناتج الأمر `base64 -w0 app/google-services.json`

  Value: the output of `base64 -w0 app/google-services.json`

بدون هذا السرّ يفشل البناء في خطوة `assembleDebug`، لأن إضافة `com.google.gms.google-services` تحتاج الملف. لا تعطّله في المستودع.

Without this secret the build fails at `assembleDebug`, because the `com.google.gms.google-services` plugin needs the file. Do not remove it from the repository.

---

## ٢) بناء الـ APK · Build the APK

البناء يعمل تلقائيًا على GitHub Actions مع كل دفع إلى `main`، والملف يظهر كـ artifact باسم `maat-debug-apk`. للبناء محليًا:

The build runs automatically on GitHub Actions on every push to `main`, and the file appears as an artifact named `maat-debug-apk`. To build locally:

```bash
./gradlew assembleDebug
```

الناتج: `app/build/outputs/apk/debug/app-debug.apk`

Output: `app/build/outputs/apk/debug/app-debug.apk`

---

## ٢-ب) قبل الوسم · Before the tag

- الـREADME لازم يوصف البناء اللي هيتنشر بالظبط: اللي بيفتح من غير حساب، واللي محتاج حساب، واللي محتاج إنترنت، في سطور المقدمة وفي قسم «الحساب والبيانات» وفي قسم الخصوصية.
  The README must describe the build being published: what opens without an account, what needs one, and what needs the internet, in the intro lines, the account section and the privacy section.
- شغّل `python3 tools/check-readme-version.py` بإيدك قبل الوسم: تعديل الـREADME لوحده مالوش CI، لأن مسار البناء بيتجاهل `**/*.md`.
  Run `python3 tools/check-readme-version.py` by hand before the tag: a README-only change gets no CI run, because the build path ignores `**/*.md`.

---

## ٣) نشر الإصدار · Publish the release

اسم الوسم والعنوان مهمّان، لأن التطبيق يقرأ `releases/latest` ويقارن الوسم برقم نسخته، وينزّل أول ملف ينتهي بـ `.apk`.

The tag and title matter, because the app reads `releases/latest`, compares the tag with its own version, and downloads the first asset ending in `.apk`.

القاعدة المتّبعة:

The convention in use:

| العنصر<br>Item | الشكل<br>Format | مثال<br>Example |
| --- | --- | --- |
| الوسم<br>Tag | `vNN`، وNN هو versionCode | `v36` |
| العنوان<br>Title | عربي بالكامل، من غير حروف لاتينية ومن غير رقم بناء<br>Arabic only, no Latin letters and no build number | «ماعت 1.1.2» |
| الملف<br>Asset | ملف واحد: `app-universal-release.apk`، واسمه الظاهر على الصفحة «ماعت — تعمل على أي جهاز»<br>One file: `app-universal-release.apk`, shown on the page as «ماعت — تعمل على أي جهاز» | — |
| الملاحظات<br>Notes | ثلاثة أقسام: «الجديد · What's new»، و«التثبيت · Install»، وسطر `SHA-256` لبصمة الـAPK<br>Three sections: "What's new", "Install", and a `SHA-256` line with the APK fingerprint | — |

ملاحظات الإصدار بتتكتب قبل النشر في `RELEASE_NOTES.md` بالعربي للطالب، وبتتنقل زي ما هي لصفحة الإصدار
مع سطر `SHA-256` اللي بيطلع من تشغيل الوسم.

العنوان والملاحظات بيتاخدوا من الملف ده تلقائي وقت دفع الوسم، فمفيش تعديل بإيد بعد النشر. وعشان كده
شكل الملف بيتحرس: أول سطر لازم يكون `# ملاحظات إصدار <اسم الإصدار> · vNN` ورقم النسخة جواه لازم يساوي
`versionName` في `app/build.gradle.kts`، وقسم البصمة لازم يكون فيه سطر يبدأ بـ`SHA-256:` لوحده (ده السطر
اللي بيتحوّل لسطر بصمة لكل APK). لو أي شرط من دول مش متحقق، تشغيل الوسم **بيوقف قبل النشر** برسالة
واضحة بتقول إيه الناقص، ومفيش إصدار بيتعمل بعنوان أو ملاحظات غلط.

The release notes are written before publishing in `RELEASE_NOTES.md`, in Arabic for the student, and
copied as they are into the release page with the `SHA-256` line the tag run prints.

The title and the notes are taken from that file automatically when the tag is pushed, so nothing is
edited by hand after publishing. The file's shape is therefore checked: the first line must be
`# ملاحظات إصدار <release name> · vNN` and the version inside it must equal `versionName` in
`app/build.gradle.kts`, and the fingerprint section must carry a line that starts with `SHA-256:` on
its own (that is the line turned into one fingerprint line per APK). If either is off, the tag run
**stops before publishing** with a clear message saying what is missing, and no release is created
with a wrong title or wrong notes.

من سطر الأوامر:

From the command line:

```bash
# الـCI هو اللي بيبني الملف الموقّع ويرفعه مع الوسم، فمفيش نسخ يدوي لملف debug.
# CI builds the signed file and uploads it with the tag, so nothing is copied by hand from a debug build.
git tag v36 && git push origin v36
```

الملف اللي بيتنشر ملف واحد: `app-universal-release.apk` جوه `app/build/outputs/apk/release/`، فيه كود arm64-v8a وarmeabi-v7a مع بعض، موقّع بمفتاح الإصدار، ومرفوع تلقائيًا كـasset على الإصدار مع سطر `SHA-256` بتاعه وبلابل عربي.

The published file is one: `app-universal-release.apk` under `app/build/outputs/apk/release/`, carrying the arm64-v8a and armeabi-v7a code together, signed with the release key, and uploaded automatically as a release asset together with its `SHA-256` line and an Arabic label.

ولو حبيت تعمل الإصدار بنفسك من المتصفح، انزّل الملف من artifacts البناء اللي اشتغل على الوسم، وبصمته لازم تساوي السطر اللي في الملاحظات.

If you create the release yourself in the browser, take the file from the build artifacts of the run on that tag; its fingerprint must match the line in the notes.

أو من المتصفح: Releases ← Draft a new release ← اختر الوسم أو أنشئه ← ارفع الملف `app-universal-release.apk` ← اكتب العنوان والملاحظات ← Publish release، وتأكد أنه معلَّم كـ Latest.

Or in the browser: Releases → Draft a new release → choose or create the tag → upload `app-universal-release.apk` → fill in the title and notes → Publish release, and make sure it is marked Latest.

---

## ٤) بعد النشر · After publishing

- تأكد أن صفحة `releases/latest` تفتح على النسخة الجديدة، وأن الملف اللي فيها اسمه `app-universal-release.apk` وبلابه «ماعت — تعمل على أي جهاز»، وجنبه أصل البصمة بلابل «ماعت — بصمة التحقق».

  Confirm that `releases/latest` opens on the new version, that the asset is `app-universal-release.apk` labelled «ماعت — تعمل على أي جهاز», and that the checksum asset beside it is labelled «ماعت — بصمة التحقق».

- اتأكد إن خطوتين البصمة المسبقة عدّوا في تشغيل الوسم: «The Baseline Profile is inside the release bundle» و«The Baseline Profile is inside the release APK». لو واحدة وقعت، الإصدار مش سليم حتى لو باقي التشغيل أخضر — شوف القسم ٨ في `RELEASING.md`.

  Confirm that both Baseline Profile steps passed in the tag run: "The Baseline Profile is inside the release bundle" and "The Baseline Profile is inside the release APK". If either failed the release is not sound even when the rest of the run is green; see section 8 in `RELEASING.md`.

- حدّث رقم `versionCode` و`versionName` قبل البناء التالي، وإلا لن يرى التطبيق أن هناك نسخة أحدث.

  Raise `versionCode` and `versionName` before the next build, or the app will not see a newer version.

- لما ترفع `versionName`، حدّث رقم الإصدار في README في نفس الكوميت. الرقم مكتوب في فقرة «حالة الإصدار» بس، والـCI بيفشل لو الرقم هناك مش نفس اللي في `app/build.gradle.kts`. راجع أرقام المحتوى كمان، فهي بتتغيّر مع كل نشرة.

  When you raise `versionName`, update the version in the README in the same commit. It is written only in the release status paragraph, and CI fails when it differs from `app/build.gradle.kts`. Check the content figures too, as they change with each publication.

- لو الإصدار غيّر المحتوى أو أضاف تحققًا جديدًا، حدّث `CONTENT_SOURCES.md` في نفس الإصدار: المصدر، وهل رسمي، وعدد المواد المقابَلة، والتاريخ.

  If the release changed content or added verification, update `CONTENT_SOURCES.md` in the same release: source, official or not, articles compared, and the date.

---

## ما لا يجب أن يدخل المستودع · What must never be committed

- `app/google-services.json`، وهو مستثنى في `.gitignore`

  `app/google-services.json`, excluded in `.gitignore`

- أي مفتاح توقيع أو ملف `.jks` أو كلمة مروره

  Any signing key, `.jks` file, or its password

- `local.properties`

- أي توكن أو كلمة مرور داخل الكود

  Any token or password inside the code
