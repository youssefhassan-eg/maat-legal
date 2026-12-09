/**
 * اختبارات توكن TURN: اختيار المزود حسب البيئة، وشكل الرد، والكاش، وحالة مفيش أي مفتاح، وTurnix
 * بتفاصيله: الـregion المثبّت، والـ422، والـ429، والكاش اللي مابيعيشش أطول من التوكن.
 * TURN credential tests: provider choice by environment, the reply shape, the cache, the no-key case,
 * and Turnix in detail: the pinned region, the 422, the 429, and a cache that never outlives the
 * token.
 */
import test from "node:test";
import assert from "node:assert/strict";

import { CALL_TURN_TTL, turnCredentials } from "../turn.js";
import { installFetch, makeEnv, makeStore } from "./fake.mjs";

const METERED_URLS = [
  "stun:stun.relay.metered.ca:80",
  "turn:global.relay.metered.ca:80",
  "turn:global.relay.metered.ca:80?transport=tcp",
  "turns:global.relay.metered.ca:443?transport=tcp"
];

const TURNIX_URL = "https://turnix.io/api/v1/credentials/ice";

const TURNIX_URLS = [
  "stun:stun.turnix.io:3478",
  "turn:eu-central.turnix.io:3478?transport=udp",
  "turns:eu-central.turnix.io:443?transport=tcp"
];

const CLOUDFLARE_URLS = [
  "stun:stun.cloudflare.com:3478",
  "stun:stun.cloudflare.com:443",
  "turn:turn.cloudflare.com:3478?transport=udp",
  "turns:turn.cloudflare.com:5349?transport=tcp"
];

/** بيئة فيها مفتاح Metered وكمان مفتاحي كلاودفلير. / An env with the Metered key and both Cloudflare keys. */
async function bothKeys(overrides = {}) {
  return makeEnv(Object.assign({ METERED_API_KEY: "metered-key" }, overrides));
}

/** بيئة مفيش فيها أي مفتاح TURN. / An env with no TURN key at all. */
async function noKeys() {
  return makeEnv({ TURNIX_TOKEN: "", METERED_API_KEY: "", TURN_KEY_ID: "", TURN_KEY_API_TOKEN: "" });
}

/** بيئة فيها مفتاح Turnix. / An env with the Turnix token. */
async function turnixEnv(overrides = {}) {
  return makeEnv(Object.assign({ TURNIX_TOKEN: "turnix-token" }, overrides));
}

/** الطلبات اللي راحت لمزود واحد. / The requests that went to one provider. */
function callsTo(log, part) {
  return log.filter((entry) => entry.url.includes(part));
}

test("Metered is the primary path when its key is set, even with Cloudflare keys present", async () => {
  const log = installFetch({ store: makeStore() });
  const turn = await turnCredentials(await bothKeys());

  assert.deepEqual(turn.urls, METERED_URLS);
  assert.equal(turn.username, "metered-user");
  assert.equal(turn.credential, "metered-credential");
  assert.equal(turn.ttl, CALL_TURN_TTL);
  assert.equal(turn.relay, true);
  assert.equal(turn.may_fail_on_mobile, undefined);

  // نداء واحد لـMetered بمفتاحه في الاستعلام، ومفيش نداء لكلاودفلير.
  // One call to Metered with its key in the query, and no Cloudflare call.
  const calls = log.filter((entry) => entry.url.includes("openrelay.metered.ca"));
  assert.equal(calls.length, 1);
  assert.ok(calls[0].url.includes("apiKey=metered-key"));
  assert.equal(calls[0].method, "GET");
  assert.ok(!log.some((entry) => entry.url.includes("rtc.live.cloudflare.com")));
});

test("the Metered reply is flattened: string urls, one username and credential, no duplicates", async () => {
  installFetch({ store: makeStore() });
  const turn = await turnCredentials(await bothKeys());

  // أربع عناصر في الرد، كل واحد `urls` نص، والنتيجة أربع عناوين مرة واحدة كل واحد.
  // Four entries in the reply, each with a string `urls`, and the result is four addresses once each.
  assert.equal(turn.urls.length, 4);
  assert.equal(new Set(turn.urls).size, 4);
  assert.ok(turn.urls.includes("stun:stun.relay.metered.ca:80"));
  assert.ok(turn.urls.includes("turns:global.relay.metered.ca:443?transport=tcp"));
});

test("Cloudflare is the path when only its two keys are set", async () => {
  const log = installFetch({ store: makeStore() });
  const env = await makeEnv();
  const turn = await turnCredentials(env);

  assert.deepEqual(turn.urls, CLOUDFLARE_URLS);
  assert.equal(turn.username, "turn-user");
  assert.equal(turn.credential, "turn-credential");
  assert.equal(turn.ttl, CALL_TURN_TTL);
  assert.equal(turn.relay, true);
  assert.ok(!log.some((entry) => entry.url.includes("openrelay.metered.ca")));
});

