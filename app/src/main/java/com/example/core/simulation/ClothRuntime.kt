package com.example.core.simulation

import com.example.core.animation.SkeletonInstance
import com.example.core.character.BodyCollidersJson
import com.example.core.character.ClothConfig
import com.example.core.gltf.GlbPrimitiveData
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

interface ClothPartHandle {
    val key: String
    val visible: Boolean
    val clothingId: String?
    val layer: Int
    val collidesAsLayer: Boolean
    val clothConfig: ClothConfig?
    val primitive: GlbPrimitiveData
    val currentIndex: IntArray
    val currentInfluences: FloatArray
    val defaultWeights: FloatArray
}

interface BodyLayerHandle {
    val primitive: GlbPrimitiveData
    val layerIndex: IntArray
    val currentInfluences: FloatArray
    val boneNames: List<String>
}

data class ClothProxyOutput(
    val positions: FloatArray,
    val normals: FloatArray
)

data class ClothGarmentStats(
    val id: String,
    val particles: Int,
    val freeParticles: Int,
    val steps: Int,
    val resets: Int,
    val stretchP99: Float?,
    val stretchMax: Float?,
    val penetrations: Int?,
    val penetrationMm: Float?,
    val belowFloor: Int?,
    val layerPoints: Int
)

class ClothRuntime(collidersJson: BodyCollidersJson?) {
    companion object {
        const val HZ = 60
        const val MAX_STEPS = 4
        const val SETTLE = 20
        const val STATS_EVERY = 30
    }

    private class DynState(
        val keys: IntArray,
        val list: IntArray,
        val deltas: Array<FloatArray>,
        val cur: FloatArray,
        val last: FloatArray,
        var on: Boolean = false,
        var baseRef: FloatArray? = null
    )

    private class GarmentState(
        val key: String,
        val handle: ClothPartHandle,
        val model: ClothModelData,
        val sim: ClothSimData,
        val params: ClothParams,
        val reps: IntArray,
        val simOf: IntArray,
        val limit: ByteArray,
        val targets: Array<FloatArray?>,
        val active: IntArray,
        val dyn: DynState?,
        val positions: FloatArray,
        val bindN: FloatArray?,
        val nsign: FloatArray,
        val fix: ClothDrawFix,
        val proxyPositions: FloatArray,
        val proxyNormals: FloatArray,
        val base: FloatArray,
        var lastInfl: FloatArray? = null,
        val restX: FloatArray,
        val skin: FloatArray,
        val skinN: FloatArray,
        val anchor: FloatArray,
        val delta: FloatArray,
        val px: FloatArray,
        val pn: FloatArray,
        val solver: ClothSolver,
        var lastA: FloatArray? = null,
        var lastC: FloatArray? = null,
        var lastL: FloatArray? = null,
        var xOut: FloatArray? = null,
        var aRef: FloatArray? = null,
        var needReset: Boolean = true,
        var layersKey: String = "",
        var layerSet: ClothLayerSet? = null,
        var layerParts: List<Any> = emptyList(),
        var drawnFrame: Int = -1,
        var steps: Int = 0,
        var resets: Int = 0,
        var stretchStats: StretchStats? = null,
        var penStats: PenetrationStats? = null
    )

    private val defs: List<ClothCapsuleDef> = ClothColliders.clothColliderDefs(collidersJson)
    private val caps = FloatArray(defs.size * 7)
    private val garments = LinkedHashMap<ClothPartHandle, GarmentState>()
    private var enabled = true
    private var wind = 0f
    private var simTime = 0f
    private var acc = 0f
    private var frameCount = 0

    fun isEnabled(): Boolean = enabled

    fun setEnabled(on: Boolean) {
        enabled = on
        for (g in garments.values) g.needReset = true
    }

    fun getWind(): Float = wind

    fun setWind(w: Float) {
        wind = w.coerceIn(0f, 1f)
    }

    fun reset() {
        for (g in garments.values) g.needReset = true
        acc = 0f
    }

    fun clear() {
        garments.clear()
        acc = 0f
    }

    fun proxyFor(handle: ClothPartHandle): ClothProxyOutput? {
        if (!enabled || !handle.visible) return null
        val g = garments[handle] ?: return null
        if (g.drawnFrame < 0) return null
        return ClothProxyOutput(g.proxyPositions, g.proxyNormals)
    }

