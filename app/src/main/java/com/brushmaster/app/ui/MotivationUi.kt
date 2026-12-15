package com.brushmaster.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.ProgressStore
import com.brushmaster.app.data.RecordOutcome
import com.brushmaster.app.engine.Badge

/** Ring that fills toward the daily goal. */
@Composable
fun GoalRing(count: Int, goal: Int, size: Int = 64) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.width * 0.12f
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(Palette.PaperDark, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            val frac = (count.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
            drawArc(
                if (frac >= 1f) Palette.Good else Palette.Seal, -90f, 360f * frac, false,
                Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text("$count/$goal", fontSize = (size / 5).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun DailyCard(store: ProgressStore, onLesson: (String) -> Unit, onBadges: () -> Unit) {
    store.version
    val count = store.todayCount()
    val goal = store.dailyGoal
    val streak = store.streak()
    val challengeId = store.dailyChallengeId()
    val challenge = challengeId?.let { Curriculum.lessonById(it) }
    val badges = store.earnedBadges().size

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.7f))
            .border(1.dp, Palette.Gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp)).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GoalRing(count, goal)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Today's practice", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    if (count >= goal) "Daily goal reached — well done!" else "${goal - count} more to reach your daily goal",
                    fontSize = 12.sp, color = Palette.Muted
                )
                Text(
                    if (streak > 0) "🔥 $streak-day streak" else "Start a streak today",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Palette.Seal
                )
            }
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onBadges).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("🏅", fontSize = 26.sp)
                Text("$badges/${Badge.entries.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (challenge != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.Paper).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(challenge.glyph, fontSize = 34.sp, fontFamily = FontFamily.Serif)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Daily challenge 每日挑战", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        if (store.challengeDoneToday()) "Done ✓ — counted double today"
                        else "${challenge.pinyin} · ${challenge.meaning} — counts double",
                        fontSize = 12.sp, color = Palette.Muted
                    )
                }
                Button(onClick = { onLesson(challenge.id) }) { Text("Go") }
            }
        }
    }
}

@Composable
fun BadgesScreen(store: ProgressStore, onBack: () -> Unit) {
    store.version
    val earned = store.earnedBadges()
    Column(Modifier.fillMaxSize()) {
        Header("Badges 奖章", "${earned.size} of ${Badge.entries.size} earned · best streak ${store.bestStreak()} days", onBack = onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(Badge.entries) { b ->
                val has = b in earned
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (has) Color.White.copy(alpha = 0.8f) else Palette.PaperDark)
                        .border(1.dp, if (has) Palette.Gold else Color.Transparent, RoundedCornerShape(12.dp))
                        .padding(10.dp).alpha(if (has) 1f else 0.45f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(b.emoji, fontSize = 32.sp, fontFamily = FontFamily.Serif, color = Palette.Seal)
                    Text(b.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(b.description, fontSize = 10.sp, color = Palette.Muted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Banner on the result panel: new badges, challenge done, goal progress. */
@Composable
fun OutcomeBanner(o: RecordOutcome) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        o.newBadges.forEach { b ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                    .background(Palette.Gold.copy(alpha = 0.18f)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(b.emoji, fontSize = 26.sp, color = Palette.Seal)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("New badge: ${b.title}!", fontWeight = FontWeight.Bold)
                    Text(b.description, fontSize = 12.sp, color = Palette.Muted)
                }
            }
        }
        if (o.challengeCompleted) Text("🎉 Daily challenge complete — counted double!", fontWeight = FontWeight.Bold, color = Palette.Good, fontSize = 13.sp)
        Text(
            if (o.goalJustReached) "🎯 Daily goal reached (${o.todayCount}/${o.dailyGoal})!"
            else "Today: ${o.todayCount}/${o.dailyGoal} practices",
            fontSize = 13.sp, color = if (o.goalJustReached) Palette.Good else Palette.Muted,
            fontWeight = if (o.goalJustReached) FontWeight.Bold else FontWeight.Normal
        )
    }
}
