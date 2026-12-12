"""Near-duplicate detection with character shingles (works for Bangla without a tokenizer)."""
from __future__ import annotations

from .text import normalize


def shingles(s: str, n: int = 3) -> set[str]:
    t = normalize(s).replace(" ", "")
    if len(t) < n:
        return {t} if t else set()
    return {t[i : i + n] for i in range(len(t) - n + 1)}


def jaccard(a: set[str], b: set[str]) -> float:
    if not a and not b:
        return 1.0
    return len(a & b) / len(a | b)


def find_duplicate(text: str, existing: dict[str, str], threshold: float = 0.85) -> tuple[str, float] | None:
    """Returns (existing_id, similarity) of the most similar existing question above threshold."""
    sh = shingles(text)
    best: tuple[str, float] | None = None
    for qid, other in existing.items():
        sim = jaccard(sh, shingles(other))
        if sim >= threshold and (best is None or sim > best[1]):
            best = (qid, sim)
    return best
