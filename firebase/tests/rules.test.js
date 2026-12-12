// Firestore Security Rules tests. Run with: npm test (starts the Firestore emulator).
import { readFileSync } from 'node:fs';
import { afterAll, beforeAll, beforeEach, describe, it } from 'vitest';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  addDoc,
  collection,
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
} from 'firebase/firestore';

let env;

const STUDENT = 'student_a';
const OTHER = 'student_b';

const student = () => env.authenticatedContext(STUDENT).firestore();
const other = () => env.authenticatedContext(OTHER).firestore();
const editor = () => env.authenticatedContext('editor_1', { role: 'editor' }).firestore();
const admin = () => env.authenticatedContext('admin_1', { role: 'admin' }).firestore();
const anon = () => env.unauthenticatedContext().firestore();

const profile = (overrides = {}) => ({
  fullName: 'রহিম উদ্দিন',
  displayName: 'Rahim',
  classLevel: 10,
  group: 'science',
  institution: 'Dhaka High School',
  leaderboardOptIn: true,
  language: 'bn',
  createdAt: serverTimestamp(),
  updatedAt: serverTimestamp(),
  ...overrides,
});

const examMcq = (overrides = {}) => ({
  classLevel: 10,
  subjectId: 'c10_math',
  chapterId: 'c10_math_ch01',
  text: { bn: '২ + ২ = ?' },
  options: [{ key: 'a', bn: '৩' }, { key: 'b', bn: '৪' }, { key: 'c', bn: '৫' }, { key: 'd', bn: '৬' }],
  difficulty: 'easy',
  visibility: 'exam',
  status: 'draft',
  verified: false,
  ...overrides,
});

async function seed(path, data) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), path), data);
  });
}

beforeAll(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-shikhi',
    firestore: { rules: readFileSync('firestore.rules', 'utf8') },
  });
});

afterAll(async () => {
  await env?.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
});

