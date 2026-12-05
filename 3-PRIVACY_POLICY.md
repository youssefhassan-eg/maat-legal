# سياسة الخصوصية · Privacy Policy

**التطبيق · App:** ماعت · Maat — `com.maat.legal`
**آخر تحديث · Last updated:** ٥ ديسمبر ٢٠٢٦ · 5 December 2026
**تاريخ السريان · Effective:** ٥ ديسمبر ٢٠٢٦ · 5 December 2026

---

## باختصار · In short

ماعت لا يجمع بيانات عنك ولا يتتبّعك ولا يعرض إعلانات. تقرأ القوانين وتبحث وتحفظ وتكتب مذكرات دون حساب ودون إنترنت. الشيء الوحيد الذي يُرسَل إلى خارج هاتفك هو ما تكتبه في قسم «اللغة القانونية»، لأن هذا القسم يحتاج حساب طالب لتحفظ درجاتك وتستأنف درسك من أي جهاز.

Maat collects nothing about you, tracks nothing, and shows no ads. Reading, searching, saving and writing memos work with no account and no internet. The only thing that leaves your phone is what you write in the Legal Language section, because that section needs a student account so your grades are kept and your lesson can be resumed on another device.

---

## من نحن · Who we are

ماعت تطبيق مرجعي للقوانين المصرية، يطوّره ويشغّله صاحب المشروع: يوسف حسن. للتواصل بشأن الخصوصية أو لطلب حذف بياناتك: **yousefjooa70@gmail.com**. تنطبق هذه السياسة على تطبيق ماعت بكل نسخة تُنزَّل من صفحة الإصدارات في GitHub، وعلى أي نسخة تُنشر في متجر تطبيقات لاحقًا.

Maat is a reference app for Egyptian law, developed and run by the project owner, Yousef Hassan. Privacy questions and deletion requests: **yousefjooa70@gmail.com**. This policy covers every build downloaded from the project's GitHub Releases page, and any build published to an app store later.

---

## ما لا نجمعه · What we do not collect

- لا نجمع بيانات موقعك ولا نطلب إذن الموقع أصلًا. · No location data, and the app never requests the permission.
- لا نقرأ جهات اتصالك ولا صورك ولا ملفاتك ولا رسائلك. · No contacts, photos, files or messages.
- لا نستخدم أدوات تحليلات ولا تتبّع سلوك ولا معرّفات إعلانية. · No analytics, no behavioural tracking, no advertising identifiers.
- لا نعرض إعلانات، ولا توجد في التطبيق أي حزمة إعلانات. إذا أُضيفت إعلانات مستقبلًا فسيُحدَّث هذا الملف قبل الإصدار الذي يحتويها، وسيُذكر نوع البيانات التي تجمعها شبكة الإعلانات. · No ads and no ad SDK in the app. If ads are ever added, this file will be updated before the release that contains them and will name what the ad network collects.
- لا نبيع بيانات ولا نشاركها مع أطراف ثالثة لأغراض تسويقية. · No selling or sharing of data with third parties for marketing.

---

## ما يُجمَع، ولماذا · What is collected, and why

**١) المحتوى على هاتفك · Content on your phone.** القوانين والمواد والمحفوظات والمذكرات تُخزَّن في قاعدة بيانات محلية داخل التطبيق، ولا تُرسَل إلى أي جهة. حذف التطبيق أو مسح بياناته يحذفها نهائيًا. التطبيق يمنع النسخ الاحتياطي التلقائي لبياناته إلى حساب جوجل (`allowBackup=false`).
Laws, articles, saved articles and memos live in a local database inside the app and are never sent anywhere. Uninstalling or clearing the app's data deletes them. Android backup is disabled (`allowBackup=false`).

**٢) حساب الطالب، في قسم «اللغة القانونية» وحده · Student account, in the Legal Language section only.**

