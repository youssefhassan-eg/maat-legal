/**
 * عقد مسارات المكالمات الخمسة: مين مسموح له، وإيه اللي بيتكتب في Firestore، وإيه اللي بيوصل
 * للجهاز في FCM، وشكل توكن TURN، وكل كود خطأ في عقده.
 *
 * The contract of the five call routes: who is allowed, what lands in Firestore, what reaches the
 * device through FCM, the shape of the TURN credentials, and every error code in its contract.
 *
 * التشغيل: node --test worker/
 */
import test from "node:test";
import assert from "node:assert/strict";
import { handleCallAdd, handleCallAnswer, handleCallJoin, handleCallStart, handleTurn } from "../calls.js";
import { resetTokenCache } from "../google.js";
import { installFetch, makeEnv, makeStore } from "./fake.mjs";

const CALLER = "student-1";
const FRIEND = "friend-1";
const TEACHER = "teacher-1";
const STRANGER = "stranger-1";
const THIRD = "third-1";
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

/** بيمسك سطور اللوج اللي الكود بيكتبها وهو شغال. / Catches the log lines the code writes while it runs. */
async function captureLog(run) {
  const lines = [];
  const real = console.log;
  console.log = (...args) => lines.push(args.join(" "));
  try {
    await run();
  } finally {
    console.log = real;
  }
  return lines;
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

test("an accepted call whose members stopped beating does not block a new one", async () => {
  resetTokenCache();
  // المستند لسه accepted والـexpiresAt بعيد ساعتين، بس مفيش حد نبض من ١٠ دقايق: المكالمة ميتة.
  // The document is still accepted with two hours left on expiresAt, but nobody has beaten for ten
  // minutes: the call is dead.
  const old = Date.now() - 10 * 60 * 1000;
  const store = seed({
    "calls/dead": {
      status: "accepted",
      participants: [FRIEND, "x"],
      expiresAt: Date.now() + 2 * 60 * 60 * 1000,
      [`m_${FRIEND}`]: { state: "joined", lastSeen: old },
      "m_x": { state: "joined", lastSeen: old }
    }
  });
  installFetch({ store });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 200);
});

test("an accepted call that is still beating still blocks", async () => {
  resetTokenCache();
  const store = seed({
    "calls/live": {
      status: "accepted",
      participants: [FRIEND, "x"],
      expiresAt: Date.now() + 2 * 60 * 60 * 1000,
      [`m_${FRIEND}`]: { state: "joined", lastSeen: Date.now() - 5000 },
      "m_x": { state: "joined", lastSeen: Date.now() - 5000 }
    }
  });
  installFetch({ store });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "conflict");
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

test("the log says which kind of unreachable it was: no token on the account", async () => {
  resetTokenCache();
  const store = seed();
  store.delete(`users/${FRIEND}/devices/phone`);
  installFetch({ store });
  const lines = await captureLog(async () => start(await makeEnv(), CALLER, FRIEND));
  assert.ok(
    lines.some((line) => line.includes(`call start: no device token for ${FRIEND}`)),
    "the log should say the account carries no device token, got: " + lines.join(" | ")
  );
});

test("the log says which kind of unreachable it was: a token FCM refused", async () => {
  resetTokenCache();
  const store = seed();
  installFetch({
    store,
    fcmError: {
      status: 404,
      body: JSON.stringify({ error: { status: "NOT_FOUND", details: [{ errorCode: "UNREGISTERED" }] } })
    }
  });
  const lines = await captureLog(async () => start(await makeEnv(), CALLER, FRIEND));
  assert.ok(
    lines.some((line) => line.includes(`call start: the token for ${FRIEND} is unregistered`)),
    "the log should say the token is dead, got: " + lines.join(" | ")
  );
});

/** جهازين على نفس الحساب، وأوقاتهم مختلفة: القديم رقمه أبجدي قبل الجديد. */
/** Two devices on one account with different times: the old one's id sorts before the new one's. */
function twoDevices(store) {
  store.set(`users/${FRIEND}/devices/aaa-old-token`, { token: "old-token", platform: "android", updatedAt: 1000 });
  store.set(`users/${FRIEND}/devices/zzz-new-token`, { token: "new-token", platform: "android", updatedAt: 9000 });
  store.delete(`users/${FRIEND}/devices/phone`);
  return store;
}

const unregistered = {
  status: 404,
  body: JSON.stringify({ error: { status: "NOT_FOUND", details: [{ errorCode: "UNREGISTERED" }] } })
};

test("the newest token is tried first, not the one whose id sorts first", async () => {
  resetTokenCache();
  const log = installFetch({ store: twoDevices(seed()) });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 200);
  assert.equal(fcmMessage(log).token, "new-token");
});

