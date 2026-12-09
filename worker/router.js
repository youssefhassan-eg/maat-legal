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
      if (!route) return assistant.fetch(request, env, ctx);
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
