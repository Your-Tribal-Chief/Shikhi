# Shikhi — Roadmap

Each phase ends with: CI green on GitHub Actions, a push to `main`, and a short test report.

| # | Phase | Key deliverables | Needs owner action |
|---|---|---|---|
| ✅ 1 | Audit & architecture | Repo skeleton, docs, licence, CI, Groq key check | Add `GROQ_API_KEY` secret (done by Claude on request) |
| ✅ 2 | Firebase | Project `shikhi-education` (Spark), Auth, Firestore `asia-southeast1`, schema doc, Security Rules + emulator tests, indexes | Sign in to Firebase console; download `google-services.json`; create service-account key and add it as a GitHub/Worker secret yourself |
| ✅ 3 | Android foundation | Gradle project, theme (Bangla font, light/dark), navigation, auth, registration, profile, class/subject browsing | — |
| ✅ 4 | Learning content | Chapters, MCQ bank, written Q&A, content bundles, ingestion pipeline, seed verified content | Review imported content |
| 5 | Exam engine | Worker `/exam/start` + `/exam/submit`, randomization, timer, review, history | Cloudflare account + API token as GitHub secret |
| 6 | Analytics & leaderboards | Dashboard charts, insights from real data, privacy-safe leaderboards with opt-out | — |
| 7 | AI tutor | Worker `/ai/chat`, rate limits, cache, error handling, chat UI, report button | — |
| 8 | Admin dashboard | React app on Pages, roles, CRUD, review queue, exam config, stats | Run first-admin workflow |
| 9 | Offline & polish | Room sync, conflict rules, accessibility, performance, App Check decision | — |
| 10 | QA & delivery | Full test run, security audit, signed release APK, docs | Create release keystore & add as GitHub secrets |

## Build strategy

The development workspace cannot reach Google's Maven/SDK servers, so all Android compilation,
lint, unit tests and APK builds run on **GitHub Actions**. Artifacts (APKs, test reports) are
downloaded from workflow runs.
