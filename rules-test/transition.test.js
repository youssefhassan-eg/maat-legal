/**
 * انتقال الشكل: خلال الفترة اللي فيها نسختين من التطبيق شغالة في نفس الوقت، القواعد لازم تقبل
 * **الشكل القديم والشكل الجديد** لنفس المستند، وإلا النسخة اللي لسه ما اتحدّثتش بتفشل كتابتها
 * من غير ما حد يحس. الاختبار بيكتب الشكلين تحت نفس القواعد، وكل واحد لازم يعدّي.
 *
 * الشكلان اللي اتغيّروا في ١.١:
 * - `users/{uid}/devices/{token}`: كان `{token, platform, updatedAt}`، وبقى معاهم `versionCode`
 *   و`versionName` (نسخة التطبيق اللي على الجهاز).
 * - `users/{uid}`: بقى فيه `lastStudyChange` (سطر سجل مكان الدراسة). النسخة القديمة مابتبعتوش،
 *   والجديدة بتبعت القيمة الموجودة زي ما هي لما المكان ما اتغيّرش.
 *
 * وكمان بيتأكد إن القواعد لسه بتحرس: حقل مش متفق عليه في نفس المستند بيترفض، فالاختبار مش بس
 * «كل حاجة بتعدّي».
 *
 * Shape transition: while two app versions are live at the same time, the rules must accept **both
 * the old shape and the new shape** of the same document, otherwise the version that has not been
 * updated yet fails its write without anyone noticing. The test writes both shapes under the same
 * rules, and each one must pass.
 *
 * The two shapes that changed in 1.1:
 * - `users/{uid}/devices/{token}`: was `{token, platform, updatedAt}`, now also carries `versionCode`
 *   and `versionName` (the app version installed on that phone).
 * - `users/{uid}`: now carries `lastStudyChange` (a line in the study-place log). The old version
 *   never sends it, and the new one sends the existing value unchanged when the place did not move.
 *
 * And it also checks the rules still guard: a field nobody agreed on in the same document is
 * refused, so the test is not just "everything passes".
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'cd rules-test && npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, setDoc, updateDoc, serverTimestamp } = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const STUDENT = { uid: 'tr-student-1', email: 'tr-student@example.com' };

let env;

function as(user) {
  return env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();
}

/** ملف الحساب زي اللي التطبيق بيكتبه. / The account document exactly as the app writes it. */
function userDoc(extra = {}) {
  return Object.assign({
    uid: STUDENT.uid,
    email: STUDENT.email,
    name: 'طالب',
    gender: 'male',
    birthdate: '',
    blind: false,
    governorate: 'القاهرة',
    university: 'جامعة القاهرة',
    faculty: 'الحقوق',
    createdAt: 1,
    lastSeen: 2
  }, extra);
}

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // مستند قديم: من غير lastStudyChange خالص.
    // An old document: no lastStudyChange at all.
    await setDoc(doc(db, 'users', STUDENT.uid), userDoc());
  });
});

after(async () => { await env.cleanup(); });

test('devices: the old three-field shape still writes during the transition', async () => {
  const db = as(STUDENT);
  await assertSucceeds(setDoc(doc(db, 'users', STUDENT.uid, 'devices', 'tok-old'), {
    token: 'tok-old',
    platform: 'android',
    updatedAt: serverTimestamp()
  }));
});

test('devices: the new shape with the app version writes too, under the same rules', async () => {
  const db = as(STUDENT);
  await assertSucceeds(setDoc(doc(db, 'users', STUDENT.uid, 'devices', 'tok-new'), {
    token: 'tok-new',
    platform: 'android',
    versionCode: 44,
    versionName: '1.1',
    updatedAt: serverTimestamp()
  }));
});

test('devices: an old device document is upgraded in place by the new version', async () => {
  const db = as(STUDENT);
  await assertSucceeds(setDoc(doc(db, 'users', STUDENT.uid, 'devices', 'tok-old'), {
    token: 'tok-old',
    platform: 'android',
    versionCode: 44,
    versionName: '1.1',
    updatedAt: serverTimestamp()
  }));
});

test('devices: a field nobody agreed on is still refused', async () => {
  const db = as(STUDENT);
  await assertFails(setDoc(doc(db, 'users', STUDENT.uid, 'devices', 'tok-extra'), {
    token: 'tok-extra',
    platform: 'android',
    model: 'SM-A125F',
    updatedAt: serverTimestamp()
  }));
});

test('users: the old version updates the profile without lastStudyChange', async () => {
  const db = as(STUDENT);
  await assertSucceeds(updateDoc(doc(db, 'users', STUDENT.uid), { name: 'طالب تاني', lastSeen: 3 }));
});

test('users: the new version sends lastStudyChange unchanged, and the write passes', async () => {
  const db = as(STUDENT);
  await assertSucceeds(updateDoc(doc(db, 'users', STUDENT.uid), {
    name: 'طالب تالت',
    lastSeen: 4,
    lastStudyChange: ''
  }));
});

test('users: a study-place change without its log line is still refused', async () => {
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid), {
    university: 'جامعة عين شمس',
    lastStudyChange: ''
  }));
});

test('settings: an old settings document and a new one both write', async () => {
  const db = as(STUDENT);
  await assertSucceeds(setDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main'), { language: 'ar' }));
  await assertSucceeds(setDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main'), {
    language: 'ar',
    theme: 'dark',
    font_step: 2,
    font_weight: 'bold',
    updatedAt: serverTimestamp()
  }));
});

test('error reports: the shape the app sends today is accepted', async () => {
  const db = as(STUDENT);
  await assertSucceeds(setDoc(doc(db, 'errorReports', 'tr-report-1'), {
    area: 'calls',
    message: 'فشل الاتصال',
    versionCode: 44,
    versionName: '1.1',
    device: 'Samsung SM-A125F',
    android: '12',
    uid: STUDENT.uid,
    createdAt: serverTimestamp()
  }));
});
