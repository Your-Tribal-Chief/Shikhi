// Question generators by subject. Each entry: { subject, key, title, chapter?, gens }.
// `chapter` links a set to an official chapter that has been checked against the NCTB book;
// sets without it are practice topics and make no claim about NCTB chapter numbers.
import { bn, frac, gcd, lcm, num, r4, txt } from './core.mjs';

const id = (s) => String(s); // Latin digits
const near = (x, a, b) => Math.abs(x - a) < 1e-6 * Math.max(1, Math.abs(a)) || (b !== undefined && x === b);
const range = (a, b) => Array.from({ length: b - a + 1 }, (_, i) => a + i);
const NAMES = ['রিনার', 'করিমের', 'মিতুর', 'রাফির', 'সুমির', 'তানভীরের', 'নাফিসার', 'আরিফের']; // possessive forms
const THINGS = ['আম', 'কলম', 'মার্বেল', 'বই', 'লিচু', 'চকলেট', 'পেনসিল'];

// ---------- primary arithmetic ----------
const add = (lo, hi) => (R) => { const a = R.int(lo, hi), b = R.int(lo, hi), s = a + b;
  return num(R, `${bn(a)} + ${bn(b)} = কত?`, s, [s + 10, s - 1, s + 1], `${bn(a)} ও ${bn(b)} যোগ করলে ${bn(s)}।`, s - b === a, { d: 'easy' }); };
const sub = (lo, hi) => (R) => { let a = R.int(lo, hi), b = R.int(lo, hi); if (a < b) [a, b] = [b, a]; if (a === b) return null; const s = a - b;
  return num(R, `${bn(a)} − ${bn(b)} = কত?`, s, [a + b, s + 1, s + 10], `${bn(a)} থেকে ${bn(b)} বাদ দিলে ${bn(s)}।`, s + b === a, { d: 'easy' }); };
const mul = (a1, a2, b1, b2) => (R) => { const a = R.int(a1, a2), b = R.int(b1, b2), s = a * b;
  return num(R, `${bn(a)} × ${bn(b)} = কত?`, s, [s + a, s - b, a + b], `${bn(a)} কে ${bn(b)} দিয়ে গুণ করলে ${bn(s)}।`, s / b === a, { d: 'easy' }); };
const div = (q1, q2, b1, b2) => (R) => { const q = R.int(q1, q2), b = R.int(b1, b2), a = q * b;
  return num(R, `${bn(a)} ÷ ${bn(b)} = কত?`, q, [q + 1, q - 1, q + b], `${bn(b)} × ${bn(q)} = ${bn(a)}, তাই ভাগফল ${bn(q)}।`, a % b === 0 && q * b === a); };
const remainder = (R) => { const b = R.int(3, 12), q = R.int(5, 40), r = R.int(1, b - 1), a = b * q + r;
  return num(R, `${bn(a)} কে ${bn(b)} দিয়ে ভাগ করলে ভাগশেষ কত?`, r, [r + 1, r - 1, b], `${bn(b)} × ${bn(q)} = ${bn(b * q)}; ${bn(a)} − ${bn(b * q)} = ${bn(r)}।`, a % b === r, { step: 1 }); };
const missing = (hi) => (R) => { const a = R.int(1, hi), b = R.int(1, hi);
  return num(R, `${bn(a)} + ☐ = ${bn(a + b)}; খালি ঘরে কোন সংখ্যা বসবে?`, b, [a + a + b, b + 1, b - 1], `${bn(a + b)} − ${bn(a)} = ${bn(b)}।`, a + b - a === b, { step: 1 }); };
const extreme = (lo, hi) => (R) => { const xs = new Set(); while (xs.size < 4) xs.add(R.int(lo, hi)); const v = [...xs], big = R.next() < 0.5, ans = big ? Math.max(...v) : Math.min(...v);
  return txt(R, `${v.map(bn).join(', ')} — এদের মধ্যে সবচেয়ে ${big ? 'বড়' : 'ছোট'} সংখ্যা কোনটি?`, bn(ans), v.filter((x) => x !== ans).map(bn), `সংখ্যাগুলো ছোট থেকে বড় সাজালে: ${[...v].sort((a, b) => a - b).map(bn).join(', ')}।`, v.every((x) => (big ? x <= ans : x >= ans)), 'easy'); };
const pattern = (maxStep) => (R) => { const s = R.int(1, 20), k = R.int(2, maxStep), v = range(0, 3).map((i) => s + i * k);
  return num(R, `${v.map(bn).join(', ')}, … পরের সংখ্যাটি কত?`, s + 4 * k, [s + 4 * k + 1, s + 5 * k, s + 4 * k - 1], `প্রতিবার ${bn(k)} করে বাড়ছে, তাই ${bn(v[3])} + ${bn(k)} = ${bn(s + 4 * k)}।`, s + 4 * k - v[3] === v[1] - v[0], { step: 1 }); };
const PLACES = ['একক', 'দশক', 'শতক', 'হাজার', 'অযুত', 'লক্ষ'];
const placeValue = (digits) => (R) => { const ds = R.shuffle(range(1, 9)).slice(0, digits), n = +ds.join(''), i = R.int(0, digits - 1), p = digits - 1 - i, v = ds[i] * 10 ** p;
  return txt(R, `${bn(n)} সংখ্যাটিতে ${bn(ds[i])} এর স্থানীয় মান কত?`, bn(v), [0, 1, 2, 3, 4, 5].filter((k) => k !== p).slice(0, 4).map((k) => bn(ds[i] * 10 ** k)), `${bn(ds[i])} আছে ${PLACES[p]}ের ঘরে, তাই স্থানীয় মান ${bn(v)}।`, Math.floor(n / 10 ** p) % 10 === ds[i]); };
const wordAdd = (hi) => (R) => { const n = R.pick(NAMES), t = R.pick(THINGS), a = R.int(3, hi), b = R.int(2, hi);
  return num(R, `${n} কাছে ${bn(a)}টি ${t} ছিল। সে আরও ${bn(b)}টি ${t} পেল। এখন তার কাছে মোট কয়টি ${t} আছে?`, a + b, [Math.abs(a - b), a + b + 1, a + b - 1], `মোট = ${bn(a)} + ${bn(b)} = ${bn(a + b)}টি।`, a + b - b === a, { unit: 'টি', step: 1 }); };
const wordSub = (hi) => (R) => { const n = R.pick(NAMES), t = R.pick(THINGS), a = R.int(8, hi), b = R.int(2, a - 1);
  return num(R, `${n} কাছে ${bn(a)}টি ${t} ছিল। সে ${bn(b)}টি বন্ধুকে দিল। তার কাছে কয়টি রইল?`, a - b, [a + b, a - b + 1, a - b - 1], `বাকি = ${bn(a)} − ${bn(b)} = ${bn(a - b)}টি।`, a - b + b === a, { unit: 'টি', step: 1 }); };
const unitary = (R) => { const p = R.int(5, 60), a = R.int(3, 9), b = R.int(10, 25), t = R.pick(['কলমের', 'খাতার', 'পেনসিলের', 'ডিমের']);
  return num(R, `${bn(a)}টি ${t} দাম ${bn(a * p)} টাকা হলে ${bn(b)}টির দাম কত?`, b * p, [a * p + b, (b - a) * p, (b + 1) * p], `১টির দাম ${bn(a * p)} ÷ ${bn(a)} = ${bn(p)} টাকা; ${bn(b)}টির দাম ${bn(p)} × ${bn(b)} = ${bn(b * p)} টাকা।`, near((b * p) / b, (a * p) / a), { unit: ' টাকা' }); };
const evenOdd = (R) => { const even = R.next() < 0.5, k = R.int(5, 480) * 2 + (even ? 0 : 1), w = new Set(); while (w.size < 3) w.add(R.int(5, 480) * 2 + (even ? 1 : 0));
  const all = R.shuffle([k, ...w]);
  return txt(R, `${all.map(bn).join(', ')} — এদের মধ্যে ${even ? 'জোড়' : 'বিজোড়'} সংখ্যা কোনটি?`, bn(k), [...w].map(bn), `${bn(k)} এর এককের অঙ্ক ${bn(k % 10)}, তাই এটি ${even ? 'জোড়' : 'বিজোড়'}।`, all.filter((x) => (x % 2 === 0) === even).length === 1, 'easy'); };
const fracAdd = (R) => { const d = R.int(5, 15), a = R.int(1, d - 3), b = R.int(1, d - a - 1);
  return txt(R, `${bn(a)}/${bn(d)} + ${bn(b)}/${bn(d)} = কত?`, frac(a + b, d, bn), [frac(a + b, 2 * d, bn), frac(a + b + 1, d, bn), frac(Math.abs(a - b) || 2 * a, d + 1, bn), frac(a * b, d + 2, bn)], `হর একই, তাই লব যোগ হবে: ${bn(a + b)}/${bn(d)}${gcd(a + b, d) > 1 ? ` = ${frac(a + b, d, bn)}` : ''}।`, near(a / d + b / d, (a + b) / d)); };
const fracAdd2 = (R) => { const a = R.int(1, 5), b = R.int(2, 8), c = R.int(1, 5), d = R.int(2, 8); if (b === d) return null; const n = a * d + c * b, m = b * d;
  return txt(R, `${bn(a)}/${bn(b)} + ${bn(c)}/${bn(d)} = কত?`, frac(n, m, bn), [frac(a + c, b + d, bn), frac(a + c, m, bn), frac(n + 1, m, bn), frac(a * c, m, bn)], `সমহর করলে (${bn(a * d)} + ${bn(c * b)})/${bn(m)} = ${frac(n, m, bn)}।`, near(a / b + c / d, n / m), 'hard'); };
const fracMul = (R) => { const a = R.int(1, 7), b = R.int(2, 9), c = R.int(1, 7), d = R.int(2, 9);
  return txt(R, `${bn(a)}/${bn(b)} × ${bn(c)}/${bn(d)} = কত?`, frac(a * c, b * d, bn), [frac(a * d, b * c, bn), frac(a + c, b + d, bn), frac(a * c + 1, b * d, bn), frac(a * c, b + d, bn)], `লব × লব, হর × হর: ${bn(a * c)}/${bn(b * d)}${gcd(a * c, b * d) > 1 ? ` = ${frac(a * c, b * d, bn)}` : ''}।`, near((a / b) * (c / d), (a * c) / (b * d))); };
const decimal = (R) => { const a = R.int(11, 999) / 10, b = R.int(101, 999) / 100, s = r4(a + b);
  return num(R, `${bn(a)} + ${bn(b)} = কত?`, s, [s + 0.1, s - 1, s + 0.01], `দশমিক বিন্দু বরাবর সাজিয়ে যোগ করলে ${bn(s)}।`, near(s - b, a), { step: 0.1 }); };
const decimalMul = (R) => { const a = R.int(2, 99) / 10, b = R.int(2, 9), s = r4(a * b);
  return num(R, `${bn(a)} × ${bn(b)} = কত?`, s, [s * 10, s / 10, s + 0.1], `${bn(a * 10)} × ${bn(b)} = ${bn(r4(a * 10 * b))}; এক ঘর আগে দশমিক দিলে ${bn(s)}।`, near(s / b, a), { step: 0.2 }); };
const gcdQ = (R) => { const g = R.int(2, 15), a = R.int(2, 9), b = R.int(2, 9); if (a === b || gcd(a, b) !== 1) return null; const x = g * a, y = g * b;
  return num(R, `${bn(x)} ও ${bn(y)} এর গ.সা.গু. কত?`, g, [lcm(x, y), g * 2, Math.abs(x - y)], `${bn(x)} = ${bn(g)} × ${bn(a)}, ${bn(y)} = ${bn(g)} × ${bn(b)}; সবচেয়ে বড় সাধারণ গুণনীয়ক ${bn(g)}।`, x % g === 0 && y % g === 0 && gcd(x, y) === g, { step: 1, min: 1 }); };
