package com.example.core.animation

import com.example.core.math.QMath.qConj
import com.example.core.math.QMath.qIdentity
import com.example.core.math.QMath.qMul
import com.example.core.math.QMath.qNormalize
import com.example.core.math.QMath.qRotate
import com.example.core.math.QMath.vAdd
import com.example.core.math.QMath.vCross
import com.example.core.math.QMath.vDot
import com.example.core.math.QMath.vLen
import com.example.core.math.QMath.vNorm
import com.example.core.math.QMath.vSub
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class Pose(
    val joints: Map<String, FloatArray> = emptyMap(),
    val root: FloatArray = floatArrayOf(0f, 0f, 0f)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Pose) return false
        if (!root.contentEquals(other.root)) return false
        if (joints.size != other.joints.size) return false
        for ((k, v) in joints) {
            val ov = other.joints[k] ?: return false
            if (!v.contentEquals(ov)) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = root.contentHashCode()
        for ((k, v) in joints) {
            result = 31 * result + k.hashCode()
            result = 31 * result + v.contentHashCode()
        }
        return result
    }
}

data class RigGeometry(
    val heads: Map<String, FloatArray>,
    val dir: Map<String, FloatArray>,
    val len: Map<String, Float>,
    val axes: Map<String, FloatArray>,
    val restBend: Map<String, Float>,
    val legLength: Float,
    val armLength: Float,
    val height: Float,
    val hipHeight: Float,
    val hipWidth: Float
)

object Canonical {
    /**
     * Canonical humanoid joints in topological parent-before-child order.
     * Pair(jointName, parentName).
     */
    val JOINTS: List<Pair<String, String?>> = listOf(
        "hips" to null,
        "spine" to "hips",
        "chest" to "spine",
        "upperChest" to "chest",
        "neck" to "upperChest",
        "head" to "neck",

        "leftShoulder" to "upperChest",
        "leftUpperArm" to "leftShoulder",
        "leftLowerArm" to "leftUpperArm",
        "leftHand" to "leftLowerArm",

        "rightShoulder" to "upperChest",
        "rightUpperArm" to "rightShoulder",
        "rightLowerArm" to "rightUpperArm",
        "rightHand" to "rightLowerArm",

        "leftUpperLeg" to "hips",
        "leftLowerLeg" to "leftUpperLeg",
        "leftFoot" to "leftLowerLeg",
        "leftToes" to "leftFoot",

        "rightUpperLeg" to "hips",
        "rightLowerLeg" to "rightUpperLeg",
        "rightFoot" to "rightLowerLeg",
        "rightToes" to "rightFoot",

        // Left fingers
        "leftThumbMetacarpal" to "leftHand",
        "leftThumbProximal" to "leftThumbMetacarpal",
        "leftThumbDistal" to "leftThumbProximal",
        "leftIndexProximal" to "leftHand",
        "leftIndexIntermediate" to "leftIndexProximal",
        "leftIndexDistal" to "leftIndexIntermediate",
        "leftMiddleProximal" to "leftHand",
        "leftMiddleIntermediate" to "leftMiddleProximal",
        "leftMiddleDistal" to "leftMiddleIntermediate",
        "leftRingProximal" to "leftHand",
        "leftRingIntermediate" to "leftRingProximal",
        "leftRingDistal" to "leftRingIntermediate",
        "leftLittleProximal" to "leftHand",
        "leftLittleIntermediate" to "leftLittleProximal",
        "leftLittleDistal" to "leftLittleIntermediate",

        // Right fingers
        "rightThumbMetacarpal" to "rightHand",
        "rightThumbProximal" to "rightThumbMetacarpal",
        "rightThumbDistal" to "rightThumbProximal",
        "rightIndexProximal" to "rightHand",
        "rightIndexIntermediate" to "rightIndexProximal",
        "rightIndexDistal" to "rightIndexIntermediate",
        "rightMiddleProximal" to "rightHand",
        "rightMiddleIntermediate" to "rightMiddleProximal",
        "rightMiddleDistal" to "rightMiddleIntermediate",
        "rightRingProximal" to "rightHand",
        "rightRingIntermediate" to "rightRingProximal",
        "rightRingDistal" to "rightRingIntermediate",
        "rightLittleProximal" to "rightHand",
        "rightLittleIntermediate" to "rightLittleProximal",
        "rightLittleDistal" to "rightLittleIntermediate"
    )

    val JOINT_NAMES: List<String> = JOINTS.map { it.first }
    val PARENT: Map<String, String?> = JOINTS.associate { it.first to it.second }

    fun presentParent(j: String, has: (String) -> Boolean): String? {
        var p = PARENT[j]
        while (p != null && !has(p)) {
            p = PARENT[p]
        }
        return p
    }

