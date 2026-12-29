// Creates upcoming exam papers in Firestore. Never changes a paper that already exists.
// Usage: FIREBASE_SERVICE_ACCOUNT=... node scripts/exams/seed-exams.mjs [days]
import { createHash } from 'node:crypto';
import { cert, initializeApp } from 'firebase-admin/app';
import { FieldValue, Timestamp, getFirestore } from 'firebase-admin/firestore';
import { buildPaper, dayOf, schedule } from './papers.mjs';

const days = Math.min(Number(process.argv[2] ?? 120), 200);
const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
const secret = createHash('sha256').update(`shikhi-exam-papers:${sa.private_key}`).digest('hex');
const db = getFirestore(initializeApp({ credential: cert(sa), projectId: sa.project_id }));

const plan = schedule(dayOf(Date.now()), days);
const existing = new Set();
for (let i = 0; i < plan.length; i += 300) {
  const snaps = await db.getAll(...plan.slice(i, i + 300).map((e) => db.doc(`exams/${e.id}`)), { fieldMask: ['type'] });
  snaps.filter((s) => s.exists).forEach((s) => existing.add(s.id));
}
const todo = plan.filter((e) => !existing.has(e.id));
console.log(`${plan.length} papers planned, ${existing.size} already exist, ${todo.length} to create`);

for (let i = 0; i < todo.length; i += 100) {
  const batch = db.batch();
  for (const e of todo.slice(i, i + 100)) {
    const p = buildPaper(secret, e.id, e);
    batch.create(db.doc(`exams/${e.id}`), {
      type: e.weekly ? 'weekly' : 'daily',
      title: e.weekly ? { bn: 'সাপ্তাহিক মডেল টেস্ট', en: 'Weekly model test' } : { bn: 'আজকের চ্যালেঞ্জ', en: 'Daily challenge' },
      classLevel: e.classLevel,
      subjectId: p.subjectId,
      slots: p.questions.map((q) => q.slot),
      questions: p.questions,
      durationSec: e.durationSec,
      marksPerQuestion: 1,
      negativeMark: 0,
      opensAt: Timestamp.fromMillis(e.opens),
      closesAt: Timestamp.fromMillis(e.closes),
      releaseAt: Timestamp.fromMillis(e.closes),
      ranked: true,
      status: 'published',
      origin: 'computed',
      createdAt: FieldValue.serverTimestamp(),
    });
    batch.create(db.doc(`exam_keys/${e.id}`), { answers: p.answers, explanations: p.explanations });
  }
  await batch.commit();
}
console.log(`Created ${todo.length} papers.`);
