/**
 * اختبارات قواعد Firestore لمكان الدراسة: الطالب بيعدّل جامعته ومحافظته بنفسه، والقواعد بترفض
 * التغيير من غير سطر في سجل users/{uid}/studyLog، وبترفض السطر اللي مش مطابق للكتابة اللي حصلت.
 * القرار (١٠ ديسمبر ٢٠٢٦): «الطالب يعدّل جامعته وكلّيته بنفسه، مع تسجيل التغيير».
 *
 * Firestore rules tests for the study place: a student edits their own university and governorate,
 * and the rules refuse the change without a line in users/{uid}/studyLog, and refuse a line that does
 * not match the write that happened. The decision (10 Dec 2026): "the student edits their university
 * and faculty themselves, with the change recorded".
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'cd rules-test && npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const {
  doc, getDoc, setDoc, updateDoc, deleteDoc, writeBatch, collection, serverTimestamp
} = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const ADMIN = { uid: 'sp-admin-1', email: 'sp-admin@example.com' };
const STUDENT = { uid: 'sp-student-1', email: 'sp-student@example.com' };
const OTHER = { uid: 'sp-student-2', email: 'sp-student2@example.com' };

const PLACE = { governorate: 'القاهرة', university: 'جامعة القاهرة', faculty: 'ثابت' };
const NEW_PLACE = { governorate: 'الجيزة', university: 'جامعة الجيزة', faculty: 'ثابت' };

let env;

function as(user) {
  return env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();
}

/** سطر سجل مطابق للتغيير من PLACE لـNEW_PLACE. / A log line matching the change from PLACE to NEW_PLACE. */
function logLine(uid, over = {}) {
  return Object.assign({
    uid,
    governorateFrom: PLACE.governorate,
    governorateTo: NEW_PLACE.governorate,
    universityFrom: PLACE.university,
    universityTo: NEW_PLACE.university,
    facultyFrom: PLACE.faculty,
    facultyTo: NEW_PLACE.faculty,
    at: serverTimestamp()
  }, over);
}

/** المستند بيتعاد لأصله قبل كل تست، فالتستات مابتتأثرش ببعضها.
 *  The document is reset before every test, so no test depends on another. */
async function resetPlace() {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'users', STUDENT.uid), {
      uid: STUDENT.uid,
      email: STUDENT.email,
      name: 'طالب',
      gender: 'male',
      birthdate: '',
      blind: false,
      governorate: PLACE.governorate,
      university: PLACE.university,
      faculty: PLACE.faculty,
      createdAt: 1,
      lastSeen: 2
    });
  });
}

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'roles', ADMIN.uid), { admin: true });
    await setDoc(doc(db, 'users', OTHER.uid), {
      uid: OTHER.uid, email: OTHER.email, name: 'زميل', governorate: PLACE.governorate,
      university: PLACE.university, faculty: PLACE.faculty, createdAt: 1, lastSeen: 2
    });
  });
  await resetPlace();
});

after(async () => {
  await env.cleanup();
});

// ---------------------------------------------------------------- المسار المسموح / the allowed path

test('الطالب بيغيّر جامعته ومعاه سطر في السجل في نفس الدفعة', async () => {
  await resetPlace();
  const db = as(STUDENT);
  const ref = doc(db, 'users', STUDENT.uid);
  const log = doc(collection(db, 'users', STUDENT.uid, 'studyLog'), 'sp-entry-ok');
  const batch = writeBatch(db);
  batch.set(ref, Object.assign({}, NEW_PLACE, { lastStudyChange: 'sp-entry-ok' }), { merge: true });
  batch.set(log, logLine(STUDENT.uid));
  await assertSucceeds(batch.commit());
  const after = await getDoc(doc(db, 'users', STUDENT.uid));
  if (after.data().university !== NEW_PLACE.university) {
    throw new Error('المستند ماتغيّرش / the document did not change');
  }
});

test('تغيير الاسم لوحده مش محتاج سطر سجل', async () => {
  await resetPlace();
  const db = as(STUDENT);
  await assertSucceeds(updateDoc(doc(db, 'users', STUDENT.uid), { name: 'اسم جديد' }));
});

// ---------------------------------------------------------------- الرفض / what is refused

test('تغيير الجامعة من غير سطر سجل بيترفض', async () => {
  await resetPlace();
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid), { university: NEW_PLACE.university }));
});

