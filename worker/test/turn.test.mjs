/**
 * اختبارات توكن TURN: اختيار المزود حسب البيئة، وشكل الرد، والكاش، وحالة مفيش أي مفتاح.
 * TURN credential tests: provider choice by environment, the reply shape, the cache, and the no-key
 * case.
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
  return makeEnv({ METERED_API_KEY: "", TURN_KEY_ID: "", TURN_KEY_API_TOKEN: "" });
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
