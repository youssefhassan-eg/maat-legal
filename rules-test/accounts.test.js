/**
 * اختبارات قواعد Firestore للحسابات: الأدوار، وملفات المستخدمين، والمعلمين المعتمدين، وطلبات
 * الترقية. الفكرة كلها إن الطالب ما يقدرش يبقى حد تاني ولا يرقّي نفسه، وإن الأدمن هو الوحيد اللي
 * بيوقف حساب أو يعتمد معلم.
 *
 * Firestore rules tests for accounts: roles, user documents, approved teachers, and teacher
 * requests. The point is that a student cannot become somebody else or promote themselves, and
 * only the admin suspends an account or approves a teacher.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'cd rules-test && npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, updateDoc, deleteDoc, serverTimestamp } = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const ADMIN = { uid: 'acc-admin-1', email: 'acc-admin@example.com' };
const TEACHER = { uid: 'acc-teacher-1', email: 'acc-teacher@Example.com' };
const STUDENT = { uid: 'acc-student-1', email: 'acc-student@example.com' };
const OTHER = { uid: 'acc-student-2', email: 'acc-student2@example.com' };

let env;

/** ملف مستخدم زي اللي التطبيق بيكتبه بالحرف عند أول دخول. / A user document exactly as the app writes it. */
function userDoc(uid, email, name = 'طالب') {
  return {
    uid,
    email,
    name,
    gender: 'male',
    birthdate: '',
    blind: false,
    governorate: 'القاهرة',
    university: '',
    faculty: '',
    createdAt: 1,
    lastSeen: 2
  };
}

/** طلب ترقية زي اللي الشاشة بتكتبه. / A teacher request exactly as the screen writes it. */
function requestDoc(uid, email, status = 'pending') {
  return { uid, email, name: 'طالب', status, createdAt: 3 };
}

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // الأدمن: مستند صلاحية محمي، وهو اللي admin() بتقراه. / The admin: a protected role document.
    await setDoc(doc(db, 'roles', ADMIN.uid), { admin: true });
    // معلم معتمد: معرّف المستند هو البريد بحروف صغيرة، وهو اللي isTeacher() بتقراه.
    // An approved teacher: the document id is the lower-case address, which is what isTeacher() reads.
    await setDoc(doc(db, 'teachers', TEACHER.email.toLowerCase()), { email: TEACHER.email, name: 'معلم' });
    await setDoc(doc(db, 'users', STUDENT.uid), userDoc(STUDENT.uid, STUDENT.email));
    await setDoc(doc(db, 'users', OTHER.uid), userDoc(OTHER.uid, OTHER.email, 'طالب تاني'));
  });
});

after(async () => {
  await env.cleanup();
});

const as = (user) =>
  env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();

// ---------------------------------------------------------------- roles

test('صاحب الدور بيقرا مستند صلاحيته، وحساب تاني ممنوع', async () => {
  await assertSucceeds(getDoc(doc(as(ADMIN), 'roles', ADMIN.uid)));
  await assertFails(getDoc(doc(as(STUDENT), 'roles', ADMIN.uid)));
});

test('مفيش كتابة على مستند الصلاحية من التطبيق، ولا حتى من الأدمن', async () => {
  // الدور بيتعمل مرة واحدة من لوحة Firebase، مش من التطبيق. / The role is created once in the console.
  await assertFails(setDoc(doc(as(STUDENT), 'roles', STUDENT.uid), { admin: true }));
  await assertFails(setDoc(doc(as(ADMIN), 'roles', OTHER.uid), { admin: true }));
});

// ---------------------------------------------------------------- users

test('الطالب بيقرا ملفه، وطالب تاني ممنوع', async () => {
  await assertSucceeds(getDoc(doc(as(STUDENT), 'users', STUDENT.uid)));
  await assertFails(getDoc(doc(as(OTHER), 'users', STUDENT.uid)));
});

