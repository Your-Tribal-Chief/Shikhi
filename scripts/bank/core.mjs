// Deterministic building blocks for the computed question bank.
// Every answer is calculated by code, and every generator also supplies an independent `check`
// (e.g. substituting the answer back), so correctness does not rest on a person or an AI.
const BN = '০১২৩৪৫৬৭৮৯';
export const bn = (v) => String(v).replace(/[0-9]/g, (d) => BN[+d]);

/** Small seeded PRNG (mulberry32) so the bank and exam papers are reproducible. */
export function rng(seedText) {
  let h = 1779033703 ^ seedText.length;
  for (let i = 0; i < seedText.length; i++) {
    h = Math.imul(h ^ seedText.charCodeAt(i), 3432918353);
    h = (h << 13) | (h >>> 19);
  }
  let a = h >>> 0;
  const next = () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  const int = (lo, hi) => lo + Math.floor(next() * (hi - lo + 1));
  const pick = (arr) => arr[int(0, arr.length - 1)];
  const shuffle = (arr) => {
    const out = [...arr];
    for (let i = out.length - 1; i > 0; i--) {
      const j = int(0, i);
      [out[i], out[j]] = [out[j], out[i]];
    }
    return out;
  };
  return { next, int, pick, shuffle };
}

export const gcd = (a, b) => (b ? gcd(b, a % b) : Math.abs(a));
export const lcm = (a, b) => Math.abs(a * b) / gcd(a, b);
/** Rounds away floating-point noise (max 4 decimals). */
export const r4 = (x) => Math.round(x * 1e4) / 1e4;
/** Reduced fraction as text, using the given digit formatter. */
export function frac(n, d, f = String) {
  if (d < 0) { n = -n; d = -d; }
  const g = gcd(n, d) || 1;
  return d / g === 1 ? f(n / g) : `${f(n / g)}/${f(d / g)}`;
}

/**
 * Numeric question. `wrong` lists typical mistakes; nearby values fill the remaining options.
 * opts: f = digit formatter, unit = suffix, step = spacing of filler values, min = lowest filler.
 */
export function num(R, text, answer, wrong, why, check, opts = {}) {
  const { f = bn, unit = '', step, min = 0, d = 'medium' } = opts;
  const ans = r4(answer);
  const st = step ?? (Number.isInteger(ans) ? Math.max(1, 10 ** Math.max(0, Math.floor(Math.log10(Math.abs(ans) || 1)) - 1)) : 0.5);
  const seen = new Set([ans]);
  const options = [];
  // Distractors never show more decimals than the answer needs (at least one).
  const places = 10 ** Math.max(1, (String(ans).split('.')[1] ?? '').length);
  const add = (v) => {
    const x = Math.round(v * places) / places;
    if (options.length < 3 && Number.isFinite(x) && x >= min && !seen.has(x)) { seen.add(x); options.push(x); }
  };
  wrong.forEach(add);
  for (let k = 1; options.length < 3 && k < 60; k++) add(ans + (R.next() < 0.5 ? -1 : 1) * k * st);
  const show = (v) => `${f(v)}${unit}`;
  return { text, answer: show(ans), wrong: options.map(show), why, check: Boolean(check), d };
}

/** Text question with explicit wrong options. */
export function txt(R, text, answer, wrong, why, check, d = 'medium') {
  const uniq = [...new Set(wrong.map(String))].filter((w) => w !== String(answer));
  return { text, answer: String(answer), wrong: R.shuffle(uniq).slice(0, 3), why, check: Boolean(check), d };
}

const KEYS = ['a', 'b', 'c', 'd'];

/** Generates `count` distinct questions from one generator; throws if any self-check fails. */
export function buildSet(id, gens, count, seed) {
  const R = rng(`${seed}:${id}`);
  const list = Array.isArray(gens) ? gens : [gens];
  const out = [];
  const seen = new Set();
  for (let tries = 0; out.length < count && tries < count * 80; tries++) {
    const q = list[tries % list.length](R);
    if (!q || q.wrong.length !== 3 || seen.has(q.text)) continue;
    if (!q.check) throw new Error(`${id}: self-check failed for "${q.text}" => ${q.answer}`);
    if (new Set([q.answer, ...q.wrong]).size !== 4) continue;
    seen.add(q.text);
    const opts = R.shuffle([q.answer, ...q.wrong]);
    out.push({
      id: `${id}_g${String(out.length + 1).padStart(3, '0')}`,
      text: { bn: q.text },
      options: opts.map((o, i) => ({ key: KEYS[i], bn: o })),
      correctOption: KEYS[opts.indexOf(q.answer)],
      explanation: { bn: q.why },
      difficulty: q.d,
    });
  }
  return out;
}