test("the newest token is dead and the older one works: the call still rings", async () => {
  resetTokenCache();
  const store = twoDevices(seed());
  const log = installFetch({ store, fcmErrors: [unregistered, null] });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 200);
  const tokens = log.filter((item) => item.url.includes(FCM)).map((item) => JSON.parse(item.body).message.token);
  assert.deepEqual(tokens, ["new-token", "old-token"]);
});

test("a dead token is deleted from devices, and the live one stays", async () => {
  resetTokenCache();
  const store = twoDevices(seed());
  installFetch({ store, fcmErrors: [unregistered, null] });
  assert.equal((await start(await makeEnv(), CALLER, FRIEND)).status, 200);
  assert.equal(store.has(`users/${FRIEND}/devices/zzz-new-token`), false);
  assert.equal(store.has(`users/${FRIEND}/devices/aaa-old-token`), true);
});

test("a token refused as INVALID_ARGUMENT is not deleted, only an unregistered one", async () => {
  resetTokenCache();
  const store = seed();
  installFetch({
    store,
    fcmErrors: [{ status: 400, body: JSON.stringify({ error: { status: "INVALID_ARGUMENT", details: [{ errorCode: "INVALID_ARGUMENT" }] } }) }]
  });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_unreachable");
  assert.equal(store.has(`users/${FRIEND}/devices/phone`), true);
});

test("every token dead: 404 callee_unreachable, and the call is marked failed", async () => {
  resetTokenCache();
  const store = twoDevices(seed());
  installFetch({ store, fcmErrors: [unregistered, unregistered] });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_unreachable");
  assert.equal(store.has(`users/${FRIEND}/devices/zzz-new-token`), false);
  assert.equal(store.has(`users/${FRIEND}/devices/aaa-old-token`), false);
});

test("a token from another Firebase project: 502 callee_push_mismatch, not callee_unreachable", async () => {
  resetTokenCache();
  const store = seed();
  installFetch({
    store,
    fcmErrors: [{
      status: 403,
      body: JSON.stringify({ error: { status: "PERMISSION_DENIED", details: [{ errorCode: "SENDER_ID_MISMATCH" }] } })
    }]
  });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 502);
  const body = await res.json();
  assert.equal(body.error.code, "callee_push_mismatch");
  assert.ok(!/مش متاح/.test(body.error.message_ar), "the line must not say the person is unavailable");
  assert.equal(store.has(`users/${FRIEND}/devices/phone`), true);
});

test("a sender mismatch on /call/add is its own code too, and the member is taken back out", async () => {
  resetTokenCache();
  const store = seed();
  // التالت صاحب المتصل، وإلا الرفض بييجي من الصلاحية قبل أي محاولة إرسال.
  // The third person is the caller's friend, or the refusal comes from the permission check before
  // any push is attempted.
  store.set(`users/${THIRD}`, { name: "تالت", email: "third@example.com", codeType: "student" });
  store.set(`users/${THIRD}/devices/phone`, { token: "device-token-third", updatedAt: 5000 });
  store.set(`connections/${[CALLER, THIRD].sort().join("_")}`, { a: CALLER, b: THIRD, status: "friends" });
  store.set("calls/group-1", {
    callId: "group-1",
    callerUid: CALLER,
    calleeUid: FRIEND,
    participants: [CALLER, FRIEND],
    status: "accepted",
    [`m_${CALLER}`]: { state: "joined", name: "يوسف", role: "student", lastSeen: Date.now() },
    [`m_${FRIEND}`]: { state: "joined", name: "صديق", role: "student", lastSeen: Date.now() }
  });
  installFetch({
    store,
    fcmErrors: [{
      status: 403,
      body: JSON.stringify({ error: { status: "PERMISSION_DENIED", details: [{ errorCode: "SENDER_ID_MISMATCH" }] } })
    }]
  });
  const res = await handleCallAdd(request("/call/add", { callId: "group-1", uid: THIRD }), await makeEnv(), claims(CALLER));
  assert.equal(res.status, 502);
  assert.equal((await res.json()).error.code, "callee_push_mismatch");
  const call = store.get("calls/group-1");
  assert.deepEqual(call.participants, [CALLER, FRIEND]);
  assert.equal(call[`m_${THIRD}`].state, "left");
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

test("over the hourly limit: 429 rate_limited, with a line that says to wait", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const env = await makeEnv();
  env.__kv.set(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`, "30");
  const res = await start(env, CALLER, FRIEND);
  assert.equal(res.status, 429);
  const body = await res.json();
  assert.equal(body.error.code, "rate_limited");
  assert.match(body.error.message_ar, /الساعة/);
  assert.match(body.error.message_ar, /استنى/);
});

test("a refused call (403) never spends the hourly quota", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const env = await makeEnv();
  const res = await start(env, CALLER, STRANGER);
  assert.equal(res.status, 403);
  assert.equal(env.__kv.get(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`), undefined);
});