test("the second call reads the token from the KV instead of calling the provider again", async () => {
  const log = installFetch({ store: makeStore() });
  const env = await bothKeys();

  const first = await turnCredentials(env);
  const second = await turnCredentials(env);

  assert.deepEqual(second, first);
  assert.equal(log.filter((entry) => entry.url.includes("openrelay.metered.ca")).length, 1);
  // المفتاح في الـKV باسم المزود، والقيمة JSON للتوكن. / The KV key is named after the provider.
  assert.ok(env.__kv.has("turn:metered"));
  assert.deepEqual(JSON.parse(env.__kv.get("turn:metered")), first);
});

test("a cached token with no username is ignored and the provider is called again", async () => {
  const log = installFetch({ store: makeStore() });
  const env = await bothKeys();
  env.__kv.set("turn:metered", JSON.stringify({ urls: ["stun:stun.relay.metered.ca:80"], username: "", credential: "" }));

  const turn = await turnCredentials(env);
  assert.equal(turn.username, "metered-user");
  assert.equal(log.filter((entry) => entry.url.includes("openrelay.metered.ca")).length, 1);
});

test("Metered failing falls back to Cloudflare when its keys are there", async () => {
  const log = installFetch({ store: makeStore(), meteredError: { status: 500, body: { error: "boom" } } });
  const env = await bothKeys();
  const turn = await turnCredentials(env);

  assert.deepEqual(turn.urls, CLOUDFLARE_URLS);
  assert.equal(turn.username, "turn-user");
  assert.equal(turn.relay, true);
  assert.ok(log.some((entry) => entry.url.includes("openrelay.metered.ca")));
  assert.ok(log.some((entry) => entry.url.includes("rtc.live.cloudflare.com")));
  // اللي وقع مابيتكتبش في الكاش، واللي نجح بيتكتب باسم مزوّده. / What failed is not cached, and what
  // succeeded is cached under its own provider.
  assert.ok(!env.__kv.has("turn:metered"));
  assert.ok(env.__kv.has("turn:cloudflare"));
});

test("Metered failing with no Cloudflare keys is an upstream error, not a silent STUN reply", async () => {
  installFetch({ store: makeStore(), meteredError: { status: 500, body: { error: "boom" } } });
  const env = await makeEnv({ METERED_API_KEY: "metered-key", TURN_KEY_ID: "", TURN_KEY_API_TOKEN: "" });

  await assert.rejects(
    () => turnCredentials(env),
    (error) => error.name === "UpstreamError" && /metered HTTP 500/.test(error.message)
  );
});

test("no key at all: STUN alone, no error, and the flag that the call may fail on mobile", async () => {
  const log = installFetch({ store: makeStore() });
  const turn = await turnCredentials(await noKeys());

  assert.ok(turn.urls.length >= 1);
  for (const url of turn.urls) assert.ok(url.startsWith("stun:"), url);
  assert.equal(turn.username, "");
  assert.equal(turn.credential, "");
  assert.equal(turn.relay, false);
  assert.equal(turn.may_fail_on_mobile, true);
  assert.equal(turn.ttl, 0);
  assert.equal(log.length, 0);
});

test("the asked TTL is clamped into the range the providers accept", async () => {
  installFetch({ store: makeStore() });
  assert.equal((await turnCredentials(await bothKeys(), 100)).ttl, 600);
  installFetch({ store: makeStore() });
  assert.equal((await turnCredentials(await bothKeys(), 999999)).ttl, 86400);
});

test("Turnix is the primary path when its token is set, even with Metered and Cloudflare keys there", async () => {
  const log = installFetch({ store: makeStore() });
  const env = await turnixEnv({ METERED_API_KEY: "metered-key" });
  const turn = await turnCredentials(env);

  assert.deepEqual(turn.urls, TURNIX_URLS);
  assert.equal(turn.username, "turnix-user");
  assert.equal(turn.credential, "turnix-credential");
  assert.equal(turn.relay, true);
  assert.equal(turn.may_fail_on_mobile, undefined);
  // المدة اللي في الرد هي اللي التوكن بيعيشها، مش اللي طلبناها.
  // The life in the reply is what the token lives, not what we asked for.
  assert.ok(turn.ttl > 500 && turn.ttl <= 600, `ttl ${turn.ttl}`);
  assert.equal(typeof turn.expiresAt, "string");

  const requests = callsTo(log, "turnix.io");
  assert.equal(requests.length, 1);
  assert.equal(requests[0].method, "POST");
  assert.equal(requests[0].url, TURNIX_URL);
  assert.equal(requests[0].headers.authorization, "Bearer turnix-token");
  assert.equal(requests[0].headers["content-type"], "application/json");
  // الـregion مثبّت في الجسم، ومفيش room ولا عنوان عميل لأننا مابعتيناهمش.
  // The region is pinned in the body, with no room and no client address because we sent neither.
  assert.deepEqual(JSON.parse(requests[0].body), { ttl: 600, fixed_region: "eu-central" });
  assert.equal(callsTo(log, "openrelay.metered.ca").length, 0);
  assert.equal(callsTo(log, "rtc.live.cloudflare.com").length, 0);
});

