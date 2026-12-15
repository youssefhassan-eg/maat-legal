/**
 * نصوص المواد اللي التطبيق بيبعتها: بتتحول لبلوك نصوص بيتحط آخر التعليمة، والمساعد بيسيب مسار
 * «مفيش نصوص» ويمشي على مسار «جاوب من النصوص دي بس» وينسب كل حكم لقانونه ومادته. ولو النصوص مش
 * كفاية، بيقول كده صريح قبل ما يكمّل من بره. السقوف بتحمي التكلفة: عدد النصوص، ومجموع أحرفها،
 * ومجموع التعليمة والسؤال مع بعض.
 *
 * The article texts the app sends: they become a sources block at the end of the instruction, and
 * the assistant leaves the no-sources path for the answer-from-these-texts-only path, attributing
 * every rule to its law and article. When the texts are not enough it says so plainly before going
 * outside them. The caps protect the cost: the number of texts, their total characters, and the
 * instruction plus question together.
 */
import test from "node:test";
import assert from "node:assert/strict";
import {
  assistantSystem,
  readSources,
  NO_SOURCES_NOTE,
  WITH_SOURCES_NOTE,
  MAX_SOURCES,
  MAX_SOURCE_CHARS,
  MAX_TOTAL_CHARS,
  createWorker
} from "../router.js";
import { installFetch, makeEnv, makeStore } from "./fake.mjs";

const BASE = "https://maat-assistant.maat-legal.workers.dev";
const WARNING = "ده مش من نصوص المواد اللي في التطبيق، راجعه بنفسك";

test("with sources the instruction asks for the app's texts only, and drops the no-sources line", () => {
  const system = assistantSystem("برومبت", [{ law: "قانون العقوبات", article: "234", text: "نص المادة" }]);
  assert.ok(system.includes(WITH_SOURCES_NOTE), system);
  assert.ok(!system.includes(NO_SOURCES_NOTE), system);
  assert.ok(system.includes("[1] قانون العقوبات — المادة 234"), system);
  assert.ok(system.includes("نص المادة"), system);
});

test("each source is numbered and carries its law and article number", () => {
  const system = assistantSystem("برومبت", [
    { law: "قانون العقوبات", article: "234", text: "أ" },
    { law: "القانون المدني", article: "147", text: "ب" }
  ]);
  assert.ok(system.includes("[1] قانون العقوبات — المادة 234"), system);
  assert.ok(system.includes("[2] القانون المدني — المادة 147"), system);
});

test("no sources keeps the warning path, unchanged", () => {
  assert.equal(assistantSystem("برومبت", []), "برومبت\n\n" + NO_SOURCES_NOTE);
  assert.ok(assistantSystem("برومبت").includes(WARNING));
});

test("junk entries are dropped, and the number of texts is capped", () => {
  const body = { sources: [null, 5, { text: "   " }, { law: "ق", article: 1, text: "نص" }] };
  const one = readSources(body);
  assert.equal(one.length, 1);
  assert.equal(one[0].article, "1");
  const many = readSources({ sources: Array.from({ length: MAX_SOURCES + 4 }, () => ({ law: "ق", article: "1", text: "نص" })) });
  assert.equal(many.length, MAX_SOURCES);
});

test("the total characters of the texts are capped, and the last one is clipped", () => {
  const sources = readSources({ sources: [{ law: "ق", article: "1", text: "ا".repeat(MAX_SOURCE_CHARS) }, { law: "ق", article: "2", text: "ب".repeat(500) }] });
  const total = sources.reduce((sum, s) => sum + s.text.length, 0);
  assert.equal(total, MAX_SOURCE_CHARS);
  assert.equal(sources.length, 1);
});

test("a request over the total budget is refused before the model is called", async () => {
  installFetch({ store: makeStore() });
  const env = await makeEnv({ ASSISTANT_PROMPT: "x".repeat(MAX_TOTAL_CHARS), DAILY_LIMIT: "60" });
  const worker = createWorker({ verify: async () => ({ sub: "uid-1" }) });
  const res = await worker.fetch(
    new Request(BASE + "/v1/answer", {
      method: "POST",
      headers: { "content-type": "application/json", authorization: "Bearer token" },
      body: JSON.stringify({ user: "س".repeat(8000) })
    }),
    env,
    {}
  );
  assert.equal(res.status, 413);
  assert.equal((await res.json()).error.code, "too_long");
});
