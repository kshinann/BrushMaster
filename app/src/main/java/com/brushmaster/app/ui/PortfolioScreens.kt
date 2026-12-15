package com.brushmaster.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.Lesson
import com.brushmaster.app.data.ProgressStore
import com.brushmaster.app.engine.InkSample
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Re-bases timestamps so strokes play back-to-back with a short pause between them. */
fun timeline(strokes: List<List<InkSample>>): List<List<InkSample>> {
    var offset = 0L
    return strokes.filter { it.isNotEmpty() }.map { s ->
        val t0 = s.first().tMillis
        val out = s.map { it.copy(tMillis = it.tMillis - t0 + offset) }
        offset = out.last().tMillis + 350L
        out
    }
}

/**
 * Replays strokes at real writing speed, optionally over the faded model.
 * Change [playKey] to start playback again.
 */
@Composable
fun ReplayCanvas(strokes: List<List<InkSample>>, lesson: Lesson?, playKey: Int, modifier: Modifier = Modifier) {
    val tl = remember(strokes) { timeline(strokes) }
    val total = (tl.lastOrNull()?.lastOrNull()?.tMillis ?: 0L).toFloat()
    val clock = remember(playKey, tl) { Animatable(if (playKey == 0) total else 0f) }
    LaunchedEffect(playKey, tl) {
        if (playKey > 0 && total > 0f) {
            clock.snapTo(0f)
            clock.animateTo(total, tween(total.toInt().coerceIn(300, 30000), easing = LinearEasing))
        }
    }
    val fibres = remember { PaperFibres() }
    Canvas(modifier.background(Palette.CanvasPaper)) {
        drawPaper(fibres)
        drawRiceGrid()
        lesson?.strokes?.forEach { drawModelStroke(it, Palette.Guide) }
        val now = clock.value
        tl.forEach { s ->
            val visible = s.filter { it.tMillis <= now }
            if (visible.isNotEmpty()) drawInk(visible)
        }
    }
}

@Composable
fun PortfolioScreen(store: ProgressStore, onBack: () -> Unit, onOpen: (String) -> Unit) {
    store.version
    val ids = store.portfolioIds()
    Column(Modifier.fillMaxSize()) {
        Header("Portfolio 作品集", "Your best writing of each character (${ids.size})", onBack = onBack)
        if (ids.isEmpty()) {
            Text("Finish a practice to start your portfolio. Your first and best attempts are kept here.",
                modifier = Modifier.padding(16.dp), color = Palette.Muted)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(ids) { id ->
                val best = store.portfolioBest(id)
                val lesson = Curriculum.lessonById(id)
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.6f))
                        .clickable { onOpen(id) }.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ReplayCanvas(best?.strokes ?: emptyList(), null, 0, Modifier.fillMaxWidth().aspectRatio(1f))
                    Text("${lesson?.glyph ?: "?"}  ${best?.score ?: 0}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun PortfolioDetailScreen(store: ProgressStore, lessonId: String, onBack: () -> Unit, onPractice: (String) -> Unit) {
    store.version
    val context = LocalContext.current
    val lesson = Curriculum.lessonById(lessonId) ?: return
    val first = store.portfolioFirst(lessonId)
    val best = store.portfolioBest(lessonId)
    var play by remember { mutableIntStateOf(0) }
    val fmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("${lesson.glyph}  ${lesson.pinyin}", lesson.meaning, onBack = onBack)
        Text("Best attempt — tap Replay to watch your brush", modifier = Modifier.padding(horizontal = 16.dp), color = Palette.Muted, fontSize = 13.sp)
        ReplayCanvas(best?.strokes ?: emptyList(), null, play,
            Modifier.fillMaxWidth().padding(16.dp).aspectRatio(1f).border(1.dp, Palette.PaperDark))
        Text("Best: ${best?.score ?: 0} on ${best?.let { fmt.format(Date(it.time)) } ?: "-"}",
            modifier = Modifier.padding(horizontal = 16.dp), fontWeight = FontWeight.Bold)
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { play++ }) { Text("▶ Replay") }
            OutlinedButton(onClick = { best?.let { ShareCard.share(context, lesson, it.strokes, null) } }) { Text("Share") }
            OutlinedButton(onClick = { onPractice(lessonId) }) { Text("Practise") }
        }
        if (first != null && best != null && first.time != best.time) {
            Text("Then and now 进步", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    ReplayCanvas(first.strokes, null, 0, Modifier.fillMaxWidth().aspectRatio(1f))
                    Text("First: ${first.score}", fontSize = 13.sp)
                    Text(fmt.format(Date(first.time)), fontSize = 11.sp, color = Palette.Muted)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    ReplayCanvas(best.strokes, null, 0, Modifier.fillMaxWidth().aspectRatio(1f))
                    Text("Best: ${best.score}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.Good)
                    Text(fmt.format(Date(best.time)), fontSize = 11.sp, color = Palette.Muted)
                }
            }
            Text("+${best.score - first.score} points of improvement", modifier = Modifier.padding(horizontal = 16.dp),
                color = Palette.Good, fontFamily = FontFamily.Serif)
        }
        Spacer(Modifier.height(24.dp))
    }
}
