"""Generate app/src/main/assets/kanji.json from kanji-data (JLPT levels),
jamdict (KANJIDIC2 French meanings + JMdict words) and the multilingual
JMdict.gz from EDRDG (French translations of the example words).

Usage: python3 -I build_data.py <kanji.json> <jamdict.db> <JMdict.gz> <output.json>
"""
import gzip
import json
import re
import sqlite3
import sys
import unicodedata
import xml.etree.ElementTree as ET

KANJI_JSON, DB, JMDICT, OUT = sys.argv[1:5]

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

print("Loading JMdict translations…", file=sys.stderr)
XML_LANG = "{http://www.w3.org/XML/1998/namespace}lang"
gloss = {}  # (word, kana) -> (lang, first sense glosses), French preferred
for _, el in ET.iterparse(gzip.open(JMDICT), events=("end",)):
    if el.tag != "entry":
        continue
    by_lang = {}
    for sense in el.iter("sense"):
        for lang in ("fre", "eng"):
            g = [x.text for x in sense.iter("gloss") if x.get(XML_LANG, "eng") == lang and x.text]
            if g and lang not in by_lang:
                by_lang[lang] = g
    best = ("fr", by_lang["fre"]) if "fre" in by_lang else ("en", by_lang["eng"]) if "eng" in by_lang else None
    if best:
        rebs = [r.text for r in el.iter("reb")]
        for k in [k.text for k in el.iter("keb")] or rebs:
            for r in rebs:
                if (k, r) not in gloss or gloss[(k, r)][0] == "en":
                    gloss[(k, r)] = best
    el.clear()


def translation(word, kana):
    """Short translation: up to two glosses of the first sense, "en:" prefixed when only English exists."""
    g = gloss.get((word, kana))
    if not g:
        return ""
    lang, items = g
    text = ", ".join(items[:2])
    return text if lang == "fr" else "en:" + text


assert translation("毎日", "まいにち") == "chaque jour, tous les jours"


def has_fr(w):
    return gloss.get((w[0], w[1]), ("",))[0] == "fr"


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


def radical(lit):
    """Classical (Kangxi) radical of the kanji and its French meaning."""
    r = db.execute("SELECT r.value FROM radical r JOIN character c ON r.cid=c.ID "
                   "WHERE c.literal=? AND r.rad_type='classical'", (lit,)).fetchone()
    if not r:
        return "", ""
    ch = unicodedata.normalize("NFKC", chr(0x2F00 + int(r[0]) - 1))  # Kangxi radical block -> kanji
    fr = fr_meanings(ch)
    return RADICAL_FORM.get(ch, ch), fr[0] if fr else RADICAL_FR.get(ch, "")


# French names of radicals that KANJIDIC2 has no French meaning for.
RADICAL_FR = dict(zip(
    "丨丶丿亅亠儿冂冖冫几凵勹匚匸卜卩厂厶囗夂夊宀尢尸屮巛巾幺广廴廾弋彐彡彳戈戶攴无歹殳毋气爻疋疒癶禾网而耒聿舛艮艸虍襾豕辵邑釆阜隶隹靑髟麥黃黍黑齒",
    "trait vertical|point|trait oblique|crochet|couvercle|jambes|enceinte|couverture|glace|table|réceptacle|"
    "envelopper|coffre|cacher|divination|sceau|falaise|privé|enclos|aller|marcher lentement|toit|boiteux|"
    "cadavre|pousse|rivière|tissu|petit|abri|longue marche|deux mains|flèche|groin|poils|pas|hallebarde|porte|"
    "frapper|non|mort|arme|ne pas|vapeur|croiser|pied|maladie|pieds écartés|céréale|filet|et|charrue|pinceau|"
    "opposé|arrêt|herbe|tigre|couvrir|cochon|marcher|ville|distinguer|colline|atteindre|oiseau|bleu|cheveux|"
    "blé|jaune|millet|noir|dents".split("|")))
assert len(RADICAL_FR) == 71 and RADICAL_FR["齒"] == "dents"
# Form a learner sees in modern Japanese kanji.
RADICAL_FORM = dict(zip("艸辵阜邑攴网戶黑靑黃麥齒", "艹辶阝阝攵罒戸黒青黄麦歯"))


assert radical("活")[0] == "水" and radical("日")[0] == "日"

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
    # prefer, in order: known kanji with a French translation, known kanji, French translation
    ranked = sorted(cands, key=lambda w: (not known(w[0], lvl), not has_fr(w)))
    ranked = sorted(ranked[:6], key=lambda w: (not (known(w[0], lvl) and has_fr(w)), not known(w[0], lvl)))
    ex = ranked[0] if ranked else None
    more = [w for w in ranked if w != ex][:2]
    rad, rad_fr = radical(lit)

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
        "exTr": translation(ex[0], ex[1]) if ex else "",
        "more": [[w[0], w[1], romaji(w[1]), translation(w[0], w[1])] for w in more],
        "rad": rad,
        "radFr": rad_fr,
        "grade": v.get("grade") or 0,
    })

out.sort(key=lambda e: (-e["lvl"], e["freq"]))
json.dump(out, open(OUT, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(out), "kanji written,", missing_fr, "without French meaning", file=sys.stderr)
