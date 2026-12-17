# فحص النسخة المرشحة · The candidate build's check

فحص واحد بيتشغّل على جهاز (محاكي أو تليفون) قبل ما أي نسخة تتراجع أو تتنشر: التطبيق بيفتح، البحث
بيلاقي مواد، كل عنصر بياخد تركيز له اسم مقروء، وشاشة التسجيل بتفتح بزرّها. الاختبار في
`app/src/androidTest/java/com/maat/legal/ReleaseSmokeTest.kt`.

One check that runs on a device (an emulator or a phone) before any build is reviewed or published:
the app opens, a search finds articles, every focusable control has a spoken name, and the recorder
screen opens with its control. The test lives in
`app/src/androidTest/java/com/maat/legal/ReleaseSmokeTest.kt`.

## إيه اللي بيغطيه · What it covers

| الفحص | إزاي | ليه |
|---|---|---|
| فتح التطبيق | الشاشة الرئيسية وخانة البحث والقائمة موجودة | أول حاجة المستخدم بيشوفها |
| بحث | نص بيتكتب في الخانة وزرّ البحث بيتداس، والنتيجة لازم تظهر | البحث هو أهم وظيفة في التطبيق |
| ترتيب التركيز | كل عنصر بيتداس أو بياخد تركيز لازم يكون له نص أو وصف صوتي | عنصر ساكت = اللي بيستخدم قارئ الشاشة بيعدّي عليه من غير ما يعرف هو إيه |
| شاشة التسجيل | الشاشة بتفتح، سطر حالتها موجود، وفيها عنصر بيتداس | الطريق للميكروفون مكسور لو الشاشة نفسها ما فتحتش |

| Check | How | Why |
|---|---|---|
| The app opens | The home screen, the search box and the menu exist | The first thing the reader sees |
| A search | Text typed in the box and the search button pressed, and a result must appear | Search is the app's main job |
| Focus order | Every tappable or focusable control has text or a spoken description | A silent control means a screen-reader user passes over it without knowing what it is |
| The recorder screen | It opens, its status line is there, and it carries a control to press | The way to the microphone is broken if the screen itself does not open |

## اللي محتاج جهاز حقيقي · What needs a real device

المحاكي في الـCI بيشتغل من غير صوت، فدول مش هنا ونتيجتهم منفصلة على التليفون اللي بيتجرّب عليه:

- **TalkBack نفسه**: الإنشاء الفعلي للشجرة الصوتية وسلوك القراءة مش زي محاكاة اللمس.
- **تسجيل صوت حقيقي** على الميكروفون، وجودة الصوت.
- **التنقية** على تسجيل حقيقي، ونتيجة إعادة إنشاء الشاشة في نص التنقية (اختبارها في
  `app/src/androidTest/java/com/maat/legal/DenoiseRecreateOnDeviceTest.kt`، وبيتجمّع في الـCI).

The emulator in CI runs without audio, so these are not here and their result is separate, on the
phone under review:

- **TalkBack itself**: building the real accessibility tree and reading behaviour is not the same as
  simulated touch.
- **A real audio recording** from the microphone, and its sound quality.
- **The denoise pass** on a real recording, and the screen-rebuild-mid-pass result (its test is
  `app/src/androidTest/java/com/maat/legal/DenoiseRecreateOnDeviceTest.kt`, and CI compiles it).

## التشغيل · Running it

على جهاز أو محاكي موصول:

```
./gradlew connectedDebugAndroidTest
```

On a connected phone or an emulator:

```
./gradlew connectedDebugAndroidTest
```

وفي الـCI: `.github/workflows/android-smoke.yml` بيبني التطبيق واختبار الجهاز الأول، وبعدين بيقوم
محاكي API 34 (x86_64) وبيشغّل `connectedDebugAndroidTest`. بيشتغل لما حاجة تخص الاختبار تتغير،
وبالإيد (`workflow_dispatch`) على الفرع المرشح قبل أي إصدار.

In CI: `.github/workflows/android-smoke.yml` builds the app and the on-device test first, then boots
an API 34 emulator (x86_64) and runs `connectedDebugAndroidTest`. It runs when something the test
depends on changes, and by hand (`workflow_dispatch`) on the candidate branch before a release.

## سجل النتائج · The results

كل صف: النسخة اللي اتراجعت، والجهاز، ومين شغّله، والنتيجة. الرابط بتاع التشغيل بيتحط هنا قبل الدمج.

Each row: the build under review, the device, who ran it, and the result. The run's link goes here
before the merge.

| التاريخ | النسخة | الجهاز | النوع | مين | النتيجة | الرابط |
|---|---|---|---|---|---|---|
| ١٧ ديسمبر ٢٠٢٦ | versionCode 44، الـPR #27 | محاكي API 34 (x86_64) | آلي | الـCI | يُملأ بعد التشغيل | يُملأ بعد التشغيل |
| — | versionCode 44 | تليفون حقيقي | TalkBack وتسجيل وتنقية | الدكتور أو مريم | **مستني** | — |
