package com.example.core.simulation

import com.example.core.math.QMath
import kotlin.math.abs
import kotlin.math.sin

/**
 * 3-chain spring-bone output (back/ponytail, front/bangs, side locks) in head-local space.
 */
data class HairSpringState(
    val back: FloatArray = floatArrayOf(0f, 0f, 0f),
    val front: FloatArray = floatArrayOf(0f, 0f, 0f),
    val side: FloatArray = floatArrayOf(0f, 0f, 0f)
)

/**
 * Lightweight 3-chain damped spring-bone simulation for ponytails/back hair,
 * modular bangs/front fringes, and side locks/curls. Computes displacements in head-local
 * space masked by Green vertex color (aColor.g / _CCHAIR) at 60 fps.
 */
class HairSpringPhysics {
    private class ChainState(
        val omega: Float,
        val damp: Float,
        val gain: Float,
        val clampMax: Float
    ) {
        val pos = floatArrayOf(0f, 0f, 0f)
        val vel = floatArrayOf(0f, 0f, 0f)

        fun reset() {
            pos.fill(0f)
            vel.fill(0f)
        }

        fun integrate(dt: Float, extX: Float, extY: Float, extZ: Float) {
            val k = omega * omega
            for (c in 0 until 3) {
                val ext = when (c) {
                    0 -> extX
                    1 -> extY
                    else -> extZ
                } * k * gain
                val a = -k * pos[c] - damp * vel[c] + ext
                vel[c] = (vel[c] + a * dt).coerceIn(-1.6f, 1.6f)
                pos[c] = (pos[c] + vel[c] * dt).coerceIn(-clampMax, clampMax)
            }
        }
    }

    private var prevHeadPos: FloatArray? = null
    private var prevHeadVel: FloatArray = floatArrayOf(0f, 0f, 0f)
    private var timeAccum = 0f

    private val backChain = ChainState(omega = 12.2f, damp = 9.0f, gain = 0.036f, clampMax = 0.080f)
    private val frontChain = ChainState(omega = 16.5f, damp = 12.4f, gain = 0.022f, clampMax = 0.042f)
    private val sideChain = ChainState(omega = 13.8f, damp = 10.2f, gain = 0.030f, clampMax = 0.062f)

    fun reset() {
        prevHeadPos = null
        prevHeadVel.fill(0f)
        timeAccum = 0f
        backChain.reset()
        frontChain.reset()
        sideChain.reset()
    }

    fun stepChains(
        dt: Float,
        headWorldPos: FloatArray,
        headWorldQuat: FloatArray,
        windStrength: Float,
        mobilityScale: Float = 1f
    ): HairSpringState {
        val prev = prevHeadPos
        if (prev == null || dt <= 1e-5f || dt > 0.25f) {
            prevHeadPos = headWorldPos.copyOf()
            prevHeadVel.fill(0f)
            return HairSpringState(
                back = backChain.pos.copyOf(),
                front = frontChain.pos.copyOf(),
                side = sideChain.pos.copyOf()
            )
        }

        val invDt = 1f / dt
        val curVelX = ((headWorldPos[0] - prev[0]) * invDt).coerceIn(-6f, 6f)
        val curVelY = ((headWorldPos[1] - prev[1]) * invDt).coerceIn(-6f, 6f)
        val curVelZ = ((headWorldPos[2] - prev[2]) * invDt).coerceIn(-6f, 6f)
        headWorldPos.copyInto(prev)

        val accWorldX = ((curVelX - prevHeadVel[0]) * invDt).coerceIn(-25f, 25f)
        val accWorldY = ((curVelY - prevHeadVel[1]) * invDt).coerceIn(-25f, 25f)
        val accWorldZ = ((curVelZ - prevHeadVel[2]) * invDt).coerceIn(-25f, 25f)
        prevHeadVel[0] = curVelX
        prevHeadVel[1] = curVelY
        prevHeadVel[2] = curVelZ

        val headInvQ = QMath.qConj(headWorldQuat)
        val inertLocal = QMath.qRotate(
            headInvQ,
            floatArrayOf(
                -accWorldX * 0.045f - curVelX * 0.025f,
                -accWorldY * 0.055f - curVelY * 0.020f,
                -accWorldZ * 0.045f - curVelZ * 0.025f
            )
        )

        timeAccum += dt
        val wMag = windStrength.coerceIn(0f, 3f) * mobilityScale
        val gustX = if (wMag > 1e-4f) wMag * 0.014f * (0.4f + 0.6f * sin(timeAccum * 4.3f)) else 0f
        val gustZ = if (wMag > 1e-4f) wMag * 0.018f * (0.65f + 0.35f * sin(timeAccum * 2.9f + 1.1f)) else 0f
        val gustY = if (wMag > 1e-4f) abs(sin(timeAccum * 5.1f)) * wMag * 0.008f else 0f
        val windLocal = QMath.qRotate(headInvQ, floatArrayOf(gustX, gustY, -gustZ))

        val stepDt = dt.coerceAtMost(1f / 45f)
        val scale = mobilityScale.coerceIn(0f, 1.5f)

        val extX = inertLocal[0] * scale + windLocal[0]
        val extY = inertLocal[1] * scale + windLocal[1]
        val extZ = inertLocal[2] * scale + windLocal[2]

        backChain.integrate(stepDt, extX * 1.10f, extY * 1.05f, extZ * 1.15f)
        frontChain.integrate(
            stepDt,
            extX * 0.85f + sin(timeAccum * 3.7f) * wMag * 0.004f,
            extY * 0.70f,
            (extZ * 0.72f).coerceAtMost(0.012f)
        )
        sideChain.integrate(
            stepDt,
            extX * 1.05f + sin(timeAccum * 3.1f + 0.8f) * wMag * 0.005f,
            extY * 0.90f,
            extZ * 0.95f
        )

        return HairSpringState(
            back = backChain.pos.copyOf(),
            front = frontChain.pos.copyOf(),
            side = sideChain.pos.copyOf()
        )
    }

    fun step(
        dt: Float,
        headWorldPos: FloatArray,
        headWorldQuat: FloatArray,
        windStrength: Float,
        mobilityScale: Float = 1f
    ): FloatArray = stepChains(dt, headWorldPos, headWorldQuat, windStrength, mobilityScale).back
}
