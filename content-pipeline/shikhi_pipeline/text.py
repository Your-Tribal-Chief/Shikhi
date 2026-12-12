"""Text helpers shared by the pipeline."""
from __future__ import annotations

import re
import unicodedata

BN_DIGITS = "০১২৩৪৫৬৭৮৯"
_BN_TO_ASCII = str.maketrans(BN_DIGITS, "0123456789")

# Characters typical of Bangla text typed in legacy ANSI fonts (Bijoy/SutonnyMJ) that were
# extracted as Latin-1 instead of Unicode Bangla.
_LEGACY_CHARS = set("‡ˆ‰Š¨©ª«¯°±²³´µ¶·¸¹º»¼½¾¿ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖ×ØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõö÷øùúûüýþÿ")


def to_ascii_digits(s: str) -> str:
    return s.translate(_BN_TO_ASCII)


def normalize(s: str) -> str:
    s = unicodedata.normalize("NFC", s or "")
    s = to_ascii_digits(s).lower()
    s = re.sub(r"[\s‌‍]+", " ", s)
    s = re.sub(r"[।?!.,;:'\"“”‘’()\[\]{}\-–—]", "", s)
    return s.strip()


def bangla_ratio(s: str) -> float:
    letters = [c for c in s if not c.isspace() and not c.isdigit()]
    if not letters:
        return 0.0
    return sum(1 for c in letters if "ঀ" <= c <= "৿") / len(letters)


def looks_like_legacy_bangla(s: str) -> bool:
    """True when text is probably ANSI-font Bangla extracted as Latin-1 (needs conversion/OCR)."""
    letters = [c for c in s if not c.isspace() and not c.isdigit()]
    if len(letters) < 20:
        return False
    legacy = sum(1 for c in letters if c in _LEGACY_CHARS) / len(letters)
    return bangla_ratio(s) < 0.1 and legacy > 0.05
