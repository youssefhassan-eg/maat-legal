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
  callsConfigured, firestoreCreate, firestoreDelete, firestoreGet, firestoreList, firestorePatch,
  firestoreQuery, sendDataMessage, ts
} from "./google.js";
import { CALL_TURN_TTL, turnCredentials } from "./turn.js";

/** حالات المكالمة الشغالة. / The states that count as a live call. */
const ACTIVE = ["ringing", "accepted"];

/** المكالمة اللي بترن ومحدش رد بتبطّل بعد ٩٠ ثانية. / A ringing call stops counting after 90 seconds. */
const RING_TTL_MS = 90 * 1000;

/** مفيش نبضة من حد في المكالمة المدة دي: المكالمة ميتة. نفس حد العميل. */
/** Nobody in the call has beaten for this long: the call is dead. The same limit the client uses. */
const DEAD_MS = 90 * 1000;

/** أقصى مدة مكالمة: ساعتين، ونفس مدة توكن TURN. / Longest call: two hours, same as the TURN token. */
const CALL_TTL_MS = 2 * 60 * 60 * 1000;

/**
 * أقصى عدد في المكالمة. التلاتة حد الـmesh مش اختيار: كل جهاز بيبعت صوته لكل واحد تاني، وفوق التلاتة
 * الاتصال بيبقى مش عملي على واي فاي عادي.
 *
 * The most people in one call. Three is the mesh's own limit, not a preference: every device sends its
 * voice to every other one, and above three it stops being practical on ordinary Wi-Fi.
 */
const MAX_PARTICIPANTS = 3;

/** حالات العضو جوه المكالمة: بيترن عليه، جوه، أو خرج. / A member's states: being rung, in, or left. */
const MEMBER_RINGING = "ringing";
const MEMBER_JOINED = "joined";
const MEMBER_LEFT = "left";

/**
 * حد مسارات المكالمات في الساعة للشخص الواحد لو المتغير مش متظبط. المكالمة الناجحة بتكلّف واحدة،
 * والفاشلة (٤٠٣ أو ٤٠٩ أو أي خطأ) مابتكلّفش خالص. ١٢٠ = مكالمتين في الدقيقة على طول الساعة، سقف
 * بيمنع عميل بيلف من إنه يضرب Firestore وFCM من غير ما يضايق طالب بيجرّب.
 *
 * The per-person hourly limit for the call routes when the variable is not set. A successful call
 * costs one; a failed one (403, 409, any error) costs nothing. 120 is two a minute for a whole hour:
 * a ceiling that keeps a looping client off Firestore and FCM without getting in a tester's way.
 */
const DEFAULT_CALL_LIMIT = 120;

/**
 * حد /turn في الساعة لو المتغير مش متظبط: عدّاد لوحده، لأن تجديد التوكن في نص المكالمة مش مكالمة
 * جديدة. ٢٤٠ = أربعة في الدقيقة، أكتر من أي تجديد حقيقي وأقل من أي لفة.
 *
 * The hourly /turn limit when the variable is not set: its own counter, because refreshing the token
 * mid-call is not a new call. 240 is four a minute, more than any real refresh and less than a loop.
 */
const DEFAULT_TURN_LIMIT = 240;

/** بادئة مفتاح العدّاد: المكالمات و/turn، كل واحد بمفتاحه. / Counter key prefixes: calls and /turn, each its own. */
const CALL_QUOTA = "call";
const TURN_QUOTA = "turn";

/** أقصى طول لمعرّف المستخدم اللي بنقبله. / The longest user id we accept. */
const MAX_UID = 128;

/** رقم مستند الصداقة: الطرفين مرتبين، زي ما التطبيق بيكتبه بالحرف. / The pair id, sorted as the app writes it. */
function pairId(a, b) {
  return [a, b].sort().join("_");
}

/** حد المكالمات في الساعة من البيئة، وإلا الافتراضي. / The call limit from the env, else the default. */
function callLimit(env) {
  return parseInt(env.CALL_HOURLY_LIMIT || "", 10) || DEFAULT_CALL_LIMIT;
}

