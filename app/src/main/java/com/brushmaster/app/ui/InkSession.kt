package com.brushmaster.app.ui

import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.brushmaster.app.engine.BrushDynamics
import com.brushmaster.app.engine.InkSample
import com.brushmaster.app.engine.InputMode
import com.brushmaster.app.engine.InputSource
import com.brushmaster.app.engine.PressureModel
import com.brushmaster.app.engine.Pt

/**
 * Collects brush strokes from raw MotionEvents.
 * Reads real stylus pressure (with historical samples for smooth, high-rate input)
 * or estimates pressure for a finger, and rejects palm/finger touches once a stylus is in use.
 */
class InkSession(
    private val model: PressureModel,
    private val inputMode: InputMode,
) {
    val strokes = mutableStateListOf<List<InkSample>>()
    val current = mutableStateListOf<InkSample>()
    var livePressure by mutableFloatStateOf(0f)
        private set
    var source by mutableStateOf<InputSource?>(null)
        private set

    /** Raw values of the last stroke, used by the calibration screen. */
    val rawPressures = ArrayList<Float>()
    val rawSizes = ArrayList<Float>()

    var locked = false
    private var stylusSeen = false
    private var activeId = -1
    private var lastPt: Pt? = null
    private var lastT = 0L

    fun undo() { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }
    fun clear() { strokes.clear(); current.clear() }

    /** @return true when the event was consumed. [onStrokeEnd] fires after a stroke is committed. */
    fun handle(ev: MotionEvent, sizePx: Float, onStrokeEnd: () -> Unit): Boolean {
        if (sizePx <= 0f) return false
        val idx = ev.actionIndex
        val tool = ev.getToolType(idx)
        val isStylus = tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (locked) return false
                if (isStylus) stylusSeen = true
                // Palm rejection / mode filtering
                if (inputMode == InputMode.STYLUS_ONLY && !isStylus) return true
                if (inputMode == InputMode.AUTO && stylusSeen && !isStylus) return true
                activeId = ev.getPointerId(idx)
                source = if (isStylus && inputMode != InputMode.FINGER_ONLY) InputSource.STYLUS else InputSource.FINGER
                model.resetStroke()
                current.clear()
                rawPressures.clear(); rawSizes.clear()
                lastPt = null
                addSample(ev, idx, -1, sizePx)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (activeId < 0) return true
                val pi = ev.findPointerIndex(activeId)
                if (pi < 0) return true
                for (h in 0 until ev.historySize) addSample(ev, pi, h, sizePx)
                addSample(ev, pi, -1, sizePx)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (activeId < 0 || ev.getPointerId(idx) != activeId) return true
                addSample(ev, idx, -1, sizePx)
                if (current.size >= 3) {
                    // Shape the stroke's start and end from how it was written (flick → sharp tail, pause → press).
                    strokes.add(BrushDynamics.shapeEnds(current.toList(), hasRealPressure = source == InputSource.STYLUS))
                }
                current.clear()
                activeId = -1
                livePressure = 0f
                onStrokeEnd()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                current.clear(); activeId = -1; livePressure = 0f
                return true
            }
        }
        return true
    }

    private fun addSample(ev: MotionEvent, pi: Int, h: Int, sizePx: Float) {
        val x = if (h < 0) ev.getX(pi) else ev.getHistoricalX(pi, h)
        val y = if (h < 0) ev.getY(pi) else ev.getHistoricalY(pi, h)
        val rawP = if (h < 0) ev.getPressure(pi) else ev.getHistoricalPressure(pi, h)
        var rawSize = if (h < 0) ev.getTouchMajor(pi) else ev.getHistoricalTouchMajor(pi, h)
        if (rawSize <= 0f) rawSize = (if (h < 0) ev.getSize(pi) else ev.getHistoricalSize(pi, h)) * 1000f
        val t = if (h < 0) ev.eventTime else ev.getHistoricalEventTime(h)

        val pt = Pt((x / sizePx).coerceIn(0f, 1f), (y / sizePx).coerceIn(0f, 1f))
        val prev = lastPt
        // Skip points that barely moved (keeps the data light) — but always keep the first.
        if (prev != null && prev.dist(pt) < 0.0025f) return
        val dt = ((t - lastT).coerceAtLeast(1L)) / 1000f
        val speed = if (prev == null) 0f else prev.dist(pt) / dt
        rawPressures.add(rawP); rawSizes.add(rawSize)

        val p = if (source == InputSource.STYLUS) model.stylus(rawP) else model.finger(rawP, rawSize, speed)
        // Stylus tilt (radians from vertical) where the hardware reports it, e.g. S Pen on recent Galaxy devices.
        val tilt = if (source == InputSource.STYLUS)
            (if (h < 0) ev.getAxisValue(MotionEvent.AXIS_TILT, pi) else ev.getHistoricalAxisValue(MotionEvent.AXIS_TILT, pi, h))
        else 0f
        current.add(InkSample(pt, p, t, tilt))
        livePressure = p
        lastPt = pt
        lastT = t
    }
}