| البيانات · Data | الغرض · Purpose |
| --- | --- |
| البريد الإلكتروني · Email address | تعريف الحساب وتسجيل الدخول واستعادة الوصول · identifying the account, signing in, recovering access |
| كلمة المرور · Password | تُديرها خدمة Firebase Authentication وتُخزَّن مشفّرة عندها؛ التطبيق لا يراها ولا يحفظها · handled and stored encrypted by Firebase Authentication; the app never sees or stores it |
| إجابات الاختبارات · Multiple-choice and true/false answers | حساب الدرجة وحفظ التقدّم · scoring and progress |
| نص الإجابة المقالية · Essay text | تصحيحها وإضافة ملاحظات المدرّس · grading and teacher feedback |
| الدرجة والملاحظات · Grade and feedback | عرض النتيجة ومراجعة التقدّم · showing results and progress |

كل ما سبق يُخزَّن في Google Cloud Firestore داخل مشروع Firebase الخاص بالتطبيق. · All of it is stored in Google Cloud Firestore in the app's own Firebase project.

**٣) من يطّلع على إجاباتك · Who can read your answers.** صاحب المشروع، بصفتِه مدرّس المحتوى، يستطيع الاطلاع على الإجابات والدرجات لتصحيح المقالي ومراجعة جودة الأسئلة. لا يطّلع عليها غيره، ولا تُستخدم لغير التصحيح والتقييم.
The project owner, as the content's teacher, can read submissions and grades to grade essays and review question quality. Nobody else can, and they are used for nothing else.

**٤) البحث الصوتي، إن استخدمته · Voice search, if you use it.** زرّ البحث بالصوت يستعين بمحرّك التعرّف على الكلام الموجود في هاتفك. قد يرسل ذلك المحرّك الصوت إلى مزوّد خدمته (غالبًا Google) وفق سياسته هو. ماعت لا يسجّل الصوت ولا يحفظه ولا يرسله إلى خادم خاص به، والنص الناتج يُستخدم في البحث داخل جهازك فقط.
The voice button uses your phone's own speech recogniser, which may send audio to its provider (usually Google) under that provider's policy. Maat does not record, keep or upload your audio, and the recognised text is used for a search on your device.

**٥) التحقق من التحديثات · Update check.** عند فتح شاشة التحديث أو طلب فحصها، يتصل التطبيق بخوادم GitHub (`api.github.com`) لقراءة رقم آخر إصدار. هذا الطلب لا يحمل بيانات عنك سوى ما يرسله أي طلب شبكة عادي، مثل عنوان IP، إلى GitHub، ويخضع لسياسة خصوصية GitHub.
When the app checks for updates it reads the latest release from GitHub (`api.github.com`). That request carries nothing about you beyond what any network request carries, such as your IP address, and is subject to GitHub's privacy policy.

---

## أذونات التطبيق ولماذا · Permissions and why

| الإذن · Permission | السبب · Why |
| --- | --- |
| `INTERNET` | الدروس والحساب، وفحص التحديثات · accounts, lessons and update checks |
| `ACCESS_NETWORK_STATE` | معرفة وجود اتصال قبل محاولة الشبكة · knowing whether there is a connection |
| `REQUEST_INSTALL_PACKAGES` | تثبيت نسخة جديدة نزّلها المستخدم بنفسه من داخل التطبيق · installing a new version the user downloaded from inside the app |

لا يطلب التطبيق أي إذن للوصول إلى الموقع أو الكاميرا أو الميكروفون أو جهات الاتصال أو التخزين. الإدخال الصوتي يعمل عبر واجهة النظام التي تطلب إذن الميكروفون بنفسها لحظة الاستخدام.
No location, camera, microphone, contacts or storage permissions are requested. Voice input goes through the system interface, which asks for the microphone at the moment of use.

---

## أين تُعالَج البيانات · Where data is processed

