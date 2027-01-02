@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.brushmaster.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.ProgressStore
import com.brushmaster.app.data.Words
import com.brushmaster.app.engine.AttemptResult
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.PressureModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val COMMON =
    "的一是不了人我在有他这中大来上国个到说们为子和你地出道也时年得就那要下以生会自着去之过家学对可她里后小么心多天而能好都然没日于起还发成事只作当想看文无开手十用主行方又如前所本见经头面公同三已老从动两长福春龙爱"

/** Lesson id for any character: the curriculum version if it has one, else a free-practice id. */
fun lessonIdFor(c: Char): String = CharacterLibrary.lesson(c)?.id ?: CharacterLibrary.idFor(c)

@Composable
fun LibraryScreen(store: ProgressStore, onBack: () -> Unit, onChar: (String) -> Unit, onWord: (String) -> Unit) {
    store.version
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var wordGroup by remember { mutableIntStateOf(0) }
    val ready by libraryReady
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Library 字库", if (ready) "${CharacterLibrary.size} characters, all offline" else "Loading characters…", onBack = onBack)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("字 Any character") })
            FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("词 Words & idioms") })
        }
        if (!ready) return@Column
        if (tab == 0) {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(40) },
                label = { Text("Type or paste Chinese characters") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            val found = CharacterLibrary.findAll(query)
            if (query.isNotBlank() && found.isEmpty()) {
                Text("No matching characters. Use a Chinese keyboard (e.g. Gboard → 中文 Pinyin) to type.",
                    modifier = Modifier.padding(horizontal = 16.dp), color = Palette.Muted, fontSize = 13.sp)
            }
            found.forEach { c ->
                val l = CharacterLibrary.lesson(c)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.6f)).clickable { onChar(lessonIdFor(c)) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(c.toString(), fontSize = 34.sp, fontFamily = FontFamily.Serif)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(CharacterLibrary.pinyin(c), fontWeight = FontWeight.Bold)
                        Text(CharacterLibrary.meaning(c), fontSize = 12.sp, color = Palette.Muted, maxLines = 1)
                    }
                    Text("${l?.strokes?.size ?: 0} strokes", fontSize = 12.sp, color = Palette.Muted)
                }
            }
            if (found.size >= 2) {
                Button(onClick = { onWord(found.take(4).joinToString("")) }, modifier = Modifier.padding(16.dp)) {
                    Text("Practise “${found.take(4).joinToString("")}” as a word")
                }
            }
            Text("Most common characters", fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                COMMON.filter { CharacterLibrary.has(it) }.forEach { c ->
                    val stars = store.bestStars(lessonIdFor(c))
                    Box(
                        Modifier.size(48.dp).padding(2.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (stars > 0) Palette.Gold.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.6f))
                            .clickable { onChar(lessonIdFor(c)) },
                        contentAlignment = Alignment.Center
                    ) { Text(c.toString(), fontSize = 24.sp, fontFamily = FontFamily.Serif) }
                }
            }
        } else {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(20) },
                label = { Text("Search words, pinyin or meaning — or type your own word") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            val mine = CharacterLibrary.findAll(query)
            if (mine.size >= 2) Button(onClick = { onWord(mine.take(4).joinToString("")) }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("Practise “${mine.take(4).joinToString("")}”")
            }
            val groups = CharacterLibrary.wordGroups()
            Text("${groups.sumOf { it.words.size }} words and idioms", fontSize = 12.sp, color = Palette.Muted,
                modifier = Modifier.padding(horizontal = 16.dp))
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.forEachIndexed { i, g ->
                    FilterChip(selected = wordGroup == i, onClick = { wordGroup = i }, label = { Text("${g.title} (${g.words.size})") })
                }
            }
            val q = query.trim()
            // With a search, look through every group; otherwise show the chosen group.
            val shown = if (q.isNotEmpty()) groups.map { g ->
                g.copy(words = g.words.filter { it.text.contains(q) || it.pinyin.contains(q, true) || it.meaning.contains(q, true) })
            }.filter { it.words.isNotEmpty() } else listOfNotNull(groups.getOrNull(wordGroup))
            shown.forEach { g ->
                Text(g.title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp))
                g.words.take(if (q.isEmpty()) 600 else 100).forEach { w ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.6f)).clickable { onWord(w.text) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(w.text, fontSize = 26.sp, fontFamily = FontFamily.Serif)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(w.pinyin, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(w.meaning, fontSize = 12.sp, color = Palette.Muted, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Practise a word or idiom one character at a time, then see (and share) the whole word together. */
@Composable
fun WordPracticeScreen(store: ProgressStore, text: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val chars = remember(text) { text.filter { CharacterLibrary.has(it) }.toList() }
    var index by remember(text) { mutableIntStateOf(0) }
    val results = remember(text) { mutableStateListOf<Pair<AttemptResult, List<List<InkSample>>>>() }
    if (chars.isEmpty()) { Header("Word", "Characters not found", onBack = onBack); return }

    if (index < chars.size) {
        val c = chars[index]
        key(index) {
            PracticeScreen(
                store, lessonIdFor(c), onBack = onBack, onNext = {},
                word = WordStep(text, index, chars.size) { r, strokes ->
                    results.add(r to strokes)
                    index++
                }
            )
        }
        return
    }
    val avg = results.map { it.first.total }.average().toInt()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(text, "Word complete · average $avg", onBack = onBack)
        val cols = if (chars.size <= 2) chars.size else 2
        chars.chunked(cols).forEachIndexed { row, rowChars ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowChars.forEachIndexed { col, _ ->
                    val i = row * cols + col
                    val (r, strokes) = results[i]
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ReplayCanvas(strokes, null, 0, Modifier.fillMaxWidth().aspectRatio(1f))
                        Text("${chars[i]} ${r.total}", fontWeight = FontWeight.Bold, color = scoreColor(r.total))
                    }
                }
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                ShareCard.shareGrid(context, results.map { it.second }, cols, text,
                    "Average score $avg · ${results.sumOf { it.first.stars }} ★", red = false)
            }) { Text("Share word") }
            OutlinedButton(onClick = { results.clear(); index = 0 }) { Text("Write again") }
        }
    }
}

