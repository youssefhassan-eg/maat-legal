/**
 * توكن TURN للمكالمات. المسار الأساسي Metered Open Relay، والبديل كلاودفلير، ولو مفيش أي مفتاح
 * بنرجّع STUN بس مع علامة إن المكالمة ممكن تفشل على الموبايل. في الحالتين العميل بياخد اسم مستخدم
 * وكلمة سر قصيرين العمر، والمفاتيح بتفضل على السيرفر.
 *
 * كلاودفلير: `POST /v1/turn/keys/{id}/credentials/generate-ice-servers` بجسم `{"ttl": ثواني}`،
 * والرد ٢٠١ فيه `iceServers` مصفوفة: عنصر للـSTUN وعنصر للـTURN فيه `username` و`credential`.
 * Metered: `GET /api/v1/turn/credentials?apiKey=...`، والرد مصفوفة عناصر، كل عنصر `urls` (نص أو
 * مصفوفة) وبعضها فيه `username` و`credential`.
 *
 * TURN credentials for calls. The primary path is Metered Open Relay, the fallback is Cloudflare,
 * and with no key at all we return STUN alone plus a flag saying the call may fail on mobile. Either
 * way the client gets a short-lived username and password, and the keys stay on the server.
 *
 * Cloudflare: `POST /v1/turn/keys/{id}/credentials/generate-ice-servers` with `{"ttl": seconds}`;
 * the 201 reply carries `iceServers` as an array: one entry for STUN and one for TURN holding
 * `username` and `credential`.
 * Metered: `GET /api/v1/turn/credentials?apiKey=...`; the reply is an array of entries, each with
 * `urls` (a string or an array) and some of them carrying `username` and `credential`.
 */
import { UpstreamError } from "./errors.js";

const METERED_URL = "https://openrelay.metered.ca/api/v1/turn/credentials";
const CLOUDFLARE_URL = "https://rtc.live.cloudflare.com/v1/turn/keys";

/** أقل وأكبر مدة يقبلها كلاودفلير: ١٠ دقايق لحد ٢٤ ساعة. / The TTL range Cloudflare accepts. */
const MIN_TTL = 600;
const MAX_TTL = 86400;

/** المدة اللي بنطلبها: ساعتين، وده أطول من أي مكالمة دراسية. / The TTL we ask for: two hours. */
export const CALL_TURN_TTL = 7200;

/**
 * مدة الكاش في الـKV: ٥٠ دقيقة، أقل من صلاحية أي توكن بنطلبه (٦٠ دقيقة على الأقل)، فالتوكن اللي
 * بيروح للعميل لسه صالح. / The KV cache life: fifty minutes, shorter than any token we ask for (an
 * hour at least), so what reaches the client is still valid.
 */
const CACHE_TTL = 3000;

/** ستين جوجل العام، بيشتغل من غير مفتاح. / Google's public STUN, which needs no key. */
const STUN_URLS = ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"];

/**
 * بيانات TURN لمكالمة واحدة: `{urls, username, credential, ttl, relay}`، ومع STUN بس بيزيد
 * `may_fail_on_mobile`. اختيار المزود حسب اللي في البيئة: `METERED_API_KEY` الأول، وبعده
 * `TURN_KEY_ID` + `TURN_KEY_API_TOKEN`، ومن غيرهم STUN بس (مش خطأ).
 *
 * TURN credentials for one call: `{urls, username, credential, ttl, relay}`, plus
 * `may_fail_on_mobile` when there is STUN alone. The provider follows the environment:
 * `METERED_API_KEY` first, then `TURN_KEY_ID` + `TURN_KEY_API_TOKEN`, and with neither it is STUN
 * alone (not an error).
 */
export async function turnCredentials(env, ttlSeconds = CALL_TURN_TTL) {
  const ttl = clampTtl(ttlSeconds);
  const meteredKey = (env.METERED_API_KEY || "").trim();
  const keyId = (env.TURN_KEY_ID || "").trim();
  const apiToken = (env.TURN_KEY_API_TOKEN || "").trim();
  const cloudflare = keyId && apiToken ? { keyId, apiToken } : null;

  if (meteredKey) {
    if (!cloudflare) return cached(env, "metered", () => meteredCredentials(meteredKey, ttl));
    // المسار الأساسي وقع: بنجرّب كلاودفلير قبل ما نسيب المكالمة تفشل.
    // The primary path failed: try Cloudflare before letting the call fail.
    try {
      return await cached(env, "metered", () => meteredCredentials(meteredKey, ttl));
    } catch (error) {
      console.log("turn: metered failed, trying cloudflare");
      return cached(env, "cloudflare", () => cloudflareCredentials(cloudflare, ttl));
    }
  }
  if (cloudflare) return cached(env, "cloudflare", () => cloudflareCredentials(cloudflare, ttl));
  return stunOnly();
}

/** بيقرّب المدة المطلوبة لجوه الحدود اللي كلاودفلير بيقبلها. / Clamps the asked TTL into range. */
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
      await kv.put(key, JSON.stringify(fresh), { expirationTtl: CACHE_TTL });
    } catch (error) {
      console.log("turn: cache write failed");
    }
  }
  return fresh;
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
 * من غير أي مفتاح: STUN بس، وعلامة إن المكالمة ممكن تفشل على الموبايل لأن الاتصال محتاج مرحّل
 * ورا شبكات المشغلين. / With no key: STUN alone, and a flag saying the call may fail on mobile
 * because a connection behind carrier networks needs a relay.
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