    private fun buildDyn(targets: List<FloatArray>, names: List<String>, len: Int): DynState? {
        val dynKeys = names.indices.filter { k ->
            names[k].startsWith("dyn_") && targets[k].any { it != 0f }
        }.toIntArray()
        if (dynKeys.isEmpty()) return null
        val vCount = len / 3
        val hit = BooleanArray(vCount)
        for (k in dynKeys) {
            val t = targets[k]
            for (v in 0 until vCount) {
                if (t[3 * v] != 0f || t[3 * v + 1] != 0f || t[3 * v + 2] != 0f) hit[v] = true
            }
        }
        val list = (0 until vCount).filter { hit[it] }.toIntArray()
        val deltas = Array(dynKeys.size) { ki ->
            val src = targets[dynKeys[ki]]
            val d = FloatArray(list.size * 3)
            for (i in list.indices) {
                val v = list[i]
                d[3 * i] = src[3 * v]
                d[3 * i + 1] = src[3 * v + 1]
                d[3 * i + 2] = src[3 * v + 2]
            }
            d
        }
        return DynState(
            keys = dynKeys,
            list = list,
            deltas = deltas,
            cur = FloatArray(len),
            last = FloatArray(dynKeys.size)
        )
    }

    private fun dynBase(dyn: DynState?, base: FloatArray, inf: FloatArray): FloatArray {
        if (dyn == null) return base
        if (dyn.baseRef !== base) {
            base.copyInto(dyn.cur)
            dyn.baseRef = base
            dyn.on = false
        }
        var any = false
        var same = dyn.on
        for (j in dyn.keys.indices) {
            val w = inf.getOrElse(dyn.keys[j]) { 0f }
            if (w != 0f) any = true
            if (abs(w - dyn.last[j]) > 1e-7f) same = false
        }
        if (!any && !dyn.on) return base
        if (same) return dyn.cur
        for (i in dyn.list.indices) {
            val o = 3 * dyn.list[i]
            var x = base[o]; var y = base[o + 1]; var z = base[o + 2]
            for (j in dyn.deltas.indices) {
                val w = inf.getOrElse(dyn.keys[j]) { 0f }
                if (w == 0f) continue
                val d = dyn.deltas[j]
                x += w * d[3 * i]; y += w * d[3 * i + 1]; z += w * d[3 * i + 2]
            }
            dyn.cur[o] = x; dyn.cur[o + 1] = y; dyn.cur[o + 2] = z
        }
        for (j in dyn.keys.indices) dyn.last[j] = inf.getOrElse(dyn.keys[j]) { 0f }
        dyn.on = any
        return if (any) dyn.cur else base
    }

    private fun buildGarment(handle: ClothPartHandle): GarmentState {
        val prim = handle.primitive
        val pos = prim.positions.copyOf()
        val pin = prim.clothPin?.copyOf() ?: FloatArray(pos.size / 3) { ClothModel.PIN_FIXED }
        val index = handle.currentIndex
        val model = ClothModel.buildClothModel(pos, index, pin)
        val sim = model.sim
        val n = pos.size / 3
        val targets = Array<FloatArray?>(prim.morphPos.size) { k -> prim.morphPos[k] }
        val dynSet = prim.targetNames.indices.filter { prim.targetNames[it].startsWith("dyn_") }.toSet()
        val active = prim.morphPos.indices.filter { k ->
            k !in dynSet && prim.morphPos[k].any { it != 0f }
        }.toIntArray()
        val dyn = buildDyn(prim.morphPos, prim.targetNames, pos.size)
        val params = ClothSolver.clothParams(handle.clothConfig)
        val reps = IntArray(sim.particles.size) { s -> model.rep[sim.particles[s]] }
        val simOf = IntArray(model.particleCount) { -1 }
        for (s in sim.particles.indices) simOf[sim.particles[s]] = s

        val bindN = prim.normals?.copyOf()
        val px = FloatArray(model.particleCount * 3)
        for (p in 0 until model.particleCount) {
            val v = model.rep[p]
            px[3 * p] = pos[3 * v]; px[3 * p + 1] = pos[3 * v + 1]; px[3 * p + 2] = pos[3 * v + 2]
        }
        val pn = ClothSkin.triNormals(FloatArray(px.size), px, model.tris)
        val nsign = FloatArray(n) { 1f }
        if (bindN != null) {
            for (v in 0 until n) {
                val p = model.vmap[v]
                val dot = pn[3 * p] * bindN[3 * v] + pn[3 * p + 1] * bindN[3 * v + 1] + pn[3 * p + 2] * bindN[3 * v + 2]
                if (dot < 0f) nsign[v] = -1f
            }
        }
        val limit = ClothColliders.limitFlags(defs, params.limit)
        val base = FloatArray(pos.size)
        val restX = FloatArray(sim.count * 3)
        val solver = ClothSolver(sim, restX, params)
        val g = GarmentState(
            key = handle.key,
            handle = handle,
            model = model,
            sim = sim,
            params = params,
            reps = reps,
            simOf = simOf,
            limit = limit,
            targets = targets,
            active = active,
            dyn = dyn,
            positions = pos,
            bindN = bindN,
            nsign = nsign,
            fix = ClothDrawFix(sim, params, limit),
            proxyPositions = FloatArray(pos.size),
            proxyNormals = FloatArray(pos.size),
            base = base,
            restX = restX,
            skin = FloatArray(pos.size),
            skinN = FloatArray(pos.size),
            anchor = FloatArray(sim.count * 3),
            delta = FloatArray(sim.count * 3),
            px = px,
            pn = pn,
            solver = solver
        )
        updateBase(g, force = true)
        return g
    }

