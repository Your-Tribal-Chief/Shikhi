// Builds the offline question bank bundled in the APK (android/app/src/main/assets/bank/*.json).
// Usage: node scripts/bank/build.mjs            writes the assets
import { copyFileSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { buildSet } from './core.mjs';
import { TOPICS } from './topics.mjs';

export const PER_SET = 30;
export const setId = (t) => t.chapter ?? `${t.subject}_s_${t.key}`;

export function buildBank(seed = 'shikhi-bank-1', perSet = PER_SET) {
  const bySubject = {};
  TOPICS.forEach((t, i) => {
    const questions = buildSet(setId(t), t.gens, perSet, seed);
    (bySubject[t.subject] ??= []).push({ id: setId(t), title: { bn: t.title }, official: Boolean(t.chapter), order: i, questions });
  });
  return bySubject;
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const root = 'android/app/src/main/assets';
  rmSync(`${root}/bank`, { recursive: true, force: true });
  mkdirSync(`${root}/bank`, { recursive: true });
  mkdirSync(`${root}/drafts`, { recursive: true });
  const bank = buildBank();
  const index = {};
  let total = 0;
  for (const [subjectId, sets] of Object.entries(bank)) {
    writeFileSync(`${root}/bank/${subjectId}.json`, JSON.stringify({ subjectId, sets }));
    index[subjectId] = sets.map((s) => ({ id: s.id, title: s.title, official: s.official, order: s.order, count: s.questions.length }));
    total += sets.reduce((n, s) => n + s.questions.length, 0);
  }
  writeFileSync(`${root}/bank/index.json`, JSON.stringify(index));
  copyFileSync('content/curriculum/subjects-2026.json', `${root}/subjects.json`);
  // Unreviewed drafts travel with the app but stay hidden unless the user turns them on.
  const read = (k) => JSON.parse(readFileSync(`content/subjects/ssc_physics/${k}/ssc_physics_ch01.json`, 'utf8'));
  writeFileSync(`${root}/drafts/ssc_physics_ch01.json`, JSON.stringify({
    mcq: read('mcq').questions.map((q) => ({ id: q.id, text: q.text, options: q.options, correctOption: q.answer, explanation: q.explanation, difficulty: q.difficulty, topic: q.topic })),
    written: read('written').questions.map(({ review, source, ...w }) => w),
    topics: read('topics').topics.map(({ review, source, ...t }) => t),
  }));
  console.log(`${Object.keys(bank).length} subjects, ${Object.values(bank).flat().length} sets, ${total} questions`);
}
