"""Generate app/src/main/assets/grammar.json: the N5 grammar lessons and their exercises.

Sentences: Tatoeba (CC BY 2.0 FR), written by native Japanese speakers (user_languages: jpn level 5), with a
French translation and a reading (transcriptions). Kept only when short, with N5 kanji only, in polite style,
and using only the grammar taught up to the lesson (allowed particles and sentence endings).
Verb forms: generated from the verb class JMdict gives (jamdict), checked by the asserts below.
Only the rules (LESSONS) are written by hand.

Exercises:
  order    - the sentence cut into pieces to put back in order. "groups" are the pieces that may move together
             (a phrase ending with a case particle); the last group (the verb or です) stays last.
  particle - the lesson's particle blanked; wrong choices are particles that never follow the same word and
             precede the same next word anywhere in the Japanese corpus (so they are wrong, not just unusual).
  form     - a verb in -ます; pick its negative, past or past negative.

Usage: python3 -I build_grammar.py <tatoeba dir> <jamdict.db> <kanji.json> <grammar.json>
Needs fugashi and unidic-lite (pip) to cut the sentences.
"""
import collections
import csv
import json
import random
import re
import sqlite3
import sys

import fugashi

TAT, JAMDICT, KANJI_JSON, OUT = sys.argv[1:5]
random.seed(5)
csv.field_size_limit(10_000_000)

