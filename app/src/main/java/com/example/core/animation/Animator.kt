package com.example.core.animation

import com.example.core.math.QMath.qIdentity
import com.example.core.math.QMath.qSlerp
import com.example.core.math.QMath.vLerp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

interface HumanoidTarget {
    fun measureRestGeometry(): RigGeometry
    fun applyPose(pose: Pose)
    fun resetPose()
    fun writeRootOffset(offset: FloatArray)
}

data class AnimatorState(
    val clip: String?,
    val time: Float,
    val phase: Float,
    val speedScale: Float,
    val paused: Boolean,
    val fading: Boolean,
    val oneShot: Boolean,
    val next: String?,
    val rootSpeed: Float,
    val rootVelocity: FloatArray,
    val stride: Float,
    val duration: Float
)

data class LayerWeightInfo(val clip: String?, val weight: Float, val target: Float)

class Animator(
    private val humanoid: HumanoidTarget,
    private val clips: Map<String, ClipDef> = Clips.CLIPS,
    private val getBody: () -> Map<String, Float> = { emptyMap() }
) {
    companion object {
        const val SPEED_MIN = 0.25f
        const val SPEED_MAX = 2.0f
        const val MAX_DT = 0.1f
        private val FEET = listOf("leftFoot", "rightFoot", "leftToes", "rightToes")

        private fun wrap01(p: Float): Float = p - floor(p.toDouble()).toFloat()

        fun blendPoses(items: List<Pair<Pose, Float>>): Pose {
            var accJoints: MutableMap<String, FloatArray>? = null
            var accRoot: FloatArray? = null
            var wTotal = 0f
            for ((pose, w) in items) {
                if (w <= 0f) continue
                wTotal += w
                if (accJoints == null || accRoot == null) {
                    accJoints = LinkedHashMap(pose.joints.size)
                    for ((k, v) in pose.joints) accJoints[k] = v.copyOf()
                    accRoot = pose.root.copyOf()
                    continue
                }
                val t = w / wTotal
                val keys = accJoints.keys + pose.joints.keys
                for (k in keys) {
                    val a = accJoints[k] ?: qIdentity()
                    val b = pose.joints[k] ?: qIdentity()
                    accJoints[k] = qSlerp(a, b, t)
                }
                accRoot = vLerp(accRoot, pose.root, t)
            }
            return Pose(joints = accJoints ?: emptyMap(), root = accRoot ?: floatArrayOf(0f, 0f, 0f))
        }

        fun groundLift(heads: Map<String, FloatArray>, pose: Pose): Float {
            val pMap = Canonical.fkPositions(heads, pose)
            var lift = 0f
            for (j in FEET) {
                val p = pMap[j]
                val h = heads[j]
                if (p != null && h != null) lift = max(lift, h[1] - p[1])
            }
            return lift
        }
    }

    private data class Layer(
        val name: String?,
        var phase: Float = 0f,
        var w: Float = 0f,
        var target: Float = 1f,
        var rate: Float = Float.POSITIVE_INFINITY,
        var elapsed: Float = 0f,
        var offset: Float = 0f,
        var then: String? = null,
        var once: Boolean = false,
        var fadeOut: Float = 0f
    )

    lateinit var rig: RigGeometry
        private set
    lateinit var ctx: ClipContext
        private set
    private var speedScale: Float = 1f
    private var paused: Boolean = false
    private var disposed: Boolean = false
    private val timings = HashMap<String, ClipTiming>()
    private val layers = ArrayList<Layer>()
    private var locoPhase: Float = 0f
    private var lastPose: Pose? = null

    init {
        rebuild()
    }

    private fun isLoop(name: String?): Boolean = name != null && clips[name]?.loop != false

    private fun velocityOf(name: String?): FloatArray {
        val tm = if (name != null) timings[name] else null
        return tm?.velocity ?: floatArrayOf(0f, 0f, tm?.speed ?: 0f)
    }

    private fun isLoco(name: String?): Boolean {
        if (!isLoop(name)) return false
        val v = velocityOf(name)
        return hypot(hypot(v[0].toDouble(), v[1].toDouble()), v[2].toDouble()) > 0.0
    }

    private fun durationOf(name: String?): Float {
        if (name == null) return 1f
        return max(1e-3f, timings[name]?.duration ?: clips[name]?.duration ?: 1f)
    }

    private fun phaseOf(l: Layer): Float =
        if (isLoco(l.name)) wrap01(locoPhase + l.offset) else l.phase

    private fun cosDir(a: String?, b: String?): Float {
        val u = velocityOf(a)
        val v = velocityOf(b)
        val nu = hypot(hypot(u[0].toDouble(), u[1].toDouble()), u[2].toDouble())
        val nv = hypot(hypot(v[0].toDouble(), v[1].toDouble()), v[2].toDouble())
        val n = nu * nv
        return if (n > 0.0) ((u[0] * v[0] + u[1] * v[1] + u[2] * v[2]) / n).toFloat() else 1f
    }

    private fun matchOffset(name: String): Float {
        val vis = layers.filter { isLoco(it.name) && it.w > 0f }.sortedByDescending { it.w }
        if (vis.isEmpty()) return 0f
        val same = vis.firstOrNull { cosDir(it.name, name) > 0.9f }
        if (same != null) return same.offset
        val ref = Canonical.fkPositions(rig.heads, currentPose())
        val n = 48
        val tDur = durationOf(name)
        var best = 0f
        var bestD = Float.POSITIVE_INFINITY
        val clip = clips.getValue(name)
        for (i in 0 until n) {
            val pMap = Canonical.fkPositions(rig.heads, clip.sample(wrap01(locoPhase + i.toFloat() / n) * tDur, ctx))
            var d = 0f
            for (j in FEET) {
                val pj = pMap[j] ?: continue
                val rj = ref[j] ?: continue
                val dx = pj[0] - rj[0]; val dy = pj[1] - rj[1]; val dz = pj[2] - rj[2]
                d += dx * dx + dy * dy + dz * dz
            }
            if (d < bestD - 1e-12f) {
                bestD = d
                best = i.toFloat() / n
            }
        }
        return best
    }

    private fun mainLayer(): Layer? = layers.firstOrNull { it.target == 1f }

    private fun timeLeft(l: Layer): Float =
        if (isLoop(l.name)) durationOf(l.name) - l.elapsed else (1f - l.phase) * durationOf(l.name)

    private fun rebuild() {
        rig = humanoid.measureRestGeometry()
        ctx = Clips.makeContext(rig, speedScale, getBody())
        timings.clear()
        for ((n, c) in clips) timings[n] = c.timing(ctx)
    }

    private fun toRestNow() {
        layers.clear()
        lastPose = null
        humanoid.resetPose()
        humanoid.writeRootOffset(floatArrayOf(0f, 0f, 0f))
    }

    private fun settle() {
        for (l in layers) l.w = l.target
        layers.removeAll { it.w <= 0f }
    }

    private fun setTargets(name: String?, fade: Float, then: String? = null, once: Boolean = false, fadeOut: Float? = null) {
        val rate = if (fade > 0f) 1f / fade else Float.POSITIVE_INFINITY
        for (l in layers) {
            l.target = 0f
            l.rate = rate
        }
        val oneShot = name != null && !isLoop(name)
        val isOnce = once && !oneShot && name != null
        var l = if (oneShot || isOnce) null else layers.firstOrNull { it.name == name }
        if (l == null) {
            l = Layer(name = name, phase = 0f, w = 0f, target = 1f, rate = rate)
            if (layers.isEmpty()) layers.add(Layer(name = null, w = 1f, target = 0f, rate = rate))
            if (isLoco(name) && layers.none { isLoco(it.name) && it.w > 0f }) {
                locoPhase = 0f
            } else if (isLoco(name)) {
                l.offset = matchOffset(name!!)
            }
            layers.add(l)
        }
        l.target = 1f
        l.rate = rate
        l.once = isOnce
        l.then = when {
            oneShot -> then ?: clips[name]?.next ?: if ("idle" in clips) "idle" else null
            isOnce -> then ?: if ("idle" in clips) "idle" else null
            else -> null
        }
        if (l.then == name && !oneShot) l.then = null
        l.fadeOut = fadeOut ?: if (name != null) min(0.3f, 0.25f * durationOf(name)) else 0f
        if (!(fade > 0f) || paused) settle()
    }

    private fun autoNext() {
        val m = mainLayer() ?: return
        val next = m.then ?: return
        if (m.name == null || timeLeft(m) > m.fadeOut + 1e-6f) return
        m.then = null
        if (next in clips) setTargets(next, m.fadeOut)
    }

    private fun advance(dt: Float) {
        for (l in layers) {
            if (l.w == l.target) continue
            val step = dt * l.rate
            l.w = if (l.w < l.target) min(l.target, l.w + step) else max(l.target, l.w - step)
        }
        layers.removeAll { it.w <= 0f && it.target <= 0f }
        var wr = 0f
        var ww = 0f
        for (l in layers) {
            val nm = l.name ?: continue
            l.elapsed += dt
            val d = durationOf(nm)
            when {
                isLoco(nm) -> { wr += l.w / d; ww += l.w }
                isLoop(nm) -> l.phase = wrap01(l.phase + dt / d)
                else -> l.phase = min(1f, l.phase + dt / d)
            }
        }
        if (ww > 0f) {
            locoPhase = wrap01(locoPhase + dt * wr / ww)
        } else {
            val m = mainLayer()
            if (m != null && isLoco(m.name)) {
                locoPhase = wrap01(locoPhase + dt / durationOf(m.name))
            }
        }
    }

    private fun currentPose(): Pose {
        val items = layers.map { l ->
            val pose = if (l.name == null) Pose() else clips.getValue(l.name).sample(phaseOf(l) * durationOf(l.name), ctx)
            pose to l.w
        }
        val pose = blendPoses(items)
        val lift = groundLift(rig.heads, pose)
        return if (lift > 0f) pose.copy(root = floatArrayOf(pose.root[0], pose.root[1] + lift, pose.root[2])) else pose
    }

    fun play(name: String, fade: Float = 0.3f, then: String? = null, once: Boolean = false, fadeOut: Float? = null) {
        if (disposed || name !in clips) return
        val m = mainLayer()
        if (m != null && m.name == name && !isLoop(name) && m.phase < 1f) return
        if (m != null && m.name == name && isLoop(name) && !once && layers.size == 1) {
            m.then = null
            m.once = false
            return
        }
        setTargets(name, fade, then, once, fadeOut)
    }

    fun stop(fade: Float = 0.3f) {
        if (disposed || layers.isEmpty()) return
        if (!(fade > 0f) || paused) {
            toRestNow()
            return
        }
        setTargets(null, fade)
    }

    fun pause() { paused = true }
    fun resume() { paused = false }

    fun setSpeed(s: Float) {
        speedScale = s.coerceIn(SPEED_MIN, SPEED_MAX)
        ctx = Clips.makeContext(rig, speedScale, getBody())
        timings.clear()
        for ((n, c) in clips) timings[n] = c.timing(ctx)
    }

    fun seek(t: Float) {
        val m = mainLayer() ?: return
        val nm = m.name ?: return
        settle()
        val dur = durationOf(nm)
        val x = t / dur
        val p = if (isLoop(nm)) wrap01(x) else x.coerceIn(0f, 1f)
        if (isLoco(nm)) locoPhase = wrap01(p - m.offset) else m.phase = p
        m.elapsed = p * dur
    }

    fun bodyChanged() {
        if (!disposed) rebuild()
    }

    fun update(dtIn: Float) {
        if (disposed || layers.isEmpty()) return
        val dt = dtIn.coerceIn(0f, MAX_DT)
        if (!paused) {
            advance(dt)
            autoNext()
        }
        if (layers.size == 1 && layers[0].name == null && layers[0].w >= 1f) {
            toRestNow()
            return
        }
        val pose = currentPose()
        humanoid.applyPose(pose)
        humanoid.writeRootOffset(pose.root)
        lastPose = pose
    }

    fun state(): AnimatorState {
        val m = mainLayer()
        val name = m?.name
        var rootSpeed = 0f
        var wSum = 0f
        val rv = floatArrayOf(0f, 0f, 0f)
        for (l in layers) {
            wSum += l.w
            val nm = l.name ?: continue
            rootSpeed += l.w * (timings[nm]?.speed ?: 0f)
            val v = velocityOf(nm)
            rv[0] += l.w * v[0]; rv[1] += l.w * v[1]; rv[2] += l.w * v[2]
        }
        val phase = if (m != null && name != null) phaseOf(m) else 0f
        val dur = if (name != null) durationOf(name) else 0f
        return AnimatorState(
            clip = name,
            time = if (name != null) phase * dur else 0f,
            phase = phase,
            speedScale = speedScale,
            paused = paused,
            fading = layers.size > 1 || layers.any { abs(it.w - it.target) > 1e-6f },
            oneShot = name != null && !isLoop(name),
            next = m?.then,
            rootSpeed = if (wSum > 0f) rootSpeed / wSum else 0f,
            rootVelocity = if (wSum > 0f) floatArrayOf(rv[0] / wSum, rv[1] / wSum, rv[2] / wSum) else floatArrayOf(0f, 0f, 0f),
            stride = if (name != null) timings[name]?.stride ?: 0f else 0f,
            duration = dur
        )
    }

    fun has(name: String): Boolean = name in clips
    fun lastPose(): Pose? = lastPose
    fun weights(): List<LayerWeightInfo> = layers.map { LayerWeightInfo(it.name, it.w, it.target) }
    fun dispose() {
        if (disposed) return
        toRestNow()
        disposed = true
    }
}
