import { initializeApp, cert } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';

const ALLOWED = new Set(['T66x6nzN4Id5fZ0Wo0O0CGdBQi42']);

const raw = process.env.FCM_SERVICE_ACCOUNT_JSON;
const uid = process.env.UID;

if (!uid || !ALLOWED.has(uid)) {
  console.log('refused: uid not allowed');
  process.exit(1);
}

let creds;
try {
  creds = JSON.parse(raw || '');
} catch (e) {
  console.log('refused: bad credentials');
  process.exit(1);
}

if (!creds || typeof creds !== 'object' || !creds.project_id || !creds.client_email || !creds.private_key) {
  console.log('refused: bad credentials');
  process.exit(1);
}

try {
  initializeApp({ credential: cert(creds) });
  await getAuth().updateUser(uid, { emailVerified: true });
  const user = await getAuth().getUser(uid);
  console.log('uid=' + user.uid);
  console.log('emailVerified=' + user.emailVerified);
} catch (e) {
  const code = e && e.code ? e.code : '';
  const msg = e && e.message ? String(e.message).split('\n')[0].slice(0, 200) : 'unknown error';
  console.log('failed: ' + (code ? code + ' ' : '') + msg);
  process.exit(1);
}
