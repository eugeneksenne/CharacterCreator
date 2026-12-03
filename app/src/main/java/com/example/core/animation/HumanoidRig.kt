package com.example.core.animation

import com.example.core.character.CharacterModel
import com.example.core.character.JointsSidecar
import com.example.core.gltf.GlbMeshData
import com.example.core.gltf.GlbPrimitiveData
import com.example.core.gltf.GlbSceneData
import com.example.core.math.QMath
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class RigNode(
    val name: String,
    var parent: RigNode? = null,
    val children: MutableList<RigNode> = ArrayList(),
    val localPos: FloatArray = floatArrayOf(0f, 0f, 0f),
    val localRot: FloatArray = floatArrayOf(0f, 0f, 0f, 1f),
    val localScale: FloatArray = floatArrayOf(1f, 1f, 1f)
) {
    val localMatrix = QMath.mat4Identity()
    val worldMatrix = QMath.mat4Identity()

    fun updateWorldMatrices(parentWorld: FloatArray? = null) {
        QMath.mat4FromTrs(localPos, localRot, localScale, localMatrix)
        if (parentWorld != null) {
            QMath.mat4Mul(parentWorld, localMatrix, worldMatrix)
        } else {
            localMatrix.copyInto(worldMatrix)
        }
        for (c in children) {
            c.updateWorldMatrices(worldMatrix)
        }
    }

    fun worldPosition(): FloatArray = floatArrayOf(worldMatrix[12], worldMatrix[13], worldMatrix[14])

    fun worldQuaternion(): FloatArray = QMath.mat4GetRotation(worldMatrix)
}

