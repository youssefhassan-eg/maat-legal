/**
 * جوجل من غير مكتبات: توكن خدمة بـJWT موقع بـWebCrypto، وبعده Firestore REST وFCM v1.
 * السبب إن الـWorker بيتبني كملف واحد من غير import وقت التشغيل، فمفيش مكان لـfirebase-admin هنا.
 *
 * Google without libraries: a service-account token signed with WebCrypto, then Firestore REST and
 * FCM v1. The Worker ships as one bundle with no runtime imports, so firebase-admin has no place here.
 */
import { ConfigError, UpstreamError } from "./errors.js";

const TOKEN_URL = "https://oauth2.googleapis.com/token";
const FIRESTORE_URL = "https://firestore.googleapis.com/v1/projects";
const FCM_URL = "https://fcm.googleapis.com/v1/projects";

/** الصلاحيات المطلوبة: قراءة وكتابة Firestore، وإرسال FCM. / The scopes needed: Firestore and FCM. */
export const SCOPE_FIRESTORE = "https://www.googleapis.com/auth/datastore";
export const SCOPE_FCM = "https://www.googleapis.com/auth/firebase.messaging";

/** حساب الخدمة من السر `FIREBASE_SERVICE_ACCOUNT` (JSON كامل). / The service account secret. */
export function serviceAccount(env) {
  const raw = env.FIREBASE_SERVICE_ACCOUNT;
  if (typeof raw !== "string" || !raw.trim()) return null;
  try {
    const sa = JSON.parse(raw);
    if (!sa || typeof sa.client_email !== "string" || typeof sa.private_key !== "string") return null;
    return sa;
  } catch {
    return null;
  }
}

/** مشروع فايربيز: من المتغير، وإلا من حساب الخدمة. / The Firebase project: env var, else the account's. */
export function projectId(env) {
  const fromEnv = (env.FIREBASE_PROJECT_ID || "").trim();
  if (fromEnv) return fromEnv;
  const sa = serviceAccount(env);
  return sa && typeof sa.project_id === "string" ? sa.project_id.trim() : "";
}

/** هل السرين اللي المكالمات محتاجاهم موجودين؟ / Are the two secrets the call routes need present? */
export function callsConfigured(env) {
  // المكالمات محتاجة حساب الخدمة والمشروع والـKV بس. مفاتيح TURN اختيارية: من غيرها الرد بيرجع STUN
  // بس، والمكالمة ممكن تفشل على شبكات الموبايل.
  // Calls need the service account, the project and the KV alone. TURN keys are optional: without
  // them the reply carries STUN alone, and the call may fail on mobile networks.
  return Boolean(serviceAccount(env)) && Boolean(projectId(env)) && Boolean(env.RATE);
}

