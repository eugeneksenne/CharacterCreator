package com.example.render

import com.example.core.math.QMath
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

class OrbitCamera {
    val target = floatArrayOf(0f, 0.9f, 0f)
    var distance: Float = 4.0f
        private set
    var yaw: Float = 0f
        private set
    var pitch: Float = 0.05f
        private set
    var fovDeg: Float = 35f

    private val eye = FloatArray(3)
    val viewMatrix = QMath.mat4Identity()
    val projMatrix = QMath.mat4Identity()
    val vpMatrix = QMath.mat4Identity()

    init {
        setPositionAndTarget(floatArrayOf(0f, 1.1f, 4f), floatArrayOf(0f, 0.9f, 0f))
    }

    @Synchronized
    fun setPositionAndTarget(pos: FloatArray, tg: FloatArray) {
        target[0] = tg[0]; target[1] = tg[1]; target[2] = tg[2]
        val dx = pos[0] - tg[0]
        val dy = pos[1] - tg[1]
        val dz = pos[2] - tg[2]
        distance = hypot(hypot(dx.toDouble(), dy.toDouble()), dz.toDouble()).toFloat().coerceIn(0.25f, 12f)
        val horiz = hypot(dx.toDouble(), dz.toDouble()).toFloat().coerceAtLeast(1e-6f)
        yaw = atan2(dx.toDouble(), dz.toDouble()).toFloat()
        pitch = atan2(dy.toDouble(), horiz.toDouble()).toFloat().coerceIn(-1.48f, 1.48f)
        updateMatrices(1f)
    }

    @Synchronized
    fun orbit(deltaYaw: Float, deltaPitch: Float) {
        yaw += deltaYaw
        pitch = (pitch + deltaPitch).coerceIn(-1.45f, 1.45f)
    }

    @Synchronized
    fun zoom(factor: Float) {
        distance = (distance * factor).coerceIn(0.25f, 10f)
    }

    @Synchronized
    fun pan(deltaX: Float, deltaY: Float) {
        val fwd = forwardDir()
        val worldUp = floatArrayOf(0f, 1f, 0f)
        val right = QMath.vNorm(QMath.vCross(fwd, worldUp))
        val up = QMath.vCross(right, fwd)
        val scale = distance * 0.65f
        target[0] += (-right[0] * deltaX + up[0] * deltaY) * scale
        target[1] += (-right[1] * deltaX + up[1] * deltaY) * scale
        target[2] += (-right[2] * deltaX + up[2] * deltaY) * scale
        target[1] = target[1].coerceIn(-0.5f, 3.0f)
    }

    @Synchronized
    fun eyePosition(): FloatArray {
        val cp = cos(pitch.toDouble()).toFloat()
        eye[0] = target[0] + distance * cp * sin(yaw.toDouble()).toFloat()
        eye[1] = target[1] + distance * sin(pitch.toDouble()).toFloat()
        eye[2] = target[2] + distance * cp * cos(yaw.toDouble()).toFloat()
        return eye.copyOf()
    }

    @Synchronized
    fun forwardDir(): FloatArray {
        val e = eyePosition()
        return QMath.vNorm(floatArrayOf(target[0] - e[0], target[1] - e[1], target[2] - e[2]))
    }

    @Synchronized
    fun updateMatrices(aspect: Float) {
        val e = eyePosition()
        QMath.mat4LookAt(e, target, floatArrayOf(0f, 1f, 0f), viewMatrix)
        QMath.mat4Perspective(fovDeg, aspect.coerceAtLeast(0.1f), 0.05f, 50f, projMatrix)
        QMath.mat4Mul(projMatrix, viewMatrix, vpMatrix)
    }

    @Synchronized
    fun copyVpMatrix(out: FloatArray) {
        if (out.size >= 16) {
            vpMatrix.copyInto(out, 0, 0, 16)
        }
    }

    /** Ray in world space from normalized device coordinates (-1..1). Returns (origin, direction). */
    @Synchronized
    fun ndcRay(ndcX: Float, ndcY: Float, aspect: Float): Pair<FloatArray, FloatArray> {
        val e = eyePosition()
        val fwd = forwardDir()
        val right = QMath.vNorm(QMath.vCross(fwd, floatArrayOf(0f, 1f, 0f)))
        val up = QMath.vCross(right, fwd)
        val tanHalfFov = tan((fovDeg * PI / 180.0) * 0.5).toFloat()
        val dx = fwd[0] + right[0] * (ndcX * tanHalfFov * aspect) + up[0] * (ndcY * tanHalfFov)
        val dy = fwd[1] + right[1] * (ndcX * tanHalfFov * aspect) + up[1] * (ndcY * tanHalfFov)
        val dz = fwd[2] + right[2] * (ndcX * tanHalfFov * aspect) + up[2] * (ndcY * tanHalfFov)
        return e to QMath.vNorm(floatArrayOf(dx, dy, dz))
    }

    fun applyPreset(name: String, headWorld: FloatArray): Boolean {
        val hx = headWorld[0]
        val hy = headWorld[1]
        val hz = headWorld[2]
        val faceY = hy + 0.06f
        val pair: Pair<FloatArray, FloatArray>? = when (name) {
            "front" -> floatArrayOf(0f, 1.1f, 4f) to floatArrayOf(0f, 0.9f, 0f)
            "side" -> floatArrayOf(4f, 1.1f, 0f) to floatArrayOf(0f, 0.9f, 0f)
            "back" -> floatArrayOf(0f, 1.1f, -4f) to floatArrayOf(0f, 0.9f, 0f)
            "torso" -> floatArrayOf(0f, hy - 0.3f, 1.5f) to floatArrayOf(0f, hy - 0.38f, 0f)
            "torsoSide" -> floatArrayOf(1.5f, hy - 0.3f, 0.05f) to floatArrayOf(0f, hy - 0.38f, 0.05f)
            "legs" -> floatArrayOf(0f, 0.55f, 1.8f) to floatArrayOf(0f, 0.5f, 0f)
            "face" -> floatArrayOf(hx, faceY + 0.02f, hz + 0.75f) to floatArrayOf(hx, faceY, hz)
            "eyes" -> floatArrayOf(hx + 0.05f, faceY + 0.03f, hz + 0.34f) to floatArrayOf(hx + 0.02f, faceY + 0.02f, hz + 0.08f)
            "mouth" -> floatArrayOf(hx + 0.06f, faceY - 0.06f, hz + 0.3f) to floatArrayOf(hx, faceY - 0.08f, hz + 0.08f)
            "face34" -> floatArrayOf(hx + 0.45f, faceY + 0.05f, hz + 0.6f) to floatArrayOf(hx, faceY, hz)
            "faceSide" -> floatArrayOf(hx + 0.75f, faceY, hz + 0.02f) to floatArrayOf(hx, faceY, hz)
            "headBack" -> floatArrayOf(hx - 0.35f, faceY + 0.15f, hz - 0.7f) to floatArrayOf(hx, faceY - 0.05f, hz)
            "shoulderBack" -> floatArrayOf(hx - 0.75f, hy - 0.05f, hz - 0.9f) to floatArrayOf(hx, hy - 0.3f, hz)
            else -> null
        }
        if (pair == null) return false
        setPositionAndTarget(pair.first, pair.second)
        return true
    }

    companion object {
        val PRESETS = listOf(
            "front", "side", "back", "torso", "legs", "face", "face34", "faceSide", "eyes", "mouth", "headBack"
        )
    }
}