    fun fkPositions(heads: Map<String, FloatArray>, pose: Pose): Map<String, FloatArray> {
        val pos = LinkedHashMap<String, FloatArray>(heads.size)
        val rot = LinkedHashMap<String, FloatArray>(heads.size)
        val has: (String) -> Boolean = { it in heads }
        for ((j, _) in JOINTS) {
            val hj = heads[j] ?: continue
            val p = presentParent(j, has)
            val local = pose.joints[j]
            if (p == null) {
                pos[j] = vAdd(hj, pose.root)
                rot[j] = if (local != null) qNormalize(local) else qIdentity()
            } else {
                val pPos = pos.getValue(p)
                val pRot = rot.getValue(p)
                val rel = vSub(hj, heads.getValue(p))
                pos[j] = vAdd(pPos, qRotate(pRot, rel))
                rot[j] = if (local != null) qNormalize(qMul(pRot, local)) else pRot
            }
        }
        return pos
    }

    fun worldToPose(world: Map<String, FloatArray>): Map<String, FloatArray> {
        val out = LinkedHashMap<String, FloatArray>(world.size)
        val has: (String) -> Boolean = { it in world }
        for ((j, _) in JOINTS) {
            val wj = world[j] ?: continue
            val p = presentParent(j, has)
            out[j] = if (p == null) {
                qNormalize(wj)
            } else {
                qNormalize(qMul(qConj(world.getValue(p)), wj))
            }
        }
        return out
    }

    private fun mirrorJointName(name: String): String = when {
        name.startsWith("left") -> "right" + name.removePrefix("left")
        name.startsWith("right") -> "left" + name.removePrefix("right")
        else -> name
    }

    private fun mirrorQuat(q: FloatArray): FloatArray =
        floatArrayOf(q[0], -q[1], -q[2], q[3])

    fun mirrorPose(pose: Pose): Pose {
        val out = LinkedHashMap<String, FloatArray>(pose.joints.size)
        for ((j, q) in pose.joints) {
            out[mirrorJointName(j)] = mirrorQuat(q)
        }
        return Pose(
            joints = out,
            root = floatArrayOf(-pose.root[0], pose.root[1], pose.root[2])
        )
    }
}

object Rig {
    const val MPFB_ROOT_BONE: String = "Root"

    val MPFB_GAME_ENGINE: Map<String, String> = linkedMapOf(
        "hips" to "pelvis",
        "spine" to "spine_01",
        "chest" to "spine_02",
        "upperChest" to "spine_03",
        "neck" to "neck_01",
        "head" to "head",

        "leftShoulder" to "clavicle_l",
        "leftUpperArm" to "upperarm_l",
        "leftLowerArm" to "lowerarm_l",
        "leftHand" to "hand_l",

        "rightShoulder" to "clavicle_r",
        "rightUpperArm" to "upperarm_r",
        "rightLowerArm" to "lowerarm_r",
        "rightHand" to "hand_r",

        "leftUpperLeg" to "thigh_l",
        "leftLowerLeg" to "calf_l",
        "leftFoot" to "foot_l",
        "leftToes" to "ball_l",

        "rightUpperLeg" to "thigh_r",
        "rightLowerLeg" to "calf_r",
        "rightFoot" to "foot_r",
        "rightToes" to "ball_r",

        "leftThumbMetacarpal" to "thumb_01_l",
        "leftThumbProximal" to "thumb_02_l",
        "leftThumbDistal" to "thumb_03_l",
        "leftIndexProximal" to "index_01_l",
        "leftIndexIntermediate" to "index_02_l",
        "leftIndexDistal" to "index_03_l",
        "leftMiddleProximal" to "middle_01_l",
        "leftMiddleIntermediate" to "middle_02_l",
        "leftMiddleDistal" to "middle_03_l",
        "leftRingProximal" to "ring_01_l",
        "leftRingIntermediate" to "ring_02_l",
        "leftRingDistal" to "ring_03_l",
        "leftLittleProximal" to "pinky_01_l",
        "leftLittleIntermediate" to "pinky_02_l",
        "leftLittleDistal" to "pinky_03_l",

        "rightThumbMetacarpal" to "thumb_01_r",
        "rightThumbProximal" to "thumb_02_r",
        "rightThumbDistal" to "thumb_03_r",
        "rightIndexProximal" to "index_01_r",
        "rightIndexIntermediate" to "index_02_r",
        "rightIndexDistal" to "index_03_r",
        "rightMiddleProximal" to "middle_01_r",
        "rightMiddleIntermediate" to "middle_02_r",
        "rightMiddleDistal" to "middle_03_r",
        "rightRingProximal" to "ring_01_r",
        "rightRingIntermediate" to "ring_02_r",
        "rightRingDistal" to "ring_03_r",
        "rightLittleProximal" to "pinky_01_r",
        "rightLittleIntermediate" to "pinky_02_r",
        "rightLittleDistal" to "pinky_03_r"
    )

