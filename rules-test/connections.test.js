/**
 * اختبارات قواعد الصداقة: الطلب بيتعمل pending، والقبول بيكتبه الطرف التاني بس. من غير الشرطين
 * دول كان أي حساب يقدر يكتب friends على نفسه ويبقى صاحب أي حد، والمكالمة بتعتمد على نفس المستند
 * في إذن الاتصال.
 *
 * Friendship rules tests: a request is filed as pending, and the acceptance is written by the other
 * side alone. Without the two, any account could write friends on itself and be everybody's friend,
 * and the call permission reads this very document.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, setDoc, updateDoc } = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const ASKER = { uid: 'asker-1', email: 'asker@example.com' };
const OTHER = { uid: 'other-1', email: 'other@example.com' };

let env;

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // طلب لسه مفتوح، عشان نشوف مين يقدر يقبله. / An open request, to see who may accept it.
    await setDoc(doc(db, 'connections', 'pending-1'), {
      a: ASKER.uid,
      b: OTHER.uid,
      status: 'pending',
      requestedBy: ASKER.uid,
      createdAt: 1
    });
  });
});

after(async () => {
  await env.cleanup();
});

const as = (user) =>
  env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();

/** طلب صداقة زي اللي التطبيق بيكتبه بالحرف. / A friend request exactly as the app writes it. */
function request(id, status = 'pending') {
  return {
    a: ASKER.uid,
    b: OTHER.uid,
    status,
    requestedBy: ASKER.uid,
    createdAt: 1
  };
}

test('الطلب بيتعمل pending', async () => {
  await assertSucceeds(setDoc(doc(as(ASKER), 'connections', 'new-1'), request('new-1')));
});

test('مفيش صداقة جاهزة من التطبيق', async () => {
  await assertFails(setDoc(doc(as(ASKER), 'connections', 'ready-1'), request('ready-1', 'friends')));
});

test('صاحب الطلب مايقبلش نفسه', async () => {
  await assertFails(updateDoc(doc(as(ASKER), 'connections', 'pending-1'), { status: 'friends' }));
});

test('الطرف التاني بيقبل الطلب', async () => {
  await assertSucceeds(updateDoc(doc(as(OTHER), 'connections', 'pending-1'), { status: 'friends' }));
});

test('مفيش حالة تانية غير القبول', async () => {
  await assertFails(updateDoc(doc(as(OTHER), 'connections', 'pending-1'), { status: 'pending' }));
  await assertFails(updateDoc(doc(as(OTHER), 'connections', 'pending-1'), { status: 'blocked' }));
});
