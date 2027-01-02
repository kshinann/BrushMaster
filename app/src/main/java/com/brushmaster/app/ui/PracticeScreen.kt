@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)

package com.brushmaster.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.Lesson
import com.brushmaster.app.data.ProgressStore
import com.brushmaster.app.data.RecordOutcome
import com.brushmaster.app.engine.AttemptResult
import com.brushmaster.app.engine.Geometry
import com.brushmaster.app.engine.InputSource
import com.brushmaster.app.engine.PracticeMode
import com.brushmaster.app.engine.PressureModel
import com.brushmaster.app.engine.Scorer
import com.brushmaster.app.engine.ScriptStyle
import com.brushmaster.app.engine.StrokeScore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PracticeScreen(
    store: ProgressStore, lessonId: String, onBack: () -> Unit, onNext: (String) -> Unit,
    word: WordStep? = null,
) {
    val lesson = Curriculum.lessonById(lessonId) ?: return
    val level = Curriculum.levelOf(lessonId) ?: return
    var mode by remember(lessonId) { mutableStateOf(PracticeMode.TRACE) }
    var attemptKey by remember(lessonId) { mutableIntStateOf(0) }
    var result by remember(lessonId, mode, attemptKey) { mutableStateOf<AttemptResult?>(null) }
    var outcome by remember(lessonId, mode, attemptKey) { mutableStateOf<RecordOutcome?>(null) }
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    val isChallenge = store.dailyChallengeId() == lessonId
    var heatmap by remember { mutableStateOf(true) }
    var memoryCountdown by remember(lessonId, mode, attemptKey) { mutableIntStateOf(if (mode == PracticeMode.MEMORY) 4 else 0) }
    val session = remember(lessonId, mode, attemptKey) {
        InkSession(PressureModel(store.calibration, store.sensitivity), store.inputMode)
    }
    val demo = remember(lessonId) { Animatable(-1f) }
    val scope = rememberCoroutineScope()
    var canvasPx by remember { mutableStateOf(0f) }
    val fibres = remember { PaperFibres() }
    var replayKey by remember(lessonId, mode, attemptKey) { mutableIntStateOf(0) }
    var sticker by remember(lessonId, mode, attemptKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(lessonId, mode, attemptKey) {
        if (mode == PracticeMode.MEMORY) {
            while (memoryCountdown > 0) { delay(1000); memoryCountdown-- }
        }
    }
    session.locked = memoryCountdown > 0 || result != null || demo.value >= 0f

    fun evaluate() {
        val strokes = session.strokes.toList()
        val r = Scorer.score(lesson, level, strokes, mode, lenient = store.kidsMode, strictness = store.strictness)
        result = r
        outcome = store.record(r)
        if (strokes.isNotEmpty()) store.savePortfolio(lesson.id, strokes, r.total)
        sticker = store.awardSticker(r.stars)
    }

    val nextStroke = session.strokes.size
    val activeModel = lesson.strokes.getOrNull(nextStroke)
    val liveTarget = if (activeModel != null && session.current.isNotEmpty())
        activeModel.expectedPressure(Geometry.progressAlong(activeModel.path, session.current.last().p)) else null

    // Scrolling is paused while the brush is on the paper so strokes never move the page.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = session.current.isEmpty())) {
        Header(
            "${lesson.glyph}  ${lesson.pinyin}",
            (if (word != null) "Word ${word.text} · ${word.index + 1}/${word.count} · " else "") +
                    "${lesson.meaning} · ${lesson.strokes.size} stroke${if (lesson.strokes.size > 1) "s" else ""}" +
                    if (isChallenge) " · 每日挑战 daily challenge" else "",
            onBack = onBack
        ) {
            TextButton(onClick = {
                if (!speaker.speak(lesson.glyph)) {
                    Toast.makeText(
                        context,
                        "No Chinese voice found. Add one in Settings → Text-to-speech → Google TTS → Install voice data → Chinese.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }) { Text("🔊", fontSize = 20.sp) }
            Stars(store.bestStars(lesson.id))
            Spacer(Modifier.width(8.dp))
        }

        // Script style: 楷书 (stroke-by-stroke) or 行书 / 草书 / 隶书 / 小篆 (trace + coverage)
        val styles = remember(lesson.id) {
            ScriptStyle.entries.filter { s ->
                s == ScriptStyle.KAI || (lesson.glyph.length == 1 && s.flag in CharacterLibrary.styles(lesson.glyph[0]))
            }
        }
        var style by remember(lessonId) { mutableStateOf(ScriptStyle.KAI) }
        if (styles.size > 1 && word == null) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                styles.forEach { s ->
                    FilterChip(selected = style == s, onClick = { style = s }, label = { Text(s.zh) })
                }
            }
        }
        if (style != ScriptStyle.KAI) {
            StylePracticePanel(store, lesson, style)
            CharacterCard(lesson)
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        // Mode selector
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PracticeMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text("${m.zh} ${m.label}") }
                )
            }
        }
        Text(
            if (mode == PracticeMode.MEMORY && memoryCountdown > 0) "Memorise the character… $memoryCountdown" else mode.description,
            fontSize = 12.sp, color = Palette.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        // Copy mode: model shown beside the grid
        if (mode == PracticeMode.COPY) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(84.dp).background(Color.White.copy(alpha = 0.5f))) {
                    drawRiceGrid()
                    lesson.strokes.forEach { drawModelStroke(it, Palette.Ink) }
                }
                Spacer(Modifier.width(12.dp))
                Text("Copy this model into the grid.\nWatch where the strokes thicken and thin.", fontSize = 12.sp, color = Palette.Muted)
            }
        }

        // Canvas + live pressure meter
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (store.leftHanded) {
                PressureMeter(session.livePressure, liveTarget, Modifier.width(30.dp).height(260.dp))
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier.weight(1f).aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Palette.CanvasPaper)
                    .onSizeChanged { canvasPx = it.width.toFloat() }
                    .pointerInteropFilter { ev ->
                        session.handle(ev, canvasPx) {
                            if (session.strokes.size >= lesson.strokes.size) evaluate()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawPaper(fibres)
                    drawRiceGrid()
                    val showModel = when (mode) {
                        PracticeMode.TRACE -> true
                        PracticeMode.COPY -> false
                        PracticeMode.MEMORY -> memoryCountdown > 0 || result != null
                    }
                    if (showModel) lesson.strokes.forEach { drawModelStroke(it, if (mode == PracticeMode.MEMORY && result == null) Palette.Ink.copy(alpha = 0.85f) else Palette.Guide) }

                    // Stroke-order demo animation
                    val d = demo.value
                    if (d >= 0f) {
                        lesson.strokes.forEachIndexed { i, m ->
                            when {
                                i < d.toInt() -> drawModelStroke(m, Palette.Seal)
                                i == d.toInt() -> drawModelStroke(m, Palette.Seal, d - i)
                            }
                        }
                    }

                    // User ink (heat-mapped after checking)
                    session.strokes.forEachIndexed { i, s ->
                        val m = lesson.strokes.getOrNull(i)
                        val expected: ((Float) -> Float)? =
                            if (result != null && heatmap && m != null) { t: Float -> m.expectedPressure(t) } else null
                        drawInk(s, expected)
                    }
                    drawInk(session.current)

                    // Next-stroke hint
                    if (mode == PracticeMode.TRACE && store.showHints && result == null && d < 0f && activeModel != null && session.current.isEmpty()) {
                        drawStrokeHint(activeModel, nextStroke + 1)
                    }
                }
                if (replayKey > 0) ReplayCanvas(session.strokes.toList(), lesson, replayKey, Modifier.fillMaxSize())
            }
            if (!store.leftHanded) {
                Spacer(Modifier.width(8.dp))
                PressureMeter(session.livePressure, liveTarget, Modifier.width(30.dp).height(260.dp))
            }
        }

        // Live status line
        val src = session.source
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                when (src) {
                    InputSource.STYLUS -> "✒ Stylus pressure"
                    InputSource.FINGER -> "☝ Finger / rubber stylus: slow = thick, flick off = sharp tail"
                    null -> "Touch the grid to begin"
                }, fontSize = 12.sp, color = Palette.Muted
            )
            val target = liveTarget
            if (target != null) {
                val diff = session.livePressure - target
                Text(
                    when {
                        diff > 0.15f -> "Lighter ↑"
                        diff < -0.15f -> "Press harder ↓"
                        else -> "Good pressure ✓"
                    },
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = when { diff > 0.15f -> Palette.TooHeavy; diff < -0.15f -> Palette.TooLight; else -> Palette.Good }
                )
            } else Text("Stroke ${minOf(nextStroke + 1, lesson.strokes.size)} / ${lesson.strokes.size}" +
                    (activeModel?.let { " · ${it.type.zh} ${it.type.en}" } ?: ""), fontSize = 12.sp, color = Palette.Muted)
        }

        val finished = result
        if (finished == null) {
            activeModel?.let {
                Text("Tip: ${it.type.tip}", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { session.undo() }, enabled = session.strokes.isNotEmpty()) { Text("Undo") }
                OutlinedButton(onClick = { session.clear() }, enabled = session.strokes.isNotEmpty()) { Text("Clear") }
                OutlinedButton(onClick = {
                    scope.launch {
                        demo.snapTo(0f)
                        demo.animateTo(lesson.strokes.size.toFloat(), tween(durationMillis = 900 * lesson.strokes.size, easing = LinearEasing))
                        delay(500)
                        demo.snapTo(-1f)
                    }
                }) { Text("▶ Demo") }
                Button(onClick = { evaluate() }, enabled = session.strokes.isNotEmpty()) { Text("Check") }
            }
        } else {
            ResultPanel(
                finished, lesson, heatmap, outcome, store.kidsMode, sticker,
                onReplay = { replayKey++ },
                onToggleHeatmap = { heatmap = !heatmap },
                onShare = { ShareCard.share(context, lesson, session.strokes.toList(), finished) },
                onRetry = { attemptKey++ },
                onNext = if (word != null) ({ word.onDone(finished, session.strokes.toList()) })
                    else nextLessonId(store, lesson)?.let { id -> { onNext(id) } },
                nextLabel = when {
                    word == null -> "Next →"
                    word.index + 1 < word.count -> "Next character →"
                    else -> "Finish word ✓"
                }
            )
        }
        CharacterCard(lesson)
        Spacer(Modifier.height(24.dp))
    }
}

