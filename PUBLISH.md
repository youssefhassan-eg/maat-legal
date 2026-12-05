# النشر · Publishing

خطوات نشر نسخة جديدة من ماعت، لمن يملك الكتابة على المستودع. لا شيء في هذا الملف يُنفَّذ تلقائيًا.
Steps for publishing a new Maat build, for whoever has write access to the repository. Nothing in this file runs on its own.

---

## ١) السرّ اللازم لبناء قسم الطالب · The secret the student section needs

في المستودع: Settings ← Secrets and variables ← Actions ← New repository secret
In the repository: Settings → Secrets and variables → Actions → New repository secret

- الاسم · Name: `GOOGLE_SERVICES_JSON_BASE64`
- القيمة · Value: ناتج الأمر `base64 -w0 app/google-services.json` · the output of `base64 -w0 app/google-services.json`

بدون هذا السرّ يظل البناء ناجحًا، لكن قسم الطالب لا يعمل في النسخة الناتجة.
Without this secret the build still succeeds, but the student section does not work in the resulting APK.

---

## ٢) بناء الـ APK · Build the APK

البناء يعمل تلقائيًا على GitHub Actions مع كل دفع إلى `main`، والملف يظهر كـ artifact باسم `maat-debug-apk`. للبناء محليًا:
The build runs automatically on GitHub Actions on every push to `main`, and the file appears as an artifact named `maat-debug-apk`. To build locally:

```bash
./gradlew assembleDebug
```

الناتج · Output: `app/build/outputs/apk/debug/app-debug.apk`

---

## ٣) نشر الإصدار · Publish the release

اسم الوسم والعنوان مهمّان، لأن التطبيق يقرأ `releases/latest` ويقارن الوسم برقم نسخته، وينزّل أول ملف ينتهي بـ `.apk`.
The tag and title matter, because the app reads `releases/latest`, compares the tag with its own version, and downloads the first asset ending in `.apk`.

القاعدة المتّبعة · The convention in use:

| العنصر · Item | الشكل · Format | مثال · Example |
| --- | --- | --- |
| الوسم · Tag | `vNN` | `v27` |
| العنوان · Title | «ماعت NN · Maat NN (0.1.NN)» | «ماعت ٢٧ · Maat 27 (0.1.27)» |
| الملف · Asset | `maat-vNN.apk` | `maat-v27.apk` |
| الملاحظات · Notes | عربي ثم إنجليزي، بعنوان «الجديد · What's new» وقسم «التثبيت · Install» · Arabic then English, under "الجديد · What's new" and "التثبيت · Install" | — |

من سطر الأوامر · From the command line:

```bash
cp app/build/outputs/apk/debug/app-debug.apk /tmp/maat-v27.apk
gh release create v27 /tmp/maat-v27.apk \
  --title "ماعت ٢٧ · Maat 27 (0.1.27)" \
  --notes-file releases/v27.md \
  --latest
```

أو من المتصفح: Releases ← Draft a new release ← اختر الوسم أو أنشئه ← ارفع ملف `maat-v27.apk` ← اكتب العنوان والملاحظات ← Publish release، وتأكد أنه معلَّم كـ Latest.
Or in the browser: Releases → Draft a new release → choose or create the tag → upload `maat-v27.apk` → fill in the title and notes → Publish release, and make sure it is marked Latest.

---

## ٤) بعد النشر · After publishing

- تأكد أن صفحة `releases/latest` تفتح على النسخة الجديدة، وأن اسم الملف داخلها هو `maat-vNN.apk`. · Confirm that `releases/latest` opens on the new version and that the asset is named `maat-vNN.apk`.
- حدّث رقم `versionCode` و`versionName` قبل البناء التالي، وإلا لن يرى التطبيق أن هناك نسخة أحدث. · Raise `versionCode` and `versionName` before the next build, or the app will not see a newer version.
- راجع الـ README: جدول الإصدارات وأرقام المحتوى تتغيّر مع كل نشرة. · Revisit the README: the release status and content figures change with each publication.

---

## ما لا يجب أن يدخل المستودع · What must never be committed

- `app/google-services.json` (مستثنى في `.gitignore`) · excluded in `.gitignore`
- أي مفتاح توقيع أو ملف `.jks` أو كلمة مروره · any signing key, `.jks` file, or its password
- `local.properties`
- أي توكن أو كلمة مرور داخل الكود · any token or password inside the code
