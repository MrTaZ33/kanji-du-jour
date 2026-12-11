"""Main reading of a kanji that is also a common word on its own: its kun reading (人 -> ひと, not にん).

Run after build_data.py, on its output; idempotent. Only changes kanji whose main word is the kanji
alone read on: when JMdict marks a kun reading of the lone kanji as common (nf ≤ 20 or news1/ichi1
with a rank) and more common than its on readings, that kun reading becomes the main one.

Usage: python3 -I main_kun.py <jamdict.db> <kanji.json>   (rewrites kanji.json)
"""
import json
import re
import sqlite3
import sys

DB, KANJI = sys.argv[1:3]
# romaji() and its tables, shared with build_data.py
src = open(__file__.replace("main_kun.py", "build_data.py"), encoding="utf-8").read()
exec(src[src.index("# ---------------------------------------------------------------- romaji"):
         src.index("# ---------------------------------------------------------------- JMdict")])

MAX_RANK = 20
# Readings JMdict ranks common but that a learner would not say for the kanji alone (literary, archaic,
# other meaning, or offensive).
EXCLUDE = set("本下代世文元空字政戦要面由値園背衣紅井操旨帝丹陵朱碑虞緒己我縁弦岳午略齢証序童盲早供宴高唯")

# Lone kanji whose kun and on readings JMdict ranks the same (ichi1 for both), read kun alone.
INCLUDE = dict(zip("人中上金前家心力", "ひと なか うえ かね まえ いえ こころ ちから".split()))

db = sqlite3.connect(DB)


def prio(tags):
    if not tags:
        return None
    nf = [int(t[2:]) for t in tags if t.startswith("nf")]
    if nf:
        return min(nf)
    return 30 if {"news1", "ichi1", "spec1"} & tags else None


def tags(table):
    d = {}
    for kid, t in db.execute(f"SELECT kid, text FROM {table}"):
        d.setdefault(kid, set()).add(t)
    return d


kjp, knp = tags("KJP"), tags("KNP")
kana = {}
for kid, seq, text in db.execute("SELECT ID, idseq, text FROM Kana"):
    kana.setdefault(seq, []).append((text, prio(knp.get(kid))))
readings = {}  # lone kanji -> {reading: best rank of that reading}
for kid, seq, text in db.execute("SELECT ID, idseq, text FROM Kanji"):
    if len(text) != 1 or prio(kjp.get(kid)) is None:
        continue
    for r, rank in kana.get(seq, []):
        if rank is not None:
            readings.setdefault(text, {})[r] = min(readings.get(text, {}).get(r, 99), rank)

data = json.load(open(KANJI, encoding="utf-8"))
changed = []
for k in data:
    lit = k["k"]
    if lit in EXCLUDE or k["mainWord"] != lit or k["mainKana"] not in k["on"]:
        continue
    rd = readings.get(lit, {})
    kun = [(rd[r], r) for r in k["kun"] if "." not in r and "-" not in r and r in rd]
    on = [rd[r] for r in k["on"] if r in rd]
    if lit in INCLUDE:
        kun = [(0, INCLUDE[lit])]
    if kun and min(kun)[0] <= MAX_RANK and (not on or min(kun)[0] < min(on)):
        k["mainKana"] = min(kun)[1]
        k["mainRomaji"] = romaji(k["mainKana"])
        changed.append(f"{lit} {k['mainKana']}")

assert next(k for k in data if k["k"] == "人")["mainKana"] == "ひと"
assert next(k for k in data if k["k"] == "日")["mainKana"] == "ひ"
assert next(k for k in data if k["k"] == "本")["mainKana"] == "ほん"  # excluded: もと is not 本 alone
json.dump(data, open(KANJI, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(changed), "kanji now read kun:", " ".join(changed), file=sys.stderr)