class SkeletonInstance(
    val root: RigNode,
    val armature: RigNode,
    val bones: List<RigNode>,
    val boneInverses: Array<FloatArray>
) {
    val boneNames: List<String> = bones.map { it.name }
    val byName: Map<String, Int> = buildMap {
        bones.forEachIndexed { idx, b ->
            putIfAbsent(b.name, idx)
            putIfAbsent(CharacterModel.sanitizeNodeName(b.name), idx)
        }
    }
    val boneWorldMatrices: FloatArray = FloatArray(bones.size * 16)
    val skinMatrices: FloatArray = FloatArray(bones.size * 16)

    private data class RestSnap(
        val restPos: Array<FloatArray>,
        val world: Array<FloatArray>,
        val worldInv: Array<FloatArray>,
        val origInv: Array<FloatArray>,
        val toParent: Array<FloatArray>,
        val parentIndices: IntArray
    )

    private var restSnap: RestSnap? = null

    private fun ensureRestSnap(): RestSnap {
        restSnap?.let { return it }
        root.updateWorldMatrices()
        val rootInv = QMath.mat4Invert(root.worldMatrix)
        val idxByNode = HashMap<RigNode, Int>()
        bones.forEachIndexed { i, b -> idxByNode[b] = i }

        val restPos = Array(bones.size) { i -> bones[i].localPos.copyOf() }
        val world = Array(bones.size) { i -> QMath.mat4Mul(rootInv, bones[i].worldMatrix) }
        val worldInv = Array(bones.size) { i -> QMath.mat4Invert(world[i]) }
        val origInv = Array(bones.size) { i -> boneInverses[i].copyOf() }
        val parentIdx = IntArray(bones.size) { i -> bones[i].parent?.let { idxByNode[it] } ?: -1 }
        val toParent = Array(bones.size) { i ->
            val p = bones[i].parent
            if (p == null) {
                QMath.mat4Identity()
            } else {
                val rel = QMath.mat4Mul(rootInv, p.worldMatrix)
                rel[12] = 0f; rel[13] = 0f; rel[14] = 0f
                QMath.mat4Invert(rel)
            }
        }
        return RestSnap(restPos, world, worldInv, origInv, toParent, parentIdx).also { restSnap = it }
    }

    fun snapshotRestNow() {
        ensureRestSnap()
    }

    fun applySkeleton(joints: JointsSidecar?, values: Map<String, Float>): Set<String> {
        if (joints == null || joints.morphs.isEmpty()) return emptySet()
        val snap = ensureRestSnap()
        val delta = Array(bones.size) { floatArrayOf(0f, 0f, 0f) }
        val missing = LinkedHashSet<String>()

        for ((morph, w) in CharacterModel.sliderInfluences(values)) {
            if (w == 0f) continue
            val offs = joints.morphs[morph] ?: continue
            for ((name, d) in offs) {
                val i = byName[name] ?: byName[CharacterModel.sanitizeNodeName(name)]
                if (i == null) {
                    missing.add(name)
                    continue
                }
                delta[i][0] += w * d[0]
                delta[i][1] += w * d[1]
                delta[i][2] += w * d[2]
            }
        }

        for (i in bones.indices) {
            val pi = snap.parentIndices[i]
            val dx = delta[i][0] - if (pi >= 0) delta[pi][0] else 0f
            val dy = delta[i][1] - if (pi >= 0) delta[pi][1] else 0f
            val dz = delta[i][2] - if (pi >= 0) delta[pi][2] else 0f
            val tp = snap.toParent[i]
            val lx = tp[0] * dx + tp[4] * dy + tp[8] * dz
            val ly = tp[1] * dx + tp[5] * dy + tp[9] * dz
            val lz = tp[2] * dx + tp[6] * dy + tp[10] * dz
            bones[i].localPos[0] = snap.restPos[i][0] + lx
            bones[i].localPos[1] = snap.restPos[i][1] + ly
            bones[i].localPos[2] = snap.restPos[i][2] + lz
        }

        root.updateWorldMatrices()
        val tr = FloatArray(16)
        val tmp = FloatArray(16)
        val tmp2 = FloatArray(16)
        for (i in bones.indices) {
            val d = delta[i]
            QMath.mat4Translation(-d[0], -d[1], -d[2], tr)
            QMath.mat4Mul(snap.worldInv[i], tr, tmp)
            QMath.mat4Mul(tmp, snap.world[i], tmp2)
            QMath.mat4Mul(tmp2, snap.origInv[i], boneInverses[i])
        }
        return missing
    }

    fun updateSkinMatrices(meshWorldInverse: FloatArray? = null) {
        root.updateWorldMatrices()
        val m = FloatArray(16)
        for (i in bones.indices) {
            bones[i].worldMatrix.copyInto(boneWorldMatrices, i * 16)
            QMath.mat4Mul(bones[i].worldMatrix, boneInverses[i], m)
            if (meshWorldInverse != null) {
                val res = FloatArray(16)
                QMath.mat4Mul(meshWorldInverse, m, res)
                res.copyInto(skinMatrices, i * 16)
            } else {
                m.copyInto(skinMatrices, i * 16)
            }
        }
    }

    companion object {
        fun fromGlbScene(scene: GlbSceneData): SkeletonInstance {
            val skin = scene.skins.firstOrNull() ?: throw IllegalArgumentException("No skin in GLB")
            val nodeMap = HashMap<Int, RigNode>()
            for (n in scene.nodes) {
                nodeMap[n.index] = RigNode(
                    name = n.name,
                    localPos = n.translation.copyOf(),
                    localRot = n.rotation.copyOf(),
                    localScale = n.scale.copyOf()
                )
            }
            for (n in scene.nodes) {
                val parent = nodeMap.getValue(n.index)
                for (c in n.children) {
                    val child = nodeMap[c] ?: continue
                    child.parent = parent
                    parent.children.add(child)
                }
            }
            val root = RigNode("SceneRoot")
            for (rIdx in scene.rootNodes) {
                val r = nodeMap[rIdx] ?: continue
                r.parent = root
                root.children.add(r)
            }
            val bones = skin.joints.map { nodeMap.getValue(it) }
            val armature = bones.firstOrNull()?.parent ?: root
            val inverses = Array(bones.size) { j ->
                skin.inverseBindMatrices.copyOfRange(j * 16, (j + 1) * 16)
            }
            root.updateWorldMatrices()
            return SkeletonInstance(root, armature, bones, inverses)
        }

        fun remapSkinIndices(
            prim: GlbPrimitiveData,
            srcSkinJointNodeIndices: IntArray,
            srcNodes: List<com.example.core.gltf.GlbNodeData>,
            targetSkeleton: SkeletonInstance
        ): Pair<IntArray?, List<String>> {
            val srcIndices = prim.skinIndices ?: return null to emptyList()
            val map = IntArray(srcSkinJointNodeIndices.size) { -1 }
            val missing = ArrayList<String>()
            for (i in srcSkinJointNodeIndices.indices) {
                val jName = srcNodes.getOrNull(srcSkinJointNodeIndices[i])?.name ?: ""
                val mapped = targetSkeleton.byName[jName]
                    ?: targetSkeleton.byName[CharacterModel.sanitizeNodeName(jName)]
                if (mapped == null) {
                    missing.add(jName)
                } else {
                    map[i] = mapped
                }
            }
            if (missing.isNotEmpty()) return null to missing
            val out = IntArray(srcIndices.size) { k ->
                val raw = srcIndices[k]
                if (raw in map.indices) map[raw] else 0
            }
            return out to emptyList()
        }
    }
}