    private fun updateBase(g: GarmentState, force: Boolean = false): Boolean {
        val inf = g.handle.currentInfluences
        val prev = g.lastInfl
        var changed = force || prev == null
        if (!changed && prev != null) {
            for (k in g.active) {
                val w = inf.getOrElse(k) { 0f }
                if (abs(w - prev[k]) > 1e-6f) {
                    changed = true
                    break
                }
            }
        }
        if (!changed) return false
        val nl = FloatArray(g.targets.size) { k ->
            if (g.handle.primitive.targetNames.getOrNull(k)?.startsWith("dyn_") == true) 0f
            else inf.getOrElse(k) { 0f }
        }
        g.lastInfl = nl
        val masked = Array<FloatArray?>(g.targets.size) { k -> if (nl[k] != 0f) g.targets[k] else null }
        ClothSkin.morphBase(g.base, g.positions, masked, nl)
        if (g.dyn != null) {
            g.base.copyInto(g.dyn.cur)
            g.dyn.on = false
        }
        for (s in g.reps.indices) {
            val v = g.reps[s]
            g.restX[3 * s] = g.base[3 * v]
            g.restX[3 * s + 1] = g.base[3 * v + 1]
            g.restX[3 * s + 2] = g.base[3 * v + 2]
        }
        g.solver.setRest(g.restX)
        return true
    }

    private fun syncLayers(
        g: GarmentState,
        parts: List<ClothPartHandle>,
        body: BodyLayerHandle?
    ): ClothLayerSet? {
        val myLayer = g.handle.layer
        val useBody = body != null && body.primitive.normals != null &&
            body.primitive.skinIndices != null && body.primitive.skinWeights != null
        val lower = parts.filter { p ->
            p !== g.handle && p.visible && p.layer < myLayer && p.collidesAsLayer &&
                p.primitive.normals != null && p.primitive.skinIndices != null && p.primitive.skinWeights != null
        }.take(ClothLayers.LAYER_PARTS - if (useBody) 1 else 0)

        val key = lower.joinToString(",") { "${it.key}:${it.currentIndex.size}" } +
            if (useBody) "|body:${body!!.layerIndex.size}" else ""
        if (g.layersKey == key) return g.layerSet

        val fb = ArrayList<Float>()
        for (p in 0 until g.model.particleCount) {
            if (g.model.pin[p] < ClothModel.PIN_FIXED) {
                val v = g.model.rep[p]
                fb.add(g.positions[3 * v])
                fb.add(g.positions[3 * v + 1])
                fb.add(g.positions[3 * v + 2])
            }
        }
        val freeBind = fb.toFloatArray()

        val sources = ArrayList<LayerPartSource>(lower.size + if (useBody) 1 else 0)
        val layerRef = ArrayList<Any>(lower.size + if (useBody) 1 else 0)
        for (lp in lower) {
            val p = lp.primitive
            sources.add(
                LayerPartSource(
                    positions = p.positions,
                    normals = p.normals!!,
                    skinIndex = p.skinIndices!!,
                    skinWeight = p.skinWeights!!,
                    targets = p.morphPos.toTypedArray(),
                    list = ClothLayers.selectLayerVertices(p.positions, freeBind)
                )
            )
            layerRef.add(lp)
        }
        if (useBody && body != null) {
            val bp = body.primitive
            val mask = ClothLayers.bodyLayerMask(
                body.layerIndex,
                bp.skinIndices!!,
                bp.skinWeights!!,
                body.boneNames,
                bp.positions.size / 3
            )
            sources.add(
                LayerPartSource(
                    positions = bp.positions,
                    normals = bp.normals!!,
                    skinIndex = bp.skinIndices,
                    skinWeight = bp.skinWeights,
                    targets = bp.morphPos.toTypedArray(),
                    list = ClothLayers.selectLayerVertices(bp.positions, freeBind, mask = mask)
                )
            )
            layerRef.add(body)
        }

        val set = if (sources.isNotEmpty()) ClothLayerSet(sources) else null
        g.layersKey = key
        g.layerSet = set
        g.layerParts = layerRef
        g.lastL = null
        g.needReset = true
        return set
    }

