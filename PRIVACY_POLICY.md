# سياسة الخصوصية · Privacy Policy

**التطبيق · App:** ماعت · Maat — `com.maat.legal`
**آخر تحديث · Last updated:** ١١ ديسمبر ٢٠٢٦ · 11 December 2026
**تاريخ السريان · Effective:** ٥ ديسمبر ٢٠٢٦ · 5 December 2026

---

## باختصار · In short

ماعت لا يجمع بيانات عنك لأغراض تجارية، ولا يتتبّعك، ولا يعرض إعلانات. الحساب مطلوب لاستخدام التطبيق: وجود الحساب هو ما يُحصى في إحصاء عدد المستخدمين، وهو ما يحفظ تقدّمك ودرجاتك ويسمح باستئناف الدرس من جهاز آخر. بعد تسجيل الدخول تقرأ القوانين وتبحث وتحفظ وتكتب مذكرات حتى بدون إنترنت. التسجيلات اللي بتعملها بتفضل على هاتفك لحد ما تنشرها كمحاضرة بنفسك. صوت المكالمة بيروح للطرف اللي بتكلمه، ولو الاتصال المباشر بين الجهازين مش ممكن، ممكن يعدّي على سيرفر ترحيل. والبحث بالصوت بيستخدم خدمة التعرّف على الكلام اللي في النظام، مش نموذج جوه التطبيق.

Maat does not collect data about you for commercial purposes, does not track you, and shows no ads. An account is required to use the app: having an account is what is counted in the user total, and it keeps your progress and grades and lets you resume a lesson on another device. After signing in you can read the laws, search, save and write memos even with no internet. Recordings you make stay on your phone until you publish one as a lecture yourself. In a call, your voice goes to the person you are talking to, and when a direct connection between the two phones is not possible it can pass through a relay server. Voice search uses the system's speech recognition service, not a model inside the app.

---

## إيه اللي بيخرج من الموبايل · What leaves your phone

الجدول ده كل حاجة بتطلع من هاتفك، وفين بتروح، وإمتى.

Every thing that leaves your phone, where it goes, and when.

| اللي بيخرج<br>What leaves | فين بيروح<br>Where it goes | إمتى<br>When |
| --- | --- | --- |
| سؤال المساعد، ومعاه توكن حسابك<br>Your question to the assistant, with your account token | Cloudflare Worker بتاع المشروع، وبيبعته لـGemini من جوجل<br>the project's Cloudflare Worker, which sends it to Google's Gemini | لما تسأل المساعد<br>when you ask the assistant |
| صوتك في المكالمة، ومعرّف الطرف التاني<br>Your voice in a call, and the other party's identifier | الطرف التاني مباشرة، أو سيرفر ترحيل TURN من مزوّد خارجي لو الاتصال المباشر فشل<br>the other party directly, or a third-party TURN relay when a direct connection fails | وقت المكالمة<br>during the call |
| صوتك في البحث الصوتي<br>Your voice in voice search | خدمة التعرّف على الكلام اللي في النظام، وغالبًا جوجل<br>the system's speech recognition service, usually Google | لما تدوس المايك<br>when you tap the microphone |
| تقرير الخطأ أو تشخيص المكالمة: نوع الغلط ونصه، ومعرّف حسابك، وطراز الجهاز وإصدار أندرويد، ووقت الحدوث<br>An error report or call diagnostic: the error type and text, your account id, the device model and Android version, and when it happened | Firestore في مشروع Firebase بتاع التطبيق<br>Firestore in the app's Firebase project | لما تبعت تقرير خطأ<br>when you send an error report |
| حسابك، وإجاباتك، ورسائلك، وصوت المحاضرة اللي تنشرها<br>Your account, your answers, your messages, and the audio of a lecture you publish | Firestore في مشروع Firebase بتاع التطبيق<br>Firestore in the app's Firebase project | وقت التسجيل أو الإرسال أو النشر<br>when you record, send or publish |

فحص التحديث وتنزيل نموذج تنقية الصوت بيطلبوا من GitHub، والطلب مابياخدش أي بيانات عنك غير اللي أي طلب شبكة بياخده زي عنوان IP.

The update check and the download of the denoise model ask GitHub, and the request carries nothing about you beyond what any network request carries, such as an IP address.

---

