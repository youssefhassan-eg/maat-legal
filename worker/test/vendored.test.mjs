/**
 * الملف المنشور منسوخ هنا بالحرف، والاختبار ده بيمنع أي حد يعدّل فيه بالغلط: بصمة الملف لازم
 * تفضل هي هي. أي تغيير في منطق المساعد بيتم في مصدره، بيتنشر، وبعدين بيتنسخ هنا من جديد.
 *
 * The published file is copied here word for word, and this test stops anyone editing it by mistake:
 * the hash must stay the same. Any change to the assistant's logic happens in its own source, gets
 * deployed, and is then copied here again.
 */
import test from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const HERE = dirname(fileURLToPath(import.meta.url));
const FILE = join(HERE, "..", "maat-assistant.worker.js");

/** بصمة الملف المنشور على maat-assistant (٤٥١٣٢ بايت، ١٠٥٨ سطر). / The deployed file's hash. */
const PUBLISHED = "8e41feb23f92ed7a359426c076954629dfcbd656f8fd99bd9bca9aec3bfe3bd0";

test("the vendored assistant is the published file, byte for byte", () => {
  const actual = createHash("sha256").update(readFileSync(FILE)).digest("hex");
  assert.equal(actual, PUBLISHED, "worker/maat-assistant.worker.js must stay the published file");
});
