/**
 * توكن TURN للمكالمات. المسار الأساسي Turnix، وبعده Metered Open Relay، وبعده كلاودفلير، ولو مفيش أي
 * مفتاح بنرجّع STUN بس مع علامة إن المكالمة ممكن تفشل على الموبايل. في كل الحالات العميل بياخد اسم
 * مستخدم وكلمة سر قصيرين العمر، والمفاتيح بتفضل على السيرفر.
 *
 * Turnix: `POST https://turnix.io/api/v1/credentials/ice` بـ`Authorization: Bearer`، والجسم فيه
 * `ttl` و`fixed_region`، ومعاهم `room` لو عرفنا رقم المكالمة، و`X-TURN-CLIENT-IP` لو عرفنا عنوان
 * العميل (بيختار أقرب region). الرد فيه `iceServers` و`expiresAt`.
 * كلاودفلير: `POST /v1/turn/keys/{id}/credentials/generate-ice-servers` بجسم `{"ttl": ثواني}`،
 * والرد ٢٠١ فيه `iceServers` مصفوفة: عنصر للـSTUN وعنصر للـTURN فيه `username` و`credential`.
 * Metered: `GET /api/v1/turn/credentials?apiKey=...`، والرد مصفوفة عناصر، كل عنصر `urls` (نص أو
 * مصفوفة) وبعضها فيه `username` و`credential`.
 *
 * TURN credentials for calls. The primary path is Turnix, then Metered Open Relay, then Cloudflare,
 * and with no key at all we return STUN alone plus a flag saying the call may fail on mobile. In
 * every case the client gets a short-lived username and password, and the keys stay on the server.
 *
 * Turnix: `POST https://turnix.io/api/v1/credentials/ice` with `Authorization: Bearer`; the body
 * carries `ttl` and `fixed_region`, plus `room` when the call id is known, and `X-TURN-CLIENT-IP`
 * when the client's address is known (it picks the nearest region). The reply carries `iceServers`
 * and `expiresAt`.
 * Cloudflare: `POST /v1/turn/keys/{id}/credentials/generate-ice-servers` with `{"ttl": seconds}`;
 * the 201 reply carries `iceServers` as an array: one entry for STUN and one for TURN holding
 * `username` and `credential`.
 * Metered: `GET /api/v1/turn/credentials?apiKey=...`; the reply is an array of entries, each with
 * `urls` (a string or an array) and some of them carrying `username` and `credential`.
 */
import { UpstreamError } from "./errors.js";

const TURNIX_URL = "https://turnix.io/api/v1/credentials/ice";
const METERED_URL = "https://openrelay.metered.ca/api/v1/turn/credentials";
const CLOUDFLARE_URL = "https://rtc.live.cloudflare.com/v1/turn/keys";

/**
 * الـregion اللي بنثبّته: أوروبا الوسطى، وهو المتاح في الخطة المجانية في أوروبا (التاني أمريكا).
 * The region we pin: central Europe, the one the free plan has in Europe (the other is America).
 */
const TURNIX_REGION = "eu-central";

/**
 * أطول مدة بنطلبها من Turnix. العقد بتاعهم مكتوب فيه ٦٠٠، والتوكن محتاج يغطي بداية المكالمة بس،
 * والكاش بيمشي على `expiresAt` اللي بيرجعوا.
 * The longest TTL we ask Turnix for. Their contract shows 600, the token only has to cover the start
 * of a call, and the cache follows the `expiresAt` they return.
 */
const TURNIX_TTL = 600;

/** أقل وأكبر مدة يقبلها كلاودفلير: ١٠ دقايق لحد ٢٤ ساعة. / The TTL range Cloudflare accepts. */
const MIN_TTL = 600;
const MAX_TTL = 86400;

/** المدة اللي بنطلبها: ساعتين، وده أطول من أي مكالمة دراسية. / The TTL we ask for: two hours. */
export const CALL_TURN_TTL = 7200;

