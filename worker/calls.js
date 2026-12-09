/**
 * مسارات المكالمات: بدء مكالمة، والرد عليها، وتوكن TURN جديد في نص المكالمة.
 *
 * الصلاحية: المتصل والمستقبل لازم يكونوا أصدقاء (`connections/{a}_{b}` بحالة `friends`)، أو واحد
 * منهم معلم معتمد (`teachers/{email}` موجود). المستندات دي هي نفسها اللي التطبيق بيكتبها، فالمسار
 * بيقرا من نفس المصدر مش من نسخة تانية.
 *
 * The call routes: start a call, answer it, and get fresh TURN credentials mid-call.
 *
 * Permission: caller and callee must be friends (`connections/{a}_{b}` with status `friends`), or one
 * of them is an approved teacher (`teachers/{email}` exists). These are the same documents the app
 * writes, so the route reads the one source instead of a second copy.
 */
import { UpstreamError, fail, json } from "./errors.js";
import {
  callsConfigured, firestoreCreate, firestoreGet, firestoreList, firestorePatch, firestoreQuery,
  sendDataMessage, ts
} from "./google.js";
import { CALL_TURN_TTL, turnCredentials } from "./turn.js";

/** حالات المكالمة الشغالة. / The states that count as a live call. */
const ACTIVE = ["ringing", "accepted"];

/** المكالمة اللي بترن ومحدش رد بتبطّل بعد ٩٠ ثانية. / A ringing call stops counting after 90 seconds. */
const RING_TTL_MS = 90 * 1000;

/** أقصى مدة مكالمة: ساعتين، ونفس مدة توكن TURN. / Longest call: two hours, same as the TURN token. */
const CALL_TTL_MS = 2 * 60 * 60 * 1000;

/** حد المكالمات في الساعة للشخص الواحد لو المتغير مش متظبط. / Per-person hourly limit by default. */
const DEFAULT_CALL_LIMIT = 30;

/** أقصى طول لمعرّف المستخدم اللي بنقبله. / The longest user id we accept. */
const MAX_UID = 128;

/** رقم مستند الصداقة: الطرفين مرتبين، زي ما التطبيق بيكتبه بالحرف. / The pair id, sorted as the app writes it. */
function pairId(a, b) {
  return [a, b].sort().join("_");
}

/** حد المكالمات في الساعة، على نفس الـKV بتاع المساعد بمفتاح مختلف. / Hourly limit, same KV, own key. */
async function callQuota(env, uid) {
  const limit = parseInt(env.CALL_HOURLY_LIMIT || "", 10) || DEFAULT_CALL_LIMIT;
  const window = Math.floor(Date.now() / 3600000);
  const key = `call:${uid}:${window}`;
  const current = parseInt((await env.RATE.get(key)) || "0", 10) || 0;
  if (current >= limit) return false;
  await env.RATE.put(key, String(current + 1), { expirationTtl: 7200 });
  return true;
}

/** حساب من `users/{uid}`: الاسم والإيميل والحالة. / An account from `users/{uid}`. */
async function account(env, uid) {
  const doc = await firestoreGet(env, `users/${uid}`);
  if (!doc) return null;
  const fields = doc.fields || {};
  return {
    name: typeof fields.name === "string" ? fields.name.trim() : "",
    email: typeof fields.email === "string" ? fields.email.trim() : "",
    codeType: typeof fields.codeType === "string" ? fields.codeType.trim() : "",
    suspended: fields.suspended === true,
    fcmToken: typeof fields.fcmToken === "string" ? fields.fcmToken.trim() : ""
  };
}

/** معلم معتمد؟ `teachers/{email}` موجود — نفس اللي التطبيق بيقراه. / Approved teacher? Same doc the app reads. */
async function isTeacher(env, email) {
  if (!email) return false;
  return Boolean(await firestoreGet(env, `teachers/${email.toLowerCase()}`));
}

/** أصدقاء؟ `connections/{a}_{b}` بحالة friends. / Friends? `connections/{a}_{b}` with status friends. */
async function areFriends(env, a, b) {
  const doc = await firestoreGet(env, `connections/${pairId(a, b)}`);
  return Boolean(doc && doc.fields && doc.fields.status === "friends");
}

/**
 * مكالمة شغالة للشخص ده، أو null. استعلام شرط واحد (`array-contains` على `participants`) من غير
 * فهرس مركّب، والحالة والمدة بيتفلتروا في الكود.
 *
 * A live call for this person, or null. One-condition query (`array-contains` on `participants`) with
 * no composite index; the state and the expiry are filtered in code.
 */
async function busyCall(env, uid) {
  const now = Date.now();
  const rows = await firestoreQuery(env, "calls", "participants", uid, 20);
  for (const row of rows) {
    const fields = row.fields || {};
    if (!ACTIVE.includes(fields.status)) continue;
    if (typeof fields.expiresAt === "number" && fields.expiresAt < now) continue;
    return row.id;
  }
  return null;
}

/** توكن الجهاز: من `users/{uid}/devices`، وإلا من حقل `fcmToken` على المستند. / The device token. */
async function deviceToken(env, uid, fields) {
  const devices = await firestoreList(env, `users/${uid}/devices`, 5);
  for (const device of devices) {
    const token = device.fields && device.fields.token;
    if (typeof token === "string" && token.trim()) return token.trim();
  }
  return fields && typeof fields.fcmToken === "string" ? fields.fcmToken.trim() : "";
}

/** الدور اللي بيتقال للمستقبل: معلم، أو نوع الحساب، أو طالب. / The role the callee hears. */
function roleOf(person, teacher) {
  if (teacher) return "teacher";
  return person.codeType || "student";
}

