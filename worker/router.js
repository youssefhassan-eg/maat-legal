/**
 * راوتر رقيق فوق المساعد المنشور: مسارات المكالمات بتروح لدوال في `calls.js`، وأي مسار تاني بيروح
 * للمساعد نفسه (`maat-assistant.worker.js`) زي ما هو بالحرف — نفس الملف المنشور، متغيّرش فيه حرف.
 *
 * A thin router over the published assistant: the call paths go to the handlers in `calls.js`, and
 * every other path goes to the assistant itself (`maat-assistant.worker.js`) word for word — the same
 * published file, not one character changed.
 */
import assistant, { CertsUnavailable, verifyIdToken } from "./maat-assistant.worker.js";
import { handleCallAdd, handleCallAnswer, handleCallJoin, handleCallStart, handleTurn } from "./calls.js";
import { ConfigError, fail } from "./errors.js";

/** حد الأسئلة اليومي الافتراضي لكل حساب. / The default daily question cap per account. */
export const DEFAULT_DAILY_LIMIT = 60;

/** تاريخ اليوم بتوقيت مصر بصيغة YYYY-MM-DD، عشان اليوم يتقفل نص الليل عندنا مش بتوقيت جرينتش. */
/** Today's date in Cairo as YYYY-MM-DD, so the day rolls over at our midnight, not at UTC's. */
export function cairoDay(now = new Date()) {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Cairo" }).format(now);
}

/**
 * حارس المساعد: حساب موقوف بالـuid، وحد أسئلة يومي فوق الحد الساعي اللي جوه المساعد نفسه.
 * بيرجع رد خطأ لو الطلب مرفوض، أو null لو الطلب يمشي للمساعد.
 *
 * The assistant's guard: an account blocked by uid, and a daily question cap on top of the hourly
 * one inside the assistant itself. Returns an error reply when the request is refused, or null when
 * it should go through.
 */
async function guardAssistant(request, env, verify) {
  if (new URL(request.url).pathname !== "/v1/answer") return null;
  if (request.method !== "POST") return null;
  const token = bearerToken(request);
  if (!token || !env.RATE) return null;
  let claims = null;
  try {
    claims = await verify(token);
  } catch (error) {
    if (error instanceof CertsUnavailable) return fail("upstream_error", 502);
    return null;
  }
  const uid = claims && claims.sub;
  if (!uid) return null;
  if ((await env.RATE.get(`blk:${uid}`)) === "1") return fail("blocked_user", 403);
  const limit = parseInt(env.DAILY_LIMIT || "", 10) || DEFAULT_DAILY_LIMIT;
  const key = `rl:day:${uid}:${cairoDay()}`;
  const used = parseInt((await env.RATE.get(key)) || "0", 10) || 0;
  if (used >= limit) return fail("daily_limit", 429);
  await env.RATE.put(key, String(used + 1), { expirationTtl: 172800 });
  return null;
}

/**
 * البرومبت الرسمي بيتقرا من متغير `ASSISTANT_PROMPT` في الـWorker، وبيحل محل اللي جاي من التطبيق.
 * لو المتغير فاضي، الطلب بيمشي زي ما هو للمساعد المنشور بالحرف.
 *
 * The official prompt comes from the Worker variable `ASSISTANT_PROMPT` and replaces whatever the
 * app sent. With the variable empty the request goes to the published assistant untouched.
 */
/**
 * السطر اللي بيتحط آخر التعليمة لما التطبيق ميبعتش نصوص مواد. المساعد بيجاوب من معرفته العامة،
 * بس أول جملة في الرد لازم تقول للطالب إن الإجابة مش من نصوص التطبيق، وقارئ الشاشة هيقراها.
 *
 * The line appended when the app sends no article texts: the assistant answers from general
 * knowledge, but the first sentence of the reply must tell the reader the answer is not from the
 * app's texts, and the screen reader reads it out.
 */