/**
 * أقصى مدة للكاش في الـKV لما المزود مابيرجّعش `expiresAt`: ٥٠ دقيقة، أقل من صلاحية أي توكن
 * بنطلبه. ولما يرجّع `expiresAt` الكاش بيتحسب منه، وبيفضل أقل منه بدقيقة.
 * The longest KV cache life when the provider returns no `expiresAt`: fifty minutes, shorter than any
 * token we ask for. When it returns `expiresAt` the cache is derived from it, a minute short of it.
 */
const CACHE_TTL = 3000;

/** الهامش اللي بنسيبه قبل `expiresAt`. / The margin we leave before `expiresAt`. */
const CACHE_MARGIN = 60;

/** ستين جوجل العام، بيشتغل من غير مفتاح. / Google's public STUN, which needs no key. */
const STUN_URLS = ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"];

/**
 * الحد الشهري بتاع Turnix خلص: الرد 429 هناك معناه كده مش كتر نداءات. الحالة دي مابتوقعش المكالمة،
 * بترجع STUN بس.
 * Turnix's monthly quota is used up: a 429 there means that, not too many calls. That case never
 * fails the call, it returns STUN alone.
 */
class QuotaError extends Error {
  constructor(message) {
    super(message);
    this.name = "QuotaError";
  }
}

/**
 * بيانات TURN لمكالمة واحدة: `{urls, username, credential, ttl, relay}`، ومع STUN بس بيزيد
 * `may_fail_on_mobile`، ومع Turnix بيزيد `expiresAt`. اختيار المزود حسب اللي في البيئة:
 * `TURNIX_TOKEN` الأول، وبعده `METERED_API_KEY`، وبعده `TURN_KEY_ID` + `TURN_KEY_API_TOKEN`، ومن
 * غيرهم STUN بس (مش خطأ). `options` فيه `clientIp` و`room` لو اتعرفوا.
 *
 * TURN credentials for one call: `{urls, username, credential, ttl, relay}`, plus
 * `may_fail_on_mobile` with STUN alone, plus `expiresAt` with Turnix. The provider follows the
 * environment: `TURNIX_TOKEN` first, then `METERED_API_KEY`, then `TURN_KEY_ID` +
 * `TURN_KEY_API_TOKEN`, and with none of them STUN alone (not an error). `options` carries
 * `clientIp` and `room` when they are known.
 */
export async function turnCredentials(env, ttlSeconds = CALL_TURN_TTL, options = {}) {
  const ttl = clampTtl(ttlSeconds);
  const turnixToken = (env.TURNIX_TOKEN || "").trim();
  const meteredKey = (env.METERED_API_KEY || "").trim();
  const keyId = (env.TURN_KEY_ID || "").trim();
  const apiToken = (env.TURN_KEY_API_TOKEN || "").trim();
  const cloudflare = keyId && apiToken ? { keyId, apiToken } : null;

  if (turnixToken) {
    try {
      return await cached(env, "turnix", () => turnixCredentials(turnixToken, ttl, options));
    } catch (error) {
      // الحد الشهري خلص: مابنوقعش المكالمة، بنرجع STUN بس.
      // The monthly quota is used up: the call does not fail, it gets STUN alone.
      if (error instanceof QuotaError) {
        console.log("turn: turnix quota is used up, STUN only");
        return stunOnly();
      }
      if (!meteredKey && !cloudflare) throw error;
      console.log("turn: turnix failed, trying the next provider");
    }
  }
  if (meteredKey) {
    try {
      return await cached(env, "metered", () => meteredCredentials(meteredKey, ttl));
    } catch (error) {
      if (!cloudflare) throw error;
      console.log("turn: metered failed, trying cloudflare");
    }
  }
  if (cloudflare) return cached(env, "cloudflare", () => cloudflareCredentials(cloudflare, ttl));
  return stunOnly();
}

/** بيقرّب المدة المطلوبة لجوه الحدود اللي المزودين بيقبلوها. / Clamps the asked TTL into range. */
function clampTtl(seconds) {
  const asked = Number(seconds);
  return Math.min(MAX_TTL, Math.max(MIN_TTL, Number.isFinite(asked) && asked > 0 ? asked : CALL_TURN_TTL));
}

