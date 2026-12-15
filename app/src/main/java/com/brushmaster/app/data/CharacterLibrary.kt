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
        Curriculum.levels.flatMap { it.lessons }.firstOrNull { it.glyph == c.toString() && it.id.startsWith("c_") || it.id == "h_" + c.code.toString(16) }
            ?.let { return it }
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
        return Lesson(idFor(c), c.toString(), meaning(c).ifEmpty { "character" }, pinyin(c), strokes)
    }

    fun lessonById(id: String): Lesson? {
        if (!id.startsWith("x_")) return null
        val cp = id.removePrefix("x_").toIntOrNull(16) ?: return null
        return lesson(cp.toChar())?.let { if (it.id == id) it else it.copy(id = id) }
    }

    /** Characters from the input that exist in the library, in order, without repeats. */
    fun findAll(text: String): List<Char> = text.filter { has(it) }.toList().distinct()
}