/** حد /turn في الساعة من البيئة، وإلا الافتراضي. / The /turn limit from the env, else the default. */
function turnLimit(env) {
  return parseInt(env.TURN_HOURLY_LIMIT || "", 10) || DEFAULT_TURN_LIMIT;
}

/**
 * مفتاح العدّاد: البادئة، والشخص، والساعة. المكالمات و/turn ليهم مفتاحين مختلفين، فحد واحد مايأثرش
 * على التاني. / The counter key: prefix, person, hour. Calls and /turn have separate keys, so one
 * limit never eats into the other.
 */
function quotaKey(prefix, uid) {
  return `${prefix}:${uid}:${Math.floor(Date.now() / 3600000)}`;
}

/**
 * فاضي مكان في العدّاد؟ بيتقرا قبل الشغل، ومابيكتبش حاجة. عطل في الـKV مابيمنعش المكالمة: بنسمح.
 * Room left in the counter? Read before the work, writes nothing. A KV fault never blocks a call.
 */
async function quotaLeft(env, prefix, uid, limit) {
  try {
    const current = parseInt((await env.RATE.get(quotaKey(prefix, uid))) || "0", 10) || 0;
    return current < limit;
  } catch (error) {
    console.log(`quota: read failed for ${prefix}`);
    return true;
  }
}

/**
 * بيسجّل العملية الناجحة على العدّاد. بيتنادى بعد ما العملية تنجح فعلًا، فاللي بيرجع ٤٠٣ أو ٤٠٩
 * مابيتحسبش. عطل في الكتابة مابيوقعش العملية اللي نجحت خلاص.
 *
 * Records a successful operation on the counter. Called after the operation really succeeds, so a
 * reply of 403 or 409 is never charged. A write fault never undoes an operation that already worked.
 */
async function chargeQuota(env, prefix, uid) {
  try {
    const key = quotaKey(prefix, uid);
    const current = parseInt((await env.RATE.get(key)) || "0", 10) || 0;
    await env.RATE.put(key, String(current + 1), { expirationTtl: 7200 });
  } catch (error) {
    console.log(`quota: charge failed for ${prefix}`);
  }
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
    // مفيش عضو نبض من ٩٠ ثانية: المكالمة ميتة ولو المستند لسه مفتوح. من غير ده، مستند قفل من غير
    // ما يكتب ended (الجهاز اتقفل، أو الشبكة قطعت وقت القفل) بيقفل على صاحبه كل مكالمة جديدة لحد
    // آخر الـexpiresAt، وساعتها المكالمة المقبولة بتقعد ساعتين.
    // Nobody in the call has beaten for 90 seconds: the call is dead even though the document is
    // still open. Without this, a document whose end never landed (the device closed, or the network
    // dropped at the moment of ending) blocks its owner's next call until expiresAt, which for an
    // accepted call is two hours away.
    const beat = lastBeat(fields);
    if (beat > 0 && now - beat > DEAD_MS) continue;
    return row.id;
  }
  return null;
}

/** آخر نبضة في المستند: أحدث `lastSeen` بين الأعضاء، أو صفر لو مفيش. */
/** The document's last heartbeat: the newest `lastSeen` among the members, or zero when there is none. */
function lastBeat(fields) {
  let latest = 0;
  for (const [key, value] of Object.entries(fields)) {
    if (!key.startsWith("m_")) continue;
    const seen = value && typeof value === "object" ? Number(value.lastSeen) : 0;
    if (Number.isFinite(seen) && seen > latest) latest = seen;
  }
  return latest;
}

/**
 * كل توكنات الحساب، الأحدث الأول: `updatedAt` هو اللي بيرتّب، مش رقم المستند. رقم المستند هو التوكن
 * نفسه، فترتيبه أبجدي — وده كان بيخلي الـWorker يمسك توكن قديم ميت ويسيب اللي جنبه الحيّ. وحقل
 * `fcmToken` على مستند الحساب بييجي آخر واحد، زي ما كان.
 *
 * Every token on the account, newest first: `updatedAt` is what orders them, not the document id.
 * The document id is the token itself, so its order is alphabetical — which used to leave the Worker
 * holding an old dead token while a live one sat next to it. The `fcmToken` field on the account
 * document comes last, as it always did.
 */
