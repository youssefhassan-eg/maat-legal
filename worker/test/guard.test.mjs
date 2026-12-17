/**
 * حارس المساعد قبل ما الطلب يوصل للمساعد نفسه: حساب موقوف بالـuid بيرجع 403، والحد اليومي لكل حساب
 * بيرجع 429 برسالة تقول إن الحد يومي مش ساعي. العدّاد مفتاحه `rl:day:<uid>:<تاريخ مصر>`.
 *
 * The guard before the request reaches the assistant itself: a blocked uid gets 403, and the daily
 * per-account cap gets 429 with a line that says the cap is daily, not hourly. The counter's key is
 * `rl:day:<uid>:<Cairo date>`. Above it sits the whole project's cap (`rl:project:<Cairo date>`),
 * with one alert line a day when usage crosses its share, and a request is refused outright when
 * the assistant's own instruction is not configured on the server.
 */
import test from "node:test";
import assert from "node:assert/strict";
import {
  createWorker,
  cairoDay,
  DEFAULT_DAILY_LIMIT,
  DEFAULT_PROJECT_DAILY_LIMIT,
  PROJECT_ALERT_SHARE
} from "../router.js";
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

/** بيمسك سطور console.log وقت الاختبار. / Captures console.log lines while a test runs. */
function captureLog() {
  const lines = [];
  const original = console.log;
  console.log = (...args) => lines.push(args.join(" "));
  return { lines, restore: () => { console.log = original; } };
}

test("a missing assistant instruction refuses the request before anything is counted", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ ASSISTANT_PROMPT: "   " });
  let forwarded = 0;
  const realFetch = globalThis.fetch;
  globalThis.fetch = (...args) => { forwarded++; return realFetch(...args); };
  const log = captureLog();
  try {
    const res = await worker().fetch(post({ user: "سؤال" }), env, {});
    assert.equal(res.status, 500);
    const body = await res.json();
    assert.equal(body.error.code, "not_configured");
    assert.match(body.error.message_ar, /مش متظبطة/);
  } finally {
    log.restore();
    globalThis.fetch = realFetch;
  }
  assert.equal(forwarded, 0, "the assistant is never called without its instruction");
  assert.equal(await env.RATE.get("rl:day:uid-1:" + cairoDay()), null, "no question is counted");
  assert.equal(await env.RATE.get("rl:project:" + cairoDay()), null, "and the project is not charged");
  assert.ok(log.lines.some((line) => line.includes("prompt is not configured")), log.lines.join("\n"));
});

test("the project cap refuses every account once the whole project reaches it", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ DAILY_LIMIT: "10", PROJECT_DAILY_LIMIT: "2" });
  const w = worker();
  for (let i = 0; i < 2; i++) {
    const res = await w.fetch(post({ user: "سؤال" }), env, {});
    assert.notEqual(res.status, 429, "call " + (i + 1) + " is inside the project cap");
  }
  assert.equal(await env.RATE.get("rl:project:" + cairoDay()), "2");
  // حساب تاني خالص بيتقفل كمان: السقف للمشروع، مش للحساب.
  // A different account is refused too: the cap belongs to the project, not to the account.
  const other = await worker("uid-2").fetch(post({ user: "سؤال" }), env, {});
  assert.equal(other.status, 429);
  const body = await other.json();
  assert.equal(body.error.code, "project_limit");
  assert.match(body.error.message_ar, /الاستخدام/);
  // والعدادات مابتزيدش على الطلب المرفوض.
  // And the counters do not move on the refused request.
  assert.equal(await env.RATE.get("rl:project:" + cairoDay()), "2");
  assert.equal(await env.RATE.get("rl:day:uid-2:" + cairoDay()), null);
});

test("an account at its own cap does not charge the project counter", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ DAILY_LIMIT: "1", PROJECT_DAILY_LIMIT: "10" });
  await worker().fetch(post({ user: "سؤال" }), env, {});
  const refused = await worker().fetch(post({ user: "سؤال" }), env, {});
  assert.equal(refused.status, 429);
  assert.equal((await refused.json()).error.code, "daily_limit");
  assert.equal(await env.RATE.get("rl:project:" + cairoDay()), "1");
});

test("the alert line is written once, when usage crosses the share of the project cap", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ DAILY_LIMIT: "10", PROJECT_DAILY_LIMIT: "10" });
  const alertAt = Math.ceil(10 * PROJECT_ALERT_SHARE);
  const log = captureLog();
  const w = worker();
  try {
    for (let i = 1; i <= alertAt + 2; i++) {
      const res = await w.fetch(post({ user: "سؤال" }), env, {});
      assert.notEqual(res.status, 429, "call " + i + " is inside the cap");
    }
  } finally {
    log.restore();
  }
  const alerts = log.lines.filter((line) => line.includes("project daily usage alert"));
  assert.equal(alerts.length, 1, "one alert line a day, not one per request: " + log.lines.join("\n"));
  assert.match(alerts[0], new RegExp("project daily usage alert: " + alertAt + " of 10"));
  assert.equal(await env.RATE.get("alert:project:" + cairoDay()), "1");
});

test("the project counter is keyed on the Cairo day", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ PROJECT_DAILY_LIMIT: "10" });
  await worker().fetch(post({ user: "سؤال" }), env, {});
  const keys = [...env.__kv.keys()];
  assert.ok(keys.includes("rl:project:" + cairoDay()), keys.join(", "));
});

test("the default project cap is above one account's day, and the share is under it", async () => {
  assert.ok(DEFAULT_PROJECT_DAILY_LIMIT > DEFAULT_DAILY_LIMIT * 10, "the project cap covers many accounts");
  assert.ok(PROJECT_ALERT_SHARE > 0 && PROJECT_ALERT_SHARE < 1, "the alert comes before the cap closes");
});
