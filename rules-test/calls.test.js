/**
 * اختبارات قواعد Firestore للمكالمات وأجهزتها: الطرفين بيقروا المكالمة ويبادلوا إشارات الاتصال
 * ويقفلوا، والغريب ممنوع من كل ده، والتطبيق مايعملش مكالمة ولا يغيّر حالتها لقبول. وتوكن الجهاز
 * صاحبه بس بيقراه ويكتبه ويمسحه.
 *
 * Firestore rules tests for calls and their devices: the two parties read the call, exchange the
 * connection signals and end it, a stranger is refused all of that, and the app neither creates a
 * call nor sets it to accepted. A device token is read, written and deleted by its owner alone.
 *
 * التشغيل: firebase emulators:exec --only firestore --project demo-maat 'npm test'
 */
const fs = require('fs');
const path = require('path');
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const { assertFails, assertSucceeds, initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const {
  arrayUnion, deleteDoc, doc, getDoc, getDocs, query, serverTimestamp, setDoc, updateDoc, where, collection
} = require('firebase/firestore');

const RULES = fs.readFileSync(
  process.env.MAAT_RULES || path.join(__dirname, '..', 'docs', 'firestore.rules'),
  'utf8'
);

const CALLER = { uid: 'caller-1', email: 'caller@example.com' };
const CALLEE = { uid: 'callee-1', email: 'callee@example.com' };
const STRANGER = { uid: 'stranger-1', email: 'stranger@example.com' };
const THIRD = { uid: 'third-1', email: 'third@example.com' };
/** معرّف الleg: المعرّفين مرتبين زي ما التطبيق بيعمل. / The leg's id: the two ids sorted, as the app does. */
const legId = (a, b) => [a, b].sort().join('_');

/** مستند مكالمة زي اللي الـWorker بيكتبه بالحرف. / A call document exactly as the Worker writes it. */
function callDoc(id, status, extra = {}) {
  return {
    callId: id,
    callerUid: CALLER.uid,
    calleeUid: CALLEE.uid,
    participants: [CALLER.uid, CALLEE.uid],
    status,
    callerName: 'أ. أحمد',
    calleeName: 'يوسف',
    callerRole: 'teacher',
    calleeRole: 'student',
    createdAt: 1,
    expiresAt: 2,
    ...extra
  };
}

let env;

before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-maat', firestore: { rules: RULES } });
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // مكالمة بترن، ومكالمة بدأت، ومكالمة فيها مرشحين، وواحدة بتقفل، وواحدة بطرف متغيّر.
    // A ringing call, a started one, one carrying candidates, one being ended, and one whose party
    // someone tries to change.
    await setDoc(doc(db, 'calls', 'ringing-1'), callDoc('ringing-1', 'ringing'));
    await setDoc(doc(db, 'calls', 'ringing-3'), callDoc('ringing-3', 'ringing'));
    await setDoc(doc(db, 'calls', 'ringing-4'), callDoc('ringing-4', 'ringing'));
    await setDoc(doc(db, 'calls', 'ringing-6'), callDoc('ringing-6', 'ringing'));
    await setDoc(doc(db, 'calls', 'accepted-1'), callDoc('accepted-1', 'accepted'));
    await setDoc(doc(db, 'calls', 'accepted-2'), callDoc('accepted-2', 'accepted'));
    await setDoc(doc(db, 'calls', 'accepted-3'), callDoc('accepted-3', 'accepted'));
    await setDoc(doc(db, 'calls', 'candidates-1'), callDoc('candidates-1', 'ringing', {
      callerCandidates: [{ candidate: 'a' }, { candidate: 'b' }],
      calleeCandidates: []
    }));
    // مكالمة تلاتة، ومكالمة فيها حقل عضو باسم ودور، ومكالمة لسه اتنين عشان اللي فاضل لوحده.
    // A call of three, one whose member field carries a name and a role, and one still at two for
    // whoever is left alone.
    await setDoc(doc(db, 'calls', 'group-1'), callDoc('group-1', 'accepted', {
      participants: [CALLER.uid, CALLEE.uid, THIRD.uid]
    }));
    await setDoc(doc(db, 'calls', 'named-1'), callDoc('named-1', 'accepted', {
      ['m_' + CALLEE.uid]: { state: 'joined', lastSeen: 1, name: 'يوسف', role: 'student' }
    }));
    await setDoc(doc(db, 'calls', 'alone-1'), callDoc('alone-1', 'accepted'));
  });
});

