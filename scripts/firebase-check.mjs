// Read-only verification of the Firebase setup. Never prints secret values.
import { readFileSync } from 'node:fs';
import { cert, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';

let failures = 0;
const ok = (msg) => console.log(`✔ ${msg}`);
const bad = (msg) => { failures++; console.log(`✘ ${msg}`); };

function parse(name) {
  const raw = process.env[name];
  if (!raw || !raw.trim()) { bad(`${name} secret is missing`); return null; }
  try { return JSON.parse(raw); } catch { bad(`${name} is not valid JSON`); return null; }
}

const gs = parse('GOOGLE_SERVICES_JSON');
const sa = parse('FIREBASE_SERVICE_ACCOUNT');

let projectId = null;
if (gs) {
  projectId = gs.project_info?.project_id;
  ok(`google-services.json project_id = ${projectId}`);
  const clients = gs.client ?? [];
  const pkgs = clients.map((c) => c.client_info?.android_client_info?.package_name);
  if (pkgs.includes('com.shikhi.education')) ok(`Android package registered: ${pkgs.join(', ')}`);
  else bad(`package com.shikhi.education not found (found: ${pkgs.join(', ') || 'none'})`);
  const hasWebClient = clients.some((c) => (c.oauth_client ?? []).some((o) => o.client_type === 3));
  if (hasWebClient) ok('Web OAuth client present (Google Sign-In possible)');
  else console.log('• No web OAuth client yet in google-services.json (Google Sign-In needs it; re-download after enabling Google provider)');
}

if (sa) {
  if (sa.type === 'service_account' && sa.private_key && sa.client_email) ok(`service account: ${sa.client_email}`);
  else bad('FIREBASE_SERVICE_ACCOUNT does not look like a service-account key');
  if (projectId && sa.project_id !== projectId) bad(`service account project (${sa.project_id}) != app project (${projectId})`);
  else if (projectId) ok('service account belongs to the same project');
}

if (sa && failures === 0) {
  const app = initializeApp({ credential: cert(sa), projectId: sa.project_id });
  const token = (await app.options.credential.getAccessToken()).access_token;
  const pid = sa.project_id;
  const api = async (url) => {
    const r = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
    return { status: r.status, body: await r.json().catch(() => ({})) };
  };

  // Firestore database location
  const db = await api(`https://firestore.googleapis.com/v1/projects/${pid}/databases/(default)`);
  if (db.status === 200) {
    const loc = db.body.locationId;
    (loc === 'asia-southeast1' ? ok : bad)(`Firestore (default): location=${loc}, type=${db.body.type}`);
  } else bad(`Firestore database not found (HTTP ${db.status})`);

  // Firestore access via Admin SDK
  try {
    const cols = await getFirestore(app).listCollections();
    ok(`Firestore reachable (${cols.length} top-level collections)`);
  } catch (e) { bad(`Firestore access failed: ${e.message}`); }

  // Auth providers
  try {
    await getAuth(app).listUsers(1);
    ok('Firebase Auth reachable');
    const cfg = await api(`https://identitytoolkit.googleapis.com/admin/v2/projects/${pid}/config`);
    if (cfg.status === 200) {
      const email = cfg.body.signIn?.email?.enabled;
      (email ? ok : bad)(`Email/Password sign-in ${email ? 'enabled' : 'NOT enabled'}`);
    }
    const g = await api(`https://identitytoolkit.googleapis.com/admin/v2/projects/${pid}/defaultSupportedIdpConfigs/google.com`);
    console.log(g.status === 200 && g.body.enabled ? '✔ Google sign-in enabled' : '• Google sign-in not enabled');
  } catch (e) { bad(`Auth check failed: ${e.message}`); }

  // Deployed rules vs repository rules
  const rel = await api(`https://firebaserules.googleapis.com/v1/projects/${pid}/releases/cloud.firestore`);
  if (rel.status === 200) {
    const rs = await api(`https://firebaserules.googleapis.com/v1/${rel.body.rulesetName}`);
    const deployed = rs.body.source?.files?.[0]?.content ?? '';
    const local = readFileSync('firebase/firestore.rules', 'utf8');
    const norm = (s) => s.replace(/\s+/g, ' ').trim();
    if (norm(deployed) === norm(local)) ok('Deployed Firestore rules match firebase/firestore.rules');
    else bad('Deployed Firestore rules differ from firebase/firestore.rules');
  } else bad(`Could not read deployed rules (HTTP ${rel.status})`);

  // Billing plan (Spark = no billing account)
  const bill = await api(`https://cloudbilling.googleapis.com/v1/projects/${pid}/billingInfo`);
  if (bill.status === 200) {
    console.log(bill.body.billingEnabled ? '⚠ Billing is ENABLED (Blaze) — expected Spark' : '✔ Billing not enabled (Spark plan)');
  } else console.log(`• Billing status not readable with this account (HTTP ${bill.status})`);
}

console.log(failures === 0 ? '\nAll required checks passed.' : `\n${failures} check(s) failed.`);
process.exit(failures === 0 ? 0 : 1);
