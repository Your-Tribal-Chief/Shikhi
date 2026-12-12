# Shikhi — System Architecture

Status: **Phase 1 proposal** (2026-12-12). Decisions marked *(open)* are revisited in the phase noted.

## 1. Goals and constraints

- Class 1–12 learning, MCQ practice, exams, written Q&A, analytics, leaderboards, AI tutor, admin dashboard.
- Bangla is the default UI and content language; English is supported.
- **Free tier only.** Firebase stays on the Spark plan. No paid service is enabled without the owner's explicit approval.
- Initial audience ≈ 100 students; the design must scale without a rewrite.
- Exam scores and leaderboards must be tamper-proof: the Android client is never trusted for grading.

## 2. Components

```
┌──────────────────┐     Firebase Auth (ID token)      ┌─────────────────────────┐
│ Android app      │──────────────────────────────────▶│ Cloudflare Worker "api" │
│ Kotlin/Compose   │  /exam/start  /exam/submit         │  - verifies ID tokens   │
│ Room + DataStore │  /ai/chat     /me/...              │  - generates attempts   │
└───────┬──────────┘                                    │  - grades server-side   │
        │ read-only (rules)                             │  - Groq proxy + limits  │
        ▼                                               └──────┬─────────┬────────┘
┌──────────────────┐   service-account OAuth (REST)            │         │
│ Cloud Firestore  │◀──────────────────────────────────────────┘         ▼
│ asia-southeast1  │                                             ┌──────────────┐
└───────▲──────────┘                                             │ Groq API     │
        │ admin role (custom claim) + rules                      └──────────────┘
┌───────┴──────────┐        ┌───────────────────────────────┐
│ Admin dashboard  │        │ Content pipeline (Python, CLI) │
│ React + TS, Pages│        │ fetch → extract → parse → stage│
└──────────────────┘        └───────────────────────────────┘
```

| Component | Tech | Hosting (free) |
|---|---|---|
| Android app | Kotlin, Jetpack Compose, Material 3, MVVM, Hilt, Navigation Compose, Coroutines/Flow, Room, DataStore, Retrofit + kotlinx.serialization | APK (GitHub Releases) |
| Backend API | Cloudflare Worker (TypeScript), `jose` for JWT | Cloudflare Workers free plan |
| Database | Cloud Firestore (Native mode), region `asia-southeast1` (Singapore) | Firebase Spark |
| Auth | Firebase Authentication (Email/Password, Google) | Firebase Spark |
| Push | Firebase Cloud Messaging (topic-based) | Free |
| Admin dashboard | React, TypeScript, Vite, Firebase JS SDK | Cloudflare Pages |
| Static assets (diagrams/images) | Files served from Cloudflare Pages | Free |
| CI/CD | GitHub Actions (build, unit tests, lint, rules tests, APK) | Free for public repos |

### Why a Worker instead of Cloud Functions
Cloud Functions requires the Blaze plan. A Worker can do everything the trusted backend needs on the free plan:

1. **Verify Firebase ID tokens** — RS256 signature against Google's public JWKS
   (`securetoken@system.gserviceaccount.com`), plus `aud = <projectId>`,
   `iss = https://securetoken.google.com/<projectId>`, `exp`, `iat`, `auth_time`, non-empty `sub`.
2. **Act as a privileged Firestore client** — mint an OAuth access token from a service-account
   key stored as a Worker secret, then call the Firestore REST API. Privileged access bypasses
   Security Rules, so it can read answer keys and write verified results that clients cannot.
3. **Proxy Groq** with the API key held only as a Worker secret.

## 3. Exam security model

**Answer-key separation**

- `questions/{id}` (client-readable when published) never contains the correct answer for
  questions with `visibility = "exam"`.
- `answer_keys/{chapterId}` holds `{questionId: correctOptionKey, explanation}` maps.
  Rules: `allow read, write: if false` → only the Worker (service account) can read.
- Questions with `visibility = "practice"` ship their answer in the downloadable practice bundle,
  so offline self-practice works. Offline practice results are labelled **unverified** and never
  reach leaderboards.

> Trade-off to keep in mind: anything downloadable for offline self-grading is, by definition,
> readable by the student. Ranked exams, model tests and daily challenges therefore draw only
> from `exam`-visibility questions (or from both pools, accepting that practice-pool answers are
> learnable — which is fine for learning, but such exams are marked "practice-ranked").

**Attempt lifecycle** (all transitions done by the Worker)

1. `POST /exam/start {examId | config}` → Worker validates the exam is open and the user is
   eligible, picks questions (§4), shuffles options, and writes an immutable snapshot to
   `exam_attempts/{attemptId}` (`status = "in_progress"`, `startedAt`, `deadline`, ordered
   question IDs, per-question option permutation). Returns the questions **without** answers.
2. The app stores the snapshot in Room; answers are kept locally during the exam. Nothing is
   re-randomized mid-attempt.
