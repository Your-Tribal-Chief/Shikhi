import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  staleDocs,
  buildPublishPlan, chapterApproved, contentApproved, findDuplicates, loadRepoContent,
  normalizeText, validateMcq, validateWritten,
} from './lib.mjs';

const human = { method: 'human', by: 'Reviewer', at: '2026-12-13' };
const src = { type: 'original', title: 'Shikhi editorial — AI-assisted draft' };
const mcq = (id, extra = {}) => ({
  id, text: { bn: `প্রশ্ন ${id}` },
  options: [{ key: 'a', bn: 'এক' }, { key: 'b', bn: 'দুই' }, { key: 'c', bn: 'তিন' }, { key: 'd', bn: 'চার' }],
  answer: 'b', explanation: { bn: 'কারণ' }, difficulty: 'easy', visibility: 'practice', source: src, review: human, ...extra,
});
const subject = (over = {}) => ({
  subjectId: 'ssc_test', classLevels: [9, 10],
  chapters: [{ id: 'ssc_test_ch01', number: 1, title: { bn: 'অধ্যায়' }, review: { method: 'source_check', url: 'https://example.gov.bd/x' } }],
  mcq: {}, written: {}, topics: {}, ...over,
});
const docs = (plan, prefix) => plan.writes.filter((w) => w.path.startsWith(prefix));

test('review policy', () => {
  assert.equal(contentApproved(human), true);
  assert.equal(contentApproved({ method: 'pending' }), false);
  assert.equal(contentApproved({ method: 'source_check', url: 'https://x' }), false, 'questions need a human');
  assert.equal(chapterApproved({ method: 'source_check', url: 'https://x.gov.bd' }), true);
  assert.equal(chapterApproved({ method: 'source_check', url: 'http://insecure' }), false);
  assert.equal(chapterApproved({ method: 'pending' }), false);
});

test('normalization treats Bangla and ASCII digits alike', () => {
  assert.equal(normalizeText('১০  মিটার।'), normalizeText('10 মিটার'));
});

test('mcq validation catches bad answers and options', () => {
  assert.deepEqual(validateMcq(mcq('ssc_test_ch01_q001'), 'ssc_test_ch01'), []);
  assert.ok(validateMcq(mcq('ssc_test_ch01_q001', { answer: 'e' }), 'ssc_test_ch01').some((e) => e.includes('answer')));
  assert.ok(validateMcq(mcq('ssc_test_ch01_q001', { options: [{ key: 'a', bn: 'x' }, { key: 'a', bn: 'y' }] }), 'ssc_test_ch01').length);
  assert.ok(validateMcq(mcq('other_q1'), 'ssc_test_ch01').some((e) => e.includes('must start')));
});

test('board questions require board, year and source url', () => {
  const errs = validateMcq(mcq('ssc_test_ch01_q001', { qKind: 'board' }), 'ssc_test_ch01');
  assert.ok(errs.some((e) => e.includes('never invent')));
  assert.deepEqual(
    validateMcq(mcq('ssc_test_ch01_q001', { qKind: 'board', board: 'dhaka', year: 2023, source: { title: 'Board paper', url: 'https://x' } }), 'ssc_test_ch01'),
    [],
  );
});

test('creative question parts must add up', () => {
  const w = {
    id: 'ssc_test_ch01_w1', qType: 'creative', marks: 10, question: { bn: 'প্র' }, stimulus: { bn: 'উদ্দীপক' },
    parts: [{ label: 'ক', marks: 1, text: { bn: 'ক' } }, { label: 'খ', marks: 2, text: { bn: 'খ' } }], source: src,
  };
  assert.ok(validateWritten(w, 'ssc_test_ch01').some((e) => e.includes('add up')));
});

test('duplicate detection', () => {
  const a = mcq('ssc_test_ch01_q001');
  const b = { ...mcq('ssc_test_ch01_q002'), text: { bn: a.text.bn } };
  assert.equal(findDuplicates([a, b]).errors.length, 1);
});