LESSONS = [
    dict(mark="は", title="A は B です", sub="Dire ce qu'est une chose", particle="は",
         particles={"は"}, endings={"です"}, need=lambda s, toks: any(t[0] == "は" and t[1] == "助詞" for t in toks),
         rule="<b>A は B です</b> veut dire « A est B ».\n\n"
              "<b>は</b> marque le thème, c'est-à-dire ce dont on parle. Il s'écrit は mais se prononce « wa ».\n\n"
              "<b>です</b> termine la phrase poliment, comme « est » ou « c'est ».\n\n"
              "Le japonais n'a ni article ni pluriel : 学生です peut vouloir dire « je suis étudiant » ou « ce sont des étudiants »."),
    dict(mark="か", title="Poser une question", sub="か à la fin de la phrase", particle="か",
         particles={"は", "か"}, endings={"です", "ですか"}, need=lambda s, toks: re.search(r"か[。？?]$", s),
         rule="Pour poser une question, on ajoute <b>か</b> à la fin de la phrase : 学生です devient 学生ですか, « êtes-vous étudiant ? ».\n\n"
              "L'ordre des mots ne change pas. La phrase se termine par 。 ou par ？ : on voit les deux.\n\n"
              "Les mots interrogatifs prennent la place de la réponse : これは<b>何</b>ですか, « qu'est-ce que c'est ? »."),
    dict(mark="の", title="A の B", sub="Relier deux noms", particle="の",
         particles={"は", "か", "の"}, endings={"です", "ですか"}, need=lambda s, toks: any(t[0] == "の" and t[1] == "助詞" for t in toks),
         rule="<b>A の B</b> veut dire « le B de A » : A précise B. 私の本, « mon livre » ; 日本の車, « une voiture japonaise ».\n\n"
              "L'ordre est l'inverse du français : le nom principal vient en dernier.\n\n"
              "Seul à la fin, の remplace un nom déjà connu : 私のです, « c'est le mien »."),
    dict(mark="を", title="を et le verbe en -ます", sub="Ce sur quoi porte l'action", particle="を",
         particles={"は", "か", "の", "を"}, endings={"です", "ですか", "ます", "ますか"},
         need=lambda s, toks: any(t[0] == "を" for t in toks) and re.search(r"ます(か)?[。？?]$", s),
         rule="<b>を</b> marque ce sur quoi porte l'action : 水を飲みます, « je bois de l'eau ». Il se prononce « o ».\n\n"
              "Le verbe vient toujours à la fin de la phrase. Sa forme polie se termine par <b>-ます</b> : 飲みます, 食べます, 見ます.\n\n"
              "Le sujet disparaît souvent quand on le devine : 水を飲みます suffit pour « je bois de l'eau »."),
    dict(mark="に", title="に : où l'on va, quand", sub="Destination et moment", particle="に",
         particles={"は", "か", "の", "を", "に", "へ"}, endings={"です", "ですか", "ます", "ますか"},
         need=lambda s, toks: any(t[0] == "に" and t[2] == "格助詞" and k and toks[k - 1][1] != "副詞" for k, t in enumerate(toks)),
         rule="<b>に</b> indique la destination : 学校に行きます, « je vais à l'école ». On voit aussi <b>へ</b>, prononcé « e », dans le même sens.\n\n"
              "に marque aussi un moment précis : 三時に, « à trois heures » ; 日曜日に, « dimanche ». "
              "Pas de に avec les moments relatifs comme 今日 (aujourd'hui) ou 毎日 (chaque jour).\n\n"
              "Avec <b>あります</b> (pour les objets) et <b>います</b> (pour les êtres vivants), に indique où se trouve quelque chose : "
              "パリはフランスにあります, « Paris est en France »."),
    dict(mark="ません", title="Négatif et passé", sub="-ません, -ました, -ませんでした", particle=None,
         particles={"は", "か", "の", "を", "に", "へ"}, endings={"ません", "ました", "ませんでした", "ましたか"},
         need=lambda s, toks: re.search(r"(ません|ました|ませんでした|ましたか)[。？?]$", s),
         rule="Le verbe en -ます change de fin :\n\n"
              "<b>-ます</b> : présent ou futur. 行きます, « je vais, j'irai ».\n"
              "<b>-ません</b> : négatif. 行きません, « je ne vais pas ».\n"
              "<b>-ました</b> : passé. 行きました, « je suis allé ».\n"
              "<b>-ませんでした</b> : passé négatif. 行きませんでした, « je ne suis pas allé ».\n\n"
              "Le japonais n'a que deux temps : le passé, et un présent qui sert aussi de futur."),
]
# sentences rejected on review: slang, set phrases, forms not taught yet (話せる "pouvoir parler"), ambiguous blank
EXCLUDE = {11900840, 11390417, 4994, 201742, 11574651}
CASE = {"は", "が", "を", "に", "へ", "で", "と", "も", "から", "まで"}
ALL_PARTICLES = ["は", "を", "に", "の", "が", "で", "へ", "と", "も"]
SAME = [{"に", "へ"}, {"は", "が", "も"}]  # interchangeable often enough: never offered against each other
MAX_PER_KIND = 12
FORM_NAMES = ["présent", "négatif", "passé", "passé négatif"]
# N5 verbs for the "form" exercise: writing, meaning (French, hand-written); class and reading come from JMdict
VERBS = [("行く", "aller"), ("来る", "venir"), ("見る", "voir, regarder"), ("食べる", "manger"), ("飲む", "boire"),
         ("書く", "écrire"), ("読む", "lire"), ("聞く", "écouter, demander"), ("話す", "parler"), ("買う", "acheter"),
         ("会う", "rencontrer"), ("休む", "se reposer"), ("出る", "sortir"), ("入る", "entrer"), ("帰る", "rentrer"),
         ("言う", "dire"), ("立つ", "se lever"), ("する", "faire"), ("ある", "y avoir (objet)"), ("いる", "y avoir (être vivant)"),
         ("起きる", "se lever (du lit)"), ("寝る", "dormir"), ("待つ", "attendre"), ("使う", "utiliser"), ("遊ぶ", "jouer"),
         ("泳ぐ", "nager"), ("死ぬ", "mourir"), ("分かる", "comprendre")]