## من نحن · Who we are

ماعت تطبيق مرجعي للقوانين المصرية، يطوّره ويشغّله صاحب المشروع: يوسف حسن. للتواصل بشأن الخصوصية أو لطلب حذف بياناتك: **yousefjooa70@gmail.com**. تنطبق هذه السياسة على تطبيق ماعت بكل نسخة تُنزَّل من صفحة الإصدارات في GitHub، وعلى أي نسخة تُنشر في متجر تطبيقات لاحقًا.

Maat is a reference app for Egyptian law, developed and run by the project owner, Yousef Hassan. Privacy questions and deletion requests: **yousefjooa70@gmail.com**. This policy covers every build downloaded from the project's GitHub Releases page, and any build published to an app store later.

---

## الإعلانات والتحليلات · Ads and analytics

**لا إعلانات.** لا توجد في التطبيق أي حزمة إعلانات: لا AdMob ولا غيرها، ولا يأخذ التطبيق إذن معرّف الإعلان (`AD_ID`). تحقّقنا من ذلك في ملف APK المنشور نفسه، لا في الكود المصدري فقط. ولو أُضيفت إعلانات مستقبلًا، فسيُحدَّث هذا الملف قبل الإصدار الذي يحتويها، وسيُذكر فيه نوع البيانات التي تجمعها شبكة الإعلانات والجهة التي تجمعها.

**لا تحليلات سلوكية.** لا يوجد في التطبيق Firebase Analytics ولا أي أداة تحليلات أو تتبّع، ولا معرّفات إعلانية، ولا بيع بيانات ولا مشاركتها مع أطراف ثالثة لأغراض تسويقية.

**No ads.** The app contains no advertising SDK of any kind (no AdMob or others) and does not request the advertising ID permission (`AD_ID`). This was verified against the published APK itself, not only the source code. If ads are ever added, this file will be updated before the release that contains them and will name what the ad network collects and who collects it.

**No behavioural analytics.** There is no Firebase Analytics, no other analytics or tracking tool, no advertising identifiers, and no selling or sharing of data with third parties for marketing.

---

## ما لا نجمعه · What we do not collect

- لا نجمع بيانات موقعك ولا نطلب إذن الموقع أصلًا.

  No location data, and the app never requests the location permission.
- لا نقرأ جهات اتصالك ولا صورك ولا ملفاتك ولا رسائلك.

  No contacts, photos, files or messages.
- مش بنرفع التسجيلات اللي بتعملها، ومفيش صوت بيوصل خادم من عندنا غير في الحالات اللي في الجدول فوق: مكالمة، أو بحث بالصوت، أو محاضرة تنشرها بنفسك. والنصوص التي تكتبها تبقى على هاتفك، إلا ما ترسله بنفسك: إجاباتك وواجباتك في قسم الدروس، والرسائل التي ترسلها إلى مدرّس من داخل التطبيق، وبيانات حسابك (الاسم والبريد والنوع وتاريخ الميلاد وكفيف أم مبصر والمحافظة والجامعة).

  Recordings you make are never uploaded, and no audio reaches a server of ours except in the cases in the table above: a call, a voice search, or a lecture you publish yourself. Text you type stays on your phone, except what you send yourself: your answers and assignments in the lessons section, messages you send to a teacher inside the app, and your account details (name, email, gender, birthdate, blind or sighted, governorate and university).
- لا نبيع بيانات ولا نشاركها مع أطراف ثالثة لأغراض تسويقية.

  No selling or sharing of data with third parties for marketing.

---

## ما يُجمَع، ولماذا · What is collected, and why

**١) المحتوى على هاتفك**

القوانين والمواد والتعريفات والمحفوظات والمذكرات والملاحظات والتسجيلات الصوتية تُخزَّن داخل التطبيق على الجهاز، ولا تُرسَل إلى أي جهة. حذف التطبيق أو مسح بياناته يحذفها نهائيًا. التطبيق يمنع النسخ الاحتياطي التلقائي لبياناته إلى حساب جوجل (`allowBackup=false`).

**1) Content on your phone**

Laws, articles, definitions, saved articles, memos, notes and audio recordings are stored inside the app on the device and are never sent anywhere. Uninstalling or clearing the app's data deletes them. Android backup is disabled (`allowBackup=false`).