private fun nextLessonId(store: ProgressStore, lesson: Lesson): String? {
    if (!Curriculum.isInCurriculum(lesson.id)) return null
    val all = Curriculum.levels.flatMap { l -> l.lessons.map { it to l } }
    val i = all.indexOfFirst { it.first.id == lesson.id }
    val next = all.getOrNull(i + 1) ?: return null
    return if (store.isUnlocked(next.second)) next.first.id else null
}

/** Vertical gauge: filled bar = pressure now, red tick = ideal pressure at this point of the stroke. */
@Composable
fun PressureMeter(pressure: Float, target: Float?, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("力", fontFamily = FontFamily.Serif, fontSize = 16.sp, color = Palette.Seal)
        Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(Palette.PaperDark)) {
            val h = size.height
            val p = pressure.coerceIn(0f, 1f)
            val col = if (target == null) Palette.Ink else when {
                p - target > 0.15f -> Palette.TooHeavy
                p - target < -0.15f -> Palette.TooLight
                else -> Palette.Good
            }
            drawRect(col, topLeft = Offset(0f, h * (1 - p)), size = androidx.compose.ui.geometry.Size(size.width, h * p))
            if (target != null) {
                val y = h * (1 - target)
                drawRect(Palette.Seal.copy(alpha = 0.18f), topLeft = Offset(0f, y - h * 0.15f), size = androidx.compose.ui.geometry.Size(size.width, h * 0.3f))
                drawLine(Palette.Seal, Offset(0f, y), Offset(size.width, y), 5f)
            }
        }
        Text("${(pressure * 100).toInt()}", fontSize = 11.sp, color = Palette.Muted)
    }
}

