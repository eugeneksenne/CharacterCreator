package com.example.core.animation

import com.example.core.math.QMath.DEGF
import com.example.core.math.QMath.qAxisAngle
import com.example.core.math.QMath.qConj
import com.example.core.math.QMath.qFromTo
import com.example.core.math.QMath.qMul
import com.example.core.math.QMath.qRotate
import com.example.core.math.QMath.qSlerp
import com.example.core.math.QMath.vAdd
import com.example.core.math.QMath.vCross
import com.example.core.math.QMath.vDot
import com.example.core.math.QMath.vLen
import com.example.core.math.QMath.vNorm
import com.example.core.math.QMath.vScale
import com.example.core.math.QMath.vSub
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class ClipEvents(
    val takeoff: Float = 0f,
    val apex: Float = 0f,
    val touchdown: Float = 0f,
    val settled: Float = 0f
)

data class ClipTiming(
    val duration: Float,
    val speed: Float = 0f,
    val stride: Float = 0f,
    val beta: Float = 0f,
    val gap: Float = 0f,
    val height: Float = 0f,
    val velocity: FloatArray = floatArrayOf(0f, 0f, speed),
    val events: ClipEvents? = null
)

data class Contacts(val left: Int, val right: Int)

interface ClipDef {
    val name: String
    val loop: Boolean
    val duration: Float
    val next: String? get() = null
    fun timing(ctx: ClipContext): ClipTiming
    fun contacts(t: Float, ctx: ClipContext): Contacts
    fun sample(t: Float, ctx: ClipContext): Pose
}

class ClipContext(
    val rig: RigGeometry,
    val speedScale: Float = 1f,
    val body: Map<String, Float> = emptyMap()
) {
    val legLength: Float = rig.legLength
    val armLength: Float = rig.armLength
    val height: Float = rig.height
    val hipHeight: Float = rig.hipHeight

    internal val cache = HashMap<String, Any>()
}

object Clips {
    private const val G = 9.81f
    private const val NEUTRAL_HIP_HEIGHT = 0.866f
    private const val NEUTRAL_LEG = 0.802f
    private const val TAU = (2.0 * PI).toFloat()
    private val SIDES = listOf("left", "right")

    private fun clamp(v: Float, lo: Float, hi: Float): Float = v.coerceIn(lo, hi)

