package com.brushmaster.app.data

import com.brushmaster.app.engine.Pt

/**
 * Basic brush stroke types. Each has a characteristic pressure profile:
 * where the brush presses down (thick) and where it lifts (thin).
 * Profiles are (position along stroke 0..1, pressure 0..1) control points.
 */
enum class StrokeType(
    val zh: String, val pinyin: String, val en: String,
    val profile: List<Pair<Float, Float>>,
    val tip: String,
    /** Corners/hooks: (index of the path vertex, where that vertex sits in [profile]'s 0..1 scale). */
    val anchors: List<Pair<Int, Float>> = emptyList(),
) {
    HENG("横", "héng", "Horizontal",
        listOf(0f to 0.80f, 0.15f to 0.55f, 0.80f to 0.50f, 0.92f to 0.85f, 1f to 0.60f),
        "Press in at the start, ease off and glide, press again to close the end."),
    SHU("竖", "shù", "Vertical",
        listOf(0f to 0.85f, 0.15f to 0.60f, 0.85f to 0.60f, 1f to 0.75f),
        "Firm press to start, steady even pressure down, settle at the bottom."),
    PIE("撇", "piě", "Left-falling",
        listOf(0f to 0.85f, 0.25f to 0.65f, 0.70f to 0.40f, 1f to 0.10f),
        "Start heavy, then lift gradually so the tail tapers to a sharp point."),
    NA("捺", "nà", "Right-falling",
        listOf(0f to 0.30f, 0.55f to 0.65f, 0.82f to 0.95f, 1f to 0.15f),
        "Start light, grow heavier toward the foot, then lift out flat to the right."),
    DIAN("点", "diǎn", "Dot",
        listOf(0f to 0.30f, 0.60f to 0.90f, 1f to 0.70f),
        "Touch lightly, press down into the dot, then gather the tip."),
    TI("提", "tí", "Rising",
        listOf(0f to 0.85f, 0.30f to 0.55f, 1f to 0.10f),
        "Press to start, then flick up and to the right, lifting quickly."),
    HENGZHE("横折", "héngzhé", "Horizontal-turn",
        listOf(0f to 0.80f, 0.20f to 0.50f, 0.40f to 0.50f, 0.47f to 0.90f, 0.60f to 0.60f, 1f to 0.70f),
        "Glide across, pause and press hard at the corner, then go straight down.",
        anchors = listOf(1 to 0.47f)),
    SHUGOU("竖钩", "shùgōu", "Vertical-hook",
        listOf(0f to 0.85f, 0.20f to 0.60f, 0.80f to 0.65f, 0.90f to 0.90f, 1f to 0.10f),
        "Steady vertical, press at the bottom to gather force, then flick the hook out sharply.",
        anchors = listOf(2 to 0.90f)),
    SHUZHE("竖折", "shùzhé", "Vertical-turn",
        listOf(0f to 0.80f, 0.40f to 0.60f, 0.52f to 0.90f, 0.65f to 0.55f, 0.92f to 0.55f, 1f to 0.75f),
        "Go down, press at the corner, then travel right with even pressure.",
        anchors = listOf(1 to 0.52f)),
    HENGZHEGOU("横折钩", "héngzhégōu", "Horizontal-turn-hook",
        listOf(0f to 0.80f, 0.20f to 0.50f, 0.27f to 0.90f, 0.40f to 0.60f, 0.85f to 0.65f, 0.92f to 0.90f, 1f to 0.10f),
        "Glide across, press at the corner, go down, then flick the hook.",
        anchors = listOf(1 to 0.27f, 3 to 0.92f)),
    HENGPIE("横撇", "héngpiě", "Horizontal-left-falling",
        listOf(0f to 0.75f, 0.35f to 0.50f, 0.48f to 0.85f, 0.70f to 0.45f, 1f to 0.10f),
        "Short horizontal, press at the turn, then sweep left and lift away.",
        anchors = listOf(1 to 0.48f));

    /** Expected pressure at position t (0..1) — linear interpolation of the profile. */
    fun pressureAt(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        for (i in 1 until profile.size) {
            val (t0, p0) = profile[i - 1]
            val (t1, p1) = profile[i]
            if (c <= t1) {
                val f = if (t1 > t0) (c - t0) / (t1 - t0) else 0f
                return p0 + (p1 - p0) * f
            }
        }
        return profile.last().second
    }
}

