// Seeds classes, groups and the class-wise subject structure into Firestore (idempotent).
// Usage (CI): FIREBASE_SERVICE_ACCOUNT=... node scripts/seed-curriculum.mjs [--dry-run]
import { readFileSync } from 'node:fs';
import { cert, initializeApp } from 'firebase-admin/app';
import { FieldValue, getFirestore } from 'firebase-admin/firestore';

const dryRun = process.argv.includes('--dry-run');
const file = 'content/curriculum/subjects-2026.json';
const { curriculum, subjects } = JSON.parse(readFileSync(file, 'utf8'));

// ---- validation (fail before writing anything) ----
const ids = new Set();
for (const s of subjects) {
  if (!/^[a-z0-9_]+$/.test(s.id)) throw new Error(`bad id ${s.id}`);
  if (ids.has(s.id)) throw new Error(`duplicate id ${s.id}`);
  ids.add(s.id);
  if (!s.name?.bn || !s.name?.en) throw new Error(`missing name for ${s.id}`);
  if (!s.classLevels?.length || s.classLevels.some((c) => !Number.isInteger(c) || c < 1 || c > 12)) {
    throw new Error(`bad classLevels for ${s.id}`);
  }
  for (const g of s.groups) {
    if (!['science', 'humanities', 'business'].includes(g)) throw new Error(`bad group ${g} in ${s.id}`);
  }
  if (s.groups.length && s.classLevels.some((c) => c < 9)) throw new Error(`groups below class 9 in ${s.id}`);
}

const classNames = {
  bn: ['প্রথম', 'দ্বিতীয়', 'তৃতীয়', 'চতুর্থ', 'পঞ্চম', 'ষষ্ঠ', 'সপ্তম', 'অষ্টম', 'নবম', 'দশম', 'একাদশ', 'দ্বাদশ'],
  en: ['One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten', 'Eleven', 'Twelve'],
};
const classes = classNames.bn.map((bn, i) => ({
  id: `c${String(i + 1).padStart(2, '0')}`,
  data: {
    level: i + 1,
    name: { bn: `${bn} শ্রেণি`, en: `Class ${classNames.en[i]}` },
    hasGroups: i + 1 >= 9,
    stage: i + 1 <= 5 ? 'primary' : i + 1 <= 8 ? 'junior_secondary' : i + 1 <= 10 ? 'secondary' : 'higher_secondary',
    order: i + 1,
  },
}));
const groups = [
  { id: 'science', data: { name: { bn: 'বিজ্ঞান', en: 'Science' }, classLevels: [9, 10, 11, 12], order: 1 } },
  { id: 'humanities', data: { name: { bn: 'মানবিক', en: 'Humanities' }, classLevels: [9, 10, 11, 12], order: 2 } },
  { id: 'business', data: { name: { bn: 'ব্যবসায় শিক্ষা', en: 'Business Studies' }, classLevels: [9, 10, 11, 12], order: 3 } },
];

console.log(`classes: ${classes.length}, groups: ${groups.length}, subjects: ${subjects.length}`);
for (let c = 1; c <= 12; c++) {
  const n = subjects.filter((s) => s.classLevels.includes(c)).length;
  console.log(`  class ${c}: ${n} subject docs`);
}
if (dryRun) {
  console.log('Dry run: nothing written.');
  process.exit(0);
}

const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
const db = getFirestore(initializeApp({ credential: cert(sa), projectId: sa.project_id }));
const batch = db.batch(); // 12 + 3 + ~105 + 1 writes < 500 batch limit
const now = FieldValue.serverTimestamp();

for (const c of classes) batch.set(db.doc(`classes/${c.id}`), { ...c.data, updatedAt: now }, { merge: true });
for (const g of groups) batch.set(db.doc(`groups/${g.id}`), { ...g.data, updatedAt: now }, { merge: true });
for (const s of subjects) {
  const { id, ...rest } = s;
  batch.set(
    db.doc(`subjects/${id}`),
    { ...rest, status: 'published', curriculum, seedSource: 'curriculum-seed-2026', updatedAt: now },
    { merge: true },
  );
}
batch.set(db.collection('admin_logs').doc(), {
  actorUid: 'system:seed-curriculum',
  action: 'seed_curriculum',
  details: { classes: classes.length, groups: groups.length, subjects: subjects.length, file },
  at: now,
});
await batch.commit();

// Verify by reading back counts.
const check = await db.collection('subjects').where('seedSource', '==', 'curriculum-seed-2026').count().get();
console.log(`Written. subjects with seedSource=curriculum-seed-2026: ${check.data().count}`);
if (check.data().count < subjects.length) process.exit(1);
