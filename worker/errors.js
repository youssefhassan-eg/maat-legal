/**
 * أخطاء مسارات المكالمات بنفس شكل المساعد: `{error: {code, message_ar}}`. التطبيق بيعرض
 * `message_ar` زي ما هو وبيستخدم `code` في المنطق، فالشكل واحد في كل الـWorker.
 *
 * Call route errors in the assistant's own shape: `{error: {code, message_ar}}`. The app shows
 * `message_ar` as it is and branches on `code`, so the shape is the same across the whole Worker.
 */

/** الرسايل العربية اللي التطبيق بيقولها للمستخدم زي ما هي. / The Arabic lines the app says as they are. */
export const MESSAGES = {
  unauthorized: "لازم تسجّل دخول عشان تستخدم المكالمات. سجّل دخول وجرّب تاني.",
  bad_request: "الطلب مش واضح. جرّب تاني.",
  forbidden: "مش مسموح بالمكالمة دي. المكالمات بين الأصدقاء، أو بين طالب ومعلم.",
  not_found: "المسار مش موجود.",
  callee_not_found: "مش لاقي حساب الشخص اللي بتحاول تتصل بيه.",
  callee_unreachable: "الشخص ده مش متاح دلوقتي. جرّب تكلمه بعد شوية.",
  // جهاز الشخص متسجل على مشروع Firebase تاني، فFCM بيرفض المُرسل نفسه. ده مش «مش متاح»، والرسالة
  // بتقول السبب الحقيقي بدل ما تخمّن.
  // The person's phone is registered on another Firebase project, so FCM refuses the sender itself.
  // That is not "unavailable", and the line names the real reason instead of guessing.
  callee_push_mismatch: "مش قادرين نبعت المكالمة لجهاز الشخص ده: جهازه متسجل على مشروع Firebase تاني. المشكلة مش في الشبكة ولا في الحساب. (callee_push_mismatch)",
  conflict: "فيه مكالمة شغالة بالفعل. اقفلها وجرّب تاني.",
  call_not_found: "المكالمة دي مش موجودة.",
  call_not_ringing: "المكالمة دي مش بترن دلوقتي.",
  rate_limited: "وصلت للحد الأقصى من المكالمات في الساعة دي. المكالمات هتشتغل تاني أول ما الساعة تخلص، فاستنى شوية وجرّب من غير ما تعيد وتزيد.",
  // عدّاد /turn لوحده: المكالمة نفسها شغالة، والمحتاج يتجدد هو توكن الترحيل بس.
  // /turn has its own counter: the call itself is fine, only the relay token needs renewing.
  turn_rate_limited: "وصلت للحد الأقصى من طلبات بيانات الترحيل في الساعة دي. لو المكالمة شغالة كمّلها زي ما هي، واستنى شوية لو محتاج تجدد بيانات الترحيل.",
  // المساعد: حد يومي لكل حساب، وحساب موقوف من ناحية المساعد.
  // The assistant: a daily cap per account, and an account blocked from the assistant.
  daily_limit: "وصلت لحد الأسئلة بتاع النهاردة. جرّب تاني بكرة.",
  // سقف المشروع كله: مش حساب الطالب، الخدمة نفسها وصلت لحدها في اليوم ده.
  // The whole project's cap: not the reader's own account, the service itself reached its limit today.
  project_limit: "المساعد وصل لحد الاستخدام بتاع النهاردة. جرّب تاني بكرة.",
  blocked_user: "الحساب ده مش مسموح له يستخدم المساعد دلوقتي.",
  too_long: "الطلب طويل أوي. جرّب سؤال أقصر.",
  not_configured: "المكالمات مش متظبطة على السيرفر.",
  upstream_error: "السيرفر مش قادر يكمّل الطلب دلوقتي. جرّب تاني بعد شوية."
};

/** رد JSON، بنفس شكل رد المساعد. / A JSON reply in the assistant's own shape. */
export function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store"
    }
  });
}

/** رد خطأ بالكود والرسالة العربية. / An error reply carrying the code and the Arabic line. */
export function fail(code, status) {
  return json({ error: { code, message_ar: MESSAGES[code] || MESSAGES.upstream_error } }, status);
}

/** خدمة خارجية (TURN أو FCM أو Firestore) ردّت بغير المتوقع. / An outside service answered wrong. */
export class UpstreamError extends Error {
  constructor(message) {
    super(message);
    this.name = "UpstreamError";
  }
}

/** إعداد ناقص على السيرفر: سر مش موجود. / Missing server configuration: a secret that is not set. */
export class ConfigError extends Error {
  constructor(message) {
    super(message);
    this.name = "ConfigError";
  }
}
