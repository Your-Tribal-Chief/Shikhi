import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { buildBank } from './build.mjs';
import { frac, gcd, lcm } from './core.mjs';
import { words } from './topics.mjs';

const bank = buildBank();
const all = Object.values(bank).flat().flatMap((s) => s.questions);
const digits = (s) => s.replace(/^−/, '-').replace(/[০-৯]/g, (d) => '০১২৩৪৫৬৭৮৯'.indexOf(d));
const correct = (q) => digits(q.options.find((o) => o.key === q.correctOption).bn);

test('every question is well formed', () => {
  const ids = new Set();
  for (const q of all) {
    assert.ok(!ids.has(q.id), q.id); ids.add(q.id);
    assert.equal(q.options.length, 4, q.id);
    assert.equal(new Set(q.options.map((o) => o.bn)).size, 4, `${q.id}: duplicate options`);
    assert.ok(q.options.some((o) => o.key === q.correctOption), q.id);
    for (const t of [q.text.bn, q.explanation.bn, ...q.options.map((o) => o.bn)]) {
      assert.ok(t.trim() && !/NaN|undefined|Infinity|\[object|null/.test(t), `${q.id}: ${t}`);
      assert.equal((t.match(/\$/g) ?? []).length % 2, 0, `${q.id}: unbalanced $ in ${t}`);
    }
  }
});

test('subjects exist in the curriculum and official chapters in the verified chapter list', () => {
  const subjects = new Set(JSON.parse(readFileSync('content/curriculum/subjects-2026.json', 'utf8')).subjects.map((s) => s.id));
  for (const s of Object.keys(bank)) assert.ok(subjects.has(s), s);
  const chapters = JSON.parse(readFileSync('content/subjects/ssc_physics/chapters.json', 'utf8')).chapters;
  for (const set of Object.values(bank).flat().filter((x) => x.official)) {
    assert.equal(chapters.find((c) => c.id === set.id)?.title.bn, set.title.bn, set.id);
  }
});

test('every class has at least two practice sets', () => {
  const subjects = JSON.parse(readFileSync('content/curriculum/subjects-2026.json', 'utf8')).subjects;
  for (let c = 1; c <= 12; c++) {
    const n = subjects.filter((s) => s.classLevels.includes(c) && !s.groups.length).reduce((t, s) => t + (bank[s.id]?.length ?? 0), 0);
    assert.ok(n >= 2, `class ${c}: ${n}`);
  }
});

// Second opinion: parse the printed question text and solve it again from scratch.
test('independent re-solve of printed arithmetic', () => {
  let solved = 0;
  for (const q of all) {
    const t = digits(q.text.bn), a = correct(q);
    let m;
    if ((m = t.match(/^(-?[\d.]+) ([+−×÷]) (-?[\d.]+) = কত\?$/))) {
      const [x, y] = [+m[1], +m[3]];
      const v = { '+': x + y, '−': x - y, '×': x * y, '÷': x / y }[m[2]];
      assert.ok(Math.abs(v - +a) < 1e-9, `${t} -> ${a}`); solved++;
    } else if ((m = t.match(/^(\d+)\/(\d+) ([+×]) (\d+)\/(\d+) = কত\?$/))) {
      const [n1, d1, n2, d2] = [m[1], m[2], m[4], m[5]].map(Number);
      assert.equal(a, m[3] === '+' ? frac(n1 * d2 + n2 * d1, d1 * d2) : frac(n1 * n2, d1 * d2)); solved++;
    } else if ((m = t.match(/^(\d+) ও (\d+) এর (গ|ল)\.সা\.গু\. কত\?$/))) {
      assert.equal(+a, (m[3] === 'গ' ? gcd : lcm)(+m[1], +m[2])); solved++;
    } else if ((m = t.match(/^\$(\d+)x ([+-]) (\d+) = (-?\d+)\$/))) {
      assert.equal(+a, (+m[4] - (m[2] === '+' ? 1 : -1) * +m[3]) / +m[1]); solved++;
    } else if ((m = t.match(/^\$\(([01]+)\)_2\$ এর দশমিক/))) { assert.equal(+a, parseInt(m[1], 2)); solved++;
    } else if ((m = t.match(/^\$\((\d+)\)_\{10\}\$ এর বাইনারি/))) { assert.equal(parseInt(a.match(/[01]+/)[0], 2), +m[1]); solved++;
    } else if ((m = t.match(/^(\d+) এর (\d+)% = কত\?$/))) { assert.equal(+a, (m[1] * m[2]) / 100); solved++; }
  }
  assert.ok(solved > 500, `only ${solved} re-solved`);
});

test('wrong options are really wrong for equivalent fractions', () => {
  const val = (x) => { const m = digits(x).match(/^(-?\d+)(?:\/(\d+))?$/); return m ? +m[1] / +(m[2] ?? 1) : null; };
  for (const q of all) {
    const v = q.options.map((o) => val(o.bn));
    if (v.some((x) => x === null)) continue;
    const c = val(q.options.find((o) => o.key === q.correctOption).bn);
    assert.equal(v.filter((x) => Math.abs(x - c) < 1e-12).length, 1, `${q.id}: ${q.text.bn}`);
  }
});

test('english number words', () => {
  assert.equal(words(21), 'twenty-one'); assert.equal(words(305), 'three hundred and five'); assert.equal(words(900), 'nine hundred');
});
