"""Generate HskPack.kt from hanzi-writer-data medians (Make Me a Hanzi, Arphic Public License).

Each median is converted to the app's 0..1 box (y down), simplified, and given a StrokeType
by its shape so the app knows the ideal pressure profile.
"""
import json, math, os, sys


LEVELS = [
    (5, "HSK 1 · Numbers & Basics", "常用字 · Everyday characters, auto-checked stroke data", 0.105, 0.33, [
        ("四", "sì", "four"), ("五", "wǔ", "five"), ("六", "liù", "six"), ("七", "qī", "seven"),
        ("八", "bā", "eight"), ("九", "jiǔ", "nine"), ("上", "shàng", "up"), ("下", "xià", "down"),
        ("土", "tǔ", "earth"), ("工", "gōng", "work"), ("千", "qiān", "thousand"), ("午", "wǔ", "noon"),
        ("干", "gān", "dry"), ("主", "zhǔ", "master"), ("正", "zhèng", "upright"), ("头", "tóu", "head"),
        ("半", "bàn", "half"), ("本", "běn", "root / book"), ("末", "mò", "end"), ("米", "mǐ", "rice"),
    ]),
    (6, "HSK 1 · People & Nature", "人与自然 · Longer characters with hooks and turns", 0.10, 0.31, [
        ("女", "nǚ", "woman"), ("子", "zǐ", "child"), ("月", "yuè", "moon"), ("田", "tián", "field"),
        ("目", "mù", "eye"), ("白", "bái", "white"), ("火", "huǒ", "fire"), ("手", "shǒu", "hand"),
        ("心", "xīn", "heart"), ("生", "shēng", "life"), ("出", "chū", "out"), ("不", "bù", "not"),
        ("文", "wén", "writing"), ("方", "fāng", "square"), ("今", "jīn", "today"), ("少", "shǎo", "few"),
        ("好", "hǎo", "good"), ("你", "nǐ", "you"), ("我", "wǒ", "I / me"), ("水", "shuǐ", "water"),
    ]),
]


def norm(p):
    return (p[0] / 1024.0, (900 - p[1]) / 1024.0)


def rdp(pts, eps):
    if len(pts) < 3:
        return pts
    a, b = pts[0], pts[-1]
    dx, dy = b[0] - a[0], b[1] - a[1]
    L = math.hypot(dx, dy) or 1e-9
    best, idx = -1, 0
    for i in range(1, len(pts) - 1):
        d = abs(dy * pts[i][0] - dx * pts[i][1] + b[0] * a[1] - b[1] * a[0]) / L
        if d > best:
            best, idx = d, i
    if best > eps:
        return rdp(pts[: idx + 1], eps)[:-1] + rdp(pts[idx:], eps)
    return [a, b]


def length(pts):
    return sum(math.dist(pts[i - 1], pts[i]) for i in range(1, len(pts)))


