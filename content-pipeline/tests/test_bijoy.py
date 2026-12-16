import pytest

from shikhi_pipeline.bijoy import bijoy_to_unicode
from shikhi_pipeline.parse_mcq import parse_mcqs

CASES = {
    "‡fŠZ ivwk I cwigvc": "ভৌত রাশি ও পরিমাপ",
    "†KvbwU †gŠwjK ivwk?": "কোনটি মৌলিক রাশি?",
    "evsjv‡`k": "বাংলাদেশ",
    "wk¶v": "শিক্ষা",
    "cÖkœ": "প্রশ্ন",
    "ag©": "ধর্ম",
    "Kg©x": "কর্মী",
    "e¨envi": "ব্যবহার",
    "‡`Lv": "দেখা",
    "Av‡jvi": "আলোর",
    "eB‡qi 12 c„ôv": None,  # contains an unmapped conjunct glyph
}


@pytest.mark.parametrize("src,expected", [(k, v) for k, v in CASES.items() if v is not None])
def test_known_words(src, expected):
    text, unknown = bijoy_to_unicode(src)
    assert text == expected
    assert unknown == 0


def test_unmapped_glyphs_are_counted_not_guessed():
    text, unknown = bijoy_to_unicode("DËi")  # উত্তর uses the 'ত্ত' glyph, not in the table
    assert unknown == 1
    assert text.startswith("উ") and "Ë" in text


def test_digits():
    assert bijoy_to_unicode("2019")[0] == "২০১৯"


def test_legacy_mcq_is_converted_and_flagged():
    src = "1. †KvbwU †gŠwjK ivwk?\nK. †eM L. ej M. fi N. ‡¶Îdj\n"
    qs = parse_mcqs(src)
    assert len(qs) == 1
    q = qs[0]
    assert q.text == "কোনটি মৌলিক রাশি?"
    assert [k for k, _ in q.options] == ["a", "b", "c", "d"]
    assert q.options[2] == ("c", "ভর")
    assert "converted_from_legacy" in q.flags
    assert "conversion_partial" in q.flags  # 'Î' in the last option is not in the table
