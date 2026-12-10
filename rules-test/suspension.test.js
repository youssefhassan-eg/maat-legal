/**
 * اختبارات قواعد Firestore للحساب الموقوف: القراءة مسموحة، وأي كتابة ممنوعة في أي مجموعة، والأدمن
 * هو اللي بيرجّع الحساب. القرار (١٠ ديسمبر ٢٠٢٦): «الإيقاف بيمنع أي كتابة، مش التسليم بس».
 *
 * Firestore rules tests for a suspended account: reads stay open, every write is refused in every
 * collection, and the admin is the one who brings the account back. The decision (10 Dec 2026):
 * "suspension blocks every write, not submissions alone".
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'cd rules-test && npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const {
  doc, getDoc, setDoc, updateDoc, deleteDoc, collection, addDoc, serverTimestamp
} = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const ADMIN = { uid: 'sus-admin-1', email: 'sus-admin@example.com' };
const TEACHER = { uid: 'sus-teacher-1', email: 'sus-teacher@example.com' };
const STUDENT = { uid: 'sus-student-1', email: 'sus-student@example.com' };
const OTHER = { uid: 'sus-student-2', email: 'sus-student2@example.com' };

let env;

function as(user) {
  return env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();
}

function userDoc(uid, email, suspended = false) {
  return {
    uid,
    email,
    name: 'طالب',
    gender: 'male',
    birthdate: '',
    blind: false,
    governorate: 'القاهرة',
    university: 'جامعة القاهرة',
    faculty: 'ثابت',
    createdAt: 1,
    lastSeen: 2,
    suspended
  };
}

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'roles', ADMIN.uid), { admin: true });
    await setDoc(doc(db, 'teachers', TEACHER.email.toLowerCase()), { email: TEACHER.email, name: 'معلم' });
    await setDoc(doc(db, 'users', STUDENT.uid), userDoc(STUDENT.uid, STUDENT.email, true));
    await setDoc(doc(db, 'users', OTHER.uid), userDoc(OTHER.uid, OTHER.email, false));
    await setDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main'), { language: 'ar' });
  });
});

after(async () => {
  await env.cleanup();
});

// ---------------------------------------------------------------- القراءة مسموحة / reads stay open

test('الحساب الموقوف بيقرا ملفه وإعداداته عادي', async () => {
  const db = as(STUDENT);
  await assertSucceeds(getDoc(doc(db, 'users', STUDENT.uid)));
  await assertSucceeds(getDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main')));
});

test('الحساب الموقوف بيقرا دروسه وتسليماته زي أي حساب', async () => {
  const db = as(STUDENT);
  await assertSucceeds(getDoc(doc(db, 'submissions', `${STUDENT.uid}_lesson-1`)));
});

// ---------------------------------------------------------------- أي كتابة ممنوعة / every write refused

test('الموقوف ممنوع يعدّل ملفه هو، حتى اسمه', async () => {
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid), { name: 'اسم تاني' }));
});

test('الموقوف ممنوع يكتب إعداداته أو جهازه أو عدّاد المساعد', async () => {
  const db = as(STUDENT);
  await assertFails(setDoc(doc(db, 'users', STUDENT.uid, 'settings', 'main'), { language: 'en' }, { merge: true }));
  await assertFails(setDoc(doc(db, 'users', STUDENT.uid, 'devices', 'tok-1'), { token: 'tok-1', platform: 'android', updatedAt: serverTimestamp() }));
  await assertFails(setDoc(doc(db, 'users', STUDENT.uid, 'aiUsage', '2026-12-10'), { count: 1 }));
});

test('الموقوف ممنوع يسلّم درس أو يعلّم مهمة كمتعملة', async () => {
  const db = as(STUDENT);
  await assertFails(setDoc(doc(db, 'submissions', `${STUDENT.uid}_lesson-1`), {
    userId: STUDENT.uid, lessonId: 'lesson-1', email: STUDENT.email, answers: '{}'
  }));
  await assertFails(setDoc(doc(db, 'assignmentDone', `a1_${STUDENT.uid}`), {
    assignmentId: 'a1', uid: STUDENT.uid, email: STUDENT.email, doneAt: serverTimestamp()
  }));
});

test('الموقوف ممنوع يبعت رسالة أو يطلب صداقة أو يتابع حد', async () => {
  const db = as(STUDENT);
  await assertFails(addDoc(collection(db, 'messages'), {
    threadId: 't1', participants: [STUDENT.uid, OTHER.uid], fromUid: STUDENT.uid,
    fromEmail: STUDENT.email, fromName: 'طالب', toUid: OTHER.uid, toEmail: OTHER.email,
    body: 'أهلا', sentAt: serverTimestamp(), fromTeacher: false, toRole: 'student'
  }));
  await assertFails(setDoc(doc(db, 'connections', `c_${STUDENT.uid}_${OTHER.uid}`), {
    a: STUDENT.uid, b: OTHER.uid, status: 'pending', requestedBy: STUDENT.uid, createdAt: serverTimestamp()
  }));
  await assertFails(addDoc(collection(db, 'follows'), {
    follower: STUDENT.uid, followee: OTHER.uid, createdAt: serverTimestamp()
  }));
});

test('الموقوف ممنوع يكتب في دليل الطلبة أو يطلب ترقية أو يحجز كود', async () => {
  const db = as(STUDENT);
  await assertFails(setDoc(doc(db, 'directory', STUDENT.uid), {
    uid: STUDENT.uid, name: 'طالب', faculty: 'ثابت', university: 'جامعة القاهرة'
  }));
  await assertFails(setDoc(doc(db, 'teacherRequests', STUDENT.uid), {
    uid: STUDENT.uid, email: STUDENT.email, name: 'طالب', status: 'pending', createdAt: serverTimestamp()
  }));
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'codes', 'sus-code-1'), { status: 'unused', type: 'student' });
  });
  await assertFails(updateDoc(doc(db, 'codes', 'sus-code-1'), {
    status: 'used', usedBy: STUDENT.uid, usedAt: serverTimestamp()
  }));
});

test('الموقوف ممنوع يغيّر مكان دراسته أو يكتب سطر في سجله', async () => {
  const db = as(STUDENT);
  await assertFails(updateDoc(doc(db, 'users', STUDENT.uid), {
    governorate: 'الجيزة', university: 'جامعة الجيزة'
  }));
  await assertFails(setDoc(doc(db, 'users', STUDENT.uid, 'studyLog', 'sus-entry-1'), {
    uid: STUDENT.uid,
    governorateFrom: 'القاهرة', governorateTo: 'الجيزة',
    universityFrom: 'جامعة القاهرة', universityTo: 'جامعة الجيزة',
    facultyFrom: 'ثابت', facultyTo: 'ثابت',
    at: serverTimestamp()
  }));
});

test('الموقوف ممنوع يبعت تقرير خطأ', async () => {
  const db = as(STUDENT);
  await assertFails(addDoc(collection(db, 'errorReports'), {
    area: 'test', message: 'خطأ', versionCode: 38, versionName: '1.0',
    device: 'x', android: '14', uid: STUDENT.uid, createdAt: serverTimestamp()
  }));
});

// ---------------------------------------------------------------- المرجع: الحساب الشغال / the control

test('نفس الكتابات بتنجح لحساب مش موقوف، فالمنع من الإيقاف مش من شكل الكتابة', async () => {
  const db = as(OTHER);
  await assertSucceeds(updateDoc(doc(db, 'users', OTHER.uid), { name: 'اسم جديد' }));
  await assertSucceeds(setDoc(doc(db, 'users', OTHER.uid, 'settings', 'main'), { language: 'en' }, { merge: true }));
  await assertSucceeds(setDoc(doc(db, 'users', OTHER.uid, 'aiUsage', '2026-12-10'), { count: 1 }));
  await assertSucceeds(addDoc(collection(db, 'follows'), {
    follower: OTHER.uid, followee: STUDENT.uid, createdAt: serverTimestamp()
  }));
});

// ---------------------------------------------------------------- الأدمن بيرجّع الحساب / the admin restores it

test('الأدمن بيفك الإيقاف، والحساب بيرجع يكتب بعدها', async () => {
  const adminDb = as(ADMIN);
  await assertSucceeds(updateDoc(doc(adminDb, 'users', STUDENT.uid), { suspended: false }));
  const db = as(STUDENT);
  await assertSucceeds(updateDoc(doc(db, 'users', STUDENT.uid), { name: 'رجع يكتب' }));
  // وبنرجّعه موقوف تاني عشان التست اللي بعده مايتأثرش بترتيب التشغيل.
  // Suspended again so the next test does not depend on the order tests run in.
  await assertSucceeds(updateDoc(doc(adminDb, 'users', STUDENT.uid), { suspended: true }));
});

test('الأدمن نفسه مش متأثر بالإيقاف: بيوقف ويفك ويحذف', async () => {
  const adminDb = as(ADMIN);
  await assertSucceeds(updateDoc(doc(adminDb, 'users', OTHER.uid), { suspended: true }));
  await assertSucceeds(updateDoc(doc(adminDb, 'users', OTHER.uid), { suspended: false }));
  await assertSucceeds(deleteDoc(doc(adminDb, 'users', OTHER.uid, 'aiUsage', '2026-12-10')));
});
