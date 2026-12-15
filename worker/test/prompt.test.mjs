/**
 * التعليمة اللي بتتبعت للموديل لما البرومبت يتحط في متغير الـWorker: برومبت المتغير، وبعده بلوك
 * المصادر. النهارده مفيش نصوص مواد، فالبلوك بيطلب من المساعد يقول للطالب إن الإجابة مش من نصوص
 * التطبيق، والجملة دي لازم تبقى في أول الرد عشان قارئ الشاشة يقراها الأول.
 *
 * The instruction sent to the model when the prompt lives in a Worker variable: the variable's
 * prompt, then the sources block. There are no article texts yet, so the block makes the assistant
 * tell the reader the answer is not from the app's texts, and that sentence must come first in the
 * reply so the screen reader reads it first.
 */
import test from "node:test";
import assert from "node:assert/strict";
import { assistantSystem, NO_SOURCES_NOTE } from "../router.js";

const WARNING = "ده مش من نصوص المواد اللي في التطبيق، راجعه بنفسك";

test("the prompt from the variable comes first, then the no-sources block", () => {
  const system = assistantSystem("  برومبت المتغير  ");
  assert.ok(system.startsWith("برومبت المتغير"), system);
  assert.ok(system.endsWith(NO_SOURCES_NOTE), system);
  assert.equal(system, "برومبت المتغير\n\n" + NO_SOURCES_NOTE);
});

test("the no-sources block asks for the warning as the first sentence, word for word", () => {
  const system = assistantSystem("برومبت");
  assert.ok(system.includes("أول جملة في الرد"), system);
  assert.ok(system.includes(WARNING), system);
  // الجملة نفسها بين علامات تنصيص عشان الموديل يكتبها بالحرف، مش يعيد صياغتها.
  // The sentence sits in quotes so the model writes it word for word instead of paraphrasing it.
  assert.ok(system.includes("«" + WARNING + "»"), system);
});

test("the no-sources block forbids article numbers and years unless marked unverified", () => {
  const system = assistantSystem("برومبت");
  assert.ok(system.includes("ممنوع تذكر رقم مادة أو سنة"), system);
  assert.ok(system.includes("غير متحققة"), system);
});

test("an empty prompt sends no instruction at all, so the app's own text is used", () => {
  assert.equal(assistantSystem(""), "");
  assert.equal(assistantSystem(undefined), "");
  assert.equal(assistantSystem("   "), "");
});