const lcmQ = (R) => { const x = R.int(4, 24), y = R.int(4, 24); if (x === y) return null; const l = lcm(x, y);
  return num(R, `${bn(x)} ও ${bn(y)} এর ল.সা.গু. কত?`, l, [x * y, gcd(x, y), l * 2, l + x], `${bn(l)} হলো ${bn(x)} ও ${bn(y)} উভয় দিয়ে বিভাজ্য ক্ষুদ্রতম সংখ্যা।`, l % x === 0 && l % y === 0 && l * gcd(x, y) === x * y, { min: 1 }); };
const average = (n) => (R) => { const avg = R.int(10, 80), v = range(1, n - 1).map(() => avg + R.int(-9, 9)), last = avg * n - v.reduce((a, b) => a + b, 0); if (last < 1) return null; const all = [...v, last];
  return num(R, `${all.map(bn).join(', ')} — সংখ্যাগুলোর গড় কত?`, avg, [avg * n, avg + 1, avg - 2], `যোগফল ${bn(avg * n)}, সংখ্যা ${bn(n)}টি; গড় = ${bn(avg * n)} ÷ ${bn(n)} = ${bn(avg)}।`, all.reduce((a, b) => a + b, 0) / n === avg, { step: 1 }); };
const percentOf = (R) => { const p = R.pick([5, 10, 15, 20, 25, 30, 40, 50, 75]), n = R.int(2, 40) * 20, s = (p * n) / 100;
  return num(R, `${bn(n)} এর ${bn(p)}% = কত?`, s, [n - s, s * 2, s + p], `${bn(n)} × ${bn(p)}/১০০ = ${bn(s)}।`, near((s / n) * 100, p)); };
const profit = (R) => { const c = R.int(2, 40) * 50, p = R.pick([5, 8, 10, 12, 15, 20, 25]), loss = R.next() < 0.4, s = c + ((loss ? -1 : 1) * c * p) / 100;
  return num(R, `একটি জিনিস ${bn(c)} টাকায় কিনে ${bn(p)}% ${loss ? 'ক্ষতিতে' : 'লাভে'} বিক্রি করা হলো। বিক্রয়মূল্য কত?`, s, [c + ((loss ? 1 : -1) * c * p) / 100, (c * p) / 100, c + (loss ? -p : p)], `${loss ? 'ক্ষতি' : 'লাভ'} = ${bn(c)} × ${bn(p)}/১০০ = ${bn((c * p) / 100)} টাকা; বিক্রয়মূল্য ${bn(s)} টাকা।`, near((Math.abs(s - c) / c) * 100, p), { unit: ' টাকা' }); };
const interest = (f = bn) => (R) => { const P = R.int(5, 80) * 100, r = R.int(4, 12), n = R.int(2, 6), I = (P * r * n) / 100;
  return num(R, `বার্ষিক ${f(r)}% সরল মুনাফায় ${f(P)} টাকার ${f(n)} বছরের মুনাফা কত?`, I, [P + I, I / n, (P * r) / 10], `মুনাফা = Pnr = ${f(P)} × ${f(n)} × ${f(r)}/${f(100)} = ${f(I)} টাকা।`, near((I * 100) / (P * n), r), { unit: ' টাকা', f }); };
const compound = (f = bn) => (R) => { const P = R.int(1, 20) * 1000, r = R.pick([5, 10, 20]), n = 2, A = r4(P * (1 + r / 100) ** n);
  return num(R, `বার্ষিক ${f(r)}% চক্রবৃদ্ধি মুনাফায় ${f(P)} টাকার ${f(n)} বছরের সবৃদ্ধিমূল কত?`, A, [P + (P * r * n) / 100, A - P, P + (P * r) / 100], `A = P(1 + r)ⁿ = ${f(P)} × (${f(r4(1 + r / 100))})² = ${f(A)} টাকা।`, near(A, (P + (P * r) / 100) * (1 + r / 100)), { unit: ' টাকা', f, d: 'hard' }); };
const rect = (f = bn) => (R) => { const a = R.int(4, 30), b = R.int(3, 25), per = R.next() < 0.5, s = per ? 2 * (a + b) : a * b; if (a === b) return null;
  return num(R, `একটি আয়তক্ষেত্রের দৈর্ঘ্য ${f(Math.max(a, b))} মিটার ও প্রস্থ ${f(Math.min(a, b))} মিটার। এর ${per ? 'পরিসীমা' : 'ক্ষেত্রফল'} কত?`, s, [per ? a * b : 2 * (a + b), a + b, s + a], per ? `পরিসীমা = ২ × (দৈর্ঘ্য + প্রস্থ) = ${f(s)} মিটার।` : `ক্ষেত্রফল = দৈর্ঘ্য × প্রস্থ = ${f(s)} বর্গমিটার।`, per ? s / 2 - a === b : s / a === b, { unit: per ? ' মিটার' : ' বর্গমিটার', f }); };
const triArea = (f = bn) => (R) => { const b = R.int(2, 20) * 2, h = R.int(3, 25), s = (b * h) / 2;
  return num(R, `একটি ত্রিভুজের ভূমি ${f(b)} সেমি ও উচ্চতা ${f(h)} সেমি। ক্ষেত্রফল কত?`, s, [b * h, b + h, s + b], `ক্ষেত্রফল = ½ × ভূমি × উচ্চতা = ½ × ${f(b)} × ${f(h)} = ${f(s)} বর্গসেমি।`, near((2 * s) / b, h), { unit: ' বর্গসেমি', f }); };
const triAngle = (f = bn) => (R) => { const a = R.int(25, 95), b = R.int(25, 150 - a), c = 180 - a - b;
  return num(R, `একটি ত্রিভুজের দুটি কোণ ${f(a)}° ও ${f(b)}°। তৃতীয় কোণটি কত?`, c, [360 - a - b, a + b, 90 - Math.min(a, 80)], `ত্রিভুজের তিন কোণের সমষ্টি ${f(180)}°; ${f(180)}° − ${f(a)}° − ${f(b)}° = ${f(c)}°।`, a + b + c === 180, { unit: '°', f, step: 5 }); };
const units = (R) => { const [a, b, k, lo, hi] = R.pick([['কিলোমিটার', 'মিটার', 1000, 2, 60], ['মিটার', 'সেন্টিমিটার', 100, 2, 90], ['কিলোগ্রাম', 'গ্রাম', 1000, 2, 60], ['লিটার', 'মিলিলিটার', 1000, 2, 60], ['ঘণ্টা', 'মিনিট', 60, 2, 24], ['মিনিট', 'সেকেন্ড', 60, 2, 50], ['সপ্তাহ', 'দিন', 7, 2, 40]]), n = R.int(lo, hi);
  return num(R, `${bn(n)} ${a} = কত ${b}?`, n * k, [n * k * 10, n * k + k, k === 1000 ? n * 100 : n * 100 + 10], `১ ${a} = ${bn(k)} ${b}, তাই ${bn(n)} × ${bn(k)} = ${bn(n * k)} ${b}।`, (n * k) / n === k, { unit: ` ${b}` }); };
const money = (R) => { const note = R.pick([50, 100, 200, 500]), c = R.int(5, note - 5), t = R.pick(THINGS);
  return num(R, `${bn(c)} টাকার ${t} কিনে দোকানদারকে ${bn(note)} টাকার নোট দিলে কত টাকা ফেরত পাবে?`, note - c, [note + c, note - c + 10, note - c - 1], `ফেরত = ${bn(note)} − ${bn(c)} = ${bn(note - c)} টাকা।`, note - c + c === note, { unit: ' টাকা' }); };

// ---------- junior secondary ----------
const s = (n) => (n < 0 ? `(−${bn(-n)})` : bn(n));
const sg = (n) => (n < 0 ? `−${bn(-n)}` : bn(n));
const intOps = (R) => { const a = R.int(-20, 20) || 3, b = R.int(-20, 20) || -4, op = R.pick(['+', '−', '×']), v = op === '+' ? a + b : op === '−' ? a - b : a * b;
  return num(R, `${s(a)} ${op} ${s(b)} = কত?`, v, [-v, a + Math.abs(b), Math.abs(a) + Math.abs(b)], `চিহ্নের নিয়ম মেনে হিসাব করলে ${sg(v)}।`, op === '+' ? v - b === a : op === '−' ? v + b === a : v / b === a, { f: sg, min: -1000, step: 1 }); };
const ratioShare = (R) => { const a = R.int(1, 7), b = R.int(1, 7), k = R.int(5, 60); if (gcd(a, b) !== 1 || a === b) return null; const t = (a + b) * k, big = Math.max(a, b) * k;
  return num(R, `${bn(t)} টাকা ${bn(a)} : ${bn(b)} অনুপাতে ভাগ করলে বড় অংশটি কত টাকা?`, big, [Math.min(a, b) * k, t / 2, big + k], `মোট ভাগ ${bn(a + b)}; এক ভাগ = ${bn(k)} টাকা; বড় অংশ = ${bn(Math.max(a, b))} × ${bn(k)} = ${bn(big)} টাকা।`, big + Math.min(a, b) * k === t, { unit: ' টাকা' }); };
const linEq = (R) => { const a = R.int(2, 9), x = R.int(-9, 12), b = R.int(1, 20), neg = R.next() < 0.4, c = a * x + (neg ? -b : b);
  return num(R, `$${a}x ${neg ? '-' : '+'} ${b} = ${c}$ হলে $x$ এর মান কত?`, x, [c + b, -x, x + 1, x - 1], `$${a}x = ${c} ${neg ? '+' : '-'} ${b} = ${a * x}$, তাই $x = ${x}$।`, a * x + (neg ? -b : b) === c, { f: id, min: -999, step: 1 }); };
const evalExpr = (R) => { const a = R.int(2, 6), x = R.int(2, 6), y = R.int(1, 8), v = a * x * x + y * x;
  return num(R, `$x = ${x}$ হলে $${a}x^2 + ${y}x$ এর মান কত?`, v, [(a * x) ** 2 + y * x, a * 2 * x + y * x, v + x], `$${a} \\times ${x * x} + ${y} \\times ${x} = ${a * x * x} + ${y * x} = ${v}$`, near(v / x, a * x + y), { f: id }); };
const power = (R) => { const b = R.int(2, 9), m = R.int(2, 5), n = R.int(1, 4), op = R.pick(['×', '÷', '^']); if (op === '÷' && m <= n) return null; const e = op === '×' ? m + n : op === '÷' ? m - n : m * n;
  const show = (k) => `$${b}^{${k}}$`;
  return txt(R, op === '^' ? `$(${b}^{${m}})^{${n}}$ = কত?` : `$${b}^{${m}} ${op === '×' ? '\\times' : '\\div'} ${b}^{${n}}$ = কত?`, show(e), [m + n, Math.abs(m - n), m * n, e + 1, e + 2].filter((k) => k !== e).map(show), op === '×' ? `একই ভিত্তির গুণে সূচক যোগ হয়: ${m} + ${n} = ${e}।` : op === '÷' ? `একই ভিত্তির ভাগে সূচক বিয়োগ হয়: ${m} − ${n} = ${e}।` : `ঘাতের ঘাতে সূচক গুণ হয়: ${m} × ${n} = ${e}।`, near(op === '×' ? b ** m * b ** n : op === '÷' ? b ** m / b ** n : (b ** m) ** n, b ** e)); };
