/**
 * بديل الشبكة في اختبارات الـWorker: مفيش نيتورك ولا كلاودفلير. جوجل (توكن حساب الخدمة، Firestore
 * REST، FCM) ومزودي TURN (Turnix وMetered وكلاودفلير) كلهم بيتحاكوا هنا، والحساب بيتوقّع بمفتاح RSA
 * حقيقي بيتولد في وقت التشغيل — فمسار التوقيع نفسه بيتجرّب مش بيتخطى.
 *
 * The network stand-in for the Worker tests: no network and no Cloudflare. Google (service-account
 * token, Firestore REST, FCM) and the TURN providers (Turnix, Metered, Cloudflare) are all faked here,
 * and the token is signed with a real RSA key generated at run time — so the signing path itself is
 * exercised, not skipped.
 */
import { decodeFields, encodeFields } from "../google.js";

const PROJECT = "maat-legal";
const DOCS = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents`;

let pemPromise = null;

/** مفتاح RSA خاص بصيغة PEM، بيتولد مرة واحدة للاختبارات كلها. / One RSA PEM key for all the tests. */
function pem() {
  if (!pemPromise) {
    pemPromise = (async () => {
      const pair = await crypto.subtle.generateKey(
        { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
        true,
        ["sign", "verify"]
      );
      const pkcs8 = await crypto.subtle.exportKey("pkcs8", pair.privateKey);
      const base64 = Buffer.from(pkcs8).toString("base64").match(/.{1,64}/g).join("\n");
      return `-----BEGIN PRIVATE KEY-----\n${base64}\n-----END PRIVATE KEY-----\n`;
    })();
  }
  return pemPromise;
}

/** بيئة فيها السرين والحساب والـKV الوهمي. / An env with the secrets, the account and a fake KV. */
export async function makeEnv(overrides = {}) {
  const kv = new Map();
  // خيارات الكتابة في الـKV، عشان الاختبار يتأكد إن الكاش مابيعيشش أطول من التوكن.
  // The KV write options, so a test can check the cache does not outlive the token.
  const kvOptions = new Map();
  const env = {
    FIREBASE_SERVICE_ACCOUNT: JSON.stringify({
      type: "service_account",
      project_id: PROJECT,
      client_email: "maat-calls@maat-legal.iam.gserviceaccount.com",
      private_key: await pem()
    }),
    // من غير TURNIX_TOKEN ولا METERED_API_KEY افتراضيًا، فالاختبارات القديمة تفضل على كلاودفلير
    // زي ما هي. / No TURNIX_TOKEN and no METERED_API_KEY by default, so the older tests stay on
    // Cloudflare as they were.
    // تعليمة المساعد موجودة افتراضيًا، لأن الـWorker بيرفض الطلب لما تكون ناقصة؛ الاختبار اللي
    // بيختبر الرفض بيمرّر قيمة فاضية بنفسه.
    // The assistant instruction is present by default, because the Worker refuses a request when it
    // is missing; the test that covers the refusal passes an empty value itself.
    ASSISTANT_PROMPT: "برومبت الاختبار",
    TURN_KEY_ID: "turn-key-id",
    TURN_KEY_API_TOKEN: "turn-key-secret",
    CALL_HOURLY_LIMIT: "30",
    // عدّاد /turn لوحده، و٣٠ في الاختبار عشان يتجرّب الحد بسرعة.
    // /turn has its own counter, and 30 in tests so the limit is quick to reach.
    TURN_HOURLY_LIMIT: "30",
    RATE: {
      get: async (key) => (kv.has(key) ? kv.get(key) : null),
      put: async (key, value, options) => {
        kv.set(key, value);
        if (options) kvOptions.set(key, options);
      }
    }
  };
  Object.assign(env, overrides);
  env.__kv = kv;
  env.__kvOptions = kvOptions;
  return env;
}

/** مخزن Firestore وهمي: المسار ← المستند بحقول JavaScript عادية. / A fake Firestore store. */
export function makeStore(seed = {}) {
  return new Map(Object.entries(seed));
}

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

function docName(path) {
  return `projects/${PROJECT}/databases/(default)/documents/${path}`;
}

/**
 * بيحط `fetch` وهمي مكان العام، وبيرجع سجل بكل طلب عشان الاختبار يتأكد من اللي خرج فعلًا.
 * Replaces the global `fetch` and returns a log of every request, so a test can check what went out.
 */
export function installFetch({
  store,
  log = [],
  fcmError = null,
  // ردود FCM اللي بتفشل، بالترتيب: أول نداء بياخد الأول وهكذا، وبعدهم الرد العادي — عشان الاختبار
  // يجرّب توكن ميت ورا توكن حيّ. / FCM replies that fail, in order, then the normal reply — so a
  // test can put a dead token before a live one.
  fcmErrors = null,
  turnError = null,
  meteredError = null,
  turnixError = null,
  turnixExpiresIn = 600
} = {}) {
  // ردود Turnix اللي بتفشل، بالترتيب: أول نداء بياخد الأول وهكذا، وبعدهم الرد العادي.
  // The Turnix replies that fail, in order: the first call takes the first and so on, then the normal
  // reply.
  const turnixQueue = Array.isArray(turnixError) ? turnixError.slice() : turnixError ? [turnixError] : [];
  const fcmQueue = Array.isArray(fcmErrors) ? fcmErrors.slice() : fcmErrors ? [fcmErrors] : [];
  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (init.method || "GET").toUpperCase();
    const body = typeof init.body === "string" ? init.body : null;
    log.push({ url, method, body, headers: init.headers || {} });

    if (url.startsWith("https://oauth2.googleapis.com/token")) {
      return jsonResponse({ access_token: "sa-access-token", expires_in: 3600 });
    }
    if (url.startsWith("https://turnix.io/api/v1/credentials/ice")) {
      const failed = turnixQueue.shift();
      if (failed) return jsonResponse(failed.body, failed.status);
      // زي رد Turnix: عنصر STUN وعنصر TURN فيه الاسم وكلمة السر، ومعاهم `expiresAt`.
      // As Turnix replies: a STUN entry and a TURN entry carrying the username and credential, with
      // `expiresAt` alongside them.
      return jsonResponse({
        iceServers: [
          { urls: ["stun:stun.turnix.io:3478"] },
          {
            username: "turnix-user",
            credential: "turnix-credential",
            urls: ["turn:eu-central.turnix.io:3478?transport=udp", "turns:eu-central.turnix.io:443?transport=tcp"]
          }
        ],
        expiresAt: new Date(Date.now() + turnixExpiresIn * 1000).toISOString()
      });
    }
    if (url.startsWith("https://openrelay.metered.ca/api/v1/turn/credentials")) {
      if (meteredError) return jsonResponse(meteredError.body, meteredError.status);
      // زي ما Metered بيرجّع: مصفوفة، و`urls` نص مش مصفوفة، والاسم وكلمة السر في عناصر TURN بس.
      // As Metered returns it: an array, `urls` is a string not an array, and the secret sits on the
      // TURN entries alone.
      return jsonResponse([
        { urls: "stun:stun.relay.metered.ca:80" },
        { urls: "turn:global.relay.metered.ca:80", username: "metered-user", credential: "metered-credential" },
        { urls: "turn:global.relay.metered.ca:80?transport=tcp", username: "metered-user", credential: "metered-credential" },
        { urls: "turns:global.relay.metered.ca:443?transport=tcp", username: "metered-user", credential: "metered-credential" }
      ]);
    }
    if (url.startsWith("https://rtc.live.cloudflare.com/v1/turn/keys/")) {
      if (turnError) return jsonResponse(turnError.body, turnError.status);
      return jsonResponse({
        iceServers: [
          { urls: ["stun:stun.cloudflare.com:3478", "stun:stun.cloudflare.com:443"] },
          {
            urls: ["turn:turn.cloudflare.com:3478?transport=udp", "turns:turn.cloudflare.com:5349?transport=tcp"],
            username: "turn-user",
            credential: "turn-credential"
          }
        ]
      }, 201);
    }
    if (url.startsWith("https://fcm.googleapis.com/v1/projects/")) {
      const queued = fcmQueue.length ? fcmQueue.shift() : fcmError;
      if (queued) return jsonResponse(queued.body, queued.status);
      return jsonResponse({ name: `projects/${PROJECT}/messages/1` });
    }
    if (url.startsWith(DOCS)) return firestore(url, method, body, store);
    throw new Error("unexpected network call: " + url);
  };
  return log;
}

/** Firestore REST على المخزن الوهمي: قراءة، قائمة، إنشاء، تعديل، واستعلام شرط واحد. */
function firestore(url, method, rawBody, store) {
  const parsed = new URL(url);
  const rest = decodeURIComponent(parsed.pathname.split("/documents")[1] || "");
  const payload = rawBody ? JSON.parse(rawBody) : null;

  if (rest === ":runQuery") {
    const query = payload.structuredQuery;
    const collection = query.from[0].collectionId;
    const filter = query.where.fieldFilter;
    const wanted = filter.value.stringValue ?? filter.value.integerValue ?? filter.value.booleanValue;
    const rows = [];
    for (const [path, doc] of store) {
      const parts = path.split("/");
      if (parts.length !== 2 || parts[0] !== collection) continue;
      const value = doc[filter.field.fieldPath];
      const hit = filter.op === "ARRAY_CONTAINS"
        ? Array.isArray(value) && value.includes(wanted)
        : value === wanted;
      if (hit) rows.push({ document: { name: docName(path), fields: encodeFields(doc) } });
    }
    return jsonResponse(rows.slice(0, query.limit || 20));
  }

  const path = rest.replace(/^\//, "");
  const segments = path.split("/");

  if (segments.length % 2 === 0) {
    if (method === "GET") {
      if (!store.has(path)) return jsonResponse({ error: { status: "NOT_FOUND" } }, 404);
      return jsonResponse({ name: docName(path), fields: encodeFields(store.get(path)) });
    }
    if (method === "DELETE") {
      store.delete(path);
      return jsonResponse({}, 200);
    }
    if (method === "PATCH") {
      const merged = Object.assign({}, store.get(path) || {}, decodeFields(payload.fields));
      store.set(path, merged);
      return jsonResponse({ name: docName(path), fields: encodeFields(merged) });
    }
    return jsonResponse({ error: { status: "METHOD_NOT_ALLOWED" } }, 405);
  }

  if (method === "DELETE") {
    store.delete(path);
    return jsonResponse({}, 200);
  }
  if (method === "GET") {
    const documents = [];
    for (const [key, doc] of store) {
      if (key.startsWith(path + "/") && key.split("/").length === segments.length + 1) {
        documents.push({ name: docName(key), fields: encodeFields(doc) });
      }
    }
    return jsonResponse(documents.length ? { documents } : {});
  }
  if (method === "POST") {
    const id = parsed.searchParams.get("documentId");
    if (!id) return jsonResponse({ error: { status: "INVALID_ARGUMENT" } }, 400);
    const docPath = `${path}/${id}`;
    if (store.has(docPath)) return jsonResponse({ error: { status: "ALREADY_EXISTS" } }, 409);
    store.set(docPath, decodeFields(payload.fields));
    return jsonResponse({ name: docName(docPath), fields: payload.fields });
  }
  return jsonResponse({ error: { status: "METHOD_NOT_ALLOWED" } }, 405);
}
