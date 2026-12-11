/**
 * اختبارات قواعد Firestore للتسليمات: الطالب بيسلّم لنفسه بس، ومابيقدرش يكتب درجته، والمعلم هو
 * الوحيد اللي بيصحح وبس في حقول التصحيح، والتسليم بتاع طالب ما بيتقراش لطالب تاني.
 *
 * Firestore rules tests for submissions: a student hands in their own work only, cannot write their
 * own grade, the teacher alone grades and only in the grading fields, and one student's submission
 * is not readable by another.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'cd rules-test && npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, updateDoc, deleteDoc } = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const ADMIN = { uid: 'sub-admin-1', email: 'sub-admin@example.com' };
const TEACHER = { uid: 'sub-teacher-1', email: 'sub-teacher@Example.com' };
const STUDENT = { uid: 'sub-student-1', email: 'sub-student@example.com' };
const OTHER = { uid: 'sub-student-2', email: 'sub-student2@example.com' };

const LESSON = 'll-01-legal-language';
const DOC = `${STUDENT.uid}_${LESSON}`;

let env;

/** تسليم اختبار زي اللي التطبيق بيكتبه بالحرف. / An exam submission exactly as the app writes it. */
function exam(userId, email, lessonId = LESSON) {
  return {
    userId,
    lessonId,
    email,
    answers: [{ questionId: 'm0', choice: 1 }]
  };
}

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'roles', ADMIN.uid), { admin: true });
    await setDoc(doc(db, 'teachers', TEACHER.email.toLowerCase()), { email: TEACHER.email, name: 'معلم' });
    await setDoc(doc(db, 'users', STUDENT.uid), { uid: STUDENT.uid, email: STUDENT.email, name: 'طالب' });
    await setDoc(doc(db, 'users', OTHER.uid), { uid: OTHER.uid, email: OTHER.email, name: 'طالب تاني' });
    // تسليم موجود من الأول، عشان القراءة والتصحيح يبقى لهم مستند.
    // A submission exists from the start, so the read and grading tests have a document.
    await setDoc(doc(db, 'submissions', DOC), exam(STUDENT.uid, STUDENT.email));
  });
});

after(async () => {
  await env.cleanup();
});

const as = (user) =>
  env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();

test('الطالب بيسلّم لنفسه', async () => {
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'submissions', `${STUDENT.uid}_ll-02`), exam(STUDENT.uid, STUDENT.email, 'll-02'))
  );
});

test('ممنوع يسلّم باسم طالب تاني', async () => {
  await assertFails(
    setDoc(doc(as(OTHER), 'submissions', `${STUDENT.uid}_ll-03`), exam(STUDENT.uid, STUDENT.email, 'll-03'))
  );
});

test('ممنوع يكتب تصحيح أو درجة في التسليم بتاعه', async () => {
  await assertFails(
    setDoc(doc(as(OTHER), 'submissions', `${OTHER.uid}_ll-04`), {
      ...exam(OTHER.uid, OTHER.email, 'll-04'),
      feedback: 'ممتاز',
      essayScore: 10
    })
  );
});

test('حساب المعلم مابيسلّمش', async () => {
  await assertFails(
    setDoc(doc(as(TEACHER), 'submissions', `${TEACHER.uid}_ll-05`), exam(TEACHER.uid, TEACHER.email, 'll-05'))
  );
});

test('الطالب ممنوع يعدّل درجته بعد التسليم', async () => {
  await assertFails(
    updateDoc(doc(as(STUDENT), 'submissions', DOC), { essayScore: 10, feedback: 'أنا أستحق' })
  );
});

test('المعلم بيصحح في حقول التصحيح بس', async () => {
  await assertSucceeds(
    updateDoc(doc(as(TEACHER), 'submissions', DOC), {
      feedback: 'إجابة منظمة',
      essayScore: 8,
      gradedAt: 7,
      gradedBy: TEACHER.email
    })
  );
  // وأي حقل تاني من حقول الطالب ممنوع على المعلم. / Any other field is refused to the teacher.
  await assertFails(updateDoc(doc(as(TEACHER), 'submissions', DOC), { essay: 'نص مختلف' }));
});