const sqrtQ = (R) => { const n = R.int(11, 60);
  return num(R, `${bn(n * n)} এর বর্গমূল কত?`, n, [n + 1, n - 1, n + 10], `${bn(n)} × ${bn(n)} = ${bn(n * n)}।`, Math.sqrt(n * n) === n, { step: 1 }); };
const poly2 = (sum, prod) => `x^2 ${sum < 0 ? '-' : '+'} ${Math.abs(sum) === 1 ? '' : Math.abs(sum)}x ${prod < 0 ? '-' : '+'} ${Math.abs(prod)}`;
const fac = (a) => `(x ${a < 0 ? '-' : '+'} ${Math.abs(a)})`;
const expand = (R) => { const a = R.int(-9, 9), b = R.int(-9, 9); if (!a || !b || a + b === 0) return null; const e = (p, q) => `$${poly2(p, q)}$`;
  return txt(R, `$${fac(a)}${fac(b)}$ এর গুণফল কোনটি?`, e(a + b, a * b), [e(a + b, -a * b), e(-(a + b), a * b), e(a + b + 1, a * b), e(a + b, a * b + 1)], `$(x+a)(x+b) = x^2 + (a+b)x + ab$; এখানে $a+b = ${a + b}$, $ab = ${a * b}$।`, [1, 2, 7].every((x) => (x + a) * (x + b) === x * x + (a + b) * x + a * b)); };
const factor = (R) => { const a = R.int(-9, 9), b = R.int(-9, 9); if (!a || !b || a + b === 0 || a === b) return null; const w = (p, q) => `$${[p, q].sort((m, n) => m - n).map(fac).join('')}$`;
  return txt(R, `$${poly2(a + b, a * b)}$ এর উৎপাদকে বিশ্লেষণ কোনটি?`, w(a, b), [w(-a, -b), w(-a, b), w(a, -b), w(a + 1, b)], `এমন দুটি সংখ্যা চাই যাদের যোগফল ${a + b} ও গুণফল ${a * b}: ${a} ও ${b}।`, [1, 3, 5].every((x) => (x + a) * (x + b) === x * x + (a + b) * x + a * b), 'hard'); };
const simul = (R) => { const x = R.int(1, 12), y = R.int(1, 12); if (x === y) return null; const p = x + y, q = x - y;
  return txt(R, `$x + y = ${p}$ এবং $x - y = ${q}$ হলে $(x, y)$ কত?`, `$(${x}, ${y})$`, [`$(${y}, ${x})$`, `$(${x + 1}, ${y - 1})$`, `$(${x}, ${y + 1})$`, `$(${p}, ${q})$`], `দুই সমীকরণ যোগ করলে $2x = ${2 * x}$, তাই $x = ${x}$, $y = ${y}$।`, x + y === p && x - y === q); };
const TRIPLES = [[3, 4, 5], [5, 12, 13], [8, 15, 17], [7, 24, 25], [20, 21, 29], [9, 40, 41]];
const pyth = (R) => { const [a, b, c] = R.pick(TRIPLES), k = R.int(1, 5), hyp = R.next() < 0.6;
  return hyp ? num(R, `সমকোণী ত্রিভুজের সমকোণ সংলগ্ন দুই বাহু ${bn(a * k)} সেমি ও ${bn(b * k)} সেমি। অতিভুজ কত?`, c * k, [(a + b) * k, (b - a) * k, c * k + 1], `অতিভুজ² = ${bn((a * k) ** 2)} + ${bn((b * k) ** 2)} = ${bn((c * k) ** 2)}; অতিভুজ = ${bn(c * k)} সেমি।`, near(Math.hypot(a * k, b * k), c * k), { unit: ' সেমি', step: 1 })
    : num(R, `সমকোণী ত্রিভুজের অতিভুজ ${bn(c * k)} সেমি ও এক বাহু ${bn(b * k)} সেমি। অপর বাহু কত?`, a * k, [(c - b) * k, (c + b) * k, a * k + 1], `অপর বাহু² = ${bn((c * k) ** 2)} − ${bn((b * k) ** 2)} = ${bn((a * k) ** 2)}; বাহু = ${bn(a * k)} সেমি।`, near(Math.hypot(a * k, b * k), c * k), { unit: ' সেমি', step: 1, d: 'hard' }); };
const circle = (R) => { const k = R.int(1, 8), r = 7 * k, area = R.next() < 0.5, v = area ? 22 * 7 * k * k : 44 * k;
  return num(R, `একটি বৃত্তের ব্যাসার্ধ ${bn(r)} সেমি। এর ${area ? 'ক্ষেত্রফল' : 'পরিধি'} কত? (π = ২২/৭)`, v, [area ? 44 * k : 22 * 7 * k * k, v / 2, v * 2], area ? `πr² = ২২/৭ × ${bn(r * r)} = ${bn(v)} বর্গসেমি।` : `2πr = ২ × ২২/৭ × ${bn(r)} = ${bn(v)} সেমি।`, near(area ? (22 / 7) * r * r : 2 * (22 / 7) * r, v), { unit: area ? ' বর্গসেমি' : ' সেমি' }); };
const median = (R) => { const n = R.pick([5, 7]), v = new Set(); while (v.size < n) v.add(R.int(10, 95)); const a = [...v], o = [...a].sort((x, y) => x - y), m = o[(n - 1) / 2];
  return num(R, `${a.map(bn).join(', ')} — উপাত্তগুলোর মধ্যক কত?`, m, [o[0], o[n - 1], o[(n + 1) / 2], a[(n - 1) / 2]], `মানের ক্রমে সাজালে ${o.map(bn).join(', ')}; মাঝের মান ${bn(m)}।`, o.filter((x) => x < m).length === o.filter((x) => x > m).length, { step: 1 }); };
const mode = (R) => { const v = new Set(); while (v.size < 4) v.add(R.int(5, 60)); const [m, a, b, c] = [...v], list = R.shuffle([m, m, m, a, a, b, c]);
  return txt(R, `${list.map(bn).join(', ')} — উপাত্তগুলোর প্রচুরক কত?`, bn(m), [a, b, c].map(bn), `${bn(m)} সবচেয়ে বেশি বার (৩ বার) আছে।`, list.filter((x) => x === m).length === 3, 'easy'); };

// ---------- SSC mathematics ----------
const setUnion = (R) => { const i = R.int(2, 12), a = i + R.int(3, 25), b = i + R.int(3, 25), u = a + b - i;
  return num(R, `$n(A) = ${a}$, $n(B) = ${b}$, $n(A \\cap B) = ${i}$ হলে $n(A \\cup B)$ কত?`, u, [a + b, a + b + i, u - i], `$n(A \\cup B) = ${a} + ${b} - ${i} = ${u}$`, a - i + (b - i) + i === u, { f: id, step: 1 }); };
const subsets = (R) => { const n = R.int(2, 8);
  return num(R, `একটি সেটের উপাদান সংখ্যা ${n} হলে এর উপসেট কয়টি?`, 2 ** n, [2 * n, 2 ** n - 1, n * n, 2 ** (n - 1)], `উপসেট সংখ্যা $2^n = 2^{${n}} = ${2 ** n}$`, Math.log2(2 ** n) === n, { f: id, unit: 'টি', min: 1 }); };
const aPlusB = (R) => { const x = R.int(1, 9), y = R.int(1, 9), p = x + y, q = x * y, m = R.pick([2, 3]), v = x ** m + y ** m;
  return num(R, `$a + b = ${p}$ এবং $ab = ${q}$ হলে $a^${m} + b^${m}$ এর মান কত?`, v, [p ** m, p ** m + 2 * q, p ** m - q, p ** m - 3 * q], m === 2 ? `$(a+b)^2 - 2ab = ${p * p} - ${2 * q} = ${v}$` : `$(a+b)^3 - 3ab(a+b) = ${p ** 3} - ${3 * q * p} = ${v}$`, m === 2 ? p * p - 2 * q === v : p ** 3 - 3 * q * p === v, { f: id }); };
const logQ = (R) => { const b = R.int(2, 7), n = R.int(2, b < 4 ? 6 : 4);
  return num(R, `$\\log_{${b}} ${b ** n}$ এর মান কত?`, n, [n + 1, n - 1, b, b * n], `$${b}^{${n}} = ${b ** n}$, তাই মান ${n}।`, near(Math.log(b ** n) / Math.log(b), n), { f: id, step: 1 }); };
const expEq = (R) => { const b = R.int(2, 5), k = R.int(1, 5), n = R.int(k + 1, k + 4); if (b ** n > 5000) return null;
  return num(R, `$${b}^{x + ${k}} = ${b ** n}$ হলে $x$ এর মান কত?`, n - k, [n, n + k, n - k + 1], `$${b ** n} = ${b}^{${n}}$, তাই $x + ${k} = ${n}$ এবং $x = ${n - k}$।`, b ** (n - k + k) === b ** n, { f: id, step: 1 }); };
const TRIG = [['\\sin', 0, '0'], ['\\sin', 30, '1/2'], ['\\sin', 45, '1/√2'], ['\\sin', 60, '√3/2'], ['\\sin', 90, '1'], ['\\cos', 0, '1'], ['\\cos', 30, '√3/2'], ['\\cos', 45, '1/√2'], ['\\cos', 60, '1/2'], ['\\cos', 90, '0'], ['\\tan', 0, '0'], ['\\tan', 30, '1/√3'], ['\\tan', 45, '1'], ['\\tan', 60, '√3']];
const trigNum = { 0: 0, '1/2': 0.5, '1/√2': Math.SQRT1_2, '√3/2': Math.sqrt(3) / 2, 1: 1, '1/√3': 1 / Math.sqrt(3), '√3': Math.sqrt(3) };
const trigVal = (R) => { const [f, a, v] = R.pick(TRIG), fn = { '\\sin': Math.sin, '\\cos': Math.cos, '\\tan': Math.tan }[f];
  return txt(R, `$${f} ${a}^\\circ$ এর মান কত?`, v, Object.keys(trigNum), `আদর্শ কোণের ত্রিকোণমিতিক মান: $${f} ${a}^\\circ$ = ${v}।`, Math.abs(fn((a * Math.PI) / 180) - trigNum[v]) < 1e-9, 'easy'); };
const trigTriangle = (R) => { const [a, b, c] = R.pick(TRIPLES), [f, n, d] = R.pick([['\\sin', a, c], ['\\cos', b, c], ['\\tan', a, b]]);
  const given = f === '\\tan' ? ['\\sin', `${a}/${c}`] : ['\\tan', `${a}/${b}`], g = f === '\\sin' ? ['\\cos', `${b}/${c}`] : given;
  return txt(R, `θ সূক্ষ্মকোণ এবং $${g[0]} θ$ = ${g[1]} হলে $${f} θ$ এর মান কত?`, `${n}/${d}`, [`${a}/${b}`, `${b}/${a}`, `${b}/${c}`, `${a}/${c}`, `${c}/${b}`], `বিপরীত ${a}, সন্নিহিত ${b}, অতিভুজ ${c} (${a}² + ${b}² = ${c}²); তাই $${f} θ$ = ${n}/${d}।`, a * a + b * b === c * c, 'hard'); };
const apTerm = (R) => { const a = R.int(1, 15), d = R.int(2, 9), n = R.int(8, 30), v = a + (n - 1) * d;
  return num(R, `${a}, ${a + d}, ${a + 2 * d}, … ধারাটির ${n}তম পদ কত?`, v, [a + n * d, n * d, v - d], `$a + (n-1)d = ${a} + ${n - 1} \\times ${d} = ${v}$`, (v - a) / d + 1 === n, { f: id }); };