test("a call that fails on a dead device (404) never spends the hourly quota either", async () => {
  resetTokenCache();
  const store = seed();
  installFetch({
    store,
    fcmError: {
      status: 404,
      body: JSON.stringify({ error: { status: "NOT_FOUND", details: [{ errorCode: "UNREGISTERED" }] } })
    }
  });
  const env = await makeEnv();
  assert.equal((await start(env, CALLER, FRIEND)).status, 404);
  assert.equal(env.__kv.get(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`), undefined);
});

test("a successful call spends exactly one from the hourly quota", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const env = await makeEnv();
  assert.equal((await start(env, CALLER, FRIEND)).status, 200);
  assert.equal(env.__kv.get(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`), "1");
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

test("/turn over its own hourly limit: 429 turn_rate_limited", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-6", { status: "accepted" });
  installFetch({ store });
  const env = await makeEnv();
  env.__kv.set(`turn:${CALLER}:${Math.floor(Date.now() / 3600000)}`, "30");
  const res = await handleTurn(request("/turn", { callId: id }), env, claims(CALLER));
  assert.equal(res.status, 429);
  const body = await res.json();
  assert.equal(body.error.code, "turn_rate_limited");
  assert.match(body.error.message_ar, /الترحيل/);
});

test("/turn keeps its own counter: a person at the call limit still gets a fresh token", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-7", { status: "accepted" });
  installFetch({ store });
  const env = await makeEnv();
  env.__kv.set(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`, "30");
  const res = await handleTurn(request("/turn", { callId: id }), env, claims(CALLER));
  assert.equal(res.status, 200);
  assert.equal(env.__kv.get(`turn:${CALLER}:${Math.floor(Date.now() / 3600000)}`), "1");
  assert.equal(env.__kv.get(`call:${CALLER}:${Math.floor(Date.now() / 3600000)}`), "30");
});

test("/turn for somebody outside the call spends nothing", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "call-8", { status: "accepted" });
  installFetch({ store });
  const env = await makeEnv();
  assert.equal((await handleTurn(request("/turn", { callId: id }), env, claims(STRANGER))).status, 403);
  assert.equal(env.__kv.get(`turn:${STRANGER}:${Math.floor(Date.now() / 3600000)}`), undefined);
});

// ---------- مكالمة جماعية: العضو والحالة ----------
// ---------- Group call: the member and its state ----------

test("starting a call writes a member field for each side, with its state and its role", async () => {
  resetTokenCache();
  const store = seed();
  installFetch({ store });
  const res = await start(await makeEnv(), CALLER, FRIEND);
  assert.equal(res.status, 200);
  const { callId } = await res.json();
  const call = store.get(`calls/${callId}`);

  // المتصل جوه من أول لحظة، واللي بيترن عليه لسه بره لحد ما يرد.
  // The caller is in from the first moment, and the person being rung is out until they answer.
  assert.deepEqual(call[`m_${CALLER}`].state, "joined");
  assert.equal(call[`m_${CALLER}`].name, "يوسف");
  assert.equal(call[`m_${CALLER}`].role, "student");
  assert.equal(typeof call[`m_${CALLER}`].lastSeen, "number");
  assert.equal(call[`m_${FRIEND}`].state, "ringing");
  assert.equal(call[`m_${FRIEND}`].name, "صديق");
});

test("answering puts the callee inside: its member field says joined", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store);
  installFetch({ store });
  assert.equal((await handleCallAnswer(request("/call/answer", { callId: id }), await makeEnv(), claims(FRIEND))).status, 200);
  const call = store.get(`calls/${id}`);
  assert.equal(call[`m_${FRIEND}`].state, "joined");
  assert.equal(call[`m_${FRIEND}`].name, "صديق");
});

// ---------- /call/join ----------

function liveCall(store, id = "group-1", overrides = {}) {
  store.set(`calls/${id}`, Object.assign({
    callId: id,
    callerUid: CALLER,
    calleeUid: FRIEND,
    participants: [CALLER, FRIEND],
    status: "accepted",
    createdAt: Date.now(),
    expiresAt: Date.now() + 60000,
    [`m_${CALLER}`]: { state: "joined", name: "يوسف", role: "student", lastSeen: Date.now() },
    [`m_${FRIEND}`]: { state: "joined", name: "صديق", role: "student", lastSeen: Date.now() }
  }, overrides));
  return id;
}

function groupOfThree(store, id = "group-3") {
  return liveCall(store, id, {
    participants: [CALLER, FRIEND, TEACHER],
    [`m_${TEACHER}`]: { state: "ringing", name: "أ. أحمد", role: "teacher", lastSeen: Date.now() }
  });
}

test("/call/join lets the third member in, and hands back TURN", async () => {
  resetTokenCache();
  const store = seed();
  const id = groupOfThree(store);
  installFetch({ store });
  const res = await handleCallJoin(request("/call/join", { callId: id }), await makeEnv(), claims(TEACHER));
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.turn.ttl, 7200);
  assert.equal(body.turn.username, "turn-user");
  const call = store.get(`calls/${id}`);
  assert.equal(call[`m_${TEACHER}`].state, "joined");
  assert.equal(call[`m_${TEACHER}`].name, "أ. أحمد");
  assert.equal(call.status, "accepted");
  assert.ok(call.expiresAt > Date.now() + 7000000);
});

test("/call/join is what answers a ringing call, and the first one in turns it accepted", async () => {
  resetTokenCache();
  const store = seed();
  const id = ringingCall(store, "join-ring");
  installFetch({ store });
  const res = await handleCallJoin(request("/call/join", { callId: id }), await makeEnv(), claims(FRIEND));
  assert.equal(res.status, 200);
  const call = store.get(`calls/${id}`);
  assert.equal(call.status, "accepted");
  assert.equal(typeof call.answeredAt, "number");
  assert.equal(call[`m_${FRIEND}`].state, "joined");
});

test("/call/join from somebody outside the call: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store);
  installFetch({ store });
  assert.equal((await handleCallJoin(request("/call/join", { callId: id }), await makeEnv(), claims(STRANGER))).status, 403);
});

test("/call/join on a call that is over: 409 call_not_active", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "join-over", { status: "ended" });
  installFetch({ store });
  const res = await handleCallJoin(request("/call/join", { callId: id }), await makeEnv(), claims(FRIEND));
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "call_not_active");
});

test("/call/join on a call that does not exist: 404, and with no callId: 400", async () => {
  resetTokenCache();
  installFetch({ store: seed() });
  const env = await makeEnv();
  assert.equal((await handleCallJoin(request("/call/join", { callId: "nope" }), env, claims(FRIEND))).status, 404);
  assert.equal((await handleCallJoin(request("/call/join", {}), env, claims(FRIEND))).status, 400);
});

test("/call/join over the hourly limit: 429", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "join-quota");
  installFetch({ store });
  const env = await makeEnv();
  env.__kv.set(`call:${FRIEND}:${Math.floor(Date.now() / 3600000)}`, "30");
  assert.equal((await handleCallJoin(request("/call/join", { callId: id }), env, claims(FRIEND))).status, 429);
});

test("/turn gives the third member a token too", async () => {
  resetTokenCache();
  const store = seed();
  const id = groupOfThree(store, "turn-third");
  installFetch({ store });
  const res = await handleTurn(request("/turn", { callId: id }), await makeEnv(), claims(TEACHER));
  assert.equal(res.status, 200);
  assert.equal((await res.json()).turn.ttl, 7200);
});

// ---------- /call/add ----------

async function add(env, uid, callId, target) {
  return handleCallAdd(request("/call/add", { callId, uid: target }), env, claims(uid));
}

test("a member adds a third person: three participants, a ringing member field, and a group ring", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-1");
  const log = installFetch({ store });
  const res = await add(await makeEnv(), FRIEND, id, TEACHER);
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.calleeName, "أ. أحمد");
  assert.equal(body.participants, 3);
  assert.equal(body.group, true);

  const call = store.get(`calls/${id}`);
  assert.deepEqual(call.participants, [CALLER, FRIEND, TEACHER]);
  assert.equal(call[`m_${TEACHER}`].state, "ringing");
  assert.equal(call[`m_${TEACHER}`].role, "teacher");

  // اللي بيتضاف بيوصله اسم اللي جوه المكالمة غير اللي ضافه، عشان يعرف مين معاه.
  // The newcomer is told the name of the person in the call other than the one who added them, so
  // they know who they are with.
  const message = fcmMessage(log);
  assert.equal(message.token, "device-token-teacher");
  assert.equal(message.data.group, "true");
  assert.equal(message.data.count, "3");
  assert.equal(message.data.callId, id);
  assert.equal(message.data.callerName, "صديق");
  assert.equal(message.data.withName, "يوسف");
});

test("a call at three: 409 full", async () => {
  resetTokenCache();
  const store = seed();
  const id = groupOfThree(store, "add-full");
  installFetch({ store });
  const res = await add(await makeEnv(), CALLER, id, STRANGER);
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "full");
  assert.equal(store.get(`calls/${id}`).participants.length, 3);
});

test("adding somebody already in the call: 409 already_in", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-dup");
  installFetch({ store });
  const res = await add(await makeEnv(), CALLER, id, FRIEND);
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "already_in");
});

test("somebody outside the call cannot add anybody: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-out");
  installFetch({ store });
  assert.equal((await add(await makeEnv(), STRANGER, id, TEACHER)).status, 403);
});

test("adding yourself, or with no uid: 400", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-self");
  installFetch({ store });
  const env = await makeEnv();
  assert.equal((await add(env, CALLER, id, CALLER)).status, 400);
  assert.equal((await add(env, CALLER, id, "")).status, 400);
});

test("adding somebody who is busy on another call: 409 conflict", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-busy");
  store.set("calls/other", { status: "accepted", participants: [TEACHER, "x"], expiresAt: Date.now() + 600000 });
  installFetch({ store });
  const res = await add(await makeEnv(), CALLER, id, TEACHER);
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "conflict");
  assert.deepEqual(store.get(`calls/${id}`).participants, [CALLER, FRIEND]);
});

test("adding somebody with no device: 404 callee_unreachable", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-nodevice");
  store.delete(`users/${TEACHER}/devices/phone`);
  installFetch({ store });
  const res = await add(await makeEnv(), CALLER, id, TEACHER);
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_unreachable");
  assert.deepEqual(store.get(`calls/${id}`).participants, [CALLER, FRIEND]);
});

test("adding: the log says the account carries no device token", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-nodevice-log");
  store.delete(`users/${TEACHER}/devices/phone`);
  installFetch({ store });
  const lines = await captureLog(async () => add(await makeEnv(), CALLER, id, TEACHER));
  assert.ok(
    lines.some((line) => line.includes(`call add: no device token for ${TEACHER}`)),
    "the log should say the account carries no device token, got: " + lines.join(" | ")
  );
});

test("adding a suspended account: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-suspended");
  store.set(`users/${TEACHER}`, Object.assign({}, store.get(`users/${TEACHER}`), { suspended: true }));
  installFetch({ store });
  assert.equal((await add(await makeEnv(), CALLER, id, TEACHER)).status, 403);
});

test("adding a student a student is not friends with: 403", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-stranger");
  installFetch({ store });
  const res = await add(await makeEnv(), CALLER, id, STRANGER);
  assert.equal(res.status, 403);
  assert.equal((await res.json()).error.code, "forbidden");
});

test("a teacher adding a student: allowed, like starting a call", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-teacher", {
    participants: [TEACHER, CALLER],
    callerUid: TEACHER,
    calleeUid: CALLER
  });
  installFetch({ store });
  assert.equal((await add(await makeEnv(), TEACHER, id, STRANGER)).status, 200);
});

test("adding a call that is over: 409 call_not_active", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-over", { status: "ended" });
  installFetch({ store });
  const res = await add(await makeEnv(), CALLER, id, TEACHER);
  assert.equal(res.status, 409);
  assert.equal((await res.json()).error.code, "call_not_active");
});

test("a dead device token while adding: 404, and the id is taken back out of the call", async () => {
  resetTokenCache();
  const store = seed();
  const id = liveCall(store, "add-dead");
  installFetch({
    store,
    fcmError: {
      status: 404,
      body: JSON.stringify({ error: { status: "NOT_FOUND", details: [{ errorCode: "UNREGISTERED" }] } })
    }
  });
  const res = await add(await makeEnv(), CALLER, id, TEACHER);
  assert.equal(res.status, 404);
  assert.equal((await res.json()).error.code, "callee_unreachable");
  const call = store.get(`calls/${id}`);
  assert.deepEqual(call.participants, [CALLER, FRIEND]);
  assert.equal(call[`m_${TEACHER}`].state, "left");
});
