# Firestore Schema

Database: `(default)`, Native mode, location `asia-southeast1` (Singapore).
Rules: [`firebase/firestore.rules`](../firebase/firestore.rules) · Indexes: [`firebase/firestore.indexes.json`](../firebase/firestore.indexes.json)

Legend for **Access**: `S` = student (signed in), `O` = owner only, `E` = editor/admin claim,
`A` = admin claim, `W` = Cloudflare Worker (service account, bypasses rules), `—` = nobody.

Dates used in document IDs are `yyyymmdd` in **Asia/Dhaka** time.
Localized text fields are maps: `{ bn: string, en?: string }`.

## Identity

### `users/{uid}` — private profile
| Field | Type | Notes |
|---|---|---|
| fullName | string 2–80 | |
| displayName | string 2–30 | Shown on leaderboards |
| classLevel | int 1–12 | |
| group | `science` \| `humanities` \| `business` \| null | Required for class 9–12, null otherwise |
| institution | string ≤120? | optional |
| photoUrl | string ≤500? | optional |
| leaderboardOptIn | bool | Default true; false hides the student from public boards |
| language | `bn` \| `en` | UI/AI language, default `bn` |
| notificationPrefs | map? | `{ dailyReminder: bool, newContent: bool, exams: bool, reminderHour: int }` |
| createdAt / updatedAt | timestamp | Must equal server time |

Access: read `O`/`A` · create/update `O` (validated, no extra keys) · delete `W` (account-deletion flow).
Email is **not** duplicated here (it lives in Firebase Auth). No role, marks or stats fields.

Subcollections:
- `practice_results/{id}` — offline practice summaries, `verified: false` enforced, create-only by `O`.
- `ai_conversations/{cid}` + `messages/{mid}` — written by `W`, read/delete by `O`.

### Roles
Custom claim `role: 'admin' | 'editor'` on the Auth token, set only by `W`
(first admin via the `provision-admin` workflow, Phase 8).

## Curriculum

| Collection | Key fields | Access |
|---|---|---|
| `classes/{c01..c12}` | `level:int`, `name:{bn,en}`, `hasGroups:bool`, `order` | read `S`, write `E` |
| `groups/{science\|humanities\|business}` | `name`, `classLevels:int[]` | read `S`, write `E` |
| `subjects/{subjectId}` | `classLevels:int[]`, `groups:string[]` (empty = all), `name`, `code`, `curriculum:{version,year}`, `status`, `order` | read `S` if published, write `E` |
| `chapters/{chapterId}` | `subjectId`, `classLevel`, `number`, `title`, `status`, `order`, `questionCounts:{mcq,written}` | same |
| `topics/{topicId}` | `chapterId`, `title`, `material:{bn,en}` (markdown), `status`, `order` | same |

ID convention: `c10_math`, `c10_math_ch03`, `c10_math_ch03_t02`.

## MCQ bank

### `questions/{qid}`
| Field | Type | Notes |
|---|---|---|
| classLevel, subjectId, chapterId, topicId? | | |
| text | map | `{bn, en?}`; may contain `$...$` LaTeX |
| options | list (2–6) | `[{key:'a', bn, en?, image?}]` |
| difficulty | `easy`\|`medium`\|`hard` | |
| visibility | `practice` \| `exam` | `exam` docs **must not** contain `correctOption`/`explanation` |
| correctOption | string | Required when `visibility == practice` |
| explanation | map? | practice only |
| qKind | `board`\|`important`\|`model_test`\|`general` | |
| board, year | string?, int? | Only when known from a cited source |
| source | map | `{title, url, sourceId}` |
| importance | map? | `{reason:'board_repeat'\|'syllabus', boards:[...] }` |
| image | string? | Path under the static assets site |
| status | `draft`\|`pending_review`\|`published`\|`archived` | publish requires `verified == true` |
| verified, verifiedBy, verifiedAt | bool, uid, timestamp | |
| createdAt, updatedAt | timestamp | |

