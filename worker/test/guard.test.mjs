/**
 * حارس المساعد قبل ما الطلب يوصل للمساعد نفسه: حساب موقوف بالـuid بيرجع 403، والحد اليومي لكل حساب
 * بيرجع 429 برسالة تقول إن الحد يومي مش ساعي. العدّاد مفتاحه `rl:day:<uid>:<تاريخ مصر>`.
 *
 * The guard before the request reaches the assistant itself: a blocked uid gets 403, and the daily
 * per-account cap gets 429 with a line that says the cap is daily, not hourly. The counter's key is
 * `rl:day:<uid>:<Cairo date>`.
 */
import test from "node:test";
import assert from "node:assert/strict";
import { createWorker, cairoDay, DEFAULT_DAILY_LIMIT } from "../router.js";
import { installFetch, makeEnv, makeStore } from "./fake.mjs";

const BASE = "https://maat-assistant.maat-legal.workers.dev";

function post(body) {
  return new Request(BASE + "/v1/answer", {
    method: "POST",
    headers: { "content-type": "application/json", authorization: "Bearer token" },
    body: JSON.stringify(body)
  });
}

function worker(uid = "uid-1") {
  return createWorker({ verify: async () => ({ sub: uid }) });
}

test("a blocked account is refused before the assistant sees it", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv();
  await env.RATE.put("blk:uid-1", "1");
  const res = await worker().fetch(post({ user: "سؤال" }), env, {});
  assert.equal(res.status, 403);
  assert.equal((await res.json()).error.code, "blocked_user");
});

test("the daily cap counts per uid and refuses the request after the limit", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ DAILY_LIMIT: "2" });
  const w = worker();
  for (let i = 0; i < 2; i++) {
    const res = await w.fetch(post({ user: "سؤال" }), env, {});
    assert.notEqual(res.status, 429, "call " + (i + 1) + " must pass the daily guard");
  }
  const res = await w.fetch(post({ user: "سؤال" }), env, {});
  assert.equal(res.status, 429);
  const body = await res.json();
  assert.equal(body.error.code, "daily_limit");
  assert.match(body.error.message_ar, /بكرة/);
  assert.equal(await env.RATE.get("rl:day:uid-1:" + cairoDay()), "2");
});

test("another account is not affected by the first account's daily count", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ DAILY_LIMIT: "1" });
  await worker("uid-1").fetch(post({ user: "سؤال" }), env, {});
  const first = await worker("uid-1").fetch(post({ user: "سؤال" }), env, {});
  const second = await worker("uid-2").fetch(post({ user: "سؤال" }), env, {});
  assert.equal(first.status, 429);
  assert.notEqual(second.status, 429);
});

test("the default daily cap is sixty, and the day key uses the Cairo date", async () => {
  assert.equal(DEFAULT_DAILY_LIMIT, 60);
  // ١٥ ديسمبر ٢٠٢٦ الساعة ٢٣:٣٠ جرينتش = ١٦ ديسمبر ٠١:٣٠ في القاهرة.
  // 15 Dec 2026 23:30 UTC is 16 Dec 01:30 in Cairo.
  assert.equal(cairoDay(new Date("2026-12-15T23:30:00Z")), "2026-12-16");
  assert.equal(cairoDay(new Date("2026-12-15T21:30:00Z")), "2026-12-15");
});
