package com.example.core.simulation

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

@Serializable
data class BreastPhysicsConfig(
    val frequencyHz: Float = 2.6f,
    val dampingRatio: Float = 0.4f,
    val maxDisplacement: Float = 0.012f,
    val amplitude: Float = 0.02f,
    val gain: Float = 0.75f,
    val maxWeight: Float = 0.75f,
    val upMaxWeight: Float = 0.6f,
    val backMaxWeight: Float = 0.35f,
    val supportStiffness: Float = 2f,
    val supportDamping: Float = 0.5f,
    val supportTravel: Float = 0.5f,
    val maxDt: Float = 0.1f,
    val subStep: Float = 1f / 120f,
    val maxForce: Float = 60f,
    val jump: Float = 0.25f
)

data class SpringTune(val k: Float, val c: Float, val lim: Float)

class BreastSpring(val params: BreastPhysicsConfig = BreastPhysicsConfig()) {
    private val x = FloatArray(3)
    private val v = FloatArray(3)

    fun reset() {
        x.fill(0f)
        v.fill(0f)
    }

    fun tune(support: Float = 0f): SpringTune {
        val s = (if (support.isFinite()) support else 0f).coerceIn(0f, 1f)
        val w = (2.0 * PI * params.frequencyHz * sqrt((1f + params.supportStiffness * s).toDouble())).toFloat()
        val zeta = params.dampingRatio + params.supportDamping * s
        return SpringTune(k = w * w, c = 2f * zeta * w, lim = params.maxDisplacement * (1f - params.supportTravel * s))
    }

    fun update(dtIn: Float, force: FloatArray?, support: Float = 0f): FloatArray {
        val dt = if (dtIn.isFinite()) dtIn else 0f
        if (dt <= 0f) return x
        if (dt > params.maxDt) {
            reset()
            return x
        }
        val (k, c, lim) = tune(support)
        val f = FloatArray(3) { i ->
            val fi = force?.getOrNull(i) ?: 0f
            (if (fi.isFinite()) fi else 0f).coerceIn(-params.maxForce, params.maxForce)
        }
        val n = max(1, ceil((dt / params.subStep - 1e-9).toDouble()).toInt())
        val h = dt / n
        for (s in 0 until n) {
            for (i in 0 until 3) {
                val u = max(0f, abs(x[i]) / lim - 0.5f) * 2f
                v[i] += h * (f[i] - k * (1f + 8f * u * u) * x[i] - c * v[i])
                x[i] += h * v[i]
                if (abs(x[i]) > lim) {
                    x[i] = sign(x[i]) * lim
                    if (v[i] * x[i] > 0f) v[i] = 0f
                }
            }
        }
        if (x.any { !it.isFinite() } || v.any { !it.isFinite() }) reset()
        return x
    }

    fun stateX(): FloatArray = x.copyOf()
    fun stateV(): FloatArray = v.copyOf()
}

