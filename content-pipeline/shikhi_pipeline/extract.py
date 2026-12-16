"""Text extraction from PDFs and plain text files."""
from __future__ import annotations

from pathlib import Path


def parse_pages(spec: str | None) -> tuple[int, int] | None:
    """'12-30' -> (12, 30), 1-based inclusive."""
    if not spec:
        return None
    a, b = (int(x) for x in spec.split("-", 1))
    if a < 1 or b < a:
        raise ValueError(f"bad page range {spec}")
    return a, b


def is_pdf(path: str | Path) -> bool:
    """Detects PDFs by their header, so downloads without a .pdf extension work."""
    with open(path, "rb") as f:
        return f.read(5) == b"%PDF-"


def extract_text(path: str | Path, pages: str | None = None) -> str:
    p = Path(path)
    if p.suffix.lower() == ".pdf" or is_pdf(p):
        from pypdf import PdfReader  # imported lazily so tests do not need it

        reader = PdfReader(str(p))
        rng = parse_pages(pages)
        selected = reader.pages if rng is None else reader.pages[rng[0] - 1 : rng[1]]
        return "\n".join((page.extract_text() or "") for page in selected)
    return p.read_text(encoding="utf-8")