@Composable
private fun ResultPanel(
    r: AttemptResult, lesson: Lesson, heatmap: Boolean, outcome: RecordOutcome?, kids: Boolean, sticker: String?,
    onReplay: () -> Unit,
    onToggleHeatmap: () -> Unit, onShare: () -> Unit, onRetry: () -> Unit, onNext: (() -> Unit)?,
    nextLabel: String = "Next →",
) {
    var details by remember { mutableStateOf(!kids) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (kids) {
            // Kids mode: friendly mascot, big stars, sticker reward; numbers hidden behind "details".
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (r.stars >= 2) "🐼" else "🐣", fontSize = 56.sp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Stars(r.stars, size = 40)
                    Text(
                        when (r.stars) {
                            3 -> "Amazing! You are a brush master! 太棒了!"
                            2 -> "Great job! Almost perfect!"
                            1 -> "Good try! Let's do it again!"
                            else -> "Keep going — follow the red arrows!"
                        }, fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
            if (sticker != null) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp))
                        .background(Palette.Gold.copy(alpha = 0.2f)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(sticker, fontSize = 40.sp)
                    Spacer(Modifier.width(10.dp))
                    Text("New sticker for your sticker book!", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${r.total}", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = scoreColor(r.total))
                Spacer(Modifier.width(12.dp))
                Column {
                    Stars(r.stars, size = 26)
                    Text(
                        when (r.stars) {
                            3 -> "Excellent brushwork! 妙"
                            2 -> "Good — refine the details."
                            1 -> "Passed. Keep practising."
                            else -> "Try again — follow the tips below."
                        }, fontSize = 13.sp
                    )
                }
            }
        }
        outcome?.let { OutcomeBanner(it) }
        val bias = r.avgPressureBias
        if (abs(bias) > 0.1f) {
            Text(
                if (bias > 0) "Overall you pressed too HEAVILY — let the brush glide more."
                else "Overall you pressed too LIGHTLY — load the brush with more force.",
                color = if (bias > 0) Palette.TooHeavy else Palette.TooLight, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
        }
        r.tiltAdvice?.let { Text("✒ $it", fontSize = 13.sp, color = Palette.Seal) }

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRetry, modifier = Modifier.weight(1f)) { Text("Retry") }
            OutlinedButton(onClick = onReplay, modifier = Modifier.weight(1f)) { Text("▶ Replay") }
            OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Share") }
        }
        if (onNext != null) Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text(nextLabel) }

        if (kids) {
            TextButton(onClick = { details = !details }) { Text(if (details) "Hide details" else "Show details") }
        }
        if (details) {
            Spacer(Modifier.height(6.dp))
            ScoreBar("Shape accuracy", r.shape)
            ScoreBar("Pressure control (力度)", r.pressure)
            ScoreBar("Stroke order & direction", r.order)
            ScoreBar("Flow & smoothness", r.flow)
            if (r.extraStrokes > 0) Text("${r.extraStrokes} extra stroke(s) — −${r.extraStrokes * 5} points", fontSize = 12.sp, color = Palette.TooHeavy)

            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = heatmap, onClick = onToggleHeatmap, label = { Text("Pressure map") })
                Text("Blue = too light · Red/orange = too heavy", fontSize = 11.sp, color = Palette.Muted,
                    modifier = Modifier.align(Alignment.CenterVertically))
            }
            Spacer(Modifier.height(10.dp))
            Text("Stroke by stroke", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            r.strokes.forEach { StrokeCard(it, lesson) }
        }
    }
}

