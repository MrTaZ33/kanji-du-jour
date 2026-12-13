"""Add radical forms and reading families to app/src/main/assets/kanji.json, from KanjiVG (CC BY-SA 3.0).

- "radV": the form the radical takes in this kanji (水 -> 氵 in 海), from KanjiVG's kvg:radical element.
- "fam": reading families ["青|せい", ...]: the kanji's sound part (KanjiVG kvg:phon) and an on reading
  shared by at least 3 kanji that contain it (晴 清 精 静 ... all read せい).
- "radFr": a few KANJIDIC radical names replaced by clearer ones (RAD_FR).

Run after build_data.py and main_kun.py.
Usage: python3 -I build_families.py <kanjivg kanji dir> <kanji.json>
"""
import collections
import json
import os
import re
import sys

KVG_DIR, KANJI_JSON = sys.argv[1:3]

# CJK "radical supplement" code points -> the usual character, so every font draws them
FORM = {"⻌": "辶", "⻖": "阝", "⻏": "阝", "⺨": "犭", "⺅": "亻", "⺡": "氵", "⺘": "扌", "⺖": "忄", "⺾": "艹", "⻗": "雨"}
RAD_FR = {
    ("又", "ou encore"): "main droite",
    ("酉", "signe de la 10ème branche terrestre"): "jarre de saké",
    ("玉", "bijoux"): "joyau",
    ("示", "montrer"): "autel",
    ("寸", "dimension"): "pouce (mesure)",
    ("肉", "chair"): "chair (corps)",
    ("尸", "cadavre"): "corps étendu",
}
MIN_FAMILY = 3


def svg(ch):
    f = os.path.join(KVG_DIR, f"{ord(ch):05x}.svg")
    return open(f, encoding="utf-8").read() if os.path.exists(f) else ""


def clean(ch):
    ch = re.sub(r"[^⺀-鿿豈-﫿]", "", ch)  # "僉V" (KanjiVG variant mark) -> 僉
    return FORM.get(ch, ch)


data = json.load(open(KANJI_JSON, encoding="utf-8"))
on = {e["k"]: e["on"] for e in data}
phon, radv = {}, {}
for e in data:
    s = svg(e["k"])
    p = re.search(r'kvg:phon="([^"]+)"', s)
    if p and clean(p.group(1)):
        phon[e["k"]] = clean(p.group(1))
    r = re.search(r'kvg:element="([^"]+)"[^>]*kvg:radical="(?:general|tradit|nelson)"', s)
    if r:
        radv[e["k"]] = clean(r.group(1))

members = collections.defaultdict(set)
for k, p in phon.items():
    members[p].add(k)
fam = collections.defaultdict(list)
for p, ks in members.items():
    ks = ks | ({p} if p in on else set())  # 青 itself belongs to the 青 family
    count = collections.Counter(r for k in ks for r in set(on[k]))
    for reading, n in count.items():
        if n >= MIN_FAMILY:
            for k in ks:
                if reading in on[k]:
                    fam[k].append(f"{p}|{reading}")

for e in data:
    e["radV"] = radv.get(e["k"], e["rad"])
    e["fam"] = sorted(fam.get(e["k"], []))
    key = (e["rad"], e["radFr"])
    e["radFr"] = RAD_FR.get(key, e["radFr"])
    e["radFr"] = {"coeur": "cœur", "oeil": "œil"}.get(e["radFr"], e["radFr"])

by = {e["k"]: e for e in data}
assert by["海"]["radV"] == "氵" and by["休"]["radV"] == "亻"
assert "青|せい" in by["晴"]["fam"] and "青|せい" in by["青"]["fam"]
assert all("|" in f for e in data for f in e["fam"])

json.dump(data, open(KANJI_JSON, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len({f for e in data for f in e["fam"]}), "families,", sum(1 for e in data if e["fam"]), "kanji in one", file=sys.stderr)