test('تغيير المحافظة من غير سطر سجل بيترفض', async () => {
  await resetPlace();
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid), { governorate: NEW_PLACE.governorate }));
});

test('سطر سجل فيه "كان" غلط بيترفض', async () => {
  await resetPlace();
  const db = as(STUDENT);
  const ref = doc(db, 'users', STUDENT.uid);
  const log = doc(collection(db, 'users', STUDENT.uid, 'studyLog'), 'sp-entry-bad-from');
  const batch = writeBatch(db);
  batch.set(ref, Object.assign({}, NEW_PLACE, { lastStudyChange: 'sp-entry-bad-from' }), { merge: true });
  batch.set(log, logLine(STUDENT.uid, { universityFrom: 'جامعة مش موجودة' }));
  await assertFails(batch.commit());
});

test('سطر سجل بيقول إن المكان اتغيّر والمستند ماتغيّرش بيترفض', async () => {
  await resetPlace();
  const db = as(STUDENT);
  const log = doc(collection(db, 'users', STUDENT.uid, 'studyLog'), 'sp-entry-alone');
  await assertFails(setDoc(log, logLine(STUDENT.uid)));
});

test('سطر سجل من غير مؤشر عليه في المستند بيترفض', async () => {
  await resetPlace();
  const db = as(STUDENT);
  const ref = doc(db, 'users', STUDENT.uid);
  const log = doc(collection(db, 'users', STUDENT.uid, 'studyLog'), 'sp-entry-orphan');
  const batch = writeBatch(db);
  // المؤشر بيشاور على سطر تاني مش موجود. / The pointer names another line that does not exist.
  batch.set(ref, Object.assign({}, NEW_PLACE, { lastStudyChange: 'sp-entry-something-else' }), { merge: true });
  batch.set(log, logLine(STUDENT.uid));
  await assertFails(batch.commit());
});

test('المؤشر لوحده من غير سطر جديد بيترفض', async () => {
  await resetPlace();
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid), { lastStudyChange: 'sp-entry-nowhere' }));
});

test('سطر السجل مابيتعدّلش ومابيتشالش', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'users', STUDENT.uid, 'studyLog', 'sp-entry-fixed'), {
      uid: STUDENT.uid, governorateFrom: PLACE.governorate, governorateTo: NEW_PLACE.governorate,
      universityFrom: PLACE.university, universityTo: NEW_PLACE.university,
      facultyFrom: PLACE.faculty, facultyTo: PLACE.faculty, at: new Date()
    });
  });
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid, 'studyLog', 'sp-entry-fixed'), { universityTo: 'حاجة تانية' }));
  await assertFails(deleteDoc(doc(db, 'users', STUDENT.uid, 'studyLog', 'sp-entry-fixed')));
});

test('حد تاني مايقراش سجل مكان الدراسة، وصاحبه والأدمن بيقروه', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'users', STUDENT.uid, 'studyLog', 'sp-entry-read'), {
      uid: STUDENT.uid, governorateFrom: PLACE.governorate, governorateTo: NEW_PLACE.governorate,
      universityFrom: PLACE.university, universityTo: NEW_PLACE.university,
      facultyFrom: PLACE.faculty, facultyTo: PLACE.faculty, at: new Date()
    });
  });
  await assertSucceeds(getDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'studyLog', 'sp-entry-read')));
  await assertSucceeds(getDoc(doc(as(ADMIN), 'users', STUDENT.uid, 'studyLog', 'sp-entry-read')));
  await assertFails(getDoc(doc(as(OTHER), 'users', STUDENT.uid, 'studyLog', 'sp-entry-read')));
});

// ---------------------------------------------------------------- الطريق التاني اتقفل / the second route is closed

test('مكان الدراسة مايتكتبش في مستند الإعدادات', async () => {
  const db = as(STUDENT);
  await assertFails(setDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main'), { university: NEW_PLACE.university }, { merge: true }));
});

test('الإعدادات العادية لسه بتتكتب', async () => {
  const db = as(STUDENT);
  await assertSucceeds(setDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main'), { language: 'en', font_step: 2 }, { merge: true }));
});

// ---------------------------------------------------------------- الأدمن / the admin

test('الأدمن بيغيّر مكان الدراسة من غير سطر سجل (سلوك زي ما هو)', async () => {
  await resetPlace();
  const db = as(ADMIN);
  await assertSucceeds(updateDoc(doc(db, 'users', STUDENT.uid), { university: NEW_PLACE.university }));
});
