# শিখি · Shikhi

A Class 1–12 learning, examination and AI-tutor platform for students in Bangladesh.
Bangla-first (English supported), built to run on free tiers.

> **Status:** Phase 3 — Android foundation (auth, profile, navigation, subject browsing) builds and passes CI.
> Exams, AI tutor and admin dashboard are in progress.
> See [`docs/ROADMAP.md`](docs/ROADMAP.md).

## Features (planned)

- Class → Group → Subject → Chapter → Topic content hierarchy (NCTB curriculum)
- Chapter-wise MCQ bank, board questions, important questions, written / creative (সৃজনশীল) Q&A
- Randomized exams with server-side, tamper-proof grading
- Personal analytics (daily / weekly / monthly) and privacy-conscious leaderboards
- AI Tutor (Groq) behind a secure Cloudflare Worker, with per-student limits
- Offline practice with Room, synced when online
- Web admin dashboard for content, verification, exams and students

## Repository layout

| Path | What |
|---|---|
| `android/` | Android app — Kotlin, Jetpack Compose, Material 3 |
| `worker/` | Cloudflare Worker — auth verification, exam engine, AI proxy |
| `admin/` | Admin dashboard — React + TypeScript |
| `firebase/` | Firestore Security Rules, indexes, rules tests |
| `content-pipeline/` | Content ingestion and verification tools |
| `docs/` | Architecture, schema, setup and test reports |

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Roadmap](docs/ROADMAP.md)
- [Firestore schema](docs/FIRESTORE_SCHEMA.md)
- [Firebase setup (বাংলা)](docs/FIREBASE_SETUP.md)
- [Test report](docs/TEST_REPORT.md)
- [Content guide](docs/CONTENT_GUIDE.md)

## Building

The Android app is built by GitHub Actions (`.github/workflows/android.yml`). Locally:
put `google-services.json` in `android/app/`, then run `./gradlew :app:assembleDebug` from `android/`.
Debug APKs from CI are available under each workflow run's **Artifacts** (`shikhi-debug-apk`).

## Security

No secrets live in this repository. The Groq API key, Firebase service-account key and
signing keys are stored only as GitHub Actions / Cloudflare Worker secrets.
The Firebase client config (`google-services.json`) is public by design; data is protected by
Firestore Security Rules and server-side validation.

## License

[Apache License 2.0](LICENSE)