**٢) حساب المستخدم**

**2) User account**

| البيانات<br>Data | الغرض<br>Purpose |
| --- | --- |
| البريد الإلكتروني<br>Email address | تعريف الحساب وتسجيل الدخول واستعادة الوصول<br>identifying the account, signing in, recovering access |
| كلمة المرور<br>Password | تُديرها خدمة Firebase Authentication وتُخزَّن مشفّرة عندها؛ التطبيق لا يراها ولا يحفظها<br>handled and stored encrypted by Firebase Authentication; the app never sees or stores it |
| الاسم إن كتبته<br>Name, if you enter one | عرضه في ملفك الشخصي<br>showing it on your profile |
| النوع: مذكر أو مؤنث<br>Gender: male or female | صيغة الخطاب في كل نص موجّه إليك، وإحصاء عدد الطلبة والمحامين<br>the form of address in every string shown to you, and counting students and lawyers |
| تاريخ الميلاد<br>Birthdate | يُعرض في ملفك الشخصي، وهو جزء من بيانات الحساب<br>shown on your profile; part of the account details |
| كفيف أم مبصر<br>Blind or sighted | يُعرض في ملفك الشخصي<br>shown on your profile |
| المحافظة والجامعة<br>Governorate and university | تظهر في ملف الطالب عند المدرّس<br>shown in the student file a teacher sees |
| الكلية<br>Faculty | نص ثابت «كلية الحقوق» يُكتب مع الجامعة، ويظهر في ملف الطالب<br>the fixed text "كلية الحقوق", written with the university and shown in the student file |
| إجابات الاختبارات<br>Multiple-choice and true/false answers | حساب الدرجة وحفظ التقدّم<br>scoring and progress |
| نص الإجابة المقالية<br>Essay text | تصحيحها وإضافة ملاحظات المدرّس<br>grading and teacher feedback |
| الدرجة والملاحظات<br>Grade and feedback | عرض النتيجة ومراجعة التقدّم<br>showing results and progress |
| الرسائل التي ترسلها<br>Messages you send | توصيل سؤالك إلى المدرّس وردّه عليك<br>carrying your question to a teacher and their reply |

يُحصى وجود الحساب نفسه في عدد المستخدمين، وهذا هو سبب اشتراطه لاستخدام التطبيق.

Having an account is itself counted in the user total, which is why it is required to use the app.

كل ما سبق يُخزَّن في Google Cloud Firestore داخل مشروع Firebase الخاص بالتطبيق.

All of it is stored in Google Cloud Firestore in the app's own Firebase project.

**٣) من يطّلع على إجاباتك**

صاحب المشروع، بصفتِه مدرّس المحتوى، يستطيع الاطلاع على الإجابات والدرجات لتصحيح المقالي ومراجعة جودة الأسئلة. لا يطّلع عليها غيره، ولا تُستخدم لغير التصحيح والتقييم. ولو كان في التطبيق دور لمدرّس آخر، فسيرى إجابات الطلاب المكلّفين عنده فقط.

**3) Who can read your answers**

The project owner, as the content's teacher, can read submissions and grades to grade essays and review question quality. Nobody else can, and they are used for nothing else. If the app has another teacher role, that teacher sees only the submissions of students assigned to them.

**٤) الميكروفون: التسجيل والبحث الصوتي**

الميكروفون يُستخدم في حالتين فقط: تسجيل محاضرة تحفظها على جهازك، والبحث بالصوت. التسجيل يُخزَّن كملف داخل التطبيق ولا يُرفَع إلى أي خادم. والبحث بالصوت مش بيعمل تعرّف على الكلام جوه التطبيق: بيستخدم خدمة التعرّف على الكلام اللي في النظام (RecognizerIntent)، واللي غالبًا جوجل، فالصوت بيروح للخدمة دي. والتسجيل نفسه مش بيتحول لنص، ومابيترفعش إلا لو نشرته كمحاضرة بنفسك. الإذن يُطلب من النظام لحظة الاستخدام، ويمكنك رفضه واستخدام التطبيق كله بالكتابة.

**4) The microphone: recording and voice search**