after(async () => {
  await env.cleanup();
});

const as = (user) =>
  env.authenticatedContext(user.uid, { email: user.email, email_verified: true }).firestore();

const callerDb = () => as(CALLER);
const calleeDb = () => as(CALLEE);
const strangerDb = () => as(STRANGER);
const thirdDb = () => as(THIRD);

// ------------------------------------------------------------------ القراءة

test('الطرفين بيقروا المكالمة', async () => {
  await assertSucceeds(getDoc(doc(callerDb(), 'calls', 'ringing-1')));
  await assertSucceeds(getDoc(doc(calleeDb(), 'calls', 'ringing-1')));
});

test('الغريب ممنوع من قراءة مكالمة مش من طرفها', async () => {
  await assertFails(getDoc(doc(strangerDb(), 'calls', 'ringing-1')));
});

test('مفيش سرد للمكالمات: استعلام بكل مكالمات المستخدم بيترفض', async () => {
  await assertFails(
    getDocs(query(collection(callerDb(), 'calls'), where('participants', 'array-contains', CALLER.uid)))
  );
});

// ------------------------------------------------------------------ الإشارات

test('المتصل بيحط عرضه ومرشحيه وهو بترن', async () => {
  await assertSucceeds(updateDoc(doc(callerDb(), 'calls', 'ringing-1'), {
    offer: 'v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\n',
    callerCandidates: arrayUnion({ candidate: 'c1' })
  }));
});

test('المستقبل مايلمسش مرشحين المتصل', async () => {
  await assertFails(updateDoc(doc(calleeDb(), 'calls', 'ringing-1'), {
    callerCandidates: arrayUnion({ candidate: 'injected' })
  }));
});

test('الغريب مايكتبش إشارة ولا مرشح', async () => {
  await assertFails(updateDoc(doc(strangerDb(), 'calls', 'ringing-1'), {
    calleeCandidates: arrayUnion({ candidate: 'x' })
  }));
  await assertFails(updateDoc(doc(strangerDb(), 'calls', 'ringing-1'), { offer: 'v=0' }));
});

test('الرد بعد القبول بس', async () => {
  await assertFails(updateDoc(doc(calleeDb(), 'calls', 'ringing-3'), { answer: 'v=0\r\n' }));
  await assertSucceeds(updateDoc(doc(calleeDb(), 'calls', 'accepted-1'), { answer: 'v=0\r\n' }));
});

test('المرشحين بيزيدوا ومابيتشالش', async () => {
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'candidates-1'), {
    callerCandidates: [{ candidate: 'a' }]
  }));
  await assertSucceeds(updateDoc(doc(callerDb(), 'calls', 'candidates-1'), {
    callerCandidates: arrayUnion({ candidate: 'c' })
  }));
});

// ------------------------------------------------------------------ الحالة

test('التطبيق مايعملش مكالمة ولا يمسحها', async () => {
  await assertFails(setDoc(doc(callerDb(), 'calls', 'made-by-app'), callDoc('made-by-app', 'ringing')));
  await assertFails(deleteDoc(doc(callerDb(), 'calls', 'ringing-1')));
});

test('التطبيق مايكتبش قبول ولا رن ولا فشل', async () => {
  // قبول: الـWorker بس. ورن: الحالة اللي الـWorker بيبدأ بيها. وفشل: الـWorker لما الإرسال يقع.
  // accepted is the Worker's alone, ringing is the status it starts with, and failed is what it
  // writes when the send itself fails.
  await assertFails(updateDoc(doc(calleeDb(), 'calls', 'ringing-4'), { status: 'accepted' }));
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'accepted-3'), { status: 'ringing' }));
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'ringing-4'), { status: 'failed' }));
});

