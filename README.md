# শিখি · Shikhi

A Class 1–12 learning, examination and AI-tutor platform for students in Bangladesh.
Bangla-first (English supported), built to run on free tiers.

> **Status:** Android app 1.0.0 works end to end (see [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md)).
> The admin dashboard, board questions and the shared AI tutor are not built yet; see [`docs/ROADMAP.md`](docs/ROADMAP.md).

## What the app does today

- Email and Google sign-in, class/group profile, Bangla (default) and English, light and dark theme
- 3,668 practice questions in 32 subjects whose answers are calculated by code; usable offline
- Daily challenge and weekly model test; the score is recomputed by Firestore Security Rules
- Custom timed tests with optional negative marking
- Leaderboards per class (today, week, month, all time) with opt-out; progress charts, streak and history
- AI tutor (Groq) with the student's own key, stored encrypted on the phone
- Daily reminder, account deletion from the app

Lessons, written answers and MCQs written by AI stay hidden until a person reviews them
(a Settings switch shows them, clearly marked as drafts).

## Repository layout

| Path | What |
|---|---|
| `android/` | Android app — Kotlin, Jetpack Compose, Material 3 |
| `scripts/bank/` | Generator and tests for the calculated question bank |
| `scripts/exams/` | Creates daily and weekly exam papers |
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
Every push runs unit tests, lint, a minified release build and an end-to-end test of that build on an emulator.
The unsigned release APK is on the `ci-apk` branch, screenshots are on `ci-screenshots`.

## Security

No secrets live in this repository. The Groq API key, Firebase service-account key and
signing keys are stored only as GitHub Actions / Cloudflare Worker secrets.
The Firebase client config (`google-services.json`) is public by design; data is protected by
Firestore Security Rules and server-side validation.

## License

[Apache License 2.0](LICENSE)