    private fun smooth(x: Float): Float {
        val c = clamp(x, 0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun wrap01(x: Float): Float = x - floor(x.toDouble()).toFloat()

    private fun rx(a: Float): FloatArray = qAxisAngle(floatArrayOf(1f, 0f, 0f), a)
    private fun ry(a: Float): FloatArray = qAxisAngle(floatArrayOf(0f, 1f, 0f), a)
    private fun rz(a: Float): FloatArray = qAxisAngle(floatArrayOf(0f, 0f, 1f), a)

    private fun slider(ctx: ClipContext, k: String): Float = clamp(ctx.body[k] ?: 0f, -1f, 1f)

    private fun phaseOf(t: Float, dur: Float): Float {
        val r = ((t % dur) + dur) % dur
        return r / dur
    }

    fun makeContext(
        rig: RigGeometry,
        speedScale: Float = 1f,
        body: Map<String, Float> = emptyMap()
    ): ClipContext = ClipContext(rig, clamp(speedScale, 0.25f, 2f), body)

    private fun maxReach(rig: RigGeometry, side: String, factor: Float): Float {
        val a = rig.len["${side}UpperLeg"] ?: 0f
        val b = rig.len["${side}LowerLeg"] ?: 0f
        val rest = vLen(vSub(rig.heads.getValue("${side}Foot"), rig.heads.getValue("${side}UpperLeg")))
        return min(factor * (a + b), rest)
    }

    private fun hipPos(rig: RigGeometry, side: String, dh: FloatArray, root: FloatArray): FloatArray {
        val h = rig.heads
        return vAdd(vAdd(h.getValue("hips"), root), qRotate(dh, vSub(h.getValue("${side}UpperLeg"), h.getValue("hips"))))
    }

    private fun ankleFor(rig: RigGeometry, side: String, toes: FloatArray, pitch: Float): FloatArray {
        val h = rig.heads
        return vSub(toes, qRotate(rx(pitch), vSub(h.getValue("${side}Toes"), h.getValue("${side}Foot"))))
    }

    private data class FootTarget(
        val toes: FloatArray? = null,
        val ankle: FloatArray? = null,
        val pitch: Float = 0f,
        val toePitch: Float = 0f,
        val contact: Int = 1,
        val bind: Boolean = false,
        val pitchFromShin: ((Float, Float) -> Pair<Float, Float>)? = null
    )

    private fun ankleOf(rig: RigGeometry, side: String, tgt: FootTarget): FloatArray =
        tgt.ankle ?: ankleFor(rig, side, tgt.toes!!, tgt.pitch)

    private fun maxPitchAbove(rig: RigGeometry, side: String, ay: Float): Float {
        val h = rig.heads
        val v = vSub(h.getValue("${side}Toes"), h.getValue("${side}Foot"))
        val r = hypot(v[1].toDouble(), v[2].toDouble()).toFloat()
        val phi = atan2(-v[1].toDouble(), v[2].toDouble()).toFloat()
        val dh = ay - h.getValue("${side}Toes")[1]
        return if (dh >= r) (PI / 2.0).toFloat() - phi else asin(clamp(dh / r, -1f, 1f).toDouble()).toFloat() - phi
    }

    private data class HKey(val u: Float, val v: Float, val m: Float)

    private fun hermite(keys: List<HKey>, u: Float): Float {
        var i = 0
        while (i < keys.size - 2 && u > keys[i + 1].u) i++
        val a = keys[i]
        val b = keys[i + 1]
        val h = b.u - a.u
        val x = clamp((u - a.u) / h, 0f, 1f)
        val x2 = x * x
        val x3 = x2 * x
        return (2f * x3 - 3f * x2 + 1f) * a.v +
            (x3 - 2f * x2 + x) * h * a.m +
            (-2f * x3 + 3f * x2) * b.v +
            (x3 - x2) * h * b.m
    }

    private fun withTangents(keys: List<Pair<Float, Float>>, m0: Float, m1: Float): List<HKey> =
        keys.mapIndexed { i, (u, v) ->
            val m = when (i) {
                0 -> m0
                keys.lastIndex -> m1
                else -> (keys[i + 1].second - keys[i - 1].second) / (keys[i + 1].first - keys[i - 1].first)
            }
            HKey(u, v, m)
        }

    private fun reachY(hip0: FloatArray, a: FloatArray, maxD: Float): Float {
        val hx = a[0] - hip0[0]
        val hz = a[2] - hip0[2]
        return a[1] - hip0[1] + sqrt(max(0f, maxD * maxD - hx * hx - hz * hz).toDouble()).toFloat()
    }

    private fun solveLeg(
        rig: RigGeometry,
        side: String,
        dh: FloatArray,
        root: FloatArray,
        tgt: FootTarget,
        maxD: Float
    ): Map<String, FloatArray> {
        val ul = "${side}UpperLeg"
        val ll = "${side}LowerLeg"
        val ft = "${side}Foot"
        val to = "${side}Toes"
        val hip = hipPos(rig, side, dh, root)
        val aTarget = ankleOf(rig, side, tgt)
        val aLen = rig.len.getValue(ul)
        val bLen = rig.len.getValue(ll)
        val dv = vSub(aTarget, hip)
        val dl = vLen(dv)
        val n = if (dl > 1e-12f) vScale(dv, 1f / dl) else floatArrayOf(0f, -1f, 0f)
        val d = clamp(dl, abs(aLen - bLen) + 1e-4f, maxD)
        val f = qRotate(dh, floatArrayOf(0f, 0f, 1f))
        val fFlat = floatArrayOf(f[0], 0f, f[2])
        var pole = vSub(fFlat, vScale(n, vDot(fFlat, n)))
        pole = if (vLen(pole) > 1e-6f) vNorm(pole) else floatArrayOf(0f, 0f, 1f)
        val ca = clamp((aLen * aLen + d * d - bLen * bLen) / (2f * aLen * d), -1f, 1f)
        val sa = sqrt(max(0f, 1f - ca * ca).toDouble()).toFloat()
        val k = vAdd(hip, vAdd(vScale(n, aLen * ca), vScale(pole, aLen * sa)))
        val ae = vAdd(hip, vScale(n, d))

        val u0 = rig.dir.getValue(ul)
        val u1 = vNorm(vSub(k, hip))
        val q1 = qFromTo(u0, u1)
        val h0 = vNorm(vSub(floatArrayOf(1f, 0f, 0f), vScale(u0, u0[0])))
        val h1 = vNorm(vCross(pole, n))
        val hr = qRotate(q1, h0)
        val twistAngle = atan2(vDot(vCross(hr, h1), u1).toDouble(), vDot(hr, h1).toDouble()).toFloat()
        val dThigh = qMul(qAxisAngle(u1, twistAngle), q1)
        val dShin = qMul(qFromTo(qRotate(dThigh, rig.dir.getValue(ll)), vSub(ae, k)), dThigh)

        var pitch = tgt.pitch
        var toePitch = tgt.toePitch
        if (tgt.pitchFromShin != null) {
            val s0 = rig.dir.getValue(ll)
            val s1 = qRotate(dShin, s0)
            val shinDelta = atan2(s0[2].toDouble(), (-s0[1]).toDouble()).toFloat() -
                atan2(s1[2].toDouble(), (-s1[1]).toDouble()).toFloat()
            val res = tgt.pitchFromShin.invoke(shinDelta, ae[1])
            pitch = res.first
            toePitch = res.second
        }
        return mapOf(ul to dThigh, ll to dShin, ft to rx(pitch), to to rx(toePitch))
    }

    private fun torso(
        dh: FloatArray,
        yaw: Float = 0f,
        roll: Float = 0f,
        pitch: Float = 0f,
        breath: Float = 0f,
        headWorld: FloatArray
    ): Map<String, FloatArray> {
        val spine = qMul(ry(0.3f * yaw), qMul(rz(0.4f * roll), rx(0.4f * pitch)))
        val chest = qMul(ry(0.35f * yaw), qMul(rz(0.35f * roll), rx(0.3f * pitch + 0.3f * breath)))
        val upperChest = qMul(ry(0.35f * yaw), qMul(rz(0.25f * roll), rx(0.3f * pitch - breath)))
        val dup = qMul(dh, qMul(spine, qMul(chest, upperChest)))
        val wNeck = qSlerp(dup, headWorld, 0.45f)
        return mapOf(
            "spine" to spine,
            "chest" to chest,
            "upperChest" to upperChest,
            "neck" to qMul(qConj(dup), wNeck),
            "head" to qMul(qConj(wNeck), headWorld)
        )
    }

    private data class ArmArgs(
        val swing: Float = 0f,
        val out: Float = 6f * DEGF,
        val bend: Float = 15f * DEGF,
        val shrug: Float = 0f,
        val protract: Float = 0f,
        val wrist: Float = 0f,
        val twist: Float = 0f
    )

    private fun leftArm(rig: RigGeometry, a: ArmArgs): Map<String, FloatArray> {
        val d = rig.dir.getValue("leftUpperArm")
        val restOut = atan2(d[0].toDouble(), (-d[1]).toDouble()).toFloat()
        val upper = qMul(rx(a.swing), rz(a.out - restOut))
        val upperArm = if (a.twist != 0f) qMul(upper, qAxisAngle(d, a.twist)) else upper
        return mapOf(
            "leftShoulder" to qMul(ry(-a.protract), rz(a.shrug)),
            "leftUpperArm" to upperArm,
            "leftLowerArm" to qAxisAngle(rig.axes.getValue("leftLowerArm"), a.bend - rig.restBend.getValue("leftLowerArm")),
            "leftHand" to rx(a.wrist)
        )
    }

    private fun bothArms(rig: RigGeometry, left: ArmArgs, right: ArmArgs): Map<String, FloatArray> {
        val out = LinkedHashMap<String, FloatArray>(8)
        out.putAll(leftArm(rig, left))
        out.putAll(Canonical.mirrorPose(Pose(joints = leftArm(rig, right))).joints)
        return out
    }

    private data class LegRequest(
        val side: String,
        val tgt: FootTarget,
        val contact: Int,
        val bind: Boolean,
        val maxD: Float
    )

    private data class PelvisFrame(
        val phase: Float,
        val yaw: Float = 0f,
        val roll: Float = 0f,
        val lean: Float = 0f,
        val dh: FloatArray,
        val rootX: Float,
        val shape: Float,
        val legs: List<LegRequest>
    )

    private data class PelvisCurve(val c0: Float, val amp: Float)

    private fun envelope(rig: RigGeometry, fr: PelvisFrame): Float {
        var y = Float.POSITIVE_INFINITY
        for ((side, tgt, contact, bind, maxD) in fr.legs) {
            if (contact == 0 && !bind) continue
            y = min(y, reachY(hipPos(rig, side, fr.dh, floatArrayOf(fr.rootX, 0f, 0f)), ankleOf(rig, side, tgt), maxD))
        }
        return y
    }

    private fun fitPelvis(
        rig: RigGeometry,
        n: Int,
        frameFn: (Float) -> PelvisFrame,
        ampMax: Float,
        fitAmp: Boolean = true
    ): PelvisCurve {
        val eArr = FloatArray(n)
        val sArr = FloatArray(n)
        for (i in 0 until n) {
            val fr = frameFn(i.toFloat() / n)
            eArr[i] = envelope(rig, fr)
            sArr[i] = fr.shape
        }
        var bestC0 = Float.NEGATIVE_INFINITY
        var bestAmp = 0f
        val steps = if (ampMax > 0f && fitAmp) 24 else 0
        for (k in 0..steps) {
            val amp = if (steps > 0) (ampMax * k) / steps else ampMax
            var c0 = Float.POSITIVE_INFINITY
            for (i in 0 until n) {
                if (eArr[i] < Float.POSITIVE_INFINITY) {
                    c0 = min(c0, eArr[i] - amp * sArr[i])
                }
            }
            if (c0 == Float.POSITIVE_INFINITY) c0 = 0f
            if (c0 > bestC0 + 1e-6f) {
                bestC0 = c0
                bestAmp = amp
            }
        }
        return PelvisCurve(min(bestC0, 0f) - 1e-4f, bestAmp)
    }

    private fun placeLegs(rig: RigGeometry, fr: PelvisFrame, pelvis: PelvisCurve): Pair<FloatArray, Map<String, FloatArray>> {
        var y = pelvis.c0 + pelvis.amp * fr.shape
        for ((side, tgt, contact, bind, maxD) in fr.legs) {
            if (contact == 0 && !bind) continue
            y = min(y, reachY(hipPos(rig, side, fr.dh, floatArrayOf(fr.rootX, 0f, 0f)), ankleOf(rig, side, tgt), maxD))
        }
        val root = floatArrayOf(fr.rootX, y, 0f)
        val world = LinkedHashMap<String, FloatArray>(12)
        world["hips"] = fr.dh
        for ((side, tgt, _, _, maxD) in fr.legs) {
            world.putAll(solveLeg(rig, side, fr.dh, root, tgt, maxD))
        }
        return root to Canonical.worldToPose(world)
    }

    private fun ballisticBob(phase: Float, b: Float): Float {
        val q = wrap01(phase) % 0.5f
        val fDur = 0.5f - b
        if (fDur <= 1e-6f) return -cos((TAU * 2f * q).toDouble()).toFloat()
        val h0 = (4f * b - PI.toFloat() * fDur) / (4f * b + PI.toFloat() * fDur)
        if (q < b) return h0 - (h0 + 1f) * sin((PI.toFloat() * q / b).toDouble()).toFloat()
        val f = (q - b) / fDur
        return h0 + (1f - h0) * 4f * f * (1f - f)
    }

    // ---- Locomotion ----

    private data class RunPreset(
        val s: Float,
        val cadence: Float,
        val beta: Float,
        val zCenter: Float,
        val toeOff: Float,
        val bob: Float,
        val sway: Float,
        val k1u: Float, val k1z: Float, val k1y: Float,
        val k2u: Float, val k2z: Float, val k2y: Float,
        val k3u: Float, val k3z: Float, val k3y: Float,
        val pitchIn: Float, val pitchOut: Float, val swingPlantar: Float,
        val yaw: Float, val roll: Float, val lean: Float,
        val armSwing: Float, val armBack: Float, val armAcross: Float, val elbow: Float, val elbowSwing: Float
    )

    private data class LocoConfig(
        val name: String,
        val froude: Float,
        val strideK: Float = 1.5f,
        val reach: Float,
        val cadence: Float = 0f,
        val cadenceExp: Float = 0f,
        val beta: Float = 0.62f,
        val betaSlope: Float = 0.06f,
        val betaMin: Float,
        val betaMax: Float,
        val maxStance: Float,
        val narrow: Float,
        val zOffset: Float = 0f,
        val zCenter: Float? = null,
        val ankleSwing: Boolean = false,
        val liftTangent: Float = 0.4f,
        val liftUp: Float = 0.8f,
        val heelLift: Float,
        val toeOff: Float = 48f * DEGF,
        val rollEnd: Float,
        val dorsi: Float = 0f,
        val clearance: Float = 0.1f,
        val liftSkew: Float = 0.7f,
        val swingTangent: Float = 0.5f,
        val bindEarlySwing: Float = 0f,
        val bob: Float = 0.035f,
        val bobHighInStance: Boolean = true,
        val ballistic: Boolean = false,
        val sway: Float = 0.025f,
        val yaw: Float = 5f * DEGF,
        val roll: Float = 3f * DEGF,
        val lean: Float = 2f * DEGF,
        val counterYaw: Float = 1.5f,
        val armSwing: Float = 18f * DEGF,
        val armLag: Float = 0.04f,
        val armOut: Float = 7f * DEGF,
        val armBack: Float = 0f,
        val armAcross: Float = 0f,
        val elbow: Float = 15f * DEGF,
        val elbowSwing: Float = 15f * DEGF,
        val shoulder: Float = 2f * DEGF,
        val k1u: Float = 0.3f, val k1z: Float = 0f, val k1y: Float = 0f,
        val k2u: Float = 0.6f, val k2z: Float = 0f, val k2y: Float = 0f,
        val k3u: Float = 0.86f, val k3z: Float = 1f, val k3y: Float = 0f,
        val pitchIn: Float = 0.35f, val pitchOut: Float = 0.7f, val swingPlantar: Float = 0f,
        val speedPresets: List<RunPreset>? = null
    )

    private fun locomotion(p: LocoConfig): ClipDef {
        fun params(speedScale: Float): LocoConfig {
            val ps = p.speedPresets ?: return p
            var i = 0
            while (i < ps.size - 2 && speedScale > ps[i + 1].s) i++
            val a = ps[i]
            val b = ps[i + 1]
            val k = smooth((speedScale - a.s) / (b.s - a.s))
            fun lerp(x: Float, y: Float) = x + (y - x) * k
            return p.copy(
                cadence = lerp(a.cadence, b.cadence),
                beta = lerp(a.beta, b.beta),
                zCenter = lerp(a.zCenter, b.zCenter),
                toeOff = lerp(a.toeOff, b.toeOff),
                bob = lerp(a.bob, b.bob),
                sway = lerp(a.sway, b.sway),
                k1u = lerp(a.k1u, b.k1u), k1z = lerp(a.k1z, b.k1z), k1y = lerp(a.k1y, b.k1y),
                k2u = lerp(a.k2u, b.k2u), k2z = lerp(a.k2z, b.k2z), k2y = lerp(a.k2y, b.k2y),
                k3u = lerp(a.k3u, b.k3u), k3z = lerp(a.k3z, b.k3z), k3y = lerp(a.k3y, b.k3y),
                pitchIn = lerp(a.pitchIn, b.pitchIn), pitchOut = lerp(a.pitchOut, b.pitchOut),
                swingPlantar = lerp(a.swingPlantar, b.swingPlantar),
                yaw = lerp(a.yaw, b.yaw), roll = lerp(a.roll, b.roll), lean = lerp(a.lean, b.lean),
                armSwing = lerp(a.armSwing, b.armSwing), armBack = lerp(a.armBack, b.armBack),
                armAcross = lerp(a.armAcross, b.armAcross), elbow = lerp(a.elbow, b.elbow),
                elbowSwing = lerp(a.elbowSwing, b.elbowSwing)
            )
        }

        fun timingFor(ctx: ClipContext, e: LocoConfig): ClipTiming {
            val s = ctx.speedScale
            val old = max(0f, slider(ctx, "age"))
            val heavy = max(0f, slider(ctx, "weight"))
            val hip = ctx.hipHeight
            val speed = s * sqrt((e.froude * G * hip).toDouble()).toFloat() * (1f - 0.12f * old)
            if (e.cadence > 0f) {
                val f = e.cadence * s.pow(e.cadenceExp) * sqrt((G / hip).toDouble()).toFloat() * (1f - 0.04f * old)
                val stride = (2f * speed) / f
                val beta = min(clamp(e.beta + 0.03f * heavy + 0.04f * old, e.betaMin, e.betaMax), (e.maxStance * ctx.legLength) / stride)
                return ClipTiming(duration = stride / speed, speed = speed, stride = stride, beta = beta)
            }
            val beta = clamp(e.beta - e.betaSlope * (s - 1f), e.betaMin, e.betaMax)
            val stride = min(e.strideK * hip * sqrt(s.toDouble()).toFloat() * (1f - 0.06f * old), (e.maxStance * ctx.legLength) / beta)
            return ClipTiming(duration = stride / speed, speed = speed, stride = stride, beta = beta)
        }

        fun stanceCentre(ctx: ClipContext, e: LocoConfig, side: String, stride: Float): Float {
            val h = ctx.rig.heads
            return if (e.zCenter != null) h.getValue("${side}UpperLeg")[2] + e.zCenter * ctx.legLength
            else h.getValue("${side}Toes")[2] + e.zOffset * stride
        }

        fun ankleSwing(
            ctx: ClipContext,
            e: LocoConfig,
            side: String,
            u: Float,
            tm: ClipTiming,
            x: Float,
            zc: Float
        ): FootTarget {
            val rig = ctx.rig
            val h = rig.heads
            val l = ctx.legLength
            val sLen = tm.stride
            val b = tm.beta
            val toesY = h.getValue("${side}Toes")[1]
            val a0 = ankleFor(rig, side, floatArrayOf(x, toesY, zc - 0.5f * b * sLen), e.toeOff)
            val a1 = ankleFor(rig, side, floatArrayOf(x, toesY, zc + 0.5f * b * sLen), 0f)
            val uLeg = rig.len.getValue("${side}UpperLeg")
            val lLeg = rig.len.getValue("${side}LowerLeg")
            val thigh = uLeg / (uLeg + lLeg)
            val hs = clamp(thigh / 0.49f, 0.7f, 1f)
            val ay = h.getValue("${side}Foot")[1]
            val dz = a1[2] - a0[2]
            val mz = -(1f - b) * sLen
            val ks = listOf(
                Triple(0f, 0f, 0f),
                Triple(e.k1u, e.k1z, e.k1y),
                Triple(e.k2u, e.k2z, e.k2y),
                Triple(e.k3u, e.k3z, e.k3y),
                Triple(1f, 1f, 0f)
            )
            val zk = withTangents(ks.map { it.first to (a0[2] + it.second * dz) }, e.liftTangent * mz, mz)
            val yk = withTangents(
                ks.mapIndexed { i, it ->
                    val v = when (i) {
                        0 -> a0[1]
                        ks.lastIndex -> a1[1]
                        else -> ay + hs * it.third * l
                    }
                    it.first to v
                },
                e.liftUp * l,
                0f
            )
            val ankle = floatArrayOf(a0[0], hermite(yk, u), hermite(zk, u))
            val w0 = smooth(u / e.pitchIn)
            val w1 = smooth((u - e.pitchOut) / (1f - e.pitchOut))
            val tb = smooth(u / 0.3f)
            return FootTarget(
                ankle = ankle,
                contact = 0,
                bind = u > 0.5f,
                pitchFromShin = { shin, ankleY ->
                    val follow = shin + e.swingPlantar
                    var pitch = (1f - w1) * ((1f - w0) * e.toeOff + w0 * follow)
                    pitch = min(pitch, maxPitchAbove(rig, side, ankleY))
                    pitch to (pitch * tb)
                }
            )
        }

        fun footTarget(ctx: ClipContext, e: LocoConfig, side: String, phase: Float, tm: ClipTiming): FootTarget {
            val h = ctx.rig.heads
            val l = ctx.legLength
            val sLen = tm.stride
            val b = tm.beta
            val toesRest = h.getValue("${side}Toes")
            val narrow = e.narrow * (1f - 0.6f * max(0f, slider(ctx, "weight")))
            val x = toesRest[0] + (h.getValue("${side}UpperLeg")[0] - toesRest[0]) * narrow
            val zc = stanceCentre(ctx, e, side, sLen)
            val sH = e.heelLift
            val z: Float
            var y = toesRest[1]
            val tau: Float
            val contact: Int
            var dorsi = 0f
            var toeBlend = 0f
            if (phase < b) {
                val s = phase / b
                contact = 1
                z = zc + b * sLen * (0.5f - s)
                tau = if (s < sH) 0f else 0.5f * (s - sH) / (1f - sH)
            } else if (e.ankleSwing) {
                return ankleSwing(ctx, e, side, (phase - b) / (1f - b), tm, x, zc)
            } else {
                val u = (phase - b) / (1f - b)
                contact = 0
                val z0 = zc - 0.5f * b * sLen
                val z1 = zc + 0.5f * b * sLen
                val m = -e.swingTangent * (1f - b) * sLen
                val u2 = u * u
                val u3 = u2 * u
                z = (2f * u3 - 3f * u2 + 1f) * z0 + (u3 - 2f * u2 + u) * m +
                    (-2f * u3 + 3f * u2) * z1 + (u3 - u2) * m
                val w = u + e.liftSkew * u * (1f - u)
                y += e.clearance * l * sin((PI * w).toDouble()).toFloat()
                tau = min(1f, 0.5f + 0.5f * u / e.rollEnd)
                val sSin = sin((PI * u).toDouble()).toFloat()
                dorsi = -e.dorsi * sSin * sSin
                toeBlend = smooth(u / 0.3f)
            }
            val tSin = sin((PI * tau).toDouble()).toFloat()
            val pitch = e.toeOff * tSin * tSin + dorsi
            val bind = if (contact != 0) false else e.bindEarlySwing > 0f && (phase - b) / (1f - b) < e.bindEarlySwing
            return FootTarget(toes = floatArrayOf(x, y, z), pitch = pitch, toePitch = pitch * toeBlend, contact = contact, bind = bind)
        }

        fun frame(ctx: ClipContext, e: LocoConfig, phase: Float, tm: ClipTiming): PelvisFrame {
            val b = tm.beta
            val l = ctx.legLength
            val old = max(0f, slider(ctx, "age"))
            val st = TAU * (phase - b * 0.5f)
            val yaw = -e.yaw * cos(TAU * phase)
            val roll = e.roll * cos(st)
            val lean = e.lean + 4f * DEGF * old
            val dh = qMul(ry(yaw), qMul(rz(roll), rx(lean * 0.4f)))
            val rootX = e.sway * l * cos(st)
            val shape = if (e.ballistic) ballisticBob(phase, b)
            else (if (e.bobHighInStance) 1f else -1f) * cos(2f * st)
            val legs = SIDES.mapIndexed { i, side ->
                val tgt = footTarget(ctx, e, side, wrap01(phase + 0.5f * i), tm)
                LegRequest(side, tgt, tgt.contact, tgt.bind, maxReach(ctx.rig, side, e.reach))
            }
            return PelvisFrame(phase, yaw, roll, lean, dh, rootX, shape, legs)
        }

        data class LocoPrep(val e: LocoConfig, val tm: ClipTiming, val pelvis: PelvisCurve)

        @Suppress("UNCHECKED_CAST")
        fun prep(ctx: ClipContext): LocoPrep {
            val key = "loco:${p.name}:${ctx.speedScale}"
            return ctx.cache.getOrPut(key) {
                val e = params(ctx.speedScale)
                val tm = timingFor(ctx, e)
                val pelvis = fitPelvis(ctx.rig, 240, { ph -> frame(ctx, e, ph, tm) }, e.bob * ctx.legLength, e.bobHighInStance)
                LocoPrep(e, tm, pelvis)
            } as LocoPrep
        }

        fun armParams(ctx: ClipContext, e: LocoConfig, phase: Float): ArmArgs {
            val old = max(0f, slider(ctx, "age"))
            val heavy = max(0f, slider(ctx, "weight"))
            val c = cos(TAU * (phase - e.armLag))
            val amp = e.armSwing * (1f - 0.35f * old) * (if (p.speedPresets != null) 1f else sqrt(ctx.speedScale.toDouble()).toFloat())
            return ArmArgs(
                swing = amp * c + e.armBack,
                out = e.armOut + 8f * DEGF * heavy - e.armAcross * 0.5f * (1f - c),
                bend = e.elbow + e.elbowSwing * 0.5f * (1f - c),
                protract = -e.shoulder * c,
                wrist = 0.15f * amp * c
            )
        }

        val neutralDuration: Float = run {
            val e = params(1f)
            if (e.cadence <= 0f) (e.strideK * NEUTRAL_HIP_HEIGHT) / sqrt((e.froude * G * NEUTRAL_HIP_HEIGHT).toDouble()).toFloat()
            else 2f / (e.cadence * sqrt((G / NEUTRAL_HIP_HEIGHT).toDouble()).toFloat())
        }

        return object : ClipDef {
            override val name: String = p.name
            override val loop: Boolean = true
            override val duration: Float = neutralDuration
            override fun timing(ctx: ClipContext): ClipTiming = prep(ctx).tm
            override fun contacts(t: Float, ctx: ClipContext): Contacts {
                val tm = prep(ctx).tm
                val ph = phaseOf(t, tm.duration)
                return Contacts(if (ph < tm.beta) 1 else 0, if (wrap01(ph + 0.5f) < tm.beta) 1 else 0)
            }

            override fun sample(t: Float, ctx: ClipContext): Pose {
                val pr = prep(ctx)
                val ph = phaseOf(t, pr.tm.duration)
                val fr = frame(ctx, pr.e, ph, pr.tm)
                val (root, legJoints) = placeLegs(ctx.rig, fr, pr.pelvis)
                val up = torso(
                    fr.dh,
                    yaw = -pr.e.counterYaw * fr.yaw,
                    roll = -0.8f * fr.roll,
                    pitch = fr.lean * 0.6f,
                    headWorld = rx(0.25f * fr.lean)
                )
                val arms = bothArms(ctx.rig, armParams(ctx, pr.e, ph), armParams(ctx, pr.e, wrap01(ph + 0.5f)))
                return Pose(joints = legJoints + up + arms, root = root)
            }
        }
    }

    private val walk = locomotion(
        LocoConfig(
            name = "walk", froude = 0.2f, strideK = 1.5f, reach = 0.995f,
            beta = 0.62f, betaSlope = 0.06f, betaMin = 0.54f, betaMax = 0.66f, maxStance = 1.1f,
            narrow = 0.55f, zOffset = -0.09f,
            heelLift = 0.35f, toeOff = 48f * DEGF, rollEnd = 0.45f, dorsi = 6f * DEGF,
            clearance = 0.1f, liftSkew = 0.7f, swingTangent = 0.5f,
            bob = 0.035f, bobHighInStance = true, sway = 0.025f,
            yaw = 5f * DEGF, roll = 3f * DEGF, lean = 2f * DEGF, counterYaw = 1.5f,
            armSwing = 18f * DEGF, armLag = 0.04f, armOut = 7f * DEGF, elbow = 15f * DEGF, elbowSwing = 15f * DEGF, shoulder = 2f * DEGF
        )
    )

    private val run = locomotion(
        LocoConfig(
            name = "run", froude = 1.0f, reach = 0.99f, cadenceExp = 0.28f,
            betaMin = 0.18f, betaMax = 0.46f, maxStance = 0.85f,
            narrow = 0.75f, ankleSwing = true, liftTangent = 0.4f, liftUp = 0.8f,
            heelLift = 0.45f, rollEnd = 0.4f,
            bobHighInStance = false, ballistic = true,
            counterYaw = 1.6f, armLag = 0.03f, armOut = 10f * DEGF, shoulder = 4f * DEGF,
            speedPresets = listOf(
                RunPreset(
                    s = 0.25f, cadence = 0.832f, beta = 0.42f, zCenter = 0.0f, toeOff = 35f * DEGF, bob = 0.018f, sway = 0.015f,
                    k1u = 0.3f, k1z = -0.06f, k1y = 0.16f, k2u = 0.6f, k2z = 0.5f, k2y = 0.14f, k3u = 0.86f, k3z = 1.03f, k3y = 0.04f,
                    pitchIn = 0.35f, pitchOut = 0.7f, swingPlantar = 10f * DEGF,
                    yaw = 6f * DEGF, roll = 3f * DEGF, lean = 6f * DEGF,
                    armSwing = 22f * DEGF, armBack = 6f * DEGF, armAcross = 4f * DEGF, elbow = 80f * DEGF, elbowSwing = 10f * DEGF
                ),
                RunPreset(
                    s = 1f, cadence = 0.832f, beta = 0.32f, zCenter = -0.04f, toeOff = 50f * DEGF, bob = 0.035f, sway = 0.012f,
                    k1u = 0.3f, k1z = -0.08f, k1y = 0.42f, k2u = 0.6f, k2z = 0.55f, k2y = 0.34f, k3u = 0.86f, k3z = 1.06f, k3y = 0.08f,
                    pitchIn = 0.35f, pitchOut = 0.7f, swingPlantar = 15f * DEGF,
                    yaw = 8f * DEGF, roll = 4f * DEGF, lean = 9f * DEGF,
                    armSwing = 32f * DEGF, armBack = 10f * DEGF, armAcross = 6f * DEGF, elbow = 82f * DEGF, elbowSwing = 18f * DEGF
                ),
                RunPreset(
                    s = 2f, cadence = 0.832f, beta = 0.27f, zCenter = -0.06f, toeOff = 62f * DEGF, bob = 0.03f, sway = 0.01f,
                    k1u = 0.3f, k1z = -0.06f, k1y = 0.62f, k2u = 0.58f, k2z = 0.6f, k2y = 0.48f, k3u = 0.86f, k3z = 1.08f, k3y = 0.12f,
                    pitchIn = 0.35f, pitchOut = 0.72f, swingPlantar = 20f * DEGF,
                    yaw = 9f * DEGF, roll = 4f * DEGF, lean = 14f * DEGF,
                    armSwing = 45f * DEGF, armBack = 12f * DEGF, armAcross = 8f * DEGF, elbow = 80f * DEGF, elbowSwing = 30f * DEGF
                )
            )
        )
    )

    // ---- Idle ----

    private const val IDLE_PERIOD = 8f
    private val idle: ClipDef = object : ClipDef {
        override val name = "idle"
        override val loop = true
        override val duration = IDLE_PERIOD

        private fun frame(ctx: ClipContext, ph: Float): PelvisFrame {
            val rig = ctx.rig
            val l = ctx.legLength
            val w = sin(TAU * ph)
            val roll = 2f * DEGF * w
            val yaw = 1f * DEGF * sin(TAU * ph + 1f)
            val dh = qMul(ry(yaw), rz(roll))
            val legs = SIDES.map { side ->
                LegRequest(
                    side,
                    FootTarget(toes = rig.heads.getValue("${side}Toes"), pitch = 0f, toePitch = 0f, contact = 1),
                    1,
                    false,
                    maxReach(rig, side, 1f)
                )
            }
            return PelvisFrame(ph, yaw, roll, 0f, dh, 0.015f * l * w, 0f, legs)
        }

        private fun prep(ctx: ClipContext): Pair<ClipTiming, PelvisCurve> {
            val key = "idle:${ctx.speedScale}"
            @Suppress("UNCHECKED_CAST")
            return ctx.cache.getOrPut(key) {
                val tm = ClipTiming(duration = IDLE_PERIOD / ctx.speedScale, speed = 0f, stride = 0f, velocity = floatArrayOf(0f, 0f, 0f))
                val pel = fitPelvis(ctx.rig, 240, { ph -> frame(ctx, ph) }, 0f)
                tm to pel
            } as Pair<ClipTiming, PelvisCurve>
        }

        override fun timing(ctx: ClipContext): ClipTiming = prep(ctx).first
        override fun contacts(t: Float, ctx: ClipContext): Contacts = Contacts(1, 1)
        override fun sample(t: Float, ctx: ClipContext): Pose {
            val (tm, pel) = prep(ctx)
            val ph = phaseOf(t, tm.duration)
            val fr = frame(ctx, ph)
            val (root, legJoints) = placeLegs(ctx.rig, fr, pel)
            val breath = sin(TAU * 2f * ph)
            val heavy = max(0f, slider(ctx, "weight"))
            val up = torso(
                fr.dh,
                yaw = -0.8f * fr.yaw,
                roll = -1.2f * fr.roll,
                pitch = 0f,
                breath = 1.2f * DEGF * breath,
                headWorld = qMul(ry(3f * DEGF * sin(TAU * ph + 2.1f)), rx(2f * DEGF))
            )
            fun arm(sgn: Float) = ArmArgs(
                swing = 1.5f * DEGF * sin(TAU * ph + if (sgn > 0f) 0.4f else 1.9f),
                out = (6f + 8f * heavy) * DEGF,
                bend = (16f + 2f * breath) * DEGF,
                shrug = 1f * DEGF * breath
            )
            return Pose(joints = legJoints + up + bothArms(ctx.rig, arm(1f), arm(-1f)), root = root)
        }
    }

    // ---- Shared helpers ----

    private fun softMin0(e: Float, k: Float = 0.004f): Float =
        (e - sqrt((e * e + k * k).toDouble()).toFloat()) * 0.5f

    private fun bump(s: Float, a: Float, b: Float, r: Float): Float =
        smooth((s - a) / r) * (1f - smooth((s - (b - r)) / r))

    private fun monotone(keys: List<HKey>): List<HKey> {
        val d = FloatArray(keys.size - 1) { i -> (keys[i + 1].v - keys[i].v) / (keys[i + 1].u - keys[i].u) }
        return keys.mapIndexed { i, k ->
            val m = when {
                !k.m.isNaN() -> k.m
                i == 0 || i == keys.lastIndex -> 0f
                else -> {
                    val a = d[i - 1]
                    val b = d[i]
                    val h0 = k.u - keys[i - 1].u
                    val h1 = keys[i + 1].u - k.u
                    if (a * b <= 0f) 0f else (3f * (h0 + h1)) / ((2f * h1 + h0) / a + (h1 + 2f * h0) / b)
                }
            }
            HKey(k.u, k.v, m)
        }
    }

    private fun curve(vararg pts: Pair<Float, Float>): (Float) -> Float {
        val ks = monotone(pts.map { HKey(it.first, it.second, Float.NaN) })
        return { u -> hermite(ks, u) }
    }

    private fun restLegs(rig: RigGeometry, factor: Float = 1f): List<LegRequest> =
        SIDES.map { side ->
            LegRequest(
                side,
                FootTarget(toes = rig.heads.getValue("${side}Toes"), pitch = 0f, toePitch = 0f, contact = 1),
                1,
                false,
                maxReach(rig, side, factor)
            )
        }

    private fun plantedY(rig: RigGeometry, dh: FloatArray, root: FloatArray, legs: List<LegRequest>): Float {
        var y = Float.POSITIVE_INFINITY
        for ((side, tgt, contact, _, maxD) in legs) {
            if (contact != 0) {
                y = min(y, reachY(hipPos(rig, side, dh, floatArrayOf(root[0], 0f, root[2])), ankleOf(rig, side, tgt), maxD))
            }
        }
        return y
    }

    private fun solveLegs(
        rig: RigGeometry,
        dh: FloatArray,
        root: FloatArray,
        legs: List<LegRequest>
    ): Pair<FloatArray, Map<String, FloatArray>> {
        val r = floatArrayOf(root[0], min(root[1], plantedY(rig, dh, root, legs)), root[2])
        val world = LinkedHashMap<String, FloatArray>(12)
        world["hips"] = dh
        for ((side, tgt, _, _, maxD) in legs) {
            world.putAll(solveLeg(rig, side, dh, r, tgt, maxD))
        }
        return r to Canonical.worldToPose(world)
    }

    private fun standArm(ctx: ClipContext): ArmArgs = ArmArgs(
        swing = 0f,
        out = (6f + 8f * max(0f, slider(ctx, "weight"))) * DEGF,
        bend = 16f * DEGF,
        shrug = 0f
    )

    private fun mirrored(base: ClipDef, newName: String): ClipDef = object : ClipDef {
        override val name = newName
        override val loop = true
        override val duration = base.duration
        private fun shift(ctx: ClipContext) = 0.5f * base.timing(ctx).duration
        override fun timing(ctx: ClipContext): ClipTiming {
            val tm = base.timing(ctx)
            val v = tm.velocity
            return tm.copy(velocity = floatArrayOf(-v[0], v[1], v[2]))
        }

        override fun contacts(t: Float, ctx: ClipContext): Contacts {
            val c = base.contacts(t + shift(ctx), ctx)
            return Contacts(c.right, c.left)
        }

        override fun sample(t: Float, ctx: ClipContext): Pose =
            Canonical.mirrorPose(base.sample(t + shift(ctx), ctx))
    }

    private fun reversed(base: ClipDef, newName: String): ClipDef = object : ClipDef {
        override val name = newName
        override val loop = true
        override val duration = base.duration
        override fun timing(ctx: ClipContext): ClipTiming {
            val tm = base.timing(ctx)
            return tm.copy(speed = -tm.speed, velocity = floatArrayOf(0f, 0f, -tm.speed))
        }

        override fun contacts(t: Float, ctx: ClipContext): Contacts {
            val tm = base.timing(ctx)
            val ph = phaseOf(t, tm.duration)
            return Contacts(if (ph < tm.beta) 1 else 0, if (wrap01(ph + 0.5f) < tm.beta) 1 else 0)
        }

        override fun sample(t: Float, ctx: ClipContext): Pose {
            val tm = base.timing(ctx)
            return base.sample(tm.beta * tm.duration - t, ctx)
        }
    }

    private val walkBackBase = locomotion(
        LocoConfig(
            name = "walk_back", froude = 0.0885f, strideK = 1.05f, reach = 0.995f,
            beta = 0.64f, betaSlope = 0.05f, betaMin = 0.58f, betaMax = 0.68f, maxStance = 0.9f,
            narrow = 0.45f, zOffset = -0.05f,
            heelLift = 0.7f, toeOff = 22f * DEGF, rollEnd = 0.45f, dorsi = 5f * DEGF,
            clearance = 0.085f, liftSkew = -0.5f, swingTangent = 0.5f, bindEarlySwing = 0.35f,
            bob = 0.03f, bobHighInStance = true, sway = 0.025f,
            yaw = 4f * DEGF, roll = 3f * DEGF, lean = 3f * DEGF, counterYaw = 1.5f,
            armSwing = 12f * DEGF, armLag = 0.04f, armOut = 8f * DEGF, elbow = 18f * DEGF, elbowSwing = 10f * DEGF, shoulder = 2f * DEGF
        )
    )
    private val walkBack = reversed(walkBackBase, "walk_back")

    // ---- Strafe ----

    private data class SidestepConfig(
        val name: String, val period: Float, val cadenceExp: Float, val beta: Float,
        val gap: Float, val gapSpeed: Float, val minGap: Float, val strideK: Float, val reach: Float,
        val zOffset: Float, val clearance: Float, val liftSkew: Float, val swingTangent: Float,
        val push: Float, val dorsi: Float, val bob: Float, val sway: Float,
        val roll: Float, val lean: Float, val sideLean: Float,
        val armSwing: Float, val armOut: Float, val elbow: Float
    )

    private fun sidestep(p: SidestepConfig): ClipDef {
        fun timingFor(ctx: ClipContext): ClipTiming {
            val s = ctx.speedScale
            val old = max(0f, slider(ctx, "age"))
            val rig = ctx.rig
            val tDur = (p.period * sqrt((ctx.hipHeight / NEUTRAL_HIP_HEIGHT).toDouble()).toFloat() * (1f + 0.08f * old)) /
                s.pow(p.cadenceExp)
            val restGap = rig.heads.getValue("leftToes")[0] - rig.heads.getValue("rightToes")[0]
            val gap = p.gap * restGap * (1f + p.gapSpeed * (s - 1f))
            val stride = min(
                p.strideK * ctx.legLength * s.pow(1f - p.cadenceExp) * (1f - 0.15f * old),
                2f * (gap - p.minGap * rig.hipWidth)
            )
            return ClipTiming(duration = tDur, speed = 0f, stride = stride, beta = p.beta, gap = gap, velocity = floatArrayOf(stride / tDur, 0f, 0f))
        }

        fun footTarget(ctx: ClipContext, tm: ClipTiming, side: String, ph: Float): FootTarget {
            val h = ctx.rig.heads
            val l = ctx.legLength
            val sLen = tm.stride
            val b = tm.beta
            val xc = (if (side == "left") 0.5f else -0.5f) * tm.gap
            val toes = h.getValue("${side}Toes")
            val x: Float
            var y = toes[1]
            val pitch: Float
            var toePitch = 0f
            val contact: Int
            if (ph < b) {
                val s = ph / b
                contact = 1
                x = xc + b * sLen * (0.5f - s)
                pitch = p.push * smooth((s - 0.7f) / 0.3f)
            } else {
                val u = (ph - b) / (1f - b)
                val u2 = u * u
                val u3 = u2 * u
                contact = 0
                val x0 = xc - 0.5f * b * sLen
                val x1 = xc + 0.5f * b * sLen
                val m = -p.swingTangent * (1f - b) * sLen
                x = (2f * u3 - 3f * u2 + 1f) * x0 + (u3 - 2f * u2 + u) * m +
                    (-2f * u3 + 3f * u2) * x1 + (u3 - u2) * m
                y += p.clearance * l * sin((PI * (u + p.liftSkew * u * (1f - u))).toDouble()).toFloat()
                val sSin = sin((PI * u).toDouble()).toFloat()
                pitch = p.push * (1f - smooth(u / 0.3f)) - p.dorsi * sSin * sSin
                toePitch = pitch * smooth(u / 0.3f)
            }
            return FootTarget(toes = floatArrayOf(x, y, toes[2] + p.zOffset * l), pitch = pitch, toePitch = toePitch, contact = contact)
        }

        fun legsAt(ctx: ClipContext, tm: ClipTiming, phase: Float): List<LegRequest> =
            SIDES.mapIndexed { i, side ->
                val tgt = footTarget(ctx, tm, side, wrap01(phase + 0.5f * i))
                LegRequest(side, tgt, tgt.contact, false, maxReach(ctx.rig, side, p.reach))
            }

        fun swayFit(ctx: ClipContext, tm: ClipTiming): (Float) -> Float {
            val n = 120
            val kMax = 3
            val a = FloatArray(kMax + 1)
            val b = FloatArray(kMax + 1)
            for (i in 0 until n) {
                val ph = i.toFloat() / n
                val legs = legsAt(ctx, tm, ph)
                val m = 0.5f * (legs[0].tgt.toes!![0] + legs[1].tgt.toes!![0])
                for (k in 1..kMax) {
                    a[k] += (2f / n) * m * cos(TAU * k * ph)
                    b[k] += (2f / n) * m * sin(TAU * k * ph)
                }
            }
            return { ph ->
                var x = 0f
                for (k in 1..kMax) x += a[k] * cos(TAU * k * ph) + b[k] * sin(TAU * k * ph)
                p.sway * x
            }
        }

        fun frame(ctx: ClipContext, tm: ClipTiming, sway: (Float) -> Float, phase: Float): PelvisFrame {
            val st = TAU * (phase - tm.beta * 0.5f)
            val roll = p.roll * cos(st)
            val dh = qMul(rz(roll), rx(p.lean * 0.4f))
            return PelvisFrame(phase, 0f, roll, p.lean, dh, sway(phase), cos(2f * st), legsAt(ctx, tm, phase))
        }

        data class StepPrep(val tm: ClipTiming, val sway: (Float) -> Float, val pelvis: PelvisCurve)

        fun prep(ctx: ClipContext): StepPrep {
            val key = "step:${p.name}:${ctx.speedScale}"
            return ctx.cache.getOrPut(key) {
                val tm = timingFor(ctx)
                val sway = swayFit(ctx, tm)
                val pelvis = fitPelvis(ctx.rig, 240, { ph -> frame(ctx, tm, sway, ph) }, p.bob * ctx.legLength, true)
                StepPrep(tm, sway, pelvis)
            } as StepPrep
        }

        fun armParams(ctx: ClipContext, tm: ClipTiming, ph: Float, i: Int): ArmArgs {
            val lift = if (ph >= tm.beta) sin((PI * (ph - tm.beta) / (1f - tm.beta)).toDouble()).toFloat() else 0f
            val base = standArm(ctx)
            return ArmArgs(
                swing = p.armSwing * cos(TAU * ph),
                out = base.out + p.armOut * lift * (if (i == 0) 1f else 0.6f),
                bend = p.elbow + 8f * DEGF * lift,
                shrug = 1.5f * DEGF * lift,
                wrist = 0f
            )
        }

        return object : ClipDef {
            override val name = p.name
            override val loop = true
            override val duration = p.period
            override fun timing(ctx: ClipContext): ClipTiming = prep(ctx).tm
            override fun contacts(t: Float, ctx: ClipContext): Contacts {
                val tm = prep(ctx).tm
                val ph = phaseOf(t, tm.duration)
                return Contacts(if (ph < tm.beta) 1 else 0, if (wrap01(ph + 0.5f) < tm.beta) 1 else 0)
            }

            override fun sample(t: Float, ctx: ClipContext): Pose {
                val pr = prep(ctx)
                val ph = phaseOf(t, pr.tm.duration)
                val fr = frame(ctx, pr.tm, pr.sway, ph)
                val (root, legJoints) = placeLegs(ctx.rig, fr, pr.pelvis)
                val up = torso(fr.dh, roll = -0.8f * fr.roll + p.sideLean, pitch = p.lean * 0.6f, headWorld = rx(0.25f * p.lean))
                val arms = bothArms(ctx.rig, armParams(ctx, pr.tm, ph, 0), armParams(ctx, pr.tm, wrap01(ph + 0.5f), 1))
                return Pose(joints = legJoints + up + arms, root = root)
            }
        }
    }

    private val strafeLeft = sidestep(
        SidestepConfig(
            name = "strafe_left", period = 0.9f, cadenceExp = 0.5f, beta = 0.6f,
            gap = 0.95f, gapSpeed = 0.25f, minGap = 0.7f, strideK = 0.5f, reach = 0.995f,
            zOffset = -0.01f, clearance = 0.06f, liftSkew = 0.3f, swingTangent = 0.5f,
            push = 10f * DEGF, dorsi = 5f * DEGF, bob = 0.02f, sway = 0.5f,
            roll = 2.5f * DEGF, lean = 3f * DEGF, sideLean = -2f * DEGF,
            armSwing = 4f * DEGF, armOut = 7f * DEGF, elbow = 20f * DEGF
        )
    )
    private val strafeRight = mirrored(strafeLeft, "strafe_right")

    // ---- Idle variants ----

    private data class IdleVarPose(
        val yaw: Float = 0f,
        val roll: Float = 0f,
        val shift: Float = 0f,
        val torsoYaw: Float = 0f,
        val torsoRoll: Float = 0f,
        val torsoPitch: Float = 0f,
        val torsoBreath: Float = 0f,
        val head: FloatArray,
        val leftArm: ArmArgs,
        val rightArm: ArmArgs
    )

    private fun idleVariant(name: String, period: Float, poseFn: (Float, ClipContext) -> IdleVarPose): ClipDef {
        fun timingFor(ctx: ClipContext) =
            ClipTiming(duration = period / ctx.speedScale, speed = 0f, stride = 0f, velocity = floatArrayOf(0f, 0f, 0f))

        return object : ClipDef {
            override val name = name
            override val loop = true
            override val duration = period
            override fun timing(ctx: ClipContext): ClipTiming = timingFor(ctx)
            override fun contacts(t: Float, ctx: ClipContext): Contacts = Contacts(1, 1)
            override fun sample(t: Float, ctx: ClipContext): Pose {
                val ph = phaseOf(t, timingFor(ctx).duration)
                val p = poseFn(ph, ctx)
                val rig = ctx.rig
                val dh = qMul(ry(p.yaw), rz(p.roll))
                val legs = restLegs(rig)
                val rootX = p.shift * ctx.legLength
                val py = softMin0(plantedY(rig, dh, floatArrayOf(rootX, 0f, 0f), legs)) - 1e-4f
                val (root, legJoints) = solveLegs(rig, dh, floatArrayOf(rootX, py, 0f), legs)
                val up = torso(dh, yaw = p.torsoYaw, roll = p.torsoRoll, pitch = p.torsoPitch, breath = p.torsoBreath, headWorld = p.head)
                return Pose(joints = legJoints + up + bothArms(rig, p.leftArm, p.rightArm), root = root)
            }
        }
    }

    private val idleLook = idleVariant("idle_look", 10f) { ph, ctx ->
        val s = ph * 10f
        val breath = sin(TAU * 3f * ph)
        val shift = bump(s, 5.1f, 9.3f, 1.0f) - bump(s, 0.7f, 4.8f, 1.0f)
        val gL = bump(s, 1.5f, 3.9f, 0.55f)
        val gR = bump(s, 6.0f, 8.4f, 0.6f)
        val look = 38f * DEGF * gL - 32f * DEGF * gR
        val base = standArm(ctx)
        val roll = 4f * DEGF * shift
        fun arm(i: Int, off: Float) = base.copy(
            swing = base.swing + 1.5f * DEGF * sin(TAU * ph + off),
            bend = base.bend + 2f * DEGF * breath,
            out = base.out + 2f * DEGF * max(0f, if (i != 0) shift else -shift),
            shrug = base.shrug + 0.8f * DEGF * breath
        )
        IdleVarPose(
            yaw = 0.06f * look, roll = roll, shift = 0.035f * shift,
            torsoYaw = 0.2f * look, torsoRoll = -1.3f * roll, torsoBreath = 1.2f * DEGF * breath,
            head = qMul(ry(look), qMul(rz(-3f * DEGF * gR + 2f * DEGF * gL), rx(2f * DEGF))),
            leftArm = arm(0, 0.4f), rightArm = arm(1, 1.9f)
        )
    }

    private val idleBreathe = idleVariant("idle_breathe", 8f) { ph, ctx ->
        val b = 0.5f - 0.5f * cos(TAU * 2f * ph)
        val w = sin(TAU * ph)
        val base = standArm(ctx)
        fun arm(off: Float) = base.copy(
            swing = base.swing + 3.5f * DEGF * sin(TAU * ph + off),
            out = base.out + 2.5f * DEGF * b,
            bend = base.bend + 5f * DEGF * b,
            shrug = base.shrug + 3.5f * DEGF * b,
            protract = base.protract - 1.5f * DEGF * b
        )
        IdleVarPose(
            yaw = 1f * DEGF * sin(TAU * ph + 1f), roll = 1.5f * DEGF * w, shift = 0.01f * w,
            torsoRoll = -1.8f * DEGF * w, torsoBreath = 3.2f * DEGF * (2f * b - 1f), torsoPitch = -1f * DEGF * b,
            head = qMul(ry(2f * DEGF * sin(TAU * ph + 2.1f)), rx(2f * DEGF - 2f * DEGF * b)),
            leftArm = arm(0.4f), rightArm = arm(1.9f)
        )
    }

    private val idleFidget = idleVariant("idle_fidget", 9f) { ph, ctx ->
        val s = ph * 9f
        val breath = sin(TAU * 2f * ph)
        val w = sin(TAU * ph)
        val k = clamp((s - 0.6f) / 2.2f, 0f, 1f)
        val roll = sin((PI * k).toDouble()).toFloat()
        val wa = bump(s, 3.2f, 7.4f, 0.9f)
        val look = bump(s, 3.9f, 6.8f, 0.5f)
        val base = standArm(ctx)
        val sh = 7f * DEGF * roll * roll
        val pr = 4f * DEGF * sin(TAU * k)
        val left = base.copy(
            shrug = base.shrug + sh, protract = base.protract + pr,
            swing = base.swing - 25f * DEGF * wa + 1.5f * DEGF * sin(TAU * ph + 0.4f),
            bend = base.bend + 75f * DEGF * wa + 2f * DEGF * breath,
            twist = 75f * DEGF * wa,
            out = base.out - 3f * DEGF * wa,
            wrist = -12f * DEGF * wa
        )
        val right = base.copy(
            shrug = base.shrug + sh, protract = base.protract + pr,
            swing = base.swing + 1.5f * DEGF * sin(TAU * ph + 1.9f),
            bend = base.bend + 2f * DEGF * breath
        )
        IdleVarPose(
            yaw = 1.5f * DEGF * look, roll = 2f * DEGF * w, shift = 0.015f * w,
            torsoYaw = 6f * DEGF * look, torsoRoll = -2.6f * DEGF * w, torsoBreath = 1.2f * DEGF * breath, torsoPitch = 4f * DEGF * look,
            head = qMul(ry(4f * DEGF * look), rx(2f * DEGF + 30f * DEGF * look)),
            leftArm = left, rightArm = right
        )
    }

    // ---- Jump / Fall / Land ----

    private object JUMP {
        const val hold = 0.10f
        const val crouch = 0.45f
        const val push = 0.25f
        const val recover = 0.55f
        const val settle = 0.12f
        const val depth = 0.28f
        const val height = 0.30f
        const val absorb = 0.20f
        val takeoffPitch = 40f * DEGF
        val landPitch = 22f * DEGF
        const val landReach = 0.98f
        const val heelRise = 0.12f
        const val heelDown = 0.07f
        const val hipBack = 0.35f
        val lean = 40f * DEGF
        val toLean = 10f * DEGF
        val apexLean = 4f * DEGF
        val tdLean = 8f * DEGF
        val landLean = 28f * DEGF
        const val tuck = 0.12f
        const val tuckFwd = 0.03f
        const val fallPeriod = 1.2f
    }

    private fun pitchToReach(rig: RigGeometry, side: String, dh: FloatArray, root: FloatArray, toes: FloatArray, maxD: Float): Float {
        val hip0 = hipPos(rig, side, dh, floatArrayOf(root[0], 0f, root[2]))
        fun ok(p: Float) = reachY(hip0, ankleFor(rig, side, toes, p), maxD) >= root[1]
        if (ok(0f)) return 0f
        var lo = 0f
        var hi = 60f * DEGF
        if (!ok(hi)) return hi
        repeat(40) {
            val m = 0.5f * (lo + hi)
            if (ok(m)) hi = m else lo = m
        }
        return hi
    }

    private data class JumpPlan(
        val ts: Float, val h: Float, val dC: Float, val dA: Float,
        val v0: Float, val vLand: Float, val tf: Float, val yTo: Float, val yLand: Float,
        val t1: Float, val t2: Float, val t3: Float, val t4: Float, val t5: Float, val t6: Float, val tTotal: Float, val tApex: Float,
        val relTo: Map<String, FloatArray>, val relLand: Map<String, FloatArray>,
        val push: List<HKey>,
        val lean: (Float) -> Float, val z: (Float) -> Float,
        val swing: (Float) -> Float, val bend: (Float) -> Float, val out: (Float) -> Float, val shrug: (Float) -> Float
    )

    private fun jumpPlan(ctx: ClipContext): JumpPlan {
        val key = "jump:${ctx.speedScale}"
        return ctx.cache.getOrPut(key) {
            val rig = ctx.rig
            val l = ctx.legLength
            val s = ctx.speedScale
            val old = max(0f, slider(ctx, "age"))
            val heavy = max(0f, slider(ctx, "weight"))
            val ts = sqrt((l / NEUTRAL_LEG).toDouble()).toFloat() * (1f + 0.15f * old)
            val h = JUMP.height * l * (0.75f + 0.25f * s) * (1f - 0.35f * old) * (1f - 0.2f * heavy)
            val dC = JUMP.depth * l * (1f - 0.25f * old)
            val dA = JUMP.absorb * l
            fun reachAll(ln: Float, pitch: Float, f: Float): Float {
                val dh = rx(0.45f * ln)
                return SIDES.minOf { side ->
                    reachY(hipPos(rig, side, dh, floatArrayOf(0f, 0f, 0f)), ankleFor(rig, side, rig.heads.getValue("${side}Toes"), pitch), maxReach(rig, side, f))
                }
            }
            val yTo = reachAll(JUMP.toLean, JUMP.takeoffPitch, 1f)
            val yLand = reachAll(JUMP.tdLean, JUMP.landPitch, JUMP.landReach)
            val v0 = sqrt((2f * G * h).toDouble()).toFloat()
            val vLand = sqrt((v0 * v0 + 2f * G * (yTo - yLand)).toDouble()).toFloat()
            val tf = (v0 + vLand) / G
            val t1 = JUMP.hold * ts
            val t2 = t1 + JUMP.crouch * ts
            val t3 = t2 + JUMP.push * ts
            val t4 = t3 + tf
            val t5 = t4 + (2f * (yLand + dA)) / vLand
            val t6 = t5 + JUMP.recover * ts
            val tTotal = t6 + JUMP.settle * ts
            val tApex = t3 + v0 / G
            fun rel(pitch: Float, y: Float) = SIDES.associateWith { side ->
                vSub(ankleFor(rig, side, rig.heads.getValue("${side}Toes"), pitch), floatArrayOf(0f, y, 0f))
            }
            val degScale = DEGF
            JumpPlan(
                ts, h, dC, dA, v0, vLand, tf, yTo, yLand,
                t1, t2, t3, t4, t5, t6, tTotal, tApex,
                rel(JUMP.takeoffPitch, yTo), rel(JUMP.landPitch, yLand),
                monotone(listOf(HKey(t2, -dC, 0f), HKey(t3, yTo, v0))),
                curve(0f to 0f, t1 to 0f, t2 to JUMP.lean, t3 to JUMP.toLean, tApex to JUMP.apexLean, t4 to JUMP.tdLean, t5 to JUMP.landLean, t6 to 2f * degScale, tTotal to 0f),
                curve(0f to 0f, t1 to 0f, t2 to -JUMP.hipBack * dC, t3 to 0f, t4 to 0f, t5 to -JUMP.hipBack * dA, t6 to 0f, tTotal to 0f),
                curve(0f to 0f, t1 to 0f, t2 to 50f * degScale, t3 to -85f * degScale, tApex to -78f * degScale, t4 to -55f * degScale, t5 to -28f * degScale, t6 to -4f * degScale, tTotal to 0f),
                curve(0f to 16f * degScale, t1 to 16f * degScale, t2 to 22f * degScale, t3 to 12f * degScale, tApex to 35f * degScale, t4 to 25f * degScale, t5 to 30f * degScale, t6 to 18f * degScale, tTotal to 16f * degScale),
                curve(0f to 0f, t1 to 0f, t2 to 6f * degScale, t3 to 20f * degScale, tApex to 25f * degScale, t4 to 20f * degScale, t5 to 16f * degScale, t6 to 3f * degScale, tTotal to 0f),
                curve(0f to 0f, t1 to 0f, t2 to -2f * degScale, t3 to 8f * degScale, tApex to 5f * degScale, t4 to 2f * degScale, t5 to -2f * degScale, tTotal to 0f)
            )
        } as JumpPlan
    }

    private fun jumpY(p: JumpPlan, t: Float): Float = when {
        t <= p.t1 -> 0f
        t <= p.t2 -> -p.dC * smooth((t - p.t1) / (p.t2 - p.t1))
        t <= p.t3 -> hermite(p.push, t)
        t <= p.t4 -> { val u = t - p.t3; p.yTo + p.v0 * u - 0.5f * G * u * u }
        t <= p.t5 -> { val x = (t - p.t4) / (p.t5 - p.t4); p.yLand - (p.yLand + p.dA) * (2f * x - x * x) }
        t <= p.t6 -> -p.dA * (1f - smooth((t - p.t5) / (p.t6 - p.t5)))
        else -> 0f
    }

    private fun jumpSample(ctx: ClipContext, tIn: Float, wob: Float? = null): Pose {
        val p = jumpPlan(ctx)
        val rig = ctx.rig
        val l = ctx.legLength
        val t = clamp(tIn, 0f, p.tTotal)
        val lean = p.lean(t)
        val dh = rx(0.45f * lean)
        val root = floatArrayOf(0f, jumpY(p, t), p.z(t))
        val air = t > p.t3 && t < p.t4
        val legs = SIDES.mapIndexed { i, side ->
            val toes = rig.heads.getValue("${side}Toes")
            val maxD = maxReach(rig, side, 1f)
            if (!air) {
                val auth = if (t <= p.t3) JUMP.takeoffPitch * smooth((t - (p.t3 - JUMP.heelRise * p.ts)) / (JUMP.heelRise * p.ts))
                else JUMP.landPitch * (1f - smooth((t - p.t4) / (JUMP.heelDown * p.ts)))
                val pitch = max(auth, pitchToReach(rig, side, dh, root, toes, maxD))
                LegRequest(side, FootTarget(toes = toes, pitch = pitch, toePitch = 0f, contact = 1), 1, false, maxD)
            } else {
                val u = (t - p.t3) / p.tf
                val k = smooth(u)
                val sn = sin((PI * u).toDouble()).toFloat()
                val a = p.relTo.getValue(side)
                val b = p.relLand.getValue(side)
                val kick = if (wob == null) 0f else (if (i != 0) -1f else 1f) * 0.04f * l * sin(TAU * wob)
                val ankle = floatArrayOf(
                    a[0] + (b[0] - a[0]) * k,
                    root[1] + a[1] + (b[1] - a[1]) * k + JUMP.tuck * l * sn * sn,
                    root[2] + a[2] + (b[2] - a[2]) * k + JUMP.tuckFwd * l * sn + kick
                )
                val pitch = JUMP.takeoffPitch + (JUMP.landPitch - JUMP.takeoffPitch) * k
                LegRequest(side, FootTarget(ankle = ankle, pitch = pitch, toePitch = 0.4f * pitch * sn, contact = 0), 0, false, maxD)
            }
        }
        val (r, legJoints) = solveLegs(rig, dh, root, legs)
        val up = torso(dh, pitch = 0.55f * lean, headWorld = rx(0.3f * lean + 2f * DEGF))
        val base = standArm(ctx)
        fun arm(i: Int): ArmArgs {
            val f = if (wob == null) 0f else sin(TAU * wob + if (i != 0) PI.toFloat() else 0f)
            return base.copy(
                swing = base.swing + p.swing(t) + 8f * DEGF * f,
                out = base.out + p.out(t) + 5f * DEGF * f,
                bend = base.bend + p.bend(t) - 16f * DEGF,
                shrug = base.shrug + p.shrug(t)
            )
        }
        return Pose(joints = legJoints + up + bothArms(rig, arm(0), arm(1)), root = r)
    }

    private fun jumpContacts(p: JumpPlan, tIn: Float): Contacts {
        val t = clamp(tIn, 0f, p.tTotal)
        val c = if (t <= p.t3 || t >= p.t4) 1 else 0
        return Contacts(c, c)
    }

    private val jump: ClipDef = object : ClipDef {
        override val name = "jump"
        override val loop = false
        override val duration = 2.07f
        override val next = "idle"
        override fun timing(ctx: ClipContext): ClipTiming {
            val p = jumpPlan(ctx)
            return ClipTiming(
                duration = p.tTotal, speed = 0f, stride = 0f, velocity = floatArrayOf(0f, 0f, 0f), height = p.h,
                events = ClipEvents(p.t3, p.tApex, p.t4, p.t6)
            )
        }

        override fun contacts(t: Float, ctx: ClipContext) = jumpContacts(jumpPlan(ctx), t)
        override fun sample(t: Float, ctx: ClipContext) = jumpSample(ctx, t)
    }

    private val fall: ClipDef = object : ClipDef {
        override val name = "fall"
        override val loop = true
        override val duration = JUMP.fallPeriod
        override fun timing(ctx: ClipContext) =
            ClipTiming(duration = JUMP.fallPeriod / ctx.speedScale, speed = 0f, stride = 0f, velocity = floatArrayOf(0f, 0f, 0f))

        override fun contacts(t: Float, ctx: ClipContext) = Contacts(0, 0)
        override fun sample(t: Float, ctx: ClipContext): Pose {
            val p = jumpPlan(ctx)
            return jumpSample(ctx, p.tApex, phaseOf(t, JUMP.fallPeriod / ctx.speedScale))
        }
    }

    private val land: ClipDef = object : ClipDef {
        override val name = "land"
        override val loop = false
        override val duration = 1.06f
        override val next = "idle"
        override fun timing(ctx: ClipContext): ClipTiming {
            val p = jumpPlan(ctx)
            return ClipTiming(
                duration = p.tTotal - p.tApex, speed = 0f, stride = 0f, velocity = floatArrayOf(0f, 0f, 0f),
                events = ClipEvents(touchdown = p.t4 - p.tApex, settled = p.t6 - p.tApex)
            )
        }

        override fun contacts(t: Float, ctx: ClipContext): Contacts {
            val p = jumpPlan(ctx)
            return jumpContacts(p, p.tApex + clamp(t, 0f, p.tTotal - p.tApex))
        }

        override fun sample(t: Float, ctx: ClipContext): Pose {
            val p = jumpPlan(ctx)
            return jumpSample(ctx, p.tApex + clamp(t, 0f, p.tTotal - p.tApex))
        }
    }

    // ---- Curated Editorial Fashion Poses ----

    private val poseLookbook = idleVariant("pose_lookbook", 7f) { ph, ctx ->
        val b = sin(TAU * 2f * ph)
        val sway = sin(TAU * ph)
        val base = standArm(ctx)
        IdleVarPose(
            yaw = 14f * DEGF + 1.5f * DEGF * sway,
            roll = 4.5f * DEGF,
            shift = 0.042f,
            torsoYaw = -10f * DEGF,
            torsoRoll = -5.5f * DEGF,
            torsoPitch = -1.5f * DEGF,
            torsoBreath = 1.6f * DEGF * b,
            head = qMul(ry(-8f * DEGF + 2.5f * DEGF * sway), qMul(rz(-2f * DEGF), rx(1f * DEGF))),
            leftArm = base.copy(swing = 4f * DEGF, out = base.out + 3f * DEGF, bend = 26f * DEGF + 2f * DEGF * b, shrug = -1f * DEGF),
            rightArm = base.copy(swing = -8f * DEGF, out = base.out + 22f * DEGF, bend = 68f * DEGF + 1.5f * DEGF * b, wrist = -12f * DEGF, twist = -25f * DEGF)
        )
    }

    private val poseContrapposto = idleVariant("pose_contrapposto", 8f) { ph, ctx ->
        val b = sin(TAU * 2f * ph)
        val s = sin(TAU * ph)
        val base = standArm(ctx)
        IdleVarPose(
            yaw = -16f * DEGF + 1.2f * DEGF * s,
            roll = -5.8f * DEGF,
            shift = -0.048f,
            torsoYaw = 11f * DEGF,
            torsoRoll = 6.5f * DEGF,
            torsoPitch = -2f * DEGF,
            torsoBreath = 1.5f * DEGF * b,
            head = qMul(ry(10f * DEGF + 2f * DEGF * s), qMul(rz(2.5f * DEGF), rx(2f * DEGF))),
            leftArm = base.copy(swing = -6f * DEGF, out = base.out + 8f * DEGF, bend = 36f * DEGF + 2f * DEGF * b, twist = 12f * DEGF),
            rightArm = base.copy(swing = 5f * DEGF, out = base.out + 4f * DEGF, bend = 18f * DEGF + 1.5f * DEGF * b)
        )
    }

    private val posePowerStance = idleVariant("pose_power_stance", 6.5f) { ph, ctx ->
        val b = sin(TAU * 2f * ph)
        val base = standArm(ctx)
        IdleVarPose(
            yaw = 4f * DEGF,
            roll = 0.8f * DEGF * sin(TAU * ph),
            shift = 0.008f * sin(TAU * ph),
            torsoYaw = -3f * DEGF,
            torsoPitch = -3f * DEGF,
            torsoBreath = 1.8f * DEGF * b,
            head = qMul(ry(-2f * DEGF), rx(-2.5f * DEGF)),
            leftArm = base.copy(swing = 6f * DEGF, out = base.out + 24f * DEGF, bend = 74f * DEGF, twist = 38f * DEGF, wrist = -14f * DEGF, shrug = -1f * DEGF),
            rightArm = base.copy(swing = 6f * DEGF, out = base.out + 24f * DEGF, bend = 74f * DEGF, twist = 38f * DEGF, wrist = -14f * DEGF, shrug = -1f * DEGF)
        )
    }

    private val poseHandsHips = idleVariant("pose_hands_hips", 7.5f) { ph, ctx ->
        val b = sin(TAU * 2f * ph)
        val base = standArm(ctx)
        IdleVarPose(
            yaw = 10f * DEGF,
            roll = 3.6f * DEGF,
            shift = 0.032f,
            torsoYaw = -8f * DEGF,
            torsoRoll = -4.2f * DEGF,
            torsoPitch = -1.5f * DEGF,
            torsoBreath = 1.6f * DEGF * b,
            head = qMul(ry(-6f * DEGF + 2f * DEGF * sin(TAU * ph)), rx(1.5f * DEGF)),
            leftArm = base.copy(swing = -4f * DEGF, out = base.out + 28f * DEGF, bend = 82f * DEGF, twist = 46f * DEGF, wrist = -16f * DEGF),
            rightArm = base.copy(swing = -4f * DEGF, out = base.out + 28f * DEGF, bend = 82f * DEGF, twist = 46f * DEGF, wrist = -16f * DEGF)
        )
    }

    private val poseCasualLean = idleVariant("pose_casual_lean", 8f) { ph, ctx ->
        val b = sin(TAU * 2f * ph)
        val s = sin(TAU * ph)
        val base = standArm(ctx)
        IdleVarPose(
            yaw = -12f * DEGF,
            roll = 3f * DEGF,
            shift = 0.028f + 0.008f * s,
            torsoYaw = 9f * DEGF,
            torsoRoll = -4f * DEGF,
            torsoPitch = 2.5f * DEGF,
            torsoBreath = 1.4f * DEGF * b,
            head = qMul(ry(12f * DEGF), qMul(rz(-3f * DEGF), rx(1f * DEGF))),
            leftArm = base.copy(swing = 8f * DEGF, out = base.out + 6f * DEGF, bend = 48f * DEGF + 2f * DEGF * b, protract = 3f * DEGF),
            rightArm = base.copy(swing = -10f * DEGF, out = base.out + 3f * DEGF, bend = 22f * DEGF)
        )
    }

    private val poseTurnLook = idleVariant("pose_turn_look", 8.5f) { ph, ctx ->
        val b = sin(TAU * 2f * ph)
        val s = sin(TAU * ph)
        val base = standArm(ctx)
        IdleVarPose(
            yaw = -24f * DEGF + 2f * DEGF * s,
            roll = -3f * DEGF,
            shift = -0.025f,
            torsoYaw = 18f * DEGF,
            torsoRoll = 3.2f * DEGF,
            torsoPitch = -1f * DEGF,
            torsoBreath = 1.4f * DEGF * b,
            head = qMul(ry(34f * DEGF + 3f * DEGF * s), qMul(rz(-2f * DEGF), rx(0.5f * DEGF))),
            leftArm = base.copy(swing = 5f * DEGF, out = base.out + 5f * DEGF, bend = 24f * DEGF),
            rightArm = base.copy(swing = -8f * DEGF, out = base.out + 10f * DEGF, bend = 34f * DEGF + 2f * DEGF * b)
        )
    }

    val CLIPS: Map<String, ClipDef> = linkedMapOf(
        "idle" to idle,
        "pose_lookbook" to poseLookbook,
        "pose_contrapposto" to poseContrapposto,
        "pose_power_stance" to posePowerStance,
        "pose_hands_hips" to poseHandsHips,
        "pose_casual_lean" to poseCasualLean,
        "pose_turn_look" to poseTurnLook,
        "walk" to walk,
        "run" to run,
        "idle_look" to idleLook,
        "idle_breathe" to idleBreathe,
        "idle_fidget" to idleFidget,
        "walk_back" to walkBack,
        "strafe_left" to strafeLeft,
        "strafe_right" to strafeRight,
        "jump" to jump,
        "fall" to fall,
        "land" to land
    )

    val FASHION_POSES: List<String> = listOf(
        "pose_lookbook",
        "pose_contrapposto",
        "pose_power_stance",
        "pose_hands_hips",
        "pose_casual_lean",
        "pose_turn_look"
    )
}