/** A model stroke of a character: its type and its path in normalized 0..1 space. */
data class ModelStroke(val type: StrokeType, val path: List<Pt>) {

    /** Piecewise map from this stroke's real arc position to the type's canonical profile position. */
    private val warp: List<Pair<Float, Float>> by lazy {
        val cum = FloatArray(path.size)
        for (i in 1 until path.size) cum[i] = cum[i - 1] + path[i].dist(path[i - 1])
        val total = cum.last().coerceAtLeast(1e-6f)
        val pts = mutableListOf(0f to 0f)
        for ((vi, canon) in type.anchors) {
            if (vi in 1 until path.size - 1) pts.add(cum[vi] / total to canon)
        }
        pts.add(1f to 1f)
        pts
    }

    /** Ideal pressure (0..1) at fraction [t] of this stroke's length. */
    fun expectedPressure(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        for (i in 1 until warp.size) {
            val (a0, b0) = warp[i - 1]
            val (a1, b1) = warp[i]
            if (c <= a1) {
                val f = if (a1 > a0) (c - a0) / (a1 - a0) else 0f
                return type.pressureAt(b0 + (b1 - b0) * f)
            }
        }
        return type.pressureAt(1f)
    }
}

data class Lesson(
    val id: String,
    val glyph: String,       // character shown to the learner
    val meaning: String,     // English meaning / name
    val pinyin: String,
    val strokes: List<ModelStroke>,
)

data class Level(
    val number: Int,
    val title: String,
    val subtitle: String,
    /** Shape tolerance in normalized units — smaller is stricter. */
    val shapeTolerance: Float,
    /** Pressure tolerance (mean absolute error that drops the pressure score to 0). */
    val pressureTolerance: Float,
    val lessons: List<Lesson>,
    /** A short explanation shown at the top of the level: what you'll learn and how. */
    val intro: String = "",
    /** Group heading on the home screen, e.g. "Foundations" or "HSK 2". */
    val band: String = "Foundations",
    /** A longer lesson: technique, common mistakes, structure, memory hints and a little history. */
    val lesson: String = "",
) {
    val maxStars get() = lessons.size * 3
}

private fun p(x: Float, y: Float) = Pt(x, y)
private fun s(type: StrokeType, vararg pts: Pt) = ModelStroke(type, pts.toList())

object Curriculum {
    private val H = StrokeType.HENG
    private val S = StrokeType.SHU
    private val PIE = StrokeType.PIE
    private val NA = StrokeType.NA
    private val D = StrokeType.DIAN
    private val TI = StrokeType.TI
    private val HZ = StrokeType.HENGZHE
    private val SG = StrokeType.SHUGOU
    private val SZ = StrokeType.SHUZHE
    private val HZG = StrokeType.HENGZHEGOU
    private val HP = StrokeType.HENGPIE

    private fun single(id: String, t: StrokeType, vararg pts: Pt) =
        Lesson(id, t.zh, "${t.en} stroke", t.pinyin, listOf(ModelStroke(t, pts.toList())))

    @Volatile private var cache: List<Level>? = null

    /**
     * All 100 levels: 4 hand-made foundation levels, the HSK 1 pack (levels 5–6) and levels 7–100
     * generated from the character library. Cached once the library is loaded.
     */
    val levels: List<Level>
        get() = cache ?: run {
            val withIntros = (baseLevels + HskPack.levels).map { l ->
                l.copy(
                    intro = INTROS[l.number] ?: l.intro, lesson = LESSONS[l.number] ?: l.lesson,
                    band = if (l.number >= 5) "HSK 1" else "Foundations",
                )
            }
            val all = withIntros + CharacterLibrary.generatedLevels()
            if (CharacterLibrary.isLoaded) cache = all
            all
        }

