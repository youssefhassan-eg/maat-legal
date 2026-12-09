/**
 * توكن TURN من كلاودفلير: المفتاح بيفضل على السيرفر، والعميل بياخد اسم مستخدم وكلمة سر قصيرين
 * العمر. المستند الرسمي: `POST /v1/turn/keys/{id}/credentials/generate-ice-servers` بجسم
 * `{"ttl": ثواني}`، والرد ٢٠١ فيه `iceServers` مصفوفة: عنصر للـSTUN وعنصر للـTURN فيه
 * `username` و`credential`.
 *
 * Cloudflare TURN credentials: the key stays on the server and the client gets a short-lived
 * username and password. The documented call is `POST /v1/turn/keys/{id}/credentials/generate-ice-servers`
 * with `{"ttl": seconds}`; the 201 reply carries `iceServers` as an array: one entry for STUN and one
 * for TURN holding `username` and `credential`.
 */
import { ConfigError, UpstreamError } from "./errors.js";

const TURN_URL = "https://rtc.live.cloudflare.com/v1/turn/keys";

/** أقل وأكبر مدة يقبلها كلاودفلير: ١٠ دقايق لحد ٢٤ ساعة. / The TTL range Cloudflare accepts. */
const MIN_TTL = 600;
const MAX_TTL = 86400;

/** المدة اللي بنطلبها: ساعتين، وده أطول من أي مكالمة دراسية. / The TTL we ask for: two hours. */
export const CALL_TURN_TTL = 7200;

/**
 * بيانات TURN لمكالمة واحدة: `{urls, username, credential, ttl}`. بترمي ConfigError لو المفتاحين
 * مش متظبطين، وUpstreamError لو كلاودفلير رد بغير المتوقع.
 *
 * TURN credentials for one call: `{urls, username, credential, ttl}`. Throws ConfigError when the
 * two secrets are missing, and UpstreamError when Cloudflare answers wrong.
 */
export async function turnCredentials(env, ttlSeconds = CALL_TURN_TTL) {
  const keyId = (env.TURN_KEY_ID || "").trim();
  const apiToken = (env.TURN_KEY_API_TOKEN || "").trim();
  if (!keyId || !apiToken) throw new ConfigError("turn: TURN_KEY_ID or TURN_KEY_API_TOKEN is missing");

  const asked = Number(ttlSeconds);
  const ttl = Math.min(MAX_TTL, Math.max(MIN_TTL, Number.isFinite(asked) && asked > 0 ? asked : CALL_TURN_TTL));

  const res = await fetch(`${TURN_URL}/${encodeURIComponent(keyId)}/credentials/generate-ice-servers`, {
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
  const urls = [];
  for (const server of servers) {
    const list = Array.isArray(server?.urls) ? server.urls : server?.urls ? [server.urls] : [];
    for (const url of list) if (typeof url === "string" && url && !urls.includes(url)) urls.push(url);
  }
  const withSecret = servers.find((s) => s && s.username && s.credential) || {};
  if (!urls.length || !withSecret.username || !withSecret.credential) {
    throw new UpstreamError("turn: reply carried no usable credentials");
  }
  return { urls, username: withSecret.username, credential: withSecret.credential, ttl };
}
