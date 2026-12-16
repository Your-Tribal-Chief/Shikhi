"""CLI: python -m shikhi_pipeline ingest --input FILE --chapter ID ... --out review.json"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from .dedupe import find_duplicate
from .extract import extract_text_info
from .fetch import fetch, load_allowlist
from .parse_mcq import parse_mcqs


def existing_questions(content_root: Path) -> dict[str, str]:
    out: dict[str, str] = {}
    for f in content_root.glob("*/mcq/*.json"):
        for q in json.loads(f.read_text(encoding="utf-8")).get("questions", []):
            out[q["id"]] = q["text"]["bn"]
    return out


def build_review_items(parsed, chapter_id: str, source: dict, existing: dict[str, str], start: int) -> list[dict]:
    items = []
    for i, q in enumerate(parsed):
        flags = list(q.flags) + ["answer_unverified"]
        dup = find_duplicate(q.text, existing)
        if dup:
            flags.append(f"duplicate_of:{dup[0]}:{dup[1]:.2f}")
        item = {
            "id": f"{chapter_id}_x{start + i:03d}",
            "text": {"bn": q.text},
            "options": [{"key": k, "bn": t} for k, t in q.options],
            "answer": q.answer,
            "difficulty": "medium",
            "visibility": "practice",
            "qKind": "board" if q.board else "general",
            "source": source,
            "review": {"method": "pending"},
            "pipeline": {"number": q.number, "confidence": q.confidence, "flags": flags},
        }
        if q.board:
            item["board"] = q.board
        if q.year:
            item["year"] = q.year
        items.append(item)
    return items


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(prog="shikhi_pipeline")
    sub = ap.add_subparsers(dest="cmd", required=True)

    f = sub.add_parser("fetch", help="download a permitted source")
    f.add_argument("url")
    f.add_argument("--allowlist", default=str(Path(__file__).parent.parent / "sources.json"))
    f.add_argument("--out", default="content-pipeline/downloads")

    g = sub.add_parser("ingest", help="extract and parse MCQs into a review file")
    g.add_argument("--input", required=True, help="PDF or UTF-8 text file")
    g.add_argument("--subject", required=True)
    g.add_argument("--chapter", required=True)
    g.add_argument("--source-title", required=True)
    g.add_argument("--source-url", default=None)
    g.add_argument("--content-root", default="content/subjects")
    g.add_argument("--start", type=int, default=1)
    g.add_argument("--out", required=True)
    g.add_argument("--pages", default=None, help="PDF page range, e.g. 12-30")
    g.add_argument("--text-out", default=None, help="also save the (converted) extracted text")
    g.add_argument("--ocr", choices=["auto", "always", "never"], default="auto")

    a = ap.parse_args(argv)
    if a.cmd == "fetch":
        print(json.dumps(fetch(a.url, load_allowlist(a.allowlist), a.out), ensure_ascii=False, indent=1))
        return 0

    text, used_ocr = extract_text_info(a.input, a.pages, a.ocr)
    if a.text_out:
        from .bijoy import bijoy_to_unicode
        from .text import looks_like_legacy_bangla

        saved = bijoy_to_unicode(text)[0] if looks_like_legacy_bangla(text) else text
        Path(a.text_out).write_text(saved, encoding="utf-8")
    parsed = parse_mcqs(text)
    source = {"type": "extracted", "title": a.source_title}
    if a.source_url:
        source["url"] = a.source_url
    items = build_review_items(parsed, a.chapter, source, existing_questions(Path(a.content_root)), a.start)
    if used_ocr:
        for item in items:
            item["pipeline"]["flags"].append("ocr")
            item["pipeline"]["confidence"] = round(max(item["pipeline"]["confidence"] - 0.2, 0.0), 2)
    review = {
        "subjectId": a.subject,
        "chapterId": a.chapter,
        "note": "Pipeline output. Nothing here is verified. Fix flagged items, then set review to "
                "{method: human, by, at} only after checking every answer against an authoritative source.",
        "questions": items,
    }
    Path(a.out).write_text(json.dumps(review, ensure_ascii=False, indent=1), encoding="utf-8")
    flagged = sum(1 for i in items if len(i["pipeline"]["flags"]) > 1)
    print(f"text: {len(text)} chars, OCR used: {used_ocr}")
    print(f"parsed {len(items)} MCQs ({flagged} need attention beyond answer verification) -> {a.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
