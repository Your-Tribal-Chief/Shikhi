# Test Report

Updated: 2026-12-13 · Commit range: Phase 1–4

All builds and tests run on GitHub Actions (the development workspace cannot reach Google's
Maven/SDK servers).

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

## Not yet tested (known gaps)
- Mathematical notation uses Unicode (10⁻⁶, MLT⁻²); LaTeX rendering is not implemented yet.
- Legacy ANSI Bangla (Bijoy/SutonnyMJ) PDFs are detected and flagged but not converted.
- Removing an item from the repository does not yet delete its Firestore document.
- On-device / emulator UI tests (registration, login, navigation) — planned for Phase 9–10.
- Google Sign-In on CI-built APKs: each CI run uses a fresh debug keystore, so its SHA-1 is not
  registered in Firebase. Email/Password works; Google Sign-In needs a fixed signing key (Phase 10).
- Worker, exam engine, AI tutor, admin dashboard — not built yet.
