"""Generate levels 7–100 and example words.

Order: official HSK 2.0 character lists (levels 1–4), simplest (fewest strokes) first within each HSK level,
10 characters per app level. Writes:
  assets/levels.tsv    number \t band \t title \t subtitle \t intro \t characters
  assets/examples.tsv  char \t word|pinyin|meaning ;; word|pinyin|meaning ...
Usage: python3 gen_levels.py <hsk2.0 package dir> <cedict dictionary.json> <assets dir> <HskPack.kt> <Lessons.kt>
"""
import json, os, re, struct, sys
from collections import Counter
sys.path.insert(0, os.path.dirname(__file__))
from gen_library import load_dict

HSK, DICT, ASSETS, HSKPACK, LESSONS = sys.argv[1:6]
TYPES = ["HENG", "SHU", "PIE", "NA", "DIAN", "TI", "HENGZHE", "SHUGOU", "SHUZHE", "HENGZHEGOU", "HENGPIE"]
ZH = {"HENG": "横", "SHU": "竖", "PIE": "撇", "NA": "捺", "DIAN": "点", "TI": "提", "HENGZHE": "横折",
      "SHUGOU": "竖钩", "SHUZHE": "竖折", "HENGZHEGOU": "横折钩", "HENGPIE": "横撇"}
TIPS = {
    "HENGZHE": "At each 横折 corner, pause and press before turning down.",
    "HENGZHEGOU": "In 横折钩, press at the corner, go down steadily, then gather force and flick the hook.",
    "SHUGOU": "For 竖钩, press at the bottom before flicking the hook up-left.",
    "PIE": "Let every 撇 start heavy and lift gradually into a sharp tail.",
    "NA": "Grow each 捺 heavier toward the foot, then lift out flat to the right.",
    "DIAN": "Dots are small but deliberate: touch, press down, gather the tip.",
    "TI": "A 提 is quick: press, then flick up and to the right.",
    "HENGPIE": "In 横撇, a short horizontal, a firm press at the turn, then sweep left.",
    "SHUZHE": "For 竖折, go down, press at the corner, then travel right evenly.",
    "HENG": "Keep horizontals slightly rising to the right and close each end firmly.",
    "SHU": "Keep verticals straight and evenly weighted from top to bottom.",
}
PER_LEVEL = 10
BANDS = [(1, None), (2, None), (3, None), (4, 370)]  # (HSK level, max characters to use)


def short(meaning, senses=2):
    m = meaning.strip().strip("()").strip()
    parts = [p.strip() for p in m.split(";") if p.strip()]
    return "; ".join(parts[:senses]) if parts else m


def strokes_text(lo, hi):
    return f"{lo} strokes" if lo == hi else f"{lo}–{hi} strokes"


def read_chars_bin(path):
    b = open(path, "rb").read()
    n = struct.unpack(">I", b[4:8])[0]
    o = 8
    info = {}
    for _ in range(n):
        cp, ns = struct.unpack(">HB", b[o:o + 3]); o += 3
        types = []
        for _ in range(ns):
            t, np_ = b[o], b[o + 1]
            types.append(TYPES[t]); o += 2 + 2 * np_
        info[chr(cp)] = types
    return info


lib = read_chars_bin(os.path.join(ASSETS, "chars.bin"))
single, words = load_dict(DICT)
used = set(re.findall(r'Lesson\("[a-z]_[0-9a-f]+", "(.)"', open(HSKPACK, encoding="utf-8").read()))
used |= set(re.findall(r'Lesson\("c_\w+", "(.)"', open(LESSONS, encoding="utf-8").read()))

hsk_words = []
for lv in range(1, 7):
    hsk_words += [(w, lv) for w in json.load(open(os.path.join(HSK, f"HSK2.0_words_level{lv}.json")))]

levels = []
number = 7
all_chars = []
for band, limit in BANDS:
    chars = [c for c in json.load(open(os.path.join(HSK, f"HSK2.0_chars_level{band}.json")))
             if c in lib and c not in used and c not in all_chars]
    chars.sort(key=lambda c: (len(lib[c]), ord(c)))
    if limit:
        chars = chars[:limit]
    sets = [chars[i:i + PER_LEVEL] for i in range(0, len(chars), PER_LEVEL)]
    if len(sets) > 1 and len(sets[-1]) < 5:  # merge a tiny tail into the previous set
        tail = sets.pop()
        sets[-1] = sets[-1] + tail
    for k, s in enumerate(sets):
        strokes = [len(lib[c]) for c in s]
        cnt = Counter(t for c in s for t in lib[c])
        hard = [t for t, _ in cnt.most_common() if t not in ("HENG", "SHU")][:2] or ["HENG"]
        focus = "、".join(ZH[t] for t in hard)
        title = f"HSK {band} · Set {k + 1} of {len(sets)}"
        subtitle = f"{len(s)} characters · {strokes_text(min(strokes), max(strokes))} · focus {focus}"
        means = [short(single.get(c, ("", "", 0))[1], 1) for c in s[:3]]
        st = strokes_text(min(strokes), max(strokes)).replace("–", " to ")
        intro = (f"You'll write {len(s)} HSK {band} characters with {st}, "
                 f"such as {s[0]} ({means[0]}), {s[1]} ({means[1]}) and {s[2]} ({means[2]}). "
                 f"This set practises {focus} most. {TIPS[hard[0]]}")
        levels.append((number, f"HSK {band}", title, subtitle, intro, "".join(s)))
        all_chars += s
        number += 1

with open(os.path.join(ASSETS, "levels.tsv"), "w", encoding="utf-8") as f:
    for row in levels:
        f.write("\t".join(str(x).replace("\t", " ") for x in row) + "\n")

# example words for every curriculum character (hand-made levels too)
targets = list(used) + all_chars
with open(os.path.join(ASSETS, "examples.tsv"), "w", encoding="utf-8") as f:
    for c in targets:
        ex = []
        for w, lv in hsk_words:  # HSK words, easiest levels first
            if c in w and len(w) >= 2 and w in words and all(ch in lib for ch in w):
                py, mean, _ = words[w]
                ex.append(f"{w}|{py}|{short(mean).replace('|', '/')}")
            if len(ex) == 3:
                break
        if ex:
            f.write(c + "\t" + ";;".join(ex) + "\n")

print(f"{len(levels)} generated levels (7–{number - 1}), {len(all_chars)} characters;",
      f"examples for {sum(1 for _ in open(os.path.join(ASSETS, 'examples.tsv'), encoding='utf-8'))} characters")
