"""Words (≈1,000), character stories, example sentences, longer level lessons and script-style fonts.

Outputs in app/src/main/assets:
  words.tsv     group \t word \t pinyin \t meaning                     (HSK 1–4 words + idioms + festive)
  charinfo.tsv  char \t rank \t structure \t parts \t sentence \t translation
  examples.tsv  char \t word|pinyin|meaning ;; ...                      (up to 5 words)
  levels.tsv    (7th column added) a longer lesson for each level 7–100
  styles.tsv    char \t styles available (x 行, c 草, l 隶, z 篆) \t form used by the seal font
  fonts/        xing.ttf cao.ttf (subsets, OFL), li.ttf zhuan.otf (unmodified originals)

Sources: HSK 2.0 lists; CC-CEDICT (CC BY-SA 4.0); cjk-decomp + character frequency (hanzi npm, MIT);
Tatoeba sentences (CC BY 2.0 FR); fonts: Zhi Mang Xing & Liu Jian Mao Cao (SIL OFL 1.1),
临海隶书 (free for commercial use), 崇羲篆體 (Academia Sinica, free for commercial use).
"""
import json, os, re, shutil, struct, sys
from collections import Counter
sys.path.insert(0, os.path.dirname(__file__))
from gen_library import load_dict

HSK = "/tmp/hskl/package"
CEDICT = "/tmp/cedict/package/data/dictionary.json"
HANZI = "/tmp/extra/node_modules/hanzi/lib/data"
EXTRA = "/tmp/extra"
FONTS = "/tmp/fonts"
ROOT = os.path.join(os.path.dirname(__file__), "..")
ASSETS = os.path.join(ROOT, "app/src/main/assets")

single, words = load_dict(CEDICT)


def short(m, senses=2):
    m = m.strip().strip("()").strip()
    parts = [p.strip() for p in m.split(";") if p.strip()]
    return "; ".join(parts[:senses]) if parts else m


def js_text(name):
    s = open(os.path.join(HANZI, name), encoding="utf-8").read()
    return s[s.index("`") + 1: s.rindex("`")]


# ---------- library characters ----------
def read_lib():
    b = open(os.path.join(ASSETS, "chars.bin"), "rb").read()
    n = struct.unpack(">I", b[4:8])[0]
    o = 8
    out = set()
    for _ in range(n):
        cp, ns = struct.unpack(">HB", b[o:o + 3]); o += 3
        for _ in range(ns):
            o += 2 + 2 * b[o + 1]
        out.add(chr(cp))
    return out


lib = read_lib()
levels_rows = [l.rstrip("\n").split("\t") for l in open(os.path.join(ASSETS, "levels.tsv"), encoding="utf-8")]
gen_chars = "".join(r[5] for r in levels_rows)
hand = "一二三十人大口日中山木小王天永"
hskpack = "四五六七八九上下土工千午干主正头半本末米女子月田目白火手心生出不文方今少好你我水"
curriculum = list(dict.fromkeys(hand + hskpack + gen_chars))

# ---------- 1. words and idioms (≈1,000) ----------
hsk_words = {lv: json.load(open(f"{HSK}/HSK2.0_words_level{lv}.json")) for lv in range(1, 7)}
groups = []
for lv in range(1, 5):
    ws = [w for w in hsk_words[lv] if len(w) >= 2 and w in words and all(c in lib for c in w)]
    groups.append((f"HSK {lv} words", ws))
cedict = json.load(open(CEDICT))["all"]
is_idiom = {}
for e in cedict:
    defs = e[3] if isinstance(e[3], list) else [e[3]]
    if len(e[1]) == 4 and any("(idiom)" in x for x in defs):
        is_idiom.setdefault(e[1], e)
# well-known idioms first: those in the HSK 5–6 vocabulary, then others made of common characters
hsk14_chars = set()
for lv in range(1, 5):
    hsk14_chars |= set(json.load(open(f"{HSK}/HSK2.0_chars_level{lv}.json")))
