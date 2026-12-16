// Publishes repository content to Firestore. Only human-reviewed items become visible to students.
// Usage: FIREBASE_SERVICE_ACCOUNT=... node scripts/publish-content.mjs [--dry-run]
import { ARCHIVABLE, buildPublishPlan, loadRepoContent, staleDocs } from './content/lib.mjs';

const dryRun = process.argv.includes('--dry-run');
const plan = buildPublishPlan(loadRepoContent('content/subjects'));

console.log('Content stats:', JSON.stringify(plan.stats));
for (const w of plan.warnings) console.log(`::warning::${w}`);
if (plan.errors.length) {
  for (const e of plan.errors) console.log(`::error::${e}`);
  process.exit(1);
}
console.log(`${plan.writes.length} write operations planned.`);
if (dryRun) {
  console.log('Dry run: nothing written.');
  process.exit(0);
}

const { cert, initializeApp } = await import('firebase-admin/app');
const { FieldValue, getFirestore } = await import('firebase-admin/firestore');
const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
const db = getFirestore(initializeApp({ credential: cert(sa), projectId: sa.project_id }));

const now = FieldValue.serverTimestamp();
for (let i = 0; i < plan.writes.length; i += 400) {
  const batch = db.batch();
  for (const w of plan.writes.slice(i, i + 400)) {
    const ref = db.doc(w.path);
    if (w.delete) batch.delete(ref);
    else if (w.replace) batch.set(ref, { ...w.data, updatedAt: now });
    else batch.set(ref, { ...w.data, updatedAt: now }, { merge: true });
  }
  await batch.commit();
}
// Archive documents that were published from the repo earlier but have since been removed.
const existing = {};
for (const coll of ARCHIVABLE) {
  const snap = await db.collection(coll).where('contentOrigin', '==', 'repo').select().get();
  existing[coll] = snap.docs.map((d) => d.id);
}
const stale = staleDocs(existing, plan.writes);
for (let i = 0; i < stale.length; i += 400) {
  const batch = db.batch();
  for (const path of stale.slice(i, i + 400)) batch.set(db.doc(path), { status: 'archived', updatedAt: now }, { merge: true });
  await batch.commit();
}
console.log(`Archived ${stale.length} removed item(s).`);

await db.collection('admin_logs').add({
  actorUid: 'system:publish-content',
  action: 'publish_content',
  details: { ...plan.stats, archived: stale.length, commit: process.env.GITHUB_SHA ?? null },
  at: now,
});
console.log('Published.');
