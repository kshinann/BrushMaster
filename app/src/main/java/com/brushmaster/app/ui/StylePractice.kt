@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)

package com.brushmaster.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brushmaster.app.data.CharacterLibrary
import com.brushmaster.app.data.Lesson
import com.brushmaster.app.data.ProgressStore
import com.brushmaster.app.engine.Coverage
import com.brushmaster.app.engine.PressureModel
import com.brushmaster.app.engine.ScriptStyle

/** Loads the script-style fonts from the app's assets once. */
object StyleFonts {
    private val cache = HashMap<ScriptStyle, Typeface?>()
    fun get(context: Context, style: ScriptStyle): Typeface? = cache.getOrPut(style) {
        style.font?.let { runCatching { Typeface.createFromAsset(context.assets, it) }.getOrNull() }
    }

    /** The character the style's font draws: seal script uses the traditional form. */
    fun formFor(style: ScriptStyle, c: String): String =
        if (style == ScriptStyle.ZHUAN && c.length == 1) CharacterLibrary.sealFormOf(c[0]).toString() else c

    /** Text size and baseline that centre the glyph and fit it to 82% of a square of [size] px. */
    fun layout(paint: Paint, text: String, size: Float): Triple<Float, Float, Float> {
        paint.textSize = 100f
        val b = Rect()
        paint.getTextBounds(text, 0, text.length, b)
        val w = b.width().coerceAtLeast(1)
        val h = b.height().coerceAtLeast(1)
        val scale = size * 0.82f / maxOf(w, h)
        val ts = 100f * scale
        val x = size / 2f - (b.left + w / 2f) * scale
        val y = size / 2f - (b.top + h / 2f) * scale
        return Triple(ts, x, y)
    }

    /** Rasterises the model glyph into the coverage grid. */
    fun glyphMask(context: Context, style: ScriptStyle, c: String): BooleanArray {
        val n = Coverage.N
        val tf = get(context, style) ?: return BooleanArray(n * n)
        val text = formFor(style, c)
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; color = android.graphics.Color.BLACK }
        val (ts, x, y) = layout(paint, text, n.toFloat())
        paint.textSize = ts
        canvas.drawText(text, x, y, paint)
        val px = IntArray(n * n)
        bmp.getPixels(px, 0, n, 0, 0, n, n)
        bmp.recycle()
        return BooleanArray(n * n) { (px[it] ushr 24) > 110 }
    }
}

/**
 * Practice a character in 行书, 草书, 隶书 or 小篆: trace the faded model freely (no stroke order),
 * then see how well your ink covers its shape.
 */
@Composable
fun StylePracticePanel(store: ProgressStore, lesson: Lesson, style: ScriptStyle) {
    val context = LocalContext.current
    var attempt by remember(lesson.id, style) { mutableIntStateOf(0) }
    val session = remember(lesson.id, style, attempt) {
        InkSession(PressureModel(store.calibration, store.sensitivity), store.inputMode)
    }
    var result by remember(lesson.id, style, attempt) { mutableStateOf<Coverage.Result?>(null) }
    var px by remember { mutableFloatStateOf(0f) }
    val fibres = remember { PaperFibres() }
    val typeface = remember(style) { StyleFonts.get(context, style) }
    val form = StyleFonts.formFor(style, lesson.glyph)
    session.locked = result != null

    Column(Modifier.fillMaxWidth()) {
        Text(style.about, fontSize = 12.sp, color = Palette.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
        if (form != lesson.glyph) {
            Text("Seal script follows the traditional form: $form", fontSize = 12.sp, color = Palette.Seal,
                modifier = Modifier.padding(horizontal = 16.dp))
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp)).background(Palette.CanvasPaper)
                .onSizeChanged { px = it.width.toFloat() }
                .pointerInteropFilter { ev -> session.handle(ev, px) {} }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawPaper(fibres)
                drawRiceGrid()
                if (typeface != null) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.typeface = typeface
                        color = if (result == null) 0x40B23A2B else 0x30B23A2B
                    }
                    val (ts, x, y) = StyleFonts.layout(paint, form, size.width)
                    paint.textSize = ts
                    drawContext.canvas.nativeCanvas.drawText(form, x, y, paint)
                }
                session.strokes.forEach { drawInk(it) }
                drawInk(session.current)
            }
        }
        val r = result
        if (r == null) {
            Text("Trace over the faded $form in ${style.zh}. Stroke order is not checked — cover the shape with confident strokes.",
                fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { session.undo() }, enabled = session.strokes.isNotEmpty()) { Text("Undo") }
                OutlinedButton(onClick = { session.clear() }, enabled = session.strokes.isNotEmpty()) { Text("Clear") }
                Button(enabled = session.strokes.isNotEmpty(), onClick = {
                    val glyph = StyleFonts.glyphMask(context, style, lesson.glyph)
                    val ink = Coverage.inkMask(session.strokes.toList())
                    val res = Coverage.score(glyph, ink, store.strictness, store.kidsMode)
                    result = res
                    store.recordStyle(lesson.id, style, res.score, res.stars)
                }) { Text("Check") }
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.score}", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = scoreColor(r.score))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Stars(r.stars, size = 24)
                        Text("${style.zh} ${style.en}", fontSize = 13.sp)
                    }
                }
                ScoreBar("Coverage of the model", r.coverage)
                ScoreBar("Ink kept on the model", r.precision)
                Text(r.tip, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { attempt++ }) { Text("Retry") }
                    OutlinedButton(onClick = { ShareCard.share(context, lesson, session.strokes.toList(), null) }) { Text("Share") }
                }
                Spacer(Modifier.height(4.dp))
                Text("Best in ${style.zh}: ${store.bestStyleScore(lesson.id, style).coerceAtLeast(0)}", fontSize = 12.sp, color = Palette.Muted)
            }
        }
    }
}
