"""Converts Bangla typed in legacy Bijoy/SutonnyMJ ANSI encoding to Unicode.

Covers vowels, consonants, vowel signs (with pre-base reordering), common signs, digits and the
conjunct pieces used most often (্য, ্র, ্ন, ্ল, ক্ষ, reph). Any ANSI glyph not in the table is left
in place and counted, so the caller can flag the item for manual correction or OCR.
Output is never trusted: converted items always go to human review.
"""
from __future__ import annotations

REPH = ""  # temporary marker for the reph glyph (র্ placed before the consonant cluster)

# Two-character sequences first, then single characters.
_MULTI = {"Av": "আ"}
_SINGLE = {
    # independent vowels
    "A": "অ", "B": "ই", "C": "ঈ", "D": "উ", "E": "ঊ", "F": "ঋ", "G": "এ", "H": "ঐ", "I": "ও", "J": "ঔ",
    # consonants
    "K": "ক", "L": "খ", "M": "গ", "N": "ঘ", "O": "ঙ", "P": "চ", "Q": "ছ", "R": "জ", "S": "ঝ", "T": "ঞ",
    "U": "ট", "V": "ঠ", "W": "ড", "X": "ঢ", "Y": "ণ", "Z": "ত", "_": "থ", "`": "দ", "a": "ধ", "b": "ন",
    "c": "প", "d": "ফ", "e": "ব", "f": "ভ", "g": "ম", "h": "য", "i": "র", "j": "ল", "k": "শ", "l": "ষ",
    "m": "স", "n": "হ", "o": "ড়", "p": "ঢ়", "q": "য়", "r": "ৎ",
    # signs
    "s": "ং", "t": "ঃ", "u": "ঁ", "&": "্", "|": "।",
    # vowel signs
    "v": "া", "w": "ি", "x": "ী", "y": "ু", "z": "ু", "~": "ূ", "„": "ৃ", "‡": "ে", "†": "ে", "‰": "ৈ", "Š": "ৗ",
    # conjunct pieces
    "¨": "্য", "Ö": "্র", "ª": "্র", "œ": "্ন", "­": "্ল", "¶": "ক্ষ", "©": REPH,
    # digits
    "0": "০", "1": "১", "2": "২", "3": "৩", "4": "৪", "5": "৫", "6": "৬", "7": "৭", "8": "৮", "9": "৯",
}

_CONSONANTS = set("কখগঘঙচছজঝঞটঠডঢণতথদধনপফবভমযরলশষসহড়ঢ়য়ৎ")
_PRE_KARS = set("িেৈ")
_SIGNS_AFTER_CLUSTER = set("ািীুূৃেৈোৌৗংঁঃ")
HASANTA = "্"


def _is_legacy_glyph(ch: str) -> bool:
    return 0x80 <= ord(ch) <= 0xFF and ch not in _SINGLE


def _map(text: str) -> tuple[list[str], int]:
    out: list[str] = []
    unknown = 0
    i = 0
    while i < len(text):
        two = text[i : i + 2]
        if two in _MULTI:
            out.extend(_MULTI[two])
            i += 2
            continue
        ch = text[i]
        if ch in _SINGLE:
            out.extend(_SINGLE[ch])
        else:
            if _is_legacy_glyph(ch):
                unknown += 1
            out.append(ch)
        i += 1
    return out, unknown


def _cluster_end(chars: list[str], start: int) -> int:
    """Index just after the consonant cluster starting at `start` (C(্C)*)."""
    j = start
    if j >= len(chars) or chars[j] not in _CONSONANTS:
        return start
    j += 1
    while j + 1 < len(chars) and chars[j] == HASANTA and chars[j + 1] in _CONSONANTS:
        j += 2
    return j


def _cluster_start(chars: list[str], end: int) -> int:
    """Start index of the consonant cluster that ends at `end` (exclusive)."""
    j = end - 1
    if j < 0 or chars[j] not in _CONSONANTS:
        return end
    while j - 2 >= 0 and chars[j - 1] == HASANTA and chars[j - 2] in _CONSONANTS:
        j -= 2
    return j


def _place_reph(chars: list[str]) -> list[str]:
    out = list(chars)
    while REPH in out:
        k = out.index(REPH)
        del out[k]
        end = k
        while end > 0 and out[end - 1] in _SIGNS_AFTER_CLUSTER:
            end -= 1
        start = _cluster_start(out, end)
        out[start:start] = ["র", HASANTA]
    return out


def _reorder_pre_kars(chars: list[str]) -> list[str]:
    out: list[str] = []
    i = 0
    while i < len(chars):
        ch = chars[i]
        if ch in _PRE_KARS:
            end = _cluster_end(chars, i + 1)
            if end > i + 1:
                out.extend(chars[i + 1 : end])
                nxt = chars[end] if end < len(chars) else ""
                if ch == "ে" and nxt == "া":
                    out.append("ো")
                    i = end + 1
                    continue
                if ch == "ে" and nxt == "ৗ":
                    out.append("ৌ")
                    i = end + 1
                    continue
                out.append(ch)
                i = end
                continue
        out.append(ch)
        i += 1
    return out


def bijoy_to_unicode(text: str) -> tuple[str, int]:
    """Returns (unicode_text, number_of_unconverted_legacy_glyphs)."""
    chars, unknown = _map(text)
    chars = _place_reph(chars)
    chars = _reorder_pre_kars(chars)
    return "".join(chars), unknown