@Composable
private fun StrokeCard(s: StrokeScore, lesson: Lesson) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.6f))
            .border(1.dp, Palette.PaperDark, RoundedCornerShape(10.dp)).padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${s.index + 1}. ${s.type.zh}", fontFamily = FontFamily.Serif, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("  ${s.type.pinyin} · ${s.type.en}", fontSize = 12.sp, color = Palette.Muted, modifier = Modifier.weight(1f))
            Text("${s.total}", fontWeight = FontWeight.Bold, color = scoreColor(s.total), fontSize = 18.sp)
        }
        if (!s.missing) {
            Text("Shape ${s.shape} · Pressure ${s.pressure} · Order ${s.order} · Flow ${s.flow}", fontSize = 11.sp, color = Palette.Muted)
            Spacer(Modifier.height(4.dp))
            PressureChart(s.userPressure, s.expectedPressure, Modifier.fillMaxWidth().height(70.dp))
            Row {
                Text("— your pressure  ", fontSize = 10.sp, color = Palette.Ink)
                Text("- - ideal", fontSize = 10.sp, color = Palette.Seal)
                Text("   start → end", fontSize = 10.sp, color = Palette.Muted)
            }
        }
        s.feedback.forEach { Text("• $it", fontSize = 12.sp) }
        if (s.feedback.isEmpty()) Text("• Well done — this stroke is on target.", fontSize = 12.sp, color = Palette.Good)
    }
}

/** Small line chart comparing pressure along the stroke with the ideal profile. */
@Composable
fun PressureChart(user: List<Float>, ideal: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Palette.Paper)) {
        val w = size.width
        val h = size.height
        fun pt(i: Int, n: Int, v: Float) = Offset(w * i / (n - 1).coerceAtLeast(1), h * (1 - v.coerceIn(0f, 1f) * 0.9f - 0.05f))
        // tolerance band around ideal
        for (i in 1 until ideal.size) {
            drawLine(Palette.Seal, pt(i - 1, ideal.size, ideal[i - 1]), pt(i, ideal.size, ideal[i]), 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        for (i in 1 until user.size) {
            drawLine(Palette.Ink, pt(i - 1, user.size, user[i - 1]), pt(i, user.size, user[i]), 4f)
        }
        drawRect(Palette.PaperDark, style = Stroke(1f))
    }
}