class HumanoidBinder(
    val skeleton: SkeletonInstance,
    val map: Map<String, String> = Rig.MPFB_GAME_ENGINE
) : HumanoidTarget {

    val bones: Map<String, RigNode>
    val missing: List<String>
    private val chains: Map<String, List<RigNode>>
    val restLocal: Map<String, FloatArray>
    private val restWorld: Map<String, FloatArray>
    private val restQ: Map<RigNode, FloatArray>
    private val fold: Map<String, List<String>>
    private val rootBasePos: FloatArray = skeleton.root.localPos.copyOf()

    init {
        val byName = HashMap<String, RigNode>()
        fun addNode(o: RigNode) {
            byName.putIfAbsent(o.name, o)
            byName.putIfAbsent(CharacterModel.sanitizeNodeName(o.name), o)
        }
        skeleton.bones.forEach(::addNode)
        val stack = ArrayDeque(skeleton.root.children)
        while (stack.isNotEmpty()) {
            val o = stack.removeLast()
            addNode(o)
            stack.addAll(o.children)
        }

        val bMap = LinkedHashMap<String, RigNode>()
        val miss = ArrayList<String>()
        for (j in Canonical.JOINT_NAMES) {
            val bName = map[j]
            val node = bName?.let { byName[it] ?: byName[CharacterModel.sanitizeNodeName(it)] }
            if (node != null) bMap[j] = node else miss.add(j)
        }
        bones = bMap
        missing = miss

        val rq = LinkedHashMap<RigNode, FloatArray>()
        val ch = LinkedHashMap<String, List<RigNode>>()
        for ((j, b) in bones) {
            val chain = ArrayList<RigNode>()
            var o: RigNode? = b
            while (o != null && o !== skeleton.root) {
                chain.add(0, o)
                o = o.parent
            }
            for (n in chain) rq.putIfAbsent(n, n.localRot.copyOf())
            ch[j] = chain
        }
        restQ = rq
        chains = ch

        val rl = LinkedHashMap<String, FloatArray>()
        val rw = LinkedHashMap<String, FloatArray>()
        for ((j, chain) in chains) {
            var w = QMath.qIdentity()
            for (n in chain) w = QMath.qMul(w, restQ.getValue(n))
            rl[j] = restQ.getValue(bones.getValue(j))
            rw[j] = QMath.qNormalize(w)
        }
        restLocal = rl
        restWorld = rw

        val has: (String) -> Boolean = { it in bones }
        val fl = LinkedHashMap<String, List<String>>()
        for (jDef in Canonical.JOINTS) {
            val j = jDef.first
            if (!has(j)) continue
            val pp = Canonical.presentParent(j, has)
            val path = ArrayList<String>()
            path.add(j)
            var p = Canonical.PARENT[j]
            while (p != null && p != pp) {
                path.add(0, p)
                p = Canonical.PARENT[p]
            }
            fl[j] = path
        }
        fold = fl
    }

    private fun effectiveDelta(j: String, joints: Map<String, FloatArray>): FloatArray? {
        var q: FloatArray? = null
        for (n in fold.getValue(j)) {
            val d = joints[n]
            if (d != null) q = if (q != null) QMath.qMul(q, d) else d
        }
        return q
    }

    override fun applyPose(pose: Pose) {
        for ((j, bone) in bones) {
            val d = effectiveDelta(j, pose.joints)
            val q = if (d != null) {
                QMath.qNormalize(QMath.qToLocal(restLocal.getValue(j), restWorld.getValue(j), d))
            } else {
                restLocal.getValue(j)
            }
            q.copyInto(bone.localRot)
        }
    }

    override fun resetPose() {
        for ((j, bone) in bones) {
            restLocal.getValue(j).copyInto(bone.localRot)
        }
    }

    override fun writeRootOffset(offset: FloatArray) {
        skeleton.root.localPos[0] = rootBasePos[0] + offset[0]
        skeleton.root.localPos[1] = rootBasePos[1] + offset[1]
        skeleton.root.localPos[2] = rootBasePos[2] + offset[2]
    }

    fun restHeads(): Map<String, FloatArray> {
        val memo = HashMap<RigNode, Pair<FloatArray, FloatArray>>()
        fun eval(chain: List<RigNode>, k: Int): Pair<FloatArray, FloatArray> {
            val o = chain[k]
            memo[o]?.let { return it }
            val (pp, pw) = if (k > 0) eval(chain, k - 1) else floatArrayOf(0f, 0f, 0f) to QMath.qIdentity()
            val pos = QMath.vAdd(pp, QMath.qRotate(pw, o.localPos))
            val rot = QMath.qMul(pw, restQ.getValue(o))
            return (pos to rot).also { memo[o] = it }
        }
        val heads = LinkedHashMap<String, FloatArray>()
        for ((j, chain) in chains) {
            heads[j] = eval(chain, chain.size - 1).first
        }
        return heads
    }

    override fun measureRestGeometry(): RigGeometry = Rig.restGeometry(restHeads())

    fun rootOffset(): FloatArray = floatArrayOf(
        skeleton.root.localPos[0] - rootBasePos[0],
        skeleton.root.localPos[1] - rootBasePos[1],
        skeleton.root.localPos[2] - rootBasePos[2]
    )
}