    private fun writeProxy(g: GarmentState, layerArr: FloatArray?) {
        val n = g.positions.size / 3
        val pos = g.proxyPositions
        val nrm = g.proxyNormals
        val model = g.model
        val sim = g.sim
        val xOut = g.xOut
        val aRef = g.aRef
        if (xOut != null && aRef != null) {
            for (q in g.delta.indices) g.delta[q] = xOut[q] + g.anchor[q] - aRef[q]
            g.fix.apply(g.delta, g.anchor, caps, layerArr)
        }
        for (p in 0 until model.particleCount) {
            val s = g.simOf[p]
            val v = model.rep[p]
            val o = 3 * p
            if (xOut != null && s >= 0 && sim.pin[s] < ClothModel.PIN_FIXED) {
                val q = 3 * s
                g.px[o] = g.delta[q]; g.px[o + 1] = g.delta[q + 1]; g.px[o + 2] = g.delta[q + 2]
            } else {
                g.px[o] = g.skin[3 * v]; g.px[o + 1] = g.skin[3 * v + 1]; g.px[o + 2] = g.skin[3 * v + 2]
            }
        }
        ClothSkin.triNormals(g.pn, g.px, model.tris)
        for (v in 0 until n) {
            val p = model.vmap[v]
            val o = 3 * v
            val q = 3 * p
            val w = model.pin[p]
            pos[o] = g.px[q]; pos[o + 1] = g.px[q + 1]; pos[o + 2] = g.px[q + 2]
            if (w >= ClothModel.PIN_FIXED || g.bindN == null) {
                nrm[o] = g.skinN[o]; nrm[o + 1] = g.skinN[o + 1]; nrm[o + 2] = g.skinN[o + 2]
            } else {
                val sg = g.nsign[v] * (1f - w)
                val nx = g.pn[q] * sg + g.skinN[o] * w
                val ny = g.pn[q + 1] * sg + g.skinN[o + 1] * w
                val nz = g.pn[q + 2] * sg + g.skinN[o + 2] * w
                val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat().let { if (it == 0f) 1f else it }
                nrm[o] = nx / l; nrm[o + 1] = ny / l; nrm[o + 2] = nz / l
            }
        }
    }

