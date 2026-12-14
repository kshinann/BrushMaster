package com.brushmaster.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.Attempt
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.ProgressStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun ProgressScreen(store: ProgressStore, onBack: () -> Unit) {
    store.version
    val attempts = store.attempts()
    val totalStars = Curriculum.levels.sumOf { store.levelStars(it) }
    val maxStars = Curriculum.levels.sumOf { it.maxStars }
    val days = attempts.map { TimeUnit.MILLISECONDS.toDays(it.time) }.distinct().size
    val recent = attempts.takeLast(10)
    val avgRecent = if (recent.isEmpty()) 0 else recent.map { it.total }.average().toInt()
    val fmt = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Header("Progress 进度", "Your practice history", onBack = onBack) }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Stars", "$totalStars/$maxStars", Modifier.weight(1f))
                StatTile("Attempts", "${attempts.size}", Modifier.weight(1f))
                StatTile("Days", "$days", Modifier.weight(1f))
                StatTile("Avg (last 10)", "$avgRecent", Modifier.weight(1f))
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                Text("Score trend (last 30 attempts)", fontWeight = FontWeight.Bold)
                Row {
                    Text("— overall  ", fontSize = 11.sp, color = Palette.Ink)
                    Text("- - pressure control", fontSize = 11.sp, color = Palette.Seal)
                }
                Spacer(Modifier.height(4.dp))
                if (attempts.size < 2) Text("Practise a few times to see your trend.", color = Palette.Muted, fontSize = 13.sp)
                else TrendChart(attempts.takeLast(30))
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Levels", fontWeight = FontWeight.Bold)
                Curriculum.levels.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("L${l.number} ${l.title}", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Text(l.lessons.joinToString("") { if (store.bestStars(it.id) > 0) it.glyph else "·" },
                            fontFamily = FontFamily.Serif, fontSize = 16.sp)
                        Spacer(Modifier.width(10.dp))
                        Text("★ ${store.levelStars(l)}/${l.maxStars}", color = Palette.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Recent attempts", fontWeight = FontWeight.Bold)
            }
        }
        items(attempts.takeLast(40).reversed()) { a -> AttemptRow(a, fmt) }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.6f)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(label, fontSize = 10.sp, color = Palette.Muted, maxLines = 1)
    }
}

@Composable
private fun AttemptRow(a: Attempt, fmt: SimpleDateFormat) {
    val lesson = Curriculum.lessonById(a.lessonId)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(lesson?.glyph ?: "?", fontFamily = FontFamily.Serif, fontSize = 24.sp, modifier = Modifier.width(40.dp))
        Column(Modifier.weight(1f)) {
            Text("${a.mode.zh} ${a.mode.label} · ${fmt.format(Date(a.time))}", fontSize = 12.sp)
            Text("Shape ${a.shape} · Pressure ${a.pressure} · Order ${a.order} · Flow ${a.flow}", fontSize = 11.sp, color = Palette.Muted)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${a.total}", fontWeight = FontWeight.Bold, color = scoreColor(a.total))
            Stars(a.stars, size = 12)
        }
    }
}

@Composable
private fun TrendChart(list: List<Attempt>) {
    Canvas(Modifier.fillMaxWidth().height(150.dp).background(Color.White.copy(alpha = 0.5f))) {
        val w = size.width
        val h = size.height
        val n = list.size
        fun pt(i: Int, v: Int) = Offset(w * i / (n - 1).coerceAtLeast(1), h - h * v.coerceIn(0, 100) / 100f)
        for (g in listOf(25, 50, 75)) {
            val y = h - h * g / 100f
            drawLine(Palette.PaperDark, Offset(0f, y), Offset(w, y), 1.5f)
        }
        for (i in 1 until n) {
            drawLine(Palette.Seal, pt(i - 1, list[i - 1].pressure), pt(i, list[i].pressure), 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            drawLine(Palette.Ink, pt(i - 1, list[i - 1].total), pt(i, list[i].total), 4f)
        }
        list.forEachIndexed { i, a -> drawCircle(Palette.Ink, 5f, pt(i, a.total)) }
    }
}
