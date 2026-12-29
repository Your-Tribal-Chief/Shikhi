# Shikhi — Roadmap

Each phase ends with: CI green on GitHub Actions, a push to `main`, and a short test report.

| # | Phase | Key deliverables | Needs owner action |
|---|---|---|---|
| ✅ 1 | Audit & architecture | Repo skeleton, docs, licence, CI, Groq key check | Add `GROQ_API_KEY` secret (done by Claude on request) |
| ✅ 2 | Firebase | Project `shikhi-education` (Spark), Auth, Firestore `asia-southeast1`, schema doc, Security Rules + emulator tests, indexes | Sign in to Firebase console; download `google-services.json`; create service-account key and add it as a GitHub/Worker secret yourself |
| ✅ 3 | Android foundation | Gradle project, theme (Bangla font, light/dark), navigation, auth, registration, profile, class/subject browsing | — |
| ✅ 4 | Learning content | Chapters, MCQ bank, written Q&A, content bundles, ingestion pipeline, seed verified content | Review imported content |
| ✅ 5 | Exam engine | Daily/weekly exams graded by Firestore Security Rules (no Worker needed), custom tests, timer, review, history | — |
| ✅ 6 | Analytics & leaderboards | Progress charts, insights from real data, privacy-safe leaderboards with opt-out | — |
| ◐ 7 | AI tutor | Done: chat UI, own key, limits, report. Open: shared tutor through a Worker (`app_config/ai.workerUrl`) | Cloudflare account ID + API token as GitHub secrets |
| 8 | Admin dashboard | React app on Pages, roles, CRUD, review queue, exam config, stats | Run first-admin workflow |
| ◐ 9 | Offline & polish | Done: offline bank, practice sync, reminder. Open: accessibility audit, App Check decision | — |
| ◐ 10 | QA & delivery | Done: end-to-end test, signed 1.0.0 APK. Open: Play Store release | — |

## Build strategy

The development workspace cannot reach Google's Maven/SDK servers, so all Android compilation,
lint, unit tests and APK builds run on **GitHub Actions**. Artifacts (APKs, test reports) are
downloaded from workflow runs.
