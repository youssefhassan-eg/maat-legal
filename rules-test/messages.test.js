/**
 * اختبارات قواعد Firestore لمجموعة الرسايل: صندوق المعلم بيتقرا بالاستعلام اللي التطبيق بيبعته
 * (where("toRole", "==", "teacher"))، والطالب ممنوع من نفس الاستعلام.
 *
 * Firestore rules tests for the messages collection: a teacher reads their inbox with the query the
 * app sends (where("toRole", "==", "teacher")), and a student is refused the same query.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { collection, doc, getDocs, query, setDoc, where } = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const TEACHER = { uid: 'teacher-1', email: 'teacher@example.com' };
const STUDENT = { uid: 'student-1', email: 'student@example.com' };
const SENDER = { uid: 'student-2', email: 'student2@example.com' };

let env;

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // المعلم المعتمد: مستند في teachers بمعرّف بريده، وهي اللي isTeacher() بتقراه.
    // The approved teacher: a teachers document keyed by the address, which is what isTeacher() reads.
    await setDoc(doc(db, 'teachers', TEACHER.email), { email: TEACHER.email, name: 'معلم' });
    // رسالة لصندوق المعلمين: toRole = teacher، والمستخدم اللي هيحاول يقرا مش طرف فيها.
    // A message for the teachers' inbox: toRole = teacher, and the reader below is not a party to it.
    await setDoc(doc(db, 'messages', 'inbox-1'), {
      threadId: 'inbox-1',
      participants: [SENDER.uid, 'student-3'],
      fromUid: SENDER.uid,
      fromEmail: SENDER.email,
      fromName: 'طالب',
      toUid: '',
      toEmail: '',
      lessonId: '',
      body: 'سؤال للمعلم',
      sentAt: 1,
      fromTeacher: false,
      toRole: 'teacher'
    });
    // ومحادثة عادية طالب-طالب، عشان نتأكد إن القيد التاني (participants) لسه شغال.
    // And an ordinary student-to-student conversation, to check the other branch (participants) still works.
    await setDoc(doc(db, 'messages', 'thread-1'), {
      threadId: 'thread-1',
      participants: [STUDENT.uid, SENDER.uid],
      fromUid: SENDER.uid,
      fromEmail: SENDER.email,
      fromName: 'طالب',
      toUid: STUDENT.uid,
      toEmail: STUDENT.email,
      lessonId: '',
      body: 'إزيك',
      sentAt: 2,
      fromTeacher: false,
      toRole: ''
    });
  });
});

after(async () => {
  await env.cleanup();
});

const teacherDb = () =>
  env.authenticatedContext(TEACHER.uid, { email: TEACHER.email, email_verified: true }).firestore();
const studentDb = () =>
  env.authenticatedContext(STUDENT.uid, { email: STUDENT.email, email_verified: true }).firestore();

test('المعلم بيقرا صندوقه بنفس استعلام التطبيق', async () => {
  await assertSucceeds(getDocs(query(collection(teacherDb(), 'messages'), where('toRole', '==', 'teacher'))));
});

test('الطالب ممنوع من استعلام صندوق المعلم', async () => {
  await assertFails(getDocs(query(collection(studentDb(), 'messages'), where('toRole', '==', 'teacher'))));
});

test('الطالب لسه بيقرا محادثاته هو', async () => {
  await assertSucceeds(getDocs(query(collection(studentDb(), 'messages'), where('participants', 'array-contains', STUDENT.uid))));
});
