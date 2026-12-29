# Test Report

Updated: 2026-12-29 · Version 1.0.0 (2)

All builds and tests run on GitHub Actions (the development workspace cannot reach Google's
Maven/SDK servers).

## Version 1.0.0

| Suite | Result |
|---|---|
| Question bank (`node --test scripts/bank`) | ✅ 6 / 6 |
| Exam papers (`node --test scripts/exams`) | ✅ 3 / 3 |
| Firestore Security Rules (emulator) | ✅ 50 / 50 |
| Android unit tests, lint, R8 release build, APK secret scan | ✅ in every Android CI run |
| End-to-end test of the release build, API 30 emulator, live Firebase project | see the latest Android CI run |

The end-to-end test registers a new student, practises, takes the daily exam, compares the server
result with the leaderboard, opens progress, asks the AI tutor, signs out and in, deletes the account
and checks on the server that it is gone. It removes everything it created.

Found and fixed by this test: account deletion refused right after a fresh sign-in; multi-line
formulas shown as raw LaTeX in tutor replies; unreadable status bar with the in-app dark theme.

Not tested: real phones, Android versions other than API 30, Google sign-in with a real account,
the reminder notification, a full weekly exam, many students at once.

Known limit: after submitting, a modified client can read the answer key of that exam. It cannot
change its own score, but it could pass answers on while the exam is still open.

## Environment checks (manual workflows)

| Check | Result |
|---|---|
| Groq key — `GET /models` | ✅ HTTP 200 |
| Groq chat (Bangla) — `openai/gpt-oss-120b`, `qwen/qwen3.8-27b`, `openai/gpt-oss-20b` | ✅ HTTP 200, correct Bangla answers |
| Groq account limits (per model, from response headers) | 1,000 requests/day · 8,000 tokens/minute |
| Firebase project / package / web OAuth client | ✅ `shikhi-education`, `com.shikhi.education`, present |
| Firestore database | ✅ `(default)`, Native, `asia-southeast1` |
| Auth providers | ✅ Email/Password, Google |
| Deployed rules == `firebase/firestore.rules` | ✅ match |
| Billing (Spark) | ⚠ not readable by the service account (HTTP 403); owner should confirm in console |

## Firestore Security Rules (emulator) — 36 / 36 passed
Covers: own-profile create/update, role self-assignment blocked, stats/marks writes blocked,
class/group validation, cross-user reads blocked, unverified offline practice only, exam questions
cannot contain answers, unverified content cannot be published, answer keys hidden from students,
score/attempt/progress tampering blocked (even for editors), leaderboard/AI-usage writes blocked,
admin-only config, append-only admin logs, report spoofing blocked, default deny.

## Android (Phase 3)

| Step | Result |
|---|---|
| Kotlin compile (debug + release) | ✅ |
| Unit tests (`testDebugUnitTest`) — 17 tests: validators, curriculum/group rules, Firestore mappers, Room list encoding, Bangla digits | ✅ all passed |
| Android Lint (`lintDebug`, abortOnError) | ✅ no errors |
| Debug APK | ✅ 24 MB, `com.shikhi.education` 0.1.0 (1), label শিখি |
| Release APK (R8 + resource shrinking, unsigned) | ✅ 3.8 MB |
| APK secret scan (Groq keys, PEM private keys, service-account JSON) | ✅ none found |

### Bugs found and fixed during Phase 3
1. `WindowInsets.navigationBars` extension not imported → compile error (fixed).
2. CI: `android-actions/setup-android` failed on a removed SDK package → use runner's preinstalled SDK.
3. CI: Maven Central HTTP 429 → Google Maven Central mirror + retries.
4. CI: APK secret scanner false positive (library PEM header string) and wrong pipeline exit status → fixed.

## Phase 4 — content

| Suite | Result |
|---|---|
| Content library (`node --test`) — review policy, validation, duplicates, verified-only publishing, exam answers kept out of client docs/bundles, bundle versioning, repo content validity | ✅ 12 / 12 |
| Ingestion pipeline (`pytest`) — inline/multiline options, inline answers and answer tables, board/year only when present, missing answers flagged not guessed, legacy-font detection, dedupe, fetch allowlist/https/robots | ✅ 9 / 9 |
| Android unit tests — now 28 (adds practice selection, weighting, option-shuffle answer mapping, grading with negative marking, stats updates, bundle mapping + JSON cache round-trip, Markdown parsing) | ✅ all passed |
| Content publish to Firestore | ✅ 107 writes; 1 chapter published (source-checked); 20 MCQs, 4 written, 1 lesson in `pending_review` awaiting a human reviewer |

Bug fixed: pipeline swallowed the last question when an answer table followed it; Android compile error from an experimental Material API (opted in).

## Limitation fixes (2026-12-16)

| Area | Change | Verified by |
|---|---|---|
| Math notation | `$…$` LaTeX subset (powers, subscripts, \frac, \sqrt, Greek, operators, accents) rendered as styled text in lessons, questions, options, explanations and written answers | 6 new unit tests (`MathFormatTest`) ✅ |
| Legacy Bangla fonts | Own Bijoy/SutonnyMJ → Unicode converter (letters, vowel signs with reordering, reph, common conjuncts); unconverted glyphs counted and flagged `conversion_partial` | 13 converter/parser tests ✅ (pipeline total 25) |
| Scanned PDFs | OCR fallback (Tesseract `ben+eng`) when a PDF has no usable text layer | Real run on the NCTB 2026 Physics book ✅ |
| Ingestion where sources are reachable | `ingest-source.yml` runs fetch → OCR/extract → parse in GitHub Actions and pushes `ingest/<chapter>` review branches | 3 real runs ✅ |
| Offline practice sync | Results upload to `users/{uid}/practice_results` (always `verified: false`), retried on next sign-in; create-only rule respected | Unit test for rule-permitted fields ✅ |
| Removed content | Items deleted from the repo are archived (hidden), never hard-deleted | Content test ✅ (13/13) |
| Google Sign-In on CI builds | CI signs debug/release with a shared key from secrets and prints SHA-1/SHA-256 | Needs owner to add the key secrets |
| On-device check | Emulator smoke test: install, launch, no crash, Bangla login screen in UI hierarchy, screenshot | API 30 emulator ✅ |

### Findings from the official NCTB 2026 Physics textbook
- The PDF has no usable text layer (≈800 characters for the whole book), so OCR is required.
- Its table of contents lists **13 chapters**; the earlier 14-chapter draft list was wrong in several titles.
  The chapter list was corrected and published with the NCTB source link; the old chapter 14 is archived.
- Chapter 1 exercises (MCQ, creative, short questions) were OCR'd into a review branch. The textbook prints no
  answers, so every item is flagged `missing_answer`; nothing was published.

Bugs found and fixed: downloaded PDFs without a `.pdf` extension were read as text; the first Compose
instrumented test hung waiting for UI idleness (replaced with a time-bounded adb smoke test).

## Not yet tested (known gaps)
- Math rendering covers common notation only (no matrices, multi-line equations or true stacked fractions).
- The Bijoy converter covers common glyphs; rarer conjunct glyphs are flagged for manual correction.
- Bangla OCR quality is moderate; OCR'd items need careful human correction.
- Emulator test covers launch and the login screen; signed-in flows still need a test account.
- On-device / emulator UI tests (registration, login, navigation) — planned for Phase 9–10.
- Google Sign-In on CI-built APKs: each CI run uses a fresh debug keystore, so its SHA-1 is not
  registered in Firebase. Email/Password works; Google Sign-In needs a fixed signing key (Phase 10).
- Worker, exam engine, AI tutor, admin dashboard — not built yet.