test('الطالب ممنوع يكتب على محاولة المعلم صححها', async () => {
  const lesson = 'll-graded-1';
  const id = `${STUDENT.uid}_${lesson}`;
  await assertSucceeds(setDoc(doc(as(STUDENT), 'submissions', id), exam(STUDENT.uid, STUDENT.email, lesson)));
  await assertSucceeds(
    updateDoc(doc(as(TEACHER), 'submissions', id), {
      feedback: 'جيد', essayScore: 7, gradedAt: 5, gradedBy: TEACHER.email
    })
  );
  // المحاولة اللي اتصححت مقفولة: النص اللي المعلم قرأه مابيتكتبش فوقه.
  // The graded attempt is closed: the text the teacher read cannot be written over.
  await assertFails(
    updateDoc(doc(as(STUDENT), 'submissions', id), {
      ...exam(STUDENT.uid, STUDENT.email, lesson), essay: 'نص جديد'
    })
  );
});

test('الطالب بيسلّم محاولة جديدة بعد التصحيح', async () => {
  const lesson = 'll-graded-2';
  const first = `${STUDENT.uid}_${lesson}`;
  await assertSucceeds(setDoc(doc(as(STUDENT), 'submissions', first), exam(STUDENT.uid, STUDENT.email, lesson)));
  await assertSucceeds(
    updateDoc(doc(as(TEACHER), 'submissions', first), {
      feedback: 'راجع', essayScore: 6, gradedAt: 6, gradedBy: TEACHER.email
    })
  );
  // التسليم بعد التصحيح بيروح محاولة جديدة، والمستند المتصحح بيفضل زي ما هو.
  // A submission after grading goes to a new attempt, and the graded document stays as it is.
  const second = `${STUDENT.uid}_${lesson}_a2`;
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'submissions', second), {
      ...exam(STUDENT.uid, STUDENT.email, lesson), essay: 'نص المحاولة التانية'
    })
  );
});

test('المعلم بيصحح المحاولة الجديدة', async () => {
  const lesson = 'll-graded-3';
  const first = `${STUDENT.uid}_${lesson}`;
  await assertSucceeds(setDoc(doc(as(STUDENT), 'submissions', first), exam(STUDENT.uid, STUDENT.email, lesson)));
  await assertSucceeds(
    updateDoc(doc(as(TEACHER), 'submissions', first), {
      feedback: 'راجع', essayScore: 6, gradedAt: 6, gradedBy: TEACHER.email
    })
  );
  const second = `${STUDENT.uid}_${lesson}_a2`;
  await assertSucceeds(
    setDoc(doc(as(STUDENT), 'submissions', second), {
      ...exam(STUDENT.uid, STUDENT.email, lesson), essay: 'نص المحاولة التانية'
    })
  );
  await assertSucceeds(
    updateDoc(doc(as(TEACHER), 'submissions', second), {
      feedback: 'أحسن', essayScore: 9, gradedAt: 8, gradedBy: TEACHER.email
    })
  );
});

test('التسليم بيتقرا لصاحبه وللمعلم بس', async () => {
  await assertSucceeds(getDoc(doc(as(STUDENT), 'submissions', DOC)));
  await assertSucceeds(getDoc(doc(as(TEACHER), 'submissions', DOC)));
  await assertSucceeds(getDoc(doc(as(ADMIN), 'submissions', DOC)));
  await assertFails(getDoc(doc(as(OTHER), 'submissions', DOC)));
});

test('المحظور ممنوع يسلّم', async () => {
  await assertSucceeds(
    setDoc(doc(as(ADMIN), 'users', OTHER.uid), { suspended: true }, { merge: true })
  );
  await assertFails(
    setDoc(doc(as(OTHER), 'submissions', `${OTHER.uid}_ll-06`), exam(OTHER.uid, OTHER.email, 'll-06'))
  );
});

test('الأدمن بس اللي بيمسح تسليم', async () => {
  await assertFails(deleteDoc(doc(as(STUDENT), 'submissions', DOC)));
  await assertSucceeds(deleteDoc(doc(as(ADMIN), 'submissions', DOC)));
});
