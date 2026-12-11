# التركيب · Architecture

الملف ده بيقول الطبقات فين، وكل واحدة مسؤولة عن إيه، والقواعد اللي بتتحكم في أي شاشة جديدة.
It says where the layers live, what each one owns, and the rules a new screen follows.

## الطبقات · The layers

| المسار<br>Path | فيه إيه<br>What lives there | مسؤوليته<br>What it owns |
| --- | --- | --- |
| `app/src/main/java/com/maat/legal/ui/` | نشاط لكل شاشة، و`BaseActivity` اللي كلهم بيورثوه<br>One activity per screen, and the `BaseActivity` they all extend | اللغة، وحجم الخط، والشريط العلوي، والرجوع<br>Language, text size, the top bar, and going back |
| `app/src/main/java/com/maat/legal/ui/compose/` | شاشة كومبوز في ملف لكل شاشة<br>One Compose screen per file | الرسم والقراءة الصوتية<br>Drawing and what the screen reader says |
| `app/src/main/java/com/maat/legal/data/` | `ContentStore`، `MaatDatabase`، `SettingsStore`، `PreferencesManager`<br>content, database, settings, preferences | القراءة والكتابة على الجهاز<br>Reading and writing on the device |
| `app/src/main/java/com/maat/legal/lessons/` | الدروس، والتسليمات، والحسابات، وكود الحساب<br>Lessons, submissions, accounts, the access code | قواعد الطالب والمدرّس<br>The student and teacher rules |
| `app/src/main/java/com/maat/legal/model/` | نماذج المحتوى: مادة، مستند، مسألة، مذكرة<br>Content models: article, document, case, memo | شكل البيانات بس، من غير منطق<br>Shape of the data, no logic |
| `app/src/main/java/com/maat/legal/ai/` | `AssistantClient` و`AppCheckSetup` | المساعد، والتوكن اللي بيشيله كل نداء<br>The assistant, and the token every call carries |
| `app/src/main/java/com/maat/legal/calls/` | مكالمات الصوت: الرنّة، والمسار، والخدمة<br>Voice calls: ringer, routing, service | المكالمة من أولها لآخرها<br>The call end to end |
| `app/src/main/java/com/maat/legal/record/` | التسجيل وإزالة الضوضاء والموجة<br>Recording, denoising, the waveform | الصوت الداخل من الميكروفون<br>Audio coming in from the microphone |
| `app/src/main/java/com/maat/legal/update/` | فحص التحديث وتنزيله وتنبيهه<br>Update check, download, notification | النسخة الجديدة على التليفون<br>A new build reaching the phone |
| `app/src/main/java/com/maat/legal/util/` | أدوات مشتركة: الأرقام، الاتجاه، التطبيع، سجل الأخطاء<br>Shared helpers: digits, bidi, normalising, the error log | حاجات كل الطبقات بتستخدمها<br>Things every layer uses |
| `app/src/main/assets/` | المحتوى: `laws`، `cases`، `definitions`، `lessons`، `memos`، `search`، `sources`، `wtd`<br>The content itself | النص القانوني زي ما هو، من غير كود<br>Legal text as it is, with no code in it |
| `docs/firestore.rules` + `rules-test/` | القواعد واختباراتها على الإيميوليتور<br>The rules and their emulator tests | مين يقدر يقرا ويكتب إيه<br>Who may read and write what |
| `worker/` | Cloudflare Worker: المساعد، والمكالمات، والأخطاء<br>The assistant, calls, and errors service | اللي لازم يشتغل على السيرفر<br>What has to run on a server |
| `tools/` | بوابات بايثون بتشتغل في الـCI<br>Python gates the CI runs | فحص الريبو قبل ما يتبني<br>Checking the repo before it builds |

## App Check والمساعد · App Check and the assistant

نسخة الإصدار مابتثبتش أي مزوّد App Check: توكن الديبج بيتحط في بناء الـdebug بس، ومفيش اعتماد
Play Integrity في المشروع. المساعد مش بيروح لـFirebase AI Logic؛ بيروح لـCloudflare Worker في
`worker/`، وعنوانه بييجي من البناء (`MAAT_ASSISTANT_ENDPOINT`). لو المساعد رجع يوم لـAI Logic،
كل نداء في نسخة الإصدار هيترفض لحد ما يتضاف مزوّد Play Integrity.