class BreastPhysics(val params: BreastPhysicsConfig = BreastPhysicsConfig()) {
    companion object {
        val DEFAULT_CONFIG = BreastPhysicsConfig()

        val DYN_MORPHS = mapOf(
            "up" to "dyn_breast_up",
            "down" to "dyn_breast_down",
            "left" to "dyn_breast_left",
            "right" to "dyn_breast_right",
            "fwd" to "dyn_breast_fwd",
            "back" to "dyn_breast_back"
        )

        val BREAST_SUPPORT = mapOf(
            "tshirt" to 0.2f,
            "tank_top" to 0.25f,
            "crop_tee" to 0.2f,
            "vneck_tee" to 0.2f,
            "scoop_tee" to 0.2f,
            "cap_sleeve_tee" to 0.2f,
            "ribbed_crop_tank" to 0.3f,
            "raglan_tee" to 0.22f,
            "longsleeve_tee" to 0.22f,
            "striped_oxford" to 0.25f,
            "crew_sweater" to 0.26f,
            "oversized_tee" to 0.12f,
            "polo_tee" to 0.22f,
            "trenchcoat" to 0.3f,
            "duster_coat" to 0.25f,
            "camel_overcoat" to 0.3f,
            "bra" to 0.5f,
            "sports_bra" to 0.72f,
            "shirt" to 0.25f,
            "hoodie" to 0.3f,
            "cropped_hoodie" to 0.28f,
            "colorblock_hoodie" to 0.3f,
            "dress" to 0.25f,
            "sundress" to 0.25f,
            "cocktail_dress" to 0.28f,
            "wrap_dress" to 0.25f,
            "colorblock_midi" to 0.26f,
            "jacket" to 0.2f,
            "cropped_jacket" to 0.2f,
            "bomber_jacket" to 0.22f,
            "denim_jacket" to 0.22f
        )

        fun zeroWeights(): Map<String, Float> = DYN_MORPHS.values.associateWith { 0f }

        fun combineSupport(list: Iterable<Float>): Float {
            var free = 1f
            for (raw in list) {
                val s = (if (raw.isFinite()) raw else 0f).coerceIn(0f, 1f)
                free *= 1f - s
            }
            return 1f - free
        }

        fun breastMotionScale(
            gate: Float = 0f,
            size: Float = 0f,
            firmness: Float = 0f,
            support: Float = 0f
        ): Float {
            val g = (if (gate.isFinite()) gate else 0f).coerceIn(0f, 1f)
            val s01 = ((if (size.isFinite()) size else 0f).coerceIn(-1f, 1f) + 1f) * 0.5f
            val f01 = ((if (firmness.isFinite()) firmness else 0f).coerceIn(-1f, 1f) + 1f) * 0.5f
            val sup = (if (support.isFinite()) support else 0f).coerceIn(0f, 1f)
            return g * (0.25f + 0.9f * s01) * (1.2f - 0.7f * f01) * (1f - sup)
        }

        private fun rotInv(q: FloatArray, v: FloatArray): FloatArray {
            val x = -q[0]; val y = -q[1]; val z = -q[2]; val w = q[3]
            val cx = y * v[2] - z * v[1]
            val cy = z * v[0] - x * v[2]
            val cz = x * v[1] - y * v[0]
            val dx = y * cz - z * cy
            val dy = z * cx - x * cz
            val dz = x * cy - y * cx
            return floatArrayOf(
                v[0] + 2f * (w * cx + dx),
                v[1] + 2f * (w * cy + dy),
                v[2] + 2f * (w * cz + dz)
            )
        }

        fun dynWeights(x: FloatArray, scale: Float, p: BreastPhysicsConfig = DEFAULT_CONFIG): Map<String, Float> {
            val out = LinkedHashMap<String, Float>(6)
            for (name in DYN_MORPHS.values) out[name] = 0f
            val s = (if (scale.isFinite()) scale else 0f).coerceIn(0f, 2f) * p.gain / p.amplitude
            if (s == 0f) return out
            fun soft(u: Float, m: Float) = (m * tanh((u / m).toDouble())).toFloat()
            fun put(posKey: String, negKey: String, u: Float, mPos: Float = p.maxWeight, mNeg: Float = p.maxWeight) {
                if (u > 0f) out[DYN_MORPHS.getValue(posKey)] = soft(u, mPos)
                else if (u < 0f) out[DYN_MORPHS.getValue(negKey)] = soft(-u, mNeg)
            }
            val x0 = if (x[0].isFinite()) x[0] else 0f
            val x1 = if (x[1].isFinite()) x[1] else 0f
            val x2 = if (x[2].isFinite()) x[2] else 0f
            put("left", "right", s * x0)
            put("up", "down", s * x1, p.upMaxWeight)
            put("fwd", "back", s * x2, p.maxWeight, p.backMaxWeight)
            return out
        }
    }

    private val spring = BreastSpring(params)
    private var p1: FloatArray? = null
    private var p2: FloatArray? = null
    private var dt1: Float = 0f
    private var curWeights: Map<String, Float> = zeroWeights()
    private var lastForce = FloatArray(3)

    fun reset() {
        spring.reset()
        p1 = null
        p2 = null
        dt1 = 0f
        curWeights = zeroWeights()
        lastForce.fill(0f)
    }

    fun step(dtIn: Float, pos: FloatArray?, rot: FloatArray?, scale: Float, support: Float = 0f): Map<String, Float> {
        val dt = if (dtIn.isFinite()) dtIn else 0f
        if (scale <= 0f) {
            if (p1 != null || spring.stateX().any { it != 0f }) reset()
            return curWeights
        }
        if (dt <= 0f) return curWeights
        if (dt > params.maxDt || pos == null || pos.any { !it.isFinite() }) {
            reset()
            return curWeights
        }
        val q = if (rot != null && rot.all { it.isFinite() }) rot else floatArrayOf(0f, 0f, 0f, 1f)
        val prev1 = p1
        if (prev1 != null && hypot(hypot((pos[0] - prev1[0]).toDouble(), (pos[1] - prev1[1]).toDouble()), (pos[2] - prev1[2]).toDouble()) > params.jump) {
            reset()
        }
        val a = FloatArray(3)
        val cp1 = p1
        val cp2 = p2
        if (cp1 != null && cp2 != null && dt1 > 0f) {
            val h = (dt + dt1) * 0.5f
            for (i in 0 until 3) {
                a[i] = ((pos[i] - cp1[i]) / dt - (cp1[i] - cp2[i]) / dt1) / h
            }
        }
        p2 = p1
        p1 = pos.copyOf()
        dt1 = dt
        val aL = rotInv(q, a)
        val gL = rotInv(q, floatArrayOf(0f, -9.81f, 0f))
        lastForce[0] = gL[0] - aL[0]
        lastForce[1] = gL[1] + 9.81f - aL[1]
        lastForce[2] = gL[2] - aL[2]
        val x = spring.update(dt, lastForce, support)
        curWeights = dynWeights(x, scale, params)
        return curWeights
    }

    fun weights(): Map<String, Float> = curWeights
    fun lastForce(): FloatArray = lastForce.copyOf()
    fun springState(): Pair<FloatArray, FloatArray> = spring.stateX() to spring.stateV()
}
