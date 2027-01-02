@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)

package com.brushmaster.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.ProgressStore
import com.brushmaster.app.data.Profiles
import com.brushmaster.app.engine.Calibration
import com.brushmaster.app.engine.InputMode
import com.brushmaster.app.engine.InputSource
import com.brushmaster.app.engine.PressureModel

@Composable
fun SettingsScreen(store: ProgressStore, profiles: Profiles, onBack: () -> Unit, onCalibrate: () -> Unit, onTeacher: () -> Unit) {
    store.version
    var sens by remember { mutableFloatStateOf(store.sensitivity) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Settings 设置", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Input", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InputMode.entries.forEach { m ->
                    FilterChip(selected = store.inputMode == m, onClick = { store.inputMode = m }, label = { Text(m.label) })
                }
            }
            Text(
                "Auto-detect uses real pressure when a stylus (S Pen, active pen) touches the screen and ignores " +
                        "finger/palm touches after that. A finger or a round rubber-tip stylus reports no pressure, so the " +
                        "app reads your movement instead: write slowly for thick ink, speed up for thinner lines, flick off " +
                        "the paper for a sharp tail (撇, hooks), and stop before lifting for a full, pressed end.",
                fontSize = 12.sp, color = Palette.Muted
            )

            Spacer(Modifier.height(16.dp))
            Text("Pressure sensitivity: ${"%.1f".format(sens)}×", fontWeight = FontWeight.Bold)
            Slider(value = sens, onValueChange = { sens = it }, onValueChangeFinished = { store.sensitivity = sens },
                valueRange = 0.5f..2.0f, steps = 14)
            Text("Higher = a light touch makes thicker ink. Lower = you must press harder.", fontSize = 12.sp, color = Palette.Muted)

            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onCalibrate, modifier = Modifier.fillMaxWidth()) { Text("Calibrate pressure for this device") }
            val cal = store.calibration
            Text(
                if (cal.hasFinger) "Finger calibrated ✓" else "Finger not calibrated yet (estimates adapt as you write)",
                fontSize = 12.sp, color = Palette.Muted
            )

            Spacer(Modifier.height(16.dp))
            Text("Judging", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Relaxed" to 1.35f, "Standard" to 1f, "Strict" to 0.8f).forEach { (label, v) ->
                    FilterChip(selected = kotlin.math.abs(store.strictness - v) < 0.01f, onClick = { store.strictness = v },
                        label = { Text(label) })
                }
            }
            Text("How closely shape, pressure rhythm and stroke length must match the model. " +
                    "Careless strokes or even, unvarying pressure score low in every setting.", fontSize = 12.sp, color = Palette.Muted)

            Spacer(Modifier.height(16.dp))
            Text("Daily goal", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 10, 20).forEach { g ->
                    FilterChip(selected = store.dailyGoal == g, onClick = { store.dailyGoal = g }, label = { Text("$g a day") })
                }
            }
            Text("Practices per day. The daily challenge counts double.", fontSize = 12.sp, color = Palette.Muted)

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Stroke order hints", fontWeight = FontWeight.Bold)
                    Text("Numbered start point and arrow in Trace mode", fontSize = 12.sp, color = Palette.Muted)
                }
                Switch(checked = store.showHints, onCheckedChange = { store.showHints = it })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Unlock all levels", fontWeight = FontWeight.Bold)
                    Text("For teachers or experienced writers", fontSize = 12.sp, color = Palette.Muted)
                }
                Switch(checked = store.unlockAll, onCheckedChange = { store.unlockAll = it })
            }

            Spacer(Modifier.height(16.dp))
            Text("Accessibility", fontWeight = FontWeight.Bold)
            ToggleRow("Left-handed layout", "Pressure meter on the left, away from your hand", store.leftHanded) { store.leftHanded = it }
            ToggleRow("Larger text", "Makes all text 20% bigger", store.largeText) { store.largeText = it }
            ToggleRow("Colour-blind friendly colours", "Blue / orange / teal pressure feedback", store.colourBlind) { store.colourBlind = it }

            Spacer(Modifier.height(16.dp))
            Text("Classroom", fontWeight = FontWeight.Bold)
            Text("Learner: ${profiles.active().avatar} ${profiles.active().name}" + if (store.kidsMode) " (kids mode)" else "",
                fontSize = 13.sp)
            OutlinedButton(onClick = onTeacher, modifier = Modifier.fillMaxWidth()) {
                Text(if (profiles.teacherPin == null) "Set up teacher mode" else "Teacher mode 🔒")
            }
            Text("Teachers can add learners, set homework, switch on kids mode and export a class report.",
                fontSize = 12.sp, color = Palette.Muted)

            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Reset all progress", color = Palette.TooHeavy)
            }
            Spacer(Modifier.height(20.dp))
            Text("About", fontWeight = FontWeight.Bold)
            Text(
                "BrushMaster works fully offline. HSK character stroke data comes from Make Me a Hanzi " +
                        "(hanzi-writer-data), derived from fonts by Arphic Technology, used under the Arphic Public License " +
                        "(included in the app as ARPHICPL.TXT). Pinyin and meanings: CC-CEDICT, CC BY-SA 4.0 (mdbg.net). Stroke types checked against cnchar (MIT). Level order: HSK 2.0 lists. Character parts and frequency: hanzi (MIT). Example sentences: Tatoeba, CC BY 2.0 FR (tatoeba.org). Script fonts: 钟齐志莽行书 and 钟齐流江毛草 (SIL Open Font License 1.1), 临海隶书, and 崇羲篆體 by Academia Sinica (free for commercial use).",
                fontSize = 12.sp, color = Palette.Muted
            )
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset progress?") },
            text = { Text("All of ${store.profileName}'s stars, best scores, history and portfolio will be deleted. Settings are kept.") },
            confirmButton = { TextButton(onClick = { store.resetProgress(); confirmReset = false }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

/**
 * Two-step calibration: draw lightly, then draw pressing firmly.
 * Records the raw pressure / contact-size range of this device and this user's hand.
 */
@Composable
fun CalibrationScreen(store: ProgressStore, onDone: () -> Unit) {
    var step by remember { mutableIntStateOf(0) } // 0 light, 1 firm, 2 done
    var light by remember { mutableStateOf<Pair<List<Float>, List<Float>>?>(null) }
    var firm by remember { mutableStateOf<Pair<List<Float>, List<Float>>?>(null) }
    var src by remember { mutableStateOf<InputSource?>(null) }
    val session = remember(step) { InkSession(PressureModel(Calibration(), 1f), InputMode.AUTO) }
    var px by remember { mutableFloatStateOf(0f) }

    fun median(v: List<Float>) = v.sorted().let { if (it.isEmpty()) Float.NaN else it[it.size / 2] }
    fun pct(v: List<Float>, q: Float) = v.sorted().let { if (it.isEmpty()) Float.NaN else it[((it.size - 1) * q).toInt()] }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = session.current.isEmpty())) {
        Header("Calibrate 校准", "Teach the app how hard you press", onBack = onDone)
        Text(
            when (step) {
                0 -> "Step 1 of 2: Draw a few long strokes using a LIGHT touch."
                1 -> "Step 2 of 2: Now draw a few strokes pressing FIRMLY (as if loading the brush)."
                else -> "Calibration saved."
            },
            fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp)
        )
        if (step < 2) {
            Box(
                Modifier.fillMaxWidth().padding(16.dp).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFBF7EE))
                    .onSizeChanged { px = it.width.toFloat() }
                    .pointerInteropFilter { ev ->
                        session.handle(ev, px) {
                            src = session.source
                            val add = session.rawPressures.toList() to session.rawSizes.toList()
                            if (step == 0) light = (light?.let { (it.first + add.first) to (it.second + add.second) } ?: add)
                            else firm = (firm?.let { (it.first + add.first) to (it.second + add.second) } ?: add)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRiceGrid()
                    session.strokes.forEach { drawInk(it) }
                    drawInk(session.current)
                }
            }
            val count = (if (step == 0) light else firm)?.first?.size ?: 0
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$count samples · ${if (src == InputSource.STYLUS) "stylus" else "finger"}",
                    modifier = Modifier.weight(1f).align(Alignment.CenterVertically), color = Palette.Muted)
                Button(enabled = count >= 30, onClick = {
                    if (step == 0) step = 1 else {
                        val l = light!!
                        val f = firm!!
                        val old = store.calibration
                        store.calibration = if (src == InputSource.STYLUS) old.copy(
                            stylusMin = (pct(l.first, 0.1f) * 0.8f).coerceIn(0f, 0.5f),
                            stylusMax = pct(f.first, 0.9f).coerceIn(0.3f, 1.5f),
                        ) else old.copy(
                            fingerPressMin = median(l.first), fingerPressMax = median(f.first),
                            fingerSizeMin = median(l.second), fingerSizeMax = median(f.second),
                        )
                        step = 2
                    }
                }) { Text(if (step == 0) "Next" else "Save") }
            }
        } else {
            val c = store.calibration
            Text(
                if (src == InputSource.STYLUS) "Stylus range: %.2f – %.2f".format(c.stylusMin, c.stylusMax)
                else "Finger pressure %.2f – %.2f · contact size %.0f – %.0f px".format(
                    c.fingerPressMin, c.fingerPressMax, c.fingerSizeMin, c.fingerSizeMax),
                modifier = Modifier.padding(horizontal = 16.dp), color = Palette.Muted
            )
            if (src != InputSource.STYLUS && c.fingerSizeMax - c.fingerSizeMin < 2f && c.fingerPressMax - c.fingerPressMin < 0.04f) {
                Text(
                    "This screen reports almost no difference between light and firm finger touches. " +
                            "The app will rely on stroke speed (slow = heavy). For true pressure, use a stylus.",
                    modifier = Modifier.padding(16.dp), fontSize = 13.sp, color = Palette.TooHeavy
                )
            }
            Button(onClick = onDone, modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text("Done") }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp)
            Text(subtitle, fontSize = 12.sp, color = Palette.Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