const apSum = (R) => { const a = R.int(1, 10), d = R.int(1, 6), n = R.int(5, 20), v = (n * (2 * a + (n - 1) * d)) / 2;
  return num(R, `${a} + ${a + d} + ${a + 2 * d} + … ধারাটির প্রথম ${n}টি পদের সমষ্টি কত?`, v, [v + a, n * (2 * a + (n - 1) * d), v - d * n], `$\\frac{n}{2}\\{2a + (n-1)d\\} = \\frac{${n}}{2}(${2 * a} + ${(n - 1) * d}) = ${v}$`, range(0, n - 1).reduce((t, i) => t + a + i * d, 0) === v, { f: id, d: 'hard' }); };
const gpTerm = (R) => { const a = R.int(1, 5), r = R.int(2, 4), n = R.int(4, 7), v = a * r ** (n - 1);
  return num(R, `${a}, ${a * r}, ${a * r * r}, … গুণোত্তর ধারার ${n}ষ্ঠ/তম পদ কত?`.replace('ষ্ঠ/তম', 'তম'), v, [v * r, v / r, a + (n - 1) * r], `$ar^{n-1} = ${a} \\times ${r}^{${n - 1}} = ${v}$`, near(v / r ** (n - 1), a), { f: id }); };
const slope = (R) => { const x1 = R.int(-6, 6), y1 = R.int(-6, 6), dx = R.int(1, 5), m = R.int(-5, 5); if (!m) return null; const x2 = x1 + dx, y2 = y1 + m * dx;
  return num(R, `(${x1}, ${y1}) ও (${x2}, ${y2}) বিন্দুগামী রেখার ঢাল কত?`, m, [-m, m + 1, y2 - y1], `$\\frac{y_2 - y_1}{x_2 - x_1} = \\frac{${y2 - y1}}{${dx}} = ${m}$`, y1 + m * (x2 - x1) === y2, { f: id, min: -99, step: 1 }); };
const dist = (R) => { const [a, b, c] = R.pick(TRIPLES.slice(0, 4)), x = R.int(-5, 5), y = R.int(-5, 5);
  return num(R, `(${x}, ${y}) ও (${x + a}, ${y + b}) বিন্দুদ্বয়ের দূরত্ব কত একক?`, c, [a + b, c + 1, b - a], `$\\sqrt{${a}^2 + ${b}^2} = \\sqrt{${a * a + b * b}} = ${c}$`, near(Math.hypot(a, b), c), { f: id, step: 1 }); };
const cylinder = (R) => { const r = 7 * R.int(1, 3), h = R.int(5, 20), v = (22 / 7) * r * r * h;
  return num(R, `একটি সমবৃত্তভূমিক বেলনের ব্যাসার্ধ ${r} সেমি ও উচ্চতা ${h} সেমি। আয়তন কত? (π = 22/7)`, v, [(44 / 7) * r * h, v / 3, v * 2], `$\\pi r^2 h = \\frac{22}{7} \\times ${r * r} \\times ${h} = ${r4(v)}$ ঘনসেমি`, near(v / h, 22 * (r / 7) * r), { f: id, unit: ' ঘনসেমি' }); };
const prob = (R) => { const a = R.int(2, 9), b = R.int(2, 9), c = R.int(1, 8), t = a + b + c, neg = R.next() < 0.4, n = neg ? t - a : a;
  return txt(R, `একটি থলেতে ${a}টি লাল, ${b}টি নীল ও ${c}টি সবুজ বল আছে। দৈবভাবে একটি বল নিলে সেটি লাল ${neg ? 'না হওয়ার' : 'হওয়ার'} সম্ভাবনা কত?`, frac(n, t), [frac(t - n, t), frac(b, t), frac(1, t), frac(a, b + c), frac(n + 1, t + 1)], `মোট বল ${t}টি, অনুকূল ফল ${n}টি; সম্ভাবনা = ${n}/${t}${gcd(n, t) > 1 ? ` = ${frac(n, t)}` : ''}।`, near(n / t, neg ? (b + c) / t : a / t)); };

// ---------- higher mathematics ----------
const remThm = (R) => { const a = R.int(1, 4), b = R.int(-6, 6), c = R.int(-9, 9), k = R.int(-3, 4); if (!k) return null; const P = (x) => x ** 3 + a * x * x + b * x + c, v = P(k), t = (n, u) => (n === 0 ? '' : ` ${n < 0 ? '-' : '+'} ${u && Math.abs(n) === 1 ? '' : Math.abs(n)}${u}`);
  return num(R, `$P(x) = x^3${t(a, 'x^2')}${t(b, 'x')}${t(c, '')}$ কে $${fac(-k)}$ দ্বারা ভাগ করলে ভাগশেষ কত?`, v, [P(-k), c, v + k], `ভাগশেষ উপপাদ্য অনুযায়ী ভাগশেষ = $P(${k}) = ${v}$`, (((1 * k + a) * k + b) * k + c) === v, { f: id, min: -9999 }); };
const nCr = (n, r) => { let v = 1; for (let i = 1; i <= r; i++) v = (v * (n - r + i)) / i; return Math.round(v); };
const comb = (R) => { const n = R.int(5, 12), r = R.int(2, 4), perm = R.next() < 0.4, c = nCr(n, r), f = range(1, r).reduce((a, b) => a * b, 1), v = perm ? c * f : c;
  return num(R, `$^{${n}}${perm ? 'P' : 'C'}_{${r}}$ এর মান কত?`, v, [perm ? c : c * f, n * r, nCr(n, r - 1), nCr(n + 1, r)], perm ? `$${range(0, r - 1).map((i) => n - i).join(' \\times ')} = ${v}$` : `$\\frac{${range(0, r - 1).map((i) => n - i).join(' \\times ')}}{${f}} = ${v}$`, range(0, r - 1).reduce((a, i) => a * (n - i), 1) / (perm ? 1 : f) === v, { f: id }); };
const infGp = (R) => { const d = R.int(2, 6), a = R.int(1, 12) * (d - 1), v = (a * d) / (d - 1);
  return num(R, `${a} + ${frac(a, d)} + ${frac(a, d * d)} + … অসীম গুণোত্তর ধারাটির অসীমতক সমষ্টি কত?`, v, [a * d, a + a / d, v + a], `$S = \\frac{a}{1 - r}$, এখানে $r$ = 1/${d}; $S = ${v}$`, near(v * (1 - 1 / d), a), { f: id }); };
const det = (R) => { const [a, b, c, d] = range(1, 4).map(() => R.int(-7, 9)), v = a * d - b * c;
  return num(R, `$2 \\times 2$ ম্যাট্রিক্সের প্রথম সারি (${a}, ${b}) ও দ্বিতীয় সারি (${c}, ${d}) হলে নির্ণায়কের মান কত?`, v, [a * d + b * c, -v, a * c - b * d], `$ad - bc = (${a})(${d}) - (${b})(${c}) = ${v}$`, v + b * c === a * d, { f: id, min: -999, step: 1 }); };
const deriv = (R) => { const a = R.int(1, 6), n = R.int(2, 4), b = R.int(1, 9), x = R.int(1, 3), v = a * n * x ** (n - 1) + b, F = (t) => a * t ** n + b * t;
  return num(R, `$f(x) = ${a === 1 ? '' : a}x^{${n}} + ${b}x$ হলে $f'(${x})$ এর মান কত?`, v, [F(x), v - b, a * n * x ** n + b], `$f'(x) = ${a * n}x^{${n - 1}} + ${b}$, তাই $f'(${x}) = ${v}$`, Math.abs((F(x + 1e-5) - F(x - 1e-5)) / 2e-5 - v) < 1e-3, { f: id }); };
const integ = (R) => { const n = R.int(1, 3), k = R.int(1, 4), a = k * (n + 1), t = R.int(1, 3), v = k * t ** (n + 1);
  return num(R, `$\\int_{0}^{${t}} ${a}x^{${n}} dx$ এর মান কত?`, v, [a * t ** n, v * (n + 1), v + a], `$[${k === 1 ? '' : k}x^{${n + 1}}]$ এর সীমা ০ থেকে ${t}: ${k} × ${t ** (n + 1)} = ${v}`, Math.abs(range(0, 1999).reduce((acc, i) => acc + a * (((i + 0.5) * t) / 2000) ** n * (t / 2000), 0) - v) < 1e-2, { f: id }); };
const complexMod = (R) => { const [a, b, c] = R.pick(TRIPLES), k = R.int(1, 3);
  return num(R, `$z = ${a * k} + ${b * k}i$ হলে $|z|$ কত?`, c * k, [(a + b) * k, (b - a) * k, c * k + 1], `$|z| = \\sqrt{${(a * k) ** 2} + ${(b * k) ** 2}} = ${c * k}$`, near(Math.hypot(a * k, b * k), c * k), { f: id, step: 1 }); };
const dot = (R) => { const v = range(1, 6).map(() => R.int(-6, 6)), s1 = v[0] * v[3] + v[1] * v[4] + v[2] * v[5], show = (a) => `(${a.join(', ')})`;
  return num(R, `$\\vec{A}$ = ${show(v.slice(0, 3))} ও $\\vec{B}$ = ${show(v.slice(3))} হলে $\\vec{A} \\cdot \\vec{B}$ কত?`, s1, [-s1, s1 + v[0], v[0] * v[3] + v[1] * v[4]], `অনুরূপ উপাংশের গুণফলের যোগ: (${v[0] * v[3]}) + (${v[1] * v[4]}) + (${v[2] * v[5]}) = ${s1}`, [0, 1, 2].reduce((t, i) => t + v[i] * v[i + 3], 0) === s1, { f: id, min: -999, step: 1 }); };
const circleEq = (R) => { const h = R.int(-6, 6), k = R.int(-6, 6), r = R.int(2, 9); if (!h || !k) return null; const g = (n, u) => `${n < 0 ? '-' : '+'} ${Math.abs(n)}${u}`, c = h * h + k * k - r * r;
  return num(R, `$x^2 + y^2 ${g(-2 * h, 'x')} ${g(-2 * k, 'y')} ${g(c, '')} = 0$ বৃত্তের ব্যাসার্ধ কত?`, r, [r * r, Math.abs(h) + Math.abs(k), r + 1], `কেন্দ্র (${h}, ${k}); $r = \\sqrt{${h * h} + ${k * k} - (${c})} = ${r}$`, near(Math.sqrt(h * h + k * k - c), r), { f: id, step: 1, min: 1, d: 'hard' }); };

// ---------- physics (g = 9.8) ----------
const motionV = (R) => { const u = R.int(0, 20), a = R.int(1, 8), t = R.int(2, 15), v = u + a * t;
  return num(R, `একটি গাড়ির আদিবেগ ${u} m/s এবং সুষম ত্বরণ ${a} m/s²। ${t} s পর এর বেগ কত?`, v, [a * t, u * t + a, v + a], `$v = u + at = ${u} + ${a} \\times ${t} = ${v}$ m/s`, (v - u) / a === t, { f: id, unit: ' m/s' }); };
const motionS = (R) => { const u = R.int(0, 15), a = R.int(1, 5) * 2, t = R.int(2, 10), d = u * t + (a * t * t) / 2;
  return num(R, `আদিবেগ ${u} m/s, ত্বরণ ${a} m/s² হলে ${t} s-এ অতিক্রান্ত দূরত্ব কত?`, d, [u * t + a * t * t, u * t, d + a], `$s = ut + \\frac{1}{2}at^2 = ${u * t} + ${(a * t * t) / 2} = ${d}$ m`, near(((u + u + a * t) / 2) * t, d), { f: id, unit: ' m' }); };
