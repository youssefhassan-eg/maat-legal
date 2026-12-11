/**
 * اختبارات قواعد دليل المعلمين: المعلم بيكتب كارته بنفسه، والأدمن بيكتب أي كارته، وأي حساب مسجّل
 * بيقرا الدليل. واللي مابيتسمحش: طالب يكتب كارته، معلم يكتب كارت حد تاني، أو حد يحط بريد حد تاني على
 * كارته — التلاتة دول كانوا هيخلوا القايمة تقول حاجة مش حقيقية. والبريد نفسه اختياري: النسخ اللي في إيد
 * الناس بتكتب الكارت من غيره، والنسخ الأقدم كانت بتكتب بريد صاحبه.
 *
 * Teachers' directory rules tests: a teacher writes their own card, the admin writes any card, and any
 * signed-in account reads the directory. What is refused: a student writing a card, a teacher writing
 * somebody else's card, and a card carrying somebody else's address — each of those would make the
 * list say something untrue. The address itself is optional: the builds people run write the card
 * without one, and older builds wrote the owner's own.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, setDoc, deleteDoc, getDocs, getDoc, deleteField, collection } = require('firebase/firestore');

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

test('البريد اختياري: من غيره بيعدّي، وببريد صاحبه بيعدّي، وببريد حد تاني بيترفض', async () => {
  // النسخ اللي في إيد الناس (v39 وv40) بتكتب الكارت بالاسم والكلية بس، والنسخ الأقدم كانت بتكتب
  // بريد صاحب الكارت. القاعدة بتقبل الشكلين، وبترفض بس إن حد يحط بريد مش بتاعه.
  // The builds people are running (v39 and v40) write the card with the name and the faculty only,
  // and older builds wrote the owner's own address. The rule accepts both shapes and refuses only
  // somebody else's address.
  await assertSucceeds(setDoc(doc(as(TEACHER), 'teacher_directory', TEACHER.uid), card(TEACHER)));
  await assertSucceeds(setDoc(doc(as(TEACHER), 'teacher_directory', TEACHER.uid), {
    ...card(TEACHER),
    email: TEACHER.email
  }));
  await assertFails(setDoc(doc(as(TEACHER), 'teacher_directory', TEACHER.uid), {
    ...card(TEACHER),
    email: OTHER_TEACHER.email
  }));
  // الأدمن بيكتب كارت أي معلم ببريده هو، زي ما القاعدة المنشورة كانت بتسمح.
  // The admin writes any teacher's card with that teacher's own address, as the deployed rule allowed.
  await assertSucceeds(setDoc(doc(as(ADMIN), 'teacher_directory', OTHER_TEACHER.uid), {
    ...card(OTHER_TEACHER),
    email: OTHER_TEACHER.email
  }));
});

test('كارت قديم فيه بريد: الكتابة الجديدة بتمسحه وبتعدّي', async () => {
  // كارت من v39 كان فيه بريد، والكتابة الجديدة بتمسحه بـdeleteField مع merge: المستند بعد الكتابة
  // فيه الاسم والكلية بس، فالشرط الجديد بيعدّي من غير أي سطر زيادة في القواعد.
  // A card from v39 carried an address, and the new write deletes it with deleteField and merge: the
  // document after the write holds the name and the faculty only, so the new rule passes with no
  // extra line in the rules.
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'teacher_directory', OTHER_TEACHER.uid), {
      name: 'أ. أحمد',
      email: OTHER_TEACHER.email,
      faculty: 'حقوق'
    });
  });
  await assertSucceeds(setDoc(
    doc(as(OTHER_TEACHER), 'teacher_directory', OTHER_TEACHER.uid),
    { name: 'أ. أحمد', faculty: 'حقوق', email: deleteField() },
    { merge: true }
  ));
  const after = await getDoc(doc(as(OTHER_TEACHER), 'teacher_directory', OTHER_TEACHER.uid));
  assert.strictEqual(after.data().email, undefined);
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
