// Adds the public fingerprints of the APK signing certificate to the Firebase Android app.
// Google Sign-In only works for APKs whose certificate is registered. Only adds, never removes.
import { cert } from 'firebase-admin/app';

const CERTS = { SHA_1: process.env.SHA1, SHA_256: process.env.SHA256 };
const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
const gs = JSON.parse(process.env.GOOGLE_SERVICES_JSON);
const appId = gs.client.find((c) => c.client_info.android_client_info.package_name === 'com.shikhi.education').client_info.mobilesdk_app_id;
const token = (await cert(sa).getAccessToken()).access_token;
const url = `https://firebase.googleapis.com/v1beta1/projects/${sa.project_id}/androidApps/${appId}/sha`;
const call = async (method, body) => {
  const r = await fetch(url, { method, headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, body: body && JSON.stringify(body) });
  const j = await r.json();
  if (!r.ok) throw new Error(`${method} HTTP ${r.status}: ${j.error?.message}`);
  return j;
};
const have = ((await call('GET')).certificates ?? []).map((c) => c.shaHash.toLowerCase());
for (const [certType, raw] of Object.entries(CERTS)) {
  const shaHash = raw.replaceAll(':', '').toLowerCase();
  if (have.includes(shaHash)) { console.log(`${certType} already registered`); continue; }
  await call('POST', { shaHash, certType });
  console.log(`${certType} registered`);
}
