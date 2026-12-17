# حالة المشروع · Project status

آخر تحديث: ١٧ ديسمبر ٢٠٢٦

Last updated: 17 December 2026

## الآن · Now

**النسخة المنشورة: v48 (ماعت 1.1.1)** على [صفحة الإصدارات](https://github.com/youssefhassan-eg/maat-legal/releases). فيها الموسوعة والبحث والمحفوظات والمذكرات والسوابق والتعريفات والمساعد والمكالمات والإعدادات، بـ٣٢ قانونًا، و٥٦٣٠ مادة، و١٢ قسمًا، و٤٢ تعريفًا.

**The published version is v48 (Ma'at 1.1.1)** on the [Releases page](https://github.com/youssefhassan-eg/maat-legal/releases): the encyclopedia, search, saved articles, memos, precedents, definitions, the assistant, calls and settings, with 32 laws, 5,630 articles, 12 sections and 42 definitions.

## الشاشات · Screens

**v48** هي النسخة المنشورة الآن. والقوايم (قائمة القوانين، والتعريفات، والمفضلة، والبحث، واللغة القانونية، والمذكرات) تابات جوه الشاشة الرئيسية وليست شاشات، وكذلك القائمة الجانبية.

**v48** is the published version. The lists (laws list, definitions, saved, search, legal language, memos) are tabs inside the home screen, not screens, and the side drawer is part of home too.

## المحتوى · Content

- المنشور الآن: ٣٢ قانونًا، و٥٦٣٠ مادة، و١٢ قسمًا، و٤٢ تعريفًا.

  Published now: 32 laws, 5,630 articles, 12 sections and 42 definitions.

- المعاهدات الدولية: ٨ وثائق بـ١٠٧ مادة في قسم مستقل (قانون دولي / معاهدات)، ولكل وثيقة مصدرها.

  International treaties: 8 instruments with 107 articles in their own section (international law / treaties), each carrying its source.

- قيد الدمج: محتوى قانوني إضافي، وسيُعلَن رقمه عند نشره.

  Being merged: additional legal content, its figure to be announced when it ships.

- فهرس بنك الأسئلة: ٨٣٠٩ سؤالًا، معروض في التطبيق في شاشة بنك الأسئلة وفي فهرس البحث، وكل سؤال مربوط بقانونه ورقم مادته.

  Question-bank index: 8,309 questions, live in the app in the question-bank screen and the search index, each linked to its law and article number.

- الأرقام اللي فوق بتتحسب من الشجرة في الـCI (`tools/check-doc-numbers.py`)، وأي رقم مكتوب مش مطابق بيفشّل التشغيل. أحجام الـAPK بتتفحص في تشغيل الوسم من الملفات المبنية نفسها.

  The numbers above are computed from the tree in CI (`tools/check-doc-numbers.py`), and any number that does not match fails the run. APK sizes are checked in the tag job against the built files themselves.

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