The microphone is used in two cases only: recording a lecture that is saved on your device, and voice search. A recording is stored as a file inside the app and is never uploaded. Voice search does not run speech recognition inside the app: it uses the system speech recognition service (RecognizerIntent), usually Google, so the audio goes to that service. A recording is not turned into text, and it is uploaded only when you publish it as a lecture yourself. The system asks for the permission at the moment of use, and you can refuse it and use the whole app by typing.

**٥) الإشعارات**

التطبيق يستخدم Firebase Cloud Messaging من Google ليصلك إشعار بتحديث أو بنسخة جديدة. هذه الخدمة تنشئ معرّف تثبيت (رمز جهاز) مرتبطًا بالتطبيق على هاتفك، ويُرسَل إلى Google ليعرف إلى أي جهاز يُوصَل الإشعار. لا يحمل الإشعار بيانات عنك، ويمكنك إيقاف الإشعارات من إعدادات النظام.

**5) Notifications**

The app uses Google's Firebase Cloud Messaging so a notification about an update or a new version can reach you. That service creates an installation identifier (a device token) tied to the app on your phone, sent to Google so it knows which device to deliver to. The notification carries no data about you, and you can turn notifications off in the system settings.

**٦) التحقق من التحديثات**

عند فحص التحديثات يتصل التطبيق بخوادم GitHub (`api.github.com`) لقراءة رقم آخر إصدار. الطلب لا يحمل بيانات عنك سوى ما يرسله أي طلب شبكة عادي، مثل عنوان IP، ويخضع لسياسة خصوصية GitHub.

**6) Update check**

When the app checks for updates it reads the latest release from GitHub (`api.github.com`). The request carries nothing about you beyond what any network request carries, such as your IP address, and is subject to GitHub's privacy policy.

**٧) الرسائل**

لما تبعت رسالة لمدرّس من داخل التطبيق، تُخزَّن في Google Cloud Firestore: نص الرسالة، ومعرّف الطرفين وبريدهما واسماهما، ووقت الإرسال، ومعرّف الدرس لو الرسالة متعلقة بدرس. لا يقرأها غير المرسل والمستقبل.

**7) Messages**

When you send a message to a teacher inside the app, it is stored in Google Cloud Firestore: the message text, both parties' identifiers, email addresses and names, the time it was sent, and the lesson it belongs to if the message is about one. Nobody but the sender and the recipient can read it.

**٨) المكالمات**

صوت المكالمة بيروح للطرف اللي بتكلمه عن طريق WebRTC. ولو الاتصال المباشر بين الجهازين فشل، الصوت بيعدّي على سيرفر ترحيل (TURN) من مزوّد خارجي: Turnix، أو Metered Open Relay، أو Cloudflare. مزوّد الترحيل بيشوف عنوان IP للطرفين وبيانات الاتصال، ومابيسمعش المحتوى ولا بيخزنه. وإشارات المكالمة (مين بيكلم مين، ومعرّف المكالمة، وحالتها) بتعدي على Cloudflare Worker بتاع المشروع وبتتخزن في Firestore. المكالمات مش بتتسجل من التطبيق.

**8) Calls**

Call audio goes to the person you are talking to over WebRTC. When a direct connection between the two phones fails, the audio passes through a TURN relay from a third-party provider: Turnix, Metered Open Relay, or Cloudflare. The relay provider sees both parties' IP addresses and the connection details, and does not hear or store the content. Call signalling (who is calling whom, the call id and its state) goes through the project's Cloudflare Worker and is stored in Firestore. The app does not record calls.

---

## أذونات التطبيق ولماذا · Permissions and why

| الإذن<br>Permission | السبب<br>Why |
| --- | --- |
| `INTERNET` | الحساب والدروس، وفحص التحديثات، والإشعارات<br>accounts, lessons, update checks and notifications |
| `ACCESS_NETWORK_STATE` | معرفة وجود اتصال قبل محاولة الشبكة<br>knowing whether there is a connection |
| `RECORD_AUDIO` | تسجيل محاضرة على جهازك، والبحث بالصوت<br>recording a lecture on your device, and voice search |
| `POST_NOTIFICATIONS` | إشعار بتحديث أو نسخة جديدة (أندرويد ١٣ وما بعده)<br>an update or new-version notification (Android 13+) |
| `FOREGROUND_SERVICE` و`FOREGROUND_SERVICE_MICROPHONE` | استمرار التسجيل والصوت في الخلفية أثناء تشغيله<br>keeping recording running while it is in progress |
| `RECEIVE_BOOT_COMPLETED` | إعادة جدولة التنزيلات والإشعارات بعد إعادة تشغيل الهاتف<br>restoring scheduled work after a reboot |
| `WAKE_LOCK` | منع انقطاع الصوت أو التنزيل أثناء العمل<br>keeping audio and downloads from being cut off |
| `REQUEST_INSTALL_PACKAGES` | تثبيت نسخة جديدة نزّلها المستخدم بنفسه من داخل التطبيق<br>installing a new version the user downloaded from inside the app |

