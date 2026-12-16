"""Parses MCQs from extracted text. Never guesses answers or metadata; uncertain items are flagged."""
from __future__ import annotations

import re
from dataclasses import dataclass, field

from .bijoy import bijoy_to_unicode
from .text import BN_DIGITS, looks_like_legacy_bangla, to_ascii_digits

NUM = r"[0-9০-৯]{1,3}"
Q_START = re.compile(rf"^\s*({NUM})\s*[.।)]\s*(.*)$")
OPT_LABELS = {"ক": "a", "খ": "b", "গ": "c", "ঘ": "d", "a": "a", "b": "b", "c": "c", "d": "d"}
OPT_SPLIT = re.compile(r"(?:(?<=\s)|^)[(\[]?([কখগঘ]|[a-dA-D])\s*[.)\]]\s+")
ANSWER_INLINE = re.compile(r"(?:উত্তর|উঃ|Ans(?:wer)?)\s*[:ঃ\-]\s*[(\[]?([কখগঘ]|[a-dA-D])\b", re.IGNORECASE)
ANSWER_PAIR = re.compile(rf"({NUM})\s*[.:\-]\s*([কখগঘ])")

BOARDS = {
    "ঢাকা": "dhaka", "রাজশাহী": "rajshahi", "কুমিল্লা": "cumilla", "যশোর": "jashore",
    "চট্টগ্রাম": "chattogram", "বরিশাল": "barishal", "সিলেট": "sylhet", "দিনাজপুর": "dinajpur",
    "ময়মনসিংহ": "mymensingh", "মাদ্রাসা": "madrasah", "কারিগরি": "technical", "সকল": "all",
    "ঢা": "dhaka", "রা": "rajshahi", "কু": "cumilla", "য": "jashore", "চ": "chattogram",
    "ব": "barishal", "সি": "sylhet", "দি": "dinajpur", "ম": "mymensingh",
}
_BOARD_FULL = re.compile(r"(ঢাকা|রাজশাহী|কুমিল্লা|যশোর|চট্টগ্রাম|বরিশাল|সিলেট|দিনাজপুর|ময়মনসিংহ|মাদ্রাসা|কারিগরি|সকল)\s*বোর্ড\s*[,’'‘]?\s*([0-9০-৯]{2,4})")
_BOARD_ABBR = re.compile(r"(ঢা|রা|কু|য|চ|ব|সি|দি|ম)\s*\.\s*বো\s*\.\s*[’'‘]?\s*([0-9০-৯]{2,4})")
_BOARD_EN = re.compile(r"(Dhaka|Rajshahi|Cumilla|Comilla|Jashore|Jessore|Chattogram|Chittagong|Barishal|Sylhet|Dinajpur|Mymensingh)\s+Board[ ,']*(\d{2,4})", re.IGNORECASE)
_EN_BOARDS = {"comilla": "cumilla", "jessore": "jashore", "chittagong": "chattogram"}


@dataclass
class ParsedMcq:
    number: int
    text: str
    options: list[tuple[str, str]] = field(default_factory=list)
    answer: str | None = None
    board: str | None = None
    year: int | None = None
    flags: list[str] = field(default_factory=list)

    @property
    def confidence(self) -> float:
        c = 1.0
        if self.answer is None:
            c -= 0.3
        if len(self.options) != 4:
            c -= 0.3
        if "conversion_partial" in self.flags:
            c -= 0.3
        elif "converted_from_legacy" in self.flags:
            c -= 0.1
        if len(self.text) < 5:
            c -= 0.2
        return round(max(c, 0.0), 2)


def _year(raw: str) -> int | None:
    y = int(to_ascii_digits(raw))
    if y < 100:
        y += 2000
    return y if 2000 <= y <= 2100 else None


def detect_board_year(s: str) -> tuple[str | None, int | None]:
    """Returns (board, year) only when explicitly present in the text."""
    for rx in (_BOARD_FULL, _BOARD_ABBR):
        m = rx.search(s)
        if m:
            return BOARDS[m.group(1)], _year(m.group(2))
    m = _BOARD_EN.search(s)
    if m:
        b = m.group(1).lower()
        return _EN_BOARDS.get(b, b), _year(m.group(2))
    return None, None


def _split_options(chunk: str) -> list[tuple[str, str]]:
    parts = OPT_SPLIT.split(chunk)
    # parts = [prefix, label1, text1, label2, text2, ...]
    out: list[tuple[str, str]] = []
    for i in range(1, len(parts) - 1, 2):
        key = OPT_LABELS[parts[i].lower() if parts[i].isascii() else parts[i]]
        text = parts[i + 1].strip()
        text = ANSWER_INLINE.split(text)[0].strip() if ANSWER_INLINE.search(text) else text
        out.append((key, text))
    return out


def parse_answer_table(text: str) -> dict[int, str]:
    """Answer tables like '১.খ ২.ক ৩.ঘ'; only lines with 3+ pairs are trusted."""
    answers: dict[int, str] = {}
    for line in text.splitlines():
        pairs = ANSWER_PAIR.findall(line)
        if len(pairs) >= 3:
            for n, label in pairs:
                answers[int(to_ascii_digits(n))] = OPT_LABELS[label]
    return answers


def parse_mcqs(text: str) -> list[ParsedMcq]:
    converted = False
    partial_lines: set[int] = set()
    if looks_like_legacy_bangla(text):
        lines = []
        for idx, line in enumerate(text.splitlines()):
            new, unknown = bijoy_to_unicode(line)
            if unknown:
                partial_lines.add(idx)
            lines.append(new)
        text = "\n".join(lines)
        converted = True
    table = parse_answer_table(text)
    blocks: list[tuple[int, list[str]]] = []
    block_partial: list[bool] = []
    for idx, line in enumerate(text.splitlines()):
        if len(ANSWER_PAIR.findall(line)) >= 3:
            continue  # answer-table line; already parsed above
        m = Q_START.match(line)
        if m:
            blocks.append((int(to_ascii_digits(m.group(1))), [m.group(2)]))
            block_partial.append(idx in partial_lines)
        elif blocks and line.strip():
            blocks[-1][1].append(line.strip())
            block_partial[-1] = block_partial[-1] or idx in partial_lines

    out: list[ParsedMcq] = []
    for (number, lines), partial in zip(blocks, block_partial):
        body = " ".join(lines)
        first_opt = OPT_SPLIT.search(body)
        stem = body[: first_opt.start()].strip() if first_opt else body.strip()
        options = _split_options(body[first_opt.start():]) if first_opt else []
        q = ParsedMcq(number=number, text=stem, options=options)
        ans = ANSWER_INLINE.search(body)
        if ans:
            label = ans.group(1)
            q.answer = OPT_LABELS[label.lower() if label.isascii() else label]
        elif number in table:
            q.answer = table[number]
        q.board, q.year = detect_board_year(body)
        if q.board:
            q.text = _BOARD_FULL.sub("", _BOARD_ABBR.sub("", q.text)).strip(" [](),")
        if converted:
            q.flags.append("converted_from_legacy")
        if partial:
            q.flags.append("conversion_partial")
        if q.answer is None:
            q.flags.append("missing_answer")
        elif q.answer not in {k for k, _ in q.options}:
            q.flags.append("answer_not_in_options")
        if len(q.options) != 4:
            q.flags.append(f"option_count_{len(q.options)}")
        keys = [k for k, _ in q.options]
        if len(set(keys)) != len(keys):
            q.flags.append("duplicate_option_labels")
        out.append(q)
    return out


__all__ = ["ParsedMcq", "parse_mcqs", "parse_answer_table", "detect_board_year", "BN_DIGITS"]