known = [w for lv in (5, 6) for w in hsk_words[lv] if w in is_idiom and all(c in lib for c in w)]
more = [w for w in is_idiom if w not in known and all(c in hsk14_chars for c in w)]
target_total = 1000
festive = ["新年快乐", "春节快乐", "恭喜发财", "万事如意", "一路平安", "身体健康", "心想事成", "生日快乐", "中秋快乐", "年年有余"]
base = sum(len(g[1]) for g in groups) + len(festive)
need = max(100, target_total - base)
idioms = (known + more)[:need]
groups.append(("Idioms 成语", idioms))
groups.append(("Festive 节日", festive))
FEST_MEAN = {"春节快乐": "Happy Spring Festival", "身体健康": "good health", "中秋快乐": "Happy Mid-Autumn Festival",
             "生日快乐": "happy birthday", "年年有余": "abundance year after year"}
n_words = 0
with open(os.path.join(ASSETS, "words.tsv"), "w", encoding="utf-8") as f:
    for g, ws in groups:
        for w in ws:
            py, mean, _ = words.get(w, ("", "", 0))
            if not py:
                py = " ".join(single.get(c, ("?",))[0] for c in w)
            mean = FEST_MEAN.get(w) or short(mean).replace("(idiom)", "").strip(" ;,") or "—"
            f.write(f"{g}\t{w}\t{py}\t{mean}\n")
            n_words += 1
print("words:", n_words, {g: len(ws) for g, ws in groups})

# ---------- 2. character stories ----------
decomp = {}
for line in js_text("cjk-decomp.txt.js").splitlines():
    if ":" in line:
        k, v = line.split(":", 1)
        decomp[k] = v
rank = {}
for line in js_text("frequencyjunda.txt.js").splitlines():
    p = line.split("\t")
    if len(p) > 2 and p[0].isdigit() and len(p[1]) == 1:
        rank.setdefault(p[1], int(p[0]))

RADICALS = {
    "亻": "person", "氵": "water", "扌": "hand", "讠": "speech", "忄": "heart", "艹": "grass", "宀": "roof",
    "纟": "silk", "钅": "metal", "饣": "food", "辶": "walk", "阝": "mound / city", "刂": "knife", "礻": "spirit",
    "衤": "clothing", "犭": "animal", "⺮": "bamboo", "罒": "net", "冫": "ice", "丬": "bed", "彳": "step",
    "攵": "strike", "灬": "fire", "⺌": "small", "⺊": "divination", "⺈": "knife", "龴": "private", "亠": "lid",
    "冖": "cover", "勹": "wrap", "匚": "box", "囗": "enclosure", "广": "shelter", "疒": "sickness", "耂": "old",
    "⺗": "heart", "⻊": "foot", "𧾷": "foot", "⺼": "flesh", "月": "moon / flesh", "王": "king / jade",
    "虍": "tiger", "覀": "west / cover", "⺶": "sheep", "爫": "claw", "癶": "legs", "卩": "seal", "厂": "cliff",
    "廴": "stride", "彡": "bristles", "夂": "go", "尸": "body", "车": "vehicle", "贝": "shell / money",
    "见": "see", "门": "door", "页": "page / head", "马": "horse", "鸟": "bird", "鱼": "fish", "足": "foot",
}


def meaning_of(part):
    if part in RADICALS:
        return RADICALS[part]
    if part in single:
        return short(single[part][1], 1)
    return ""


def structure(c):
    v = decomp.get(c, "")
    code = v.split("(")[0] if "(" in v else ""
    parts = re.findall(r"\(([^)]*)\)", v)
    comps = [p for p in parts[0].split(",")] if parts else []
    comps = [x for x in comps if x and not x.isdigit()]
    kind = ("lr" if code.startswith("a") else "tb" if code.startswith("d") else
            "en" if code.startswith("s") else "rep" if code.startswith("r") or code.startswith("w") else "one")
    return kind, comps