describe('users', () => {
  it('student can create own valid profile', async () => {
    await assertSucceeds(setDoc(doc(student(), 'users', STUDENT), profile()));
  });

  it('cannot create a profile for another user', async () => {
    await assertFails(setDoc(doc(student(), 'users', OTHER), profile()));
  });

  it('cannot self-assign a role', async () => {
    await assertFails(setDoc(doc(student(), 'users', STUDENT), profile({ role: 'admin' })));
  });

  it('cannot write stats/marks into the profile', async () => {
    await assertFails(setDoc(doc(student(), 'users', STUDENT), profile({ totalCorrect: 999 })));
  });

  it('class 10 requires a group', async () => {
    await assertFails(setDoc(doc(student(), 'users', STUDENT), profile({ group: null })));
  });

  it('class 5 must not have a group', async () => {
    await assertFails(
      setDoc(doc(student(), 'users', STUDENT), profile({ classLevel: 5, group: 'science' })),
    );
    await assertSucceeds(
      setDoc(doc(student(), 'users', STUDENT), profile({ classLevel: 5, group: null })),
    );
  });

  it('rejects class outside 1..12', async () => {
    await assertFails(
      setDoc(doc(student(), 'users', STUDENT), profile({ classLevel: 13, group: 'science' })),
    );
  });

  it('owner can update permitted fields but not createdAt', async () => {
    await seed(`users/${STUDENT}`, { ...profile(), createdAt: Timestamp.fromMillis(1), updatedAt: Timestamp.fromMillis(1) });
    await assertSucceeds(
      updateDoc(doc(student(), 'users', STUDENT), { displayName: 'Rahim U', updatedAt: serverTimestamp() }),
    );
    await assertFails(
      updateDoc(doc(student(), 'users', STUDENT), { createdAt: serverTimestamp(), updatedAt: serverTimestamp() }),
    );
  });

  it("cannot read another student's profile; admin can", async () => {
    await seed(`users/${OTHER}`, { ...profile(), createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
    await assertFails(getDoc(doc(student(), 'users', OTHER)));
    await assertSucceeds(getDoc(doc(admin(), 'users', OTHER)));
  });

  it('cannot delete own profile directly', async () => {
    await seed(`users/${STUDENT}`, { ...profile(), createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
    await assertFails(deleteDoc(doc(student(), 'users', STUDENT)));
  });

  it('unauthenticated users cannot read profiles', async () => {
    await seed(`users/${STUDENT}`, { ...profile(), createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
    await assertFails(getDoc(doc(anon(), 'users', STUDENT)));
  });
});

describe('offline practice results', () => {
  const practice = (o = {}) => ({
    subjectId: 'c10_math',
    chapterId: 'c10_math_ch01',
    total: 10,
    correct: 6,
    incorrect: 3,
    unanswered: 1,
    durationSec: 300,
    completedAt: Timestamp.now(),
    syncedAt: serverTimestamp(),
    verified: false,
    source: 'offline_practice',
    clientAttemptId: 'abcd1234efgh',
    ...o,
  });

  it('student can sync an unverified practice result', async () => {
    await assertSucceeds(
      setDoc(doc(student(), `users/${STUDENT}/practice_results/r1`), practice()),
    );
  });

  it('cannot mark a practice result as verified', async () => {
    await assertFails(
      setDoc(doc(student(), `users/${STUDENT}/practice_results/r1`), practice({ verified: true })),
    );
  });

  it('counts must add up', async () => {
    await assertFails(
      setDoc(doc(student(), `users/${STUDENT}/practice_results/r1`), practice({ correct: 10 })),
    );
  });

  it("cannot write into another student's practice results", async () => {
    await assertFails(setDoc(doc(student(), `users/${OTHER}/practice_results/r1`), practice()));
  });
});

describe('questions and answer keys', () => {
  it('students read published questions but not drafts', async () => {
    await seed('questions/q1', examMcq({ status: 'published', verified: true }));
    await seed('questions/q2', examMcq());
    await assertSucceeds(getDoc(doc(student(), 'questions', 'q1')));
    await assertFails(getDoc(doc(student(), 'questions', 'q2')));
  });

  it('students cannot write questions', async () => {
    await assertFails(setDoc(doc(student(), 'questions', 'q1'), examMcq()));
  });

  it('editor can create an exam question without its answer', async () => {
    await assertSucceeds(setDoc(doc(editor(), 'questions', 'q1'), examMcq()));
  });

  it('exam question must not carry the correct answer', async () => {
    await assertFails(setDoc(doc(editor(), 'questions', 'q1'), examMcq({ correctOption: 'b' })));
  });

  it('practice question must carry the correct answer', async () => {
    await assertFails(setDoc(doc(editor(), 'questions', 'q1'), examMcq({ visibility: 'practice' })));
    await assertSucceeds(
      setDoc(doc(editor(), 'questions', 'q1'), examMcq({ visibility: 'practice', correctOption: 'b' })),
    );
  });

  it('unverified questions cannot be published', async () => {
    await assertFails(
      setDoc(doc(editor(), 'questions', 'q1'), examMcq({ status: 'published', verified: false })),
    );
  });

  it('only admins can delete questions', async () => {
    await seed('questions/q1', examMcq());
    await assertFails(deleteDoc(doc(editor(), 'questions', 'q1')));
    await assertSucceeds(deleteDoc(doc(admin(), 'questions', 'q1')));
  });

  it('students cannot read answer keys; editors can', async () => {
    await seed('answer_keys/c10_math_ch01', { q1: { correctOption: 'b' } });
    await assertFails(getDoc(doc(student(), 'answer_keys', 'c10_math_ch01')));
    await assertSucceeds(getDoc(doc(editor(), 'answer_keys', 'c10_math_ch01')));
  });

  it('students cannot read the question index', async () => {
    await seed('question_index/c10_math_ch01', { ids: ['q1'] });
    await assertFails(getDoc(doc(student(), 'question_index', 'c10_math_ch01')));
  });
});

describe('written questions', () => {
  const wq = (o = {}) => ({
    classLevel: 10,
    subjectId: 'c10_phy',
    chapterId: 'c10_phy_ch01',
    question: { bn: 'বেগ কাকে বলে?' },
    marks: 2,
    qType: 'short',
    status: 'draft',
    verified: false,
    answerSource: 'none',
    ...o,
  });

  it('AI suggestions cannot be published as model answers', async () => {
    await assertFails(
      setDoc(doc(editor(), 'written_questions', 'w1'),
        wq({ status: 'published', verified: true, answerSource: 'ai_suggestion' })),
    );
    await assertSucceeds(
      setDoc(doc(editor(), 'written_questions', 'w1'),
        wq({ status: 'published', verified: true, answerSource: 'verified_model' })),
    );
  });
});

describe('worker-owned results (score tampering)', () => {
  beforeEach(async () => {
    await seed('exam_results/att1', { userId: STUDENT, obtained: 12, total: 20 });
    await seed('exam_attempts/att1', { userId: STUDENT, status: 'graded' });
    await seed(`student_progress/${STUDENT}`, { totalCorrect: 12 });
  });

  it('owner can read own result; others cannot', async () => {
    await assertSucceeds(getDoc(doc(student(), 'exam_results', 'att1')));
    await assertFails(getDoc(doc(other(), 'exam_results', 'att1')));
  });

  it('owner cannot change own marks', async () => {
    await assertFails(updateDoc(doc(student(), 'exam_results', 'att1'), { obtained: 20 }));
    await assertFails(setDoc(doc(student(), 'exam_results', 'att2'), { userId: STUDENT, obtained: 20 }));
  });

  it('owner cannot reopen an attempt', async () => {
    await assertFails(updateDoc(doc(student(), 'exam_attempts', 'att1'), { status: 'in_progress' }));
  });

  it('owner cannot edit own progress', async () => {
    await assertFails(updateDoc(doc(student(), 'student_progress', STUDENT), { totalCorrect: 999 }));
  });

  it('even editors cannot write results directly', async () => {
    await assertFails(updateDoc(doc(editor(), 'exam_results', 'att1'), { obtained: 20 }));
  });
});

describe('leaderboards, AI usage, config', () => {
  it('signed-in users read leaderboards; nobody writes', async () => {
    await seed('leaderboards/c10_daily_20261212', { entries: [] });
    await assertSucceeds(getDoc(doc(student(), 'leaderboards', 'c10_daily_20261212')));
    await assertFails(getDoc(doc(anon(), 'leaderboards', 'c10_daily_20261212')));
    await assertFails(setDoc(doc(student(), 'leaderboards', 'c10_daily_20261212'), { entries: [] }));
  });

  it('students cannot reset their AI usage counter', async () => {
    await seed(`ai_usage/${STUDENT}_20261212`, { userId: STUDENT, count: 10 });
    await assertSucceeds(getDoc(doc(student(), 'ai_usage', `${STUDENT}_20261212`)));
    await assertFails(updateDoc(doc(student(), 'ai_usage', `${STUDENT}_20261212`), { count: 0 }));
  });

  it('only admins change app config', async () => {
    await assertFails(setDoc(doc(student(), 'app_config', 'ai'), { dailyLimit: 1000 }));
    await assertFails(setDoc(doc(editor(), 'app_config', 'ai'), { dailyLimit: 1000 }));
    await assertSucceeds(setDoc(doc(admin(), 'app_config', 'ai'), { dailyLimit: 10 }));
  });
});

describe('reports and admin logs', () => {
  it('student can file a report as themselves only', async () => {
    const report = (o = {}) => ({
      reporterUid: STUDENT,
      kind: 'ai_answer',
      refId: 'msg_1',
      reason: 'ভুল ব্যাখ্যা',
      status: 'open',
      createdAt: serverTimestamp(),
      ...o,
    });
    await assertSucceeds(addDoc(collection(student(), 'ai_reports'), report()));
    await assertFails(addDoc(collection(student(), 'ai_reports'), report({ reporterUid: OTHER })));
  });

  it('admin logs are append-only and not writable by students', async () => {
    const log = { actorUid: 'admin_1', action: 'publish', at: serverTimestamp() };
    await assertFails(setDoc(doc(student(), 'admin_logs', 'l1'), { ...log, actorUid: STUDENT }));
    await assertSucceeds(setDoc(doc(admin(), 'admin_logs', 'l1'), log));
    await assertFails(updateDoc(doc(admin(), 'admin_logs', 'l1'), { action: 'none' }));
  });
});

describe('default deny', () => {
  it('unknown collections are denied', async () => {
    await assertFails(setDoc(doc(admin(), 'random_stuff', 'x'), { a: 1 }));
    await assertFails(getDoc(doc(student(), 'random_stuff', 'x')));
  });
});
