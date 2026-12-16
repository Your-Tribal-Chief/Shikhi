# Content guide

Content lives in the repository and is published to Firestore by `.github/workflows/content.yml`.

```
content/subjects/<subjectId>/
  chapters.json                 chapter list (+ review status)
  mcq/<chapterId>.json          MCQs
  written/<chapterId>.json      written / creative questions
  topics/<chapterId>.json       lesson notes (small Markdown subset)
```

## Review policy (enforced by `scripts/content/lib.mjs`)

| Item | Published only when |
|---|---|
| Chapter | `review.method = "human"` with `by` and `at`, **or** `"source_check"` with an `https` URL of a public source that shows the chapter |
| MCQ, written question, lesson | `review.method = "human"` with `by` (reviewer name) and `at` (date) **and** its chapter is published |

Everything else is written with `status: "pending_review"` (students cannot read it) and listed in
`import_queue` for administrators. AI-drafted written answers stay labelled `ai_suggestion` until a human
verifies them, and are then shown as "verified model answer (not an official board answer)".

Board questions (`qKind: "board"`) must carry `board`, `year` and `source.url`. Never invent them.

### How to approve an item
Check the question and answer against the textbook or an official source, then change
```json
"review": { "method": "pending" }
```
to
```json
"review": { "method": "human", "by": "Your Name", "at": "2026-12-13" }
```
Commit to `main` (or merge a PR). CI validates and publishes.

## MCQ format
```json
{
  "id": "<chapterId>_q001",
  "text": { "bn": "প্রশ্ন", "en": "optional" },
  "options": [{ "key": "a", "bn": "…" }, { "key": "b", "bn": "…" }, { "key": "c", "bn": "…" }, { "key": "d", "bn": "…" }],
  "answer": "b",
  "explanation": { "bn": "…" },
  "difficulty": "easy | medium | hard",
  "visibility": "practice | exam",
  "qKind": "general | important | board | model_test",
  "topic": "…",
  "source": { "type": "original | extracted", "title": "…", "url": "https://…" },
  "review": { "method": "pending" }
}
```
`visibility: "exam"` answers are stored only in `answer_keys` (never readable by students) and are
not included in offline bundles.

## Ingestion pipeline (`content-pipeline/`)

```bash
cd content-pipeline && pip install -r requirements.txt
# 1. Download a permitted source (allowlist in sources.json + robots.txt check)
python -m shikhi_pipeline fetch https://www.nctb.gov.bd/<file>.pdf
# 2. Extract and parse MCQs into a review file
python -m shikhi_pipeline ingest --input downloads/<file>.pdf --subject ssc_physics \
  --chapter ssc_physics_ch02 --source-title "…" --source-url "https://…" \
  --content-root ../content/subjects --out ../content/review/ssc_physics_ch02.review.json
```
The parser handles numbered questions, ক/খ/গ/ঘ and a–d options (inline or one per line), inline
answers (`উত্তর: গ`) and answer tables (`১.গ ২.ক ৩.খ`), and board/year tags (`[ঢাকা বোর্ড ২০১৯]`,
`ঢা. বো. '১৭`, `Dhaka Board 2019`). It flags missing answers, wrong option counts, near-duplicates of
existing questions, and legacy ANSI-font (Bijoy/SutonnyMJ) text, which must be converted or OCR'd.
Every item is `review: pending` and flagged `answer_unverified`.

### Running ingestion in GitHub Actions
Actions → **Ingest source** → Run workflow, with the PDF URL (must be on an allowlisted domain), subject,
chapter, title and optional page range. The output (review JSON + extracted text) is pushed to a branch
`ingest/<chapter>[-p<pages>]`. PDFs without a text layer (e.g. the NCTB 2026 books) are OCR'd automatically
with Tesseract (`ben+eng`); OCR'd items are flagged `ocr` and need careful correction.

Legacy Bijoy/SutonnyMJ text is converted to Unicode automatically (`converted_from_legacy`); items containing
glyphs the converter does not know are flagged `conversion_partial`.

Respect each site's terms and licence. Do not import copyrighted guidebooks or paid question banks;
store a reference in `content_sources` instead.
