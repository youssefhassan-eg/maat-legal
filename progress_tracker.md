# حالة المشروع · Project status

آخر تحديث: ١٦ ديسمبر ٢٠٢٦

Last updated: 16 December 2026

## الآن · Now

**النسخة المتاحة للتحميل: v44** على [صفحة الإصدارات](https://github.com/youssefhassan-eg/maat-legal/releases). تحتوي الموسوعة والبحث والمحفوظات والمذكرات والسوابق والتعريفات و«أعمل إيه؟» والإعدادات، بـ٤٠ إصدارًا (٣٢ قانونًا و٨ معاهدات) و٥٧٣٧ مادة في ١٣ قسمًا و٤٢ تعريفًا.

**The version available to download is v44** on the [Releases page](https://github.com/youssefhassan-eg/maat-legal/releases): the encyclopedia, search, saved articles, memos, precedents, definitions, "what should I do?", and settings, with 40 instruments (32 laws and 8 treaties), 5,737 articles across 13 sections, and 42 definitions.

## الشاشات · Screens

**v44** هي النسخة المنشورة الآن. والقوايم (قائمة القوانين، والتعريفات، والمفضلة، والبحث، واللغة القانونية، والمذكرات) تابات جوه الشاشة الرئيسية وليست شاشات، وكذلك القائمة الجانبية.

**v44** is the published version. The lists (laws list, definitions, saved, search, legal language, memos) are tabs inside the home screen, not screens, and the side drawer is part of home too.

## المحتوى · Content

- المنشور الآن: ٤٠ إصدارًا (٣٢ قانونًا و٨ معاهدات)، ٥٧٣٧ مادة في ١٣ قسمًا، ٤٢ تعريفًا.

  Published now: 40 instruments (32 laws and 8 treaties), 5,737 articles across 13 sections, 42 definitions.

- قيد الدمج: محتوى قانوني إضافي، وسيُعلَن رقمه عند نشره.

  Being merged: additional legal content, its figure to be announced when it ships.

- بنك الأسئلة: ٤٣٧٥ سؤالًا، معروض في التطبيق في شاشة بنك الأسئلة وفي فهرس البحث، وكل سؤال مربوط بقانونه ورقم مادته.

  Question bank: 4,375 questions, live in the app in the question-bank screen and the search index, each linked to its law and article number.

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