async function deviceTokens(env, uid, fields) {
  const devices = await firestoreList(env, `users/${uid}/devices`, 5);
  const rows = [];
  for (const device of devices) {
    const token = device.fields && device.fields.token;
    if (typeof token !== "string" || !token.trim()) continue;
    const at = device.fields && device.fields.updatedAt;
    // رقم المستند بيتحفظ مع التوكن: هو اللي بيتمسح لما FCM يقول إن التوكن ميت، والاتنين واحد في
    // التطبيق (رقم المستند = التوكن)، بس مش شرط في مستند قديم.
    // The document id is kept beside the token: it is what gets deleted when FCM says the token is
    // dead. The two are the same in the app (id = token), but not necessarily on an old document.
    rows.push({ id: device.id, token: token.trim(), at: typeof at === "number" && Number.isFinite(at) ? at : 0 });
  }
  rows.sort((a, b) => b.at - a.at);
  const legacy = fields && typeof fields.fcmToken === "string" ? fields.fcmToken.trim() : "";
  if (legacy && !rows.some((row) => row.token === legacy)) rows.push({ id: legacy, token: legacy, at: 0 });
  return rows;
}

/**
 * بيرن على الأجهزة واحد ورا التاني: أول توكن ينجح بيوقف المحاولة. التوكن اللي FCM قال عليه إنه مش
 * مسجّل بيتمسح — ده توكن من نفس المشروع وميت، مش توكن مشروع تاني (ده بيرجع SENDER_ID_MISMATCH).
 * وأي عطل تاني (FCM واقع مثلًا) بيطلع بره، عشان مايتقالش على الجهاز إنه مش متاح.
 *
 * Rings the devices one after another: the first token that works stops the attempt. A token FCM
 * reports as unregistered is deleted — that is a dead token of this same project, not another
 * project's token (that one comes back as SENDER_ID_MISMATCH). Any other fault (FCM down, say) is
 * thrown out, so the phone is never reported as unreachable because of it.
 */
async function ringEveryDevice(env, uid, devices, data) {
  let dead = false;
  let mismatch = false;
  for (const device of devices) {
    try {
      await sendDataMessage(env, device.token, data);
      return { rang: true, dead, mismatch };
    } catch (error) {
      if (error instanceof UpstreamError && error.senderMismatch) {
        mismatch = true;
        console.log(`call: FCM refused the sender for ${uid} (SENDER_ID_MISMATCH)`);
        break;
      }
      if (error instanceof UpstreamError && error.unregistered) {
        dead = true;
        console.log(`call: a token for ${uid} was refused, trying the next device`);
        if (error.deadToken) {
          try {
            await firestoreDelete(env, `users/${uid}/devices/${device.id}`);
          } catch (e) {
            console.log(`call: could not delete a dead token for ${uid}`);
          }
        }
        continue;
      }
      throw error;
    }
  }
  return { rang: false, dead, mismatch };
}

/** الدور اللي بيتقال للمستقبل: معلم، أو نوع الحساب، أو طالب. / The role the callee hears. */
function roleOf(person, teacher) {
  if (teacher) return "teacher";
  return person.codeType || "student";
}

/**
 * حقل العضو الواحد: `m_<uid>`، وفيه حالته واسمه ودوره وآخر نبض. الاسم بيفضل بعد ما يخرج عشان الشاشة
 * تقدر تقول مين خرج.
 *
 * One member's field: `m_<uid>`, holding the state, the name, the role and the last heartbeat. The name
 * stays after they leave so the screen can say who left.
 */
function memberField(uid) {
  return "m_" + uid;
}

function member(state, person, role, now) {
  return { state, name: person.name || person.email, role, lastSeen: now };
}

