"""Cross-check stroke order and stroke types.

1. Hand-drawn lessons (levels 1–4) vs Make Me a Hanzi medians: same stroke count, each stroke i
   closest to median i (order), same direction.
2. Every curriculum character vs cnchar (independent stroke-order database, MIT):
   stroke count and the type of each stroke in order.
Usage: python3 verify_strokes.py <hanzi-writer-data dir> <cnchar names.json> <assets dir> <Lessons.kt> <HskPack.kt>
"""
import json, math, os, re, struct, sys
sys.path.insert(0, os.path.dirname(__file__))
from gen_hsk import norm

DATA, NAMES, ASSETS, LESSONS, HSKPACK = sys.argv[1:6]  # LESSONS: hand.tsv exported from the app
names = json.load(open(NAMES))
TYPES = ["HENG", "SHU", "PIE", "NA", "DIAN", "TI", "HENGZHE", "SHUGOU", "SHUZHE", "HENGZHEGOU", "HENGPIE"]

# cnchar stroke name -> app stroke types that are a correct match
MAP = {
    "横": {"HENG"}, "竖": {"SHU"}, "撇": {"PIE"}, "捺": {"NA"}, "点": {"DIAN"}, "点2": {"DIAN"}, "提": {"TI"},
    "横折": {"HENGZHE"}, "竖钩": {"SHUGOU"}, "横折钩": {"HENGZHEGOU"}, "横撇": {"HENGPIE"},
    "竖折": {"SHUZHE"}, "竖弯": {"SHUZHE"}, "竖弯钩": {"SHUZHE"}, "竖提": {"SHUGOU"},
    "横钩": {"HENG"}, "斜钩": {"SHUGOU"}, "卧钩": {"SHUGOU"}, "弯钩": {"SHUGOU"},
    "撇折": {"SHUZHE"}, "撇点": {"SHUZHE"}, "横折提": {"HENGZHEGOU"}, "横折弯": {"HENGZHE"},
    "横折折": {"HENGZHE"}, "横折折撇": {"HENGZHE"}, "横折折折": {"HENGZHE"}, "横折折折钩": {"HENGZHEGOU"},
    "横撇弯钩": {"HENGZHEGOU"}, "横斜钩": {"HENGZHEGOU"}, "竖折折": {"SHUZHE"}, "竖折撇": {"SHUZHE"},
    "竖折折钩": {"SHUZHE"},
}
# the first listed type is the one to use when correcting
PRIMARY = {k: sorted(v)[0] for k, v in MAP.items()}


def allowed(name):
    out = set()
    for alt in name.split("|"):
        out |= MAP.get(alt, set())
    return out


def primary(name):
    return PRIMARY.get(name.split("|")[0])


def read_lib():
    b = open(os.path.join(ASSETS, "chars.bin"), "rb").read()
    n = struct.unpack(">I", b[4:8])[0]
    o = 8
    lib = {}
    for _ in range(n):
        cp, ns = struct.unpack(">HB", b[o:o + 3]); o += 3
        ts = []
        for _ in range(ns):
            t, np_ = b[o], b[o + 1]; ts.append(TYPES[t]); o += 2 + 2 * np_
        lib[chr(cp)] = ts
    return lib


def parse_hand(path):
    """Hand-drawn lessons exported from the app: id \t glyph \t TYPE:x,y x,y;TYPE:..."""
    out = {}
    for line in open(path, encoding="utf-8"):
        lid, glyph, body = line.rstrip("\n").split("\t")
        strokes = []
        for st in body.split(";"):
            t, pts = st.split(":")
            strokes.append((t, [tuple(map(float, p.split(","))) for p in pts.split()]))
        out[glyph] = (lid, strokes)
    return out


ALIAS = {"H": "HENG", "S": "SHU", "PIE": "PIE", "NA": "NA", "D": "DIAN", "TI": "TI", "HZ": "HENGZHE", "SG": "SHUGOU",
         "SZ": "SHUZHE", "HZG": "HENGZHEGOU", "HP": "HENGPIE"}