    private val LESSONS = mapOf(
        1 to "Technique — Hold the brush upright (中锋) so the tip runs down the middle of each stroke. Every stroke has three " +
            "parts: the entry (起笔), the travel (行笔) and the ending (收笔). Press to enter, glide lighter, then either press " +
            "to close (横, 竖) or lift to a point (撇, 提, hooks). Common mistake: writing every stroke with the same pressure, " +
            "which makes lines look like a pen instead of a brush. History — These eight movements come from the Eight " +
            "Principles of Yong (永字八法), taught for over a thousand years.",
        2 to "Technique — Keep horizontals slightly rising to the right and verticals straight. In 人 and 大 the 撇 and 捺 " +
            "spread like two legs: the 撇 lifts to a point, the 捺 ends with a broad foot. Structure — In 二 and 三 the lines " +
            "are different lengths: the bottom line is the longest and carries the weight. Common mistake: making all " +
            "horizontals equal. History — Regular script (楷书), the style you practise, matured in the Tang dynasty.",
        3 to "Structure — Enclosed characters follow 'enter the house, then close the door' (先进后关门): write the left side, " +
            "the top-and-right turn, the inside, and the bottom line last. Technique — At each 横折 corner, pause and press " +
            "before turning down; a rounded corner looks weak. Memory hint — 日 is the sun, 口 a mouth, 山 three peaks, " +
            "木 a tree with branches and roots. History — Chinese writing began as pictures on oracle bones (甲骨文).",
        4 to "Technique — 永 combines the dot, horizontal, vertical, hook, rising, short and long left-falling, and " +
            "right-falling strokes. Write it slowly and watch the 力 meter at every change of direction. Structure — 王 " +
            "and 天 are about spacing: three horizontals in 王 are evenly spaced, with the bottom one longest. History — " +
            "Wang Xizhi (王羲之), the 'sage of calligraphy', is said to have practised 永 for years.",
        5 to "Technique — Numbers use short, clear strokes; give 四, 六 and 八 clean dots and tidy corners. Structure — " +
            "Keep each character inside the grid's centre and leave space around it. Common mistake: characters drifting " +
            "toward one corner of the grid. History — The rice grid (米字格) was designed to help beginners balance characters.",
        6 to "Technique — Hooks (钩) in 子, 手, 心 and 水 are short and sharp: slow down and press at the turn, then flick. " +
            "Structure — 好 and 你 are left–right characters: keep the left part narrower. Memory hint — 好 is 女 (woman) + " +
            "子 (child): 'good'. History — Running script (行书) is regular script written faster, with softened corners.",
    )

