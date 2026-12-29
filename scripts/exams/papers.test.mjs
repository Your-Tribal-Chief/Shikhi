import { test } from 'node:test';
import assert from 'node:assert/strict';
import { buildPaper, dayOf, dayStart, schedule, weekOf, weekStartDay } from './papers.mjs';

test('Bangladesh day and Saturday-based week arithmetic', () => {
  const t = Date.parse('2026-12-29T00:00:00+06:00');
  const d = dayOf(t);
  assert.equal(dayStart(d), t);
  assert.equal(dayOf(t - 1), d - 1);
  assert.equal(new Date(dayStart(weekStartDay(weekOf(d))) + 6 * 3600e3).getUTCDay(), 6);
  assert.equal(weekOf(weekStartDay(weekOf(d))), weekOf(d));
  assert.equal(weekOf(weekStartDay(weekOf(d)) - 1), weekOf(d) - 1);
});

test('papers for all classes are complete and answers match the options', () => {
  for (const e of schedule(20000, 3)) {
    const p = buildPaper('secret', e.id, e);
    assert.ok(p.questions.length <= 25);
    for (const q of p.questions) {
      assert.equal(q.options.length, 4);
      assert.ok(q.options.some((o) => o.key === p.answers[q.slot]));
      assert.ok(!('answer' in q) && !('correctOption' in q));
    }
    assert.deepEqual(Object.keys(p.answers), p.questions.map((q) => q.slot));
  }
});

test('papers depend on the secret and are reproducible with it', () => {
  const e = { classLevel: 10, weekly: true };
  assert.deepEqual(buildPaper('k1', 'w1_c10', e), buildPaper('k1', 'w1_c10', e));
  assert.notDeepEqual(buildPaper('k1', 'w1_c10', e).questions, buildPaper('k2', 'w1_c10', e).questions);
});
