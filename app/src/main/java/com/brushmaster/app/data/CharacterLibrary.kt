package com.brushmaster.app.data

import com.brushmaster.app.engine.Pt

/**
 * Offline library of ~9,500 characters for "Write any character".
 * Stroke data: Make Me a Hanzi (Arphic Public License). Meanings: CC-CEDICT (CC BY-SA 4.0).
 * Binary format (assets/chars.bin): "BML1", u32 count, then per character:
 * u16 codepoint, u8 strokes, and per stroke u8 type, u8 points, points × (u8 x, u8 y) in 0..255.
 */
object CharacterLibrary {
    private var data: ByteArray = ByteArray(0)
    private val index = HashMap<Char, Int>()
    private val dict = HashMap<Char, Pair<String, String>>()
    private val types = arrayOf(
        StrokeType.HENG, StrokeType.SHU, StrokeType.PIE, StrokeType.NA, StrokeType.DIAN, StrokeType.TI,
        StrokeType.HENGZHE, StrokeType.SHUGOU, StrokeType.SHUZHE, StrokeType.HENGZHEGOU, StrokeType.HENGPIE,
    )

    val isLoaded get() = index.isNotEmpty()
    val size get() = index.size

    /** Free-practice level: forgiving, like the HSK levels. */
    val freeLevel = Level(0, "Free practice", "自由练习", shapeTolerance = 0.105f, pressureTolerance = 0.33f, lessons = emptyList())

    data class LevelSpec(
        val number: Int, val band: String, val title: String, val subtitle: String, val intro: String, val chars: String,
        val lesson: String = "",
    )

    /** Story for a character: frequency rank, structure, its parts with meanings, and an example sentence. */
    data class CharInfo(
        val rank: Int, val structure: String, val parts: List<Pair<String, String>>,
        val sentence: String, val translation: String,
    )

    private val info = HashMap<Char, CharInfo>()
    private val styleFlags = HashMap<Char, String>()
    private val sealForm = HashMap<Char, Char>()
    private var wordGroupsCache: List<WordGroup> = emptyList()

    fun info(c: Char): CharInfo? = info[c]
    /** Script styles available for a character: x 行书, c 草书, l 隶书, z 小篆. */
    fun styles(c: Char): String = styleFlags[c] ?: ""
    /** The character form the seal font draws (seal script follows the traditional form). */
    fun sealFormOf(c: Char): Char = sealForm[c] ?: c
    /** About 1,000 words and idioms (HSK 1–4 words, 成语, festive phrases). */
    fun wordGroups(): List<WordGroup> = wordGroupsCache.ifEmpty { Words.groups }