test('المعلم والأدمن بيقروا ملف الطالب', async () => {
  await assertSucceeds(getDoc(doc(as(TEACHER), 'users', STUDENT.uid)));
  await assertSucceeds(getDoc(doc(as(ADMIN), 'users', STUDENT.uid)));
});

test('الحساب بيعمل ملفه بنفس الـuid والبريد، وممنوع يعمل ملف حد تاني', async () => {
  const fresh = { uid: 'new-1', email: 'new@example.com' };
  await assertFails(setDoc(doc(as(fresh), 'users', OTHER.uid), userDoc(OTHER.uid, fresh.email)));
  await assertSucceeds(setDoc(doc(as(fresh), 'users', fresh.uid), userDoc(fresh.uid, fresh.email)));
});

test('ملف ببريد مش بتاع الحساب ممنوع', async () => {
  const fresh = { uid: 'new-2', email: 'new2@example.com' };
  await assertFails(setDoc(doc(as(fresh), 'users', fresh.uid), userDoc(fresh.uid, OTHER.email)));
});

test('الطالب بيعدّل اسمه، وممنوع يكتب suspended على نفسه', async () => {
  await assertSucceeds(setDoc(doc(as(STUDENT), 'users', STUDENT.uid), { name: 'اسم جديد' }, { merge: true }));
  await assertFails(setDoc(doc(as(STUDENT), 'users', STUDENT.uid), { suspended: true }, { merge: true }));
});

test('الطالب ممنوع يغيّر بريده', async () => {
  await assertFails(setDoc(doc(as(STUDENT), 'users', STUDENT.uid), { email: OTHER.email }, { merge: true }));
});

test('الأدمن هو اللي بيوقف الحساب، والطالب ممنوع يمسح ملفه', async () => {
  await assertSucceeds(setDoc(doc(as(ADMIN), 'users', OTHER.uid), { suspended: true }, { merge: true }));
  await assertFails(deleteDoc(doc(as(STUDENT), 'users', STUDENT.uid)));
  // مستند بيتعمل في التست نفسه، عشان التست ما يعتمدش على اللي قبله.
  // A document created inside this test, so it does not depend on the one before it.
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'users', 'gone-1'), userDoc('gone-1', 'gone@example.com'));
  });
  await assertSucceeds(deleteDoc(doc(as(ADMIN), 'users', 'gone-1')));
});

test('الطالب بيعدّل بياناته هو، والأدمن بيعدّل بيانات أي حساب', async () => {
  // قرار ١٠ ديسمبر ٢٠٢٦: مكان الدراسة بقى ليه سجل، فتغييره من غير سطر في السجل مابيمشيش. الاختبار
  // ده بيثبّت اللي لسه مسموح لصاحب الحساب (الاسم)، واللي لسه مسموح للأدمن.
  // The 10 Dec 2026 decision: the study place now has a log, so changing it without a log line does
  // not pass. This test records what the account still may write (the name) and what the admin may.
  await assertSucceeds(setDoc(doc(as(STUDENT), 'users', STUDENT.uid), { name: 'اسم جديد' }, { merge: true }));
  await assertSucceeds(setDoc(doc(as(ADMIN), 'users', OTHER.uid), { university: 'جامعة القاهرة' }, { merge: true }));
});

test('إعدادات المستخدم لنفسه بس', async () => {
  await assertSucceeds(setDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'settings', 'app'), { theme: 'dark' }));
  await assertFails(getDoc(doc(as(OTHER), 'users', STUDENT.uid, 'settings', 'app')));
});

