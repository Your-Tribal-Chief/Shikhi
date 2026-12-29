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
  getDocs,
  query,
  where,
  writeBatch,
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

  it('owner can delete own profile (account deletion); others cannot', async () => {
    await seed(`users/${STUDENT}`, { ...profile(), createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
    await assertFails(deleteDoc(doc(other(), 'users', STUDENT)));
    await assertSucceeds(deleteDoc(doc(student(), 'users', STUDENT)));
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
    await seed(`exam_results/${STUDENT}_e0`, { userId: STUDENT, obtained: 12, total: 20 });
    await seed(`exam_attempts/${STUDENT}_e0`, { userId: STUDENT, examId: 'e0', status: 'submitted' });
    await seed(`student_progress/${STUDENT}`, { totalCorrect: 12 });
  });

  it('owner can read own result; others cannot', async () => {
    await assertSucceeds(getDoc(doc(student(), 'exam_results', `${STUDENT}_e0`)));
    await assertFails(getDoc(doc(other(), 'exam_results', `${STUDENT}_e0`)));
  });

  it('owner cannot change own marks', async () => {
    await assertFails(updateDoc(doc(student(), 'exam_results', `${STUDENT}_e0`), { obtained: 20 }));
    await assertFails(setDoc(doc(student(), 'exam_results', `${STUDENT}_e9`), { userId: STUDENT, obtained: 20 }));
  });

  it('owner cannot reopen an attempt', async () => {
    await assertFails(updateDoc(doc(student(), 'exam_attempts', `${STUDENT}_e0`), { status: 'in_progress' }));
  });

  it('owner cannot edit own progress', async () => {
    await assertFails(updateDoc(doc(student(), 'student_progress', STUDENT), { totalCorrect: 999 }));
  });

  it('even editors cannot write results directly', async () => {
    await assertFails(updateDoc(doc(editor(), 'exam_results', `${STUDENT}_e0`), { obtained: 20 }));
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

describe('exams graded by the rules', () => {
  const EXAM = 'd20000_c10';
  const RID = `${STUDENT}_${EXAM}`;
  const slots = Array.from({ length: 25 }, (_, i) => `s${String(i + 1).padStart(2, '0')}`);
  const answers = Object.fromEntries(slots.map((s) => [s, 'b']));
  const exam = (o = {}) => ({
    type: 'daily', title: { bn: 'আজকের চ্যালেঞ্জ' }, classLevel: 10, subjectId: 'ssc_math', status: 'published',
    slots, questions: [], durationSec: 600, marksPerQuestion: 1, negativeMark: 0,
    opensAt: Timestamp.fromMillis(Date.now() - 3600e3), closesAt: Timestamp.fromMillis(Date.now() + 3600e3), ...o,
  });
  const start = () => ({ userId: STUDENT, examId: EXAM, status: 'in_progress', startedAt: serverTimestamp() });
  const started = (agoSec = 60) => seed(`exam_attempts/${RID}`, {
    userId: STUDENT, examId: EXAM, status: 'in_progress', startedAt: Timestamp.fromMillis(Date.now() - agoSec * 1000),
  });
  const SUBMITTED = Timestamp.fromMillis(Date.now() - 5000);
  // 20 right, 3 wrong, 2 left blank
  const given = Object.fromEntries(slots.slice(0, 23).map((s, i) => [s, i < 20 ? 'b' : 'a']));
  const submitted = () => seed(`exam_attempts/${RID}`, {
    userId: STUDENT, examId: EXAM, status: 'submitted', startedAt: Timestamp.fromMillis(Date.now() - 200e3), submittedAt: SUBMITTED, answers: given,
  });
  const result = (o = {}) => ({
    userId: STUDENT, examId: EXAM, type: 'daily', title: { bn: 'আজকের চ্যালেঞ্জ' }, classLevel: 10, subjectId: 'ssc_math',
    total: 25, correct: 20, incorrect: 3, unanswered: 2, obtained: 20, totalMarks: 25, durationSec: 195, submittedAt: SUBMITTED, ...o,
  });
  const boards = () => {
    const t = new Date(SUBMITTED.toMillis() + 6 * 3600e3);
    const day = Math.floor(t.getTime() / 86400e3);
    return ['c10_all', `c10_d${day}`, `c10_w${Math.floor((day + 5) / 7)}`, `c10_m${t.getUTCFullYear() * 100 + t.getUTCMonth() + 1}`, `x_${EXAM}`];
  };
  const entry = (o = {}) => ({ displayName: 'Rahim', points: 20, possible: 25, exams: 1, lastResultId: RID, updatedAt: serverTimestamp(), ...o });
  const setResult = (r) => setDoc(doc(student(), 'exam_results', RID), r);

  beforeEach(async () => {
    await seed(`exams/${EXAM}`, exam());
    await seed(`exam_keys/${EXAM}`, { answers });
    await seed(`users/${STUDENT}`, { ...profile(), createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
  });

  it('paper is readable once open, hidden before', async () => {
    await assertSucceeds(getDoc(doc(student(), 'exams', EXAM)));
    await seed('exams/future', exam({ opensAt: Timestamp.fromMillis(Date.now() + 3600e3) }));
    await assertFails(getDoc(doc(student(), 'exams', 'future')));
    await assertFails(getDocs(collection(student(), 'exams')));
  });

  it('a student can check that no attempt or result exists yet', async () => {
    await assertSucceeds(getDoc(doc(student(), 'exam_attempts', RID)));
    await assertSucceeds(getDoc(doc(student(), 'exam_results', RID)));
    await assertFails(getDoc(doc(other(), 'exam_attempts', RID)));
  });

  it('start: own class, open exam, server time, one attempt only', async () => {
    const at = doc(student(), 'exam_attempts', RID);
    await assertFails(setDoc(at, { ...start(), startedAt: Timestamp.fromMillis(Date.now() + 9e6) }));
    await assertFails(setDoc(doc(student(), 'exam_attempts', `${STUDENT}_other`), start()));
    await assertSucceeds(setDoc(at, start()));
    await assertFails(setDoc(at, start()));
    await assertFails(deleteDoc(at));
  });

  it('start is refused for another class and for a closed exam', async () => {
    await seed(`exams/${EXAM}`, exam({ classLevel: 9 }));
    await assertFails(setDoc(doc(student(), 'exam_attempts', RID), start()));
    await seed(`exams/${EXAM}`, exam({ closesAt: Timestamp.fromMillis(Date.now() - 1000) }));
    await assertFails(setDoc(doc(student(), 'exam_attempts', RID), start()));
  });

  it('answer key stays hidden until the answers are locked', async () => {
    await assertFails(getDoc(doc(student(), 'exam_keys', EXAM)));
    await started();
    await assertFails(getDoc(doc(student(), 'exam_keys', EXAM)));
    await assertSucceeds(updateDoc(doc(student(), 'exam_attempts', RID), { status: 'submitted', answers: given, submittedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(doc(student(), 'exam_keys', EXAM)));
    await assertFails(getDoc(doc(other(), 'exam_keys', EXAM)));
  });

  it('answers cannot be changed after submitting, sent late, or contain unknown slots', async () => {
    const at = doc(student(), 'exam_attempts', RID);
    const send = (a) => updateDoc(at, { status: 'submitted', answers: a, submittedAt: serverTimestamp() });
    await started();
    await assertFails(send({ s99: 'a' }));
    await assertFails(updateDoc(at, { startedAt: serverTimestamp() }));
    await started(800);
    await assertFails(send(given));
    await submitted();
    await assertFails(send(answers));
  });

  it('only the true score is accepted', async () => {
    await submitted();
    await assertFails(setResult(result({ correct: 25, incorrect: 0, unanswered: 0, obtained: 25 })));
    await assertFails(setResult(result({ obtained: 21 })));
    await assertFails(setResult(result({ correct: 21, incorrect: 2, obtained: 21 })));
    await assertFails(setResult(result({ totalMarks: 20 })));
    await assertSucceeds(setResult(result()));
    await assertFails(setResult(result()));
    await assertFails(updateDoc(doc(student(), 'exam_results', RID), { obtained: 25 }));
    await assertFails(deleteDoc(doc(student(), 'exam_results', RID)));
  });

  it('no result before submitting', async () => {
    await started();
    await assertFails(setResult(result({ correct: 0, incorrect: 0, unanswered: 25, obtained: 0 })));
  });

  it('negative marking is applied and never goes below zero', async () => {
    await seed(`exams/${EXAM}`, exam({ negativeMark: 0.25 }));
    await submitted();
    await assertFails(setResult(result()));
    await assertSucceeds(setResult(result({ obtained: 19.25 })));
  });

  it('own results can be listed, other students\' cannot', async () => {
    await seed(`exam_results/${RID}`, result());
    await assertSucceeds(getDocs(query(collection(student(), 'exam_results'), where('userId', '==', STUDENT))));
    await assertFails(getDocs(query(collection(other(), 'exam_results'), where('userId', '==', STUDENT))));
  });

  it('leaderboard points are accepted with the verified result, on all five boards', async () => {
    await submitted();
    const db = student();
    const batch = writeBatch(db);
    batch.set(doc(db, 'exam_results', RID), result());
    for (const id of boards()) batch.set(doc(db, `leaderboards/${id}/entries/${STUDENT}`), entry());
    await assertSucceeds(batch.commit());
    await assertSucceeds(getDocs(collection(other(), 'leaderboards/c10_all/entries')));
    // The same result cannot be counted twice.
    await assertFails(setDoc(doc(db, `leaderboards/c10_all/entries/${STUDENT}`), entry({ points: 40, possible: 50, exams: 2 })));
  });

  it('leaderboard cheating is refused', async () => {
    await submitted();
    const tryBatch = async (board, e, uid = STUDENT) => {
      const db = student();
      const batch = writeBatch(db);
      batch.set(doc(db, 'exam_results', RID), result());
      batch.set(doc(db, `leaderboards/${board}/entries/${uid}`), e);
      await assertFails(batch.commit());
    };
    await tryBatch('c10_all', entry({ points: 25 }));
    await tryBatch('c10_all', entry({ displayName: 'Someone Else' }));
    await tryBatch('c9_all', entry());
    await tryBatch('c10_d1', entry());
    await tryBatch('c10_all', entry(), OTHER);
    await assertFails(setDoc(doc(student(), `leaderboards/c10_all/entries/${STUDENT}`), entry()));
  });

  it('opted-out students cannot be put on a board, and anyone can remove their own entry', async () => {
    await submitted();
    await seed(`users/${STUDENT}`, { ...profile({ leaderboardOptIn: false }), createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
    const db = student();
    const batch = writeBatch(db);
    batch.set(doc(db, 'exam_results', RID), result());
    batch.set(doc(db, `leaderboards/c10_all/entries/${STUDENT}`), entry());
    await assertFails(batch.commit());
    await seed(`leaderboards/c10_all/entries/${STUDENT}`, { displayName: 'Rahim', points: 5, possible: 5, exams: 1 });
    await assertFails(deleteDoc(doc(other(), `leaderboards/c10_all/entries/${STUDENT}`)));
    await assertSucceeds(deleteDoc(doc(db, `leaderboards/c10_all/entries/${STUDENT}`)));
  });

  it('points add up on the next exam', async () => {
    await submitted();
    await seed(`leaderboards/c10_all/entries/${STUDENT}`, { displayName: 'Rahim', points: 7, possible: 10, exams: 1, lastResultId: 'old', updatedAt: Timestamp.now() });
    const db = student();
    const batch = writeBatch(db);
    batch.set(doc(db, 'exam_results', RID), result());
    batch.set(doc(db, `leaderboards/c10_all/entries/${STUDENT}`), entry({ points: 27, possible: 35, exams: 2 }));
    await assertSucceeds(batch.commit());
  });
});