### `answer_keys/{chapterId}` — `E`/`W` only
`{ [qid]: { correctOption: 'b', explanation: {bn, en?} } }` — one doc per chapter (1 read per grading).

### `question_index/{chapterId}` — `E`/`W` only
`{ items: [{ id, d: 'e'|'m'|'h', v: 'p'|'x', imp: bool }], updatedAt }` — used for random selection.

### `content_bundles/{subjectId}_v{n}` — read `S`
Pre-built practice bundles (≤ ~800 KB) for offline download; app polls `app_config/content` for versions.

## Written questions — `written_questions/{id}`
`classLevel, subjectId, chapterId, question{bn,en}, stimulus?{bn,en}` (for সৃজনশীল),
`parts?:[{label:'ক', marks, text}]`, `marks`, `qType` (`short|broad|creative|knowledge|comprehension|application|higher_order`),
`board?, year?`, `modelAnswer?{bn,en}`, `answerSource` (`verified_model|ai_suggestion|none`),
`source`, `status`, `verified`. Published docs cannot have `answerSource == ai_suggestion`.

## Exams

### `exams/{examId}` — config, read `S` if published, write `E`
`type` (`chapter|subject|full_syllabus|board|important|random|model_test|daily_challenge|timed|custom`),
`classLevel, group?, subjectId, chapterIds[]`, `questionCount, marksPerQuestion, negativeMark,
totalMarks, durationSec, passMarks, difficultyMix{easy,medium,hard}`, `pool` (`exam|practice|both`),
`opensAt, closesAt, answerReleaseAt`, `ranked: bool`, `status`.

### `exam_attempts/{attemptId}` — `W` writes, `O` reads
`userId, examId?, config (snapshot), questionIds[], optionOrder{qid:[keys]}, status (in_progress|graded|expired),
startedAt, deadline, submittedAt?`

### `exam_results/{attemptId}` — `W` writes, `O` reads
`userId, examId?, classLevel, subjectId, chapterIds, total, obtained, correct, incorrect, unanswered,
accuracy, durationSec, submittedAt, perQuestion[{qid, chosen, correct?, ok}]` (`correct` omitted until release), `ranked`.

## Analytics (all `W` writes, `O` reads)
- `student_progress/{uid}` — lifetime totals, streak, bestScore, avgScore, `bySubject{subjectId:{attempted,correct,exams}}`, `byChapter`, `seen` / `wrong` question-ID sets (capped).
- `daily_stats/{uid}_{yyyymmdd}` — `userId, date, exams, attempted, correct, marks, totalMarks, studySec, bySubject`.

## Leaderboards — `leaderboards/{scope}` (read `S`, `W` writes)
Scope IDs: `c{class}_{period}_{key}` e.g. `c10_daily_20261212`, `c10_weekly_2026W50`, `c10_monthly_202612`,
`c10_all`, `c10_subj_c10_math_monthly_202612`, `exam_{examId}`.
Doc: `{ entries:[{rank, uid, displayName, obtained, total, avgPct, accuracy, exams}] (top 50), stats:{count, avgPct, topPct}, updatedAt }`.
Only opted-in students and only server-graded `ranked` results are included. No emails or profile data.
A student's own rank comes from `GET /me/rank` on the Worker.

## AI
- `ai_usage/{uid}_{yyyymmdd}` — `userId, count, tokens` (`W`).
- `ai_reports/{id}` — student reports (`reporterUid == uid`, create-only), handled by `E`.

## Operations
- `content_sources/{id}` — `title, url, publisher, license, robotsChecked, notes` (`E`).
- `import_queue/{id}` — extracted items awaiting review: `raw, parsed, confidence, flags[], reviewStatus` (`E`).
- `admin_logs/{id}` — append-only audit (`actorUid == uid`, `at == request.time`).
- `app_config/{ai|content|exams|leaderboard}` — read `S`, write `A`.

## Read/write budget notes
- Students never list `questions` directly for exams; the Worker uses `question_index` (1 read/chapter).
- Practice content comes from `content_bundles` and is cached in Room.
- Leaderboards are pre-aggregated documents (1 read per board view).
