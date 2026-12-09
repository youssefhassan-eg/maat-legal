/**
 * عقد مسارات المكالمات التلاتة: مين مسموح له، وإيه اللي بيتكتب في Firestore، وإيه اللي بيوصل
 * للجهاز في FCM، وشكل توكن TURN، وكل كود خطأ في عقده.
 *
 * The contract of the three call routes: who is allowed, what lands in Firestore, what reaches the
 * device through FCM, the shape of the TURN credentials, and every error code in its contract.
 *
 * التشغيل: node --test worker/
 */
import test from "node:test";
import assert from "node:assert/strict";
import { handleCallAnswer, handleCallStart, handleTurn } from "../calls.js";
import { resetTokenCache } from "../google.js";
import { installFetch, makeEnv, makeStore } from "./fake.mjs";

const CALLER = "student-1";
const FRIEND = "friend-1";
const TEACHER = "teacher-1";
const STRANGER = "stranger-1";
const PAIR = [CALLER, FRIEND].sort().join("_");
const FCM = "fcm.googleapis.com";

function seed(extra = {}) {
  return makeStore(Object.assign({
    [`users/${CALLER}`]: { name: "يوسف", email: "yousef@example.com", codeType: "student" },
    [`users/${FRIEND}`]: { name: "صديق", email: "friend@example.com", codeType: "student" },
    [`users/${TEACHER}`]: { name: "أ. أحمد", email: "Teacher@Example.com", codeType: "teacher" },
    [`users/${STRANGER}`]: { name: "غريب", email: "stranger@example.com", codeType: "student" },
    [`users/${FRIEND}/devices/phone`]: { token: "device-token-friend" },
    [`users/${TEACHER}/devices/phone`]: { token: "device-token-teacher" },
    [`users/${STRANGER}/devices/phone`]: { token: "device-token-stranger" },
    "teachers/teacher@example.com": { approved: true },
    [`connections/${PAIR}`]: { a: FRIEND, b: CALLER, status: "friends" }
  }, extra));
}

function request(path, body) {
  return new Request("https://maat-assistant.maat-legal.workers.dev" + path, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: "Bearer test-token" },
    body: JSON.stringify(body)
  });
}

const claims = (uid) => ({ sub: uid });

async function start(env, uid, calleeUid) {
  return handleCallStart(request("/call/start", { calleeUid }), env, claims(uid));
}

function fcmMessage(log) {
  const entry = log.find((item) => item.url.includes(FCM));
  assert.ok(entry, "FCM was never called");
  return JSON.parse(entry.body).message;
}

// ---------- /call/start ----------

test("a student calls a friend: the call is created, the phone is rung, and TURN comes back", async () => {
  resetTokenCache();
  const store = seed();
  const log = installFetch({ store });

  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 200);
  const body = await res.json();

  assert.equal(typeof body.callId, "string");
  assert.ok(body.callId.length > 10);
  assert.equal(body.calleeName, "صديق");
  assert.deepEqual(body.turn, {
    urls: [
      "stun:stun.cloudflare.com:3478",
      "stun:stun.cloudflare.com:443",
      "turn:turn.cloudflare.com:3478?transport=udp",
      "turns:turn.cloudflare.com:5349?transport=tcp"
    ],
    username: "turn-user",
    credential: "turn-credential",
    ttl: 7200,
    relay: true
  });

  const call = store.get(`calls/${body.callId}`);
  assert.equal(call.status, "ringing");
  assert.equal(call.callerUid, CALLER);
  assert.equal(call.calleeUid, FRIEND);
  assert.deepEqual(call.participants, [CALLER, FRIEND]);
  assert.equal(call.callerName, "يوسف");
  assert.equal(call.callerRole, "student");
  assert.equal(call.calleeRole, "student");
  assert.equal(typeof call.createdAt, "number");
  assert.ok(call.expiresAt > Date.now() && call.expiresAt < Date.now() + 120000);

  const message = fcmMessage(log);
  assert.equal(message.token, "device-token-friend");
  assert.equal(message.android.priority, "high");
  assert.equal(message.data.callId, body.callId);
  assert.equal(message.data.callerName, "يوسف");
  assert.equal(message.data.callerRole, "student");
  assert.equal(message.data.type, "call");

  const text = JSON.stringify(body);
  assert.ok(!text.includes("turn-key-secret"));
  assert.ok(!text.includes("PRIVATE KEY"));
  assert.ok(!text.includes("sa-access-token"));
});