/** المشاركين من المستند، وأي حاجة غلط بتتقري قايمة فاضية. / Participants from the document; anything odd reads as none. */
function participantsOf(fields) {
  return Array.isArray(fields.participants) ? fields.participants.slice() : [];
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
  if (!(await quotaLeft(env, CALL_QUOTA, callerUid, callLimit(env)))) return fail("rate_limited", 429);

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

  const devices = await deviceTokens(env, calleeUid, callee);
  if (!devices.length) {
    // سطر واحد بيفرّق بين الحالتين في السجلات: مفيش توكن مسجّل للحساب، ولا توكن موجود وFCM رفضه.
    // One line that tells the two apart in the logs: no registered token for the account, or a
    // token that exists and FCM refused.
    console.log(`call start: no device token for ${calleeUid}`);
    return fail("callee_unreachable", 404);
  }

  // رقم المكالمة بيتعمل قبل التوكن عشان يتبعت لـTurnix كـroom.
  // The call id is made before the token so it can go to Turnix as the room.
  const callId = crypto.randomUUID();
  const turn = await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId });
  const now = Date.now();
  const callerRole = roleOf(caller, callerTeacher);
  const calleeRole = roleOf(callee, calleeTeacher);
  await firestoreCreate(env, "calls", callId, {
    callId,
    callerUid,
    calleeUid,
    participants: [callerUid, calleeUid],
    status: "ringing",
    callerName: caller.name || caller.email,
    calleeName: callee.name || callee.email,
    callerRole,
    calleeRole,
    createdAt: ts(now),
    expiresAt: ts(now + RING_TTL_MS),
    // المتصل جوه من أول لحظة، واللي بيرن عليه لسه بره لحد ما يرد.
    // The caller is in from the first moment; the person being rung is out until they answer.
    [memberField(callerUid)]: member(MEMBER_JOINED, caller, callerRole, now),
    [memberField(calleeUid)]: member(MEMBER_RINGING, callee, calleeRole, now)
  });

  let ring;
  try {
    ring = await ringEveryDevice(env, calleeUid, devices, {
      type: "call",
      callId,
      fromUid: callerUid,
      callerName: caller.name || caller.email,
      callerRole: roleOf(caller, callerTeacher)
    });
  } catch (error) {
    await firestorePatch(env, `calls/${callId}`, { status: "failed" });
    throw error;
  }
  if (!ring.rang) {
    await firestorePatch(env, `calls/${callId}`, { status: "failed" });
    // التوكن بتاع مشروع تاني: مش «الشخص مش متاح»، وله كود ورسالة بيقولوا السبب الحقيقي.
    // A token from another project: not "the person is unavailable", and it gets its own code and
    // line that name the real reason.
    if (ring.mismatch) {
      console.log(`call start: the token for ${calleeUid} belongs to another Firebase project`);
      return fail("callee_push_mismatch", 502);
    }
    if (ring.dead) {
      console.log(`call start: the token for ${calleeUid} is unregistered`);
      return fail("callee_unreachable", 404);
    }
    console.log(`call start: no device rang for ${calleeUid}`);
    return fail("callee_unreachable", 404);
  }

  await chargeQuota(env, CALL_QUOTA, callerUid);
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
  const callee = await account(env, uid);
  if (!callee) return fail("forbidden", 403);
  const calleeTeacher = await isTeacher(env, callee.email);

  const turn = await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId });
  const now = Date.now();
  await firestorePatch(env, `calls/${callId}`, {
    status: "accepted",
    answeredAt: ts(now),
    expiresAt: ts(now + CALL_TTL_MS),
    // الرد معناه إن العضو بقى جوه المكالمة، والحقل ده هو اللي الشاشة بتقراه.
    // Answering means the member is now inside the call, and that field is what the screen reads.
    [memberField(uid)]: member(MEMBER_JOINED, callee, roleOf(callee, calleeTeacher), now)
  });
  return json({ turn });
}

/**
 * POST /turn — {callId} → {turn}. توكن جديد في نص المكالمة، والطرفين بس. عدّاده لوحده (TURN_QUOTA)،
 * فمكالمة وصلت لحد المكالمات مابتقفلش التجديد، وتجديد كتير مابياكلش من حد المكالمات.
 * الأخطاء: 403 مش طرف في مكالمة شغالة، 429 turn_rate_limited.
 *
 * POST /turn — {callId} → {turn}. A fresh token mid-call, for the parties only. Its own counter
 * (TURN_QUOTA), so a person at the call limit can still refresh, and a refresh loop never eats the
 * call allowance. Errors: 403 not part of a live call, 429 turn_rate_limited.
 */