لا يطلب التطبيق إذن الموقع ولا الكاميرا ولا جهات الاتصال ولا التخزين.

The app does not request location, camera, contacts or storage permissions.

---

## أين تُعالَج البيانات · Where data is processed

يُستخدم Firebase من Google (Authentication وCloud Firestore وCloud Messaging) لتشغيل الحساب والدروس والإشعارات. تُنقل البيانات عبر اتصال مشفّر (HTTPS)، وتُخزَّن على خوادم Google وفق شروطها وسياسة خصوصيتها: <https://firebase.google.com/support/privacy>. Google هنا معالج بيانات يعمل لحساب مشروع التطبيق، وليست جهة نشارك معها البيانات لأغراضها التجارية.

Firebase (Authentication, Cloud Firestore and Cloud Messaging) by Google runs the account, the lessons and the notifications. Data travels over HTTPS and is stored on Google's servers under Google's terms and privacy policy: <https://firebase.google.com/support/privacy>. Google acts as a data processor for the app's project, not as a party we share data with for its own purposes.

مساعد التطبيق بيمر على Cloudflare Worker بتاع المشروع، والـWorker بيبعت السؤال لـGemini من جوجل ويرجّع الجواب. المشروع مابيخزّنش نص السؤال؛ اللي بيتخزن عدّاد استخدام لكل حساب على Cloudflare عشان حد الطلبات. ومزوّد الترحيل بيشوف بيانات الاتصال بس زي ما في القسم ٨.

The assistant goes through the project's Cloudflare Worker, and the worker sends the question to Google's Gemini and returns the answer. The project does not store the question text; what is stored is a per-account usage counter on Cloudflare for the rate limit. The relay provider sees connection details only, as described in section 8.

التطبيق يهيّئ Firebase App Check عند التشغيل للتحقق من أن الطلب صادر من نسخة أصلية من التطبيق، لكن نسخة الإصدار المنشورة لا تثبّت مزوّد App Check، فهو غير فعّال فيها. ولو فُعّل، سيُحدَّث هذا الملف قبل الإصدار الذي يفعّله.

The app initialises Firebase App Check at startup to verify that a request comes from an unmodified copy of the app, but the published release installs no App Check provider, so it is not active there. If it is ever turned on, this file will be updated before the release that turns it on.

---

## مدة الاحتفاظ والحذف · Retention and deletion

- تُحفظ بيانات الحساب والإجابات ما دام الحساب قائمًا.

  Account data and submissions are kept while the account exists.
- تُحفظ الرسائل ما دام الحسابان قائمين، وتُحذف مع حذف الحساب.

  Messages are kept while both accounts exist, and deleting the account deletes them.
- لحذف حسابك وكل ما يتصل به من إجابات ودرجات، أرسل من البريد المسجَّل في الحساب إلى **yousefjooa70@gmail.com** بعنوان «حذف حساب ماعت». يُنفَّذ الحذف خلال ٣٠ يومًا على الأكثر، ويشمل حساب المصادقة ووثائق الإجابات، ويُبلَّغ صاحب الطلب عند التنفيذ.

  To delete your account and everything attached to it, email **yousefjooa70@gmail.com** from the address registered on the account with the subject "delete my Maat account". Deletion is completed within 30 days, covers the authentication account and the submission documents, and you are told when it is done.
- الحذف نهائي ولا يمكن التراجع عنه. من أراد الاحتفاظ بدرجاته فعليه تسجيلها قبل الطلب.

  Deletion is permanent and cannot be undone; save any grades you want to keep first.
- ما تحفظه داخل التطبيق على هاتفك يخصّك وحدك: حذف التطبيق يزيله.

  Content you keep on your phone is yours: uninstalling the app removes it.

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