data class WordStep(val text: String, val index: Int, val count: Int, val onDone: (AttemptResult, List<List<InkSample>>) -> Unit)

enum class PaperStyle(val label: String) { RICE("米字格"), FIELD("田字格"), BLANK("Blank"), RED("红纸 Red") }
enum class SheetLayout(val label: String, val cells: Int, val cols: Int) {
    ONE("1 字", 1, 1), TWO("2 字", 2, 2), FOUR("4 字", 4, 2), COUPLET("Couplet 对联", 4, 1)
}

/** One writing square with its own ink. */
@Composable
fun WritingCell(session: InkSession, paper: PaperStyle, modifier: Modifier = Modifier) {
    var px by remember { mutableStateOf(0f) }
    val fibres = remember { PaperFibres(seed = session.hashCode()) }
    val bg = if (paper == PaperStyle.RED) Color(0xFFC0392B) else Palette.CanvasPaper
    Box(
        modifier.aspectRatio(1f).background(bg)
            .onSizeChanged { px = it.width.toFloat() }
            .pointerInteropFilter { ev -> session.handle(ev, px) {} }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (paper != PaperStyle.RED) drawPaper(fibres)
            when (paper) {
                PaperStyle.RICE -> drawRiceGrid()
                PaperStyle.FIELD -> {
                    val w = size.width
                    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
                    drawRect(Palette.Seal.copy(alpha = 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
                    drawLine(Palette.Grid, Offset(w / 2, 0f), Offset(w / 2, w), 2f, pathEffect = dash)
                    drawLine(Palette.Grid, Offset(0f, w / 2), Offset(w, w / 2), 2f, pathEffect = dash)
                }
                PaperStyle.BLANK -> {}
                PaperStyle.RED -> drawRect(Color(0xFFE8B04A), style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
            }
            session.strokes.forEach { drawInk(it, paper = bg) }
            drawInk(session.current, paper = bg)
        }
    }
}

/** Free writing: blank or gridded paper, couplets (对联) on red paper, a seal, and sharing. No scoring. */
@Composable
fun FreeWriteScreen(store: ProgressStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var paper by remember { mutableStateOf(PaperStyle.RICE) }
    var layout by remember { mutableStateOf(SheetLayout.ONE) }
    val sessions = remember(layout) {
        List(layout.cells) { InkSession(PressureModel(store.calibration, store.sensitivity), store.inputMode) }
    }
    var title by remember { mutableStateOf("") }
    val drawing = sessions.any { it.current.isNotEmpty() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = !drawing)) {
        Header("Free writing 自由书写", "Write anything — greeting cards, couplets, your name", onBack = onBack)
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PaperStyle.entries.forEach { p -> FilterChip(selected = paper == p, onClick = { paper = p }, label = { Text(p.label) }) }
        }
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetLayout.entries.forEach { l -> FilterChip(selected = layout == l, onClick = { layout = l }, label = { Text(l.label) }) }
        }
        val cellWidth = if (layout == SheetLayout.COUPLET) 0.62f else 1f
        sessions.chunked(layout.cols).forEach { row ->
            Row(
                Modifier.fillMaxWidth(cellWidth).align(Alignment.CenterHorizontally).padding(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { s -> WritingCell(s, paper, Modifier.weight(1f)) }
            }
        }
        OutlinedTextField(value = title, onValueChange = { title = it.take(30) }, label = { Text("Caption (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(16.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                // undo the most recent stroke across all cells
                sessions.maxByOrNull { s -> s.strokes.lastOrNull()?.lastOrNull()?.tMillis ?: -1L }?.undo()
            }) { Text("Undo") }
            OutlinedButton(onClick = { sessions.forEach { it.clear() } }) { Text("Clear") }
            Button(enabled = sessions.any { it.strokes.isNotEmpty() }, onClick = {
                ShareCard.shareGrid(context, sessions.map { it.strokes.toList() }, layout.cols,
                    title.ifBlank { "书法" }, store.profileName, red = paper == PaperStyle.RED)
            }) { Text("Share") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ReviewScreen(store: ProgressStore, onBack: () -> Unit, onLesson: (String) -> Unit) {
    store.version
    val due = store.reviewDue()
    val fmt = SimpleDateFormat("d MMM", Locale.getDefault())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Review 复习", "Weak characters come back sooner; strong ones later", onBack = onBack)
        if (due.isEmpty()) Text("Nothing due — great work! Come back tomorrow.", modifier = Modifier.padding(16.dp), color = Palette.Muted)
        due.forEach { item ->
            val l = Curriculum.lessonById(item.lessonId) ?: return@forEach
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.6f)).border(1.dp, Palette.PaperDark, RoundedCornerShape(10.dp))
                    .clickable { onLesson(item.lessonId) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(l.glyph, fontSize = 32.sp, fontFamily = FontFamily.Serif)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${l.pinyin} · ${l.meaning}", fontSize = 13.sp, maxLines = 1)
                    Text("Last score ${item.lastScore} · due since ${fmt.format(Date(item.dueAt))}", fontSize = 12.sp, color = Palette.Muted)
                }
                Text("${item.lastScore}", fontWeight = FontWeight.Bold, color = scoreColor(item.lastScore))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
