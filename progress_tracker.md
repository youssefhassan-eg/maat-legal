# حالة المشروع · Project status

آخر تحديث: ٥ ديسمبر ٢٠٢٦

Last updated: 5 December 2026

## الآن · Now

**النسخة المتاحة للتحميل: v26** على [صفحة الإصدارات](https://github.com/youssefhassan-eg/maat-legal/releases). تحتوي الموسوعة والبحث والمحفوظات والمذكرات والسوابق والتعريفات و«أعمل إيه؟» والإعدادات، بـ٢٤ قانونًا و٤٧٩٩ مادة و٤٢ تعريفًا.

**The version available to download is v26** on the [Releases page](https://github.com/youssefhassan-eg/maat-legal/releases): the encyclopedia, search, saved articles, memos, precedents, definitions, "what should I do?", and settings, with 24 laws, 4,799 articles and 42 definitions.

## قيد التطوير · In progress

**v27** هي النسخة القادمة، وتُبنى على ستة عشر شاشة. إحدى عشرة شاشة جاهزة: الرئيسية، أعمل إيه؟، الأقسام والقوانين، مواد القانون، المادة، التعريفات، السوابق القضائية، الإعدادات، عن التطبيق، المحفوظات، وقوالب المذكرات. والخمس الباقية قيد التنفيذ: محرر المذكرة، التسجيلات، المسجّل، قسم الطالب، والمعلم والإدارة.

**v27** is the next version, built around sixteen screens. Eleven are in place: home, what should I do?, sections and laws, a law's articles, the article screen, definitions, precedents, settings, about, saved, and memo templates. Still being built: the memo editor, recordings, the recorder, the student section, and the teacher and admin screen.

## المحتوى · Content

- المنشور الآن: ٢٤ قانونًا، ٤٧٩٩ مادة، ٤٢ تعريفًا.

  Published now: 24 laws, 4,799 articles, 42 definitions.

- قيد الدمج: محتوى قانوني إضافي، وسيُعلَن رقمه عند نشره.

  Being merged: additional legal content, its figure to be announced when it ships.

- بنك الأسئلة: ٧٨٧٤ سؤالًا جاهزًا، والربط بالتطبيق جارٍ، ولا يُعرض في التطبيق بعد.

  Question bank: 7,874 questions prepared, integration in progress, not live in the app yet.

## قرارات تقنية تخصّ من يعمل على الكود · Technical decisions for anyone working on the code

1. **المفضلة مربوطة بـ(law_id, article_number)**، لا بمعرّف المادة، لأن معرّف المادة يتغيّر مع كل إعادة تحميل للمحتوى فتضيع المفضلة.

   **Favourites are keyed on (law_id, article_number)**, not on an article id, because article ids change on every content re-seed and favourites would be lost.

2. **الأرقام العربية-الهندية (٠–٩ و۰–۹) تُوحَّد إلى أرقام إنجليزية** عند إدخال المحتوى وفي البحث، وكذلك يُوحَّد المفتاح بلا مسافات («٥٣ مكرر» و«53مكرر» سواء).

   **Arabic-Indic digits are normalised to ASCII** at ingestion and in search, and the article key is stored without spaces so "53 مكرر" and "53مكرر" both resolve.

3. **رقم المادة يُقدَّم على غيره في النتائج**، فالبحث عن «٥٣» يضع المادة ٥٣ قبل أي مادة ورد فيها الرقم داخل نصها.

   **An exact article number ranks first**, so searching "53" puts Article 53 above any article that merely contains the number.

4. **الرجوع من كل شاشة بسهم الشريط العلوي وحده**، والفحص يفشل أي شاشة فيها أكثر من زرّ رجوع أو إغلاق.

   **Each screen has exactly one way back**, the top bar's arrow, and the check fails any screen with more than one back or close control.

5. **الكومنتات في الكود عربي وإنجليزي معًا**، العربي أولًا ثم الإنجليزي، حتى يقرأه من يعمل بالإنجليزية.

   **Code comments are written in Arabic and English together**, Arabic first, so a reader working in English can follow them.

## ما يحتاج تجربة على جهاز حقيقي · Needs a real-device test

سلوك TalkBack الحقيقي، وجودة الصوت على أجهزة مختلفة، وتصدير المذكرة إلى PDF، واستكمال التنزيل عند انقطاع الاتصال.

Real TalkBack behaviour, audio quality across devices, exporting a memo to PDF, and resuming a download after a connection drop.
