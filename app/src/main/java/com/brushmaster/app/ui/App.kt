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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.data.Profile
import com.brushmaster.app.data.Profiles
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data class LevelDetail(val number: Int) : Screen
    data class Practice(val lessonId: String) : Screen
    data object Progress : Screen
    data object Settings : Screen
    data object Calibrate : Screen
    data object Badges : Screen
    data object Profiles : Screen
    data object Teacher : Screen
    data object Portfolio : Screen
    data class PortfolioDetail(val lessonId: String) : Screen
    data object Library : Screen
    data class WordPractice(val text: String) : Screen
    data object FreeWrite : Screen
    data object Review : Screen
    data object Stickers : Screen
}

@Composable
fun BrushMasterApp() {
    val context = LocalContext.current
    val profiles = remember { Profiles(context.applicationContext) }
    profiles.version
    val active = profiles.active()
    val store = remember(active.id, active.kids, active.name) {
        ProgressStore(context.applicationContext, active.id, active.kids, active.name)
    }
    LaunchedEffect(Unit) {
        if (!CharacterLibrary.isLoaded) withContext(Dispatchers.IO) { loadLibrary(context) }
        libraryReady.value = CharacterLibrary.isLoaded
    }
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    fun go(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }

    BackHandler(enabled = stack.size > 1) { back() }

    store.version
    Palette.applyColourBlind(store.colourBlind)
    val density = LocalDensity.current
    val scale = (if (store.largeText) 1.2f else 1f) * (if (store.kidsMode) 1.1f else 1f)

    BrushTheme {
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * scale)) {
            Box(Modifier.fillMaxSize().background(Palette.Paper).statusBarsPadding().navigationBarsPadding()) {
                when (val s = stack.last()) {
                    Screen.Home -> HomeScreen(store, active, onNav = { go(it) })
                    is Screen.LevelDetail -> LevelScreen(store, Curriculum.levels[s.number - 1],
                        onLesson = { go(Screen.Practice(it)) }, onBack = ::back)
                    is Screen.Practice -> PracticeScreen(store, s.lessonId, onBack = ::back,
                        onNext = { replace(Screen.Practice(it)) })
                    Screen.Progress -> ProgressScreen(store, onBack = ::back)
                    Screen.Settings -> SettingsScreen(store, profiles, onBack = ::back, onCalibrate = { go(Screen.Calibrate) },
                        onTeacher = { go(Screen.Teacher) })
                    Screen.Calibrate -> CalibrationScreen(store, onDone = ::back)
                    Screen.Badges -> BadgesScreen(store, onBack = ::back)
                    Screen.Profiles -> ProfilesScreen(profiles, onBack = ::back)
                    Screen.Teacher -> TeacherScreen(profiles, onBack = ::back)
                    Screen.Portfolio -> PortfolioScreen(store, onBack = ::back, onOpen = { go(Screen.PortfolioDetail(it)) })
                    is Screen.PortfolioDetail -> PortfolioDetailScreen(store, s.lessonId, onBack = ::back,
                        onPractice = { go(Screen.Practice(it)) })
                    Screen.Library -> LibraryScreen(store, onBack = ::back, onChar = { go(Screen.Practice(it)) },
                        onWord = { go(Screen.WordPractice(it)) })
                    is Screen.WordPractice -> WordPracticeScreen(store, s.text, onBack = ::back)
                    Screen.FreeWrite -> FreeWriteScreen(store, onBack = ::back)
                    Screen.Review -> ReviewScreen(store, onBack = ::back, onLesson = { go(Screen.Practice(it)) })
                    Screen.Stickers -> StickerBookScreen(store, onBack = ::back)
                }
            }
        }
    }
}

/** Reads the character library, dictionary, levels 7–100 and example words from the app's assets. */
fun loadLibrary(context: android.content.Context) {
    if (CharacterLibrary.isLoaded) return
    runCatching {
        fun text(name: String) = context.assets.open(name).use { it.readBytes().toString(Charsets.UTF_8) }
        val bin = context.assets.open("chars.bin").use { it.readBytes() }
        CharacterLibrary.load(bin, text("dict.tsv"))
        CharacterLibrary.loadLevels(text("levels.tsv"), text("examples.tsv"))
        CharacterLibrary.loadExtras(text("charinfo.tsv"), text("styles.tsv"), text("words.tsv"))
    }
}

/** True once the 9,000-character library has been read from the app's assets. */
val libraryReady = mutableStateOf(false)

