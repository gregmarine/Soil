"""The dictionary's parsing, over an entry of each source.

Run: python3 -m unittest discover -s tools/bible
"""
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_lexicon_db as lx  # noqa: E402

HEBREW = """<lexicon xmlns="http://openscriptures.github.com/morphhb/namespace">
<entry id="H0011"><w pos="n-m" pron="ab-ad-done'" xlit="abaddon" xml:lang="heb">HEB</w>
<source>intensive from <w src="H6">6</w>;</source>
<meaning>to <def>perish</def> , i.e. a place</meaning><usage>destruction.</usage></entry></lexicon>"""

GREEK = """<strongsdictionary><entries><entry strongs="00003">
<greek BETA="x" unicode="GRK" translit="Abaddon"/><pronunciation strongs="ab-ad-dohn'"/>
<strongs_derivation>of Hebrew origin (<strongsref language="HEBREW" strongs="0011"/>);</strongs_derivation>
<strongs_def> a destroying angel</strongs_def><kjv_def>:--Abaddon.</kjv_def></entry></entries></strongsdictionary>"""


def parse(parser, xml):
    with tempfile.NamedTemporaryFile("w", suffix=".xml", encoding="utf-8", delete=False) as f:
        f.write(xml)
    try:
        return parser(f.name)
    finally:
        os.remove(f.name)


class ParseTest(unittest.TestCase):

    def test_hebrew(self):
        self.assertEqual([("H11", "Hebrew", "HEB", "abaddon", "ab-ad-done'", "n-m",
                           "intensive from H6", "to perish, i.e. a place", "destruction.")],
                         parse(lx.parse_hebrew, HEBREW))

    def test_greek(self):
        self.assertEqual([("G3", "Greek", "GRK", "Abaddon", "ab-ad-dohn'", None,
                           "of Hebrew origin (H11)", "a destroying angel", "Abaddon.")],
                         parse(lx.parse_greek, GREEK))

    def test_numbers_lose_their_zeros_and_keep_their_letter(self):
        self.assertEqual(["H1", "G976", "H1234a"], [lx.normalize(k) for k in ("H0001", "G00976", "H1234a")])


if __name__ == "__main__":
    unittest.main()