data class HairCapsuleDef(
    val boneA: String,
    val boneB: String,
    val frac: Float,
    val maxR: Float,
    val clearsGarment: Boolean
)

class HairCollider(
    private val skeleton: SkeletonInstance,
    private val prim: GlbPrimitiveData,
    private val bindMatrix: FloatArray = QMath.mat4Identity()
) {
    companion object {
        const val HAIR_COLLIDE_FROM = 0.05f
        const val CLEAR_GAP = 0.006f
        const val CLEAR_MAX_R = 0.2f
        const val CLEAR_HALF_WIDTH = 0.1f
        const val CLEAR_FROM = 0.0f
        const val CLEAR_TO = 0.05f

        val CAPSULES = listOf(
            HairCapsuleDef("neck_01", "head", 0.90f, 0.088f, false),
            HairCapsuleDef("spine_03", "neck_01", 0.85f, 0.115f, true),
            HairCapsuleDef("clavicle_l", "upperarm_l", 0.90f, 0.068f, false),
            HairCapsuleDef("clavicle_r", "upperarm_r", 0.90f, 0.068f, false),
            HairCapsuleDef("upperarm_l", "lowerarm_l", 0.45f, 0.062f, false),
            HairCapsuleDef("upperarm_r", "lowerarm_r", 0.45f, 0.062f, false)
        )
    }

    private val idx: List<Pair<Int, Int>> = CAPSULES.map { c ->
        (skeleton.byName[c.boneA] ?: -1) to (skeleton.byName[c.boneB] ?: -1)
    }
    val ok: Boolean = prim.ccHair != null && idx.all { (a, b) -> a >= 0 && b >= 0 }
    private val verts: IntArray = if (ok && prim.ccHair != null) {
        (0 until prim.ccHair.size).filter { prim.ccHair[it] > HAIR_COLLIDE_FROM }.toIntArray()
    } else IntArray(0)

    val weightedVertices: Int get() = verts.size
    val radii = FloatArray(CAPSULES.size)
    var cleared = false
        private set
    val capA = Array(CAPSULES.size) { FloatArray(3) }
    val capB = Array(CAPSULES.size) { FloatArray(3) }
    var collideFrom: Float = HAIR_COLLIDE_FROM
        private set
    var collideTo: Float = HAIR_COLLIDE_FROM + 0.08f
        private set

    private fun restHead(bi: Int): FloatArray {
        val invBind = QMath.mat4Invert(bindMatrix)
        val boneRestWorld = QMath.mat4Invert(skeleton.boneInverses[bi])
        val m = QMath.mat4Mul(invBind, boneRestWorld)
        return floatArrayOf(m[12], m[13], m[14])
    }

    private fun segDist(px: Float, py: Float, pz: Float, a: FloatArray, b: FloatArray): Float {
        val abx = b[0] - a[0]; val aby = b[1] - a[1]; val abz = b[2] - a[2]
        val l2 = max(abx * abx + aby * aby + abz * abz, 1e-12f)
        val t = (((px - a[0]) * abx + (py - a[1]) * aby + (pz - a[2]) * abz) / l2).coerceIn(0f, 1f)
        val dx = px - (a[0] + abx * t)
        val dy = py - (a[1] + aby * t)
        val dz = pz - (a[2] + abz * t)
        return sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat()
    }

    fun calibrate(
        hairMorphedPos: FloatArray,
        garmentMorphedPositions: List<FloatArray>
    ): FloatArray {
        cleared = false
        if (!ok || verts.isEmpty()) {
            radii.fill(0f)
            return radii.copyOf()
        }
        val caps = CAPSULES.mapIndexed { k, c ->
            val a = restHead(idx[k].first)
            val b = restHead(idx[k].second)
            a to QMath.vLerp(a, b, c.frac)
        }
        val best = FloatArray(CAPSULES.size) { Float.POSITIVE_INFINITY }
        for (vi in verts) {
            val x = hairMorphedPos[3 * vi]
            val y = hairMorphedPos[3 * vi + 1]
            val z = hairMorphedPos[3 * vi + 2]
            for (k in caps.indices) {
                val d = segDist(x, y, z, caps[k].first, caps[k].second)
                if (d < best[k]) best[k] = d
            }
        }
        for (k in CAPSULES.indices) {
            val def = CAPSULES[k]
            radii[k] = max(0f, min(def.maxR, 0.96f * best[k]))
            if (def.clearsGarment && garmentMorphedPositions.isNotEmpty()) {
                val (a, b) = caps[k]
                val abx = b[0] - a[0]; val aby = b[1] - a[1]; val abz = b[2] - a[2]
                val l2 = max(abx * abx + aby * aby + abz * abz, 1e-12f)
                var far = 0f
                for (gp in garmentMorphedPositions) {
                    val vCnt = gp.size / 3
                    for (vi in 0 until vCnt) {
                        val vx = gp[3 * vi]; val vy = gp[3 * vi + 1]; val vz = gp[3 * vi + 2]
                        val t = min(1f, ((vx - a[0]) * abx + (vy - a[1]) * aby + (vz - a[2]) * abz) / l2)
                        if (t <= 0f) continue
                        val cx = a[0] + abx * t; val cy = a[1] + aby * t; val cz = a[2] + abz * t
                        if (vz > cz - 0.02f || abs(vx - cx) > CLEAR_HALF_WIDTH) continue
                        val dx = vx - cx; val dy = vy - cy; val dz = vz - cz
                        val d = sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat()
                        if (d > far) far = d
                    }
                }
                val r = min(CLEAR_MAX_R, far + CLEAR_GAP)
                if (far > 0f && r > radii[k]) {
                    radii[k] = r
                    cleared = true
                }
            }
        }
        return radii.copyOf()
    }

    fun update(meshWorldInverse: FloatArray = QMath.mat4Identity()) {
        if (!ok) return
        collideFrom = if (cleared) CLEAR_FROM else HAIR_COLLIDE_FROM
        collideTo = if (cleared) CLEAR_TO else HAIR_COLLIDE_FROM + 0.08f
        for (k in CAPSULES.indices) {
            val (ia, ib) = idx[k]
            val pa = QMath.mat4TransformPoint(meshWorldInverse, skeleton.bones[ia].worldPosition())
            val pb = QMath.mat4TransformPoint(meshWorldInverse, skeleton.bones[ib].worldPosition())
            pa.copyInto(capA[k])
            QMath.vLerp(pa, pb, CAPSULES[k].frac).copyInto(capB[k])
        }
    }
}