export async function handleTurn(request, env, claims) {
  const uid = claims.sub;
  const body = await readBody(request);
  const callId = idFrom(body, "callId");
  if (!callId) return fail("forbidden", 403);
  if (!callsConfigured(env)) return fail("not_configured", 500);

  const call = await firestoreGet(env, `calls/${callId}`);
  const fields = call ? call.fields || {} : null;
  // أي عضو في المكالمة، مش المتصل والمستقبل بس: التالت محتاج توكن برضه.
  // Any member of the call, not just caller and callee: the third person needs a token too.
  const partOfCall = Boolean(fields)
    && (participantsOf(fields).includes(uid) || fields.callerUid === uid || fields.calleeUid === uid);
  if (!partOfCall || !ACTIVE.includes(fields.status)) return fail("forbidden", 403);
  if (!(await quotaLeft(env, TURN_QUOTA, uid, turnLimit(env)))) return fail("turn_rate_limited", 429);

  const turn = await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId });
  await chargeQuota(env, TURN_QUOTA, uid);
  return json({ turn });
}

/**
 * POST /call/join — {callId} → {turn}. أي عضو في مكالمة شغالة، مش المستقبل بس: ده اللي بيخلّي التالت
 * ينضم، واللي خرج يرجع. بيعلّم العضو joined ويرجّع توكن TURN، وأول واحد ينضم على مكالمة بترن هو اللي
 * بيحوّلها لـaccepted.
 *
 * الأخطاء: 403 مش عضو، 404 مفيش مكالمة، 409 المكالمة خلصت، 429 كتير.
 *
 * POST /call/join — {callId} → {turn}. Any member of a live call, not only the callee: this is what
 * lets the third person in and what a person who left comes back through. It marks the member joined
 * and hands back a TURN token, and the first one to join a ringing call is what turns it accepted.
 *
 * Errors: 403 not a member, 404 no such call, 409 the call is over, 429 too many.
 */
export async function handleCallJoin(request, env, claims) {
  const uid = claims.sub;
  const body = await readBody(request);
  const callId = idFrom(body, "callId");
  if (!callId) return fail("bad_request", 400);
  if (!callsConfigured(env)) return fail("not_configured", 500);

  const call = await firestoreGet(env, `calls/${callId}`);
  if (!call) return fail("call_not_found", 404);
  const fields = call.fields || {};
  if (!participantsOf(fields).includes(uid)) return fail("forbidden", 403);
  if (!ACTIVE.includes(fields.status)) return fail("call_not_active", 409);
  if (!(await quotaLeft(env, CALL_QUOTA, uid, callLimit(env)))) return fail("rate_limited", 429);

  const person = await account(env, uid);
  if (!person) return fail("forbidden", 403);
  if (person.suspended) return fail("forbidden", 403);

  const now = Date.now();
  const turn = await turnCredentials(env, CALL_TURN_TTL, { clientIp: clientIp(request), room: callId });
  const patch = {
    [memberField(uid)]: member(MEMBER_JOINED, person, roleOf(person, await isTeacher(env, person.email)), now),
    expiresAt: ts(now + CALL_TTL_MS)
  };
  if (fields.status === "ringing") {
    patch.status = "accepted";
    patch.answeredAt = ts(now);
  }
  await firestorePatch(env, `calls/${callId}`, patch);
  await chargeQuota(env, CALL_QUOTA, uid);
  return json({ turn });
}

/**
 * POST /call/add — {callId, uid} → {callId, calleeName, participants}. عضو بيضيف واحد تالت للمكالمة.
 * الصلاحية زي /call/start بالحرف: اللي بيضيف معلم، أو الاتنين أصحاب. والسقف تلاتة.
 *
 * الأخطاء: 400 طلب غلط، 403 ممنوع، 404 مش موجود أو مش متاح، 409 مشغول أو كاملة أو هو أصلًا جوه،
 * 429 كتير، 500 مش متظبط، 502 سيرفر.
 *
 * POST /call/add — {callId, uid} → {callId, calleeName, participants}. A member adds a third person to
 * the call. Permission is the same as /call/start word for word: the adder is a teacher, or the two are
 * friends. The cap is three.
 */