3. `POST /exam/submit {attemptId, answers}` → Worker checks: token owner == attempt owner,
   `status == "in_progress"`, submission time ≤ `deadline + grace`, question IDs match the
   snapshot exactly, each option key is in the allowed set. It then grades against
   `answer_keys`, applies negative marking, and in one Firestore `commit` (transaction):
   sets `status = "graded"`, writes `exam_results/{attemptId}`, updates `student_progress`,
   `daily_stats`, and leaderboard aggregates. A second submit finds `status == "graded"` and
   returns the stored result (idempotent).
4. Review (correct answers + explanations) is returned only when `now ≥ exam.answerReleaseAt`.

Clients have **no write access** to `exam_attempts`, `exam_results`, `student_progress`,
`daily_stats`, `leaderboards`, `ai_usage`, roles, or any content collection.

## 4. Randomization

Done in the Worker with `crypto.getRandomValues`:

- Candidate pool = published questions matching class/subject/chapter/difficulty filters, read from
  a compact per-chapter index doc `question_index/{chapterId}` (IDs + difficulty + flags) to keep
  reads to 1 per chapter instead of 1 per question.
- Mode filters: *New* (not in the user's `seen` set), *Incorrect* (in the user's `wrong` set),
  *Important*, *All*, *Random*, *Revision*.
- Weighted sampling without replacement: unseen ×3, seen-wrong ×2, seen-right ×1; questions from
  the user's last 2 attempts get ×0.25. Never excluded permanently.
- Difficulty mix honoured per exam config (e.g. 30/50/20 easy/medium/hard), with fallback to the
  nearest difficulty when a bucket is short.
- Fisher–Yates shuffle for question order and per-question option order; the permutation is stored
  in the snapshot so results are reproducible.

The same algorithm is implemented in Kotlin for offline practice and both are unit-tested against
shared fixtures.

## 5. AI tutor

`Android → POST /ai/chat → Worker → Groq → Worker → Android`

- Auth: Firebase ID token required.
- Validation: message ≤ 3,000 chars, conversation context trimmed, JSON schema-checked.
- Limits (configurable in `app_config/ai`): 10 requests / student / day (counter document
  `ai_usage/{uid}_{yyyymmdd}` updated in a transaction), `max_tokens ≈ 800`, 25 s timeout.
- Groq `429` → friendly Bangla message; retry hints from `retry-after` are passed to the app.
  No silent fallback to any paid provider.
- Context: class, group, subject, chapter, topic, question, chosen answer, verified answer,
  official explanation. A system prompt fixes tone (Bangla, age-appropriate by class), forbids
  claiming board-official status, and asks the model to state uncertainty.
- Cache: "explain this MCQ" responses are cached by hash(questionId, chosenOption, language,
  classLevel) in the Workers Cache API.
- Privacy: conversation text is not logged by the Worker. Stored history (`ai_conversations`) is
  per-user, readable only by its owner and capped in size.
- Students can report an answer (`ai_reports`) for admin review.

## 6. Roles and admin

- Roles are Firebase Auth **custom claims** (`role: "admin" | "editor"`), set only by the Worker
  (Identity Toolkit REST with the service account). Clients cannot set them; profile docs carry no
  trusted role field.
- First admin: owner runs a one-off GitHub Actions workflow (`workflow_dispatch`, input = email)
  that uses the service-account secret to set the claim. No default password exists.
- Firestore rules: content collections are writable only when
  `request.auth.token.role in ['admin','editor']`; `admin_logs` is append-only by admins.

## 7. Free-tier budget (Spark, per day)

| Resource | Spark limit | Expected for 100 students |
|---|---|---|
| Firestore reads | 50,000 | Bundled content + Room cache + `question_index` docs keep this ≈ 5–15k |
| Firestore writes | 20,000 | ≈ 10 writes per graded exam → ~2k |
| Firestore storage | 1 GiB | Text-only content fits comfortably |
| Worker requests | 100,000 | Well under |
| Auth | Email/Google: no daily cap for this size | — |

Content is delivered as **bundles** (`content_bundles/{subjectId}_v{n}`, ≤ ~800 KB each) so a
student downloads a subject once and works offline; only version numbers are polled afterwards.

## 8. Known limitations (verified)

- **Cloud Storage for Firebase is unavailable on Spark** — images/diagrams are served as static
  files from Cloudflare Pages instead. Admin upload path *(open, Phase 8)*: Worker commits to the
  repo's `assets/` folder, or Worker → Cloudflare KV.
- **App Check / Play Integrity** may not attest APKs installed outside Google Play. App Check will
  run in *monitor* mode first; enforcement is decided in Phase 9 *(open)*.
- **Content import:** many NCTB PDFs use legacy (non-Unicode) Bangla fonts; extraction may need
  ANSI→Unicode conversion or OCR. Imported items stay `status = "pending_review"` until an admin
  verifies them. No board/year/source is ever invented.

## 9. Repository layout (target)

```
android/            Android app (Gradle, Kotlin DSL)
worker/             Cloudflare Worker (TypeScript, vitest)
admin/              Admin dashboard (React + TS + Vite)
firebase/           firestore.rules, firestore.indexes.json, rules tests (emulator)
content-pipeline/   Python ingestion + verification tooling
content/            Verified seed content (JSON) + assets/
docs/               Architecture, schema, setup guides, test reports
.github/workflows/  CI
```