const force = (R) => { const m = R.int(2, 60), a = R.int(2, 12), F = m * a, inv = R.next() < 0.4;
  return inv ? num(R, `${m} kg ভরের বস্তুর ওপর ${F} N বল প্রয়োগ করলে ত্বরণ কত হবে?`, a, [F * m, F - m, a + 1], `$a = \\frac{F}{m} = \\frac{${F}}{${m}} = ${a}$ m/s²`, a * m === F, { f: id, unit: ' m/s²', step: 1 })
    : num(R, `${m} kg ভরের বস্তুতে ${a} m/s² ত্বরণ সৃষ্টি করতে কত বল লাগবে?`, F, [m + a, F / 2, F + m], `$F = ma = ${m} \\times ${a} = ${F}$ N`, F / m === a, { f: id, unit: ' N' }); };
const momentum = (R) => { const m = R.int(2, 40), v = R.int(2, 25);
  return num(R, `${m} kg ভরের একটি বস্তু ${v} m/s বেগে চলছে। এর ভরবেগ কত?`, m * v, [m + v, (m * v * v) / 2, m * v + m], `$p = mv = ${m} \\times ${v} = ${m * v}$ kg m/s`, (m * v) / v === m, { f: id, unit: ' kg m/s' }); };
const kinetic = (R) => { const m = R.int(1, 20) * 2, v = R.int(2, 20), E = (m * v * v) / 2;
  return num(R, `${m} kg ভরের বস্তুর বেগ ${v} m/s হলে গতিশক্তি কত?`, E, [m * v, m * v * v, E / 2], `$E_k = \\frac{1}{2}mv^2 = \\frac{1}{2} \\times ${m} \\times ${v * v} = ${E}$ J`, near(Math.sqrt((2 * E) / m), v), { f: id, unit: ' J' }); };
const potential = (R) => { const m = R.int(1, 50), h = R.int(1, 10) * 5, E = r4(m * 9.8 * h);
  return num(R, `${m} kg ভরের বস্তুকে ভূমি থেকে ${h} m উচ্চতায় তুললে বিভবশক্তি কত? (g = 9.8 m/s²)`, E, [m * h, r4(m * 9.8), r4(E / 2)], `$E_p = mgh = ${m} \\times 9.8 \\times ${h} = ${E}$ J`, near(E / (m * h), 9.8), { f: id, unit: ' J' }); };
const powerQ = (R) => { const P = R.int(5, 90) * 10, t = R.int(2, 30), W = P * t;
  return num(R, `একটি যন্ত্র ${t} s-এ ${W} J কাজ করে। এর ক্ষমতা কত?`, P, [W * t, W - t, P * 2], `$P = \\frac{W}{t} = \\frac{${W}}{${t}} = ${P}$ W`, P * t === W, { f: id, unit: ' W' }); };
const efficiency = (R) => { const e = R.int(4, 19) * 5, i = R.int(2, 40) * 100, o = (i * e) / 100;
  return num(R, `একটি ইঞ্জিনে ${i} J শক্তি দিলে ${o} J কার্যকর শক্তি পাওয়া যায়। কর্মদক্ষতা কত?`, e, [100 - e, e + 10, e / 2], `$\\frac{${o}}{${i}} \\times 100\\% = ${e}\\%$`, near((o / i) * 100, e), { f: id, unit: '%', step: 5 }); };
const pressure = (R) => { const A = R.int(1, 20) / 10, P = R.int(5, 90) * 10, F = r4(P * A);
  return num(R, `${A} m² ক্ষেত্রফলের ওপর লম্বভাবে ${F} N বল ক্রিয়া করলে চাপ কত?`, P, [r4(F * A), P / 2, P + 10], `$P = \\frac{F}{A} = \\frac{${F}}{${A}} = ${P}$ Pa`, near(P * A, F), { f: id, unit: ' Pa' }); };
const density = (R) => { const V = R.int(2, 40), d = R.int(1, 19), m = V * d;
  return num(R, `একটি বস্তুর ভর ${m} g এবং আয়তন ${V} cm³। এর ঘনত্ব কত?`, d, [m * V, m - V, d + 1], `ঘনত্ব = ভর ÷ আয়তন = ${m} ÷ ${V} = ${d} g/cm³`, d * V === m, { f: id, unit: ' g/cm³', step: 1, min: 0.1 }); };
const liquidP = (R) => { const h = R.int(2, 40), P = r4(h * 1000 * 9.8);
  return num(R, `পানির উপরিতল থেকে ${h} m গভীরে পানির চাপ কত? (পানির ঘনত্ব 1000 kg/m³, g = 9.8 m/s²)`, P, [h * 1000, P / 10, P * 2], `$P = h\\rho g = ${h} \\times 1000 \\times 9.8 = ${P}$ Pa`, near(P / 9800, h), { f: id, unit: ' Pa' }); };
const heat = (R) => { const m = R.int(1, 12), t = R.int(2, 60), Q = m * 4200 * t;
  return num(R, `${m} kg পানির তাপমাত্রা ${t} °C বাড়াতে কত তাপ লাগবে? (পানির আপেক্ষিক তাপ 4200 J/kg K)`, Q, [m * 4200, Q / 10, 4200 * t, Q * 2], `$Q = mS\\Delta\\theta = ${m} \\times 4200 \\times ${t} = ${Q}$ J`, Q / 4200 / m === t, { f: id, unit: ' J' }); };
const tempConv = (R) => { const c = R.int(-4, 24) * 5, toF = R.next() < 0.6, F = (c * 9) / 5 + 32;
  return toF ? num(R, `${c} °C = কত °F?`, F, [(c * 5) / 9 + 32, F - 32, F + 10], `$F = \\frac{9}{5}C + 32 = ${(c * 9) / 5} + 32 = ${F}$`, near(((F - 32) * 5) / 9, c), { f: id, unit: ' °F', min: -200 })
    : num(R, `${c} °C = কত K?`, c + 273, [c - 273, c + 373, c + 32], `$T = C + 273 = ${c + 273}$ K`, c + 273 - 273 === c, { f: id, unit: ' K', min: -400 }); };
const wave = (R) => { const f = R.int(2, 90) * 10, l = R.int(1, 40) / 10, v = r4(f * l);
  return num(R, `একটি তরঙ্গের কম্পাঙ্ক ${f} Hz ও তরঙ্গদৈর্ঘ্য ${l} m। তরঙ্গের বেগ কত?`, v, [r4(f / l), r4(f + l), v * 2], `$v = f\\lambda = ${f} \\times ${l} = ${v}$ m/s`, near(v / l, f), { f: id, unit: ' m/s' }); };
const period = (R) => { const f = R.pick([2, 4, 5, 8, 10, 20, 25, 40, 50, 100, 200, 250, 500]), T = r4(1 / f);
  return num(R, `একটি কম্পমান বস্তুর কম্পাঙ্ক ${f} Hz হলে পর্যায়কাল কত?`, T, [f, T * 10, T * 2], `$T = \\frac{1}{f} = \\frac{1}{${f}} = ${T}$ s`, near(T * f, 1), { f: id, unit: ' s', step: 0.01 }); };
const echo = (R) => { const t = R.int(1, 10) / 2, v = R.pick([330, 332, 340]), d = (v * t) / 2;
  return num(R, `পাহাড়ের সামনে শব্দ করার ${t} s পর প্রতিধ্বনি শোনা গেল। শব্দের বেগ ${v} m/s হলে পাহাড়ের দূরত্ব কত?`, d, [v * t, d / 2, d + v], `শব্দ যায় ও ফিরে আসে: $d = \\frac{vt}{2} = \\frac{${v * t}}{2} = ${d}$ m`, near((2 * d) / v, t), { f: id, unit: ' m' }); };
const lens = (R) => { const P = R.pick([1, 2, 2.5, 4, 5, 8, 10]), f = 100 / P;
  return num(R, `একটি উত্তল লেন্সের ফোকাস দূরত্ব ${f} cm হলে ক্ষমতা কত?`, P, [f, P * 2, P / 2], `$P = \\frac{1}{f}$ ($f$ মিটারে) = 1 ÷ ${f / 100} = ${P} D`, near(P * (f / 100), 1), { f: (x) => `+${x}`, unit: ' D' }); };
const refr = (R) => { const n = R.pick([1.25, 1.5, 2, 2.4, 1.2, 1.6]), v = r4(3 / n);
  return num(R, `কোনো মাধ্যমের প্রতিসরণাঙ্ক ${n} হলে সেখানে আলোর বেগ কত? (শূন্যে c = 3 × 10⁸ m/s)`, v, [r4(3 * n), 3, r4(v / 2), r4(v + 0.3)], `$v = \\frac{c}{n} = \\frac{3 \\times 10^8}{${n}} = ${v} \\times 10^8$ m/s`, near(v * n, 3), { f: id, unit: ' × 10⁸ m/s', step: 0.25 }); };
const ohm = (R) => { const I = R.int(1, 12), Z = R.int(2, 60), V = I * Z, k = R.int(0, 2);
  return k === 0 ? num(R, `${Z} Ω রোধের ভেতর দিয়ে ${I} A তড়িৎ প্রবাহিত হলে বিভব পার্থক্য কত?`, V, [Z + I, V / 2, V + Z], `$V = IR = ${I} \\times ${Z} = ${V}$ V`, V / Z === I, { f: id, unit: ' V' })
    : k === 1 ? num(R, `${V} V বিভব পার্থক্যে ${I} A তড়িৎ প্রবাহিত হলে রোধ কত?`, Z, [V * I, V - I, Z + 2], `$R = \\frac{V}{I} = \\frac{${V}}{${I}} = ${Z}$ Ω`, Z * I === V, { f: id, unit: ' Ω' })
    : num(R, `${Z} Ω রোধের দুই প্রান্তে ${V} V বিভব পার্থক্য দিলে তড়িৎ প্রবাহ কত?`, I, [V * Z, I + 1, I * 2], `$I = \\frac{V}{R} = \\frac{${V}}{${Z}} = ${I}$ A`, I * Z === V, { f: id, unit: ' A', step: 1 }); };
const resist = (R) => { const ser = R.next() < 0.5, [a, b] = R.pick([[3, 6], [4, 12], [6, 12], [10, 15], [20, 30], [5, 20], [8, 24], [12, 24], [30, 60], [6, 30], [10, 40], [15, 30], [2, 2], [4, 4], [10, 10], [9, 18]]), p = (a * b) / (a + b), v = ser ? a + b : p;
  return num(R, `${a} Ω ও ${b} Ω রোধ ${ser ? 'শ্রেণি' : 'সমান্তরাল'} সংযোগে যুক্ত করলে তুল্য রোধ কত?`, v, [ser ? p : a + b, a * b, Math.abs(a - b)], ser ? `$R = R_1 + R_2 = ${v}$ Ω` : `$R = \\frac{R_1 R_2}{R_1 + R_2} = \\frac{${a * b}}{${a + b}} = ${v}$ Ω`, ser ? v - a === b : near(1 / v, 1 / a + 1 / b), { f: id, unit: ' Ω', step: 1, min: 0.1 }); };
