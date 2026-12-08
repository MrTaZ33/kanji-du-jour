"""Generate app/src/main/assets/kanji.json from kanji-data (JLPT levels)
and jamdict (KANJIDIC2 French meanings + JMdict words).

Usage: python3 -I build_data.py <kanji.json> <jamdict.db> <output.json>
"""
import json
import re
import sqlite3
import sys

KANJI_JSON, DB, OUT = sys.argv[1:4]

# ---------------------------------------------------------------- romaji
DIGRAPHS = {
    "きゃ": "kya", "きゅ": "kyu", "きょ": "kyo", "しゃ": "sha", "しゅ": "shu", "しょ": "sho",
    "ちゃ": "cha", "ちゅ": "chu", "ちょ": "cho", "にゃ": "nya", "にゅ": "nyu", "にょ": "nyo",
    "ひゃ": "hya", "ひゅ": "hyu", "ひょ": "hyo", "みゃ": "mya", "みゅ": "myu", "みょ": "myo",
    "りゃ": "rya", "りゅ": "ryu", "りょ": "ryo", "ぎゃ": "gya", "ぎゅ": "gyu", "ぎょ": "gyo",
    "じゃ": "ja", "じゅ": "ju", "じょ": "jo", "ぢゃ": "ja", "ぢゅ": "ju", "ぢょ": "jo",
    "びゃ": "bya", "びゅ": "byu", "びょ": "byo", "ぴゃ": "pya", "ぴゅ": "pyu", "ぴょ": "pyo",
    "しぇ": "she", "ちぇ": "che", "じぇ": "je", "てぃ": "ti", "でぃ": "di", "ふぁ": "fa",
    "ふぃ": "fi", "ふぇ": "fe", "ふぉ": "fo", "うぃ": "wi", "うぇ": "we", "うぉ": "wo",
}
MONO = dict(zip(
    "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
    "がぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽぁぃぅぇぉゔ",
    "a i u e o ka ki ku ke ko sa shi su se so ta chi tsu te to na ni nu ne no ha hi fu he ho "
    "ma mi mu me mo ya yu yo ra ri ru re ro wa o n ga gi gu ge go za ji zu ze zo da ji zu de do "
    "ba bi bu be bo pa pi pu pe po a i u e o vu".split()))


def kata_to_hira(s):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in s)


def romaji(kana):
    s = kata_to_hira(kana)
    out, i = [], 0
    while i < len(s):
        two = s[i:i + 2]
        if two in DIGRAPHS:
            out.append(DIGRAPHS[two]); i += 2; continue
        c = s[i]
        if c == "っ":
            nxt = romaji(s[i + 1:i + 3])[:1] if i + 1 < len(s) else ""
            out.append("t" if nxt == "c" else nxt); i += 1; continue
        if c == "ー":
            if out and out[-1]:
                out.append(out[-1][-1])
            i += 1; continue
        if c == "ん":
            nxt = s[i + 1:i + 2]
            out.append("n'" if nxt and nxt in "あいうえおやゆよ" else "n"); i += 1; continue
        out.append(MONO.get(c, c)); i += 1
    return "".join(out)


# ---------------------------------------------------------------- JMdict
db = sqlite3.connect(DB)


def prio_score(tags):
    """Lower is better. Uses nfXX rank when present."""
    if not tags:
        return None
    nf = [int(t[2:]) for t in tags if t.startswith("nf")]
    if nf:
        return min(nf)
    if {"news1", "ichi1", "spec1"} & tags:
        return 30
    if {"news2", "spec2", "ichi2", "gai1"} & tags:
        return 50
    return None


print("Loading JMdict…", file=sys.stderr)
words = []  # (text, kana, score)
kanji_rows = db.execute("SELECT ID, idseq, text FROM Kanji").fetchall()
kjp = {}
for kid, t in db.execute("SELECT kid, text FROM KJP"):
    kjp.setdefault(kid, set()).add(t)
kana_by_seq = {}
for kid, seq, text, nok in db.execute("SELECT ID, idseq, text, nokanji FROM Kana ORDER BY ID"):
    kana_by_seq.setdefault(seq, []).append(text)