    fun update(
        dt: Float,
        skeleton: SkeletonInstance,
        parts: List<ClothPartHandle>,
        bodyLayer: BodyLayerHandle?,
        influences: Map<String, Float>,
        rootVelocity: FloatArray
    ) {
        val activeList = ArrayList<GarmentState>()
        val activeHandles = HashSet<ClothPartHandle>()
        for (h in parts) {
            if (h.primitive.clothPin == null) continue
            activeHandles.add(h)
            if (!enabled || !h.visible) {
                garments[h]?.needReset = true
                garments[h]?.drawnFrame = -1
                continue
            }
            val existing = garments[h]
            val g = if (existing == null || existing.handle.currentIndex.size != h.currentIndex.size) {
                buildGarment(h).also { garments[h] = it }
            } else existing
            activeList.add(g)
        }
        garments.keys.retainAll(activeHandles)
        if (activeList.isEmpty()) {
            acc = 0f
            return
        }

        acc += dt.coerceIn(0f, MAX_STEPS.toFloat() / HZ)
        var n = floor((acc * HZ + 1e-6f).toDouble()).toInt()
        if (n > MAX_STEPS) n = MAX_STEPS
        acc = max(0f, acc - n.toFloat() / HZ)
        if (acc >= 1f / HZ) acc %= (1f / HZ)
        simTime += n.toFloat() / HZ

        fun jointPos(name: String): FloatArray? {
            val bi = skeleton.byName[name] ?: return null
            return skeleton.bones[bi].worldPosition()
        }

        ClothColliders.evalColliders(caps, defs, ::jointPos, influences, 1f)
        val lp = jointPos("thigh_l")
        val rp = jointPos("thigh_r")
        val lat = if (lp != null && rp != null) {
            val dx = lp[0] - rp[0]; val dy = lp[1] - rp[1]; val dz = lp[2] - rp[2]
            val l = hypot(hypot(dx.toDouble(), dy.toDouble()), dz.toDouble()).toFloat().let { if (it == 0f) 1f else it }
            floatArrayOf(dx / l, dy / l, dz / l)
        } else floatArrayOf(1f, 0f, 0f)

        val speed = hypot(hypot(rootVelocity[0].toDouble(), rootVelocity[1].toDouble()), rootVelocity[2].toDouble()).toFloat()
        val fwd = if (speed > 1e-9f) {
            floatArrayOf(rootVelocity[0] / speed, rootVelocity[1] / speed, rootVelocity[2] / speed)
        } else floatArrayOf(0f, 0f, 1f)

        frameCount++
        val statsNow = frameCount % STATS_EVERY == 0
        val mats = skeleton.skinMatrices

        val ordered = activeList.sortedBy { it.handle.layer }
        val drawn = HashMap<ClothPartHandle, DrawnLayerMesh>()

        for (g in ordered) {
            updateBase(g)
            val skinnedSrc = dynBase(g.dyn, g.base, g.handle.currentInfluences)
            val prim = g.handle.primitive
            val si = prim.skinIndices!!
            val sw = prim.skinWeights!!
            ClothSkin.skinPositions(g.skin, skinnedSrc, si, sw, mats)
            if (g.bindN != null) ClothSkin.skinNormals(g.skinN, g.bindN, si, sw, mats)
            for (s in g.reps.indices) {
                val v = g.reps[s]
                g.anchor[3 * s] = g.skin[3 * v]
                g.anchor[3 * s + 1] = g.skin[3 * v + 1]
                g.anchor[3 * s + 2] = g.skin[3 * v + 2]
            }
            val wv = ClothWind.windVelocity(wind * g.params.wind, simTime)
            val air = floatArrayOf(wv[0] - speed * fwd[0], wv[1] - speed * fwd[1], wv[2] - speed * fwd[2])
            val lSet = syncLayers(g, parts, bodyLayer)
            val layerArr = lSet?.update(
                matsOf = { mats },
                inflOf = { k ->
                    when (val ref = g.layerParts[k]) {
                        is ClothPartHandle -> ref.currentInfluences
                        is BodyLayerHandle -> ref.currentInfluences
                        else -> FloatArray(0)
                    }
                },
                drawnOf = { k ->
                    when (val ref = g.layerParts[k]) {
                        is ClothPartHandle -> drawn[ref]
                        else -> null
                    }
                }
            )
            val reset = g.needReset
            val job = ClothJob(
                n = if (reset) max(n, 0) else n,
                a0 = if (reset) null else g.lastA,
                a1 = g.anchor,
                c0 = if (reset) null else g.lastC,
                c1 = caps,
                l0 = if (reset) null else g.lastL,
                l1 = layerArr,
                floorY = 0f,
                lateral = lat,
                air = air,
                limit = g.limit,
                reset = reset,
                settle = if (reset) SETTLE else 0
            )
            if (n > 0 || reset) {
                g.xOut = g.solver.advance(job)
                g.aRef = g.anchor.copyOf()
                g.lastA = g.anchor.copyOf()
                g.lastC = caps.copyOf()
                g.lastL = layerArr?.copyOf()
                g.fix.setRef(g.xOut, g.lastC, g.lastL)
                g.steps = g.solver.steps
                g.resets = g.solver.resets
                if (statsNow) {
                    g.stretchStats = g.solver.stretch()
                    g.penStats = g.solver.penetrations(caps, 0f, 0.002f, g.limit)
                }
            }
            g.needReset = false
            writeProxy(g, layerArr)
            g.drawnFrame = frameCount
            drawn[g.handle] = DrawnLayerMesh(g.proxyPositions, g.proxyNormals)
        }
    }

    fun stats(): List<ClothGarmentStats> = garments.values
        .filter { it.drawnFrame >= 0 && it.handle.visible }
        .map { g ->
            ClothGarmentStats(
                id = g.key,
                particles = g.sim.count,
                freeParticles = g.sim.pin.count { it < ClothModel.PIN_FIXED },
                steps = g.steps,
                resets = g.resets,
                stretchP99 = g.stretchStats?.p99,
                stretchMax = g.stretchStats?.max,
                penetrations = g.penStats?.count,
                penetrationMm = g.penStats?.worstMm,
                belowFloor = g.penStats?.belowFloor,
                layerPoints = g.layerSet?.count ?: 0
            )
        }
}