test('المستقبل بيرفض وهو بترن', async () => {
  await assertSucceeds(updateDoc(doc(calleeDb(), 'calls', 'ringing-4'), {
    status: 'declined', endedBy: CALLEE.uid, endedAt: serverTimestamp()
  }));
});

test('المتصل مايرفضش، اللي يقدر عليه يقفل', async () => {
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'ringing-6'), {
    status: 'declined', endedBy: CALLER.uid, endedAt: serverTimestamp()
  }));
  await assertSucceeds(updateDoc(doc(callerDb(), 'calls', 'ringing-6'), {
    status: 'ended', endedBy: CALLER.uid, endedAt: serverTimestamp()
  }));
});

test('أي طرف بيقفل مكالمة بدأت', async () => {
  await assertSucceeds(updateDoc(doc(calleeDb(), 'calls', 'accepted-2'), {
    status: 'ended', endedBy: CALLEE.uid, endedAt: serverTimestamp()
  }));
});

test('مفيش تغيير في طرفي المكالمة ولا في وقت انتهائها', async () => {
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'ringing-1'), { callerUid: STRANGER.uid }));
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'ringing-1'), { participants: [CALLER.uid, STRANGER.uid] }));
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'ringing-1'), { expiresAt: 999999999 }));
});

// ------------------------------------------------------------------ الأجهزة

test('صاحب الحساب بيسجّل توكن جهازه زي ما التطبيق بيكتبه بالحرف', async () => {
  const db = callerDb();
  await assertSucceeds(setDoc(doc(db, 'users', CALLER.uid, 'devices', 'tok-1'), {
    token: 'tok-1',
    platform: 'android',
    updatedAt: serverTimestamp()
  }));
});

test('صاحب الحساب بيقرا توكنه ويمسحه', async () => {
  const db = callerDb();
  await assertSucceeds(getDoc(doc(db, 'users', CALLER.uid, 'devices', 'tok-1')));
  await assertSucceeds(deleteDoc(doc(db, 'users', CALLER.uid, 'devices', 'tok-1')));
});

test('مستخدم تاني مايقراش توكن حد ولا يكتبه ولا يمسحه', async () => {
  const db = callerDb();
  await assertSucceeds(setDoc(doc(db, 'users', CALLER.uid, 'devices', 'tok-2'), {
    token: 'tok-2',
    platform: 'android',
    updatedAt: serverTimestamp()
  }));
  const other = strangerDb();
  await assertFails(getDoc(doc(other, 'users', CALLER.uid, 'devices', 'tok-2')));
  await assertFails(setDoc(doc(other, 'users', CALLER.uid, 'devices', 'tok-3'), {
    token: 'tok-3',
    platform: 'android',
    updatedAt: serverTimestamp()
  }));
  await assertFails(deleteDoc(doc(other, 'users', CALLER.uid, 'devices', 'tok-2')));
});

test('التوكن بحقول زيادة أو بتاريخ من الجهاز بيترفض', async () => {
  const db = callerDb();
  await assertFails(setDoc(doc(db, 'users', CALLER.uid, 'devices', 'tok-4'), {
    token: 'tok-4',
    platform: 'android',
    updatedAt: serverTimestamp(),
    note: 'extra'
  }));
  await assertFails(setDoc(doc(db, 'users', CALLER.uid, 'devices', 'tok-5'), {
    token: 'tok-5',
    platform: 'android',
    updatedAt: 12345
  }));
});

test('التوكن لازم يكون معرّف المستند نفسه', async () => {
  await assertFails(setDoc(doc(callerDb(), 'users', CALLER.uid, 'devices', 'tok-6'), {
    token: 'somebody-elses-token',
    platform: 'android',
    updatedAt: serverTimestamp()
  }));
});

// ------------------------------------------------------------------ حقل العضو

test('العضو بيكتب حقل نفسه', async () => {
  await assertSucceeds(updateDoc(doc(calleeDb(), 'calls', 'group-1'), {
    ['m_' + CALLEE.uid]: { state: 'joined', lastSeen: 5 }
  }));
});

test('العضو مايلمسش حقل عضو تاني', async () => {
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'group-1'), {
    ['m_' + CALLEE.uid]: { state: 'left', lastSeen: 6 }
  }));
});