    private val PRIMARY_CHILD: List<Pair<String, String>> = listOf(
        "hips" to "spine",
        "spine" to "chest",
        "chest" to "upperChest",
        "upperChest" to "neck",
        "neck" to "head",

        "leftShoulder" to "leftUpperArm",
        "leftUpperArm" to "leftLowerArm",
        "leftLowerArm" to "leftHand",

        "rightShoulder" to "rightUpperArm",
        "rightUpperArm" to "rightLowerArm",
        "rightLowerArm" to "rightHand",

        "leftUpperLeg" to "leftLowerLeg",
        "leftLowerLeg" to "leftFoot",
        "leftFoot" to "leftToes",

        "rightUpperLeg" to "rightLowerLeg",
        "rightLowerLeg" to "rightFoot",
        "rightFoot" to "rightToes"
    )

    fun restGeometry(heads: Map<String, FloatArray>): RigGeometry {
        val dir = LinkedHashMap<String, FloatArray>()
        val len = LinkedHashMap<String, Float>()

        for ((a, b) in PRIMARY_CHILD) {
            val pa = heads[a] ?: continue
            val pb = heads[b] ?: continue
            val diff = vSub(pb, pa)
            val dLen = vLen(diff)
            len[a] = dLen
            dir[a] = if (dLen > 1e-8f) vNorm(diff) else floatArrayOf(0f, -1f, 0f)
        }

        val axes = LinkedHashMap<String, FloatArray>()
        val restBend = LinkedHashMap<String, Float>()
        for (side in listOf("left", "right")) {
            val ua = "${side}UpperArm"
            val la = "${side}LowerArm"
            val u = dir[ua]
            val v = dir[la]
            if (u != null && v != null) {
                val fwd = floatArrayOf(0f, 0f, 1f)
                val fallback = vCross(u, fwd).let { c ->
                    if (vLen(c) > 1e-6f) vNorm(c) else floatArrayOf(1f, 0f, 0f)
                }
                val c = vCross(u, v)
                val cLen = vLen(c)
                if (cLen > 1e-4f) {
                    val ax = vNorm(c)
                    val angle = acos(vDot(u, v).coerceIn(-1f, 1f).toDouble()).toFloat()
                    if (vDot(ax, fallback) >= 0f) {
                        axes[la] = ax
                        restBend[la] = angle
                    } else {
                        axes[la] = floatArrayOf(-ax[0], -ax[1], -ax[2])
                        restBend[la] = -angle
                    }
                } else {
                    axes[la] = fallback
                    restBend[la] = 0f
                }
            }
        }

        val lLeg = (len["leftUpperLeg"] ?: 0.4f) + (len["leftLowerLeg"] ?: 0.4f)
        val rLeg = (len["rightUpperLeg"] ?: 0.4f) + (len["rightLowerLeg"] ?: 0.4f)
        val legLength = 0.5f * (lLeg + rLeg)

        val lArm = (len["leftUpperArm"] ?: 0.25f) + (len["leftLowerArm"] ?: 0.25f)
        val rArm = (len["rightUpperArm"] ?: 0.25f) + (len["rightLowerArm"] ?: 0.25f)
        val armLength = 0.5f * (lArm + rArm)

        val lHip = heads["leftUpperLeg"]
        val rHip = heads["rightUpperLeg"]
        val hipHeight = when {
            lHip != null && rHip != null -> 0.5f * (lHip[1] + rHip[1])
            heads["hips"] != null -> heads.getValue("hips")[1]
            else -> legLength
        }
        val hipWidth = if (lHip != null && rHip != null) vLen(vSub(lHip, rHip)) else 0.20f

        val topY = heads["head"]?.get(1) ?: (hipHeight + 0.65f)
        val floorY = min(heads["leftToes"]?.get(1) ?: 0f, heads["rightToes"]?.get(1) ?: 0f)
        val height = max(0.5f, topY - floorY)

        return RigGeometry(
            heads = heads,
            dir = dir,
            len = len,
            axes = axes,
            restBend = restBend,
            legLength = legLength,
            armLength = armLength,
            height = height,
            hipHeight = hipHeight,
            hipWidth = hipWidth
        )
    }
}

class IdleVariation(
    private val first: Float = 4f,
    private val gapMin: Float = 5f,
    private val gapMax: Float = 12f,
    seed: Int = 1
) {
    companion object {
        private val VARIANTS = listOf("idle_look", "idle_breathe", "idle_fidget")
    }

    private val rng = Random(seed)
    private var timer: Float = first
    private var lastVariant: String? = null

    fun update(dt: Float, animator: Animator): String? {
        val st = animator.state()
        if (st.paused || st.clip != "idle") {
            return null
        }
        timer -= dt
        if (timer > 0f) return null

        val pool = VARIANTS.filter { it != lastVariant && animator.has(it) }
            .ifEmpty { VARIANTS.filter { animator.has(it) } }
        if (pool.isEmpty()) return null

        val pick = pool[rng.nextInt(pool.size)]
        lastVariant = pick
        animator.play(pick, fade = 0.4f, once = true)
        timer = gapMin + rng.nextFloat() * max(0f, gapMax - gapMin)
        return pick
    }
}
