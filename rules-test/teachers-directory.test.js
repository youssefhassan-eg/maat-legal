/**
 * اختبارات قواعد دليل المعلمين: المعلم بيكتب كارته بنفسه، والأدمن بيكتب أي كارته، وأي حساب مسجّل
 * بيقرا الدليل. واللي مابيتسمحش: طالب يكتب كارته، معلم يكتب كارت حد تاني، أو معلم يكتب بريد حد تاني
 * على نفسه — التلاتة دول كانوا هيخلوا القايمة تقول حاجة مش حقيقية.
 *
 * Teachers' directory rules tests: a teacher writes their own card, the admin writes any card, and any
 * signed-in account reads the directory. What is refused: a student writing a card, a teacher writing
 * somebody else's card, and a teacher writing somebody else's address on their own card — each of those
 * would make the list say something untrue.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, setDoc, deleteDoc, getDocs, collection } = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const TEACHER = { uid: 'teacher-1', email: 'teacher@example.com' };
const OTHER_TEACHER = { uid: 'teacher-2', email: 'other@example.com' };
const STUDENT = { uid: 'student-1', email: 'student@example.com' };
const NEW_TEACHER = { uid: 'teacher-3', email: 'new@example.com' };
const ADMIN = { uid: 'admin-1', email: 'admin@example.com' };

let env;

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // الأدمن والصلاحية: مستند الصلاحية هو اللي بيخلي الحساب أدمن، مش البريد.
    // The admin and the role: the permission document is what makes the account an admin, not the address.
    await setDoc(doc(db, 'roles', ADMIN.uid), { admin: true });
    // المعلمين المعتمدين: مستند في teachers بمفتاح البريد بحروف صغيرة.
    // Approved teachers: a document in teachers keyed by the lower-case address.
    await setDoc(doc(db, 'teachers', TEACHER.email), { status: 'approved' });
    await setDoc(doc(db, 'teachers', OTHER_TEACHER.email), { status: 'approved' });
    await setDoc(doc(db, 'teachers', NEW_TEACHER.email), { status: 'approved' });
    // كارته اللي هيعدّلها في تست التعديل. / The card that gets updated in the update test.
    await setDoc(doc(db, 'teacher_directory', TEACHER.uid), {
      name: 'أ. أحمد',
      email: TEACHER.email,
      faculty: 'حقوق'
    });
  });
});

after(async () => {
  await env.cleanup();
});

const as = (user) =>
  env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();

/** كارت معلم زي اللي التطبيق بيكتبه بالحرف. / A teacher card exactly as the app writes it. */
const card = (user, faculty = 'حقوق') => ({
  name: 'أ. أحمد',
  email: user.email,
  faculty
});

test('المعلم بيكتب كارته بنفسه', async () => {
  await assertSucceeds(setDoc(doc(as(NEW_TEACHER), 'teacher_directory', NEW_TEACHER.uid), card(NEW_TEACHER)));
});

test('المعلم بيعدّل كارته', async () => {
  await assertSucceeds(setDoc(doc(as(TEACHER), 'teacher_directory', TEACHER.uid), card(TEACHER, 'شريعة وقانون')));
});

test('الطالب مايكتبش كارت', async () => {
  await assertFails(setDoc(doc(as(STUDENT), 'teacher_directory', STUDENT.uid), card(STUDENT)));
});

test('المعلم مايكتبش كارت معلم تاني', async () => {
  await assertFails(setDoc(doc(as(OTHER_TEACHER), 'teacher_directory', TEACHER.uid), card(OTHER_TEACHER)));
});

test('المعلم مايكتبش بريد حد تاني على كارته', async () => {
  await assertFails(setDoc(doc(as(TEACHER), 'teacher_directory', TEACHER.uid), card(OTHER_TEACHER)));
});

test('مفيش حقل زيادة على الكارت', async () => {
  await assertFails(setDoc(doc(as(TEACHER), 'teacher_directory', TEACHER.uid), {
    ...card(TEACHER),
    suspended: false
  }));
});

test('الأدمن بيكتب أي كارت', async () => {
  await assertSucceeds(setDoc(doc(as(ADMIN), 'teacher_directory', OTHER_TEACHER.uid), card(OTHER_TEACHER)));
});

test('أي حساب مسجّل بيقرا الدليل', async () => {
  await assertSucceeds(getDocs(collection(as(STUDENT), 'teacher_directory')));
  await assertSucceeds(getDocs(collection(as(TEACHER), 'teacher_directory')));
});

test('الأدمن بيشيل كارت، وصاحبه بس غير كده', async () => {
  await assertFails(deleteDoc(doc(as(OTHER_TEACHER), 'teacher_directory', TEACHER.uid)));
  await assertSucceeds(deleteDoc(doc(as(ADMIN), 'teacher_directory', TEACHER.uid)));
});

test('اللي مش مسجّل مايقراش الدليل', async () => {
  const anon = env.unauthenticatedContext().firestore();
  await assertFails(getDocs(collection(anon, 'teacher_directory')));
  assert.ok(true);
});
