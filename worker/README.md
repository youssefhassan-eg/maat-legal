# الـWorker: المساعد المنشور ومسارات المكالمات

الـWorker اللي شغال على `maat-assistant.maat-legal.workers.dev` بقى فيه مسارات المكالمات كمان، من
غير ما يتغيّر حرف واحد في منطق المساعد. الفولدر ده هو مصدر النشر: `wrangler deploy` من جواه.

The Worker running at `maat-assistant.maat-legal.workers.dev` now also carries the call routes,
without one character of the assistant's logic changing. This folder is the deploy source:
`wrangler deploy` from inside it.

## الملفات / The files

| ملف | إيه هو | مين بيعدل فيه |
|---|---|---|
| `maat-assistant.worker.js` | الكود المنشور للمساعد، منسوخ بالحرف: ٤٥٢٠٢ بايت، ١٠٥٩ سطر، بصمة `fe167254…cf206c9`. فيه `/health` و`/v1/answer` بس. | **محدش.** صاحبه بيعدّله في مصدره وينشره، وبعدها بيتنسخ هنا تاني. اختبار `test/vendored.test.mjs` بيفشل لو اتغيّر بايت. |
| `router.js` | الراوتر: `/call/start` و`/call/answer` و`/call/join` و`/call/add` و`/turn` بيروحوا لـ`calls.js`، وأي مسار تاني بيروح للمساعد زي ما هو. ده `main` في `wrangler.toml`. | هنا. |
| `calls.js` | المسارات الخمسة: الصلاحية، والمكالمة الشغالة، ومستند `calls/{id}` وحقل كل عضو `m_<uid>`، وإرسال FCM. | هنا. |
| `google.js` | توكن حساب الخدمة بـWebCrypto، وFirestore REST، وFCM v1 — من غير مكتبات. | هنا. |
| `turn.js` | توكن TURN قصير العمر: Turnix الأساسي، وبعده Metered Open Relay، وبعده كلاودفلير، وSTUN لوحده لو مفيش أي مفتاح أو لو الحد الشهري خلص. | هنا. |
| `errors.js` | شكل الخطأ `{error:{code, message_ar}}` والرسايل العربية. | هنا. |
| `wrangler.toml` | الحساب، والـKV، والمتغيرات. | هنا. |

المساعد نفسه مابيتعدلش من هنا: أي تغيير في ردوده أو حدوده بيتم في مصدره الأصلي، بيتنشر، وبيتنسخ
الملف المبني هنا من جديد بنفس الاسم والبصمة الجديدة.

The assistant itself is never edited here: a change to its answers or limits happens in its own
source, gets deployed, and the built file is copied here again with the new hash.

## الأسرار المطلوبة في كلاودفلير / The secrets Cloudflare needs

بتتحط مرة واحدة لكل سكربت، بـ`wrangler secret put <الاسم>` أو من لوحة التحكم (Settings → Variables
and Secrets). مابتدخلش الريبو ولا `wrangler.toml`.

Set once per script with `wrangler secret put <name>` or from the dashboard; they never enter the
repo or `wrangler.toml`.

| الاسم | إيه هو | منين |
|---|---|---|
| `GEMINI_API_KEY` | مفتاح Gemini بتاع المساعد (موجود أصلًا). | موجود. |
| `TURNIX_TOKEN` | توكن Turnix، المسار الأساسي. | turnix.io → لوحة الحساب → API token. |
| `METERED_API_KEY` | مفتاح Metered Open Relay، البديل الأول. | metered.ca → Open Relay → المفتاح في لوحة الحساب. |
| `TURN_KEY_ID` | رقم مفتاح TURN من كلاودفلير (البديل، اختياري). | Cloudflare → Realtime → TURN Server → إنشاء مفتاح، بيطلع `uid`. |
| `TURN_KEY_API_TOKEN` | سر نفس المفتاح. | بيطلع مرة واحدة وقت الإنشاء (`secret`). |
| `FIREBASE_SERVICE_ACCOUNT` | JSON حساب خدمة كامل (`client_email` و`private_key` و`project_id`) لـFCM وFirestore. | Firebase → Project settings → Service accounts → Generate new private key. |

