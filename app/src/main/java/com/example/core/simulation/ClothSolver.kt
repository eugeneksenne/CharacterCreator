package com.example.core.simulation

import com.example.core.character.ClothConfig
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class ClothParams(
    val hz: Int = 60,
    val substeps: Int = 8,
    val maxSteps: Int = 4,
    val stretch: Float = 0.95f,
    val compress: Float = 0.55f,
    val bend: Float = 0.35f,
    val bendVertical: Float = 0.6f,
    val damping: Float = 0.12f,
    val gravityScale: Float = 1f,
    val wind: Float = 0.3f,
    val friction: Float = 0.3f,
    val thickness: Float = 0.01f,
    val maxDistance: Float = 0.3f,
    val drag: Float = 0.6f,
    val dragNormal: Float = 3.0f,
    val floorFriction: Float = 0.6f,
    val mirrorGap: Float = 0.003f,
    val teleport: Float = 0.3f,
    val tetherSlack: Float = 0.04f,
    val bendFloor: Float = 3f,
    val limitSlack: Float = 0.02f,
    val limitSlackPinned: Float? = null,
    val limit: String = "arms,hips",
    val layerThickness: Float = 0.012f,
    val layerDepth: Float = 0.04f,
    val layerReach: Float = 0.05f,
    val layerSided: Boolean = true,
    val collide: Boolean = true
)

data class ClothStepInput(
    val anchors: FloatArray,
    val caps: FloatArray,
    val floorY: Float = 0f,
    val lateral: FloatArray = floatArrayOf(1f, 0f, 0f),
    val air: FloatArray = floatArrayOf(0f, 0f, 0f),
    val limit: ByteArray? = null,
    val layer: FloatArray? = null
)

data class ClothJob(
    val n: Int,
    val a0: FloatArray?,
    val a1: FloatArray,
    val c0: FloatArray?,
    val c1: FloatArray,
    val l0: FloatArray? = null,
    val l1: FloatArray? = null,
    val floorY: Float = 0f,
    val lateral: FloatArray = floatArrayOf(1f, 0f, 0f),
    val air: FloatArray = floatArrayOf(0f, 0f, 0f),
    val limit: ByteArray? = null,
    val reset: Boolean = false,
    val settle: Int = 0
)

data class StretchStats(val p50: Float, val p99: Float, val max: Float)
data class PenetrationStats(val count: Int, val worstMm: Float, val belowFloor: Int)