const ePower = (R) => { const V = 220, I = R.int(1, 15), kwh = R.next() < 0.5, W = R.int(1, 20) * 100, h = R.int(2, 12), u = (W * h) / 1000;
  return kwh ? num(R, `${W} W-এর একটি যন্ত্র ${h} ঘণ্টা চললে কত ইউনিট (kWh) বিদ্যুৎ খরচ হবে?`, u, [W * h, u * 10, u / 2], `$\\frac{Pt}{1000} = \\frac{${W} \\times ${h}}{1000} = ${u}$ kWh`, near((u * 1000) / h, W), { f: id, unit: ' kWh', min: 0.01 })
    : num(R, `${V} V-এ একটি যন্ত্র ${I} A তড়িৎ নেয়। যন্ত্রটির ক্ষমতা কত?`, V * I, [V + I, (V * I) / 2, V * I + V], `$P = VI = ${V} \\times ${I} = ${V * I}$ W`, (V * I) / I === V, { f: id, unit: ' W' }); };
const vecSum = (R) => { const [a, b, c] = R.pick(TRIPLES), k = R.int(1, 4);
  return num(R, `পরস্পর লম্বভাবে ক্রিয়াশীল ${a * k} N ও ${b * k} N বলের লব্ধির মান কত?`, c * k, [(a + b) * k, (b - a) * k, c * k + k], `$\\sqrt{${(a * k) ** 2} + ${(b * k) ** 2}} = ${c * k}$ N`, near(Math.hypot(a * k, b * k), c * k), { f: id, unit: ' N' }); };
const centripetal = (R) => { const m = R.int(1, 10), v = R.int(2, 12), r = R.pick([1, 2, 4, 5]), F = (m * v * v) / r;
  return num(R, `${m} kg ভরের বস্তু ${r} m ব্যাসার্ধের বৃত্তপথে ${v} m/s সমদ্রুতিতে ঘুরলে কেন্দ্রমুখী বল কত?`, F, [m * v * r, F * r, F / 2], `$F = \\frac{mv^2}{r} = \\frac{${m} \\times ${v * v}}{${r}} = ${r4(F)}$ N`, near((F * r) / (v * v), m), { f: id, unit: ' N' }); };

// ---------- chemistry ----------
const COMP = [['H₂O', 18], ['CO₂', 44], ['NH₃', 17], ['CH₄', 16], ['NaOH', 40], ['HCl', 36.5], ['H₂SO₄', 98], ['HNO₃', 63], ['CaCO₃', 100], ['NaCl', 58.5], ['O₂', 32], ['N₂', 28], ['SO₂', 64], ['C₆H₁₂O₆', 180], ['CaO', 56], ['MgO', 40]];
const ATOM = { H: 1, C: 12, N: 14, O: 16, Na: 23, Mg: 24, S: 32, Cl: 35.5, Ca: 40 };
const mass = (f) => { let t = 0; const g = f.replace(/[₀-₉]/g, (c) => c.charCodeAt(0) - 0x2080); for (const [, e, n] of g.matchAll(/([A-Z][a-z]?)(\d*)/g)) t += ATOM[e] * (n ? +n : 1); return t; };
const molar = (R) => { const [c, m] = R.pick(COMP);
  return num(R, `${c} এর আণবিক ভর কত? (H=1, C=12, N=14, O=16, Na=23, Mg=24, S=32, Cl=35.5, Ca=40)`, m, [m + 1, m - 2, m + 16], `পরমাণুগুলোর পারমাণবিক ভর যোগ করলে ${m}।`, near(mass(c), m), { f: id, step: 2 }); };
const moles = (R) => { const [c, m] = R.pick(COMP), n = R.pick([0.25, 0.5, 1.5, 2, 2.5, 3, 4, 5]), g = r4(m * n), toMol = R.next() < 0.5;
  return toMol ? num(R, `${g} g ${c}-এ কত মোল আছে? (আণবিক ভর ${m})`, n, [n * 2, n + 1, n / 2], `মোল = ভর ÷ আণবিক ভর = ${g} ÷ ${m} = ${n}`, near(n * m, g), { f: id, unit: ' mol', min: 0.01 })
    : num(R, `${n} mol ${c} এর ভর কত? (আণবিক ভর ${m})`, g, [m + n, r4(m / n), g + m], `ভর = মোল × আণবিক ভর = ${n} × ${m} = ${g} g`, near(g / m, n), { f: id, unit: ' g' }); };
const ATOMS = [['সোডিয়াম', 11, 23], ['ম্যাগনেসিয়াম', 12, 24], ['অ্যালুমিনিয়াম', 13, 27], ['ফসফরাস', 15, 31], ['সালফার', 16, 32], ['ক্লোরিন', 17, 35], ['পটাশিয়াম', 19, 39], ['ক্যালসিয়াম', 20, 40], ['আয়রন', 26, 56], ['কার্বন', 6, 12], ['নাইট্রোজেন', 7, 14], ['অক্সিজেন', 8, 16], ['ফ্লোরিন', 9, 19], ['নিয়ন', 10, 20]];
const neutrons = (R) => { const [n, z, a] = R.pick(ATOMS);
  return num(R, `${n} পরমাণুর পারমাণবিক সংখ্যা ${z} ও ভরসংখ্যা ${a}। নিউট্রন সংখ্যা কত?`, a - z, [z, a, a + z, a - z + 1], `নিউট্রন = ভরসংখ্যা − প্রোটন = ${a} − ${z} = ${a - z}`, a - z + z === a, { f: id, step: 1 }); };
const ION = [['Na⁺', 11, 1], ['Mg²⁺', 12, 2], ['Al³⁺', 13, 3], ['Cl⁻', 17, -1], ['O²⁻', 8, -2], ['Ca²⁺', 20, 2], ['K⁺', 19, 1], ['F⁻', 9, -1], ['S²⁻', 16, -2]];
const ions = (R) => { const [n, z, q] = R.pick(ION);
  return num(R, `${n} আয়নে ইলেকট্রন সংখ্যা কত? (পারমাণবিক সংখ্যা ${z})`, z - q, [z, z + q, z - q + 1], `ইলেকট্রন = ${z} ${q > 0 ? '−' : '+'} ${Math.abs(q)} = ${z - q}`, z - (z - q) === q, { f: id, step: 1 }); };
const molarity = (R) => { const n = R.int(1, 20) / 10, V = R.pick([0.25, 0.5, 1, 2, 4]), M = r4(n / V);
  return num(R, `${V} L দ্রবণে ${n} mol দ্রব থাকলে দ্রবণের মোলারিটি কত?`, M, [r4(n * V), M * 2, r4(M + 0.1)], `$M = \\frac{n}{V} = \\frac{${n}}{${V}} = ${M}$ M`, near(M * V, n), { f: id, unit: ' M', step: 0.1, min: 0.001 }); };
const ph = (R) => { const n = R.int(1, 6), base = R.next() < 0.4;
  return num(R, base ? `একটি দ্রবণে $[OH^-] = 10^{-${n}}$ M হলে 25 °C-এ pH কত?` : `একটি দ্রবণে $[H^+] = 10^{-${n}}$ M হলে pH কত?`, base ? 14 - n : n, [base ? n : 14 - n, n + 1, 7], base ? `pOH = ${n}; pH = 14 − ${n} = ${14 - n}` : `$pH = -\\log[H^+] = ${n}$`, near(-Math.log10(10 ** -(base ? 14 - n : n)), base ? 14 - n : n), { f: id, step: 1 }); };
const dilution = (R) => { const M2 = R.int(1, 5) / 10, k = R.int(2, 10), V1 = R.int(1, 20) * 10, M1 = r4(M2 * k), V2 = V1 * k;
  return num(R, `${M1} M ঘনমাত্রার ${V1} mL দ্রবণকে ${M2} M করতে মোট আয়তন কত করতে হবে?`, V2, [V1, V2 - V1, V2 + V1], `$V_2 = \\frac{M_1V_1}{M_2} = ${V2}$ mL`, near(M1 * V1, M2 * V2), { f: id, unit: ' mL' }); };

// ---------- ICT ----------
const b2d = (R) => { const n = R.int(9, 63), b = n.toString(2);
  return num(R, `$(${b})_2$ এর দশমিক মান কত?`, n, [n + 1, n - 2, n + 4], `স্থানীয় মান যোগ করলে ${[...b].map((c, i) => [c, 2 ** (b.length - 1 - i)]).filter(([c]) => c === '1').map(([, v]) => v).join(' + ')} = ${n}`, parseInt(b, 2) === n, { f: id, step: 1 }); };
const d2b = (R) => { const n = R.int(9, 63), w = (x) => `$(${x.toString(2)})_2$`;
  return txt(R, `$(${n})_{10}$ এর বাইনারি রূপ কোনটি?`, w(n), [n + 1, n - 1, n + 2, n ^ 4].map(w), `${n} কে বারবার ২ দিয়ে ভাগ করে ভাগশেষ নিচ থেকে ওপরে সাজালে ${n.toString(2)}`, [...n.toString(2)].reduce((a, c) => a * 2 + +c, 0) === n); };
const hexd = (R) => { const n = R.int(20, 250), h = n.toString(16).toUpperCase(), back = R.next() < 0.5, w = (x) => `$(${x.toString(16).toUpperCase()})_{16}$`;
  return back ? txt(R, `$(${n})_{10}$ এর হেক্সাডেসিমেল রূপ কোনটি?`, w(n), [n + 1, n - 1, n + 16, n + 10].map(w), `${n} = ${Math.floor(n / 16)} × 16 + ${n % 16}, তাই ${h}`, parseInt(h, 16) === n)
    : num(R, `$(${h})_{16}$ এর দশমিক মান কত?`, n, [n + 16, n - 10, n + 1], `${Math.floor(n / 16)} × 16 + ${n % 16} = ${n}`, Math.floor(n / 16) * 16 + (n % 16) === n, { f: id }); };
const oct = (R) => { const n = R.int(10, 200), o = n.toString(8);
  return num(R, `$(${o})_8$ এর দশমিক মান কত?`, n, [n + 8, n - 1, n + 2], `অঙ্কগুলোকে ৮ এর ঘাত দিয়ে গুণ করে যোগ করলে ${n}`, [...o].reduce((a, c) => a * 8 + +c, 0) === n, { f: id, step: 2 }); };
const binAdd = (R) => { const a = R.int(3, 31), b = R.int(3, 31), w = (x) => `$(${x.toString(2)})_2$`;
  return txt(R, `$(${a.toString(2)})_2 + (${b.toString(2)})_2$ = কত?`, w(a + b), [a + b + 1, a + b - 1, a ^ b || a + b + 3, a + b + 2].map(w), `দশমিকে ${a} + ${b} = ${a + b}, বাইনারিতে ${(a + b).toString(2)}`, parseInt((a + b).toString(2), 2) === a + b, 'hard'); };
const twos = (R) => { const n = R.int(1, 127), p = (x) => (x & 255).toString(2).padStart(8, '0');
  return txt(R, `৮-বিট রেজিস্টারে −${n} এর ২-এর পরিপূরক কোনটি?`, p(-n), [p(~n), p(n), p(-n - 2), p(-n + 1)], `+${n} = ${p(n)}; ১-এর পরিপূরক ${p(~n)}; ১ যোগ করলে ${p(-n)}`, ((parseInt(p(-n), 2) + n) & 255) === 0, 'hard'); };