المتغيرات (مش أسرار، في `wrangler.toml`): `MODEL`، `HOURLY_LIMIT`، `DAILY_LIMIT`، `PROJECT_DAILY_LIMIT`،
`CALL_HOURLY_LIMIT`، `TURN_HOURLY_LIMIT`، واختياري `FIREBASE_PROJECT_ID` (لو مش موجود بيتقرا من
`project_id` بتاع حساب الخدمة).
The vars (not secrets, in `wrangler.toml`): `MODEL`, `HOURLY_LIMIT`, `DAILY_LIMIT`,
`PROJECT_DAILY_LIMIT`, `CALL_HOURLY_LIMIT`, `TURN_HOURLY_LIMIT`, and the optional
`FIREBASE_PROJECT_ID` (defaults to the service account's `project_id`).

`ASSISTANT_PROMPT` إعداد إلزامي: الـWorker بيرفض الطلب بـ`not_configured` (500) لو المتغير ناقص أو
فاضي، ومابيكمّلش بتعليمة من التطبيق. التعليمات إعداد سيرفر، مش حقل في الطلب.
`ASSISTANT_PROMPT` is required: the Worker refuses the request with `not_configured` (500) when the
variable is missing or empty, and never fills in an instruction from the app. The instruction is
server configuration, not a field in the request.

الحدود في الساعة: `CALL_HOURLY_LIMIT` (١٢٠) لمسارات المكالمات، و`TURN_HOURLY_LIMIT` (٢٤٠) لـ`/turn`
لوحده، والمحاولة الناجحة بس هي اللي بتتحسب — اللي بترجع ٤٠٣ أو ٤٠٩ أو أي خطأ مابتكلّفش حاجة.
The hourly limits: `CALL_HOURLY_LIMIT` (120) for the call routes and `TURN_HOURLY_LIMIT` (240) for
`/turn` on its own, and only a successful attempt is counted — a 403, a 409 or any error costs nothing.

### سقف المشروع والتنبيه / The project cap and the alert

`DAILY_LIMIT` (٦٠) حد كل حساب في اليوم، وده مابيحميش التكلفة لوحده: حسابات كتير في يوم واحد بتضاعف
الاستهلاك. `PROJECT_DAILY_LIMIT` (٣٠٠٠ افتراضيًا) سقف المشروع كله في اليوم، ومفتاحه
`rl:project:<تاريخ مصر>` في نفس الـKV. لما السقف يتقفل، كل حساب بياخد `project_limit` (429) برسالة
بتقول إن الاستخدام اليومي للخدمة خلص، والعدادات مابتزيدش على طلب مرفوض.
`DAILY_LIMIT` (60) is each account's cap for the day, and it does not guard the cost on its own: many
accounts on one day multiply the spend. `PROJECT_DAILY_LIMIT` (3000 by default) is the whole
project's cap for the day, keyed `rl:project:<Cairo date>` in the same KV. When it closes, every
account gets `project_limit` (429) with a line that says the service's day is used up, and the
counters do not move on a refused request.

التنبيه: عند ٨٠٪ من السقف بيتكتب سطر واحد في اليوم في سجلات الـWorker:
`project daily usage alert: N of M questions on <date>`. السطر ده بيبان في Workers Logs
(Observability) للحساب، ومنها بيتربط بأي تنبيه على كلاودفلير. سطر واحد في اليوم بمفتاح
`alert:project:<تاريخ مصر>`، مش سطر مع كل طلب.
The alert: at 80% of the cap one line a day is written to the Worker's logs:
`project daily usage alert: N of M questions on <date>`. It shows in the account's Workers Logs
(Observability), and from there it can be wired to any Cloudflare notification. One line a day,
under the key `alert:project:<Cairo date>`, not one per request.

## العقد / The contract

كل المسارات `POST`، وكلها بتقرا `Authorization: Bearer <Firebase ID token>` بنفس فحص التوكن بتاع
المساعد. الخطأ دايمًا `{error:{code, message_ar}}`، والتطبيق بيعرض `message_ar` زي ما هو.

Every route is `POST` and reads `Authorization: Bearer <Firebase ID token>` through the assistant's
own token check. Errors are always `{error:{code, message_ar}}` and the app shows `message_ar` as it is.

| المسار | دخل | خرج | أخطاء |
|---|---|---|---|
| `/call/start` | `{calleeUid}` | `{callId, calleeName, turn:{urls, username, credential, ttl}}` | 400، 401، 403، 404 (`callee_not_found` / `callee_unreachable`)، 409، 429، 500، 502 (`callee_push_mismatch` / `upstream_error`) |
| `/call/answer` | `{callId}` | `{turn:{…}}` | 400، 401، 403، 404 (`call_not_found`)، 409 (`call_not_ringing`)، 500، 502 |
| `/call/join` | `{callId}` | `{turn:{…}}` | 400، 401، 403، 404 (`call_not_found`)، 409 (`call_not_active`)، 429، 500، 502 |
| `/call/add` | `{callId, uid}` | `{callId, calleeName, participants, group}` | 400، 401، 403، 404 (`call_not_found` / `callee_not_found` / `callee_unreachable`)، 409 (`conflict` / `full` / `already_in` / `call_not_active`)، 429، 500، 502 (`callee_push_mismatch` / `upstream_error`) |
| `/turn` | `{callId}` | `{turn:{…}}` | 401، 403، 429، 500، 502 |

- `/call/answer` هو اسم المسار القديم لمكالمة الاتنين، ولسه شغال زي ما هو لحد ما التطبيق يتحول
  لـ`/call/join` في المراحل اللي بعدها. `/call/join` بيقبل أي عضو في `participants` (مش المستقبل
  بس)، وأول واحد ينضم على مكالمة بترن هو اللي بيحوّلها لـaccepted.
- `/call/answer` is the old name for the two-person call and still works exactly as it did, until the
  app moves to `/call/join` in the later stages. `/call/join` accepts any member in `participants`,
  not only the callee, and the first one to join a ringing call is what turns it accepted.
- السقف ٣ أعضاء (`MAX_PARTICIPANTS`)، و`/call/add` بيرجع `full` بعد كده. الصلاحية في `/call/add` هي
  نفس صلاحية `/call/start` بالحرف: اللي بيضيف معلم معتمد، أو الاتنين أصحاب.
- The cap is three members (`MAX_PARTICIPANTS`) and `/call/add` answers `full` beyond that. Permission
  in `/call/add` is the same as `/call/start` word for word: the adder is an approved teacher, or the
  two are friends.
- كل عضو ليه حقل `m_<uid>` على مستند المكالمة: `{state, name, role, lastSeen}`، و`state` واحدة من
  `ringing` و`joined` و`left`. التطبيق بيكتب `state` و`lastSeen` بس (نبضة كل ٢٥ ثانية)، والـWorker
  بيكتب الاسم والدور. اللي ما بيتكلمش ٩٠ ثانية بيتعامل كإنه خرج.
- Every member has an `m_<uid>` field on the call document: `{state, name, role, lastSeen}`, where
  `state` is one of `ringing`, `joined`, `left`. The app writes `state` and `lastSeen` only (a
  heartbeat every 25 seconds) and the Worker writes the name and the role. A member silent for 90
  seconds is treated as having left.
- رسالة FCM بتاعة `/call/add` هي نفس رسالة المكالمة بزيادة `group: true` و`count` بعدد الناس و
  `withName` باسم اللي جوه المكالمة غير اللي ضافه.
- The `/call/add` FCM message is the same call message plus `group: true`, `count` with the number of
  people, and `withName` with the name of the person in the call other than the one who added them.

- الصلاحية: أصدقاء (`connections/{a}_{b}` بحالة `friends`)، أو المتصل معلم معتمد (`teachers/{email}`)،
  أو المستقبل معلم معتمد.
- 409 لو أي طرف عنده مكالمة `ringing` أو `accepted` لسه في وقتها.
- توكن TURN: من Turnix مدته اللي بيرجعها في `expiresAt` (٦٠٠ ثانية في العقد)، ومن غيره ساعتين
  (`ttl` في الرد). والرد فيه `relay` بيقول إن فيه مرحّل. من غير أي مفتاح، أو لما Turnix يرد 429
  (الحد الشهري خلص)، بيرجع STUN بس مع `may_fail_on_mobile: true` بدل خطأ.
- TURN credentials from Turnix live as long as its `expiresAt` says (600 seconds in the contract), and
  two hours otherwise (`ttl` in the reply). The reply carries `relay` saying whether a relay is
  present. With no key at all, or when Turnix answers 429 (the monthly quota is used up), it returns
  STUN alone with `may_fail_on_mobile: true` instead of an error.
- البيانات اللي بتوصل للجهاز: `{type:"call", callId, fromUid, callerName, callerRole}` بأولوية عالية.
- 400 مش في العقد الأصلي: ضفته لجسم ناقص أو مش JSON، عشان مايبقاش خطأ سيرفر.

## مستند المكالمة / The call document

`calls/{callId}` بيتكتب بحساب الخدمة (بيتخطى القواعد)، والتطبيق بيقراه ويكتب عليه:

```
callId, callerUid, calleeUid, participants: [callerUid, calleeUid],
status: "ringing" | "accepted" | "declined" | "ended" | "missed" | "failed",
callerName, calleeName, callerRole, calleeRole,
createdAt, expiresAt, answeredAt
```

`participants` هي اللي بتخلي «فيه مكالمة شغالة؟» استعلام شرط واحد (`array-contains`) من غير فهرس
مركّب. الحالة والمدة بيتفلتروا في الكود، والمكالمة اللي بترن وأكتر من ٩٠ ثانية مابتحجبش مكالمة جديدة.

`participants` is what makes "is there a live call?" a one-condition `array-contains` query with no
composite index. The state and the expiry are filtered in code, and a ringing call older than 90
seconds stops blocking a new one.

## تشغيل الاختبارات / Running the tests

```
node --test worker/test/*.test.mjs
```

١١٤ اختبارًا: ٦٢ لمسارات المكالمات، و١٠ لحارس المساعد، و٤ للتعليمة، و١٤ لنصوص المواد، و٧ للراوتر،
و١٦ لتوكن TURN، و١ للملف المنسوخ. من غير نيتورك: جوجل ومزودي
TURN (Turnix وMetered وكلاودفلير) بيتحاكوا، والتوكن بيتوقّع بمفتاح RSA بيتولد وقت التشغيل. مفيش أي
حاجة منهم محتاجة حساب ولا نشر. العدد المكتوب فوق بيتطابق في الـCI مع اللي `node --test` بيعدّه
(`tools/check-worker-test-counts.py`)، فأي اختبار جديد من غير ما يتحدّث الرقم بيفشّل التشغيل.

114 tests: 62 for the call routes, ten for the assistant's guard, four for the instruction, fourteen
for the article texts, seven for the router, sixteen for the TURN credentials and one for the
vendored file. No network: Google and the TURN providers (Turnix, Metered and Cloudflare) are faked, and
the service-account token is signed with an RSA key generated at run time. None of it needs an account
or
a deploy.

## اللي كان بره الفولدر ده وبقى جواه / What used to sit outside this folder and is now in it

التلاتة دول كانوا مكتوبين هنا كشغل لسه محتاج يتعمل، واتعملوا خلاص. مكتوبين عشان اللي يقرا يعرف
مكانهم، مش عشان يعدّهم ناقصين.

1. **قاعدة المكالمة في Firestore**: `docs/firestore.rules` فيها `match /calls/{callId}`، فالتطبيق
   بيقرا مستند المكالمة ويكتب فيه (الإشارات والـICE)، والـWorker بيكتب بحساب الخدمة زي ما هو.
2. **توكن الجهاز**: التطبيق بيسجّل `users/{uid}/devices/{token}` في `calls/DeviceTokens.kt` عند
   الدخول وكل مرة فايربيز يبدّل التوكن، والـWorker بيقرا منها كل توكنات الحساب ويرن على الأحدث الأول
   (`updatedAt`)، وبيكمّل على اللي بعده لو FCM رفض الأول، وبيمسح التوكن اللي رجع `UNREGISTERED`. لو
   التوكن بتاع مشروع Firebase تاني، FCM بيرجع `SENDER_ID_MISMATCH` والمسار بيرد
   `callee_push_mismatch` مش `callee_unreachable`. الـWorker لسه بيقبل `users/{uid}.fcmToken` كحل
   أبسط، وبيبقى آخر واحد في الترتيب.
3. **استقبال المكالمة**: `calls/CallPush.kt` بيتنادى من `UpdateMessagingService` في أول
   `onMessageReceived`، بيفهم `{type:"call"}` ويعمل إشعار مكالمة ويبدأ الرنة، وأي رسالة تانية بتكمل
   على مسار التحديث القديم زي ما هو.

1. **The call rule in Firestore**: `docs/firestore.rules` carries `match /calls/{callId}`, so the app
   reads the call document and writes into it (signals and ICE); the Worker still writes with the
   service account.
2. **Device token**: the app registers `users/{uid}/devices/{token}` in `calls/DeviceTokens.kt` at
   sign-in and every time Firebase rotates the token. The Worker reads every token on the account and
   rings the newest first (`updatedAt`), moves on to the next one when FCM refuses the first, and
   deletes a token FCM reports as `UNREGISTERED`. A token from another Firebase project comes back as
   `SENDER_ID_MISMATCH`, and the route answers `callee_push_mismatch`, not `callee_unreachable`. The
   Worker still accepts `users/{uid}.fcmToken` as the simpler option, and it comes last in that order.
3. **Answering the call**: `calls/CallPush.kt` is called from `UpdateMessagingService` first thing in
   `onMessageReceived`; it understands `{type:"call"}`, posts the call notification and starts the
   ring, and anything else continues on the older update path unchanged.