/** جسم الطلب، أو null لو مش JSON. / The request body, or null when it is not JSON. */
async function readBody(request) {
  try {
    return await request.json();
  } catch {
    return null;
  }
}

/** معرّف من الجسم بعد التحقق منه. / A validated id from the body. */
function idFrom(body, key) {
  const value = body && typeof body[key] === "string" ? body[key].trim() : "";
  if (!value || value.length > MAX_UID || value.includes("/")) return "";
  return value;
}

/**
 * POST /call/start — {calleeUid} → {callId, calleeName, turn}.
 * الأخطاء: 401 مش داخل، 403 ممنوع، 404 المستقبل مش موجود أو مش متاح، 409 مشغول، 429 كتير، 502 سيرفر.
 */
/**
 * عنوان العميل من كلاودفلير، وTurnix بيختار بيه أقرب region. بيرجع فراغ لو مش موجود، والطلب بيمشي
 * من غيره.
 *
 * The client's address as Cloudflare gives it, which Turnix uses to pick the nearest region. Returns
 * an empty string when it is not there, and the request goes without it.
 */
function clientIp(request) {
  try {
    return (request.headers.get("cf-connecting-ip") || "").trim();
  } catch (error) {
    return "";
  }
}

export async function handleCallStart(request, env, claims) {
  const callerUid = claims.sub;
  const body = await readBody(request);
  const calleeUid = idFrom(body, "calleeUid");
  if (!calleeUid || calleeUid === callerUid) return fail("bad_request", 400);
  if (!callsConfigured(env)) return fail("not_configured", 500);
  if (!(await callQuota(env, callerUid))) return fail("rate_limited", 429);

  const caller = await account(env, callerUid);
  if (!caller) return fail("forbidden", 403);
  const callee = await account(env, calleeUid);
  if (!callee) return fail("callee_not_found", 404);
  if (caller.suspended || callee.suspended) return fail("forbidden", 403);

  const callerTeacher = await isTeacher(env, caller.email);
  const calleeTeacher = callerTeacher ? false : await isTeacher(env, callee.email);
  const friends = callerTeacher || calleeTeacher ? false : await areFriends(env, callerUid, calleeUid);
  if (!callerTeacher && !calleeTeacher && !friends) return fail("forbidden", 403);

  if ((await busyCall(env, callerUid)) || (await busyCall(env, calleeUid))) return fail("conflict", 409);

  const token = await deviceToken(env, calleeUid, callee);
  if (!token) return fail("callee_unreachable", 404);

  // رقم المكالمة بيتعمل قبل التوكن عشان يتبعت لـTurnix كـroom.
  // The call id is made before the token so it can go to Turnix as the room.
  const callId = crypto.randomUUID();
  const turn = await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId });
  const now = Date.now();
  await firestoreCreate(env, "calls", callId, {
    callId,
    callerUid,
    calleeUid,
    participants: [callerUid, calleeUid],
    status: "ringing",
    callerName: caller.name || caller.email,
    calleeName: callee.name || callee.email,
    callerRole: roleOf(caller, callerTeacher),
    calleeRole: roleOf(callee, calleeTeacher),
    createdAt: ts(now),
    expiresAt: ts(now + RING_TTL_MS)
  });

  try {
    await sendDataMessage(env, token, {
      type: "call",
      callId,
      fromUid: callerUid,
      callerName: caller.name || caller.email,
      callerRole: roleOf(caller, callerTeacher)
    });
  } catch (error) {
    await firestorePatch(env, `calls/${callId}`, { status: "failed" });
    if (error instanceof UpstreamError && error.unregistered) return fail("callee_unreachable", 404);
    throw error;
  }

  return json({ callId, calleeName: callee.name || callee.email, turn });
}

/**
 * POST /call/answer — {callId} → {turn}. الرد للمستقبل بس، والمكالمة لازم تكون بترن.
 * الأخطاء: 403 مش المستقبل، 404 مفيش مكالمة، 409 مش بترن.
 */
export async function handleCallAnswer(request, env, claims) {
  const uid = claims.sub;
  const body = await readBody(request);
  const callId = idFrom(body, "callId");
  if (!callId) return fail("bad_request", 400);
  if (!callsConfigured(env)) return fail("not_configured", 500);

  const call = await firestoreGet(env, `calls/${callId}`);
  if (!call) return fail("call_not_found", 404);
  const fields = call.fields || {};
  if (fields.calleeUid !== uid) return fail("forbidden", 403);
  if (fields.status !== "ringing") return fail("call_not_ringing", 409);

  const turn = await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId });
  const now = Date.now();
  await firestorePatch(env, `calls/${callId}`, {
    status: "accepted",
    answeredAt: ts(now),
    expiresAt: ts(now + CALL_TTL_MS)
  });
  return json({ turn });
}

/**
 * POST /turn — {callId} → {turn}. توكن جديد في نص المكالمة، والطرفين بس.
 * الأخطاء: 403 مش طرف في مكالمة شغالة، 429 كتير.
 */
export async function handleTurn(request, env, claims) {
  const uid = claims.sub;
  const body = await readBody(request);
  const callId = idFrom(body, "callId");
  if (!callId) return fail("forbidden", 403);
  if (!callsConfigured(env)) return fail("not_configured", 500);

  const call = await firestoreGet(env, `calls/${callId}`);
  const fields = call ? call.fields || {} : null;
  const partOfCall = Boolean(fields) && (fields.callerUid === uid || fields.calleeUid === uid);
  if (!partOfCall || !ACTIVE.includes(fields.status)) return fail("forbidden", 403);
  if (!(await callQuota(env, uid))) return fail("rate_limited", 429);

  return json({ turn: await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId }) });
}