test("a student calls a teacher without being friends: allowed", async () => {
  resetTokenCache();
  const log = installFetch({ store: seed() });
  const res = await start(await makeEnv(), CALLER, TEACHER);
  assert.equal(res.status, 200);
  assert.equal(fcmMessage(log).token, "device-token-teacher");
});

test("a teacher calls a student they are not friends with: allowed", async () => {
  resetTokenCache();
  // الطالب عنده جهاز مسجل، فالمانع الوحيد اللي بيتجرّب هنا هو الصلاحية.
  // The student has a registered device, so the only gate under test here is permission.
  installFetch({ store: seed() });
  const res = await start(await makeEnv(), TEACHER, STRANGER);
  assert.equal(res.status, 200);
});

test("two strangers who are not teachers: 403 forbidden", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const res = await start(await makeEnv(), CALLER, STRANGER);
  assert.equal(res.status, 403);
  assert.equal((await res.json()).error.code, "forbidden");
});

test("a pending connection is not a friendship: 403", async () => {
  resetTokenCache();
  installFetch({ store: seed({ [`connections/${PAIR}`]: { a: FRIEND, b: CALLER, status: "pending" } }) });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 403);
});

test("a callee already ringing: 409 conflict, and nothing new is created", async () => {
  resetTokenCache();
  const store = seed({
    "calls/busy-one": { status: "ringing", participants: [FRIEND, "x"], expiresAt: Date.now() + 60000 }
  });
  installFetch({ store });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "conflict");
  assert.equal([...store.keys()].filter((key) => key.startsWith("calls/")).length, 1);
});

test("a ringing call that ran past its 90 seconds does not block a new one", async () => {
  resetTokenCache();
  const store = seed({
    "calls/stale": { status: "ringing", participants: [FRIEND, "x"], expiresAt: Date.now() - 1000 }
  });
  installFetch({ store });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 200);
});

test("an accepted call blocks a second one", async () => {
  resetTokenCache();
  const store = seed({
    "calls/live": { status: "accepted", participants: [CALLER, "x"], expiresAt: Date.now() + 3600000 }
  });
  installFetch({ store });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 409);
});

test("a callee with no device token: 404 callee_unreachable", async () => {
  resetTokenCache();
  const store = seed();
  store.delete(`users/${FRIEND}/devices/phone`);
  installFetch({ store });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_unreachable");
});

test("a token on the account document is used when there is no devices collection", async () => {
  resetTokenCache();
  const store = seed();
  store.delete(`users/${FRIEND}/devices/phone`);
  store.set(`users/${FRIEND}`, Object.assign({}, store.get(`users/${FRIEND}`), { fcmToken: "field-token" }));
  const log = installFetch({ store });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 200);
  assert.equal(fcmMessage(log).token, "field-token");
});

test("a callee with no account: 404 callee_not_found", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const res = await start(await makeEnv(), CALLER, "ghost");
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_not_found");
});

test("a suspended callee: 403", async () => {
  resetTokenCache();
  const store = seed();
  store.set(`users/${FRIEND}`, Object.assign({}, store.get(`users/${FRIEND}`), { suspended: true }));
  installFetch({ store });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 403);
});

test("calling yourself, or with no calleeUid: 400 bad_request", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const env = await makeEnv();
  assert.equal((await start(env, CALLER, CALLER)).status, 400);
  assert.equal((await start(env, CALLER, "")).status, 400);
});

test("a dead device token from FCM: 404 callee_unreachable, and the call is marked failed", async () => {
  resetTokenCache();
  const store = seed();
  installFetch({
    store,
    fcmError: {
      status: 404,
      body: JSON.stringify({ error: { status: "NOT_FOUND", details: [{ errorCode: "UNREGISTERED" }] } })
    }
  });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_unreachable");
  const calls = [...store.keys()].filter((key) => key.startsWith("calls/"));
  assert.equal(calls.length, 1);
  assert.equal(store.get(calls[0]).status, "failed");
});