# example sentences: shortest first, prefer sentences made of common characters
sents = json.load(open(f"{EXTRA}/sentences_short.json"))
common = set(curriculum)
by_char = {}
for s, en, _ in sorted(sents, key=lambda x: (len(x[0]), x[0])):
    score = sum(ch in common for ch in s) / max(1, len(s))
    if score < 0.8:
        continue
    for ch in set(s):
        if ch in common and ch not in by_char:
            by_char[ch] = (s, en)

with open(os.path.join(ASSETS, "charinfo.tsv"), "w", encoding="utf-8") as f:
    n_story = n_sent = 0
    for c in curriculum:
        kind, comps = structure(c)
        named = [(p, meaning_of(p)) for p in comps if p != c and len(p) == 1]
        named = [(p, m) for p, m in named if m]
        parts = "|".join(f"{p}:{m.replace('|', '/')}" for p, m in named) if len(named) >= 2 else ""
        s, en = by_char.get(c, ("", ""))
        n_story += bool(parts)
        n_sent += bool(s)
        f.write(f"{c}\t{rank.get(c, 0)}\t{kind}\t{parts}\t{s}\t{en.replace(chr(9), ' ')}\n")
print(f"character stories: {len(curriculum)} characters, {n_story} with parts, {n_sent} with example sentences")

# ---------- 3. more example words (up to 5) ----------
all_hsk = [(w, lv) for lv in range(1, 7) for w in hsk_words[lv]]
with open(os.path.join(ASSETS, "examples.tsv"), "w", encoding="utf-8") as f:
    for c in curriculum:
        ex = []
        for w, lv in all_hsk:
            if c in w and len(w) >= 2 and w in words and all(ch in lib for ch in w):
                py, mean, _ = words[w]
                ex.append(f"{w}|{py}|{short(mean).replace('|', '/')}")
            if len(ex) == 5:
                break
        if ex:
            f.write(c + "\t" + ";;".join(ex) + "\n")

