// Builds daily and weekly exam papers for every class.
// This repository is public, so papers must not be derivable from it: the random stream is keyed
// with a secret that exists only in CI (see seed-exams.mjs).
import { createHmac } from 'node:crypto';
import { TOPICS } from '../bank/topics.mjs';

export const DAY = 86400000;
export const OFFSET = 6 * 3600000; // Bangladesh time, UTC+6
export const dayOf = (ms) => Math.floor((ms + OFFSET) / DAY);
export const weekOf = (day) => Math.floor((day + 5) / 7); // weeks start on Saturday
export const dayStart = (day) => day * DAY - OFFSET;
export const weekStartDay = (week) => week * 7 - 5;

export function secureRng(secret, id) {
  let counter = 0;
  let buf = Buffer.alloc(0);
  const next = () => {
    if (buf.length < 6) buf = createHmac('sha256', secret).update(`${id}:${counter++}`).digest();
    const v = buf.readUIntBE(0, 6) / 2 ** 48;
    buf = buf.subarray(6);
    return v;
  };
  const int = (lo, hi) => lo + Math.floor(next() * (hi - lo + 1));
  const pick = (a) => a[int(0, a.length - 1)];
  const shuffle = (a) => {
    const o = [...a];
    for (let i = o.length - 1; i > 0; i--) { const j = int(0, i); [o[i], o[j]] = [o[j], o[i]]; }
    return o;
  };
  return { next, int, pick, shuffle };
}

const pad = (c) => String(c).padStart(2, '0');
export function subjectsFor(classLevel, weekly) {
  if (classLevel <= 2) return weekly ? [`c${pad(classLevel)}_math`, `c${pad(classLevel)}_bangla`, `c${pad(classLevel)}_english`] : [`c${pad(classLevel)}_math`];
  if (classLevel <= 8) return [`c${pad(classLevel)}_math`];
  if (classLevel <= 10) return ['ssc_math'];
  return ['hsc_ict']; // compulsory for every HSC group
}

const KEYS = ['a', 'b', 'c', 'd'];

export function buildPaper(secret, id, { classLevel, weekly }) {
  const R = secureRng(secret, id);
  const subjects = subjectsFor(classLevel, weekly);
  const topics = TOPICS.filter((t) => subjects.includes(t.subject));
  const count = weekly ? (classLevel <= 3 ? 15 : 25) : classLevel <= 2 ? 5 : 10;
  const order = R.shuffle(topics);
  const questions = [];
  const answers = {};
  const explanations = {};
  const seen = new Set();
  for (let i = 0, tries = 0; questions.length < count && tries < 2000; tries++) {
    const topic = order[i % order.length];
    const q = (Array.isArray(topic.gens) ? R.pick(topic.gens) : topic.gens)(R);
    if (!q || q.wrong.length !== 3 || seen.has(q.text) || new Set([q.answer, ...q.wrong]).size !== 4) continue;
    if (!q.check) throw new Error(`self-check failed: ${q.text}`);
    seen.add(q.text);
    const slot = `s${pad(questions.length + 1)}`;
    const opts = R.shuffle([q.answer, ...q.wrong]);
    questions.push({ slot, text: { bn: q.text }, options: opts.map((o, k) => ({ key: KEYS[k], bn: o })), topic: topic.title });
    answers[slot] = KEYS[opts.indexOf(q.answer)];
    explanations[slot] = { bn: q.why };
    i++;
  }
  if (questions.length !== count) throw new Error(`${id}: only ${questions.length} questions`);
  return { subjectId: subjects[0], questions, answers, explanations };
}

/** Every paper that should exist for the days [from, from + days). */
export function schedule(fromDay, days) {
  const out = [];
  for (let c = 1; c <= 12; c++) {
    for (let d = fromDay; d < fromDay + days; d++) {
      out.push({ id: `d${d}_c${c}`, classLevel: c, weekly: false, opens: dayStart(d), closes: dayStart(d + 1), durationSec: c <= 2 ? 480 : c <= 8 ? 720 : 900 });
    }
    for (let w = weekOf(fromDay); w <= weekOf(fromDay + days - 1); w++) {
      const s = weekStartDay(w);
      out.push({ id: `w${w}_c${c}`, classLevel: c, weekly: true, opens: dayStart(s), closes: dayStart(s + 7), durationSec: c <= 3 ? 1200 : 2100 });
    }
  }
  return out;
}