const GATES = { AND: (a, b) => a & b, OR: (a, b) => a | b, NAND: (a, b) => 1 - (a & b), NOR: (a, b) => 1 - (a | b), XOR: (a, b) => a ^ b, XNOR: (a, b) => 1 - (a ^ b) };
const gate = (R) => { const g = R.pick(Object.keys(GATES)), rows = [[0, 0], [0, 1], [1, 0], [1, 1]], out = (k) => rows.map(([a, b]) => GATES[k](a, b)).join(', ');
  const rev = R.next() < 0.5;
  return rev ? txt(R, `ইনপুট (A,B) = 00, 01, 10, 11 এর জন্য আউটপুট যথাক্রমে ${out(g)} হলে গেইটটি কী?`, g, Object.keys(GATES), `${g} গেইটের সত্যক সারণির আউটপুট ${out(g)}`, Object.keys(GATES).filter((k) => out(k) === out(g)).length === 1)
    : txt(R, `${g} গেইটের ইনপুট (A,B) = 00, 01, 10, 11 হলে আউটপুট যথাক্রমে কী হবে?`, out(g), Object.keys(GATES).map(out), `${g} গেইটের সংজ্ঞা অনুযায়ী আউটপুট ${out(g)}`, Object.keys(GATES).filter((k) => out(k) === out(g)).length === 1); };
const bytes = (R) => { const [a, b, k, f] = R.pick([['বাইট', 'বিট', 8, 60], ['KB', 'বাইট', 1024, 12], ['MB', 'KB', 1024, 12], ['GB', 'MB', 1024, 12], ['TB', 'GB', 1024, 8]]), n = R.int(1, f);
  return num(R, `${n} ${a} = কত ${b}?`, n * k, [n * 1000, n * k * 2, n * k + 8], `1 ${a} = ${k} ${b}, তাই ${n} × ${k} = ${n * k} ${b}`, (n * k) / k === n, { f: id, unit: ` ${b}` }); };
const sheet = (R) => { const a = R.int(2, 20), b = R.int(2, 12), c = R.int(2, 12), k = R.int(0, 3), F = ['=A1+B1*C1', '=(A1+B1)*C1', '=SUM(A1:C1)', '=MAX(A1:C1)'][k], v = [a + b * c, (a + b) * c, a + b + c, Math.max(a, b, c)][k];
  return num(R, `স্প্রেডশিটে A1 = ${a}, B1 = ${b}, C1 = ${c} হলে ${F} সূত্রের ফল কত?`, v, [a + b * c, (a + b) * c, a + b + c, a * b * c], [`গুণ আগে: ${b * c} + ${a} = ${v}`, `বন্ধনী আগে: ${a + b} × ${c} = ${v}`, `তিনটি ঘরের যোগফল ${v}`, `তিনটির মধ্যে সবচেয়ে বড় ${v}`][k], [a + b * c, a * c + b * c, [a, b, c].reduce((x, y) => x + y), [a, b, c].sort((x, y) => y - x)[0]][k] === v, { f: id, step: 1 }); };

// ---------- business ----------
const accEq = (R) => { const L = R.int(5, 90) * 1000, E = R.int(5, 90) * 1000, A = L + E, k = R.int(0, 2), v = [A, L, E][k];
  return num(R, [`মোট দায় ${L} টাকা ও মালিকানা স্বত্ব ${E} টাকা হলে মোট সম্পদ কত?`, `মোট সম্পদ ${A} টাকা ও মালিকানা স্বত্ব ${E} টাকা হলে দায় কত?`, `মোট সম্পদ ${A} টাকা ও দায় ${L} টাকা হলে মালিকানা স্বত্ব কত?`][k], v, [Math.abs(L - E), A + E, v + 1000], `হিসাব সমীকরণ: সম্পদ = দায় + মালিকানা স্বত্ব; ${A} = ${L} + ${E}`, L + E === A, { f: id, unit: ' টাকা' }); };
const gross = (R) => { const o = R.int(2, 30) * 1000, p = R.int(20, 90) * 1000, c = R.int(1, 15) * 1000, cogs = o + p - c, sls = cogs + R.int(3, 40) * 1000;
  return num(R, `প্রারম্ভিক মজুদ ${o}, ক্রয় ${p}, সমাপনী মজুদ ${c} ও বিক্রয় ${sls} টাকা হলে মোট মুনাফা কত?`, sls - cogs, [sls - p, sls - o - p, cogs], `বিক্রীত পণ্যের ব্যয় = ${o} + ${p} − ${c} = ${cogs}; মোট মুনাফা = ${sls} − ${cogs} = ${sls - cogs} টাকা`, sls - cogs + o + p - c === sls, { f: id, unit: ' টাকা', d: 'hard' }); };
const depr = (R) => { const y = R.int(4, 10), d = R.int(2, 20) * 1000, sv = R.int(1, 10) * 1000, c = d * y + sv;
  return num(R, `একটি যন্ত্রের ক্রয়মূল্য ${c} টাকা, ভগ্নাবশেষ মূল্য ${sv} টাকা ও আয়ুষ্কাল ${y} বছর। সরলরৈখিক পদ্ধতিতে বার্ষিক অবচয় কত?`, d, [r4(c / y), d + sv, d * 2], `(${c} − ${sv}) ÷ ${y} = ${d} টাকা`, d * y + sv === c, { f: id, unit: ' টাকা' }); };
const curRatio = (R) => { const L = R.int(5, 60) * 1000, r = R.pick([1.5, 2, 2.5, 3, 4]), A = L * r;
  return num(R, `চলতি সম্পদ ${A} টাকা ও চলতি দায় ${L} টাকা হলে চলতি অনুপাত কত?`, r, [r4(1 / r), r + 1, r - 0.5], `চলতি অনুপাত = চলতি সম্পদ ÷ চলতি দায় = ${r} : 1`, near(r * L, A), { f: id, unit: ' : 1', step: 0.5, min: 0.1 }); };
const netSales = (R) => { const g = R.int(20, 90) * 1000, t = R.int(1, 9) * 500, d = R.int(1, 9) * 200;
  return num(R, `মোট বিক্রয় ${g} টাকা, বিক্রয় ফেরত ${t} টাকা ও প্রদত্ত বাট্টা ${d} টাকা হলে নিট বিক্রয় কত?`, g - t - d, [g + t + d, g - t, g - d], `${g} − ${t} − ${d} = ${g - t - d} টাকা`, g - t - d + t + d === g, { f: id, unit: ' টাকা' }); };
const pv = (R) => { const P = R.int(1, 40) * 1000, r = R.pick([10, 20, 25, 50]), F = r4(P * (1 + r / 100));
  return num(R, `বার্ষিক ${r}% সুদের হারে ১ বছর পর ${F} টাকা পেতে হলে আজ কত টাকা জমা রাখতে হবে?`, P, [r4(F * (1 - r / 100)), F, P + 500], `PV = ${F} ÷ ${1 + r / 100} = ${P} টাকা`, near(P + (P * r) / 100, F), { f: id, unit: ' টাকা', d: 'hard' }); };

// ---------- early Bangla / English (ordered lists) ----------
const BN_V = [...'অআইঈউঊঋএঐওঔ'];
const BN_C = [...'কখগঘঙচছজঝঞটঠডঢণতথদধনপফবভমযরলশষসহ'];
const EN = [...'ABCDEFGHIJKLMNOPQRSTUVWXYZ'];
const BN_DAYS = ['শনিবার', 'রবিবার', 'সোমবার', 'মঙ্গলবার', 'বুধবার', 'বৃহস্পতিবার', 'শুক্রবার'];
const EN_DAYS = ['Saturday', 'Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday'];
const EN_M = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
const BN_M = ['বৈশাখ', 'জ্যৈষ্ঠ', 'আষাঢ়', 'শ্রাবণ', 'ভাদ্র', 'আশ্বিন', 'কার্তিক', 'অগ্রহায়ণ', 'পৌষ', 'মাঘ', 'ফাল্গুন', 'চৈত্র'];
const order = (list, what, en, cyc) => (R) => { const n = list.length, after = R.next() < 0.5, i = cyc ? R.int(0, n - 1) : after ? R.int(0, n - 2) : R.int(1, n - 1), j = (i + (after ? 1 : -1) + n) % n;
  const t = en ? `Which ${what} comes just ${after ? 'after' : 'before'} "${list[i]}"?` : `"${list[i]}" এর ঠিক ${after ? 'পরের' : 'আগের'} ${what} কোনটি?`;
  return txt(R, t, list[j], [2, 3, n - 2, n - 3, after ? n - 1 : 1].map((k) => list[(i + k) % n]).filter((x) => x !== list[i]), en ? `The order is: ${after ? `${list[i]}, ${list[j]}` : `${list[j]}, ${list[i]}`}.` : `ক্রম: ${after ? `${list[i]}, ${list[j]}` : `${list[j]}, ${list[i]}`}।`, (after ? (i + 1) % n : (j + 1) % n) === (after ? j : i), 'easy'); };