# ---------- 4. longer level lessons ----------
TECH = {
    "HENG": ("横 (horizontal)", "Enter with a small downward press, glide to the right rising very slightly, then pause and press to close the end.",
             "writing it perfectly flat or ending it with a flick — a horizontal should look calm and finished."),
    "SHU": ("竖 (vertical)", "Press in, then move straight down with even weight; for a 'hanging needle' end, lift gradually.",
            "letting it lean or go thin halfway — keep the brush upright (中锋) all the way."),
    "PIE": ("撇 (left-falling)", "Start heavy, sweep down-left and lift steadily so the tail ends in a fine point.",
            "lifting too early (a stub) or pressing to the very end (a blunt club)."),
    "NA": ("捺 (right-falling)", "Start light, grow heavier toward the foot, pause, then push out flat to the right and lift.",
           "keeping the same width all the way — a 捺 needs its wide 'foot'."),
    "DIAN": ("点 (dot)", "Touch lightly, press down into the dot and gather the tip; dots are small but deliberate.",
             "making dots too big or round — each dot has a direction."),
    "TI": ("提 (rising)", "Press, then flick up and to the right quickly, lifting as you go.",
           "writing it slowly — a rising stroke is one quick movement."),
    "HENGZHE": ("横折 (horizontal-turn)", "Glide across, pause at the corner and press, then go straight down.",
                "rounding the corner — pause and press so it looks crisp."),
    "SHUGOU": ("竖钩 (vertical-hook)", "Go down steadily, press at the bottom to gather force, then flick the hook up-left.",
               "a long lazy hook — keep it short and sharp."),
    "SHUZHE": ("竖折 / 竖弯 (vertical-turn)", "Go down, press at the corner, then travel right evenly.",
               "a slanted corner — the turn should be close to a right angle."),
    "HENGZHEGOU": ("横折钩 (horizontal-turn-hook)", "Glide across, press at the corner, go down, then gather force and flick the hook.",
                   "skipping the press at the corner or hooking too far."),
    "HENGPIE": ("横撇 (horizontal-left-falling)", "A short horizontal, a firm press at the turn, then sweep left and lift.",
                "making the horizontal part too long."),
}
STRUCT = {
    "lr": "left–right (⿰): keep the left part narrower and let the right part carry the weight; align their tops",
    "tb": "top–bottom (⿱): stack the parts on one centre line and keep the top part a little narrower",
    "en": "enclosed (囗): write the frame first, fill the inside, and close the bottom last (先进后关门)",
    "rep": "repeated parts: make the copies slightly different in size so the character does not look stiff",
    "one": "single unit: find the main stroke and build the character around it",
}
HISTORY = [
    "Chinese writing first appears on oracle bones (甲骨文) about 3,200 years ago, cut into turtle shells and bones for divination.",
    "Bronze script (金文, also called great seal 大篆) was cast into ritual vessels during the Zhou dynasty; its lines are thick and rounded.",
    "The First Emperor of Qin unified writing as small seal script (小篆) around 221 BC: even, curving lines and tall, symmetrical shapes.",
    "Clerical script (隶书) grew out of quick official writing in the Qin and Han dynasties. Look for flat, wide characters and the 'silkworm head, goose tail' (蚕头燕尾).",
    "Regular script (楷书), the style you practise here, matured in the Tang dynasty and is still the model for learning to write.",
    "Running script (行书) is regular script written faster: strokes connect and corners soften. Wang Xizhi's 兰亭序 (353 AD) is its most famous work.",
    "Cursive script (草书) compresses whole characters into a few flowing movements; Zhang Xu and Huai Su were famous for 'wild cursive' (狂草).",
    "The character 永 holds all eight basic stroke movements — the 'Eight Principles of Yong' (永字八法) taught for over 1,000 years.",
    "The 'four treasures of the study' (文房四宝) are brush, ink, paper and inkstone: 笔、墨、纸、砚.",
    "Yan Zhenqing (颜真卿) wrote regular script that is broad and strong; students often copy his 多宝塔碑.",
    "Liu Gongquan (柳公权) wrote lean, upright regular script with sharp corners — 'Yan's muscle, Liu's bone' (颜筋柳骨).",
    "Ouyang Xun (欧阳询) is known for tight, balanced structure; his 九成宫醴泉铭 is a classic model for beginners.",
    "Calligraphers say 'the brush follows the heart' (心正则笔正): a steady mind gives steady strokes.",
    "Rice-grid paper (米字格) helps beginners place every stroke; the centre lines show balance and the diagonals show slant.",
    "Good posture matters: sit upright, feet flat, and hold the brush vertically for centre-tip strokes (中锋).",
    "Traditional learning moves from tracing (描红) to copying (临摹) to writing from memory (背临) — the same three practice modes in this app.",
    "Su Shi (苏轼), Huang Tingjian (黄庭坚), Mi Fu (米芾) and Cai Xiang (蔡襄) are the four great calligraphers of the Song dynasty.",
    "Chinese New Year couplets (春联) are written in black or gold ink on red paper and pasted beside the door for good luck.",
    "A seal (印章) stamped in red ink signs a finished work; seal carving usually uses small seal script.",
    "Ink is ground from an ink stick on an inkstone with a little water; grinding slowly is said to calm the mind before writing.",
    "Rhythm matters as much as shape: calligraphers talk about the 'breath' (气) that runs from one stroke to the next.",
    "Empty space is part of the design: a well-written character balances black (strokes) and white (paper) — 计白当黑.",
    "Stroke order rules of thumb: top before bottom, left before right, horizontal before vertical, outside before inside, close the frame last.",
    "Many characters share a radical that hints at meaning — 氵 for water, 亻 for person, 木 for wood — which helps you remember them.",
]

