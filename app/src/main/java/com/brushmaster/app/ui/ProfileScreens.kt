@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.brushmaster.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.brushmaster.app.data.Curriculum
import com.brushmaster.app.data.Profile
import com.brushmaster.app.data.Profiles
import com.brushmaster.app.data.ProgressStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Switch learner, add a learner (with optional kids mode). */
@Composable
fun ProfilesScreen(profiles: Profiles, onBack: () -> Unit) {
    profiles.version
    var name by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf(Profiles.AVATARS[1]) }
    var kids by remember { mutableStateOf(false) }
    val list = profiles.list()
    val activeId = profiles.activeId

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Learners 学生", "Each learner has their own stars, streak and history", onBack = onBack)
        list.forEach { p ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (p.id == activeId) Palette.Seal.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.6f))
                    .clickable { profiles.activeId = p.id; onBack() }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(p.avatar, fontSize = 30.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontWeight = FontWeight.Bold)
                    Text(if (p.kids) "Kids mode" else "Standard", fontSize = 12.sp, color = Palette.Muted)
                }
                if (p.id == activeId) Text("Active ✓", color = Palette.Seal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Add a learner", fontWeight = FontWeight.Bold)
            OutlinedTextField(value = name, onValueChange = { name = it.take(20) }, label = { Text("Name") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Profiles.AVATARS.forEach { a ->
                    Text(a, fontSize = 26.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (a == avatar) Palette.Gold.copy(alpha = 0.3f) else Color.Transparent)
                        .clickable { avatar = a }.padding(4.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Kids mode (bigger text, stickers, easier stars)", modifier = Modifier.weight(1f), fontSize = 13.sp)
                Switch(checked = kids, onCheckedChange = { kids = it })
            }
            Button(onClick = {
                val p = profiles.add(name, avatar, kids)
                profiles.activeId = p.id
                onBack()
            }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Add and switch") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Teacher mode: PIN-protected class overview, homework, kids mode, removal, CSV report. */
@Composable
fun TeacherScreen(profiles: Profiles, onBack: () -> Unit) {
    profiles.version
    val context = LocalContext.current
    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var assignFor by remember { mutableStateOf<Profile?>(null) }
    var deleteFor by remember { mutableStateOf<Profile?>(null) }
    val savedPin = profiles.teacherPin

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Teacher mode 教师", "Manage learners on this device", onBack = onBack)
        if (!unlocked) {
            Column(Modifier.padding(16.dp)) {
                Text(if (savedPin == null) "Create a 4-digit teacher PIN" else "Enter teacher PIN", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = pin, onValueChange = { v -> pin = v.filter { it.isDigit() }.take(4); error = false },
                    label = { Text("PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (error) Text("Wrong PIN", color = Palette.TooHeavy)
                Button(enabled = pin.length == 4, onClick = {
                    if (savedPin == null) { profiles.teacherPin = pin; unlocked = true }
                    else if (pin == savedPin) unlocked = true
                    else error = true
                }) { Text(if (savedPin == null) "Save PIN" else "Unlock") }
            }
            return@Column
        }

        val stores = profiles.list().map { it to ProgressStore(context.applicationContext, it.id, it.kids, it.name) }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { shareReport(context, stores) }) { Text("Export class report (CSV)") }
            OutlinedButton(onClick = { profiles.teacherPin = null; unlocked = false; pin = "" }) { Text("Reset PIN") }
        }
        Spacer(Modifier.height(8.dp))
        stores.forEach { (p, s) ->
            val attempts = s.attempts()
            val stars = Curriculum.levels.sumOf { s.levelStars(it) }
            val avg = attempts.takeLast(10).map { it.total }.average().let { if (it.isNaN()) 0 else it.toInt() }
            val hw = s.homework()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.65f)).border(1.dp, Palette.PaperDark, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.avatar, fontSize = 26.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Bold)
                        Text("★ $stars · ${attempts.size} attempts · avg $avg · 🔥 ${s.streak()} days", fontSize = 12.sp, color = Palette.Muted)
                        Text("Homework ${hw.count { it.done }}/${hw.size}" +
                                (attempts.lastOrNull()?.let { " · last practice " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(it.time)) } ?: ""),
                            fontSize = 12.sp, color = Palette.Muted)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { assignFor = p }) { Text("Assign") }
                    if (hw.isNotEmpty()) TextButton(onClick = { s.clearHomework() }) { Text("Clear HW") }
                    Text("Kids", fontSize = 12.sp)
                    Switch(checked = p.kids, onCheckedChange = { profiles.update(p.copy(kids = it)) })
                    Spacer(Modifier.weight(1f))
                    if (profiles.list().size > 1) TextButton(onClick = { deleteFor = p }) { Text("Remove", color = Palette.TooHeavy) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    assignFor?.let { p ->
        val store = ProgressStore(context.applicationContext, p.id, p.kids, p.name)
        val chosen = remember(p.id) { mutableStateOf(setOf<String>()) }
        AlertDialog(
            onDismissRequest = { assignFor = null },
            title = { Text("Homework for ${p.name}") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Curriculum.levels.forEach { l ->
                        Text("Level ${l.number}: ${l.title}", fontSize = 12.sp, color = Palette.Muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            l.lessons.forEach { lesson ->
                                FilterChip(
                                    selected = lesson.id in chosen.value,
                                    onClick = { chosen.value = if (lesson.id in chosen.value) chosen.value - lesson.id else chosen.value + lesson.id },
                                    label = { Text(lesson.glyph, fontFamily = FontFamily.Serif, fontSize = 18.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = chosen.value.isNotEmpty(), onClick = {
                    store.assignHomework(chosen.value.toList()); assignFor = null; profiles.update(p)
                }) { Text("Assign ${chosen.value.size}") }
            },
            dismissButton = { TextButton(onClick = { assignFor = null }) { Text("Cancel") } },
        )
    }
    deleteFor?.let { p ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("Remove ${p.name}?") },
            text = { Text("Their stars, history and portfolio on this device will be deleted.") },
            confirmButton = { TextButton(onClick = { profiles.delete(p.id); deleteFor = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { deleteFor = null }) { Text("Cancel") } },
        )
    }
}

private fun csv(v: Any?) = "\"" + v.toString().replace("\"", "\"\"") + "\""

/** Builds a class report and opens the share sheet (Gmail, Drive, Excel, Sheets…). */
private fun shareReport(context: Context, stores: List<Pair<Profile, ProgressStore>>) {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val sb = StringBuilder()
    sb.append("Learner,Total stars,Attempts,Average (last 10),Current streak (days),Best streak (days),Badges,Homework done,Homework assigned,Last practice\n")
    stores.forEach { (p, s) ->
        val a = s.attempts()
        val hw = s.homework()
        sb.append(listOf(
            p.name, Curriculum.levels.sumOf { s.levelStars(it) }, a.size,
            a.takeLast(10).map { it.total }.average().let { if (it.isNaN()) 0 else it.toInt() },
            s.streak(), s.bestStreak(), s.earnedBadges().size, hw.count { it.done }, hw.size,
            a.lastOrNull()?.let { fmt.format(Date(it.time)) } ?: ""
        ).joinToString(",") { csv(it) }).append('\n')
    }
    sb.append("\nLearner,Lesson,Character,Best stars,Best score\n")
    stores.forEach { (p, s) ->
        Curriculum.levels.flatMap { it.lessons }.filter { s.bestScore(it.id) >= 0 }.forEach { l ->
            sb.append(listOf(p.name, l.id, l.glyph, s.bestStars(l.id), s.bestScore(l.id)).joinToString(",") { csv(it) }).append('\n')
        }
    }
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "brushmaster_class_report_${fmt.format(Date())}.csv")
    // UTF-8 BOM so Excel shows Chinese characters correctly
    file.writeText("﻿" + sb.toString(), Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "BrushMaster class report")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share class report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