# ------------------------------------------------------------------ verb forms
# kana-only verbs whose reading other entries share (刷る, 要る): the class meant here
KANA_VERBS = {"する": {"vs-i"}, "いる": {"v1"}, "ある": {"v5r-i"}}
# verbs a sentence may use: the lesson verbs plus a few very common ones (UniDic lemmas)
VERB_LEMMAS = {w for w, _ in VERBS} | {"為る", "居る", "有る", "在る", "出来る", "成る", "来る", "行く", "見る", "言う"}
GODAN = {"う": "い", "く": "き", "ぐ": "ぎ", "す": "し", "つ": "ち", "ぬ": "に", "ぶ": "び", "む": "み", "る": "り"}


def masu_stem(word, cls):
    """Stem before -ます: 食べる -> 食べ, 行く -> 行き, する -> し, 来る -> 来 (read き)."""
    if cls == "vs-i":
        return word[:-2] + "し"
    if cls == "vk":
        return word[:-1] if word[0] == "来" else "き"
    if cls == "v1":
        return word[:-1]
    if cls.startswith("v5"):
        return word[:-1] + GODAN[word[-1]]
    raise ValueError(cls)


def masu_forms(word, kana, cls):
    stem, stem_kana = masu_stem(word, cls), masu_stem(kana, cls)
    return [[stem + e, stem_kana + e] for e in ("ます", "ません", "ました", "ませんでした")]


assert masu_forms("行く", "いく", "v5k-s")[0] == ["行きます", "いきます"]
assert masu_forms("食べる", "たべる", "v1")[3] == ["食べませんでした", "たべませんでした"]
assert masu_forms("帰る", "かえる", "v5r")[1] == ["帰りません", "かえりません"]  # looks like 食べる, but godan
assert masu_forms("来る", "くる", "vk")[2] == ["来ました", "きました"]
assert masu_forms("する", "する", "vs-i")[0] == ["します", "します"]
assert masu_forms("ある", "ある", "v5r-i")[0] == ["あります", "あります"]
assert masu_forms("待つ", "まつ", "v5t")[0] == ["待ちます", "まちます"]


def verb_class(pos):
    for text, cls in (("Ichidan verb", "v1"), ("Iku/Yuku", "v5k-s"), ("Kuru verb", "vk"), ("suru verb - included", "vs-i"),
                      ("(irregular verb)", "v5r-i"), ("Godan verb", "v5")):
        if text in pos:
            return cls
    return None


def verbs(n5):
    db = sqlite3.connect(JAMDICT)
    out = []
    for word, fr in VERBS:
        if any("一" <= c <= "鿿" and c not in n5 for c in word):
            continue
        rows = db.execute("""
            select e.idseq, (select group_concat(p.text, '|') from pos p join Sense s on s.ID = p.sid where s.idseq = e.idseq),
                   (select text from Kana where idseq = e.idseq order by ID limit 1),
                   (select count(*) from KJP where kid in (select ID from Kanji where idseq = e.idseq)) +
                   (select count(*) from KNP where kid in (select ID from Kana where idseq = e.idseq))
            from Entry e where e.idseq in (select idseq from Kanji where text = ? union select idseq from Kana where text = ?)""",
            (word, word)).fetchall()
        rows = [r for r in rows if r[1] and verb_class(r[1])]
        if not rows:
            raise SystemExit(f"no verb entry for {word}")
        # the most common entry; kana-only verbs: the entry written in kana (する "faire", not 刷る)
        _, pos, kana, _ = max(rows, key=lambda r: (verb_class(r[1]) in KANA_VERBS.get(word, {verb_class(r[1])}), r[3]))
        out.append(dict(word=word, kana=kana, fr=fr, forms=masu_forms(word, kana, verb_class(pos))))
    by = {v["word"]: v["forms"][0][0] for v in out}
    assert by["する"] == "します" and by["いる"] == "います" and by["ある"] == "あります", by
    return out