    fun loadExtras(charInfoTsv: String, stylesTsv: String, wordsTsv: String) {
        info.clear()
        charInfoTsv.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size >= 6 && p[0].length == 1) {
                val parts = p[3].split('|').mapNotNull { x -> x.split(':', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                info[p[0][0]] = CharInfo(p[1].toIntOrNull() ?: 0, p[2], parts, p[4], p[5])
            }
        }
        styleFlags.clear(); sealForm.clear()
        stylesTsv.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size >= 2 && p[0].length == 1) {
                styleFlags[p[0][0]] = p[1]
                if (p.size >= 3 && p[2].length == 1) sealForm[p[0][0]] = p[2][0]
            }
        }
        val groups = LinkedHashMap<String, MutableList<Word>>()
        wordsTsv.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size >= 4) groups.getOrPut(p[0]) { mutableListOf() }.add(Word(p[1], p[2], p[3]))
        }
        wordGroupsCache = groups.map { (k, v) -> WordGroup(k, v) }
    }

    private val specs = ArrayList<LevelSpec>()
    private val examples = HashMap<Char, List<Word>>()
    @Volatile private var generated: List<Level>? = null

    /** Levels 7–100 built from assets/levels.tsv (HSK order, simplest characters first). */
    fun generatedLevels(): List<Level> {
        generated?.let { return it }
        if (!isLoaded || specs.isEmpty()) return emptyList()
        val n = specs.size.coerceAtLeast(2)
        val out = specs.mapIndexed { i, sp ->
            val f = i / (n - 1f)  // judging gets gradually stricter toward level 100
            Level(
                sp.number, sp.title, sp.subtitle,
                shapeTolerance = 0.105f - 0.02f * f, pressureTolerance = 0.33f - 0.06f * f,
                lessons = sp.chars.mapNotNull { c -> decode(c, "g_" + c.code.toString(16)) },
                intro = sp.intro, band = sp.band, lesson = sp.lesson,
            )
        }
        generated = out
        return out
    }

    /** Up to three common words containing the character (HSK vocabulary, CC-CEDICT meanings). */
    fun examples(c: Char): List<Word> = examples[c] ?: emptyList()

    fun loadLevels(levelsTsv: String, examplesTsv: String) {
        specs.clear()
        levelsTsv.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size >= 6) p[0].toIntOrNull()?.let { specs.add(LevelSpec(it, p[1], p[2], p[3], p[4], p[5], p.getOrElse(6) { "" })) }
        }
        examples.clear()
        examplesTsv.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size >= 2 && p[0].length == 1) {
                examples[p[0][0]] = p[1].split(";;").mapNotNull { e ->
                    val w = e.split('|')
                    if (w.size >= 3) Word(w[0], w[1], w[2]) else null
                }
            }
        }
        generated = null
    }

    fun load(bin: ByteArray, dictTsv: String) {
        require(bin.size >= 8 && String(bin, 0, 4, Charsets.US_ASCII) == "BML1") { "bad chars.bin" }
        data = bin
        index.clear()
        val n = u32(4)
        var o = 8
        repeat(n) {
            val cp = (u8(o) shl 8) or u8(o + 1)
            index[cp.toChar()] = o
            val ns = u8(o + 2)
            o += 3
            repeat(ns) {
                val np = u8(o + 1)
                o += 2 + 2 * np
            }
        }
        dict.clear()
        dictTsv.lineSequence().forEach { line ->
            val parts = line.split('\t')
            if (parts.size >= 3 && parts[0].length == 1) dict[parts[0][0]] = parts[1] to parts[2]
        }
    }

    private fun u8(i: Int) = data[i].toInt() and 0xff
    private fun u32(i: Int) = (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)

    fun has(c: Char) = index.containsKey(c)
    fun pinyin(c: Char) = dict[c]?.first ?: ""
    fun meaning(c: Char) = dict[c]?.second ?: ""

    fun idFor(c: Char) = "x_" + c.code.toString(16)

    fun lesson(c: Char): Lesson? {
        // Prefer the hand-checked curriculum version when the character is in a level.
        Curriculum.curriculumLessonFor(c)?.let { return it }
        return decode(c, idFor(c))
    }

    private fun decode(c: Char, id: String): Lesson? {
        val o0 = index[c] ?: return null
        val ns = u8(o0 + 2)
        var o = o0 + 3
        val strokes = ArrayList<ModelStroke>(ns)
        repeat(ns) {
            val t = types.getOrElse(u8(o)) { StrokeType.HENG }
            val np = u8(o + 1)
            o += 2
            val pts = List(np) { k -> Pt(u8(o + 2 * k) / 255f, u8(o + 2 * k + 1) / 255f) }
            o += 2 * np
            strokes.add(ModelStroke(t, pts))
        }
        return Lesson(id, c.toString(), meaning(c).ifEmpty { "character" }, pinyin(c), strokes)
    }

    fun lessonById(id: String): Lesson? {
        if (!id.startsWith("x_")) return null
        val cp = id.removePrefix("x_").toIntOrNull(16) ?: return null
        return lesson(cp.toChar())?.let { if (it.id == id) it else it.copy(id = id) }
    }

    /** Characters from the input that exist in the library, in order, without repeats. */
    fun findAll(text: String): List<Char> = text.filter { has(it) }.toList().distinct()
}
