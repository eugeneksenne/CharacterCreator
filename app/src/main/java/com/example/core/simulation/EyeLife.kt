package com.example.core.simulation

import com.example.core.math.QMath.DEGF
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

object BlinkParams {
    const val MIN_INTERVAL = 2.0f
    const val MAX_INTERVAL = 6.0f
    const val MIN_DUR = 0.12f
    const val MAX_DUR = 0.18f
    const val CLOSE_FRAC = 0.4f
    const val DOUBLE_CHANCE = 0.15f
    const val DOUBLE_GAP_MIN = 0.12f
    const val DOUBLE_GAP_MAX = 0.25f
}

object LookParams {
    val MORPH_YAW = 30f * DEGF
    val MORPH_PITCH = 25f * DEGF
    val MAX_YAW = 24f * DEGF
    val MAX_UP = 8f * DEGF
    val MAX_DOWN = 18f * DEGF
    val GIVE_UP = 60f * DEGF
    val SACCADE_THRESHOLD = 1.5f * DEGF
    const val SACCADE_TAU = 0.035f
    val MICRO = 0.5f * DEGF
    const val MICRO_EVERY_MIN = 0.6f
    const val MICRO_EVERY_MAX = 2.5f
    const val LID_FOLLOW_DOWN = 0.3f
}

data class GazeAngle(val yaw: Float, val pitch: Float)

data class EyeLifeState(
    val blinkEnabled: Boolean,
    val blinking: Boolean,
    val blinks: Int,
    val nextBlink: Float,
    val blinkDur: Float,
    val gaze: GazeAngle,
    val fixation: GazeAngle,
    val saccades: Int
)

