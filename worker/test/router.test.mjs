/**
 * الراوتر: المسارات الجديدة بتروح لدوال المكالمات، وكل مسار تاني بيروح للمساعد المنشور زي ما هو —
 * يعني /health و/v1/answer بيردوا بنفس الكلام القديم بالحرف، والفحص واحد.
 *
 * The router: the new paths reach the call handlers and every other path reaches the published
 * assistant as it is — so /health and /v1/answer answer with the old words exactly, and the token
 * check is the same one.
 *
 * التشغيل: node --test worker/
 */
import test from "node:test";
import assert from "node:assert/strict";
import { createWorker } from "../router.js";
import { installFetch, makeEnv, makeStore } from "./fake.mjs";

const URL_BASE = "https://maat-assistant.maat-legal.workers.dev";

function post(path, body, headers = {}) {
  return new Request(URL_BASE + path, {
    method: "POST",
    headers: Object.assign({ "content-type": "application/json" }, headers),
    body: body === undefined ? undefined : JSON.stringify(body)
  });
}

test("/health is still answered by the assistant itself", async () => {
  installFetch({ store: makeStore() });
  const worker = createWorker({ verify: async () => null });
  const res = await worker.fetch(new Request(URL_BASE + "/health"), await makeEnv(), {});
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { ok: true });
});

test("a path nobody knows is still the assistant's own 404", async () => {
  installFetch({ store: makeStore() });
  const worker = createWorker({ verify: async () => null });
  const res = await worker.fetch(post("/nope", {}), await makeEnv(), {});
  assert.equal(res.status, 404);
  const body = await res.json();
  assert.equal(body.error.code, "not_found");
  assert.equal(body.error.message_ar, "المسار مش موجود.");
});

test("/v1/answer with no token is the assistant's own 401, not the calls' one", async () => {
  installFetch({ store: makeStore() });
  const worker = createWorker({ verify: async () => null });
  const res = await worker.fetch(post("/v1/answer", { user: "سؤال" }), await makeEnv(), {});
  assert.equal(res.status, 401);
  const body = await res.json();
  assert.equal(body.error.code, "unauthorized");
  // كلام المساعد بالحرف، ومش كلام المكالمات. / The assistant's own words, not the calls' ones.
  assert.match(body.error.message_ar, /تستخدم المساعد/);
  assert.doesNotMatch(body.error.message_ar, /المكالمات/);
});

test("a call route with no token is 401 from the router", async () => {
  installFetch({ store: makeStore() });
  const worker = createWorker({ verify: async () => null });
  for (const path of ["/call/start", "/call/answer", "/turn"]) {
    const res = await worker.fetch(post(path, {}), await makeEnv(), {});
    assert.equal(res.status, 401, path);
    const body = await res.json();
    assert.equal(body.error.code, "unauthorized", path);
    assert.match(body.error.message_ar, /تستخدم المكالمات/, path);
  }
});

test("GET on a call route is a 404, like the assistant does for a wrong method", async () => {
  installFetch({ store: makeStore() });
  const worker = createWorker({ verify: async () => ({ sub: "u1" }) });
  const res = await worker.fetch(new Request(URL_BASE + "/call/start"), await makeEnv(), {});
  assert.equal(res.status, 404);
});

test("a token that cannot be checked is 401, and a certificate failure is 502", async () => {
  installFetch({ store: makeStore() });
  const broken = createWorker({ verify: async () => { throw new Error("bad token"); } });
  const res = await broken.fetch(post("/call/start", { calleeUid: "u2" }), await makeEnv(), {});
  assert.equal(res.status, 401);

  const { CertsUnavailable } = await import("../maat-assistant.worker.js");
  const noCerts = createWorker({ verify: async () => { throw new CertsUnavailable("certs: HTTP 500"); } });
  const res2 = await noCerts.fetch(post("/call/start", { calleeUid: "u2" }), await makeEnv(), {});
  assert.equal(res2.status, 502);
});

test("the router passes the verified uid through to the handler", async () => {
  const store = makeStore({
    "users/u1": { name: "أنا", email: "me@example.com", codeType: "student" },
    "users/u2": { name: "صاحبي", email: "friend@example.com", codeType: "student" },
    "connections/u1_u2": { a: "u1", b: "u2", status: "friends" },
    "users/u2/devices/phone": { token: "device-token" }
  });
  installFetch({ store });
  const worker = createWorker({ verify: async () => ({ sub: "u1" }) });
  const res = await worker.fetch(post("/call/start", { calleeUid: "u2" }), await makeEnv(), {});
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.calleeName, "صاحبي");
  assert.equal(store.get(`calls/${body.callId}`).callerUid, "u1");
});
