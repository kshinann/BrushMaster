package com.brushmaster.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.data.Lesson

private fun structureText(kind: String) = when (kind) {
    "lr" -> "Left–right structure (⿰): keep the left part narrower, align the tops."
    "tb" -> "Top–bottom structure (⿱): stack the parts on one centre line."
    "en" -> "Enclosed structure (囗): frame first, inside next, close the bottom last."
    "rep" -> "Repeated parts: vary their size slightly so it doesn't look stiff."
    else -> "Single unit: build it around its main stroke."
}

/** "About this character": meaning, frequency, parts story, structure, example sentence and words. */
@Composable
fun CharacterCard(lesson: Lesson) {
    val c = lesson.glyph.singleOrNull() ?: return
    val info = CharacterLibrary.info(c)
    val words = CharacterLibrary.examples(c)
    if (info == null && words.isEmpty()) return
    var open by remember(lesson.id) { mutableStateOf(true) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.65f)).border(1.dp, Palette.PaperDark, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(lesson.glyph, fontSize = 30.sp, fontFamily = FontFamily.Serif)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("About ${lesson.glyph} · ${lesson.pinyin}", fontWeight = FontWeight.Bold)
                Text(lesson.meaning, fontSize = 12.sp, color = Palette.Muted, maxLines = 2)
            }
            Text(if (open) "▲" else "▼", color = Palette.Muted)
        }
        if (!open) return@Column
        info?.let { inf ->
            if (inf.rank in 1..9999) Text("№${inf.rank} most common character", fontSize = 12.sp, color = Palette.Muted)
            if (inf.parts.size >= 2) {
                Text(
                    "Story: ${lesson.glyph} = " + inf.parts.joinToString(" + ") { "${it.first} (${it.second})" },
                    fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)
                )
            }
            Text(structureText(inf.structure), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            if (inf.sentence.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Example: ${inf.sentence}", fontSize = 15.sp, fontFamily = FontFamily.Serif)
                Text(inf.translation, fontSize = 12.sp, color = Palette.Muted)
            }
        }
        if (words.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Words", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            words.forEach { w ->
                Text("${w.text}  ${w.pinyin} — ${w.meaning}", fontSize = 12.sp)
            }
        }
    }
}
