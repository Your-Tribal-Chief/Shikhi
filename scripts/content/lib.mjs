// Content validation and publish planning for repository content (content/subjects/**).
// Pure functions: no Firebase imports, so everything here is unit-testable.
import { createHash } from 'node:crypto';
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join } from 'node:path';

export const DIFFICULTIES = ['easy', 'medium', 'hard'];
export const VISIBILITIES = ['practice', 'exam'];
export const Q_KINDS = ['general', 'board', 'important', 'model_test'];
export const WRITTEN_TYPES = ['short', 'broad', 'creative', 'knowledge', 'comprehension', 'application', 'higher_order'];
const ID_RE = /^[a-z0-9_]+$/;

// ---------- review policy ----------

/** Structure (chapters) may be verified by a human or by checking a cited public source. */
export function chapterApproved(review) {
  if (!review) return false;
  if (review.method === 'human') return Boolean(review.by && review.at);
  if (review.method === 'source_check') return typeof review.url === 'string' && /^https:\/\//.test(review.url);
  return false;
}

/** Questions, answers and learning material must be verified by a named human reviewer. */
export function contentApproved(review) {
  return Boolean(review && review.method === 'human' && review.by && review.at);
}

// ---------- text normalization / duplicates ----------

const BN_DIGITS = '০১২৩৪৫৬৭৮৯';
export function normalizeText(s) {
  return String(s ?? '')
    .normalize('NFC')
    .replace(/[০-৯]/g, (d) => String(BN_DIGITS.indexOf(d)))
    .toLowerCase()
    .replace(/[\s‌‍]+/g, ' ')
    .replace(/[।?!.,;:'"“”‘’()[\]{}\-–—]/g, '')
    .trim();
}

export function shingles(s, n = 3) {
  const t = normalizeText(s).replace(/ /g, '');
  const out = new Set();
  for (let i = 0; i + n <= t.length; i++) out.add(t.slice(i, i + n));
  if (out.size === 0 && t) out.add(t);
  return out;
}

export function jaccard(a, b) {
  if (!a.size && !b.size) return 1;
  let inter = 0;
  for (const x of a) if (b.has(x)) inter++;
  return inter / (a.size + b.size - inter);
}

/** Key for duplicate detection: question text plus sorted option texts. */
export function mcqFingerprint(q) {
  const opts = (q.options ?? []).map((o) => normalizeText(o.bn)).sort().join('|');
  return createHash('sha256').update(`${normalizeText(q.text?.bn)}#${opts}`).digest('hex').slice(0, 16);
}

/** Finds exact duplicates (errors) and near duplicates (warnings, similarity >= threshold). */
export function findDuplicates(questions, threshold = 0.9) {
  const errors = [];
  const warnings = [];
  const seen = new Map();
  for (const q of questions) {
    const fp = mcqFingerprint(q);
    if (seen.has(fp)) errors.push(`duplicate MCQ: ${q.id} == ${seen.get(fp)}`);
    else seen.set(fp, q.id);
  }
  const sh = questions.map((q) => [q.id, shingles(q.text?.bn)]);
  for (let i = 0; i < sh.length; i++) {
    for (let j = i + 1; j < sh.length; j++) {
      const sim = jaccard(sh[i][1], sh[j][1]);
      if (sim >= threshold && sim < 1) warnings.push(`similar MCQ text (${sim.toFixed(2)}): ${sh[i][0]} ~ ${sh[j][0]}`);
    }
  }
  return { errors, warnings };
}

// ---------- validation ----------

function isLocalized(v) {
  return v && typeof v === 'object' && typeof v.bn === 'string' && v.bn.trim().length > 0;
}

export function validateMcq(q, chapterId) {
  const e = [];
  const where = q?.id ?? '(no id)';
  if (!ID_RE.test(q?.id ?? '')) e.push(`${where}: invalid id`);
  else if (!q.id.startsWith(`${chapterId}_`)) e.push(`${where}: id must start with ${chapterId}_`);
  if (!isLocalized(q.text)) e.push(`${where}: text.bn required`);
  if (!Array.isArray(q.options) || q.options.length < 2 || q.options.length > 6) e.push(`${where}: 2–6 options required`);
  else {
    const keys = q.options.map((o) => o.key);
    if (new Set(keys).size !== keys.length) e.push(`${where}: option keys must be unique`);
    if (q.options.some((o) => !/^[a-f]$/.test(o.key ?? '') || !String(o.bn ?? '').trim())) e.push(`${where}: each option needs key a–f and bn text`);
    const texts = q.options.map((o) => normalizeText(o.bn));
    if (new Set(texts).size !== texts.length) e.push(`${where}: duplicate option text`);
    if (!keys.includes(q.answer)) e.push(`${where}: answer must be one of the option keys`);
  }
  if (!DIFFICULTIES.includes(q.difficulty)) e.push(`${where}: difficulty must be ${DIFFICULTIES.join('|')}`);
  if (!VISIBILITIES.includes(q.visibility)) e.push(`${where}: visibility must be ${VISIBILITIES.join('|')}`);
  if (q.qKind && !Q_KINDS.includes(q.qKind)) e.push(`${where}: qKind must be ${Q_KINDS.join('|')}`);
  if (q.qKind === 'board' && (!q.board || !Number.isInteger(q.year) || !q.source?.url)) {
    e.push(`${where}: board questions need board, year and a source url (never invent them)`);
  }
  if (!q.source?.title) e.push(`${where}: source.title required`);
  return e;
}

export function validateWritten(w, chapterId) {
  const e = [];
  const where = w?.id ?? '(no id)';
  if (!ID_RE.test(w?.id ?? '')) e.push(`${where}: invalid id`);
  else if (!w.id.startsWith(`${chapterId}_`)) e.push(`${where}: id must start with ${chapterId}_`);
  if (!WRITTEN_TYPES.includes(w.qType)) e.push(`${where}: qType must be ${WRITTEN_TYPES.join('|')}`);
  if (!isLocalized(w.question)) e.push(`${where}: question.bn required`);
  if (typeof w.marks !== 'number' || w.marks <= 0 || w.marks > 100) e.push(`${where}: marks must be 0–100`);
  if (w.qType === 'creative') {
    if (!isLocalized(w.stimulus)) e.push(`${where}: creative question needs a stimulus`);
    if (!Array.isArray(w.parts) || w.parts.length === 0) e.push(`${where}: creative question needs parts`);
    else {
      const sum = w.parts.reduce((s, p) => s + (p.marks ?? 0), 0);
      if (sum !== w.marks) e.push(`${where}: parts marks (${sum}) must add up to ${w.marks}`);
      for (const p of w.parts) if (!p.label || !isLocalized(p.text)) e.push(`${where}: each part needs label and text`);
    }
  }
  if (!w.source?.title) e.push(`${where}: source.title required`);
  return e;
}

export function validateTopic(t, chapterId) {
  const e = [];
  const where = t?.id ?? '(no id)';
  if (!ID_RE.test(t?.id ?? '') || !t.id.startsWith(`${chapterId}_`)) e.push(`${where}: invalid id`);
  if (!isLocalized(t.title)) e.push(`${where}: title.bn required`);
  if (!isLocalized(t.material)) e.push(`${where}: material.bn required`);
  if (JSON.stringify(t.material).length > 200_000) e.push(`${where}: material too large`);
  return e;
}

// ---------- loading ----------

function readJson(path) {
  return JSON.parse(readFileSync(path, 'utf8'));
}

/** Loads content/subjects/<subjectId>/{chapters.json, mcq/, written/, topics/}. */
export function loadRepoContent(root = 'content/subjects') {
  if (!existsSync(root)) return [];
  return readdirSync(root, { withFileTypes: true })
    .filter((d) => d.isDirectory())
    .map((d) => {
      const dir = join(root, d.name);
      const meta = readJson(join(dir, 'chapters.json'));
      const byChapter = (sub, key) => {
        const out = {};
        const p = join(dir, sub);
        if (!existsSync(p)) return out;
        for (const f of readdirSync(p).filter((x) => x.endsWith('.json'))) {
          const j = readJson(join(p, f));
          out[j.chapterId] = [...(out[j.chapterId] ?? []), ...(j[key] ?? [])];
        }
        return out;
      };
      return {
        ...meta,
        mcq: byChapter('mcq', 'questions'),
        written: byChapter('written', 'questions'),
        topics: byChapter('topics', 'topics'),
      };
    });
}

// ---------- publish plan ----------

const stableJson = (v) => JSON.stringify(v, Object.keys(v).sort());

function versionOf(obj) {
  return createHash('sha256').update(JSON.stringify(obj)).digest('hex').slice(0, 12);
}

/**
 * Turns repository content into a list of Firestore writes. Only approved items are published;
 * everything else is written with status "pending_review" (invisible to students) and listed in
 * import_queue for administrators. Exam-visibility answers go to answer_keys only.
 */
export function buildPublishPlan(subjects) {
  const errors = [];
  const warnings = [];
  const writes = [];
  const stats = { chapters: 0, chaptersPublished: 0, mcq: 0, mcqPublished: 0, written: 0, writtenPublished: 0, topics: 0, topicsPublished: 0 };
  const allIds = new Set();
  const claim = (id) => {
    if (allIds.has(id)) errors.push(`duplicate id across content: ${id}`);
    allIds.add(id);
  };

  for (const subject of subjects) {
    const { subjectId, classLevels, curriculum } = subject;
    if (!ID_RE.test(subjectId ?? '')) { errors.push(`bad subjectId ${subjectId}`); continue; }
    if (!Array.isArray(classLevels) || !classLevels.length) { errors.push(`${subjectId}: classLevels required`); continue; }
    const classLevel = Math.min(...classLevels);
    const allMcq = Object.values(subject.mcq).flat();
    const dup = findDuplicates(allMcq);
    errors.push(...dup.errors);
    warnings.push(...dup.warnings);

    for (const ch of subject.chapters ?? []) {
      claim(ch.id);
      stats.chapters++;
      if (!ch.id?.startsWith(`${subjectId}_`)) errors.push(`${ch.id}: chapter id must start with ${subjectId}_`);
      if (!isLocalized(ch.title) || !Number.isInteger(ch.number)) errors.push(`${ch.id}: title.bn and integer number required`);
      const chapterOk = chapterApproved(ch.review);

      const mcqs = subject.mcq[ch.id] ?? [];
      const writtens = subject.written[ch.id] ?? [];
      const topics = subject.topics[ch.id] ?? [];
      for (const q of mcqs) { claim(q.id); errors.push(...validateMcq(q, ch.id)); }
      for (const w of writtens) { claim(w.id); errors.push(...validateWritten(w, ch.id)); }
      for (const t of topics) { claim(t.id); errors.push(...validateTopic(t, ch.id)); }

      // A question is only published when its chapter is published too.
      const pubMcq = chapterOk ? mcqs.filter((q) => contentApproved(q.review)) : [];
      const pubWritten = chapterOk ? writtens.filter((w) => contentApproved(w.review)) : [];
      const pubTopics = chapterOk ? topics.filter((t) => contentApproved(t.review)) : [];
      stats.mcq += mcqs.length; stats.mcqPublished += pubMcq.length;
      stats.written += writtens.length; stats.writtenPublished += pubWritten.length;
      stats.topics += topics.length; stats.topicsPublished += pubTopics.length;

      // ---- questions ----
      const answerKey = {};
      for (const q of mcqs) {
        const ok = pubMcq.includes(q);
        const doc = {
          classLevel, classLevels, subjectId, chapterId: ch.id,
          topic: q.topic ?? null,
          text: q.text,
          options: q.options,
          difficulty: q.difficulty,
          visibility: q.visibility,
          qKind: q.qKind ?? 'general',
          source: q.source,
          status: ok ? 'published' : 'pending_review',
          verified: ok,
          ...(q.board ? { board: q.board } : {}),
          ...(Number.isInteger(q.year) ? { year: q.year } : {}),
          ...(ok ? { verifiedBy: q.review.by, verifiedAt: q.review.at } : {}),
        };
        if (q.visibility === 'practice') {
          doc.correctOption = q.answer;
          if (q.explanation) doc.explanation = q.explanation;
        }
        // Answer keys for every question (practice too) so the Worker can grade any pool.
        answerKey[q.id] = { correctOption: q.answer, ...(q.explanation ? { explanation: q.explanation } : {}) };
        writes.push({ path: `questions/${q.id}`, data: { ...doc, contentOrigin: 'repo' } });
        writes.push(ok ? queueDone('mcq', q.id) : queueItem('mcq', q.id, subjectId, ch.id));
      }
      if (mcqs.length) writes.push({ path: `answer_keys/${ch.id}`, data: answerKey, replace: true });
      writes.push({
        path: `question_index/${ch.id}`,
        data: {
          subjectId, chapterId: ch.id, classLevels,
          items: pubMcq.map((q) => ({
            id: q.id,
            d: q.difficulty[0],
            v: q.visibility === 'exam' ? 'x' : 'p',
            imp: q.qKind === 'important' || q.qKind === 'board',
          })),
        },
        replace: true,
      });

      // ---- written ----
      for (const w of writtens) {
        const ok = pubWritten.includes(w);
        const aiDraft = w.source?.type === 'original' && /AI/i.test(w.source?.title ?? '');
        writes.push({
          path: `written_questions/${w.id}`,
          data: {
            classLevel, classLevels, subjectId, chapterId: ch.id,
            question: w.question, marks: w.marks, qType: w.qType,
            ...(w.stimulus ? { stimulus: w.stimulus } : {}),
            ...(w.parts ? { parts: w.parts } : {}),
            ...(w.modelAnswer ? { modelAnswer: w.modelAnswer } : {}),
            ...(w.board ? { board: w.board } : {}),
            ...(Number.isInteger(w.year) ? { year: w.year } : {}),
            answerSource: ok ? 'verified_model' : aiDraft ? 'ai_suggestion' : 'none',
            source: w.source,
            status: ok ? 'published' : 'pending_review',
            verified: ok,
            contentOrigin: 'repo',
          },
        });
        writes.push(ok ? queueDone('written', w.id) : queueItem('written', w.id, subjectId, ch.id));
      }

      // ---- topics ----
      for (const t of topics) {
        const ok = pubTopics.includes(t);
        writes.push({
          path: `topics/${t.id}`,
          data: {
            subjectId, chapterId: ch.id, title: t.title, material: t.material, order: t.order ?? 0,
            source: t.source, status: ok ? 'published' : 'pending_review', verified: ok,
            contentOrigin: 'repo',
          },
        });
        writes.push(ok ? queueDone('topic', t.id) : queueItem('topic', t.id, subjectId, ch.id));
      }

      // ---- offline bundle (published practice content only; never exam answers) ----
      const bundle = {
        chapterId: ch.id,
        subjectId,
        topics: pubTopics.map((t) => ({ id: t.id, title: t.title, material: t.material, order: t.order ?? 0 })),
        mcq: pubMcq.filter((q) => q.visibility === 'practice').map((q) => ({
          id: q.id, text: q.text, options: q.options, correctOption: q.answer,
          explanation: q.explanation ?? null, difficulty: q.difficulty, topic: q.topic ?? null,
          qKind: q.qKind ?? 'general',
        })),
        written: pubWritten.map((w) => ({
          id: w.id, qType: w.qType, marks: w.marks, question: w.question,
          stimulus: w.stimulus ?? null, parts: w.parts ?? null, modelAnswer: w.modelAnswer ?? null,
          board: w.board ?? null, year: w.year ?? null,
        })),
      };
      const version = versionOf(bundle);
      if (JSON.stringify(bundle).length > 900_000) errors.push(`${ch.id}: bundle exceeds 900 KB; split the chapter`);
      writes.push({ path: `content_bundles/${ch.id}`, data: { ...bundle, version }, replace: true });

      writes.push({
        path: `chapters/${ch.id}`,
        data: {
          subjectId, classLevels, classLevel, number: ch.number, title: ch.title, order: ch.order ?? ch.number,
          status: chapterOk ? 'published' : 'pending_review',
          bundleVersion: version,
          counts: { mcq: bundle.mcq.length, written: bundle.written.length, topics: bundle.topics.length },
          ...(curriculum ? { curriculum } : {}),
          ...(ch.review?.url ? { source: { url: ch.review.url } } : {}),
          contentOrigin: 'repo',
        },
      });
      if (chapterOk) stats.chaptersPublished++;
      writes.push(chapterOk ? queueDone('chapter', ch.id) : queueItem('chapter', ch.id, subjectId, ch.id));
    }
  }
  return { writes, errors, warnings, stats };
}

function queueItem(kind, refId, subjectId, chapterId) {
  return {
    path: `import_queue/${kind}_${refId}`,
    data: { kind, refId, subjectId, chapterId, reviewStatus: 'pending', reason: 'awaiting_human_review', origin: 'repo' },
  };
}

export const ARCHIVABLE = ['chapters', 'topics', 'questions', 'written_questions'];

/**
 * Documents previously published from the repository that no longer exist there.
 * They are archived (hidden from students), never hard-deleted, so history is preserved.
 */
export function staleDocs(existingByCollection, writes) {
  const planned = new Set(writes.filter((w) => !w.delete).map((w) => w.path));
  const out = [];
  for (const coll of ARCHIVABLE) {
    for (const id of existingByCollection[coll] ?? []) {
      const path = `${coll}/${id}`;
      if (!planned.has(path)) out.push(path);
    }
  }
  return out;
}

/** Removes a review-queue entry once the item is approved. */
function queueDone(kind, refId) {
  return { path: `import_queue/${kind}_${refId}`, delete: true };
}

export { stableJson };
