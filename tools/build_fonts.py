"""Builds the quiz fonts of the "Polices variées" option (app/src/main/res/font/quiz_*.ttf).

Input: @fontsource npm packages (`npm pack @fontsource/<name>`, then untar each into <src>/<name>),
which ship each Google Font split into unicode-range pieces. For each font, the pieces holding a
kana or a JLPT kanji are cut down to those characters and merged back into one TTF.

Usage: python3 tools/build_fonts.py <src> app/src/main/assets/kanji.json app/src/main/res/font
"""
import glob, json, os, sys
from fontTools.merge import Merger
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont

FONTS = [  # (package, weight, output)
    ("zen-maru-gothic", 500, "quiz_zen_maru"),
    ("klee-one", 600, "quiz_klee"),
    ("yomogi", 400, "quiz_yomogi"),
    ("yuji-syuku", 400, "quiz_yuji"),
]

src, kanji_json, out = sys.argv[1:4]
chars = {c for c in map(chr, range(0x3041, 0x30FF))}
chars |= {k["k"] for k in json.load(open(kanji_json, encoding="utf-8"))}
tmp = os.path.join(src, "_pieces")
os.makedirs(tmp, exist_ok=True)

for pkg, weight, name in FONTS:
    pieces = []
    for f in sorted(glob.glob(f"{src}/{pkg}/package/files/*-{weight}-normal.woff2")):
        font = TTFont(f)
        cmap = font.getBestCmap()
        keep = {ord(c) for c in chars if ord(c) in cmap}
        if not keep:
            continue
        opts = Options()
        opts.layout_features = ["*"]
        opts.notdef_outline = True
        sub = Subsetter(opts)
        sub.populate(unicodes=keep)
        sub.subset(font)
        font.flavor = None
        p = os.path.join(tmp, f"{name}-{len(pieces)}.ttf")
        font.save(p)
        pieces.append(p)
    merged = Merger().merge(pieces)
    covered = {chr(u) for u in merged.getBestCmap()}
    missing = sorted(chars - covered - {chr(u) for u in range(0x3041, 0x30FF)})
    path = os.path.join(out, name + ".ttf")
    merged.save(path)
    assert {"あ", "ア", "日"} <= covered, name
    print(f"{name}: {os.path.getsize(path) // 1024} KB, {len(pieces)} pieces, missing kanji: {''.join(missing) or 'none'}")