/**
 * بيقرا التوكن من الـKV لو موجود، وإلا بينادي المزود وبيكتب النتيجة للكاش. أي عطل في الكاش
 * مابيوقفش المكالمة: بنكمل على المزود.
 *
 * Reads the token from KV when present, otherwise calls the provider and writes the result to the
 * cache. A cache failure never stops the call: we carry on to the provider.
 */
async function cached(env, provider, produce) {
  const kv = env.RATE;
  const key = `turn:${provider}`;
  if (kv) {
    try {
      const raw = await kv.get(key);
      if (raw) {
        const hit = JSON.parse(raw);
        if (hit && Array.isArray(hit.urls) && hit.urls.length && hit.username && hit.credential) return hit;
      }
    } catch (error) {
      console.log("turn: cache read failed");
    }
  }
  const fresh = await produce();
  if (kv) {
    try {
      await kv.put(key, JSON.stringify(fresh), { expirationTtl: cacheSeconds(fresh) });
    } catch (error) {
      console.log("turn: cache write failed");
    }
  }
  return fresh;
}

/**
 * مدة الكاش: أقل من `expiresAt` بدقيقة لو المزود رجّعه، وإلا [CACHE_TTL]. مش بتنزل تحت دقيقة.
 * The cache life: a minute under `expiresAt` when the provider returned it, otherwise [CACHE_TTL].
 * It never drops below a minute.
 */
function cacheSeconds(turn) {
  const at = Date.parse(typeof turn?.expiresAt === "string" ? turn.expiresAt : "");
  if (!Number.isFinite(at)) return CACHE_TTL;
  const left = Math.floor((at - Date.now()) / 1000) - CACHE_MARGIN;
  return Math.max(CACHE_MARGIN, Math.min(CACHE_TTL, left));
}

/**
 * توكن من Turnix. الـregion مثبّت، ولو Turnix رفضه بـ422 بنديله الـregion كـ`preferred_region` مرة
 * واحدة بدل `fixed_region`، مش في loop.
 *
 * Credentials from Turnix. The region is pinned, and when Turnix rejects it with 422 we hand it the
 * region as `preferred_region` once instead of `fixed_region`, not in a loop.
 */
async function turnixCredentials(token, ttl, options) {
  const asked = Math.min(ttl, TURNIX_TTL);
  const first = await turnixRequest(token, { ttl: asked, fixed_region: TURNIX_REGION }, options);
  if (first.status === 422) {
    console.log("turn: turnix rejected the pinned region, asking for a preferred one");
    const retry = await turnixRequest(token, { ttl: asked, preferred_region: TURNIX_REGION }, options);
    return turnixReply(retry, ttl);
  }
  return turnixReply(first, ttl);
}

/** نداء واحد لـTurnix بجسمه وهيدراته. / One call to Turnix with its body and headers. */
function turnixRequest(token, fields, options) {
  const payload = Object.assign({}, fields);
  if (options.room) payload.room = options.room;
  const headers = {
    authorization: `Bearer ${token}`,
    "content-type": "application/json",
    accept: "application/json"
  };
  // عنوان العميل بيخلّي Turnix يختار أقرب region، وبيتبعت بس لما نكون عارفينه.
  // The client's address lets Turnix pick the nearest region, and is sent only when we know it.
  if (options.clientIp) headers["x-turn-client-ip"] = options.clientIp;
  return fetch(TURNIX_URL, { method: "POST", headers, body: JSON.stringify(payload) });
}

