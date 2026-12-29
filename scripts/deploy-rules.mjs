// Publishes firebase/firestore.rules to the live project and verifies the result.
import { readFileSync } from 'node:fs';
import { cert, initializeApp } from 'firebase-admin/app';
import { getSecurityRules } from 'firebase-admin/security-rules';

const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
const rules = getSecurityRules(initializeApp({ credential: cert(sa), projectId: sa.project_id }));
const source = readFileSync('firebase/firestore.rules', 'utf8');
await rules.releaseFirestoreRulesetFromSource(source);
const live = await rules.getFirestoreRuleset();
if (live.source[0]?.content !== source) throw new Error('live rules differ after release');
console.log(`Rules published: ${live.name}`);