const ONES = ['zero', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten', 'eleven', 'twelve', 'thirteen', 'fourteen', 'fifteen', 'sixteen', 'seventeen', 'eighteen', 'nineteen'];
const TENS = ['', '', 'twenty', 'thirty', 'forty', 'fifty', 'sixty', 'seventy', 'eighty', 'ninety'];
export const words = (n) => (n < 20 ? ONES[n] : n < 100 ? TENS[Math.floor(n / 10)] + (n % 10 ? `-${ONES[n % 10]}` : '') : `${ONES[Math.floor(n / 100)]} hundred${n % 100 ? ` and ${words(n % 100)}` : ''}`);
const enNum = (lo, hi) => (R) => { const n = R.int(lo, hi), back = R.next() < 0.5, w = [n + 10, n - 1, n + 1, n + 3].filter((x) => x > 0);
  return back ? txt(R, `Write ${n} in words.`, words(n), w.map(words), `${n} = ${words(n)}`, range(1, 999).filter((k) => words(k) === words(n)).length === 1, 'easy')
    : txt(R, `"${words(n)}" in figures is —`, id(n), w.map(id), `${words(n)} = ${n}`, range(1, 999).filter((k) => words(k) === words(n))[0] === n, 'easy'); };
const enSum = (lo, hi) => (R) => { const a = R.int(lo, hi), b = R.int(lo, hi);
  return txt(R, `${words(a)} plus ${words(b)} is —`, words(a + b), [a + b + 1, a + b - 1, a + b + 10, Math.abs(a - b)].map(words), `${a} + ${b} = ${a + b} (${words(a + b)})`, a + b - a === b); };

const T = (subject, key, title, gens, chapter) => ({ subject, key, title, gens, chapter });
export const TOPICS = [
  T('c01_math', 'add', 'যোগ (২০ পর্যন্ত)', [add(1, 10), wordAdd(9)]), T('c01_math', 'sub', 'বিয়োগ (২০ পর্যন্ত)', [sub(1, 20), wordSub(18)]),
  T('c01_math', 'cmp', 'ছোট-বড় তুলনা', extreme(1, 50)), T('c01_math', 'seq', 'সংখ্যার ধারা', pattern(3)), T('c01_math', 'gap', 'খালি ঘর পূরণ', missing(10)),
  T('c01_bangla', 'vowel', 'স্বরবর্ণের ক্রম', order(BN_V, 'স্বরবর্ণ')), T('c01_bangla', 'cons', 'ব্যঞ্জনবর্ণের ক্রম', order(BN_C, 'ব্যঞ্জনবর্ণ')), T('c01_bangla', 'day', 'সপ্তাহের দিন', order(BN_DAYS, 'দিন', false, true)),
  T('c01_english', 'abc', 'Alphabet order', order(EN, 'letter', true)), T('c01_english', 'num', 'Numbers 1–20', enNum(1, 20)),
  T('c02_math', 'add', 'দুই অঙ্কের যোগ', [add(10, 60), wordAdd(45)]), T('c02_math', 'sub', 'দুই অঙ্কের বিয়োগ', [sub(10, 99), wordSub(90)]), T('c02_math', 'mul', 'নামতা ও গুণ', mul(2, 10, 1, 10)),
  T('c02_math', 'div', 'সহজ ভাগ', div(2, 10, 2, 5)), T('c02_math', 'cmp', 'সংখ্যার তুলনা', extreme(100, 999)), T('c02_math', 'place', 'স্থানীয় মান', placeValue(3)), T('c02_math', 'even', 'জোড় ও বিজোড়', evenOdd), T('c02_math', 'taka', 'টাকা-পয়সা', money),
  T('c02_bangla', 'cons', 'বর্ণের ক্রম', [order(BN_C, 'ব্যঞ্জনবর্ণ'), order(BN_V, 'স্বরবর্ণ')]), T('c02_bangla', 'month', 'বাংলা মাস ও দিন', [order(BN_M, 'মাস', false, true), order(BN_DAYS, 'দিন', false, true)]),
  T('c02_english', 'abc', 'Alphabet and days', [order(EN, 'letter', true), order(EN_DAYS, 'day', true, true)]), T('c02_english', 'num', 'Numbers 1–100', enNum(11, 100)),
  T('c03_math', 'add', 'যোগ ও বিয়োগ', [add(100, 4500), sub(100, 9000)]), T('c03_math', 'mul', 'গুণ', mul(11, 99, 2, 12)), T('c03_math', 'div', 'ভাগ ও ভাগশেষ', [div(10, 99, 2, 9), remainder]),
  T('c03_math', 'place', 'স্থানীয় মান ও তুলনা', [placeValue(4), extreme(1000, 9999)]), T('c03_math', 'unit', 'পরিমাপ', units), T('c03_math', 'frac', 'ভগ্নাংশ', fracAdd), T('c03_math', 'word', 'ঐকিক নিয়ম', unitary),
  T('c03_english', 'num', 'Numbers, days and months', [enNum(20, 300), order(EN_M, 'month', true, true), order(EN_DAYS, 'day', true, true)]), T('c03_bangla', 'month', 'মাস ও বর্ণের ক্রম', [order(BN_M, 'মাস', false, true), order(BN_C, 'ব্যঞ্জনবর্ণ')]),
  T('c04_math', 'ops', 'চার প্রক্রিয়া', [mul(100, 999, 11, 40), div(20, 300, 11, 40), add(5000, 60000), sub(5000, 99000)]), T('c04_math', 'place', 'স্থানীয় মান', placeValue(5)), T('c04_math', 'gcd', 'গ.সা.গু. ও ল.সা.গু.', [gcdQ, lcmQ]),
  T('c04_math', 'frac', 'ভগ্নাংশ', fracAdd), T('c04_math', 'dec', 'দশমিক', decimal), T('c04_math', 'unit', 'পরিমাপ', units), T('c04_math', 'area', 'আয়তক্ষেত্র', rect()), T('c04_math', 'word', 'ঐকিক নিয়ম', unitary),
  T('c04_english', 'num', 'Number words', [enNum(100, 600), enSum(5, 60)]),
  T('c05_math', 'ops', 'গুণ ও ভাগ', [mul(200, 999, 25, 99), div(50, 500, 12, 60)]), T('c05_math', 'gcd', 'গ.সা.গু. ও ল.সা.গু.', [gcdQ, lcmQ]), T('c05_math', 'frac', 'সাধারণ ভগ্নাংশ', [fracAdd2, fracMul]), T('c05_math', 'dec', 'দশমিক ভগ্নাংশ', [decimal, decimalMul]),
  T('c05_math', 'avg', 'গড়', average(5)), T('c05_math', 'pct', 'শতকরা', [percentOf, interest()]), T('c05_math', 'geo', 'জ্যামিতি ও ক্ষেত্রফল', [rect(), triArea(), triAngle()]), T('c05_math', 'unit', 'পরিমাপ', units),
  T('c05_english', 'num', 'Number words', [enNum(100, 999), enSum(20, 400)]),
  T('c06_math', 'int', 'পূর্ণসংখ্যা', intOps), T('c06_math', 'frac', 'ভগ্নাংশ', [fracAdd2, fracMul]), T('c06_math', 'ratio', 'অনুপাত ও শতকরা', [ratioShare, percentOf, unitary]), T('c06_math', 'eq', 'সরল সমীকরণ', linEq), T('c06_math', 'gcd', 'গ.সা.গু. ও ল.সা.গু.', [gcdQ, lcmQ]),
  T('c06_math', 'geo', 'জ্যামিতি', [triAngle(), triArea(), rect()]), T('c06_math', 'stat', 'উপাত্ত', [average(5), median, mode]), T('c06_ict', 'byte', 'তথ্যের একক', bytes),
  T('c07_math', 'int', 'মূলদ ও পূর্ণসংখ্যা', [intOps, sqrtQ]), T('c07_math', 'profit', 'লাভ-ক্ষতি ও মুনাফা', [profit, interest()]), T('c07_math', 'pow', 'সূচক', power), T('c07_math', 'alg', 'বীজগাণিতিক রাশি', [evalExpr, expand]), T('c07_math', 'eq', 'সরল সমীকরণ', linEq), T('c07_math', 'ratio', 'অনুপাত', ratioShare), T('c07_math', 'stat', 'তথ্য ও উপাত্ত', [average(5), median, mode]),
  T('c07_ict', 'sheet', 'স্প্রেডশিট ও তথ্যের একক', [sheet, bytes]),
  T('c08_math', 'profit', 'মুনাফা', [profit, interest(), compound()]), T('c08_math', 'alg', 'বীজগণিতীয় সূত্র ও উৎপাদক', [expand, factor, aPlusB]), T('c08_math', 'sim', 'সরল সহসমীকরণ', simul), T('c08_math', 'set', 'সেট', [setUnion, subsets]), T('c08_math', 'pyth', 'পিথাগোরাসের উপপাদ্য', pyth), T('c08_math', 'circle', 'বৃত্ত', circle), T('c08_math', 'stat', 'তথ্য ও উপাত্ত', [average(6), median, mode]),
  T('c08_ict', 'bin', 'সংখ্যা পদ্ধতি ও স্প্রেডশিট', [b2d, d2b, sheet]),
  T('ssc_math', 'set', 'সেট ও ফাংশন', [setUnion, subsets]), T('ssc_math', 'alg', 'বীজগাণিতিক রাশি', [aPlusB, factor, expand]), T('ssc_math', 'log', 'সূচক ও লগারিদম', [power, logQ, expEq]), T('ssc_math', 'trig', 'ত্রিকোণমিতিক অনুপাত', [trigVal, trigTriangle]),
  T('ssc_math', 'eq', 'সমীকরণ', [linEq, simul]), T('ssc_math', 'series', 'সসীম ধারা', [apTerm, apSum, gpTerm]), T('ssc_math', 'mens', 'পরিমিতি', [circle, cylinder, triArea(id), pyth]), T('ssc_math', 'stat', 'পরিসংখ্যান', [average(6), median, mode]),
  T('ssc_ict', 'byte', 'তথ্যের একক ও স্প্রেডশিট', [bytes, sheet]),
  T('ssc_higher_math', 'poly', 'বহুপদী ও ভাগশেষ উপপাদ্য', remThm), T('ssc_higher_math', 'exp', 'সূচকীয় ও লগারিদমীয় সমীকরণ', [expEq, logQ]), T('ssc_higher_math', 'inf', 'অসীম ধারা', infGp), T('ssc_higher_math', 'coord', 'স্থানাঙ্ক জ্যামিতি', [slope, dist]), T('ssc_higher_math', 'binom', 'সমাবেশ ও দ্বিপদী সহগ', comb), T('ssc_higher_math', 'prob', 'সম্ভাবনা', prob),
  T('ssc_physics', 'ch02', 'গতি', [motionV, motionS], 'ssc_physics_ch02'), T('ssc_physics', 'ch03', 'বল', [force, momentum], 'ssc_physics_ch03'), T('ssc_physics', 'ch04', 'কাজ, ক্ষমতা ও শক্তি', [kinetic, potential, powerQ, efficiency], 'ssc_physics_ch04'), T('ssc_physics', 'ch05', 'পদার্থের অবস্থা ও চাপ', [pressure, density, liquidP], 'ssc_physics_ch05'),
  T('ssc_physics', 'ch06', 'বস্তুর ওপর তাপের প্রভাব', [heat, tempConv], 'ssc_physics_ch06'), T('ssc_physics', 'ch07', 'তরঙ্গ ও শব্দ', [wave, period, echo], 'ssc_physics_ch07'), T('ssc_physics', 'ch09', 'আলোর প্রতিসরণ', [lens, refr], 'ssc_physics_ch09'), T('ssc_physics', 'ch11', 'চল বিদ্যুৎ', [ohm, resist, ePower], 'ssc_physics_ch11'),
  T('ssc_chemistry', 'mole', 'মোল ও রাসায়নিক গণনা', [molar, moles]), T('ssc_chemistry', 'atom', 'পরমাণুর গঠন', [neutrons, ions]), T('ssc_chemistry', 'conc', 'দ্রবণের ঘনমাত্রা', molarity),
  T('ssc_accounting', 'eq', 'হিসাব সমীকরণ', accEq), T('ssc_accounting', 'gross', 'মোট মুনাফা ও নিট বিক্রয়', [gross, netSales]), T('ssc_finance_banking', 'time', 'অর্থের সময়মূল্য', [compound(id), pv, interest(id)]),
  T('hsc_ict', 'conv', 'সংখ্যা পদ্ধতির রূপান্তর', [b2d, d2b, hexd, oct]), T('hsc_ict', 'arith', 'বাইনারি যোগ ও ২-এর পরিপূরক', [binAdd, twos]), T('hsc_ict', 'gate', 'লজিক গেইট', gate), T('hsc_ict', 'byte', 'ডেটার একক', bytes),
  T('hsc_higher_math', 'det', 'ম্যাট্রিক্স ও নির্ণায়ক', det), T('hsc_higher_math', 'vec', 'ভেক্টর', dot), T('hsc_higher_math', 'line', 'সরলরেখা ও বৃত্ত', [slope, dist, circleEq]), T('hsc_higher_math', 'comb', 'বিন্যাস ও সমাবেশ', comb), T('hsc_higher_math', 'diff', 'অন্তরীকরণ', deriv), T('hsc_higher_math', 'int', 'যোগজীকরণ', integ), T('hsc_higher_math', 'complex', 'জটিল সংখ্যা', complexMod), T('hsc_higher_math', 'poly', 'বহুপদী', remThm),
  T('hsc_physics', 'vec', 'ভেক্টর', [vecSum, dot]), T('hsc_physics', 'newton', 'নিউটনীয় বলবিদ্যা', [force, momentum, centripetal]), T('hsc_physics', 'work', 'কাজ, শক্তি ও ক্ষমতা', [kinetic, potential, powerQ]), T('hsc_physics', 'wave', 'তরঙ্গ', [wave, period]), T('hsc_physics', 'elec', 'চল তড়িৎ', [ohm, resist, ePower]),
  T('hsc_chemistry', 'ph', 'pH গণনা', ph), T('hsc_chemistry', 'conc', 'মোলারিটি ও লঘুকরণ', [molarity, dilution]), T('hsc_chemistry', 'mole', 'মোল গণনা', [moles, molar]),
  T('hsc_accounting', 'depr', 'অবচয়', depr), T('hsc_accounting', 'ratio', 'অনুপাত ও হিসাব সমীকরণ', [curRatio, accEq]), T('hsc_accounting', 'gross', 'আর্থিক বিবরণী', [gross, netSales]), T('hsc_fbi', 'time', 'অর্থের সময়মূল্য', [compound(id), pv, interest(id)]),
];