class ClothSolver(
    private val sim: ClothSimData,
    restX: FloatArray,
    initialParams: ClothParams = ClothParams()
) {
    companion object {
        fun limitSlackOf(prm: ClothParams, pin: Float): Float {
            val lp = prm.limitSlackPinned ?: return prm.limitSlack
            return prm.limitSlack + (lp - prm.limitSlack) * pin.coerceIn(0f, 1f)
        }

        fun compliance(s: Float): Double = 10.0.pow(-3.0 - 6.0 * s.coerceIn(0f, 1f))

        fun clothParams(e: ClothConfig?): ClothParams {
            if (e == null) return ClothParams()
            val def = ClothParams()
            return ClothParams(
                stretch = e.stiffness?.stretch ?: def.stretch,
                bend = e.stiffness?.bend ?: def.bend,
                bendVertical = e.bendVertical ?: e.stiffness?.bend ?: def.bendVertical,
                maxDistance = e.maxDistance ?: def.maxDistance,
                damping = e.damping ?: def.damping,
                gravityScale = e.gravityScale ?: def.gravityScale,
                wind = e.wind ?: def.wind,
                friction = e.friction ?: def.friction,
                thickness = e.thickness ?: def.thickness,
                layerThickness = e.layerThickness ?: def.layerThickness,
                limitSlack = e.limitSlack ?: def.limitSlack,
                limitSlackPinned = e.limitSlackPinned,
                limit = e.limit ?: def.limit
            )
        }

        fun hashFloats(a: FloatArray): String {
            var h = 0x811c9dc5.toInt()
            for (f in a) {
                val bits = f.toRawBits()
                for (shift in intArrayOf(0, 8, 16, 24)) {
                    h = (h xor ((bits ushr shift) and 0xFF)) * 0x01000193
                }
            }
            return (h.toLong() and 0xFFFFFFFFL).toString(16).padStart(8, '0')
        }
    }

    var params: ClothParams = initialParams
        private set
    private val n = sim.count
    private val x = FloatArray(n * 3)
    private val v = FloatArray(n * 3)
    private val prev = FloatArray(n * 3)
    private val a0 = FloatArray(n * 3)
    private val a1 = FloatArray(n * 3)
    private val w = FloatArray(n)
    private val maxD = FloatArray(n)
    private val slackI = DoubleArray(n)
    private val nrm = FloatArray(n * 3)
    private val maxC = 10
    private val cand = IntArray(n * maxC)
    private val ncand = IntArray(n)
    private val hit = IntArray(n)
    private val cn = FloatArray(n * 3)
    private val cv = FloatArray(n * 3)
    private val tSrc = IntArray(n) { -1 }
    private val tLen = FloatArray(n)

    private val lp = ClothLayers.LAYER_PARTS
    private val hb = 4096
    private val lc = IntArray(n * lp) { -1 }
    private val lHead = IntArray(hb) { -1 }
    private var lNext = IntArray(0)
    private var l0: FloatArray? = null
    private val lBest = DoubleArray(lp)
    private var nParts = 0

    private lateinit var edgeRest: FloatArray
    private lateinit var bendRest: FloatArray
    private lateinit var mirRest: FloatArray
    private var c0: FloatArray? = null
    private var capsNow = FloatArray(0)
    private var capVel = FloatArray(0)
    private var started = false
    var steps: Int = 0
        private set
    var resets: Int = 0
        private set

    // Advance scratch buffers
    private var advA: FloatArray? = null
    private var advC: FloatArray? = null
    private var advL: FloatArray? = null

    init {
        setParams(initialParams)
        setRest(restX)
    }

    fun setParams(p: ClothParams) {
        params = p
        for (i in 0 until n) {
            val pin = sim.pin[i]
            w[i] = if (pin >= ClothModel.PIN_FIXED) 0f else 1f
            maxD[i] = (1f - pin) * params.maxDistance
            slackI[i] = limitSlackOf(params, pin).toDouble()
        }
    }

    fun setRest(xRest: FloatArray) {
        edgeRest = ClothModel.restLengths(sim.edges, xRest)
        bendRest = ClothModel.restLengths(sim.bends, xRest)
        mirRest = ClothModel.mirrorRest(sim.mirrors, xRest)

        val adj = Array(n) { ArrayList<Pair<Int, Float>>() }
        for (k in edgeRest.indices) {
            val ea = sim.edges[2 * k]
            val eb = sim.edges[2 * k + 1]
            val rl = edgeRest[k]
            adj[ea].add(eb to rl)
            adj[eb].add(ea to rl)
        }
        val dist = DoubleArray(n) { Double.POSITIVE_INFINITY }
        val done = BooleanArray(n)
        tSrc.fill(-1)
        for (i in 0 until n) {
            if (sim.pin[i] >= ClothModel.PIN_FIXED) {
                dist[i] = 0.0
                tSrc[i] = i
            }
        }
        while (true) {
            var b = -1
            var bd = Double.POSITIVE_INFINITY
            for (i in 0 until n) {
                if (!done[i] && dist[i] < bd) {
                    bd = dist[i]
                    b = i
                }
            }
            if (b < 0) break
            done[b] = true
            for ((c, weight) in adj[b]) {
                val d = bd + weight
                if (d < dist[c]) {
                    dist[c] = d
                    tSrc[c] = tSrc[b]
                }
            }
        }
        for (i in 0 until n) {
            tLen[i] = if (dist[i].isFinite()) dist[i].toFloat() else 0f
        }
    }

    fun reset(anchors: FloatArray) {
        anchors.copyInto(x)
        anchors.copyInto(a0)
        anchors.copyInto(a1)
        v.fill(0f)
        started = true
        c0 = null
        l0 = null
        resets++
    }

    private fun lKey(cx: Int, cy: Int, cz: Int): Int =
        ((cx * 73856093) xor (cy * 19349663) xor (cz * 83492791)) and (hb - 1)

    private fun layerCandidates(lArr: FloatArray) {
        val sStride = ClothLayers.LAYER_STRIDE
        val m = lArr.size / sStride
        val cell = params.layerReach.toDouble()
        val r2 = cell * cell
        if (lNext.size < m) lNext = IntArray(m)
        lHead.fill(-1)
        nParts = 0
        for (j in 0 until m) {
            val part = lArr[sStride * j + 6].toInt()
            nParts = max(nParts, min(lp, part + 1))
            val k = lKey(
                kotlin.math.floor(lArr[sStride * j] / cell).toInt(),
                kotlin.math.floor(lArr[sStride * j + 1] / cell).toInt(),
                kotlin.math.floor(lArr[sStride * j + 2] / cell).toInt()
            )
            lNext[j] = lHead[k]
            lHead[k] = j
        }
        for (i in 0 until n) {
            val lo = lp * i
            for (p in 0 until lp) {
                lc[lo + p] = -1
                lBest[p] = r2
            }
            if (w[i] == 0f) continue
            val o = 3 * i
            val px = x[o].toDouble(); val py = x[o + 1].toDouble(); val pz = x[o + 2].toDouble()
            val fx = px / cell; val fy = py / cell; val fz = pz / cell
            val cx = kotlin.math.floor(fx).toInt()
            val cy = kotlin.math.floor(fy).toInt()
            val cz = kotlin.math.floor(fz).toInt()
            val sx = if (fx - cx < 0.5) -1 else 1
            val sy = if (fy - cy < 0.5) -1 else 1
            val sz = if (fz - cz < 0.5) -1 else 1
            for (a in 0..1) for (b in 0..1) for (c in 0..1) {
                var j = lHead[lKey(cx + a * sx, cy + b * sy, cz + c * sz)]
                while (j >= 0) {
                    val q = sStride * j
                    val p = lArr[q + 6].toInt()
                    if (p in 0 until lp) {
                        val dx = lArr[q] - px
                        val dy = lArr[q + 1] - py
                        val dz = lArr[q + 2] - pz
                        val d2 = dx * dx + dy * dy + dz * dz
                        if (d2 < lBest[p]) {
                            lBest[p] = d2
                            lc[lo + p] = j
                        }
                    }
                    j = lNext[j]
                }
            }
        }
    }

    private fun candidates(caps: FloatArray, dt: Double) {
        val kCount = caps.size / 7
        val th = params.thickness.toDouble()
        for (i in 0 until n) {
            ncand[i] = 0
            if (w[i] == 0f) continue
            val o = 3 * i
            val px = x[o].toDouble(); val py = x[o + 1].toDouble(); val pz = x[o + 2].toDouble()
            val reach = 0.12 + hypot(hypot(v[o].toDouble(), v[o + 1].toDouble()), v[o + 2].toDouble()) * dt
            for (k in 0 until kCount) {
                if (ncand[i] >= maxC) break
                val c = 7 * k
                val abx = (caps[c + 3] - caps[c]).toDouble()
                val aby = (caps[c + 4] - caps[c + 1]).toDouble()
                val abz = (caps[c + 5] - caps[c + 2]).toDouble()
                val l2 = abx * abx + aby * aby + abz * abz
                var t = if (l2 > 1e-12) ((px - caps[c]) * abx + (py - caps[c + 1]) * aby + (pz - caps[c + 2]) * abz) / l2 else 0.0
                t = t.coerceIn(0.0, 1.0)
                val dx = px - caps[c] - t * abx
                val dy = py - caps[c + 1] - t * aby
                val dz = pz - caps[c + 2] - t * abz
                val r = caps[c + 6] + th + reach
                if (dx * dx + dy * dy + dz * dz < r * r) {
                    cand[i * maxC + ncand[i]++] = k
                }
            }
        }
    }

    private fun solvePairs(
        pArr: IntArray,
        rArr: FloatArray,
        aS: Double,
        aC: Double,
        h2: Double,
        vertFlags: ByteArray?,
        aV: Double,
        unilateral: Boolean = false
    ) {
        for (k in rArr.indices) {
            val a = pArr[2 * k]
            val b = pArr[2 * k + 1]
            val wa = w[a].toDouble()
            val wb = w[b].toDouble()
            val wSum = wa + wb
            if (wSum == 0.0) continue
            val ia = 3 * a
            val ib = 3 * b
            val dx = (x[ia] - x[ib]).toDouble()
            val dy = (x[ia + 1] - x[ib + 1]).toDouble()
            val dz = (x[ia + 2] - x[ib + 2]).toDouble()
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            if (len < 1e-9) continue
            val cVal = len - rArr[k]
            if (unilateral && cVal > 0.0) continue
            val alpha = (if (vertFlags != null && vertFlags[k].toInt() != 0) aV else if (cVal > 0.0) aS else aC) / h2
            val s = -cVal / (wSum + alpha) / len
            x[ia] = (x[ia] + wa * s * dx).toFloat()
            x[ia + 1] = (x[ia + 1] + wa * s * dy).toFloat()
            x[ia + 2] = (x[ia + 2] + wa * s * dz).toFloat()
            x[ib] = (x[ib] - wb * s * dx).toFloat()
            x[ib + 1] = (x[ib + 1] - wb * s * dy).toFloat()
            x[ib + 2] = (x[ib + 2] - wb * s * dz).toFloat()
        }
    }

    private var lx = 1.0
    private var ly = 0.0
    private var lz = 0.0

    private fun separate() {
        val mArr = sim.mirrors
        for (k in mirRest.indices) {
            val a = mArr[2 * k]
            val b = mArr[2 * k + 1]
            val wSum = (w[a] + w[b]).toDouble()
            if (wSum == 0.0) continue
            val ia = 3 * a
            val ib = 3 * b
            val sep = (x[ia] - x[ib]) * lx + (x[ia + 1] - x[ib + 1]) * ly + (x[ia + 2] - x[ib + 2]) * lz
            val gap = max(0.0, min(mirRest[k].toDouble(), params.mirrorGap.toDouble()))
            if (sep >= gap) continue
            val cVal = (gap - sep) / wSum
            x[ia] = (x[ia] + w[a] * cVal * lx).toFloat()
            x[ia + 1] = (x[ia + 1] + w[a] * cVal * ly).toFloat()
            x[ia + 2] = (x[ia + 2] + w[a] * cVal * lz).toFloat()
            x[ib] = (x[ib] - w[b] * cVal * lx).toFloat()
            x[ib + 1] = (x[ib + 1] - w[b] * cVal * ly).toFloat()
            x[ib + 2] = (x[ib + 2] - w[b] * cVal * lz).toFloat()
        }
    }

    fun step(f: ClothStepInput) {
        val dt = 1.0 / params.hz
        val sCount = params.substeps
        val h = dt / sCount
        val h2 = h * h
        if (!started) reset(f.anchors)
        a1.copyInto(a0)
        f.anchors.copyInto(a1)
        var jump = 0f
        for (i in 0 until n) {
            if (w[i] != 0f) continue
            val o = 3 * i
            jump = max(jump, kotlin.math.abs(a1[o] - a0[o]))
            jump = max(jump, kotlin.math.abs(a1[o + 1] - a0[o + 1]))
            jump = max(jump, kotlin.math.abs(a1[o + 2] - a0[o + 2]))
        }
        if (jump > params.teleport) {
            reset(f.anchors)
            c0 = null
        }
        val kCount = f.caps.size / 7
        if (c0 == null || c0!!.size != f.caps.size) c0 = f.caps.copyOf()
        val prevCaps = c0!!
        if (capsNow.size != f.caps.size) {
            capsNow = FloatArray(f.caps.size)
            capVel = FloatArray(f.caps.size)
        }
        for (j in f.caps.indices) {
            capVel[j] = ((f.caps[j] - prevCaps[j]) / dt).toFloat()
        }
        candidates(if (params.collide) f.caps else FloatArray(0), dt)
        val lyData = if (f.layer != null && f.layer.isNotEmpty() && params.collide) f.layer else null
        if (lyData != null) {
            if (l0 == null || l0!!.size != lyData.size) l0 = lyData.copyOf()
            layerCandidates(lyData)
        }
        val prevLayer = l0
        val thL = params.layerThickness.toDouble()
        val depthL = params.layerDepth.toDouble()
        val sided = params.layerSided
        ClothSkin.triNormals(nrm, x, sim.tris)
        val g = -9.81 * params.gravityScale
        val airX = f.air[0].toDouble(); val airY = f.air[1].toDouble(); val airZ = f.air[2].toDouble()
        lx = f.lateral[0].toDouble(); ly = f.lateral[1].toDouble(); lz = f.lateral[2].toDouble()
        val kIso = min(1.0, params.drag * h)
        val kNor = min(1.0, params.dragNormal * h)
        val kDamp = min(1.0, params.damping * 10.0 * h)
        val aFloor = params.bendFloor * h2
        val aS = compliance(params.stretch)
        val aC = compliance(params.compress)
        val aB = max(aFloor, compliance(params.bend))
        val aV = max(aFloor, compliance(params.bendVertical))
        val limit = f.limit
        val th = params.thickness.toDouble()
        val floor = f.floorY.toDouble() + th
        val fr = 1.0 - (1.0 - min(1.0, params.friction.toDouble())).pow(1.0 / sCount)
        val ffr = 1.0 - (1.0 - min(1.0, params.floorFriction.toDouble())).pow(1.0 / sCount)
        val slack = 1.0 + params.tetherSlack

        for (s in 1..sCount) {
            val u = s.toDouble() / sCount
            for (j in 0 until kCount * 7) {
                capsNow[j] = (prevCaps[j] + (f.caps[j] - prevCaps[j]) * u).toFloat()
            }
            for (i in 0 until n) {
                val o = 3 * i
                prev[o] = x[o]; prev[o + 1] = x[o + 1]; prev[o + 2] = x[o + 2]
                if (w[i] == 0f) {
                    x[o] = (a0[o] + (a1[o] - a0[o]) * u).toFloat()
                    x[o + 1] = (a0[o + 1] + (a1[o + 1] - a0[o + 1]) * u).toFloat()
                    x[o + 2] = (a0[o + 2] + (a1[o + 2] - a0[o + 2]) * u).toFloat()
                    continue
                }
                var vx = v[o].toDouble()
                var vy = v[o + 1].toDouble() + g * h
                var vz = v[o + 2].toDouble()
                val rx = vx - airX; val ry = vy - airY; val rz = vz - airZ
                val nx = nrm[o].toDouble(); val ny = nrm[o + 1].toDouble(); val nz = nrm[o + 2].toDouble()
                val rn = (rx * nx + ry * ny + rz * nz) * kNor
                vx -= kIso * rx + rn * nx
                vy -= kIso * ry + rn * ny
                vz -= kIso * rz + rn * nz
                val ax = (a1[o] - a0[o]) / dt
                val ay = (a1[o + 1] - a0[o + 1]) / dt
                val az = (a1[o + 2] - a0[o + 2]) / dt
                vx -= kDamp * (vx - ax)
                vy -= kDamp * (vy - ay)
                vz -= kDamp * (vz - az)
                v[o] = vx.toFloat(); v[o + 1] = vy.toFloat(); v[o + 2] = vz.toFloat()
                x[o] = (x[o] + vx * h).toFloat()
                x[o + 1] = (x[o + 1] + vy * h).toFloat()
                x[o + 2] = (x[o + 2] + vz * h).toFloat()
            }

            solvePairs(sim.bends, bendRest, aB, aB, h2, sim.bendVertical, aV, unilateral = true)
            solvePairs(sim.edges, edgeRest, aS, aC, h2, null, 0.0)
            separate()

            for (i in 0 until n) {
                val r = tSrc[i]
                if (w[i] == 0f || r < 0) continue
                val o = 3 * i
                val q = 3 * r
                val dx = (x[o] - x[q]).toDouble()
                val dy = (x[o + 1] - x[q + 1]).toDouble()
                val dz = (x[o + 2] - x[q + 2]).toDouble()
                val d2 = dx * dx + dy * dy + dz * dz
                val lLim = tLen[i] * slack
                if (d2 > lLim * lLim) {
                    val k = lLim / sqrt(d2)
                    x[o] = (x[q] + dx * k).toFloat()
                    x[o + 1] = (x[q + 1] + dy * k).toFloat()
                    x[o + 2] = (x[q + 2] + dz * k).toFloat()
                }
            }

            for (i in 0 until n) {
                if (w[i] == 0f) continue
                val o = 3 * i
                val tx = a0[o] + (a1[o] - a0[o]) * u
                val ty = a0[o + 1] + (a1[o + 1] - a0[o + 1]) * u
                val tz = a0[o + 2] + (a1[o + 2] - a0[o + 2]) * u
                val dx = x[o] - tx; val dy = x[o + 1] - ty; val dz = x[o + 2] - tz
                val d2 = dx * dx + dy * dy + dz * dz
                val m = maxD[i].toDouble()
                if (d2 > m * m) {
                    val k = m / sqrt(d2)
                    x[o] = (tx + dx * k).toFloat()
                    x[o + 1] = (ty + dy * k).toFloat()
                    x[o + 2] = (tz + dz * k).toFloat()
                }
            }

            for (i in 0 until n) {
                hit[i] = 0
                if (w[i] == 0f) continue
                val o = 3 * i
                for (q in 0 until ncand[i]) {
                    val capIndex = cand[i * maxC + q]
                    val c = 7 * capIndex
                    val px = x[o].toDouble(); val py = x[o + 1].toDouble(); val pz = x[o + 2].toDouble()
                    val ax = capsNow[c].toDouble(); val ay = capsNow[c + 1].toDouble(); val az = capsNow[c + 2].toDouble()
                    val abx = capsNow[c + 3] - ax; val aby = capsNow[c + 4] - ay; val abz = capsNow[c + 5] - az
                    val l2 = abx * abx + aby * aby + abz * abz
                    var t = if (l2 > 1e-12) ((px - ax) * abx + (py - ay) * aby + (pz - az) * abz) / l2 else 0.0
                    t = t.coerceIn(0.0, 1.0)
                    val qx = ax + t * abx; val qy = ay + t * aby; val qz = az + t * abz
                    val dx = px - qx; val dy = py - qy; val dz = pz - qz
                    val d2 = dx * dx + dy * dy + dz * dz
                    var r = capsNow[c + 6] + th
                    if (d2 >= r * r || d2 < 1e-18) continue
                    if (limit != null && limit[capIndex].toInt() != 0) {
                        val tx = a0[o] + (a1[o] - a0[o]) * u - ax
                        val ty = a0[o + 1] + (a1[o + 1] - a0[o + 1]) * u - ay
                        val tz = a0[o + 2] + (a1[o + 2] - a0[o + 2]) * u - az
                        var ta = if (l2 > 1e-12) (tx * abx + ty * aby + tz * abz) / l2 else 0.0
                        ta = ta.coerceIn(0.0, 1.0)
                        val dA = hypot(hypot(tx - ta * abx, ty - ta * aby), tz - ta * abz)
                        if (dA + slackI[i] < r) {
                            r = dA + slackI[i]
                            if (d2 >= r * r) continue
                        }
                    }
                    val d = sqrt(d2)
                    val k = r / d
                    x[o] = (qx + dx * k).toFloat()
                    x[o + 1] = (qy + dy * k).toFloat()
                    x[o + 2] = (qz + dz * k).toFloat()
                    cn[o] = (dx / d).toFloat(); cn[o + 1] = (dy / d).toFloat(); cn[o + 2] = (dz / d).toFloat()
                    hit[i] = 1
                    cv[o] = (capVel[c] + t * (capVel[c + 3] - capVel[c])).toFloat()
                    cv[o + 1] = (capVel[c + 1] + t * (capVel[c + 4] - capVel[c + 1])).toFloat()
                    cv[o + 2] = (capVel[c + 2] + t * (capVel[c + 5] - capVel[c + 2])).toFloat()
                }
                if (lyData != null && prevLayer != null) {
                    val sStride = ClothLayers.LAYER_STRIDE
                    for (p in 0 until nParts) {
                        val j = lc[lp * i + p]
                        if (j < 0) continue
                        val b = sStride * j
                        val qx = prevLayer[b] + (lyData[b] - prevLayer[b]) * u
                        val qy = prevLayer[b + 1] + (lyData[b + 1] - prevLayer[b + 1]) * u
                        val qz = prevLayer[b + 2] + (lyData[b + 2] - prevLayer[b + 2]) * u
                        val nx = lyData[b + 3].toDouble(); val ny = lyData[b + 4].toDouble(); val nz = lyData[b + 5].toDouble()
                        val d = (x[o] - qx) * nx + (x[o + 1] - qy) * ny + (x[o + 2] - qz) * nz
                        if (d < thL && d > -depthL) {
                            if (sided) {
                                val u0 = (s - 1).toDouble() / sCount
                                val pd = (prev[o] - prevLayer[b] - (lyData[b] - prevLayer[b]) * u0) * nx +
                                    (prev[o + 1] - prevLayer[b + 1] - (lyData[b + 1] - prevLayer[b + 1]) * u0) * ny +
                                    (prev[o + 2] - prevLayer[b + 2] - (lyData[b + 2] - prevLayer[b + 2]) * u0) * nz
                                if (pd < -thL) continue
                            }
                            val k = thL - d
                            x[o] = (x[o] + k * nx).toFloat()
                            x[o + 1] = (x[o + 1] + k * ny).toFloat()
                            x[o + 2] = (x[o + 2] + k * nz).toFloat()
                            cn[o] = nx.toFloat(); cn[o + 1] = ny.toFloat(); cn[o + 2] = nz.toFloat()
                            cv[o] = ((lyData[b] - prevLayer[b]) / dt).toFloat()
                            cv[o + 1] = ((lyData[b + 1] - prevLayer[b + 1]) / dt).toFloat()
                            cv[o + 2] = ((lyData[b + 2] - prevLayer[b + 2]) / dt).toFloat()
                            hit[i] = 1
                        }
                    }
                }
                if (x[o + 1] < floor) {
                    x[o + 1] = floor.toFloat()
                    hit[i] = hit[i] or 2
                }
            }
            separate()

            for (i in 0 until n) {
                val o = 3 * i
                v[o] = ((x[o] - prev[o]) / h).toFloat()
                v[o + 1] = ((x[o + 1] - prev[o + 1]) / h).toFloat()
                v[o + 2] = ((x[o + 2] - prev[o + 2]) / h).toFloat()
                if (hit[i] == 0) continue
                if ((hit[i] and 1) != 0) {
                    val rx = (v[o] - cv[o]).toDouble(); val ry = (v[o + 1] - cv[o + 1]).toDouble(); val rz = (v[o + 2] - cv[o + 2]).toDouble()
                    val rn = rx * cn[o] + ry * cn[o + 1] + rz * cn[o + 2]
                    val tx = rx - rn * cn[o]; val ty = ry - rn * cn[o + 1]; val tz = rz - rn * cn[o + 2]
                    val nn = min(rn, 0.0)
                    v[o] = (cv[o] + nn * cn[o] + (1.0 - fr) * tx).toFloat()
                    v[o + 1] = (cv[o + 1] + nn * cn[o + 1] + (1.0 - fr) * ty).toFloat()
                    v[o + 2] = (cv[o + 2] + nn * cn[o + 2] + (1.0 - fr) * tz).toFloat()
                }
                if ((hit[i] and 2) != 0) {
                    if (v[o + 1] < 0f) v[o + 1] = 0f
                    v[o] = (v[o] * (1.0 - ffr)).toFloat()
                    v[o + 2] = (v[o + 2] * (1.0 - ffr)).toFloat()
                }
            }
        }
        f.caps.copyInto(prevCaps)
        if (lyData != null && prevLayer != null) lyData.copyInto(prevLayer)
        steps++
        var bad = !x[3 * n - 1].isFinite()
        if (!bad) {
            var idx = 0
            while (idx < 3 * n) {
                if (!x[idx].isFinite()) { bad = true; break }
                idx += 97
            }
        }
        if (bad) reset(f.anchors)
    }

    fun advance(job: ClothJob): FloatArray {
        val l1 = job.l1 ?: FloatArray(0)
        if (advA == null || advA!!.size != job.a1.size || advC!!.size != job.c1.size || advL!!.size != l1.size) {
            advA = FloatArray(job.a1.size)
            advC = FloatArray(job.c1.size)
            advL = FloatArray(l1.size)
        }
        val sA = advA!!
        val sC = advC!!
        val sL = advL!!
        val f = ClothStepInput(sA, sC, job.floorY, job.lateral, job.air, job.limit, sL)
        if (job.reset) {
            reset(job.a1)
            job.a1.copyInto(sA)
            job.c1.copyInto(sC)
            l1.copyInto(sL)
            repeat(job.settle) { step(f) }
        }
        val cnt = job.n
        val a0Src = job.a0 ?: job.a1
        val c0Src = if (job.c0 != null && job.c0.size == job.c1.size) job.c0 else job.c1
        val l0Src = if (job.l0 != null && job.l0.size == l1.size) job.l0 else l1
        for (k in 1..cnt) {
            val u = k.toFloat() / cnt
            for (i in sA.indices) sA[i] = a0Src[i] + (job.a1[i] - a0Src[i]) * u
            for (i in sC.indices) sC[i] = c0Src[i] + (job.c1[i] - c0Src[i]) * u
            for (i in sL.indices) sL[i] = l0Src[i] + (l1[i] - l0Src[i]) * u
            step(f)
        }
        return x
    }

    fun positions(): FloatArray = x
    fun anchors(): FloatArray = a1
    fun count(): Int = n

    fun stretch(pArr: FloatArray = x): StretchStats {
        val r = ArrayList<Float>(edgeRest.size)
        for (k in edgeRest.indices) {
            val ea = sim.edges[2 * k]
            val eb = sim.edges[2 * k + 1]
            if (w[ea] == 0f && w[eb] == 0f) continue
            val l = hypot(
                hypot((pArr[3 * ea] - pArr[3 * eb]).toDouble(), (pArr[3 * ea + 1] - pArr[3 * eb + 1]).toDouble()),
                (pArr[3 * ea + 2] - pArr[3 * eb + 2]).toDouble()
            ).toFloat()
            r.add(l / max(edgeRest[k], 1e-6f))
        }
        r.sort()
        fun at(q: Float) = if (r.isEmpty()) 1f else r[min(r.size - 1, (q * r.size).toInt())]
        return StretchStats(at(0.5f), at(0.99f), if (r.isEmpty()) 1f else r.last())
    }

    fun penetrations(caps: FloatArray, floorY: Float = 0f, tol: Float = 0.002f, limit: ByteArray? = null): PenetrationStats {
        var cnt = 0
        var worst = 0.0
        var below = 0
        val kCount = caps.size / 7
        for (i in 0 until n) {
            if (w[i] == 0f) continue
            val o = 3 * i
            if (x[o + 1] < floorY - tol) below++
            for (k in 0 until kCount) {
                val c = 7 * k
                val abx = (caps[c + 3] - caps[c]).toDouble()
                val aby = (caps[c + 4] - caps[c + 1]).toDouble()
                val abz = (caps[c + 5] - caps[c + 2]).toDouble()
                val l2 = abx * abx + aby * aby + abz * abz
                var t = if (l2 > 1e-12) ((x[o] - caps[c]) * abx + (x[o + 1] - caps[c + 1]) * aby + (x[o + 2] - caps[c + 2]) * abz) / l2 else 0.0
                t = t.coerceIn(0.0, 1.0)
                val d = hypot(hypot(x[o] - caps[c] - t * abx, x[o + 1] - caps[c + 1] - t * aby), x[o + 2] - caps[c + 2] - t * abz)
                var r = caps[c + 6].toDouble()
                if (limit != null && limit[k].toInt() != 0) {
                    var ta = if (l2 > 1e-12) ((a1[o] - caps[c]) * abx + (a1[o + 1] - caps[c + 1]) * aby + (a1[o + 2] - caps[c + 2]) * abz) / l2 else 0.0
                    ta = ta.coerceIn(0.0, 1.0)
                    val dA = hypot(hypot(a1[o] - caps[c] - ta * abx, a1[o + 1] - caps[c + 1] - ta * aby), a1[o + 2] - caps[c + 2] - ta * abz)
                    r = min(r, dA + slackI[i])
                }
                val depth = r - d
                if (depth > tol) {
                    cnt++
                    worst = max(worst, depth)
                    break
                }
            }
        }
        return PenetrationStats(cnt, (worst * 1000.0).toFloat(), below)
    }
}