def direction(a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    ang = math.degrees(math.atan2(dy, dx))  # y down: 0 right, 90 down, 180 left, -90 up
    return dx, dy, ang


def kind(a, b):
    """Classify one straight segment."""
    dx, dy, ang = direction(a, b)
    if -25 <= ang <= 20:
        return "H"          # horizontal, rightward (slightly rising allowed)
    if 65 <= ang <= 115:
        return "S"          # vertical down
    if 115 < ang <= 175:
        return "P"          # down-left
    if 20 < ang < 65:
        return "N"          # down-right
    if -80 <= ang < -25:
        return "T"          # rising up-right
    if ang > 175 or ang < -100:
        return "L"          # leftward / up-left (hook)
    return "U"


def classify(raw):
    pts = rdp(raw, 0.035)
    L = length(raw)
    segs = [(pts[i - 1], pts[i]) for i in range(1, len(pts))]
    # drop tiny segments for type logic
    big = [s for s in segs if math.dist(*s) > 0.04] or segs
    kinds = [kind(*s) for s in big]
    first, last = kinds[0], kinds[-1]
    lastlen = math.dist(*big[-1])
    overall = kind(raw[0], raw[-1])
    if overall == "S" and raw[-1][0] < raw[0][0] - 0.1:
        overall = "P"
    hook = len(kinds) >= 2 and last in ("L", "T", "U") and lastlen < 0.2

    if len(kinds) <= 2 and ((L < 0.20 and overall in ("N", "S")) or L < 0.12):
        return "DIAN", None
    if len(kinds) == 1 or set(kinds) <= {"S", "P"}:
        k = first
        # a "vertical" whose end swings clearly left is a 竖撇 (vertical-start left-falling)
        if k == "S" and raw[-1][0] < raw[0][0] - 0.06:
            k = "P"
        return {"H": "HENG", "S": "SHU", "P": "PIE", "N": "NA", "T": "TI", "L": "PIE", "U": "SHU"}[k], None
    if first == "H" and any(k == "S" or k == "P" for k in kinds[1:]):
        corner = big[0][1]
        if hook:
            return "HENGZHEGOU", corner
        if kinds[1] == "P":
            return "HENGPIE", corner
        return "HENGZHE", corner
    if first == "S" and "H" in kinds[1:]:
        return "SHUZHE", big[0][1]
    if first == "S" and hook and overall != "P":
        return "SHUGOU", None
    if first == "S" and "P" in kinds[1:] and "H" not in kinds:
        return "PIE", None  # 竖撇: starts vertical, sweeps left
    if first == "H" and hook:
        return "HENG", None  # 横钩 – treat as heng
    # curves: fall back on overall direction
    if overall == "P":
        return "PIE", None
    return {"H": "HENG", "S": "SHU", "P": "PIE", "N": "NA", "T": "TI", "L": "PIE", "U": "PIE"}[overall], None


# ---- stroke types from cnchar (independent stroke-order database, MIT) ----
CN_MAP = {
    "横": "HENG", "竖": "SHU", "撇": "PIE", "捺": "NA", "点": "DIAN", "点2": "DIAN", "提": "TI",
    "横折": "HENGZHE", "竖钩": "SHUGOU", "横折钩": "HENGZHEGOU", "横撇": "HENGPIE",
    "竖折": "SHUZHE", "竖弯": "SHUZHE", "竖弯钩": "SHUZHE", "竖提": "SHUGOU",
    "横钩": "HENG", "斜钩": "SHUGOU", "卧钩": "SHUGOU", "弯钩": "SHUGOU",
    "撇折": "SHUZHE", "撇点": "SHUZHE", "横折提": "HENGZHEGOU", "横折弯": "HENGZHE",
    "横折折": "HENGZHE", "横折折撇": "HENGZHE", "横折折折": "HENGZHE", "横折折折钩": "HENGZHEGOU",
    "横撇弯钩": "HENGZHEGOU", "横斜钩": "HENGZHEGOU", "竖折折": "SHUZHE", "竖折撇": "SHUZHE",
    "竖折折钩": "SHUZHE",
}
_CN = None


def cn_names():
    """Stroke names per character from cnchar, exported to JSON (env CNCHAR_NAMES)."""
    global _CN
    if _CN is None:
        p = os.environ.get("CNCHAR_NAMES")
        _CN = json.load(open(p)) if p and os.path.exists(p) else {}
    return _CN


def sharpest_corner(raw):
    pts = rdp(raw, 0.03)
    best, corner = -1.0, None
    for i in range(1, len(pts) - 1):
        a = math.atan2(pts[i][1] - pts[i - 1][1], pts[i][0] - pts[i - 1][0])
        b = math.atan2(pts[i + 1][1] - pts[i][1], pts[i + 1][0] - pts[i][0])
        d = abs((b - a + math.pi) % (2 * math.pi) - math.pi)
        if d > best:
            best, corner = d, pts[i]
    return corner or raw[len(raw) // 2]


def stroke_types(ch, medians):
    """Type + corner for each stroke: cnchar's names when available (counts must match), else geometry."""
    names = cn_names().get(ch)
    out = []
    for i, raw in enumerate(medians):
        t, corner = classify(raw)
        if names and len(names) == len(medians):
            alts = [CN_MAP[a] for a in names[i].split("|") if a in CN_MAP]
            if alts and t not in alts:
                t = alts[0]
                corner = None
            if t in ("HENGZHE", "SHUZHE", "HENGPIE", "HENGZHEGOU") and corner is None:
                corner = sharpest_corner(raw)
        out.append((t, corner))
    return out


def build_path(t, raw, corner):
    """Build the path so turn/hook anchors land on the vertex indices the app expects."""
    s, e = raw[0], raw[-1]
    if t in ("HENGZHE", "SHUZHE", "HENGPIE") and corner:
        rest = rdp([p for p in raw if True], 0.012)
        ci = min(range(len(rest)), key=lambda i: math.dist(rest[i], corner))
        tail = rest[ci + 1:] or [e]
        return [s, rest[ci]] + tail
    if t == "SHUGOU":
        # [start, mid-vertical, bottom, hook end]
        bi = max(range(len(raw)), key=lambda i: raw[i][1])
        b = raw[bi]
        mid = ((s[0] + b[0]) / 2, (s[1] + b[1]) / 2)
        return [s, mid, b, e]
    if t == "HENGZHEGOU" and corner:
        ci = min(range(len(raw)), key=lambda i: math.dist(raw[i], corner))
        after = raw[ci:]
        bi = max(range(len(after)), key=lambda i: after[i][1])
        b = after[bi]
        c = raw[ci]
        mid = ((c[0] + b[0]) / 2, (c[1] + b[1]) / 2)
        return [s, c, mid, b, e]
    pts = rdp(raw, 0.012)
    if len(pts) < 2:
        pts = [s, e]
    return pts


def fmt(p):
    return f"p({p[0]:.3f}f, {p[1]:.3f}f)"


def main(DATA, OUT):
    out = []
    out.append("// GENERATED by tools/gen_hsk.py from hanzi-writer-data (Make Me a Hanzi).")
    out.append("// Character data © Arphic Technology / Make Me a Hanzi, Arphic Public License (see assets/ARPHICPL.TXT).")
    out.append("package com.brushmaster.app.data\n")
    out.append("import com.brushmaster.app.engine.Pt\n")
    out.append("private fun p(x: Float, y: Float) = Pt(x, y)")
    out.append("private fun s(type: StrokeType, vararg pts: Pt) = ModelStroke(type, pts.toList())\n")
    out.append("object HskPack {")
    out.append("    val levels: List<Level> = listOf(")
    report = []
    for num, title, sub, tol, ptol, chars in LEVELS:
        out.append(f'        Level({num}, "{title}", "{sub}", shapeTolerance = {tol}f, pressureTolerance = {ptol}f, lessons = listOf(')
        for ch, py, en in chars:
            d = json.load(open(f"{DATA}/{ch}.json"))
            strokes = []
            types = []
            meds = [[norm(p) for p in m] for m in d["medians"]]
            for raw, (t, corner) in zip(meds, stroke_types(ch, meds)):
                path = build_path(t, raw, corner)
                types.append(t)
                strokes.append(f"s(StrokeType.{t}, " + ", ".join(fmt(p) for p in path) + ")")
            report.append(f"{ch} {' '.join(types)}")
            cid = f"h_{ord(ch):x}"
            out.append(f'            Lesson("{cid}", "{ch}", "{en}", "{py}", listOf(')
            out.append("                " + ",\n                ".join(strokes) + ")),")
        out.append("        )),")
    out.append("    )")
    out.append("}")
    open(OUT, "w").write("\n".join(out) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