# skip archaic/rare forms
for kid, seq, text in kanji_rows:
    sc = prio_score(kjp.get(kid))
    if sc is None or not kana_by_seq.get(seq):
        continue
    words.append((text, kana_by_seq[seq][0], sc))
words.sort(key=lambda w: (w[2], len(w[0])))
print(len(words), "common words", file=sys.stderr)

KANJI_RE = re.compile(r"[一-鿿々]")

# ---------------------------------------------------------------- kanji
src = json.load(open(KANJI_JSON, encoding="utf-8"))
level_of = {k: v["jlpt_new"] for k, v in src.items() if v.get("jlpt_new")}


def fr_meanings(lit):
    rows = db.execute(
        "SELECT m.value FROM meaning m JOIN rm_group g ON m.gid=g.ID "
        "JOIN character c ON c.ID=g.cid WHERE c.literal=? AND m.m_lang='fr'", (lit,)).fetchall()
    seen, res = set(), []
    for (v,) in rows:
        if v.lower() not in seen:
            seen.add(v.lower()); res.append(v)
    return res


def known(word, level):
    """All kanji of the word are at this JLPT level or easier."""
    return all(level_of.get(ch, 0) >= level for ch in KANJI_RE.findall(word))


out = []
missing_fr = 0
for lit, v in src.items():
    lvl = v.get("jlpt_new")
    if not lvl:
        continue
    on = [kata_to_hira(r) for r in v.get("readings_on") or []]
    kun = [r for r in v.get("readings_kun") or [] if not r.startswith("-")]

    # main reading: a common kun word (standalone or with okurigana) if it is
    # frequent enough, otherwise the first on reading.
    kun_forms = set()
    for r in kun:
        base, _, oku = r.rstrip("-").partition(".")
        kun_forms.add((lit + oku, base + oku))
    main = None
    common = {(t, k) for t, k, _ in words}
    wk_on = [r for r in v.get("wk_readings_on") or [] if not r.startswith("!")]
    wk_kun = [r for r in v.get("wk_readings_kun") or [] if not r.startswith("!")]
    if wk_on:  # WaniKani primary reading (on'yomi)
        main = (lit, kata_to_hira(wk_on[0].lstrip("^")))
    elif wk_kun:  # primary is kun'yomi: attach okurigana when it forms a common word
        base = wk_kun[0].lstrip("^")
        forms = [f for f in kun_forms if f[1].startswith(base) and f[1][len(base):] == f[0][1:]]
        forms = [f for f in forms if f in common] or [(lit, base)]
        main = min(forms, key=lambda f: len(f[0]))
    for text, kana, sc in ([] if main else words):
        if (text, kana) in kun_forms and sc <= 30:
            main = (text, kana)
            break
    if main is None and on:
        main = (lit, on[0])
    if main is None and kun:
        base, _, oku = kun[0].partition(".")
        main = (lit + oku, base + oku)

    # example word: most frequent compound containing the kanji, using only
    # kanji the learner already knows (same or easier level) when possible.
    cands = sorted((w for w in words if lit in w[0] and w[0] != main[0] and 2 <= len(w[0]) <= 4),
                   key=lambda w: (w[2], abs(len(w[0]) - 2)))
    ex = next((w for w in cands if known(w[0], lvl)), None) or (cands[0] if cands else None)

    fr = fr_meanings(lit)
    if not fr:
        missing_fr += 1
        fr = [m.lower() for m in v.get("meanings", [])]
    out.append({
        "k": lit,
        "lvl": lvl,
        "freq": v.get("freq") or 9999,
        "strokes": v.get("strokes"),
        "mainWord": main[0],
        "mainKana": main[1],
        "mainRomaji": romaji(main[1]),
        "on": on,
        "kun": kun,
        "fr": fr[:4],
        "exWord": ex[0] if ex else "",
        "exKana": ex[1] if ex else "",
        "exRomaji": romaji(ex[1]) if ex else "",
    })

out.sort(key=lambda e: (-e["lvl"], e["freq"]))
json.dump(out, open(OUT, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(out), "kanji written,", missing_fr, "without French meaning", file=sys.stderr)
