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
| ذروة الخيط الرئيسي | بعد الفحص، أي سطر `StrictMode policy violation` في اللوج بيفشّل الخطوة | قراية أو كتابة على الخيط الرئيسي بتعمل تقطيع بيحس بيه المستخدم، ومش بيبان في الاختبارات المحلية |
| تسريب ذاكرة | أي heap dump من LeakCanary في ملفات التطبيق بيفشّل الخطوة | التسريب مابيبانش في يوم، بيبان بعد ساعات استخدام على تليفون الطالب |

| Check | How | Why |
|---|---|---|
| The app opens | The home screen, the search box and the menu exist | The first thing the reader sees |
| A search | Text typed in the box and the search button pressed, and a result must appear | Search is the app's main job |
| Focus order | Every tappable or focusable control has text or a spoken description | A silent control means a screen-reader user passes over it without knowing what it is |
| The recorder screen | It opens, its status line is there, and it carries a control to press | The way to the microphone is broken if the screen itself does not open |
| Main-thread I/O | After the run, any `StrictMode policy violation` line in the log fails the step | A read or write on the main thread is a stutter the reader feels, and the local tests cannot see it |
| A leaked object | Any LeakCanary heap dump in the app's files fails the step | A leak does not show up in a day; it shows up after hours of use on a student's phone |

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

وفي الـCI `.github/workflows/android-smoke.yml` فيه وظيفتين:

- **`compile`** (بيشتغل على الـPR لما حاجة تخص الاختبار تتغير): بيبني التطبيق واختبار الجهاز مع بعض،
  فالاختبار ما يقدمش ويسكت. ده اللي بيقفل البوابة.
- **`emulator`** (بالإيد بس، و`continue-on-error`): بيحاول يقوم محاكي API 34 (x86_64) ويشغّل
  `connectedDebugAndroidTest`. مش بوابة، والسبب تحت.

In CI `.github/workflows/android-smoke.yml` has two jobs:

- **`compile`** (runs on a pull request when something the test depends on changes): it builds the app
  and the on-device test together, so the test cannot rot quietly. This is the gate.
- **`emulator`** (manual only, `continue-on-error`): it tries to boot an API 34 emulator (x86_64) and
  run `connectedDebugAndroidTest`. It is not a gate, for the reason below.

## ليه المحاكي في السيرفر المستضاف مش معتمد عليه · Why the hosted runner's emulator is not relied on

جرّبنا أربع مرات على `ubuntu-latest` ثم `ubuntu-24.04`، والنتيجة مسجلة هنا بدليل من اللوج:

| المحاولة | الإعداد | النتيجة |
|---|---|---|
| ١ | `ubuntu-latest`، محاكي API 34 | الـrunner مافيهوش تسريع عتاد، والمحاكي رفض يقوم: `Software CPU emulation (-accel off) is not supported` |
| ٢ | `ubuntu-24.04` | نفس الرفض: `/dev/kvm` موجود بس ملكه `root:kvm` والمستخدم مش جواه |
| ٣ | `+ sudo chmod 666 /dev/kvm` | المحاكي قام في ٣٢ ثانية، والأمر فشل بسبب استمرار بشرطة مائلة في سطر الـscript |
| ٤ | نفس الإعداد، أمر في سطر واحد | المحاكي قام، والاختبارات الأربعة وقعت بـ`No compose hierarchies found in the app` — النشاط مابيطلعش في المحاكي تحت قاعدة Compose، وتشخيص ده محتاج logcat من جهاز |

Four attempts on `ubuntu-latest` then `ubuntu-24.04`, with the log evidence recorded here:

| Attempt | Setup | Result |
|---|---|---|
| 1 | `ubuntu-latest`, API 34 emulator | The runner has no hardware acceleration and the emulator refused: `Software CPU emulation (-accel off) is not supported` |
| 2 | `ubuntu-24.04` | The same refusal: `/dev/kvm` exists but is owned by `root:kvm` and the job's user is not in that group |
| 3 | `+ sudo chmod 666 /dev/kvm` | The emulator booted in 32 s, and the command failed on a backslash line continuation in the script |
| 4 | Same setup, one-line command | The emulator booted and all four tests failed with `No compose hierarchies found in the app` — the activity does not come up in the emulator under the Compose rule, and diagnosing that needs logcat from a device |

عشان كده الفحص الحقيقي على تليفون: النسخة المرشحة بتتثبت على تليفون الدكتور، والفحص اللي في الجدول
تحت بيتنفذ عليه. الـCI بيفضل بيجمّع الاختبار عشان ما يقدمش، و`emulator` بيفضل موجود كطريق اختياري
لأي runner عنده محاكي شغال.

So the real check happens on a phone: the candidate build is installed on the doctor's phone, and the
check in the table below is run there. CI keeps compiling the test so it cannot rot, and `emulator`
stays as an optional path for any runner whose emulator works.

## سجل النتائج · The results

كل صف: النسخة اللي اتراجعت، والجهاز، ومين شغّله، والنتيجة. الرابط بتاع التشغيل بيتحط هنا قبل الدمج.

Each row: the build under review, the device, who ran it, and the result. The run's link goes here
before the merge.

| التاريخ | النسخة | الجهاز | النوع | مين | النتيجة | الرابط |
|---|---|---|---|---|---|---|
| ١٧ ديسمبر ٢٠٢٦ | versionCode 44، الـPR #27 | محاكي API 34 (x86_64) | آلي | الـCI | التجميع أخضر، والمحاكي المستضاف مش معتمد عليه (فوق) | https://github.com/youssefhassan-eg/maat-legal/actions/runs/49962672341 |
| — | versionCode 44 | تليفون حقيقي | TalkBack وتسجيل وتنقية | الدكتور أو مريم | **مستني** | — |