The release build installs no App Check provider at all: the debug token is compiled into debug
builds only, and there is no Play Integrity dependency in the project. The assistant does not go
through Firebase AI Logic; it calls the Cloudflare Worker in `worker/`, whose address comes from the
build (`MAAT_ASSISTANT_ENDPOINT`). If the assistant ever moves back to AI Logic, every call in a
release build will be refused until a Play Integrity provider is added.

## قواعد أي شاشة جديدة · Rules for a new screen

1. **نشاط في `ui/`** بيورث `BaseActivity`، وبيستخدم `setContent` أو `ComposeView` يعرض شاشة من
   `ui/compose/`. الشاشة الرئيسية بس هي اللي بترسم هيدرها بنفسها (`showTopBar = false`).
   **An activity in `ui/`** extends `BaseActivity` and shows a screen from `ui/compose/` through
   `setContent` or a `ComposeView`. Only the home screen draws its own header (`showTopBar = false`).

2. **التركيب واحد**: `MaatScreenShell` للخلفية والشريط العلوي، والمحتوى جوّاه. مفيش `FrameLayout`
   حوالين `ComposeView`، عشان قارئ الشاشة مايقراش نفس الشاشة تلات مرات.
   **One composition**: `MaatScreenShell` holds the backdrop and the top bar, content inside it. No
   `FrameLayout` around a `ComposeView`, so the screen reader does not read the screen three times.

3. **مفيش نص مكتوب في الكود**: كل كلمة في `values/strings.xml` (عربي) و`values-en/strings.xml`
   (إنجليزي) في نفس الكوميت، والعدد في الملفين متساوي.
   **No text in code**: every word lives in `values/strings.xml` (Arabic) and `values-en/strings.xml`
   (English) in the same commit, with the same count in both files.

4. **قارئ الشاشة جزء من الشاشة**: عنوان كل قسم عليه `heading()`، وكل أيقونة عليها
   `contentDescription`، وكل زرار بيتقرا بكلمة. الاختبارات في `AccessibilityGateTest` بتفشل لو
   أي عنصر بيتضغط من غير كلمة.
   **The screen reader is part of the screen**: every section title carries `heading()`, every icon
   carries a `contentDescription`, and every button speaks. `AccessibilityGateTest` fails when a
   pressable node has no words.

5. **`testTag` لكل عنصر الاختبار محتاجه**، والاختبار في `app/src/test/` بيشتغل على Robolectric من
   غير جهاز: `createComposeRule()` للشاشة لوحدها، أو `createAndroidComposeRule<Activity>()` للنشاط
   كله.
   **A `testTag` for anything a test reaches for**, and the test in `app/src/test/` runs on
   Robolectric with no device: `createComposeRule()` for the screen alone, or
   `createAndroidComposeRule<Activity>()` for the whole activity.

6. **الكومنت بالعربي وبيقول السبب**، والإنجليزي تحته لو الكومنت طويل. الكود بيقول إيه، والكومنت
   بيقول ليه.
   **Comments are Arabic and say the reason**, with English under them when the comment is long. The
   code says what; the comment says why.

7. **المحتوى القانوني مش كود**: `assets/laws` و`assets/cases` بتتغير بمصدر موثّق وبتتسجل في
   `CONTENT_SOURCES.md`، ومفيش شاشة بتعدّل نص مادة.
   **Legal content is not code**: `assets/laws` and `assets/cases` change only with a documented
   source and a line in `CONTENT_SOURCES.md`, and no screen edits the text of an article.

## البوابات اللي بتمنع الدخول · The gates that stop a merge

| البوابة<br>Gate | بتفشل امتى<br>Fails when |
| --- | --- |
| `tools/check-readme-version.py` | رقم الإصدار في الـREADME مش زي `build.gradle.kts`<br>The README version differs from `build.gradle.kts` |
| `lintDebug` + `app/lint-baseline.xml` | مشكلة جديدة فوق الخط الأساسي<br>A new problem above the baseline |
| `testDebugUnitTest` | أي تست واقع<br>Any test fails |
| `jacocoTestReport` + `tools/coverage-summary.py` | بيكتب الرقم في ملخص التشغيل، ومابيفشلش (مفيش حد أدنى لسه)<br>Writes the number to the run summary and never fails (no threshold yet) |
| `tools/check-baseline-profile.py` | البروفايل مش جوه الـAPK<br>The profile is not inside the APK |
| `tools/check-release-variant.py` | الملف المرفوع مش نسخة release<br>The uploaded file is not a release build |
| `rules-test/` | القواعد بتسمح بحاجة المفروض تمنعها<br>The rules allow something they should refuse |