@Composable
fun HomeScreen(store: ProgressStore, profile: Profile, onNav: (Screen) -> Unit) {
    store.version // recompose on changes
    val totalStars = Curriculum.levels.sumOf { store.levelStars(it) }
    val maxStars = Curriculum.levels.sumOf { it.maxStars }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Header("BrushMaster 书法", if (store.kidsMode) "Kids mode · have fun with the brush!" else "Chinese brush calligraphy trainer") {
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.7f))
                        .clickable { onNav(Screen.Profiles) }.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(profile.avatar, fontSize = 18.sp)
                    Spacer(Modifier.width(4.dp))
                    Text(profile.name, fontSize = 13.sp, maxLines = 1)
                }
                IconButton(onClick = { onNav(Screen.Settings) }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Palette.Ink).clickable { onNav(Screen.Progress) }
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
        item { DailyCard(store, onLesson = { onNav(Screen.Practice(it)) }, onBadges = { onNav(Screen.Badges) }) }
        item { HomeworkCard(store, onLesson = { onNav(Screen.Practice(it)) }) }
        item { ReviewCard(store, onOpen = { onNav(Screen.Review) }) }
        item { ExploreRow(store, onNav) }
        val levels = Curriculum.levels
        val current = levels.lastOrNull { store.isUnlocked(it) } ?: levels.first()
        item { ContinueCard(store, current) { onNav(Screen.LevelDetail(current.number)) } }
        levels.groupBy { it.band }.forEach { (band, group) ->
            item {
                Text(
                    "$band · levels ${group.first().number}–${group.last().number}",
                    fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Palette.Seal,
                    modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 2.dp)
                )
            }
            items(group, key = { it.number }) { level -> LevelCard(store, level) { onNav(Screen.LevelDetail(level.number)) } }
        }
    }
}

/** Jumps straight to the furthest unlocked level and shows what opens the next one. */
@Composable
private fun ContinueCard(store: ProgressStore, level: Level, onClick: () -> Unit) {
    val next = Curriculum.levels.getOrNull(level.number)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp))
            .background(Palette.Seal).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Continue · Level ${level.number} of ${Curriculum.levels.size}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(level.title, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            if (next != null) Text(
                "★ ${store.levelStars(level)} here · ${store.starsToUnlock(next)} ★ opens Level ${next.number}",
                color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp
            )
        }
        Text(level.lessons.take(4).joinToString("") { it.glyph }, color = Color.White, fontSize = 24.sp, fontFamily = FontFamily.Serif)
        Text("  ›", color = Color.White, fontSize = 26.sp)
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

/** What this level teaches, how to unlock the next one, and example words. */
@Composable
private fun LevelIntro(store: ProgressStore, level: Level) {
    val next = Curriculum.levels.getOrNull(level.number)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.7f))
            .border(1.dp, Palette.Gold.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(12.dp)
    ) {
        if (level.intro.isNotBlank()) Text(level.intro, fontSize = 13.sp)
        if (level.lesson.isNotBlank()) {
            var open by remember(level.number) { mutableStateOf(false) }
            Text(
                if (open) "▲ Hide lesson" else "▼ Read the lesson 课: technique, mistakes, structure, history",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.Seal,
                modifier = Modifier.padding(top = 6.dp).clickable { open = !open }
            )
            if (open) {
                // one paragraph per heading ("Technique —", "Structure —", "Memory hint —", "History —")
                Regex("(?=(Technique|Structure|Memory hint|History|Common mistake) —)").split(level.lesson)
                    .map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { para ->
                        val head = para.substringBefore(" —", "")
                        Text(
                            if (head.isNotEmpty()) "$head: " + para.substringAfter("— ") else para,
                            fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
            }
        }
        if (next != null) {
            val have = store.levelStars(level)
            val need = store.starsToUnlock(next)
            Text(
                if (store.isUnlocked(next)) "✓ Level ${next.number} is open"
                else "Earn $need ★ here to open Level ${next.number} — you have $have ★ (about 1 star per character).",
                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = if (store.isUnlocked(next)) Palette.Good else Palette.Seal,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        val words = level.lessons.flatMap { l -> l.glyph.singleOrNull()?.let { CharacterLibrary.examples(it).take(1) } ?: emptyList() }.take(4)
        if (words.isNotEmpty()) {
            Text("Words you'll be able to write:", fontSize = 12.sp, color = Palette.Muted, modifier = Modifier.padding(top = 6.dp))
            words.forEach { w -> Text("${w.text}  ${w.pinyin} — ${w.meaning}", fontSize = 12.sp) }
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
            item(span = { GridItemSpan(maxLineSpan) }) { LevelIntro(store, level) }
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