يُستخدم Firebase من Google (Authentication وCloud Firestore) لتشغيل الحساب والدروس. تُنقل البيانات عبر اتصال مشفّر (HTTPS)، وتُخزَّن على خوادم Google وفق شروطها وسياسة خصوصيتها: <https://firebase.google.com/support/privacy>. Google هنا معالج بيانات يعمل لحساب مشروع التطبيق، وليست جهة نشارك معها البيانات لأغراضها التجارية.

Firebase (Authentication and Cloud Firestore) by Google runs the account and lessons. Data travels over HTTPS and is stored on Google's servers under Google's terms and privacy policy: <https://firebase.google.com/support/privacy>. Google acts as a data processor for the app's project, not as a party we share data with for its own purposes.

---

## مدة الاحتفاظ والحذف · Retention and deletion

- تُحفظ بيانات الحساب والإجابات ما دام الحساب قائمًا. · Account data and submissions are kept while the account exists.
- لحذف حسابك وكل ما يتصل به من إجابات ودرجات، أرسل من البريد المسجَّل في الحساب إلى **yousefjooa70@gmail.com** بعنوان «حذف حساب ماعت». يُنفَّذ الحذف خلال ٣٠ يومًا على الأكثر، ويشمل حساب المصادقة ووثائق الإجابات، ويُبلَّغ صاحب الطلب عند التنفيذ. · To delete your account and everything attached to it, email **yousefjooa70@gmail.com** from the address registered on the account with the subject "delete my Maat account". Deletion is completed within 30 days, covers the authentication account and the submission documents, and you are told when it is done.
- الحذف نهائي ولا يمكن التراجع عنه. من أراد الاحتفاظ بدرجاته فعليه تسجيلها قبل الطلب. · Deletion is permanent and cannot be undone; save any grades you want to keep first.
- ما تحفظه داخل التطبيق على هاتفك يخصّك وحدك: حذف التطبيق يزيله. · Content you keep on your phone is yours: uninstalling the app removes it.

---

## الأطفال · Children

ماعت موجّه لطلبة الجامعات والمحامين، وليس للأطفال دون ١٣ عامًا، ولا نجمع بياناتهم عن قصد. من كان دون ١٨ عامًا فليستخدم قسم الدروس بحسابٍ بعلم وليّ أمره. لو وصلتنا بيانات طفل دون ١٣ عامًا سنحذفها عند العلم بها.

Maat is aimed at university students and lawyers, not at children under 13, and we do not knowingly collect their data. Anyone under 18 should use the lessons section with a guardian's knowledge. If we learn we hold data of a child under 13, we delete it.

---

## الأمان · Security

الاتصال بخوادم Firebase مشفّر، والوصول إلى بيانات كل طالب مقيّد بحسابه وبقواعد أمان الخدمة. لا يوجد في الكود أي مفتاح سري أو كلمة مرور، وإعداد عميل Firebase وحده لا يمنح وصولًا إلى بيانات غيره. مع ذلك، لا يوجد نظام بلا مخاطر؛ من لاحظ سلوكًا مريبًا فليبلغ على البريد أعلاه.

Traffic to Firebase is encrypted, each student's data is restricted to their own account by the service's access rules, and no secret key or password exists in the code; Firebase client configuration alone grants no access to anyone else's data. No system is risk-free; report anything suspicious to the address above.

---

## تغييرات على هذه السياسة · Changes

أي تغيير جوهري يُذكر في ملاحظات الإصدار الذي يسبقه، ويُحدَّث تاريخ آخر تعديل في أعلى هذا الملف. الاستمرار في استخدام التطبيق بعد التغيير يعني الموافقة على النسخة المحدَّثة.

Any material change is noted in the release notes of the release that precedes it, and the date at the top of this file is updated. Continuing to use the app after a change means accepting the updated policy.

---

## التواصل · Contact

**yousefjooa70@gmail.com** — للخصوصية، ولحذف الحساب، وللإبلاغ عن خطأ في نص قانوني. · privacy, account deletion, and reports of errors in a legal text.