def resample(pts, n=16):
    if len(pts) < 2:
        return pts * n
    d = [0]
    for i in range(1, len(pts)):
        d.append(d[-1] + math.dist(pts[i - 1], pts[i]))
    L = d[-1] or 1e-9
    out = []
    j = 1
    for k in range(n):
        t = L * k / (n - 1)
        while j < len(pts) - 1 and d[j] < t:
            j += 1
        f = (t - d[j - 1]) / ((d[j] - d[j - 1]) or 1e-9)
        out.append((pts[j - 1][0] + (pts[j][0] - pts[j - 1][0]) * f, pts[j - 1][1] + (pts[j][1] - pts[j - 1][1]) * f))
    return out


def mean_dist(a, b):
    return sum(math.dist(p, q) for p, q in zip(a, b)) / len(a)


problems = []

# ---- 1. hand-drawn lessons vs Make Me a Hanzi ----
hand = parse_hand(LESSONS)
print(f"Hand-drawn characters: {len(hand)}")
for glyph, (lid, strokes) in hand.items():
    if lid.startswith("s_"):
        continue
    f = os.path.join(DATA, glyph + ".json")
    med = [[norm(p) for p in m] for m in json.load(open(f))["medians"]]
    if len(med) != len(strokes):
        problems.append(f"{glyph} ({lid}): {len(strokes)} strokes in app, {len(med)} in reference")
        continue
    for i, (t, pts) in enumerate(strokes):
        r = resample(pts)
        dists = [mean_dist(r, resample(m)) for m in med]
        best = min(range(len(med)), key=lambda k: dists[k])
        rev = mean_dist(r, resample(med[i])[::-1])
        if best != i:
            problems.append(f"{glyph} ({lid}): stroke {i + 1} matches reference stroke {best + 1} (order)")
        elif rev < dists[i]:
            problems.append(f"{glyph} ({lid}): stroke {i + 1} drawn in reverse direction")
        elif dists[i] > 0.12:
            problems.append(f"{glyph} ({lid}): stroke {i + 1} is far from the reference shape ({dists[i]:.2f})")
    cn = names.get(glyph)
    if cn:
        for i, ((t, _), n) in enumerate(zip(strokes, cn)):
            if ALIAS.get(t, t) not in allowed(n):
                problems.append(f"{glyph} ({lid}): stroke {i + 1} is {t}, reference type {n}")

# ---- 2. all curriculum characters vs cnchar ----
lib = read_lib()
hsk = set(re.findall(r'Lesson\("h_[0-9a-f]+", "(.)"', open(HSKPACK, encoding="utf-8").read()))
gen = "".join(l.rstrip("\n").split("\t")[5] for l in open(os.path.join(ASSETS, "levels.tsv"), encoding="utf-8"))
curr = sorted(hsk | set(gen))
count_mismatch, type_mismatch, no_ref, checked_strokes = [], 0, [], 0
mismatch_chars = {}
for c in curr:
    cn = names.get(c)
    if not cn:
        no_ref.append(c)
        continue
    ts = lib[c]
    if len(cn) != len(ts):
        count_mismatch.append(f"{c} ({len(ts)} vs {len(cn)})")
        continue
    bad = [(i, ts[i], cn[i]) for i in range(len(ts)) if ts[i] not in allowed(cn[i])]
    checked_strokes += len(ts)
    type_mismatch += len(bad)
    if bad:
        mismatch_chars[c] = bad
print(f"Curriculum characters checked against cnchar: {len(curr) - len(no_ref)} of {len(curr)}; strokes compared: {checked_strokes}")
print(f"  stroke count differs: {len(count_mismatch)} {' '.join(count_mismatch[:30])}")
print(f"  no reference data: {len(no_ref)} {''.join(no_ref)}")
print(f"  stroke types that differ: {type_mismatch} in {len(mismatch_chars)} characters")
for c in list(mismatch_chars)[:12]:
    print("   ", c, ", ".join(f"#{i + 1} {a}≠{b}" for i, a, b in mismatch_chars[c]))
print(f"Hand-drawn problems: {len(problems)}")
for p in problems:
    print("   ", p)