function base64url(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function utf8(text) {
  return new TextEncoder().encode(text);
}

/** مفتاح RSA الخاص من صيغة PEM لصيغة pkcs8 اللي WebCrypto بيقبلها. / PEM to pkcs8 bytes. */
function pemToPkcs8(pem) {
  const body = pem.replace(/-----BEGIN [^-]+-----/g, "").replace(/-----END [^-]+-----/g, "").replace(/\s+/g, "");
  const binary = atob(body);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

const tokenCache = new Map();

/** لتصفير الكاش في الاختبارات. / Clear the token cache in tests. */
export function resetTokenCache() {
  tokenCache.clear();
}

/**
 * توكن وصول من حساب الخدمة لصلاحية واحدة. بيتكاش في الذاكرة لحد ما يقرب يخلص، فمش بنعمل توكن
 * لكل طلب. / An access token from the service account for one scope, cached in memory until it is
 * close to expiring, so not one token per request.
 */
export async function accessToken(env, scope) {
  const sa = serviceAccount(env);
  if (!sa) throw new ConfigError("google: FIREBASE_SERVICE_ACCOUNT is missing or not JSON");
  const cacheKey = `${sa.client_email}|${scope}`;
  const now = Math.floor(Date.now() / 1000);
  const hit = tokenCache.get(cacheKey);
  if (hit && now < hit.expiresAt - 60) return hit.token;

  const header = base64url(utf8(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const claims = base64url(utf8(JSON.stringify({
    iss: sa.client_email,
    scope,
    aud: TOKEN_URL,
    iat: now,
    exp: now + 3600
  })));
  const unsigned = `${header}.${claims}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToPkcs8(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, utf8(unsigned));
  const assertion = `${unsigned}.${base64url(new Uint8Array(signature))}`;

  const res = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: "grant_type=" + encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer") +
      "&assertion=" + encodeURIComponent(assertion)
  });
  if (!res.ok) {
    const detail = await res.text();
    console.log(`google token: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`google token: HTTP ${res.status}`);
  }
  const data = await res.json();
  if (!data || typeof data.access_token !== "string") throw new UpstreamError("google token: no access_token");
  tokenCache.set(cacheKey, { token: data.access_token, expiresAt: now + (Number(data.expires_in) || 3600) });
  return data.access_token;
}

/** طابع زمني Firestore من مللي ثانية. / A Firestore timestamp from milliseconds. */
export function ts(ms) {
  return { __ts: ms };
}

/** قيمة JavaScript لصيغة Firestore REST. / A JavaScript value to the Firestore REST shape. */
export function encodeValue(value) {
  if (value === null || value === undefined) return { nullValue: null };
  if (typeof value === "string") return { stringValue: value };
  if (typeof value === "boolean") return { booleanValue: value };
  if (typeof value === "number") {
    return Number.isInteger(value) ? { integerValue: String(value) } : { doubleValue: value };
  }
  if (Array.isArray(value)) return { arrayValue: { values: value.map(encodeValue) } };
  if (typeof value === "object" && "__ts" in value) return { timestampValue: new Date(value.__ts).toISOString() };
  if (typeof value === "object") return { mapValue: { fields: encodeFields(value) } };
  throw new Error("firestore: cannot encode " + typeof value);
}

/** حقول كاملة لصيغة Firestore REST. / A whole field map to the Firestore REST shape. */
export function encodeFields(object) {
  const fields = {};
  for (const [key, value] of Object.entries(object || {})) {
    if (value === undefined) continue;
    fields[key] = encodeValue(value);
  }
  return fields;
}

/** قيمة Firestore REST لJavaScript. الطابع الزمني بيرجع مللي ثانية. / Firestore to JavaScript; timestamps become ms. */
export function decodeValue(value) {
  if (!value || typeof value !== "object") return null;
  if ("nullValue" in value) return null;
  if ("stringValue" in value) return value.stringValue;
  if ("booleanValue" in value) return value.booleanValue === true;
  if ("integerValue" in value) return Number(value.integerValue);
  if ("doubleValue" in value) return Number(value.doubleValue);
  if ("timestampValue" in value) return Date.parse(value.timestampValue);
  if ("arrayValue" in value) return (value.arrayValue?.values || []).map(decodeValue);
  if ("mapValue" in value) return decodeFields(value.mapValue?.fields);
  if ("referenceValue" in value) return value.referenceValue;
  return null;
}

/** حقول Firestore REST لخريطة JavaScript. / A Firestore field map to a JavaScript object. */
export function decodeFields(fields) {
  const out = {};
  for (const [key, value] of Object.entries(fields || {})) out[key] = decodeValue(value);
  return out;
}

function documentsUrl(env) {
  const pid = projectId(env);
  if (!pid) throw new ConfigError("firestore: no project id");
  return `${FIRESTORE_URL}/${pid}/databases/(default)/documents`;
}

async function authorized(env, scope, url, init = {}) {
  const token = await accessToken(env, scope);
  const headers = Object.assign({ authorization: `Bearer ${token}` }, init.headers || {});
  return fetch(url, Object.assign({}, init, { headers }));
}

/** مستند واحد، أو null لو مش موجود. / One document, or null when it does not exist. */
export async function firestoreGet(env, path) {
  const res = await authorized(env, SCOPE_FIRESTORE, `${documentsUrl(env)}/${path}`);
  if (res.status === 404) return null;
  if (!res.ok) {
    const detail = await res.text();
    console.log(`firestore get ${path}: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`firestore get: HTTP ${res.status}`);
  }
  const doc = await res.json();
  return { id: String(doc.name || "").split("/").pop(), fields: decodeFields(doc.fields) };
}

/** مستندات مجموعة فرعية، الأحدث الأول لو فيه ترتيب. / Documents of a collection, newest first when ordered. */
export async function firestoreList(env, path, pageSize = 10) {
  const res = await authorized(env, SCOPE_FIRESTORE, `${documentsUrl(env)}/${path}?pageSize=${pageSize}`);
  if (res.status === 404) return [];
  if (!res.ok) {
    const detail = await res.text();
    console.log(`firestore list ${path}: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`firestore list: HTTP ${res.status}`);
  }
  const data = await res.json();
  return (data.documents || []).map((doc) => ({
    id: String(doc.name || "").split("/").pop(),
    fields: decodeFields(doc.fields)
  }));
}

/** مسح مستند برقمه. / Delete one document by its path. */
export async function firestoreDelete(env, path) {
  const res = await authorized(env, SCOPE_FIRESTORE, `${documentsUrl(env)}/${path}`, { method: "DELETE" });
  if (res.ok || res.status === 404) return;
  const detail = await res.text();
  console.log(`firestore delete ${path}: HTTP ${res.status} ${detail.slice(0, 200)}`);
  throw new UpstreamError(`firestore delete: HTTP ${res.status}`);
}

/** إنشاء مستند برقم معروف. / Create a document with a known id. */
export async function firestoreCreate(env, collection, docId, fields) {
  const url = `${documentsUrl(env)}/${collection}?documentId=${encodeURIComponent(docId)}`;
  const res = await authorized(env, SCOPE_FIRESTORE, url, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ fields: encodeFields(fields) })
  });
  if (!res.ok) {
    const detail = await res.text();
    console.log(`firestore create ${collection}/${docId}: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`firestore create: HTTP ${res.status}`);
  }
  return res.json();
}

/** تعديل حقول مستند موجود، والحقول التانية بتفضل زي ما هي. / Patch fields; the rest stay as they are. */
export async function firestorePatch(env, path, fields) {
  const mask = Object.keys(fields || {}).filter((k) => fields[k] !== undefined)
    .map((k) => `updateMask.fieldPaths=${encodeURIComponent(k)}`).join("&");
  const url = `${documentsUrl(env)}/${path}${mask ? "?" + mask : ""}`;
  const res = await authorized(env, SCOPE_FIRESTORE, url, {
    method: "PATCH",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ fields: encodeFields(fields) })
  });
  if (!res.ok) {
    const detail = await res.text();
    console.log(`firestore patch ${path}: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`firestore patch: HTTP ${res.status}`);
  }
  return res.json();
}

