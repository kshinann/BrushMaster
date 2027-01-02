package com.brushmaster.app

import com.brushmaster.app.data.CharacterLibrary
import java.io.File

/** Loads the real app assets (character library, dictionary, levels 7–100, example words) for tests. */
object TestLib {
    private fun asset(name: String): File =
        listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name")).first { it.exists() }

    fun ensure() {
        if (CharacterLibrary.isLoaded) return
        CharacterLibrary.load(asset("chars.bin").readBytes(), asset("dict.tsv").readText())
        CharacterLibrary.loadLevels(asset("levels.tsv").readText(), asset("examples.tsv").readText())
        CharacterLibrary.loadExtras(asset("charinfo.tsv").readText(), asset("styles.tsv").readText(), asset("words.tsv").readText())
    }
}