# ------------------------------------------------------------------ sentences
def load():
    native = {r[2] for r in csv.reader(open(f"{TAT}/user_languages.csv", encoding="utf-8"), delimiter="\t")
              if len(r) > 2 and r[0] == "jpn" and r[1] == "5"}
    jpn, owner = {}, {}
    for r in csv.reader(open(f"{TAT}/jpn_sentences_detailed.tsv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE):
        jpn[r[0]], owner[r[0]] = r[2], r[3]
    fra = {r[0]: r[2] for r in csv.reader(open(f"{TAT}/fra_sentences.tsv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE)}
    links = collections.defaultdict(list)
    for a, b in csv.reader(open(f"{TAT}/jpn-fra_links.tsv", encoding="utf-8"), delimiter="\t"):
        if b in fra:
            links[a].append(fra[b])
    furi = {r[0]: r[4] for r in csv.reader(open(f"{TAT}/transcriptions.csv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE)
            if len(r) >= 5 and r[1] == "jpn"}
    return jpn, owner, native, links, furi


def reading(furigana):
    """[学校|がっ|こう]に -> がっこうに"""
    return re.sub(r"\[[^|\]]+\|([^\]]+)\]", lambda m: m.group(1).replace("|", ""), furigana)


def tokens(tagger, s):
    """(surface, pos1, pos2, pos3, lemma) of each word (UniDic)."""
    return [(w.surface, w.feature.pos1, w.feature.pos2, w.feature.pos3, (w.feature.lemma or w.surface).split("-")[0]) for w in tagger(s)]


CONTENT = {"名詞", "代名詞", "動詞", "副詞", "連体詞", "感動詞", "接頭辞", "形状詞", "形容詞"}


def chunks(toks):
    """Pieces of the sentence: a content word with the particles and endings after it (学校に, 行きます)."""
    out = []
    for i, (s, p1, p2, p3, _) in enumerate(toks):
        if p1 == "補助記号" and s in "。？?":
            continue
        prev = toks[i - 1] if i else ("", "", "", "", "")
        # compound nouns (日本 語) and prefixes (お 茶) stay in one piece, but not after 毎日 (an adverb-like noun)
        starts = p1 in CONTENT and prev[1] != "接頭辞" and not (p1 == "名詞" and prev[1] == "名詞" and prev[3] != "副詞可能")
        if not out or starts:
            out.append(s)
        else:
            out[-1] += s
    return out


def groups(pieces):
    """Pieces that move together: up to and including one ending with a case particle; the verb group stays last."""
    gs, cur = [], []
    for i, p in enumerate(pieces):
        cur.append(i)
        if any(p.endswith(c) for c in CASE) and i < len(pieces) - 1:
            gs.append(cur)
            cur = []
    gs.append(cur)
    return gs


def allowed(toks, lesson, s, common):
    if not re.search("(" + "|".join(sorted(lesson["endings"], key=len, reverse=True)) + r")[。？?]$", s):
        return False
    for i, (w, p1, p2, p3, lemma) in enumerate(toks):
        if p1 == "動詞" and lemma not in VERB_LEMMAS:
            return False  # rare verbs, and forms not taught yet (話せる "can speak")
        if p1 in ("名詞", "代名詞", "副詞", "連体詞") and p2 not in ("固有名詞", "数詞") and not (common(w) or common(lemma)):
            return False  # slang and rare words (かかあ天下)
        if p1 == "助詞" and w not in lesson["particles"]:
            return False
        if p1 in ("形容詞", "形状詞"):
            return False
        if p1 == "動詞" and not (i + 1 < len(toks) and toks[i + 1][0] in ("ます", "ませ", "まし")):
            return False
        if p1 == "助動詞" and w not in ("です", "ます", "ませ", "まし", "た", "ん", "でし"):
            return False
    return True


def main():
    kanji = {e["k"]: e["lvl"] for e in json.load(open(KANJI_JSON, encoding="utf-8"))}
    db = sqlite3.connect(JAMDICT)
    frequent = {r[0] for r in db.execute("""
        select k.text from Kanji k join KJP p on p.kid = k.ID where p.text in ('ichi1', 'news1', 'spec1', 'spec2', 'gai1')
        union select k.text from Kana k join KNP p on p.kid = k.ID where p.text in ('ichi1', 'news1', 'spec1', 'spec2', 'gai1')""")}
    common = frequent.__contains__
    n5 = {k for k, l in kanji.items() if l == 5}
    jpn, owner, native, links, furi = load()
    corpus = "\n".join(jpn.values())
    tagger = fugashi.Tagger()
    pool = []
    for i, fr in links.items():
        s = jpn.get(i, "")
        if not s or owner.get(i) not in native or i not in furi or len(s) > 18 or int(i) in EXCLUDE:
            continue
        if any("一" <= c <= "鿿" and c not in n5 for c in s):
            continue
        if re.search(r"[。？?！!「」『』（）() 　]", s[:-1]):
            continue  # one plain sentence per card
        if re.sub(r"\[([^|\]]+)\|[^\]]+\]", r"\1", furi[i]) != s:
            continue  # transcription out of date
        pool.append((i, s, min(fr, key=len), reading(furi[i]), tokens(tagger, s)))  # the plainest translation
    pool.sort(key=lambda x: (len(x[1]), x[0]))
    used = set()
    lessons = []
    for n, lesson in enumerate(LESSONS, 1):
        sentences = [x for x in pool if x[0] not in used and allowed(x[4], lesson, x[1], common) and lesson["need"](x[1], x[4])]
        cards, examples = [], []
        for i, s, fr, kana, toks in sentences:
            pieces = chunks(toks)
            if len(pieces) < 2:
                continue
            punct = s[-1]
            assert "".join(pieces) + punct == s, (s, pieces)
            base = dict(src=int(i), jp=s, kana=kana, fr=fr)
            if len([c for c in cards if c["t"] == "order"]) < MAX_PER_KIND:
                cards.append(dict(base, id=f"g{n}o{i}", t="order", tiles=pieces, groups=groups(pieces), punct=punct))
                used.add(i)
                if len(examples) < 3:
                    examples.append(base)
            p = lesson["particle"]
            if p and len([c for c in cards if c["t"] == "particle"]) < MAX_PER_KIND:
                at = [k for k, t in enumerate(toks) if t[0] == p and t[1] == "助詞"]
                if len(at) == 1 and at[0] > 0:
                    k = at[0]
                    before = "".join(t[0] for t in toks[:k])
                    after = "".join(t[0] for t in toks[k + 1:])
                    prev, nxt = toks[k - 1][0], (toks[k + 1][0] if k + 1 < len(toks) else "")
                    wrong = [c for c in ALL_PARTICLES if c != p and not any(p in g and c in g for g in SAME)
                             and (prev + c + nxt) not in corpus]
                    if len(wrong) >= 3:
                        cards.append(dict(base, id=f"g{n}p{i}", t="particle", before=before, after=after, ans=p,
                                          opts=random.sample(wrong, 3)))
                        used.add(i)
        if n == 6:
            for v in verbs(n5):
                target = random.choice([1, 2, 3])
                cards.append(dict(id=f"g6f{v['word']}{target}", t="form", verb=v["word"], fr=v["fr"], forms=v["forms"],
                                  target=target, kana=v["kana"]))
        print(f"lesson {n}: {len(sentences)} sentences, " + ", ".join(f"{k} {v}" for k, v in collections.Counter(c['t'] for c in cards).items()),
              file=sys.stderr)
        assert len(cards) >= 8 and len(examples) >= 2, f"lesson {n} too short"
        lessons.append(dict(mark=lesson["mark"], title=lesson["title"], sub=lesson["sub"], rule=lesson["rule"],
                            examples=examples, cards=cards))
    json.dump(dict(forms=FORM_NAMES, lessons=lessons), open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=0)


if __name__ == "__main__":
    main()