export const NO_SOURCES_NOTE =
  "مفيش نصوص مواد من التطبيق في الطلب ده. جاوب من معرفتك العامة، وأول جملة في الرد تكون بالحرف: " +
  "«ده مش من نصوص المواد اللي في التطبيق، راجعه بنفسك». وممنوع تذكر رقم مادة أو سنة في الرد ده " +
  "إلا لو قلت إنها غير متحققة.";

/**
 * البلوك اللي بيتحط لما التطبيق يبعت نصوص المواد: المساعد بيجاوب من النصوص دي بس، وبينسب كل حكم
 * لقانونه ورقم مادته، ولو النصوص مش كفاية بيقول كده صريح قبل ما يكمّل من بره.
 *
 * The block used when the app sends article texts: the assistant answers from those texts only,
 * attributes every rule to its law and article number, and says so plainly when the texts are not
 * enough before it goes outside them.
 */
export const WITH_SOURCES_NOTE =
  "تحت نصوص مواد من التطبيق. جاوب من النصوص دي بس، وماتضيفش قاعدة ولا رقم مادة مش موجود فيها. " +
  "اذكر اسم القانون ورقم المادة مع كل حكم بتنقله، بالشكل: قانون … المادة …. ولو النصوص دي مش كفاية " +
  "للإجابة، قول في جملة واضحة إن اللي في التطبيق مش كافي، وبعد كده كمّل من معرفتك العامة بس بعد ما " +
  "تقول للطالب إن الجزء ده مش من نصوص التطبيق.";

/** أقصى عدد نصوص مواد بيتبعت للموديل في الطلب الواحد. / The most article texts sent per request. */
export const MAX_SOURCES = 6;

/** أقصى مجموع أحرف لكل النصوص اللي بتتبعت. / The most characters across all the texts sent. */
export const MAX_SOURCE_CHARS = 10000;

/**
 * أقصى مجموع أحرف للتعليمة والسؤال مع بعض. السقف اللي فوق بيسيب الباب مفتوح للتكلفة، وده بيقفله:
 * أي طلب أطول من كده بيترفض قبل ما يوصل للموديل.
 *
 * The most characters for the instruction and the question together. The ceiling above leaves the
 * cost door open, and this closes it: anything longer is refused before it reaches the model.
 */
export const MAX_TOTAL_CHARS = 24000;

/**
 * نصوص المواد من جسم الطلب: بنشيل الفاضي، وبنحدّ العدد ومجموع الأحرف، وبنقصّ الطويل عشان الطلب
 * مايكبرش من غير ما نرفضه كله.
 *
 * The article texts from the request body: empties dropped, the count and the total characters
 * capped, and the long one clipped so a request does not grow instead of being refused whole.
 */
export function readSources(body) {
  const raw = Array.isArray(body?.sources) ? body.sources : [];
  const out = [];
  let total = 0;
  for (const item of raw) {
    if (out.length >= MAX_SOURCES || total >= MAX_SOURCE_CHARS) break;
    if (!item || typeof item !== "object") continue;
    const text = typeof item.text === "string" ? item.text.trim() : "";
    if (!text) continue;
    const room = MAX_SOURCE_CHARS - total;
    const clipped = text.slice(0, room);
    total += clipped.length;
    const law = typeof item.law === "string" ? item.law.trim().slice(0, 160) : "";
    const article =
      typeof item.article === "string" || typeof item.article === "number"
        ? String(item.article).trim().slice(0, 24)
        : "";
    out.push({ law, article, text: clipped });
  }
  return out;
}

/**
 * التعليمة النهائية: برومبت الـWorker، وبعده بلوك المصادر. النهارده مفيش مسار مصادر لسه، فالبلوك
 * اللي بيتحط هو بلوك «مفيش نصوص». لما التطبيق يبعت نصوص المواد، البلوك بيتغيّر معاه.
 *
 * The final instruction: the Worker's prompt, then the sources block. There is no sources path yet,
 * so the block appended is the no-sources one. When the app starts sending article texts, the block
 * changes with it.
 */