test('only human-reviewed content is published; drafts go to the review queue', () => {
  const plan = buildPublishPlan([subject({
    mcq: { ssc_test_ch01: [mcq('ssc_test_ch01_q001'), mcq('ssc_test_ch01_q002', { review: { method: 'pending' } })] },
  })]);
  assert.deepEqual(plan.errors, []);
  const q1 = plan.writes.find((w) => w.path === 'questions/ssc_test_ch01_q001').data;
  const q2 = plan.writes.find((w) => w.path === 'questions/ssc_test_ch01_q002').data;
  assert.equal(q1.status, 'published');
  assert.equal(q2.status, 'pending_review');
  assert.equal(q2.verified, false);
  assert.ok(plan.writes.some((w) => w.path === 'import_queue/mcq_ssc_test_ch01_q002'));
  const bundle = plan.writes.find((w) => w.path === 'content_bundles/ssc_test_ch01').data;
  assert.deepEqual(bundle.mcq.map((q) => q.id), ['ssc_test_ch01_q001']);
  assert.equal(plan.stats.mcqPublished, 1);
});

test('exam-visibility answers never appear in client-readable docs', () => {
  const plan = buildPublishPlan([subject({ mcq: { ssc_test_ch01: [mcq('ssc_test_ch01_q001', { visibility: 'exam' })] } })]);
  const q = plan.writes.find((w) => w.path === 'questions/ssc_test_ch01_q001').data;
  assert.equal('correctOption' in q, false);
  assert.equal('explanation' in q, false);
  const bundle = plan.writes.find((w) => w.path === 'content_bundles/ssc_test_ch01').data;
  assert.equal(bundle.mcq.length, 0);
  const key = plan.writes.find((w) => w.path === 'answer_keys/ssc_test_ch01').data;
  assert.equal(key.ssc_test_ch01_q001.correctOption, 'b');
  const index = plan.writes.find((w) => w.path === 'question_index/ssc_test_ch01').data;
  assert.equal(index.items[0].v, 'x');
});

test('questions in an unapproved chapter are not published', () => {
  const s = subject({ mcq: { ssc_test_ch01: [mcq('ssc_test_ch01_q001')] } });
  s.chapters[0].review = { method: 'pending' };
  const plan = buildPublishPlan([s]);
  assert.equal(plan.writes.find((w) => w.path === 'questions/ssc_test_ch01_q001').data.status, 'pending_review');
  assert.equal(plan.writes.find((w) => w.path === 'chapters/ssc_test_ch01').data.status, 'pending_review');
});

test('unverified AI-drafted written answers are labelled ai_suggestion', () => {
  const w = { id: 'ssc_test_ch01_w1', qType: 'short', marks: 2, question: { bn: 'প্র' }, modelAnswer: { bn: 'উ' }, source: src, review: { method: 'pending' } };
  const plan = buildPublishPlan([subject({ written: { ssc_test_ch01: [w] } })]);
  const d = plan.writes.find((x) => x.path === 'written_questions/ssc_test_ch01_w1').data;
  assert.equal(d.answerSource, 'ai_suggestion');
  assert.equal(d.status, 'pending_review');
});

test('bundle version changes when content changes', () => {
  const v = (s) => buildPublishPlan([s]).writes.find((w) => w.path === 'chapters/ssc_test_ch01').data.bundleVersion;
  const a = v(subject({ mcq: { ssc_test_ch01: [mcq('ssc_test_ch01_q001')] } }));
  const b = v(subject({ mcq: { ssc_test_ch01: [mcq('ssc_test_ch01_q001', { answer: 'c' })] } }));
  assert.notEqual(a, b);
});

test('repository content is valid', () => {
  const plan = buildPublishPlan(loadRepoContent('content/subjects'));
  assert.deepEqual(plan.errors, []);
  assert.ok(plan.stats.mcq >= 20);
});

test('items removed from the repo are archived, others untouched', () => {
  const plan = buildPublishPlan([subject({ mcq: { ssc_test_ch01: [mcq('ssc_test_ch01_q001')] } })]);
  assert.ok(plan.writes.find((w) => w.path === 'questions/ssc_test_ch01_q001').data.contentOrigin === 'repo');
  const stale = staleDocs(
    { questions: ['ssc_test_ch01_q001', 'ssc_test_ch01_q999'], chapters: ['ssc_test_ch01', 'ssc_test_ch02'] },
    plan.writes,
  );
  assert.deepEqual(stale.sort(), ['chapters/ssc_test_ch02', 'questions/ssc_test_ch01_q999']);
});
