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


MIN_CHARS_PER_PAGE = 150


def needs_ocr(text: str, page_count: int) -> bool:
    """A PDF whose text layer averages under MIN_CHARS_PER_PAGE non-space characters per page
    is treated as scanned/outlined and must be OCR'd."""
    if page_count <= 0:
        return False
    chars = sum(1 for c in text if not c.isspace())
    return chars / page_count < MIN_CHARS_PER_PAGE


def ocr_pdf(path: str | Path, first: int, last: int, lang: str = "ben+eng", dpi: int = 300) -> str:
    """OCR pages [first, last] with poppler (pdftoppm) and Tesseract. Requires both installed."""
    import shutil
    import subprocess
    import tempfile

    for tool in ("pdftoppm", "tesseract"):
        if shutil.which(tool) is None:
            raise RuntimeError(f"{tool} is not installed; install poppler-utils and tesseract-ocr-ben for OCR")
    out = []
    with tempfile.TemporaryDirectory() as tmp:
        prefix = str(Path(tmp) / "page")
        subprocess.run(["pdftoppm", "-r", str(dpi), "-f", str(first), "-l", str(last), "-png", str(path), prefix],
                       check=True, capture_output=True)
        for img in sorted(Path(tmp).glob("page*.png")):
            res = subprocess.run(["tesseract", str(img), "stdout", "-l", lang, "--psm", "4"],
                                 check=True, capture_output=True, text=True)
            out.append(f"===== page {img.stem.split('-')[-1]} =====\n{res.stdout}")
    return "\n".join(out)


def extract_text_info(path: str | Path, pages: str | None = None, ocr: str = "auto") -> tuple[str, bool]:
    """Returns (text, used_ocr). ocr: 'auto' (OCR only when there is no usable text layer),
    'always' or 'never'."""
    p = Path(path)
    if not (p.suffix.lower() == ".pdf" or is_pdf(p)):
        return p.read_text(encoding="utf-8"), False
    from pypdf import PdfReader  # imported lazily so tests do not need it

    reader = PdfReader(str(p))
    rng = parse_pages(pages) or (1, len(reader.pages))
    first, last = rng[0], min(rng[1], len(reader.pages))
    selected = reader.pages[first - 1 : last]
    text = "\n".join((page.extract_text() or "") for page in selected)
    if ocr == "always" or (ocr == "auto" and needs_ocr(text, len(selected))):
        return ocr_pdf(p, first, last), True
    return text, False


def extract_text(path: str | Path, pages: str | None = None) -> str:
    return extract_text_info(path, pages)[0]
