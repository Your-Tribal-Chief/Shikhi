import json
import urllib.robotparser

import pytest

from shikhi_pipeline.dedupe import find_duplicate
from shikhi_pipeline.fetch import NotPermitted, check_permitted
from shikhi_pipeline.parse_mcq import detect_board_year, parse_answer_table, parse_mcqs
from shikhi_pipeline.text import looks_like_legacy_bangla, normalize
from shikhi_pipeline.__main__ import build_review_items

SAMPLE = """অধ্যায় ১: ভৌত রাশি ও পরিমাপ
১. নিচের কোনটি মৌলিক রাশি? [ঢাকা বোর্ড ২০১৯]
ক. বেগ খ. বল গ. ভর ঘ. ক্ষেত্রফল
উত্তর: গ
২. তড়িৎ প্রবাহের একক কোনটি?
(ক) ভোল্ট (খ) ওহম (গ) অ্যাম্পিয়ার (ঘ) কুলম্ব
3. Which prefix means 10^6? [Rajshahi Board 2021]
a) kilo b) mega c) giga d) micro
৪. ঘনত্বের একক কোনটি?
ক. kg m⁻² খ. kg m⁻³
গ. g cm⁻²
ঘ. N m⁻³
উত্তরমালা: ১.গ ২.গ ৩.খ ৪.খ
"""


def test_parses_inline_and_multiline_options():
    qs = parse_mcqs(SAMPLE)
    assert [q.number for q in qs] == [1, 2, 3, 4]
    assert all(len(q.options) == 4 for q in qs), [q.options for q in qs]
    assert qs[0].options[2] == ("c", "ভর")
    assert qs[3].options[3] == ("d", "N m⁻³")


def test_answers_from_inline_marker_and_table():
    qs = parse_mcqs(SAMPLE)
    assert qs[0].answer == "c"        # inline "উত্তর: গ"
    assert qs[1].answer == "c"        # from answer table
    assert qs[2].answer == "b"
    assert qs[3].answer == "b"
    assert all(q.confidence == 1.0 for q in qs)


def test_board_and_year_only_when_present():
    qs = parse_mcqs(SAMPLE)
    assert (qs[0].board, qs[0].year) == ("dhaka", 2019)
    assert "বোর্ড" not in qs[0].text
    assert (qs[1].board, qs[1].year) == (None, None)
    assert (qs[2].board, qs[2].year) == ("rajshahi", 2021)
    assert detect_board_year("[ঢা. বো. '১৭]") == ("dhaka", 2017)
    assert detect_board_year("কোনো বোর্ড নেই") == (None, None)


def test_missing_answer_is_flagged_not_guessed():
    qs = parse_mcqs("১. প্রশ্ন?\nক. এক খ. দুই গ. তিন ঘ. চার\n")
    assert qs[0].answer is None
    assert "missing_answer" in qs[0].flags
    assert qs[0].confidence < 1.0


def test_answer_table_requires_three_pairs():
    assert parse_answer_table("১.ক") == {}
    assert parse_answer_table("১.ক ২.খ ৩.গ") == {1: "a", 2: "b", 3: "c"}


def test_legacy_font_detection():
    legacy = "‡fŠZ ivwk I cwigvc ‡KvbwU ‡gŠwjK ivwk? †eM ej fi ‡¶Îdj ‡gŠwjK ivwk"
    assert looks_like_legacy_bangla(legacy)
    assert not looks_like_legacy_bangla("ভৌত রাশি ও পরিমাপ কোনটি মৌলিক রাশি? বেগ বল ভর ক্ষেত্রফল")
    qs = parse_mcqs("১. " + legacy + "\nক. †eM খ. ej গ. fi ঘ. ‡¶Îdj\n")
    assert "converted_from_legacy" in qs[0].flags
    assert qs[0].text.startswith("ভৌত রাশি ও পরিমাপ")


def test_dedupe():
    existing = {"q1": "নিচের কোনটি মৌলিক রাশি?"}
    assert find_duplicate("নিচের কোনটি মৌলিক রাশি ?", existing)[0] == "q1"
    assert find_duplicate("আলোর বেগ কত?", existing) is None
    assert normalize("১০ মিটার।") == normalize("10 মিটার")


def test_review_items_are_never_verified():
    items = build_review_items(parse_mcqs(SAMPLE), "ssc_physics_ch01", {"type": "extracted", "title": "t", "url": "https://x"}, {}, 1)
    assert all(i["review"] == {"method": "pending"} for i in items)
    assert all("answer_unverified" in i["pipeline"]["flags"] for i in items)
    assert items[0]["qKind"] == "board" and items[0]["board"] == "dhaka" and items[0]["year"] == 2019
    assert items[1]["qKind"] == "general" and "board" not in items[1]
    json.dumps(items, ensure_ascii=False)


class _Robots(urllib.robotparser.RobotFileParser):
    def __init__(self, allow):
        super().__init__()
        self._allow = allow

    def can_fetch(self, useragent, url):
        return self._allow


ALLOW = {"sources": [{"domain": "nctb.gov.bd"}]}


def test_fetch_permissions():
    check_permitted("https://www.nctb.gov.bd/book.pdf", ALLOW, robots=_Robots(True))
    with pytest.raises(NotPermitted):
        check_permitted("https://example.com/a.pdf", ALLOW, robots=_Robots(True))
    with pytest.raises(NotPermitted):
        check_permitted("http://nctb.gov.bd/a.pdf", ALLOW, robots=_Robots(True))
    with pytest.raises(NotPermitted):
        check_permitted("https://nctb.gov.bd/a.pdf", ALLOW, robots=_Robots(False))


def test_page_range_parsing():
    from shikhi_pipeline.extract import parse_pages
    assert parse_pages("12-30") == (12, 30)
    assert parse_pages("") is None
    with pytest.raises(ValueError):
        parse_pages("5-2")


def test_pdf_detected_by_header(tmp_path):
    from shikhi_pipeline.extract import is_pdf
    f = tmp_path / "download.bin"
    f.write_bytes(b"%PDF-1.7\n...")
    assert is_pdf(f)
    g = tmp_path / "notes.txt"
    g.write_text("১. প্রশ্ন", encoding="utf-8")
    assert not is_pdf(g)


def test_needs_ocr_for_empty_text_layer():
    from shikhi_pipeline.extract import needs_ocr
    assert needs_ocr("১.০২\n\n৭\n", page_count=10)
    assert not needs_ocr("ক" * 2000, page_count=10)
    assert not needs_ocr("", page_count=0)
