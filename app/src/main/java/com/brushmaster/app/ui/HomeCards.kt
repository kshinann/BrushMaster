package com.brushmaster.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.ProgressStore

@Composable
private fun CardBox(border: Color, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.7f))
            .border(1.dp, border, RoundedCornerShape(14.dp)).padding(14.dp)
    ) { content() }
}

/** Lessons the teacher assigned to this learner. */
@Composable
fun HomeworkCard(store: ProgressStore, onLesson: (String) -> Unit) {
    store.version
    val hw = store.homework()
    if (hw.isEmpty()) return
    CardBox(Palette.Seal.copy(alpha = 0.5f)) {
        Text("📋 Homework 作业  ·  ${hw.count { it.done }}/${hw.size} done", fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            hw.forEach { h ->
                val l = Curriculum.lessonById(h.lessonId) ?: return@forEach
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (h.done) Palette.Good.copy(alpha = 0.15f) else Palette.Paper)
                        .clickable { onLesson(h.lessonId) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(l.glyph, fontSize = 28.sp, fontFamily = FontFamily.Serif)
                    Text(if (h.done) "✓" else "to do", fontSize = 11.sp, color = if (h.done) Palette.Good else Palette.Muted)
                }
            }
        }
    }
}

/** Spaced-repetition reminder: characters due for review today. */
@Composable
fun ReviewCard(store: ProgressStore, onOpen: () -> Unit) {
    store.version
    val due = store.reviewDue()
    if (due.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(Palette.TooLight.copy(alpha = 0.1f))
            .clickable(onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("📚", fontSize = 28.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Review 复习: ${due.size} character${if (due.size > 1) "s" else ""} due", fontWeight = FontWeight.Bold)
            Text(due.take(8).mapNotNull { Curriculum.lessonById(it.lessonId)?.glyph }.joinToString(" "),
                fontFamily = FontFamily.Serif, fontSize = 18.sp)
        }
        Text("›", fontSize = 28.sp, color = Palette.Muted)
    }
}

@Composable
fun ExploreRow(store: ProgressStore, onNav: (Screen) -> Unit) {
    val items = buildList {
        add(Triple("字", "Any character", Screen.Library))
        add(Triple("成", "Words & idioms", Screen.Library))
        add(Triple("✍", "Free writing", Screen.FreeWrite))
        add(Triple("🖼", "Portfolio", Screen.Portfolio))
        if (store.kidsMode) add(Triple("🐼", "Stickers", Screen.Stickers))
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { (icon, label, screen) ->
            Column(
                Modifier.width(92.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.6f))
                    .border(1.dp, Palette.Seal.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .clickable { onNav(screen) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(icon, fontSize = 26.sp, fontFamily = FontFamily.Serif, color = Palette.Seal)
                Text(label, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun StickerBookScreen(store: ProgressStore, onBack: () -> Unit) {
    store.version
    val have = store.stickers()
    Column(Modifier.fillMaxSize()) {
        Header("Sticker book 贴纸", "Get 3 stars to win a new sticker! ${have.size}/${ProgressStore.STICKERS.size}", onBack = onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4), modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(ProgressStore.STICKERS) { st ->
                val got = st in have
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(if (got) Color.White else Palette.PaperDark)
                        .padding(10.dp).alpha(if (got) 1f else 0.25f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { Text(if (got) st else "?", fontSize = 38.sp) }
            }
        }
    }
}