test('الغريب مايكتبش حقل عضو', async () => {
  await assertFails(updateDoc(doc(strangerDb(), 'calls', 'group-1'), {
    ['m_' + STRANGER.uid]: { state: 'joined', lastSeen: 7 }
  }));
});

test('الاسم والدور اللي كتبهم الـWorker مايتغيّروش', async () => {
  // الحقل بتاعه هو، بس الاسم والدور مش بتاعه: بيتكتبوا مرة واحدة من الـWorker.
  // Its own field, but not the name and role: those are written once, by the Worker.
  await assertFails(updateDoc(doc(calleeDb(), 'calls', 'named-1'), {
    ['m_' + CALLEE.uid]: { state: 'left', lastSeen: 2, name: 'حد تاني', role: 'student' }
  }));
  await assertSucceeds(updateDoc(doc(calleeDb(), 'calls', 'named-1'), {
    ['m_' + CALLEE.uid]: { state: 'left', lastSeen: 3, name: 'يوسف', role: 'student' }
  }));
});

test('حقل العضو مالوش غير دخل أو خرج', async () => {
  await assertFails(updateDoc(doc(calleeDb(), 'calls', 'group-1'), {
    ['m_' + CALLEE.uid]: { state: 'ringing', lastSeen: 8 }
  }));
});

test('اللي فاضل لوحده بيقفل المكالمة وبيكتب خروجه في نفس الكتابة', async () => {
  await assertFails(updateDoc(doc(calleeDb(), 'calls', 'alone-1'), {
    status: 'ended', endedBy: CALLEE.uid, endedAt: serverTimestamp(),
    ['m_' + CALLEE.uid]: { state: 'joined', lastSeen: 9 }
  }));
  await assertSucceeds(updateDoc(doc(calleeDb(), 'calls', 'alone-1'), {
    status: 'ended', endedBy: CALLEE.uid, endedAt: serverTimestamp(),
    ['m_' + CALLEE.uid]: { state: 'left', lastSeen: 10 }
  }));
});

// ------------------------------------------------------------------ الleg

/** مستند الleg زي ما التطبيق بيكتبه. / A leg document exactly as the app writes it. */
function legDoc(a, b, extra = {}) {
  return {
    uids: [a, b],
    offer: '',
    answer: '',
    candidates: [],
    createdAt: 1,
    updatedAt: 2,
    ...extra
  };
}

test('الاتنين اللي في الزوج بيكتبوا الleg', async () => {
  await assertSucceeds(setDoc(
    doc(callerDb(), 'calls', 'group-1', 'legs', legId(CALLER.uid, CALLEE.uid)),
    legDoc(CALLER.uid, CALLEE.uid)
  ));
});

test('الغريب مايكتبش الleg', async () => {
  await assertFails(setDoc(
    doc(strangerDb(), 'calls', 'group-1', 'legs', legId(CALLER.uid, THIRD.uid)),
    legDoc(CALLER.uid, THIRD.uid)
  ));
});

test('التالت اللي مش في الزوج مايقراش الleg', async () => {
  await assertSucceeds(getDoc(
    doc(callerDb(), 'calls', 'group-1', 'legs', legId(CALLER.uid, CALLEE.uid))
  ));
  await assertFails(getDoc(
    doc(thirdDb(), 'calls', 'group-1', 'legs', legId(CALLER.uid, CALLEE.uid))
  ));
});

test('الزوج في الleg مايتغيّرش والمرشحين بيزيدوا بس', async () => {
  const id = legId(CALLER.uid, CALLEE.uid);
  await assertFails(setDoc(
    doc(callerDb(), 'calls', 'group-1', 'legs', id),
    legDoc(CALLER.uid, THIRD.uid)
  ));
  await assertSucceeds(updateDoc(doc(callerDb(), 'calls', 'group-1', 'legs', id), {
    candidates: [{ candidate: 'a' }]
  }));
  await assertFails(updateDoc(doc(callerDb(), 'calls', 'group-1', 'legs', id), {
    candidates: []
  }));
});

test('مفيش سرد للlegs', async () => {
  await assertFails(getDocs(collection(callerDb(), 'calls', 'group-1', 'legs')));
});