/**
 * استعلام مساواة أو `array-contains` بشرط واحد من غير فهرس مركّب: الفلترة التانية بتتعمل في الكود.
 * One-field query with a single condition and no composite index; anything else is filtered in code.
 */
export async function firestoreQuery(env, collection, field, value, limit = 20, op = "ARRAY_CONTAINS") {
  const structuredQuery = {
    from: [{ collectionId: collection }],
    where: { fieldFilter: { field: { fieldPath: field }, op, value: encodeValue(value) } },
    limit
  };
  const res = await authorized(env, SCOPE_FIRESTORE, `${documentsUrl(env)}:runQuery`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ structuredQuery })
  });
  if (!res.ok) {
    const detail = await res.text();
    console.log(`firestore query ${collection}: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`firestore query: HTTP ${res.status}`);
  }
  const rows = await res.json();
  return (Array.isArray(rows) ? rows : []).filter((row) => row && row.document).map((row) => ({
    id: String(row.document.name || "").split("/").pop(),
    fields: decodeFields(row.document.fields)
  }));
}

/**
 * رسالة بيانات بأولوية عالية. البيانات كلها نصوص لأن FCM كده. لو التوكن ميت، الخطأ بيطلع
 * `unregistered` عشان المسار يقول للمتصل إن الشخص مش متاح بدل ما يقول خطأ سيرفر.
 *
 * A high-priority data message. Every data value is a string, which is what FCM takes. A dead token
 * throws with `unregistered` set, so the route can say the person is unreachable instead of blaming
 * the server.
 */
export async function sendDataMessage(env, deviceToken, data) {
  const pid = projectId(env);
  if (!pid) throw new ConfigError("fcm: no project id");
  const payload = {};
  for (const [key, value] of Object.entries(data || {})) {
    if (value === null || value === undefined) continue;
    payload[key] = String(value);
  }
  const res = await authorized(env, SCOPE_FCM, `${FCM_URL}/${pid}/messages:send`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      message: { token: deviceToken, data: payload, android: { priority: "high" } }
    })
  });
  if (res.ok) return res.json();
  const detail = await res.text();
  console.log(`fcm: HTTP ${res.status} ${detail.slice(0, 200)}`);
  const error = new UpstreamError(`fcm: HTTP ${res.status}`);
  // تلات حالات مختلفة الشكل، وكل واحدة ليها رد مختلف على الطالب:
  // SENDER_ID_MISMATCH = التوكن بتاع مشروع تاني، والتوكن الميت = 404 UNREGISTERED، والباقي رفض
  // عام للتوكن. التلاتة بيسقّطوا المحاولة على التوكن ده، لكن واحد بس منهم (الميت) بيتمسح.
  // Three different shapes, each answered differently to the caller: SENDER_ID_MISMATCH is a token
  // from another project, a dead token is 404 UNREGISTERED, and the rest is a general refusal. All
  // three move on to the next token, but only the dead one is deleted.
  if (/SENDER_ID_MISMATCH/i.test(detail)) {
    error.senderMismatch = true;
  } else if (/UNREGISTERED/i.test(detail)) {
    error.unregistered = true;
    error.deadToken = true;
  } else if (/NOT_FOUND|INVALID_ARGUMENT/i.test(detail)) {
    error.unregistered = true;
  }
  throw error;
}
