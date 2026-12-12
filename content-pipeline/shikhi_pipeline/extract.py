"""Text extraction from PDFs and plain text files."""
from __future__ import annotations

from pathlib import Path


def extract_text(path: str | Path) -> str:
    p = Path(path)
    if p.suffix.lower() == ".pdf":
        from pypdf import PdfReader  # imported lazily so tests do not need it

        reader = PdfReader(str(p))
        return "\n".join((page.extract_text() or "") for page in reader.pages)
    return p.read_text(encoding="utf-8")
