# ماعت · Maat

مرجع قانوني مصري على أندرويد، عربي بالكامل، مبني ليعمل مع قارئ الشاشة TalkBack. الحساب مطلوب لاستخدام التطبيق، وبعد أول تسجيل دخول يعمل دون إنترنت.

An Egyptian legal reference app for Android. Fully Arabic and right-to-left, built from the first screen to work with the TalkBack screen reader. An account is required to use it, and after the first sign-in it works offline.

[![آخر إصدار متاح](https://img.shields.io/github/v/release/youssefhassan-eg/maat-legal?label=latest)](https://github.com/youssefhassan-eg/maat-legal/releases/latest)
[![الرخصة](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)
[![أندرويد](https://img.shields.io/badge/Android-API%2024%2B-green)]()
[![الاختبارات والبناء](https://github.com/youssefhassan-eg/maat-legal/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/youssefhassan-eg/maat-legal/actions/workflows/android.yml)

[تحميل آخر نسخة](https://github.com/youssefhassan-eg/maat-legal/releases/latest) · [سياسة الخصوصية](PRIVACY_POLICY.md) · [الرخصة](LICENSE)

[Download the latest release](https://github.com/youssefhassan-eg/maat-legal/releases/latest) · [Privacy policy](PRIVACY_POLICY.md) · [License](LICENSE)

---

## حالة الإصدار · Release status

**النسخة المنشورة الآن هي v31**، والوسم `v31` على كوميت البناء نفسه، وفرع `main` يحمل الكود المنشور.

**The published version is v31.** The `v31` tag sits on the commit that built it, and `main` holds the published code.

المحتوى: ٣٢ قانونًا و٥٦٣٠ مادة في اثني عشر قسمًا، مقيسة من ملفات المحتوى في المستودع.

Content: 32 laws and 5,630 articles in twelve sections, counted from the content files in the repository.

ما يوصَف في هذا الملف عن الشاشات والميزات هو ما تحتويه v31، وما لم يُكتمل مذكور صراحةً.

What this file says about screens and features is what v31 contains, and whatever is unfinished is stated plainly.

---

## من يقف وراء المشروع · Who is behind the project

ماعت يطوّره ويشغّله **يوسف حسن**، طالب في كلية الحقوق بجامعة القاهرة. الفكرة الأصلية للتطبيق من سميرة، والتصميم والهيكل البصري والشعار من عملها. الميزات والتطوير والبرمجة وقصة المشروع والتخطيط الهندسي من يوسف. المشروع مستقل وليس تابعًا لجهة ولا لشركة، والتواصل المباشر على **yousefjooa70@gmail.com**.

التطبيق ليس منشورًا على Google Play حتى الآن؛ النسخ تُنزَّل من صفحة الإصدارات وتُثبَّت يدويًا. وفرع `main` يحمل الكود المنشور الآن؛ التفاصيل في قسم الإصدارات.

Maat is developed and run by **Yousef Hassan**, a law student at Cairo University. The original idea for the app came from Samira, and the design, the visual structure and the logo are her work. The features, the development, the programming, the project's story and the engineering plan are Yousef's. The project is independent and not affiliated with any organisation or company; direct contact is **yousefjooa70@gmail.com**.

The app is not on Google Play yet; builds are downloaded from the Releases page and installed manually. The `main` branch holds the code that is published now; details under Releases.

---

## الحساب والبيانات · The account and the data

**الحساب إجباري لاستخدام التطبيق، وهذا مقصود.** لا تُفتح أي شاشة قبل تسجيل الدخول أو إنشاء حساب: شاشة الدخول تغطي التطبيق ولا تُغلق، وتُعاد كلما رجع التطبيق إلى المقدمة. السبب أن عدد المستخدمين يُحصى بعدد الحسابات الموجودة، وهو ما يبيّن كم طالبًا وكم محاميًا يستخدم التطبيق فعلًا.

**An account is required to use the app, and that is deliberate.** No screen opens before signing in or creating an account: the sign-in screen covers the app, cannot be dismissed, and comes back every time the app returns to the foreground. The reason is that the number of users is counted by the number of accounts, which is what shows how many students and how many lawyers actually use the app.

**أوفلاين بعد أول دخول، لا قبله.** أول تسجيل دخول يحتاج إنترنت، لأن الحساب يُنشأ في Firebase Authentication. بعد ذلك تبقى الجلسة محفوظة على الهاتف، فيفتح التطبيق ويُقرأ ويُبحث ويُحفظ ويُكتب دون إنترنت. هذا هو معنى «يعمل دون إنترنت» في هذا الملف.

**Offline after the first sign-in, not before.** The first sign-in needs the internet, because the account is created in Firebase Authentication. After that the session stays on the phone, so the app opens, reads, searches, saves and writes with no internet. That is what "works offline" means in this file.

**ما يُخزَّن عنك بالضبط.** عند إنشاء الحساب تُكتب هذه القيم على مستند المستخدم `users/{uid}` في Cloud Firestore داخل مشروع Firebase الخاص بالتطبيق:

**What is stored about you, exactly.** When the account is created these values are written to the user document `users/{uid}` in Cloud Firestore inside the app's own Firebase project:

| القيمة<br>Value | من أين تجيء<br>Where it comes from |
| --- | --- |
| البريد الإلكتروني<br>Email | خانة البريد في التسجيل، أو حساب جوجل<br>the email field at registration, or the Google account |
| الاسم<br>Name | خانة الاسم في التسجيل<br>the name field at registration |
| النوع: مذكر أو مؤنث<br>Gender: male or female | اختيار في التسجيل، وهو ما يحدد صيغة كل نص موجّه إليك<br>a choice at registration; it sets the wording of every string addressed to you |
| تاريخ الميلاد<br>Birthdate | اختيار في التسجيل<br>a choice at registration |
| كفيف أم مبصر<br>Blind or sighted | اختيار في التسجيل<br>a choice at registration |
| المحافظة والجامعة<br>Governorate and university | اختياران في التسجيل<br>two choices at registration |

كلمة المرور لا يراها التطبيق ولا يحفظها: Firebase Authentication وحدها تديرها. والكلية ليست اختيارًا: تُكتب على المستند بقيمة ثابتة «كلية الحقوق»، لأنها كلية المشروع.

The password is never seen or stored by the app: Firebase Authentication alone handles it. The faculty is not a choice: it is written to the document as the fixed text "كلية الحقوق", the project's own faculty.

**الغرض.** القيم دي تُخزَّن لثلاثة أسباب: إحصاء عدد المستخدمين ومعرفة من يستخدم التطبيق (طلبة ومحامون)، وعرضها في ملفك الشخصي، واختيار صيغة الخطاب (مذكر أو مؤنث) في كل شاشة. لا تُستخدم في إعلانات ولا في تتبّع، ولا تُباع ولا تُشارك مع أي طرف لأغراض تجارية. وإجابات الاختبارات والدرجات تُخزَّن كذلك لأن قسم الدروس يعمل بها.

**The purpose.** These values are stored for three reasons: counting the users and knowing who uses the app (students and lawyers), showing them on your profile, and choosing the form of address (masculine or feminine) on every screen. They are not used for ads or tracking, and are not sold or shared with anyone for commercial purposes. Test answers and grades are stored as well, because the lessons section runs on them.

التفاصيل الكاملة، ومدة الاحتفاظ، وطريقة حذف الحساب في [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

Full details, retention and how to delete the account are in [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

---

## ما ماعت · What Maat is

تطبيق مرجعي للقوانين المصرية. يجمع نصوص التشريعات في مكان واحد بدلًا من تفرّقها بين تطبيقات وملفات ومستندات، ويمكّن المستخدم من الوصول إلى نص المادة ورقمها في وقت قصير، ومن إعداد مذكرة قانونية استنادًا إلى النص ومصدره. موجّه لطلبة الحقوق، للرجوع السريع إلى نص المادة قبل المحاضرة أو الامتحان، وللمحامين، للتحقق من النص ورقم المادة أثناء العمل.

A reference app for Egyptian law. It gathers statute texts in one place instead of scattering them across apps, files and documents, so a reader can reach an article's text and number in seconds and draft a memo from the text and its source. It is built for law students who need an article before a lecture or an exam, and for practising lawyers who need to check the text and number while working.

---

## الشاشات · The screens

هذا القسم يصف الشاشات بوصف نصي، لمن لا يرى الشاشة: ما فيها، وما يفعله المستخدم فيها، وكيف ينتقل منها. الأرقام هي ترتيب البنود وليست عدد الشاشات: بعض البنود تاب داخل الشاشة الرئيسية وليس شاشة مستقلة (الأقسام والقوانين، والتعريفات، والسوابق، والمحفوظات، وقوالب المذكرات، واللغة القانونية)، وبعضها بند واحد يغطي أكثر من شاشة.

This section describes the screens in words, for someone who does not see them: what each holds, what the user does there, and how they move on. The numbers are the order of the items, not the number of screens: some items are tabs inside the home screen rather than separate screens (sections and laws, definitions, precedents, saved, memo templates, legal language), and some items cover more than one screen.

**١. الرئيسية**

بحث في أعلى الشاشة، واختصارات للمكتبة، وبطاقات الأقسام. من هنا يبدأ المستخدم: يبحث مباشرة، أو ينزل إلى القسم الذي يريده.

**1. Home**

Search at the top, library shortcuts, and section cards. This is where a user starts: search straight away, or move down to the section they want.

**٢. أعمل إيه؟**

دليل يوجّه المستخدم إلى ما يحتاجه: سؤال قانوني، أو مذكرة، أو تسجيل. كل وجهة تُفتح من هنا بدل أن يدور المستخدم في التطبيق.

**2. What should I do?**

A guide that routes the user to what they need: a legal question, a memo, or a recording. Each destination opens from here instead of leaving the user to hunt through the app.

**٣. الأقسام والقوانين**

الأقسام الاثنا عشر، والاثنان والثلاثون قانونًا موزّعة عليها، ولكل قانون حالته ومصدره.

**3. Sections and laws**

The twelve sections, with the thirty-two laws spread across them, each law carrying its status and source.

**٤. مواد القانون**

مواد القانون المختار بأرقامها وعناوينها، واختيار مادة يفتحها.

**4. Articles of a law**

The chosen law's articles by number and heading; choosing one opens it.

**٥. المادة**

نص المادة كاملًا، ثم ما يتصل بها: تعريفات المصطلحات الواردة فيها، والسوابق المرتبطة بها، وأزرار الحفظ والمذكرة والمشاركة. الهوامش مفصولة عن النص بعنوان يوضّح أنها ليست منه.

**5. The article screen**

The article's full text, then what connects to it: definitions of the terms it uses, related precedents, and the save, memo and share actions. Footnotes are kept separate from the text under a heading that says they are not part of it.

**٦. التعريفات**

قائمة المصطلحات، ولكل مصطلح شاشة فيها نصه كما ورد في مصدره بالحرف، والمصدر ورقم الصفحة، ورابط المصدر، وملاحظة صريحة إن كان قد قُرئ آليًا ولم يُراجَع بشريًا.

**6. Definitions**

The terms list, and for each term a screen with its text exactly as it appears in the source, the source and page number, a link to the source, and a plain note where a definition was read automatically and not reviewed by a person.

**٧. السوابق القضائية**

قائمة الأحكام، وداخل كل حكم منطوقه كما نُشر، وشرح منفصل عنه، ومصدره ورابطه.

**7. Precedents**

The list of rulings, and inside each one its operative text as published, an explanation kept separate from it, and its source and link.

**٨. الإعدادات**

السمة (الكحلية افتراضيًا، والذهبية اختياريًا)، وحجم الخط، وفحص التحديثات.

**8. Settings**

The theme (navy by default, gold optional), text size, and the update check.

**٩. عن التطبيق**

الاسم، والمصادر، وعدد المواد، والقصة، وإمكانية الوصول.

**9. About**

The name, the sources, the article count, the story, and accessibility.

**١٠. المحفوظات**

المواد المحفوظة، وملاحظاتك، والمذكرات المحفوظة، في مكان واحد.

**10. Saved**

Favourite articles, your own notes, and saved memos, in one place.

**١١. قوالب المذكرات**

قوالب جاهزة، واختيار قالب يفتح المحرر.

**11. Memo templates**

Ready templates; choosing one opens the editor.

**١٢. محرر المذكرة** — *(متاحة)*

كتابة المذكرة وتعديلها وحفظها.

**12. Memo editor** — *(available)*

Writing, editing and saving a memo.

**١٣. التسجيلات** — *(متاحة)*

قائمة المحاضرات المسجّلة، ومدة كل واحدة وحجمها، والتشغيل.

**13. Recordings** — *(available)*

The list of recorded lectures, each one's length and size, and playback.

**١٤. المسجّل** — *(متاحة بتصميم قديم)*

التسجيل نفسه: بدء وإيقاف وحفظ.

**14. Recorder** — *(available, old design)*

The recording itself: start, stop and save.

**١٥. اللغة القانونية وملف الطالب والتكليفات** — *(متاحة)*

قسم الطالب: الدروس والأسئلة، وملفه ودرجاته، والتكليفات المطلوبة منه.

**15. Legal language, student file and assignments** — *(available)*

The student section: lessons and questions, their file and grades, and the assignments required of them.

**١٦. المعلم والإدارة** — *(متاحة)*

ملف المعلم، وطلبات المعلمين، وإدارة الطلاب (إيقاف طالب أو حذف بياناته). ونظام أكواد الطلبة لسه مااتنفذش.

**16. Teacher and admin** — *(available)*

The teacher's profile, teacher requests, and managing students (suspending one or deleting their data). The student code system is not built yet.

**١٧. مشغّل المحاضرة والملف الشخصي والتكليف الجديد** — *(متاحة بتصميم قديم)*

تشغيل المحاضرة المسجّلة، وبيانات الطالب وحالته، وإنشاء تكليف جديد من المعلم.

**17. Lecture player, profile and new assignment** — *(available, old design)*

Playing a recorded lecture, the student's details and status, and a teacher creating a new assignment.

---

## المحتوى · Content

**٣٢ قانونًا و٥٦٣٠ مادة في اثني عشر قسمًا.** الأرقام مقيسة من الـAPK المنشور نفسه.

**32 laws and 5,630 articles in twelve sections.** The figures are measured from the published APK itself.

| القسم<br>Section | القوانين<br>Laws | المواد<br>Articles |
| --- | --- | --- |
| القانون العام<br>Public law | الدستور المصري<br>The Egyptian Constitution | 257 |
| القانون المدني<br>Civil law | القانون المدني<br>The Civil Code | 1095 |
| القانون الجنائي<br>Criminal law | قانون العقوبات، وقانون الإجراءات الجنائية، وقانون الإجراءات الجنائية الجديد 174 لسنة 2025<br>The Penal Code, the Code of Criminal Procedure, and the new Code of Criminal Procedure 174/2025 | 1599 |
| المرافعات والإثبات<br>Procedure and evidence | قانون المرافعات المدنية والتجارية، وقانون الإثبات في المواد المدنية والتجارية<br>The Code of Civil and Commercial Procedure, and the Evidence Code | 682 |
| الأحوال الشخصية<br>Personal status | قانون الأحوال الشخصية، وقانون النفقة، وقانون تنظيم أوضاع وإجراءات التقاضي في مسائل الأحوال الشخصية، والقانون 100 لسنة 1985<br>The Personal Status Code, the Maintenance Code, the Personal Status Litigation Code, and Law 100/1985 | 134 |
| القانون الإداري والمهني<br>Administrative and professional law | قانون المحاماة، وقانون مجلس الدولة، وقانون الأحوال المدنية، وقانون الخدمة المدنية<br>The Advocacy Law, the State Council Law, the Civil Status Law, and the Civil Service Law | 532 |
| قانون العمل<br>Labour law | قانون العمل<br>The Labour Law | 298 |
| القوانين الضريبية<br>Tax law | قانون الضريبة على الدخل، وقانون الإجراءات الضريبية الموحّد، وقانون الضريبة على القيمة المضافة<br>The Income Tax Law, the Unified Tax Procedure Law, and the VAT Law | 359 |
| التعليم العالي<br>Higher education | قانون تنظيم الجامعات، وقانون الجامعات الخاصة والأهلية<br>The Universities Organisation Law, and the Private and National Universities Law | 247 |
| حقوق ذوي الهمم<br>Disability rights | قانون حقوق الأشخاص ذوي الإعاقة ولائحته التنفيذية، ودليل القبول بالجامعات المصرية للطلاب ذوي الإعاقة 2026/2027<br>The Disability Rights Law and its executive regulation, and the 2026/2027 Egyptian university admission guide for students with disabilities | 149 |
| قوانين الاستثمار<br>Investment law | قانون الاستثمار رقم 72 لسنة 2017، وقرار مجلس الوزراء رقم 77 لسنة 2023 بالحافز الاستثماري النقدي (المادة 11 مكررًا من قانون الاستثمار)، وقرار مجلس الوزراء رقم 1 لسنة 2024 بمد مدة تأسيس الشركات والمنشآت، وقرارا رئيس مجلس الوزراء 1203 و2562 لسنة 2024 بتعديل اللائحة التنفيذية لقانون الاستثمار<br>The Investment Law 72/2017, Cabinet Decree 77/2023 on the cash investment incentive (Article 11 bis of the Investment Law), Cabinet Decree 1/2024 extending the period for incorporating companies, and Prime Minister Decrees 1203/2024 and 2562/2024 amending the Investment Law executive regulations | 131 |
| القانون التجاري<br>Commercial law | قانون السجل التجاري رقم 34 لسنة 1976 وتعديلاته، وقانون رقم 120 لسنة 1982 بتنظيم أعمال الوكالة التجارية وبعض أعمال الوساطة، واللائحة التنفيذية للقانون 161 لسنة 1998 بحماية الاقتصاد القومي من الممارسات الضارة في التجارة الدولية (قرار وزير التجارة والتموين 549 لسنة 1998)<br>The Commercial Register Law 34/1976 and its amendments, Law 120/1982 on commercial agency and certain brokerage work, and the executive regulation of Law 161/1998 on protecting the national economy from harmful international trade practices (Minister of Trade and Supply Decree 549/1998) | 147 |

لكل قانون داخل التطبيق سطر حالة تحقق: هل قوبل النص بنسخة رسمية، وكم مادة قوبلت، وما المواد التي لم تُقابل. بعض القوانين منقولة من نسخ ثانوية، والتطبيق يقول ذلك صراحةً في شاشة القانون نفسها ولا يخفيها.

Every law screen states its verification status: whether the text was compared against an official copy, how many articles were compared, and which were not. Some laws are transcribed from secondary copies, and the app says so plainly on the law screen instead of hiding it.

**بنك الأسئلة.** يوجد بنك من ٧٨٧٤ سؤالًا جاهزًا، وربطه بالتطبيق جارٍ. لا يُعرض في التطبيق بعد، ولا يُعتمد رقمًا فعليًا.

**Question bank.** A bank of 7,874 questions is prepared and its integration into the app is in progress. It is not live in the app yet and is not to be read as a working figure.

النصوص التشريعية ليست استشارة قانونية، والمرجع دائمًا هو النص الرسمي المنشور في الجريدة الرسمية.

Legislative texts are not legal advice; the Official Gazette remains the reference.

---

## الميزات · Features

**بحث ذكي يعمل دون إنترنت**

يقبل السؤال بالعامية أو بالفصحى، ويعيد المادة نفسها لا قائمة عناوين، ويقرأ مترادفات قانونية من ملف داخل التطبيق، ويقبل رقم المادة، ويدعم البحث بالصوت مع تعرّف على الكلام داخل الجهاز.

**Search that works offline**

It accepts a question in colloquial or formal Arabic and returns the article itself rather than a list of headings, reads legal synonyms from a file inside the app, accepts an article number, and supports voice search with speech recognised on the device.

**المحفوظات والملاحظات**

حفظ المواد، وكتابة ملاحظة شخصية على المادة، والرجوع إليها. وإن اختفت مادة محفوظة من المحتوى الحالي، يقول التطبيق ذلك ولا يحذفها بصمت.

**Saved articles and notes**

Save an article, write a private note on it, and come back to it. If a saved article disappears from the current content, the app says so instead of deleting it silently.

**المذكرات**

قوالب جاهزة تُفتح في محرر، وتُكتب وتُعدَّل وتُحفظ.

**Memos**

Ready templates that open in an editor, then written, edited and saved.

**التعريفات**

٤٢ مصطلحًا، كل واحد بنصه ومصدره، مع تمييز صريح لما قُرئ آليًا.

**Definitions**

42 terms, each with its text and source, with an explicit mark where a definition was read automatically.

**السوابق القضائية**

الأحكام بمنطوقها كما نُشر، وبشرح منفصل عنه، وبمصدرها.

**Precedents**

Rulings with their operative text as published, an explanation kept separate, and their source.

**الصوت**

تسجيل محاضرة على الجهاز، وقائمة تسجيلات، ومشغّل، وتنقية للصوت بعد التسجيل. الصوت لا يخرج من الهاتف.

**Audio**

Recording a lecture on the device, a recordings list, a player, and voice cleanup after recording. The audio never leaves the phone.

**التكليفات وملف الطالب**

المعلم يكلّف دروسًا أو مواد بموعد أخير، والطالب يرى المطلوب وحالته ودرجاته.

**Assignments and the student file**

The teacher assigns lessons or articles with a due date; a student sees what is required, its state, and their grades.

**السمة وحجم الخط**

الكحلية افتراضيًا والذهبية اختياريًا، وحجم خط يصل إلى ضعف حجم خط الهاتف.

**Theme and text size**

Navy by default and gold as an option, with text up to twice the phone's own size.

**تحديث داخلي**

التطبيق يقرأ آخر إصدار من صفحة Releases ويقارنه بنسخته، وينزّل الـAPK ويثبّته.

**In-app updates**

The app reads the latest release from the Releases page, compares it with its own version, downloads the APK and installs it.

---

## إمكانية الوصول · Accessibility

- لكل عنصر تحكّم وصف منطوق، ولكل صورة وصف نصي، ولا شيء يعتمد على اللون وحده.

  Every control has a spoken description and every image a text description; nothing relies on colour alone.

- ترتيب التركيز يتبع ترتيب القراءة، والرجوع من الشاشة بسهم الشريط العلوي وحده، فلا يوجد زرّان للرجوع في شاشة واحدة.

  Focus order follows reading order, and each screen has exactly one way back: the top bar's arrow, never two.

- مساحة اللمس ٥٦dp على الأقل، والنص يتّسع حتى ضعف حجم خط الهاتف دون قطع.

  Touch targets are at least 56dp, and text expands to twice the phone's own size without clipping.

- نتيجة الحفظ أو النسخ تُنطق عند حدوثها بدل أن تُترك للتخمين.

  The result of a save or a copy is announced rather than left to guesswork.

- التطبيق يعمل بلا صور إلزامية، ولا معلومة تُنقل بالشكل وحده.

  The app works with no mandatory images and no information carried by appearance alone.

---

## التقنيات · Tech stack

- Kotlin؛ الشاشات الأقدم XML مع ViewBinding، والشاشات الجديدة تُرسم بـ Jetpack Compose.

  Kotlin; the older screens are XML with ViewBinding and the newer ones are drawn in Jetpack Compose.

- SQLite عبر `SQLiteOpenHelper`، والمحتوى يُقرأ من ملفات JSON داخل `assets` ويُفهرَس محليًا.

  SQLite through `SQLiteOpenHelper`; content is read from JSON files in `assets` and indexed locally.

- تعرّف صوتي داخل الجهاز بنموذج sherpa-onnx، وتنقية صوت بنموذج ONNX، كلاهما مضمَّن في التطبيق.

  On-device speech recognition with a sherpa-onnx model and voice cleanup with an ONNX model, both shipped inside the app.

- Firebase Authentication وCloud Firestore وCloud Messaging: للدخول في التطبيق كله، وقسم الطالب، والإشعارات.

  Firebase Authentication, Cloud Firestore and Cloud Messaging: sign-in for the whole app, the student section, and notifications.

- Firebase App Check: بيتثبت بتوكن ديبج في بناء الـdebug بس، ونسخة الإصدار مابتثبتش أي مزوّد ومابتشيلش أي توكن. البناء على GitHub Actions بيرفض النشر لو لقى توكن ديبج داخل الـAPK.

  Firebase App Check: installed with a debug token in debug builds only; a release build installs no provider and carries no token. The GitHub Actions build refuses to publish if it finds a debug token inside the APK.

- `minSdk 24`، و`compileSdk` و`targetSdk 36`.

  `minSdk 24`, `compileSdk` and `targetSdk 36`.

- البناء على GitHub Actions (JDK 17، Gradle 8.11.1) مع كل دفع إلى `main`.

  CI runs on GitHub Actions with JDK 17 and Gradle 8.11.1 on every push to `main`.

---

## البناء من المصدر · Building from source

المتطلبات: JDK 17، وAndroid SDK 36، وGradle 8.11.1 أو `./gradlew`.

Requirements: JDK 17, Android SDK 36, Gradle 8.11.1 or `./gradlew`.

```bash
./gradlew assembleDebug
```

الناتج: `app/build/outputs/apk/debug/app-debug.apk`

Output: `app/build/outputs/apk/debug/app-debug.apk`

الاختبارات تُشغَّل على GitHub Actions مع كل دفع إلى `main`: أكثر من ٣٤٠ اختبارًا في أكثر من ٦٠ ملفًا، ومعظمها يشغّل شاشة حقيقية على Robolectric.

Tests run on GitHub Actions on every push to `main`: more than 340 tests across more than 60 files, most of them driving a real screen under Robolectric.

ملف `app/google-services.json` غير مرفوع في المستودع لأنه إعداد عميل Firebase. لبناء قسم الطالب محليًا، ضع ملفك الخاص للباقة `com.maat.legal`. البناء في GitHub Actions يأخذ الملف من السرّ `GOOGLE_SERVICES_JSON_BASE64`. وبدونه يفشل البناء في خطوة `assembleDebug`، لأن إضافة `com.google.gms.google-services` تحتاجه، فلا تعطّل هذا السرّ في المستودع.

`app/google-services.json` is not committed because it is Firebase client configuration. To build the student section locally, add your own file for the package `com.maat.legal`. CI reads it from the `GOOGLE_SERVICES_JSON_BASE64` secret. Without it the build fails at `assembleDebug`, because the `com.google.gms.google-services` plugin needs the file, so do not disable that secret in the repository.

---

## الإصدارات · Releases

كل نسخة تُبنى وتُنشر من صفحة [Releases](https://github.com/youssefhassan-eg/maat-legal/releases): وسم مثل `v26`، وعنوان النسخة فيه رقمها، ومعه ملف `maat-v26.apk`. التطبيق يقرأ `releases/latest` ويقارن الوسم برقم نسخته، وينزّل أول ملف ينتهي بـ `.apk`، فما يُنشر هو ما يصل للمستخدم.

Each version is built and published from the [Releases](https://github.com/youssefhassan-eg/maat-legal/releases) page: a tag such as `v26`, a title carrying the version number, and an asset `maat-v26.apk`. The app reads `releases/latest`, compares the tag with its own version and downloads the first `.apk` asset, so what is published is what users receive.

خطوات النشر في [PUBLISH.md](PUBLISH.md).

Publishing steps are in [PUBLISH.md](PUBLISH.md).

**القاعدة من `v30` ورايح:** تاج واحد لكل إصدار على كوميت البناء نفسه، ومع كل إصدار ملف `maat-vNN.apk` وسيرة تحقّق `sha256`. الوسوم اللي قبل `v30` تاريخية: بعضها بيشاور على كود نسخة تانية، وملف الـAPK المرفق بكل إصدار قديم هو البناء الحقيقي لتلك النسخة. النسخة المنشورة الآن هي `v31`.

**From `v30` on:** one tag per release, on the commit that built it, with a `maat-vNN.apk` asset and its `sha256` checksum. Tags before `v30` are historical: some point at another version's code, and the APK attached to each old release is the real build of that version. The version published now is `v31`.

---

## الخصوصية · Privacy

التطبيق لا يجمع بيانات لأغراض تجارية ولا يتتبّع ولا يعرض إعلانات، ولا يطلب إذن الموقع ولا الكاميرا ولا جهات الاتصال. الحساب إجباري لاستخدام التطبيق كله، لا لقسم الطالب وحده، ويُحفظ فيه البريد والاسم والنوع وتاريخ الميلاد وكفيف أو مبصر والمحافظة والجامعة، مع الإجابات والدرجات. اللي يُخزَّن بالتفصيل، والغرض من كل قيمة، ومدة الاحتفاظ، وطريقة حذف الحساب في [PRIVACY_POLICY.md](PRIVACY_POLICY.md) وفي قسم «الحساب والبيانات» أعلاه.

The app collects no data for commercial purposes, tracks nothing and shows no ads, and asks for no location, camera or contacts permission. An account is required for the whole app, not only the student section, and it holds the email, name, gender, birthdate, blind or sighted, governorate and university, with answers and grades. What is stored in detail, the purpose of each value, retention, and how to delete the account are in [PRIVACY_POLICY.md](PRIVACY_POLICY.md) and in "The account and the data" above.

---

## الرخصة والاعتمادات · License and credits

Apache-2.0؛ راجع [LICENSE](LICENSE) و[NOTICE](NOTICE). اسم «ماعت» وشعار الريشة يخصّان صاحب المشروع ولا تغطيهما الرخصة.

Apache-2.0; see [LICENSE](LICENSE) and [NOTICE](NOTICE). The name "ماعت" / "Maat" and the feather logo belong to the project owner and are not covered by the license.

الفكرة الأصلية للتطبيق من سميرة، والتصميم والهيكل البصري والشعار من عملها. الميزات والتطوير والبرمجة وقصة المشروع والتخطيط الهندسي من يوسف حسن.

The original idea for the app came from Samira, and the design, the visual structure and the logo are her work. The features, the development, the programming, the project's story and the engineering plan are Yousef Hassan's.

---

## تصحيحات · Corrections

في تطبيق قانوني، الخطأ في نص مادة أو في رقمها أسوأ من أي عيب آخر. لو لقيت مادة ناقصة أو رقمًا في غير موضعه أو نصًا لا يطابق الأصل، أرسلها إلى yousefjooa70@gmail.com مع اسم القانون ورقم المادة، وستُصحَّح وتُذكر في الإصدار التالي.

In a legal app, a wrong article text or number is worse than any other defect. If an article is missing, a number is in the wrong place, or a text does not match the original, write to yousefjooa70@gmail.com with the law and article number; it will be corrected and noted in the next release.

---

## هيكل المشروع · Project layout

```
app/src/main/java/com/maat/legal/
  data/        local database and content loading
  lessons/     lessons, exams and submission
  model/       data models
  record/      audio recording and cleanup
  ui/          screens
  ui/compose/  newer screens drawn in Compose
  update/      update check
  util/        themes, text size, accessibility
app/src/main/assets/
  laws/        law texts (JSON)
  definitions/ definitions and their sources
  lessons/     lessons and question banks
  cases/       precedents
  sources/     content sources
  wtd/         "what should I do" cases
  memos/       memo templates
  search/      search synonyms
  denoise/     voice cleanup model
.github/workflows/android.yml     APK build on every push
```

| المجلد<br>Folder | الغرض<br>Purpose |
| --- | --- |
| `data/` | قاعدة البيانات المحلية وتحميل المحتوى<br>local database and content loading |
| `lessons/` | الدروس والاختبارات والإرسال إلى Firebase<br>lessons, exams and submission |
| `model/` | نماذج البيانات<br>data models |
| `record/` | التسجيل الصوتي وتنقيته<br>audio recording and cleanup |
| `ai/` | المساعد وApp Check<br>the assistant and App Check |
| `ui/` | الشاشات<br>screens |
| `ui/compose/` | الشاشات الجديدة المرسومة بـ Compose<br>newer screens drawn in Compose |
| `update/` | فحص التحديثات<br>update check |
| `util/` | السمات وحجم الخط وإمكانية الوصول<br>themes, text size, accessibility |
| `assets/laws/` | نصوص القوانين بصيغة JSON<br>law texts |
| `assets/definitions/` | التعريفات ومصادرها<br>definitions and their sources |
| `assets/lessons/` | الدروس وبنوك الأسئلة<br>lessons and question banks |
| `assets/cases/` | السوابق<br>precedents |
| `assets/memos/` | صيغ المذكرات<br>memo templates |
| `assets/search/` | المترادفات للبحث الذكي<br>search synonyms |
| `assets/sources/` | مصادر المحتوى داخل التطبيق<br>content sources shipped in the app |
| `assets/wtd/` | ملف «أعمل إيه؟»<br>the "what should I do" file |
| `assets/denoise/` | نموذج تنقية الصوت<br>voice cleanup model |

| الملف<br>File | الغرض<br>Purpose |
| --- | --- |
| `PRIVACY_POLICY.md` | سياسة الخصوصية<br>privacy policy |
| `PUBLISH.md` | خطوات النشر وبناء الإصدارات<br>publishing and release steps |
| `progress_tracker.md` | حالة المشروع وما هو قادم<br>project status and what comes next |
| `NOTICE` | الإسناد وحدود الرخصة<br>attribution and license limits |
| `CONTENT_SOURCES.md` | مصادر المحتوى وحالة التحقق من كل قانون<br>content sources and verification status per law |