lesson_rows = []
for i, r in enumerate(levels_rows):
    chars = r[5]
    cnt = Counter()
    for c in chars:
        for t in []:
            pass
    # focus strokes were already chosen in gen_levels (subtitle) — reuse them
    focus = r[3].split("focus ")[-1].split("、")
    zh2type = {"横": "HENG", "竖": "SHU", "撇": "PIE", "捺": "NA", "点": "DIAN", "提": "TI", "横折": "HENGZHE",
               "竖钩": "SHUGOU", "竖折": "SHUZHE", "横折钩": "HENGZHEGOU", "横撇": "HENGPIE"}
    tech = [TECH[zh2type[z]] for z in focus if z in zh2type][:2]
    kinds = Counter(structure(c)[0] for c in chars)
    top_kind, top_n = kinds.most_common(1)[0]
    text = []
    for name, how, mistake in tech:
        text.append(f"Technique — {name}: {how} Common mistake: {mistake}")
    text.append(f"Structure — {top_n} of {len(chars)} characters here are {STRUCT[top_kind]}.")
    stories = [c for c in chars if len([p for p in structure(c)[1] if meaning_of(p)]) >= 2][:2]
    for c in stories:
        comps = [p for p in structure(c)[1] if meaning_of(p)]
        text.append(f"Memory hint — {c} ({short(single.get(c, ('', '', 0))[1], 1)}) is built from "
                    + " + ".join(f"{p} ({meaning_of(p)})" for p in comps[:3]) + ".")
    text.append("History — " + HISTORY[i % len(HISTORY)])
    lesson = " ".join(text).replace("\t", " ")
    lesson_rows.append(r[:6] + [lesson])
with open(os.path.join(ASSETS, "levels.tsv"), "w", encoding="utf-8") as f:
    for r in lesson_rows:
        f.write("\t".join(r) + "\n")
print("level lessons:", len(lesson_rows), "| example:", lesson_rows[10][6][:300])

# ---------- 5. script-style fonts ----------
from fontTools.ttLib import TTFont
from fontTools import subset

trad = json.load(open(f"{EXTRA}/trad.json"))
word_chars = set("".join(w for _, ws in groups for w in ws))
needed = sorted(set(curriculum) | word_chars)
os.makedirs(os.path.join(ASSETS, "fonts"), exist_ok=True)
src = {
    "x": f"{FONTS}/zhi-mang-xing/package/ZhiMangXing-Regular.ttf",
    "c": f"{FONTS}/liu-jian-mao-cao/package/Liu Jian Mao Cao.ttf",
    "l": f"{FONTS}/lin-hai-li-shu/package/临海隶书(官方原版).ttf",
    "z": f"{FONTS}/chong-xi-small-seal/package/Chong Xi Small Seal.otf",
}
cmaps = {k: TTFont(v, lazy=True).getBestCmap() for k, v in src.items()}
for key, out in (("x", "xing.ttf"), ("c", "cao.ttf")):  # OFL allows subsetting
    opts = subset.Options(); opts.name_IDs = ["*"]; opts.notdef_outline = True
    font = TTFont(src[key])
    sub = subset.Subsetter(opts)
    sub.populate(text="".join(needed))
    sub.subset(font)
    font.save(os.path.join(ASSETS, "fonts", out))
shutil.copyfile(src["l"], os.path.join(ASSETS, "fonts", "li.ttf"))      # unmodified
shutil.copyfile(src["z"], os.path.join(ASSETS, "fonts", "zhuan.otf"))   # unmodified
with open(os.path.join(ASSETS, "styles.tsv"), "w", encoding="utf-8") as f:
    cov = Counter()
    for c in needed:
        flags = ""
        for k in "xcl":
            if ord(c) in cmaps[k]:
                flags += k; cov[k] += 1
        seal = c if ord(c) in cmaps["z"] else trad.get(c, "")
        if seal and ord(seal) in cmaps["z"]:
            flags += "z"; cov["z"] += 1
        else:
            seal = ""
        f.write(f"{c}\t{flags}\t{seal}\n")
print("style coverage of", len(needed), "characters:", dict(cov))
for fn in os.listdir(os.path.join(ASSETS, "fonts")):
    print("  font", fn, os.path.getsize(os.path.join(ASSETS, "fonts", fn)) // 1024, "KB")
