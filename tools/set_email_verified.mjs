// سكربت مؤقت: بيعلم إيميل حساب واحد إنه متأكد، وبس. مش بيمس أي حاجة تانية.
// A temporary script: marks one account's address as verified, and nothing else. It reads the // service account from the environment, never prints it, and only reports the uid and the flag.
// الحساب المسموح بيه واحد بالاسم. أي uid تاني السكربت بيرفض قبل ما يعمل أي نداء.
// Exactly one account is allowed, by name. Any other uid is refused before a single call is made.
const ALLOWED = ['T66x6nzN4Id5fZ0Wo0O0CGdBQi42']

const uid = process.env.TARGET_UID || ''
const raw = process.env.FCM_SERVICE_ACCOUNT_JSON || ''

if (!ALLOWED.includes(uid)) {
  console.error('refused: this script only touches the one account it was written for')
  process.exit(1)
}
if (!raw) {
  console.error('refused: no service account in the environment')
  process.exit(1)
}

let creds
try {
  creds = JSON.parse(raw)
} catch (e) {
  console.error('refused: the service account value is not valid JSON')
  process.exit(1)
}

try {
  // الاستيراد بعد الحمايات، عشان السكربت يرفض قبل ما يحمّل أي مكتبة.
  // The import comes after the guards, so a refusal happens before any library is loaded.
  const { initializeApp, cert } = await import('firebase-admin/app')
  const { getAuth } = await import('firebase-admin/auth')
  const app = initializeApp({ credential: cert(creds) })
  const auth = getAuth(app)
  await auth.updateUser(uid, { emailVerified: true })
  const u = await auth.getUser(uid)
  // المخرجات المطلوبة بس: الـuid والحالة. مفيش إيميل ولا توكن ولا أي جزء من السر.
  // Only the two facts asked for: the uid and the flag. No address, no token, no part of the secret.
  console.log('uid=' + u.uid)
  console.log('emailVerified=' + u.emailVerified)
} catch (e) {
  console.error('failed: ' + (e && e.message ? e.message : 'unknown error'))
  process.exit(1)
}