test("the call id and the client's address go with the Turnix request when we know them", async () => {
  const log = installFetch({ store: makeStore() });
  const turn = await turnCredentials(await turnixEnv(), CALL_TURN_TTL, {
    clientIp: "203.0.113.9",
    room: "call-42"
  });

  const request = callsTo(log, "turnix.io")[0];
  assert.equal(request.headers["x-turn-client-ip"], "203.0.113.9");
  assert.deepEqual(JSON.parse(request.body), { ttl: 600, fixed_region: "eu-central", room: "call-42" });
  assert.equal(turn.username, "turnix-user");
});

test("a 422 on the pinned region retries once with preferred_region instead of fixed_region", async () => {
  const log = installFetch({
    store: makeStore(),
    turnixError: [{ status: 422, body: { error: "region_not_available" } }]
  });
  const turn = await turnCredentials(await turnixEnv());

  const requests = callsTo(log, "turnix.io");
  assert.equal(requests.length, 2, "one retry, not a loop");
  assert.deepEqual(JSON.parse(requests[0].body), { ttl: 600, fixed_region: "eu-central" });
  assert.deepEqual(JSON.parse(requests[1].body), { ttl: 600, preferred_region: "eu-central" });
  assert.deepEqual(turn.urls, TURNIX_URLS);
});

test("a 429 is the monthly quota used up: STUN alone, no error, and no other provider is spent", async () => {
  const log = installFetch({ store: makeStore(), turnixError: { status: 429, body: { error: "quota_exceeded" } } });
  const env = await turnixEnv({ METERED_API_KEY: "metered-key" });
  const turn = await turnCredentials(env);

  assert.equal(turn.relay, false);
  assert.equal(turn.may_fail_on_mobile, true);
  assert.equal(turn.username, "");
  assert.equal(turn.credential, "");
  assert.equal(turn.ttl, 0);
  for (const url of turn.urls) assert.ok(url.startsWith("stun:"), url);
  assert.equal(callsTo(log, "turnix.io").length, 1);
  assert.equal(callsTo(log, "openrelay.metered.ca").length, 0, "the fallbacks are not spent on a quota that is gone");
  assert.equal(callsTo(log, "rtc.live.cloudflare.com").length, 0);
});

test("the Turnix token is cached under its own key, and the cache never outlives expiresAt", async () => {
  const log = installFetch({ store: makeStore(), turnixExpiresIn: 300 });
  const env = await turnixEnv();

  const first = await turnCredentials(env);
  const second = await turnCredentials(env);

  assert.deepEqual(second, first);
  assert.equal(callsTo(log, "turnix.io").length, 1);
  assert.ok(env.__kv.has("turn:turnix"));
  assert.deepEqual(JSON.parse(env.__kv.get("turn:turnix")), first);
  const written = env.__kvOptions.get("turn:turnix");
  assert.ok(written && typeof written.expirationTtl === "number", "the cache carries a life");
  assert.ok(
    written.expirationTtl <= 300 - 60,
    `the cache must end before the token does: ${written.expirationTtl}`
  );
  assert.ok(written.expirationTtl >= 60, `and not be uselessly short: ${written.expirationTtl}`);
});

test("Turnix failing falls back to Metered when its key is there", async () => {
  const log = installFetch({ store: makeStore(), turnixError: { status: 500, body: { error: "boom" } } });
  const env = await turnixEnv({ METERED_API_KEY: "metered-key" });
  const turn = await turnCredentials(env);

  assert.equal(turn.username, "metered-user");
  assert.equal(turn.relay, true);
  assert.equal(callsTo(log, "turnix.io").length, 1);
  assert.equal(callsTo(log, "openrelay.metered.ca").length, 1);
  assert.equal(env.__kv.has("turn:turnix"), false, "what failed is not cached");
});

test("Turnix failing with nothing else configured is an upstream error, not a silent STUN reply", async () => {
  installFetch({ store: makeStore(), turnixError: { status: 500, body: { error: "boom" } } });
  const env = await makeEnv({ TURNIX_TOKEN: "turnix-token", METERED_API_KEY: "", TURN_KEY_ID: "", TURN_KEY_API_TOKEN: "" });
  await assert.rejects(
    () => turnCredentials(env),
    (error) => error.name === "UpstreamError" && /turnix HTTP 500/.test(error.message)
  );
});