export function assistantSystem(prompt, sources = []) {
  const base = typeof prompt === "string" ? prompt.trim() : "";
  if (!base) return "";
  const list = Array.isArray(sources) ? sources : [];
  if (!list.length) return base + "\n\n" + NO_SOURCES_NOTE;
  const lines = list.map((source, index) => {
    const head = [source.law, source.article ? "المادة " + source.article : ""].filter(Boolean).join(" — ");
    return `[${index + 1}] ${head}\n${source.text}`;
  });
  return base + "\n\n" + WITH_SOURCES_NOTE + "\n\n" + lines.join("\n\n");
}

async function forwardToAssistant(request, env, ctx) {
  const prompt = typeof env?.ASSISTANT_PROMPT === "string" ? env.ASSISTANT_PROMPT.trim() : "";
  if (!prompt || request.method !== "POST") return assistant.fetch(request, env, ctx);
  let body;
  try {
    body = await request.clone().json();
  } catch {
    return assistant.fetch(request, env, ctx);
  }
  if (!body || typeof body !== "object") return assistant.fetch(request, env, ctx);
  const system = assistantSystem(prompt, readSources(body));
  const user = typeof body.user === "string" ? body.user : "";
  if (system.length + user.length > MAX_TOTAL_CHARS) return fail("too_long", 413);
  const { sources, ...rest } = body;
  const forwarded = new Request(request.url, {
    method: "POST",
    headers: request.headers,
    body: JSON.stringify({ ...rest, system })
  });
  return assistant.fetch(forwarded, env, ctx);
}

/** المسارات الجديدة، وكل واحد لازم POST. / The new paths, each of them POST only. */
const ROUTES = new Map([
  ["/call/start", handleCallStart],
  ["/call/answer", handleCallAnswer],
  // مكالمة جماعية: التالت بينضم، وعضو بيضيف واحد.
  // Group calls: the third person joins, and a member adds somebody.
  ["/call/join", handleCallJoin],
  ["/call/add", handleCallAdd],
  ["/turn", handleTurn]
]);

/** التوكن من الهيدر. / The token from the header. */
function bearerToken(request) {
  const header = request.headers.get("authorization") || "";
  return header.toLowerCase().startsWith("bearer ") ? header.slice(7).trim() : "";
}

/**
 * الـWorker. `deps.verify` بيتحط في الاختبارات بدل فحص التوكن الحقيقي (اللي بينادي شهادات جوجل)،
 * وفي الإنتاج بيفضل `verifyIdToken` بتاع المساعد — نفس الفحص، مش نسخة تانية.
 *
 * The Worker. `deps.verify` replaces the real token check in tests (which fetches Google's
 * certificates); in production it stays the assistant's own `verifyIdToken` — the same check, not a
 * second copy.
 */
export function createWorker(deps = {}) {
  const verify = deps.verify || verifyIdToken;
  return {
    async fetch(request, env, ctx) {
      const path = new URL(request.url).pathname;
      const route = ROUTES.get(path);
      if (!route) {
        const denied = await guardAssistant(request, env, verify);
        if (denied) return denied;
        return forwardToAssistant(request, env, ctx);
      }
      if (request.method !== "POST") return fail("not_found", 404);

      let claims = null;
      try {
        claims = await verify(bearerToken(request));
      } catch (error) {
        if (error instanceof CertsUnavailable) {
          console.log(`call certs unavailable: ${error.message}`);
          return fail("upstream_error", 502);
        }
        console.log(`call token check failed: ${error && error.message}`);
        claims = null;
      }
      if (!claims || !claims.sub) return fail("unauthorized", 401);

      try {
        return await route(request, env, claims);
      } catch (error) {
        if (error instanceof ConfigError) {
          console.log(`${path}: ${error.message}`);
          return fail("not_configured", 500);
        }
        console.log(`${path}: ${error && error.message}`);
        return fail("upstream_error", 502);
      }
    }
  };
}

export default createWorker();
