// Helper for the emulator test. Touches only the temporary account named in E2E_EMAIL.
//   node scripts/e2e-student.mjs verify   server-side result and leaderboards agree
//   node scripts/e2e-student.mjs gone     nothing personal is left after deleting the account
//   node scripts/e2e-student.mjs clean    remove the account and everything it wrote
import { cert, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { FieldPath, getFirestore } from 'firebase-admin/firestore';

const email = process.env.E2E_EMAIL ?? '';
if (!/^e2e-\d+-\d+@example\.com$/.test(email)) throw new Error('E2E_EMAIL is not a test address');
const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
const app = initializeApp({ credential: cert(sa), projectId: sa.project_id });
const db = getFirestore(app);
const auth = getAuth(app);
const [, , command] = process.argv;

// The app deletes the account itself at the end of the test, so the uid is kept in a local file.
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
const file = '/tmp/e2e-uid';
const user = await auth.getUserByEmail(email).catch(() => null);
if (user) writeFileSync(file, user.uid);
const uid = user?.uid ?? (existsSync(file) ? readFileSync(file, 'utf8') : null);
if (!uid) { console.log('No temporary student found.'); process.exit(command === 'clean' ? 0 : 1); }

const own = (name) => db.collection(name).where(FieldPath.documentId(), '>=', `${uid}_`).where(FieldPath.documentId(), '<', `${uid}_\uf8ff`).get();

if (command === 'verify') {
  const results = (await own('exam_results')).docs.map((d) => d.data());
  if (!results.length) throw new Error('no exam result on the server');
  const obtained = results.reduce((n, r) => n + r.obtained, 0);
  const cls = results[0].classLevel;
  const all = (await db.doc(`leaderboards/c${cls}_all/entries/${uid}`).get()).data();
  console.log('result', { correct: results[0].correct, incorrect: results[0].incorrect, obtained }, 'leaderboard points', all?.points);
  if (all?.points !== obtained) throw new Error('leaderboard does not match the result');
  if (Object.keys(all).some((k) => /mail|phone/i.test(k))) throw new Error('leaderboard entry exposes contact data');
} else if (command === 'gone') {
  const boards = await db.collection('leaderboards').listDocuments();
  const entries = await Promise.all(boards.map((b) => b.collection('entries').doc(uid).get()));
  const left = [
    user && 'login account',
    (await db.doc(`users/${uid}`).get()).exists && 'profile',
    !(await db.collection(`users/${uid}/practice_results`).limit(1).get()).empty && 'practice results',
    entries.some((e) => e.exists) && 'leaderboard entries',
  ].filter(Boolean);
  if (left.length) throw new Error(`still on the server: ${left.join(', ')}`);
  console.log('account, profile, practice results and leaderboard entries are gone');
} else if (command === 'clean') {
  let n = 0;
  for (const name of ['exam_results', 'exam_attempts']) for (const d of (await own(name)).docs) { await d.ref.delete(); n++; }
  for (const board of await db.collection('leaderboards').listDocuments()) {
    const entry = board.collection('entries').doc(uid);
    if ((await entry.get()).exists) { await entry.delete(); n++; }
  }
  await db.recursiveDelete(db.doc(`users/${uid}`));
  for (const d of (await db.collection('ai_reports').where('reporterUid', '==', uid).get()).docs) { await d.ref.delete(); n++; }
  if (user) await auth.deleteUser(uid);
  console.log(`Removed the temporary student (account still existed: ${!!user}, ${n} documents).`);
} else throw new Error('use verify, gone or clean');
