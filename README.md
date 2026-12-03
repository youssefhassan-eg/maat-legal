# ماعت · Maat

تطبيق أندرويد للمحتوى القانوني المصري. عربي بالكامل، من اليمين إلى اليسار، يعمل بدون حساب وبدون إنترنت، ومبني ليعمل مع قارئ الشاشة TalkBack.

An Android app for Egyptian legal content. Fully Arabic, right to left, offline and account-free, built to work with TalkBack.

---

## العربية

### ما يفعله التطبيق

- **الموسوعة**: نصوص القوانين والمواد، مقسّمة إلى أقسام، مع حالة كل مادة (سارية، ملغاة، معدّلة) وتاريخ تعديلها إن وُجد.
- **البحث الذكي**: بحث بالكلمات العامية أو الفصحى، ويرجّع المادة نفسها لا قائمة عناوين.
- **السوابق والمذكرات**: مذكرات جاهزة وصيغ قابلة للتعديل.
- **اللغة القانونية**: شرح المصطلحات.
- **الدروس والتدريبات**: دروس واختبارات اختيار من متعدد وأسئلة مقالية. هذا القسم وحده يحتاج حسابًا للطالب.

### المحتوى القانوني

النصوص من الجريدة الرسمية أو من نصوص منشورة، ولكل قانون داخل التطبيق سطر يبيّن حالة التحقق منه: هل قوبل بنص رسمي، وما نسبة المواد التي قوبلت، وما المواد التي لم تُقابل. بعض القوانين منقولة من نسخ ثانوية تجارية، وهذا مذكور صراحةً في شاشة القانون نفسها. التطبيق لا يقدّم استشارة قانونية، والمرجع دائمًا هو النص الرسمي المنشور.

### المتطلبات والبناء

- JDK 17
- Android SDK 36 (compileSdk و targetSdk 36، و minSdk 24)
- Gradle 8.11.1 (أو استخدم `./gradlew`)

```bash
./gradlew assembleDebug
```

الناتج: `app/build/outputs/apk/debug/app-debug.apk`

ملف `app/google-services.json` غير مرفوع في المستودع لأنه إعداد عميل Firebase. لبناء قسم الدروس محليًا، ضع ملفك الخاص للباقة `com.maat.legal`. البناء في GitHub Actions يأخذ الملف من السر `GOOGLE_SERVICES_JSON_BASE64`.

### إمكانية الوصول

كل عناصر التحكم لها وصف منطوق، والترتيب المنطقي للتركيز محفوظ، ومساحة اللمس 56dp على الأقل، وحجم الخط يصل إلى ضعف حجم خط الهاتف، وخمس سمات (فاتحة، داكنة، تباين عالٍ داكنة، تباين عالٍ فاتحة، ورقية).

### الرخصة

Apache-2.0. راجع `LICENSE` و `NOTICE`. اسم «ماعت» وشعار الريشة يخصّان صاحب المشروع، ولا تغطيهما الرخصة.

---

## English

### What it does

- **Encyclopedia**: the text of Egyptian laws and their articles, by section, with each article's status (in force, repealed, amended) and amendment date where known.
- **Smart search**: accepts colloquial or formal Arabic and returns the article itself, not a list of headings.
- **Precedents and memos**: ready memos and editable templates.
- **Legal language**: plain explanations of legal terms.
- **Lessons and exercises**: multiple choice and essay questions. Only this section needs a student account.

### Legal content

Texts come from the Official Gazette or from published copies. Every law screen states its verification status: whether it was compared against an official text, how many articles were compared, and which were not. Some laws are transcribed from commercial secondary copies, and the app says so on the law screen. This app is not legal advice; the Official Gazette remains the reference.

### Build

- JDK 17
- Android SDK 36 (compileSdk and targetSdk 36, minSdk 24)
- Gradle 8.11.1, or `./gradlew`

```bash
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

`app/google-services.json` is not committed because it is Firebase client configuration. To build the lessons section locally, add your own file for the package `com.maat.legal`. CI reads it from the `GOOGLE_SERVICES_JSON_BASE64` secret.

### Accessibility

Every control has a spoken description, focus order follows reading order, touch targets are at least 56dp, the text size goes up to twice the phone's own setting, and there are five themes (light, dark, high-contrast dark, high-contrast light, sepia).

### License

Apache-2.0. See `LICENSE` and `NOTICE`. The name "ماعت" and the feather logo belong to the project owner and are not covered by the license.

---

## هيكل المشروع · Project layout

```
app/src/main/java/com/maat/legal/
  data/        قاعدة البيانات المحلية (SQLiteOpenHelper) وتحميل المحتوى
  lessons/     الدروس والاختبارات والإرسال إلى Firebase
  ui/          الشاشات، كلها ViewBinding و XML
  update/      فحص التحديثات من GitHub Releases
  util/        السمات وحجم الخط وإمكانية الوصول
app/src/main/assets/
  laws/        نصوص القوانين (JSON)
  lessons/     الدروس وبنوك الأسئلة
  cases/       السوابق
  memos/       صيغ المذكرات
  search/      المترادفات للبحث الذكي
```