class EyeLife(
    private val rng: () -> Float = { Random.nextFloat() },
    blink: Boolean = true
) {
    var blinkEnabled: Boolean = blink
        set(value) {
            field = value
            if (!value) {
                blinkT = -1f
                pendingDouble = -1f
            }
        }

    private var nextBlink: Float = rand(BlinkParams.MIN_INTERVAL, BlinkParams.MAX_INTERVAL)
    private var blinkT: Float = -1f
    private var blinkDur: Float = 0f
    private var isDouble: Boolean = false
    private var pendingDouble: Float = -1f
    private var blinks: Int = 0
    private var fixYaw: Float = 0f
    private var fixPitch: Float = 0f
    private var curYaw: Float = 0f
    private var curPitch: Float = 0f
    private var microYaw: Float = 0f
    private var microPitch: Float = 0f
    private var nextMicro: Float = rand(LookParams.MICRO_EVERY_MIN, LookParams.MICRO_EVERY_MAX)
    private var saccades: Int = 0

    private fun rand(a: Float, b: Float): Float = a + (b - a) * rng()

    fun blinkNow() {
        startBlink(true)
    }

    fun snapGaze(target: GazeAngle?) {
        val w = if (target != null) clampGaze(target.yaw, target.pitch) else GazeAngle(0f, 0f)
        fixYaw = w.yaw; fixPitch = w.pitch
        curYaw = w.yaw; curPitch = w.pitch
        microYaw = 0f; microPitch = 0f
    }

    private fun startBlink(dbl: Boolean) {
        isDouble = dbl
        blinkT = 0f
        blinkDur = rand(BlinkParams.MIN_DUR, BlinkParams.MAX_DUR)
        blinks++
    }

    fun update(dtIn: Float, target: GazeAngle? = null): Map<String, Float> {
        val dt = dtIn.coerceIn(0f, 0.1f)
        var lid = 0f
        if (blinkT >= 0f) {
            blinkT += dt
            val u = blinkT / blinkDur
            if (u >= 1f) {
                blinkT = -1f
                if (!isDouble && rng() < BlinkParams.DOUBLE_CHANCE) {
                    pendingDouble = rand(BlinkParams.DOUBLE_GAP_MIN, BlinkParams.DOUBLE_GAP_MAX)
                }
            } else {
                lid = blinkCurve(u)
            }
        } else if (blinkEnabled) {
            if (pendingDouble >= 0f) {
                pendingDouble -= dt
                if (pendingDouble < 0f) {
                    pendingDouble = -1f
                    startBlink(true)
                }
            } else {
                nextBlink -= dt
                if (nextBlink <= 0f) {
                    nextBlink = rand(BlinkParams.MIN_INTERVAL, BlinkParams.MAX_INTERVAL)
                    startBlink(false)
                }
            }
        }

        val want = if (target != null) clampGaze(target.yaw, target.pitch) else GazeAngle(0f, 0f)
        if (hypot((want.yaw - fixYaw).toDouble(), (want.pitch - fixPitch).toDouble()) > LookParams.SACCADE_THRESHOLD) {
            fixYaw = want.yaw
            fixPitch = want.pitch
            saccades++
        }
        nextMicro -= dt
        if (nextMicro <= 0f) {
            nextMicro = rand(LookParams.MICRO_EVERY_MIN, LookParams.MICRO_EVERY_MAX)
            if (target != null) {
                microYaw = rand(-1f, 1f) * LookParams.MICRO
                microPitch = rand(-1f, 1f) * LookParams.MICRO
            } else {
                microYaw = 0f
                microPitch = 0f
            }
        }
        val k = (1.0 - exp((-dt / LookParams.SACCADE_TAU).toDouble())).toFloat()
        curYaw += (fixYaw + microYaw - curYaw) * k
        curPitch += (fixPitch + microPitch - curPitch) * k
        val g = gazeWeights(curYaw, curPitch)
        val b = max(lid, (g["look_down"] ?: 0f) * LookParams.LID_FOLLOW_DOWN).coerceIn(0f, 1f)
        return mapOf(
            "blink_left" to b,
            "blink_right" to b,
            "look_left" to (g["look_left"] ?: 0f),
            "look_right" to (g["look_right"] ?: 0f),
            "look_up" to (g["look_up"] ?: 0f),
            "look_down" to (g["look_down"] ?: 0f)
        )
    }

    fun state(): EyeLifeState = EyeLifeState(
        blinkEnabled = blinkEnabled,
        blinking = blinkT >= 0f,
        blinks = blinks,
        nextBlink = nextBlink,
        blinkDur = blinkDur,
        gaze = GazeAngle(curYaw, curPitch),
        fixation = GazeAngle(fixYaw, fixPitch),
        saccades = saccades
    )

    companion object {
        private fun smooth(x: Float): Float = x * x * (3f - 2f * x)

        fun blinkCurve(u: Float, closeFrac: Float = BlinkParams.CLOSE_FRAC): Float {
            if (u <= 0f || u >= 1f) return 0f
            return if (u < closeFrac) smooth(u / closeFrac) else 1f - smooth((u - closeFrac) / (1f - closeFrac))
        }

        fun clampGaze(yaw: Float, pitch: Float): GazeAngle {
            if (!yaw.isFinite() || !pitch.isFinite() || hypot(yaw.toDouble(), pitch.toDouble()) > LookParams.GIVE_UP) {
                return GazeAngle(0f, 0f)
            }
            return GazeAngle(
                yaw.coerceIn(-LookParams.MAX_YAW, LookParams.MAX_YAW),
                pitch.coerceIn(-LookParams.MAX_DOWN, LookParams.MAX_UP)
            )
        }

        fun gazeWeights(yaw: Float, pitch: Float): Map<String, Float> = mapOf(
            "look_left" to max(0f, yaw) / LookParams.MORPH_YAW,
            "look_right" to max(0f, -yaw) / LookParams.MORPH_YAW,
            "look_up" to max(0f, pitch) / LookParams.MORPH_PITCH,
            "look_down" to max(0f, -pitch) / LookParams.MORPH_PITCH
        )
    }
}