    private val INTROS = mapOf(
        1 to "Every character is built from a handful of basic strokes. Here you learn the eight core brush movements, " +
            "each with its own pressure: where the brush presses down (thick), glides (thinner) and lifts (thin or pointed). " +
            "Watch the 力 meter and try to match the red marker as you write.",
        2 to "Now you combine strokes into your first characters. Stroke order matters: top before bottom, left before right, " +
            "horizontal before vertical when they cross. Use ▶ Demo to watch the order before you write.",
        3 to "These characters have enclosures, turns and balance. Press firmly at each 横折 corner, close boxes last (口, 日), " +
            "and keep the left and right halves the same weight.",
        4 to "Classic characters with strict judging. 永 contains all eight basic movements, so a 3-star 永 means your " +
            "brushwork is ready for the HSK levels.",
        5 to "Your first everyday HSK 1 characters: numbers and basics. They use the strokes you already know, so focus on " +
            "clean starts (起笔) and tidy endings (收笔).",
        6 to "Longer HSK 1 characters with hooks and turns. Gather force before each hook, then flick it out quickly and lightly.",
    )
    private val baseLevels: List<Level> = listOf(
        Level(
            1, "Basic Strokes", "基本笔画 · Learn the 8 core brush movements",
            shapeTolerance = 0.13f, pressureTolerance = 0.40f,
            lessons = listOf(
                single("s_heng", H, p(0.15f, 0.50f), p(0.50f, 0.485f), p(0.85f, 0.47f)),
                single("s_shu", S, p(0.50f, 0.12f), p(0.50f, 0.50f), p(0.50f, 0.88f)),
                single("s_pie", PIE, p(0.68f, 0.15f), p(0.62f, 0.45f), p(0.48f, 0.68f), p(0.25f, 0.85f)),
                single("s_na", NA, p(0.22f, 0.18f), p(0.42f, 0.45f), p(0.62f, 0.70f), p(0.85f, 0.82f)),
                single("s_dian", D, p(0.42f, 0.35f), p(0.52f, 0.50f), p(0.58f, 0.62f)),
                single("s_ti", TI, p(0.25f, 0.70f), p(0.50f, 0.55f), p(0.80f, 0.35f)),
                single("s_hengzhe", HZ, p(0.20f, 0.25f), p(0.75f, 0.25f), p(0.73f, 0.85f)),
                single("s_shugou", SG, p(0.55f, 0.12f), p(0.55f, 0.50f), p(0.55f, 0.82f), p(0.42f, 0.74f)),
            )
        ),
        Level(
            2, "First Characters", "简单字 · Combine strokes with correct order",
            shapeTolerance = 0.12f, pressureTolerance = 0.37f,
            lessons = listOf(
                Lesson("c_yi", "一", "one", "yī", listOf(
                    s(H, p(0.15f, 0.50f), p(0.85f, 0.48f)))),
                Lesson("c_er", "二", "two", "èr", listOf(
                    s(H, p(0.28f, 0.34f), p(0.72f, 0.33f)),
                    s(H, p(0.15f, 0.66f), p(0.85f, 0.64f)))),
                Lesson("c_san", "三", "three", "sān", listOf(
                    s(H, p(0.25f, 0.24f), p(0.75f, 0.23f)),
                    s(H, p(0.30f, 0.50f), p(0.70f, 0.49f)),
                    s(H, p(0.15f, 0.77f), p(0.85f, 0.75f)))),
                Lesson("c_shi", "十", "ten", "shí", listOf(
                    s(H, p(0.15f, 0.45f), p(0.85f, 0.44f)),
                    s(S, p(0.50f, 0.13f), p(0.50f, 0.88f)))),
                Lesson("c_ren", "人", "person", "rén", listOf(
                    s(PIE, p(0.50f, 0.14f), p(0.46f, 0.45f), p(0.32f, 0.68f), p(0.14f, 0.85f)),
                    s(NA, p(0.47f, 0.45f), p(0.62f, 0.66f), p(0.88f, 0.85f)))),
                Lesson("c_da", "大", "big", "dà", listOf(
                    s(H, p(0.15f, 0.38f), p(0.85f, 0.37f)),
                    s(PIE, p(0.50f, 0.12f), p(0.48f, 0.48f), p(0.34f, 0.70f), p(0.14f, 0.88f)),
                    s(NA, p(0.52f, 0.48f), p(0.68f, 0.68f), p(0.88f, 0.88f)))),
            )
        ),
        Level(
            3, "Structure", "结构 · Enclosures, turns and balance",
            shapeTolerance = 0.11f, pressureTolerance = 0.34f,
            lessons = listOf(
                Lesson("c_kou", "口", "mouth", "kǒu", listOf(
                    s(S, p(0.25f, 0.25f), p(0.27f, 0.78f)),
                    s(HZ, p(0.25f, 0.25f), p(0.75f, 0.25f), p(0.73f, 0.78f)),
                    s(H, p(0.27f, 0.76f), p(0.73f, 0.76f)))),
                Lesson("c_ri", "日", "sun", "rì", listOf(
                    s(S, p(0.28f, 0.14f), p(0.30f, 0.88f)),
                    s(HZ, p(0.28f, 0.14f), p(0.72f, 0.14f), p(0.70f, 0.88f)),
                    s(H, p(0.30f, 0.50f), p(0.70f, 0.50f)),
                    s(H, p(0.30f, 0.86f), p(0.70f, 0.86f)))),
                Lesson("c_zhong", "中", "middle", "zhōng", listOf(
                    s(S, p(0.22f, 0.30f), p(0.25f, 0.56f)),
                    s(HZ, p(0.22f, 0.30f), p(0.76f, 0.29f), p(0.74f, 0.56f)),
                    s(H, p(0.25f, 0.53f), p(0.74f, 0.53f)),
                    s(S, p(0.50f, 0.10f), p(0.50f, 0.92f)))),
                Lesson("c_shan", "山", "mountain", "shān", listOf(
                    s(S, p(0.50f, 0.14f), p(0.50f, 0.80f)),
                    s(SZ, p(0.20f, 0.36f), p(0.20f, 0.80f), p(0.80f, 0.80f)),
                    s(S, p(0.80f, 0.36f), p(0.80f, 0.82f)))),
                Lesson("c_mu", "木", "tree", "mù", listOf(
                    s(H, p(0.15f, 0.35f), p(0.85f, 0.34f)),
                    s(S, p(0.50f, 0.12f), p(0.50f, 0.90f)),
                    s(PIE, p(0.48f, 0.38f), p(0.36f, 0.58f), p(0.15f, 0.76f)),
                    s(NA, p(0.53f, 0.40f), p(0.70f, 0.58f), p(0.86f, 0.72f)))),
                Lesson("c_xiao", "小", "small", "xiǎo", listOf(
                    s(SG, p(0.50f, 0.12f), p(0.50f, 0.50f), p(0.50f, 0.82f), p(0.40f, 0.75f)),
                    s(PIE, p(0.32f, 0.38f), p(0.27f, 0.50f), p(0.18f, 0.62f)),
                    s(D, p(0.68f, 0.38f), p(0.75f, 0.48f), p(0.80f, 0.58f)))),
            )
        ),
        Level(
            4, "Mastery", "精通 · Classic characters, strict judging",
            shapeTolerance = 0.095f, pressureTolerance = 0.30f,
            lessons = listOf(
                Lesson("c_wang", "王", "king", "wáng", listOf(
                    s(H, p(0.22f, 0.20f), p(0.78f, 0.20f)),
                    s(H, p(0.28f, 0.50f), p(0.72f, 0.50f)),
                    s(S, p(0.50f, 0.20f), p(0.50f, 0.82f)),
                    s(H, p(0.15f, 0.83f), p(0.85f, 0.81f)))),
                Lesson("c_tian", "天", "sky", "tiān", listOf(
                    s(H, p(0.25f, 0.24f), p(0.75f, 0.23f)),
                    s(H, p(0.15f, 0.47f), p(0.85f, 0.46f)),
                    s(PIE, p(0.50f, 0.24f), p(0.49f, 0.50f), p(0.34f, 0.72f), p(0.14f, 0.88f)),
                    s(NA, p(0.52f, 0.50f), p(0.68f, 0.70f), p(0.88f, 0.88f)))),
                Lesson("c_yong", "永", "eternal (the 8 principles)", "yǒng", listOf(
                    s(D, p(0.45f, 0.07f), p(0.50f, 0.12f), p(0.55f, 0.18f)),
                    s(HZG, p(0.32f, 0.30f), p(0.55f, 0.28f), p(0.53f, 0.60f), p(0.53f, 0.86f), p(0.43f, 0.80f)),
                    s(HP, p(0.18f, 0.46f), p(0.38f, 0.45f), p(0.28f, 0.60f), p(0.12f, 0.72f)),
                    s(PIE, p(0.80f, 0.32f), p(0.70f, 0.40f), p(0.60f, 0.46f)),
                    s(NA, p(0.58f, 0.46f), p(0.72f, 0.66f), p(0.90f, 0.84f)))),
            )
        ),
    )

    private class Index(val levels: List<Level>) {
        val byId = HashMap<String, Pair<Lesson, Level>>()
        val byGlyph = HashMap<Char, Lesson>()
        init {
            for (l in levels) for (lesson in l.lessons) {
                byId[lesson.id] = lesson to l
                // characters (not the single-stroke lessons of level 1) can be found by glyph
                if (!lesson.id.startsWith("s_") && lesson.glyph.length == 1) byGlyph.putIfAbsent(lesson.glyph[0], lesson)
            }
        }
    }
    @Volatile private var index: Index? = null
    private fun idx(): Index {
        val lv = levels
        index?.let { if (it.levels === lv) return it }
        return Index(lv).also { index = it }
    }

    fun lessonById(id: String): Lesson? = idx().byId[id]?.first ?: CharacterLibrary.lessonById(id)

    fun levelOf(lessonId: String): Level? =
        idx().byId[lessonId]?.second ?: if (lessonId.startsWith("x_")) CharacterLibrary.freeLevel else null

    fun isInCurriculum(lessonId: String) = idx().byId.containsKey(lessonId)

    /** The curriculum lesson for a character, if one of the 100 levels teaches it. */
    fun curriculumLessonFor(c: Char): Lesson? = idx().byGlyph[c]
}