/** رد Turnix: 429 معناه الحد خلص، وغيره خطأ من عندهم. / Turnix's reply: 429 is the quota, the rest are their errors. */
async function turnixReply(res, ttl) {
  if (res.status === 429) {
    const detail = await res.text();
    console.log(`turn: turnix 429 ${detail.slice(0, 200)}`);
    throw new QuotaError("turn: turnix monthly quota is used up");
  }
  if (!res.ok) {
    const detail = await res.text();
    console.log(`turn: turnix HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`turn: turnix HTTP ${res.status}`);
  }
  const data = await res.json();
  const servers = Array.isArray(data?.iceServers) ? data.iceServers : [data?.iceServers].filter(Boolean);
  const shaped = shape(servers, ttl);
  const expiresAt = typeof data?.expiresAt === "string" ? data.expiresAt.trim() : "";
  if (!expiresAt) return shaped;
  // المدة اللي في الرد هي اللي التوكن بيعيشها فعلًا، مش اللي طلبناها.
  // The life in the reply is what the token really lives, not what we asked for.
  const at = Date.parse(expiresAt);
  const left = Number.isFinite(at) ? Math.floor((at - Date.now()) / 1000) : 0;
  return Object.assign({}, shaped, { ttl: left > 0 ? left : shaped.ttl, expiresAt });
}

/** توكن من Metered Open Relay. / Credentials from Metered Open Relay. */
async function meteredCredentials(apiKey, ttl) {
  const res = await fetch(`${METERED_URL}?apiKey=${encodeURIComponent(apiKey)}`, {
    method: "GET",
    headers: { accept: "application/json" }
  });
  if (!res.ok) {
    const detail = await res.text();
    console.log(`turn: metered HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`turn: metered HTTP ${res.status}`);
  }
  const data = await res.json();
  const servers = Array.isArray(data) ? data : Array.isArray(data?.iceServers) ? data.iceServers : [data].filter(Boolean);
  return shape(servers, ttl);
}

/** توكن من كلاودفلير. / Credentials from Cloudflare. */
async function cloudflareCredentials({ keyId, apiToken }, ttl) {
  const res = await fetch(`${CLOUDFLARE_URL}/${encodeURIComponent(keyId)}/credentials/generate-ice-servers`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${apiToken}`,
      "content-type": "application/json"
    },
    body: JSON.stringify({ ttl })
  });
  if (!res.ok) {
    const detail = await res.text();
    console.log(`turn: HTTP ${res.status} ${detail.slice(0, 200)}`);
    throw new UpstreamError(`turn: HTTP ${res.status}`);
  }
  const data = await res.json();
  const servers = Array.isArray(data?.iceServers) ? data.iceServers : [data?.iceServers].filter(Boolean);
  return shape(servers, ttl);
}

/**
 * بيسطّح `urls` من كل العناصر في مصفوفة واحدة من غير تكرار، وبياخد اسم المستخدم وكلمة السر من أول
 * عنصر فيهما، وبيعلّم لو فيه مرحّل. العنصر اللي `urls` بتاعته نص بيتحوّل لمصفوفة عنصر واحد، وده اللي
 * Metered بيرجّعه. / Flattens `urls` from every entry into one list without duplicates, takes the
 * username and credential from the first entry that has them, and flags whether a relay is present.
 * An entry whose `urls` is a string becomes a one-item array, which is what Metered returns.
 */
function shape(servers, ttl) {
  const urls = [];
  for (const server of servers) {
    const list = Array.isArray(server?.urls) ? server.urls : server?.urls ? [server.urls] : [];
    for (const url of list) if (typeof url === "string" && url && !urls.includes(url)) urls.push(url);
  }
  const withSecret = servers.find((s) => s && s.username && s.credential) || {};
  if (!urls.length || !withSecret.username || !withSecret.credential) {
    throw new UpstreamError("turn: reply carried no usable credentials");
  }
  return {
    urls,
    username: withSecret.username,
    credential: withSecret.credential,
    ttl,
    relay: urls.some((url) => url.startsWith("turn:") || url.startsWith("turns:"))
  };
}

/**
 * من غير أي مفتاح، أو لما الحد الشهري يخلص: STUN بس، وعلامة إن المكالمة ممكن تفشل على الموبايل لأن
 * الاتصال محتاج مرحّل ورا شبكات المشغلين.
 * With no key, or when the monthly quota is used up: STUN alone, and a flag saying the call may fail
 * on mobile because a connection behind carrier networks needs a relay.
 */
function stunOnly() {
  return {
    urls: [...STUN_URLS],
    username: "",
    credential: "",
    ttl: 0,
    relay: false,
    may_fail_on_mobile: true
  };
}
