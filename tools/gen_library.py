"""Build the offline character library assets for "Write any character".

  chars.bin  : stroke medians for ~9,000 characters with their auto-detected stroke types
               (Make Me a Hanzi / hanzi-writer-data, Arphic Public License)
  dict.tsv   : pinyin + short English meaning for each character (CC-CEDICT, CC BY-SA 4.0)

Usage: python3 gen_library.py <hanzi-writer-data dir> <cc-cedict dictionary.json> <assets dir>
"""
import json, os, struct, sys, re
sys.path.insert(0, os.path.dirname(__file__))
from gen_hsk import classify, build_path, norm, stroke_types

TYPES = ["HENG", "SHU", "PIE", "NA", "DIAN", "TI", "HENGZHE", "SHUGOU", "SHUZHE", "HENGZHEGOU", "HENGPIE"]

TONES = {"a": "āáǎà", "e": "ēéěè", "i": "īíǐì", "o": "ōóǒò", "u": "ūúǔù", "ü": "ǖǘǚǜ"}


def syl(s):
    s = s.replace("u:", "ü").replace("v", "ü")
    m = re.match(r"^([a-zA-Zü]+)([1-5])$", s)
    if not m:
        return s
    w, t = m.group(1), int(m.group(2))
    if t == 5:
        return w
    lw = w.lower()
    if "a" in lw: i = lw.index("a")
    elif "e" in lw: i = lw.index("e")
    elif "ou" in lw: i = lw.index("o")
    else:
        i = max(lw.rfind(c) for c in "iouü")
    v = lw[i] if i >= 0 else ""
    if v not in TONES:
        return w
    return w[:i] + TONES[v][t - 1] + w[i + 1:]


def pinyin(p):
    return " ".join(syl(x) for x in p.split())


def load_dict(path):
    d = json.load(open(path))["all"]
    single, words = {}, {}
    for e in d:
        trad, simp, py, defs = e[:4]
        if not defs:
            continue
        first = defs[0] if isinstance(defs, list) else defs.split("/")[0]
        # prefer the common reading over surnames, proper names and variant forms
        prio = 0
        if py[:1].isupper() or first.startswith("surname"):
            prio = 2
        if "variant of" in first or first.startswith("used in") or first.startswith("see "):
            prio = 3
        meaning = re.sub(r"\(.*?\)", "", first).strip() or first
        meaning = meaning[:48]
        if len(trad) == 1 and trad != simp and trad not in single:
            single[trad] = (pinyin(py).lower(), meaning, prio + 1)
        if len(simp) == 1:
            if simp not in single or prio < single[simp][2]:
                single[simp] = (pinyin(py).lower(), meaning, prio)
        elif 2 <= len(simp) <= 4:
            if simp not in words or prio < words[simp][2]:
                words[simp] = (pinyin(py).lower(), meaning, prio)
    return single, words


def main(data, dict_json, assets):
    single, words = load_dict(dict_json)
    files = sorted(f for f in os.listdir(data) if f.endswith(".json") and len(f) == 6)
    entries = []
    for f in files:
        ch = f[0]
        if not ("一" <= ch <= "鿿"):
            continue
        d = json.load(open(os.path.join(data, f)))
        strokes = []
        ok = True
        meds = [[norm(p) for p in m] for m in d["medians"]]
        for raw, (t, corner) in zip(meds, stroke_types(ch, meds)):
            path = build_path(t, raw, corner)[:255]
            if len(path) < 2:
                ok = False
                break
            q = [(max(0, min(255, round(x * 255))), max(0, min(255, round(y * 255)))) for x, y in path]
            strokes.append((TYPES.index(t), q))
        if ok and strokes and len(strokes) < 256:
            entries.append((ord(ch), strokes))
    os.makedirs(assets, exist_ok=True)
    with open(os.path.join(assets, "chars.bin"), "wb") as out:
        out.write(b"BML1")
        out.write(struct.pack(">I", len(entries)))
        for cp, strokes in entries:
            out.write(struct.pack(">HB", cp, len(strokes)))
            for t, q in strokes:
                out.write(struct.pack(">BB", t, len(q)))
                for x, y in q:
                    out.write(struct.pack(">BB", x, y))
    n = 0
    with open(os.path.join(assets, "dict.tsv"), "w") as out:
        for cp, _ in entries:
            ch = chr(cp)
            if ch in single:
                py, mean, _ = single[ch]
                out.write(f"{ch}\t{py}\t{mean.replace(chr(9), ' ')}\n")
                n += 1
    print(len(entries), "characters,", n, "with dictionary entries")
    return words


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3])
