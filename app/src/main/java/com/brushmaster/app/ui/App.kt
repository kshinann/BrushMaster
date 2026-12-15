package com.brushmaster.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.Level
import com.brushmaster.app.data.ProgressStore

sealed interface Screen {
    data object Home : Screen
    data class LevelDetail(val number: Int) : Screen
    data class Practice(val lessonId: String) : Screen
    data object Progress : Screen
    data object Settings : Screen
    data object Calibrate : Screen
    data object Badges : Screen
}

@Composable
fun BrushMasterApp() {
    val context = LocalContext.current
    val store = remember { ProgressStore(context.applicationContext) }
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    fun go(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }

    BackHandler(enabled = stack.size > 1) { back() }

    BrushTheme {
        Box(Modifier.fillMaxSize().background(Palette.Paper).statusBarsPadding().navigationBarsPadding()) {
            when (val s = stack.last()) {
                Screen.Home -> HomeScreen(store, onLevel = { go(Screen.LevelDetail(it)) },
                    onProgress = { go(Screen.Progress) }, onSettings = { go(Screen.Settings) },
                    onBadges = { go(Screen.Badges) }, onLesson = { go(Screen.Practice(it)) })
                is Screen.LevelDetail -> LevelScreen(store, Curriculum.levels[s.number - 1],
                    onLesson = { go(Screen.Practice(it)) }, onBack = ::back)
                is Screen.Practice -> PracticeScreen(store, s.lessonId, onBack = ::back,
                    onNext = { replace(Screen.Practice(it)) })
                Screen.Progress -> ProgressScreen(store, onBack = ::back)
                Screen.Settings -> SettingsScreen(store, onBack = ::back, onCalibrate = { go(Screen.Calibrate) })
                Screen.Calibrate -> CalibrationScreen(store, onDone = ::back)
                Screen.Badges -> BadgesScreen(store, onBack = ::back)
            }
        }
    }
}

@Composable
fun HomeScreen(
    store: ProgressStore, onLevel: (Int) -> Unit, onProgress: () -> Unit, onSettings: () -> Unit,
    onBadges: () -> Unit, onLesson: (String) -> Unit,
) {
    store.version // recompose on changes
    val totalStars = Curriculum.levels.sumOf { store.levelStars(it) }
    val maxStars = Curriculum.levels.sumOf { it.maxStars }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Header("BrushMaster 书法", "Chinese brush calligraphy trainer") {
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Palette.Ink).clickable(onClick = onProgress)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("永", fontSize = 44.sp, color = Palette.Paper, fontFamily = FontFamily.Serif)
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Your progress", color = Palette.Paper.copy(alpha = 0.7f), fontSize = 13.sp)
                    Text("★ $totalStars / $maxStars stars", color = Palette.Paper, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("${store.attempts().size} practice attempts · tap for history", color = Palette.Paper.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
        item { DailyCard(store, onLesson = onLesson, onBadges = onBadges) }
        items(Curriculum.levels) { level -> LevelCard(store, level) { onLevel(level.number) } }
    }
}

@Composable
private fun LevelCard(store: ProgressStore, level: Level, onClick: () -> Unit) {
    val unlocked = store.isUnlocked(level)
    val stars = store.levelStars(level)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (unlocked) Color.White.copy(alpha = 0.6f) else Palette.PaperDark)
            .border(1.dp, Palette.Seal.copy(alpha = if (unlocked) 0.4f else 0.15f), RoundedCornerShape(14.dp))
            .clickable(enabled = unlocked, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(10.dp))
                .background(if (unlocked) Palette.Seal else Palette.Muted),
            contentAlignment = Alignment.Center
        ) {
            Text(if (unlocked) "${level.number}" else "🔒", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Level ${level.number}: ${level.title}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(level.subtitle, fontSize = 12.sp, color = Palette.Muted)
            Spacer(Modifier.height(4.dp))
            if (unlocked) {
                Text(level.lessons.joinToString("  ") { it.glyph }, fontFamily = FontFamily.Serif, fontSize = 18.sp)
                Text("★ $stars / ${level.maxStars}", fontSize = 13.sp, color = Palette.Gold, fontWeight = FontWeight.Bold)
            } else {
                val prev = Curriculum.levels[level.number - 2]
                Text("Earn ${store.starsToUnlock(level)} ★ in Level ${prev.number} to unlock (${store.levelStars(prev)} so far)",
                    fontSize = 12.sp, color = Palette.Seal)
            }
        }
    }
}

@Composable
fun LevelScreen(store: ProgressStore, level: Level, onLesson: (String) -> Unit, onBack: () -> Unit) {
    store.version
    Column(Modifier.fillMaxSize()) {
        Header("Level ${level.number}: ${level.title}", level.subtitle, onBack = onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(level.lessons) { lesson ->
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.6f))
                        .border(1.dp, Palette.Seal.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { onLesson(lesson.id) }.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                        Text(lesson.glyph, fontSize = 46.sp, fontFamily = FontFamily.Serif)
                    }
                    Text(lesson.pinyin, fontSize = 12.sp, color = Palette.Muted)
                    Text(lesson.meaning, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                    Stars(store.bestStars(lesson.id), size = 16)
                    val best = store.bestScore(lesson.id)
                    Text(if (best >= 0) "Best $best" else "New", fontSize = 11.sp, color = Palette.Muted)
                }
            }
        }
    }
}
