"""Generate app/src/main/assets/strokes.tsv from KanjiVG (CC BY-SA 3.0).

One line per kanji of kanji.json, then per hiragana and katakana: kanji <TAB> stroke paths joined by "|"
<TAB> stroke number positions "x,y;x,y;...", in a 109x109 box, in stroke order.

Usage: python3 -I build_strokes.py <kanjivg kanji dir> <kanji.json> <output.tsv>
"""
import json
import os
import re
import sys

KVG_DIR, KANJI_JSON, OUT = sys.argv[1:4]

PATH_RE = re.compile(r'<path id="kvg:[0-9a-f]+-s(\d+)"[^>]*?\sd="([^"]+)"')
NUM_RE = re.compile(r'<text transform="matrix\(1 0 0 1 ([\d.]+) ([\d.]+)\)">(\d+)</text>')


def strokes(ch):
    f = os.path.join(KVG_DIR, f"{ord(ch):05x}.svg")
    if not os.path.exists(f):
        return None
    svg = open(f, encoding="utf-8").read()
    paths = [d for _, d in sorted(((int(n), d) for n, d in PATH_RE.findall(svg)))]
    nums = {int(n): (x, y) for x, y, n in NUM_RE.findall(svg)}
    pos = [nums.get(i + 1, ("", "")) for i in range(len(paths))]
    return paths, pos


assert len(strokes("日")[0]) == 4 and strokes("日")[1][0] == ("25.25", "32.63")

kanji = [e["k"] for e in json.load(open(KANJI_JSON, encoding="utf-8"))]
kana = [chr(c) for c in range(0x3041, 0x3097)] + [chr(c) for c in range(0x30A1, 0x30F7)]
missing = []
with open(OUT, "w", encoding="utf-8") as out:
    for ch in kanji + kana:
        s = strokes(ch)
        if not s or not s[0]:
            if ch in kanji:
                missing.append(ch)
            continue
        paths, pos = s
        out.write(ch + "\t" + "|".join(paths) + "\t" + ";".join(f"{x},{y}" for x, y in pos) + "\n")
print(len(kanji) - len(missing), "kanji (and the kana KanjiVG has) written, missing:", "".join(missing), file=sys.stderr)
