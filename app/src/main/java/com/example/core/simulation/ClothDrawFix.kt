package com.example.core.simulation

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class ClothDrawFix(
    sim: ClothSimData,
    params: ClothParams,
    private val limit: ByteArray? = null
) {
    companion object {
        const val DRAW_REACH = 0.08f
        const val DRAW_NEAR = 0.04f
        private const val HB = 4096

        private fun hashKey(x: Int, y: Int, z: Int): Int =
            ((x * 73856093) xor (y * 19349663) xor (z * 83492791)) and (HB - 1)
    }

    private val n = sim.count
    private val free = BooleanArray(n) { sim.pin[it] < ClothModel.PIN_FIXED }
    private val slack = DoubleArray(n) { ClothSolver.limitSlackOf(params, sim.pin[it]).toDouble() }
    private val th = params.thickness.toDouble()
    private val thL = params.layerThickness.toDouble()
    private val lp = ClothLayers.LAYER_PARTS
    private val lc = IntArray(n * lp) { -1 }
    private val head = IntArray(HB) { -1 }
    private val headN = IntArray(HB) { -1 }
    private var next = IntArray(0)
    private var nextN = IntArray(0)
    private var xr: FloatArray? = null
    private var cr: FloatArray? = null
    private var lr: FloatArray? = null
    private var nParts = 0
    private val bestN = DoubleArray(lp)
    private val jN = IntArray(lp)

    fun setRef(xref: FloatArray?, cref: FloatArray?, lref: FloatArray?) {
        xr = xref?.copyOf()
        cr = cref?.copyOf()
        lr = if (lref != null && lref.isNotEmpty()) lref.copyOf() else null
        lc.fill(-1)
        nParts = 0
        val lRef = lr ?: return
        val xRef = xr ?: return
        val sStride = ClothLayers.LAYER_STRIDE
        val m = lRef.size / sStride
        val cell = DRAW_REACH.toDouble()
        val r2 = cell * cell
        if (next.size < m) next = IntArray(m)
        head.fill(-1)
        for (j in 0 until m) {
            val partIdx = lRef[sStride * j + 6].toInt()
            nParts = max(nParts, min(lp, partIdx + 1))
            val k = hashKey(
                floor(lRef[sStride * j] / cell).toInt(),
                floor(lRef[sStride * j + 1] / cell).toInt(),
                floor(lRef[sStride * j + 2] / cell).toInt()
            )
            next[j] = head[k]
            head[k] = j
        }
        val best = DoubleArray(lp)
        for (i in 0 until n) {
            if (!free[i]) continue
            val o = 3 * i
            val px = xRef[o].toDouble()
            val py = xRef[o + 1].toDouble()
            val pz = xRef[o + 2].toDouble()
            best.fill(r2)
            val fx = px / cell; val fy = py / cell; val fz = pz / cell
            val cx = floor(fx).toInt(); val cy = floor(fy).toInt(); val cz = floor(fz).toInt()
            val sx = if (fx - cx < 0.5) -1 else 1
            val sy = if (fy - cy < 0.5) -1 else 1
            val sz = if (fz - cz < 0.5) -1 else 1
            for (a in 0..1) for (b in 0..1) for (c in 0..1) {
                var j = head[hashKey(cx + a * sx, cy + b * sy, cz + c * sz)]
                while (j >= 0) {
                    val q = sStride * j
                    val p = lRef[q + 6].toInt()
                    if (p in 0 until lp) {
                        val dx = px - lRef[q]
                        val dy = py - lRef[q + 1]
                        val dz = pz - lRef[q + 2]
                        val d2 = dx * dx + dy * dy + dz * dz
                        if (d2 < best[p] && (dx * lRef[q + 3] + dy * lRef[q + 4] + dz * lRef[q + 5] >= -thL)) {
                            best[p] = d2
                            lc[lp * i + p] = j
                        }
                    }
                    j = next[j]
                }
            }
        }
    }

    fun apply(pArr: FloatArray, aArr: FloatArray, caps: FloatArray?, lArr: FloatArray?): Int {
        val xRef = xr ?: return 0
        var moved = 0
        val kCount = (caps?.size ?: 0) / 7
        val hasL = lArr != null && lArr.isNotEmpty() && nParts > 0
        val sStride = ClothLayers.LAYER_STRIDE
        val lRef = lr
        val near = hasL && lRef != null && lRef.size == lArr!!.size
        val cell = DRAW_NEAR.toDouble()
        val r2 = cell * cell
        if (near && lArr != null) {
            val m = lArr.size / sStride
            if (nextN.size < m) nextN = IntArray(m)
            headN.fill(-1)
            for (j in 0 until m) {
                val k = hashKey(
                    floor(lArr[sStride * j] / cell).toInt(),
                    floor(lArr[sStride * j + 1] / cell).toInt(),
                    floor(lArr[sStride * j + 2] / cell).toInt()
                )
                nextN[j] = headN[k]
                headN[k] = j
            }
        }
        val cRef = cr
        for (i in 0 until n) {
            if (!free[i]) continue
            val o = 3 * i
            var px = pArr[o].toDouble()
            var py = pArr[o + 1].toDouble()
            var pz = pArr[o + 2].toDouble()
            var hit = false
            if (caps != null) {
                for (k in 0 until kCount) {
                    val c = 7 * k
                    val ax = caps[c].toDouble(); val ay = caps[c + 1].toDouble(); val az = caps[c + 2].toDouble()
                    val abx = caps[c + 3] - ax; val aby = caps[c + 4] - ay; val abz = caps[c + 5] - az
                    val l2 = abx * abx + aby * aby + abz * abz
                    var t = if (l2 > 1e-12) ((px - ax) * abx + (py - ay) * aby + (pz - az) * abz) / l2 else 0.0
                    t = t.coerceIn(0.0, 1.0)
                    val qx = ax + t * abx; val qy = ay + t * aby; val qz = az + t * abz
                    var dx = px - qx; var dy = py - qy; var dz = pz - qz
                    val d2 = dx * dx + dy * dy + dz * dz
                    var r = caps[c + 6].toDouble() + th
                    if (d2 >= r * r) continue
                    if (limit != null && limit[k].toInt() != 0) {
                        val tx = aArr[o] - ax; val ty = aArr[o + 1] - ay; val tz = aArr[o + 2] - az
                        var ta = if (l2 > 1e-12) (tx * abx + ty * aby + tz * abz) / l2 else 0.0
                        ta = ta.coerceIn(0.0, 1.0)
                        val dA = hypot(hypot(tx - ta * abx, ty - ta * aby), tz - ta * abz)
                        if (dA + slack[i] < r) {
                            r = dA + slack[i]
                            if (d2 >= r * r) continue
                        }
                    }
                    var ex = 0.0; var ey = 0.0; var ez = 0.0
                    if (cRef != null && cRef.size == caps.size) {
                        val bx = cRef[c].toDouble(); val by = cRef[c + 1].toDouble(); val bz = cRef[c + 2].toDouble()
                        val ux = cRef[c + 3] - bx; val uy = cRef[c + 4] - by; val uz = cRef[c + 5] - bz
                        val m2 = ux * ux + uy * uy + uz * uz
                        var s = if (m2 > 1e-12) ((xRef[o] - bx) * ux + (xRef[o + 1] - by) * uy + (xRef[o + 2] - bz) * uz) / m2 else 0.0
                        s = s.coerceIn(0.0, 1.0)
                        ex = xRef[o] - bx - s * ux; ey = xRef[o + 1] - by - s * uy; ez = xRef[o + 2] - bz - s * uz
                    }
                    var d = sqrt(d2)
                    if (ex * dx + ey * dy + ez * dz < 0.0 || d < 1e-9) {
                        val el = hypot(hypot(ex, ey), ez)
                        if (el < 1e-9) {
                            if (d < 1e-9) continue
                        } else {
                            dx = ex; dy = ey; dz = ez; d = el
                        }
                    }
                    val k2 = r / d
                    px = qx + dx * k2; py = qy + dy * k2; pz = qz + dz * k2
                    hit = true
                }
            }
            if (near && lArr != null && lRef != null) {
                bestN.fill(r2)
                jN.fill(-1)
                val fx = px / cell; val fy = py / cell; val fz = pz / cell
                val cx = floor(fx).toInt(); val cy = floor(fy).toInt(); val cz = floor(fz).toInt()
                val sx = if (fx - cx < 0.5) -1 else 1
                val sy = if (fy - cy < 0.5) -1 else 1
                val sz = if (fz - cz < 0.5) -1 else 1
                for (a in 0..1) for (b in 0..1) for (c in 0..1) {
                    var j = headN[hashKey(cx + a * sx, cy + b * sy, cz + c * sz)]
                    while (j >= 0) {
                        val q = sStride * j
                        val p = lArr[q + 6].toInt()
                        if (p in 0 until lp) {
                            val d2 = (px - lArr[q]) * (px - lArr[q]) +
                                (py - lArr[q + 1]) * (py - lArr[q + 1]) +
                                (pz - lArr[q + 2]) * (pz - lArr[q + 2])
                            if (d2 < bestN[p]) {
                                bestN[p] = d2
                                jN[p] = j
                            }
                        }
                        j = nextN[j]
                    }
                }
                for (p in 0 until lp) {
                    val j = jN[p]
                    if (j < 0 || j == lc[lp * i + p]) continue
                    val q = sStride * j
                    if ((xRef[o] - lRef[q]) * lRef[q + 3] +
                        (xRef[o + 1] - lRef[q + 1]) * lRef[q + 4] +
                        (xRef[o + 2] - lRef[q + 2]) * lRef[q + 5] < -thL
                    ) continue
                    val nx = lArr[q + 3].toDouble(); val ny = lArr[q + 4].toDouble(); val nz = lArr[q + 5].toDouble()
                    val d = (px - lArr[q]) * nx + (py - lArr[q + 1]) * ny + (pz - lArr[q + 2]) * nz
                    if (d >= thL) continue
                    val k2 = thL - d
                    px += k2 * nx; py += k2 * ny; pz += k2 * nz
                    hit = true
                }
            }
            if (hasL && lArr != null) {
                for (p in 0 until nParts) {
                    val j = lc[lp * i + p]
                    if (j < 0) continue
                    val b = sStride * j
                    val nx = lArr[b + 3].toDouble(); val ny = lArr[b + 4].toDouble(); val nz = lArr[b + 5].toDouble()
                    val d = (px - lArr[b]) * nx + (py - lArr[b + 1]) * ny + (pz - lArr[b + 2]) * nz
                    if (d >= thL) continue
                    val k2 = thL - d
                    px += k2 * nx; py += k2 * ny; pz += k2 * nz
                    hit = true
                }
            }
            if (hit) {
                if (py < th) py = th
                pArr[o] = px.toFloat()
                pArr[o + 1] = py.toFloat()
                pArr[o + 2] = pz.toFloat()
                moved++
            }
        }
        return moved
    }
}
