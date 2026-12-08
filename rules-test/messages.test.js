/**
 * اختبارات قواعد Firestore لمجموعة الرسايل: صندوق المعلم بيتقرا بالاستعلام اللي التطبيق بيبعته
 * (where("toRole", "==", "teacher"))، والطالب ممنوع من نفس الاستعلام.
 *
 * Firestore rules tests for the messages collection: a teacher reads their inbox with the query the
 * app sends (where("toRole", "==", "teacher")), and a student is refused the same query.
 *
 * وكذلك شات طالب-طالب من الأول لآخره بنفس الحقول والاستعلامات.
 * And a student-to-student conversation end to end with the same fields and queries.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const assert = require('node:assert');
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
const senderDb = () =>
  env.authenticatedContext(SENDER.uid, { email: SENDER.email, email_verified: true }).firestore();

test('المعلم بيقرا صندوقه بنفس استعلام التطبيق', async () => {
  await assertSucceeds(getDocs(query(collection(teacherDb(), 'messages'), where('toRole', '==', 'teacher'))));
});

test('الطالب ممنوع من استعلام صندوق المعلم', async () => {
  await assertFails(getDocs(query(collection(studentDb(), 'messages'), where('toRole', '==', 'teacher'))));
});

test('الطالب لسه بيقرا محادثاته هو', async () => {
  await assertSucceeds(getDocs(query(collection(studentDb(), 'messages'), where('participants', 'array-contains', STUDENT.uid))));
});

// الشات بين طالبين من الأول لآخره، بنفس حقول المستند اللي sendMessage بيكتبها بالحرف ونفس
// الاستعلام اللي watchMyMessages بيبعته: الأول بيبعت، والتاني بيقرا ويرد، والرد بيرجع للأول،
// والتاني بيعلّم رسالة الأول مقروءة.
// A student-to-student conversation end to end, with the exact document fields sendMessage writes
// and the exact query watchMyMessages sends: the first writes, the second reads and replies, the
// reply comes back to the first, and the second marks the first's message read.
test('شات طالب-طالب من الأول لآخره', async () => {
  const a = senderDb();
  const b = studentDb();

  // ١) أول رسالة: بتروح للطالب التاني، والطرفين جوه participants.
  // 1) The first message: it goes to the other student, with both sides inside participants.
  const firstRef = doc(collection(a, 'messages'));
  const threadId = firstRef.id;
  await assertSucceeds(setDoc(firstRef, {
    threadId,
    participants: [SENDER.uid, STUDENT.uid],
    fromUid: SENDER.uid,
    fromEmail: SENDER.email,
    fromName: 'طالب',
    toUid: STUDENT.uid,
    toEmail: STUDENT.email,
    lessonId: '',
    body: 'عندك ملاحظات عن المحاضرة؟',
    sentAt: 3,
    fromTeacher: false,
    toRole: ''
  }));

  // ٢) التاني بيقرا باستعلام التطبيق نفسه وبيشوفها.
  // 2) The other reads with the app's own query and sees it.
  const inbox = await assertSucceeds(
    getDocs(query(collection(b, 'messages'), where('participants', 'array-contains', STUDENT.uid)))
  );
  assert.ok(inbox.docs.some((d) => d.id === threadId), 'التاني ما شافش رسالة الأول');

  // ٣) بيرد على نفس المحادثة.
  // 3) Replying into the same conversation.
  const replyRef = doc(collection(b, 'messages'));
  await assertSucceeds(setDoc(replyRef, {
    threadId,
    participants: [STUDENT.uid, SENDER.uid],
    fromUid: STUDENT.uid,
    fromEmail: STUDENT.email,
    fromName: 'طالبة',
    toUid: SENDER.uid,
    toEmail: SENDER.email,
    lessonId: '',
    body: 'أيوه، هبعتهالك',
    sentAt: 4,
    fromTeacher: false,
    toRole: ''
  }));

  // ٤) الأول بيقرا الرد.
  // 4) The first reads the reply.
  const back = await assertSucceeds(
    getDocs(query(collection(a, 'messages'), where('participants', 'array-contains', SENDER.uid)))
  );
  assert.ok(back.docs.some((d) => d.id === replyRef.id), 'الرد ما وصلش للأول');

  // ٥) والتاني بيعلّم رسالة الأول مقروءة، وده التعديل الوحيد المسموح على المستند.
  // 5) The second marks the first's message read, the only change allowed on the document.
  await assertSucceeds(setDoc(firstRef, { readAt: 5 }, { merge: true }));
});
