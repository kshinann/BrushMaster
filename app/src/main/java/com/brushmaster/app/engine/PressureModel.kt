package com.brushmaster.app.engine

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class InputSource { STYLUS, FINGER }

/** How the user wants input handled. AUTO uses a stylus whenever one touches the screen. */
enum class InputMode(val label: String) { AUTO("Auto-detect"), STYLUS_ONLY("Stylus only"), FINGER_ONLY("Finger only") }

/**
 * Calibration values captured on the Calibrate screen.
 * Finger "pressure" on phones is unreliable, so we record the range of each raw channel
 * (MotionEvent pressure and touch size) between a light touch and a firm press.
 */
data class Calibration(
    val stylusMin: Float = 0.02f,
    val stylusMax: Float = 1.0f,
    val fingerPressMin: Float = Float.NaN,
    val fingerPressMax: Float = Float.NaN,
    val fingerSizeMin: Float = Float.NaN,
    val fingerSizeMax: Float = Float.NaN,
) {
    val hasFinger get() = !fingerPressMin.isNaN() && !fingerSizeMin.isNaN()
}

/** Tracks the min/max seen for a raw channel so it can be normalized even without calibration. */
class RangeTracker(seedMin: Float, seedMax: Float) {
    var lo = seedMin; private set
    var hi = seedMax; private set
    fun observe(v: Float) {
        if (lo.isNaN() || v < lo) lo = v
        if (hi.isNaN() || v > hi) hi = v
    }
    val spread get() = if (lo.isNaN() || hi.isNaN()) 0f else hi - lo
    fun norm(v: Float): Float = if (spread <= 1e-6f) 0.5f else ((v - lo) / spread).coerceIn(0f, 1f)
}

/**
 * Turns raw touch data into a brush pressure 0..1.
 *  - Stylus: real hardware pressure, normalized to calibration range and shaped by the sensitivity curve.
 *  - Finger: blends contact size, reported pressure (when the device varies it) and speed
 *    (a slow, deliberate stroke loads the brush like a heavy press does).
 */
class PressureModel(private val cal: Calibration, private val sensitivity: Float) {

    private val fingerPress = RangeTracker(cal.fingerPressMin, cal.fingerPressMax)
    private val fingerSize = RangeTracker(cal.fingerSizeMin, cal.fingerSizeMax)
    private var smoothed = Float.NaN

    fun resetStroke() { smoothed = Float.NaN }

    /** Sensitivity > 1 makes a lighter touch produce more ink; < 1 demands a firmer press. */
    private fun curve(p: Float): Float = Geometry.clamp01(p).pow(1f / sensitivity.coerceIn(0.4f, 2.5f))

    private fun smooth(v: Float, alpha: Float): Float {
        smoothed = if (smoothed.isNaN()) v else smoothed + (v - smoothed) * alpha
        return smoothed
    }

    fun stylus(raw: Float): Float {
        val span = max(1e-3f, cal.stylusMax - cal.stylusMin)
        val n = (raw - cal.stylusMin) / span
        return smooth(curve(n), 0.6f)
    }

    /**
     * @param rawPressure MotionEvent.getPressure()
     * @param touchSize   MotionEvent.getTouchMajor() in px (or getSize()*1000 if unavailable)
     * @param speed       pointer speed in canvas-widths per second
     */
    fun finger(rawPressure: Float, touchSize: Float, speed: Float): Float {
        fingerPress.observe(rawPressure)
        fingerSize.observe(touchSize)
        var sum = 0f
        var w = 0f
        // Only trust a channel once it has shown real variation on this device.
        // Contact size: a harder press flattens a fingertip or a rubber stylus tip a little.
        if (fingerSize.spread > 1f) { sum += 0.5f * fingerSize.norm(touchSize); w += 0.5f }
        if (fingerPress.spread > 0.04f) { sum += 0.3f * fingerPress.norm(rawPressure); w += 0.3f }
        // Speed: like a loaded brush, slow strokes lay down more ink, fast strokes leave a thinner line.
        val speedFactor = 1f - Geometry.clamp01((speed - 0.12f) / 1.0f)
        sum += 0.6f * speedFactor; w += 0.6f
        val p = if (w > 0f) sum / w else 0.5f
        return smooth(curve(p), 0.35f)
    }

    companion object {
        /** Brush width multiplier for a pressure: never fully vanishes so light strokes stay visible. */
        fun widthFactor(p: Float) = 0.05f + 0.95f * min(1f, max(0f, p)).pow(1.15f)
    }
}