test('الإعدادات بتتكتب بالمفاتيح اللي التطبيق بيبعتها بالحرف، ومعاها font_scale', async () => {
  // دي نفس المفاتيح اللي SettingsStore.toAppearanceMap بيبعتها لمستند users/{uid}/settings/app،
  // ومعاها updatedAt اللي saveUserSettings بيحطه. لو القواعد نسيت مفتاح منهم، الحفظ من شاشة
  // الإعدادات بيترفض، والتست ده هو اللي بيمسكها.
  // These are the exact keys SettingsStore.toAppearanceMap sends to users/{uid}/settings/app, plus
  // updatedAt from saveUserSettings. A key missing from the rules rejects the save from the settings
  // screen, and this test is what catches it.
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'settings', 'app'), {
      language: 'ar',
      theme: 'navy',
      app_theme: 'dark',
      font_step: 2,
      font_scale: 1.2,
      font_family: 'default',
      font_weight: 'normal',
      updatedAt: serverTimestamp()
    })
  );
  // الحفظ من الشاشة بيمشي بـmerge، والقواعد بتحكم على المستند بعد الدمج.
  // The save from the screen merges, and the rules judge the document after the merge.
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'settings', 'app'), { font_scale: 1.35 }, { merge: true })
  );
});

test('مفتاح مش من مفاتيح الإعدادات بيترفض', async () => {
  // القايمة نفسها محروسة: أي مفتاح جديد من غير سطر في القواعد بيترفض، فمفيش كتابة عشوائية في
  // مستند الإعدادات.
  // The list itself is guarded: a new key with no line in the rules is refused, so nothing arbitrary
  // lands in the settings document.
  await assertFails(
    setDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'settings', 'app'), { font_scale: 1.2, surprise: 1 })
  );
});

test('توكن الجهاز بيتسجل بوقت السيرفر، وممنوع بوقت من ساعة الجهاز', async () => {
  const token = 'device-token-1';
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'devices', token), {
      token,
      platform: 'android',
      updatedAt: serverTimestamp()
    })
  );
  await assertFails(
    setDoc(doc(as(STUDENT), 'users', STUDENT.uid, 'devices', 'device-token-2'), {
      token: 'device-token-2',
      platform: 'android',
      updatedAt: 1
    })
  );
});

// ---------------------------------------------------------------- teachers

test('الأدمن بس اللي بيضيف معلم، والطالب ممنوع يرقّي نفسه', async () => {
  await assertSucceeds(setDoc(doc(as(ADMIN), 'teachers', 'other@example.com'), { email: 'other@example.com' }));
  await assertFails(setDoc(doc(as(STUDENT), 'teachers', STUDENT.email.toLowerCase()), { email: STUDENT.email }));
});

test('المعلم بيقرا مستند بريده، والطالب ممنوع يقرا مستند معلم تاني', async () => {
  await assertSucceeds(getDoc(doc(as(TEACHER), 'teachers', TEACHER.email.toLowerCase())));
  await assertFails(getDoc(doc(as(STUDENT), 'teachers', TEACHER.email.toLowerCase())));
});

// ---------------------------------------------------------------- teacherRequests

test('الطالب بيعمل طلب ترقية pending لنفسه، وممنوع بحالة approved', async () => {
  await assertFails(
    setDoc(doc(as(STUDENT), 'teacherRequests', STUDENT.uid), requestDoc(STUDENT.uid, STUDENT.email, 'approved'))
  );
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'teacherRequests', STUDENT.uid), requestDoc(STUDENT.uid, STUDENT.email))
  );
});

test('الطالب ممنوع يعمل طلب باسم حد تاني، والأدمن هو اللي بيوافق', async () => {
  await assertFails(
    setDoc(doc(as(OTHER), 'teacherRequests', STUDENT.uid), requestDoc(STUDENT.uid, STUDENT.email))
  );
  await assertSucceeds(updateDoc(doc(as(ADMIN), 'teacherRequests', STUDENT.uid), { status: 'approved' }));
});

test('الطلب المرفوض بيرجع pending من صاحبه، وطالب تاني ممنوع يقراه', async () => {
  await assertSucceeds(updateDoc(doc(as(ADMIN), 'teacherRequests', STUDENT.uid), { status: 'rejected' }));
  await assertFails(getDoc(doc(as(OTHER), 'teacherRequests', STUDENT.uid)));
  await assertSucceeds(updateDoc(doc(as(STUDENT), 'teacherRequests', STUDENT.uid), { status: 'pending' }));
});