export async function handleCallAdd(request, env, claims) {
  const adder = claims.sub;
  const body = await readBody(request);
  const callId = idFrom(body, "callId");
  const calleeUid = idFrom(body, "uid");
  if (!callId || !calleeUid || calleeUid === adder) return fail("bad_request", 400);
  if (!callsConfigured(env)) return fail("not_configured", 500);
  if (!(await quotaLeft(env, CALL_QUOTA, adder, callLimit(env)))) return fail("rate_limited", 429);

  const call = await firestoreGet(env, `calls/${callId}`);
  if (!call) return fail("call_not_found", 404);
  const fields = call.fields || {};
  const participants = participantsOf(fields);
  if (!participants.includes(adder)) return fail("forbidden", 403);
  if (!ACTIVE.includes(fields.status)) return fail("call_not_active", 409);
  if (participants.includes(calleeUid)) return fail("already_in", 409);
  if (participants.length >= MAX_PARTICIPANTS) return fail("full", 409);

  const adderAccount = await account(env, adder);
  if (!adderAccount) return fail("forbidden", 403);
  const person = await account(env, calleeUid);
  if (!person) return fail("callee_not_found", 404);
  if (adderAccount.suspended || person.suspended) return fail("forbidden", 403);

  const adderTeacher = await isTeacher(env, adderAccount.email);
  const personTeacher = adderTeacher ? false : await isTeacher(env, person.email);
  const friends = adderTeacher || personTeacher ? false : await areFriends(env, adder, calleeUid);
  if (!adderTeacher && !personTeacher && !friends) return fail("forbidden", 403);

  if (await busyCall(env, calleeUid)) return fail("conflict", 409);

  const devices = await deviceTokens(env, calleeUid, person);
  if (!devices.length) {
    console.log(`call add: no device token for ${calleeUid}`);
    return fail("callee_unreachable", 404);
  }

  const now = Date.now();
  const personRole = roleOf(person, personTeacher);
  await firestorePatch(env, `calls/${callId}`, {
    participants: participants.concat([calleeUid]),
    [memberField(calleeUid)]: member(MEMBER_RINGING, person, personRole, now)
  });

  // الاسم اللي بيتقال للطرف الجديد: التاني اللي جوه المكالمة، لو فيه.
  // The name the newcomer hears: the other person already in the call, when there is one.
  const withName = participants
    .filter((other) => other !== adder)
    .map((other) => {
      const m = fields[memberField(other)];
      return m && m.state === MEMBER_JOINED && typeof m.name === "string" ? m.name.trim() : "";
    })
    .find((name) => name) || "";

  let ring;
  try {
    ring = await ringEveryDevice(env, calleeUid, devices, {
      type: "call",
      callId,
      fromUid: adder,
      callerName: adderAccount.name || adderAccount.email,
      callerRole: roleOf(adderAccount, adderTeacher),
      group: true,
      count: participants.length + 1,
      withName
    });
  } catch (error) {
    // الإضافة فشلت والجهاز ما رنش: المعرّف بيتشال تاني عشان المكالمة ما تفضلش بتلاتة من غير جهاز.
    // The add failed and the phone never rang: the id is taken back out so the call is not left at three
    // with a device that never joined.
    await firestorePatch(env, `calls/${callId}`, {
      participants,
      [memberField(calleeUid)]: member(MEMBER_LEFT, person, personRole, Date.now())
    });
    throw error;
  }
  if (!ring.rang) {
    await firestorePatch(env, `calls/${callId}`, {
      participants,
      [memberField(calleeUid)]: member(MEMBER_LEFT, person, personRole, Date.now())
    });
    if (ring.mismatch) {
      console.log(`call add: the token for ${calleeUid} belongs to another Firebase project`);
      return fail("callee_push_mismatch", 502);
    }
    if (ring.dead) {
      console.log(`call add: the token for ${calleeUid} is unregistered`);
      return fail("callee_unreachable", 404);
    }
    console.log(`call add: no device rang for ${calleeUid}`);
    return fail("callee_unreachable", 404);
  }

  await chargeQuota(env, CALL_QUOTA, adder);
  return json({
    callId,
    calleeName: person.name || person.email,
    participants: participants.length + 1,
    group: true
  });
}