test("over the hourly limit: 429 rate_limited", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const env = await makeEnv();
  env.__kv.set(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`, "30");
  const res = await start(env, CALLER, FRIEND);
  assert.equal(res.status, 429);
  assert.equal((await res.json()).error.code, "rate_limited");
});

test("no TURN keys at all: the call still starts, with STUN alone and the mobile warning", async () => {
  resetTokenCache();
  const store = seed();
  const log = installFetch({ store });
  const env = await makeEnv({ TURNIX_TOKEN: "", TURN_KEY_ID: "", TURN_KEY_API_TOKEN: "", METERED_API_KEY: "" });
  const res = await start(env, CALLER, FRIEND);
  assert.equal(res.status, 200);
  const body = await res.json();

  // مفيش مرحّل، فالمكالمة مابتفشلش عند البدء، بس الرد بيقول إنها ممكن تفشل على الموبايل.
  // With no relay the start does not fail, but the reply says the call may fail on mobile.
  assert.equal(body.turn.relay, false);
  assert.equal(body.turn.may_fail_on_mobile, true);
  assert.equal(body.turn.username, "");
  assert.equal(body.turn.credential, "");
  assert.ok(body.turn.urls.length >= 1);
  for (const url of body.turn.urls) assert.ok(url.startsWith("stun:"), url);

  // المكالمة اتسجلت واتصلت فعلًا، ومفيش نداء لمزود TURN.
  // The call was stored and rung for real, and no TURN provider was called.
  const call = store.get(`calls/${body.callId}`);
  assert.equal(call.status, "ringing");
  assert.equal(fcmMessage(log).data.callId, body.callId);
  assert.ok(!log.some((entry) => entry.url.includes("openrelay.metered.ca")));
  assert.ok(!log.some((entry) => entry.url.includes("rtc.live.cloudflare.com")));
});

// ---------- /call/answer ----------

function ringingCall(store, id = "call-1", overrides = {}) {
  store.set(`calls/${id}`, Object.assign({
    callId: id,
    callerUid: CALLER,
    calleeUid: FRIEND,
    participants: [CALLER, FRIEND],
    status: "ringing",
    createdAt: Date.now(),
    expiresAt: Date.now() + 60000
  }, overrides));
  return id;
}

test("the callee answers: accepted, a fresh TURN token, and a two hour ceiling", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store);
  installFetch({ store });
  const res = await handleCallAnswer(request("/call/answer", { callId: id }), await makeEnv(), claims(FRIEND));
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.turn.ttl, 7200);
  assert.equal(body.turn.username, "turn-user");
  const call = store.get(`calls/${id}`);
  assert.equal(call.status, "accepted");
  assert.equal(typeof call.answeredAt, "number");
  assert.ok(call.expiresAt > Date.now() + 7000000);
});

test("the caller cannot answer their own call: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store);
  installFetch({ store });
  const res = await handleCallAnswer(request("/call/answer", { callId: id }), await makeEnv(), claims(CALLER));
  assert.equal(res.status, 403);
});

test("answering a call that does not exist: 404 call_not_found", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const res = await handleCallAnswer(request("/call/answer", { callId: "nope" }), await makeEnv(), claims(FRIEND));
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "call_not_found");
});

test("answering a call that already stopped ringing: 409 call_not_ringing", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-2", { status: "accepted" });
  installFetch({ store });
  const res = await handleCallAnswer(request("/call/answer", { callId: id }), await makeEnv(), claims(FRIEND));
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "call_not_ringing");
});

// ---------- /turn ----------

test("/turn gives a participant fresh credentials for two hours", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-3", { status: "accepted" });
  installFetch({ store });
  const res = await handleTurn(request("/turn", { callId: id }), await makeEnv(), claims(CALLER));
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.turn.ttl, 7200);
  assert.ok(body.turn.urls.some((url) => url.startsWith("turn:")));
});

test("/turn for somebody outside the call: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-4", { status: "accepted" });
  installFetch({ store });
  const res = await handleTurn(request("/turn", { callId: id }), await makeEnv(), claims(STRANGER));
  assert.equal(res.status, 403);
});

test("/turn for a call that ended: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-5", { status: "ended" });
  installFetch({ store });
  const res = await handleTurn(request("/turn", { callId: id }), await makeEnv(), claims(CALLER));
  assert.equal(res.status, 403);
});

test("/turn over the hourly limit: 429", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-6", { status: "accepted" });
  installFetch({ store });
  const env = await makeEnv();
  env.__kv.set(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`, "30");
  const res = await handleTurn(request("/turn", { callId: id }), env, claims(CALLER));
  assert.equal(res.status, 429);
});
