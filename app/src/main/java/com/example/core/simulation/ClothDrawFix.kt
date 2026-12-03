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

        /**
         * Ensures raw skinned garment anchors (including pinned waistbands/collars/hems) sit cleanly outside
         * same-facing underlying body/inner-garment vertices so tight or morphed fits never start buried in skin.
         */
        fun enforceAnchorSurfaceClearance(
            anchors: FloatArray,
            normals: FloatArray?,
            lArr: FloatArray?,
            pins: FloatArray,
            skipMask: BooleanArray?,
            minPinnedClear: Double,
            minFreeClear: Double
        ) {
            if (lArr == null || lArr.isEmpty()) return
            val sStride = ClothLayers.LAYER_STRIDE
            val m = lArr.size / sStride
            if (m == 0) return
            val n = min(pins.size, anchors.size / 3)
            val cell = DRAW_REACH.toDouble()
            val r2 = cell * cell
            val head = IntArray(HB) { -1 }
            val next = IntArray(m)
            var nParts = 0
            for (j in 0 until m) {
                val p = lArr[sStride * j + 6].toInt()
                if (p >= nParts) nParts = min(ClothLayers.LAYER_PARTS, p + 1)
                val k = hashKey(
                    floor(lArr[sStride * j] / cell).toInt(),
                    floor(lArr[sStride * j + 1] / cell).toInt(),
                    floor(lArr[sStride * j + 2] / cell).toInt()
                )
                next[j] = head[k]
                head[k] = j
            }
            if (nParts == 0) return
            val best = DoubleArray(nParts)
            val bestJ = IntArray(nParts)
            for (i in 0 until n) {
                if (skipMask != null && skipMask[i]) continue
                // Only adjust structural fixed anchors (waistbands, collars, pinned seams);
                // modifying anchors of free multi-layer vertices (e.g., jacket lapels/sleeves) corrupts rest-anchor tethers.
                if (pins[i] < ClothModel.PIN_FIXED) continue
                val o = 3 * i
                val targetClear = minPinnedClear
                if (targetClear <= 0.0) continue
                var px = anchors[o].toDouble()
                var py = anchors[o + 1].toDouble()
                var pz = anchors[o + 2].toDouble()
                val hasNorm = normals != null && o + 2 < normals.size
                var cnx = 0.0; var cny = 0.0; var cnz = 0.0
                if (hasNorm) {
                    cnx = normals!![o].toDouble(); cny = normals[o + 1].toDouble(); cnz = normals[o + 2].toDouble()
                    val l = hypot(hypot(cnx, cny), cnz)
                    if (l > 1e-6) { cnx /= l; cny /= l; cnz /= l }
                }
                best.fill(r2)
                bestJ.fill(-1)
                val fx = px / cell; val fy = py / cell; val fz = pz / cell
                val cx = floor(fx).toInt(); val cy = floor(fy).toInt(); val cz = floor(fz).toInt()
                val sx = if (fx - cx < 0.5) -1 else 1
                val sy = if (fy - cy < 0.5) -1 else 1
                val sz = if (fz - cz < 0.5) -1 else 1
                for (a in 0..1) for (b in 0..1) for (c in 0..1) {
                    var j = head[hashKey(cx + a * sx, cy + b * sy, cz + c * sz)]
                    while (j >= 0) {
                        val q = sStride * j
                        val p = lArr[q + 6].toInt()
                        if (p in 0 until nParts) {
                            val nx = lArr[q + 3].toDouble()
                            val ny = lArr[q + 4].toDouble()
                            val nz = lArr[q + 5].toDouble()
                            val ndot = if (hasNorm) cnx * nx + cny * ny + cnz * nz else 1.0
                            if (ndot > 0.50) {
                                val dx = px - lArr[q]
                                val dy = py - lArr[q + 1]
                                val dz = pz - lArr[q + 2]
                                val d2 = dx * dx + dy * dy + dz * dz
                                val d = dx * nx + dy * ny + dz * nz
                                if (d2 < best[p] && d >= -0.020 && d < targetClear) {
                                    best[p] = d2
                                    bestJ[p] = j
                                }
                            }
                        }
                        j = next[j]
                    }
                }
                var moved = false
                for (p in 0 until nParts) {
                    val j = bestJ[p]
                    if (j < 0) continue
                    val q = sStride * j
                    val nx = lArr[q + 3].toDouble(); val ny = lArr[q + 4].toDouble(); val nz = lArr[q + 5].toDouble()
                    val d = (px - lArr[q]) * nx + (py - lArr[q + 1]) * ny + (pz - lArr[q + 2]) * nz
                    if (d < targetClear && d >= -0.020) {
                        val k2 = (targetClear - d).coerceAtMost(0.018)
                        px += k2 * nx; py += k2 * ny; pz += k2 * nz
                        moved = true
                    }
                }
                if (moved) {
                    anchors[o] = px.toFloat()
                    anchors[o + 1] = py.toFloat()
                    anchors[o + 2] = pz.toFloat()
                }
            }
        }
    }

    private val n = sim.count
    private val free = BooleanArray(n) { sim.pin[it] < ClothModel.PIN_FIXED }
    private val slack = DoubleArray(n) { ClothSolver.limitSlackOf(params, sim.pin[it]).toDouble() }
    private var th = params.thickness.toDouble()
    private var thL = params.layerThickness.toDouble()
    private val lp = ClothLayers.LAYER_PARTS
    private val lc = IntArray(n * lp) { -1 }
    private val head = IntArray(HB) { -1 }
    private val headN = IntArray(HB) { -1 }
    private var next = IntArray(0)
    private var nextN = IntArray(0)
    private var xr: FloatArray? = null
    private var nr: FloatArray? = null
    private var cr: FloatArray? = null
    private var lr: FloatArray? = null
    private var nParts = 0
    private val bestN = DoubleArray(lp)
    private val jN = IntArray(lp)

    fun updatePinsAndParams(pins: FloatArray, params: ClothParams) {
        th = params.thickness.toDouble()
        thL = params.layerThickness.toDouble()
        for (i in 0 until min(n, pins.size)) {
            free[i] = pins[i] < ClothModel.PIN_FIXED
            slack[i] = ClothSolver.limitSlackOf(params, pins[i]).toDouble()
        }
    }

    fun setRef(xref: FloatArray?, cref: FloatArray?, lref: FloatArray?, nref: FloatArray? = null) {
        xr = xref?.copyOf()
        nr = nref?.copyOf()
        cr = cref?.copyOf()
        lr = if (lref != null && lref.isNotEmpty()) lref.copyOf() else null
        lc.fill(-1)
        nParts = 0
        val lRef = lr ?: return
        val xRef = xr ?: return
        val nRef = nr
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
            val hasNorm = nRef != null && o + 2 < nRef.size
            var cnx = 0.0; var cny = 0.0; var cnz = 0.0
            if (hasNorm) {
                cnx = nRef!![o].toDouble(); cny = nRef[o + 1].toDouble(); cnz = nRef[o + 2].toDouble()
                val l = hypot(hypot(cnx, cny), cnz)
                if (l > 1e-6) { cnx /= l; cny /= l; cnz /= l }
            }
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
                        val lnx = lRef[q + 3].toDouble()
                        val lny = lRef[q + 4].toDouble()
                        val lnz = lRef[q + 5].toDouble()
                        val ndot = if (hasNorm) cnx * lnx + cny * lny + cnz * lnz else 1.0
                        if (!hasNorm || ndot >= -0.15) {
                            val dx = px - lRef[q]
                            val dy = py - lRef[q + 1]
                            val dz = pz - lRef[q + 2]
                            val d2 = dx * dx + dy * dy + dz * dz
                            val signedDist = dx * lnx + dy * lny + dz * lnz
                            val minDepth = if (hasNorm && ndot > 0.45) -0.040 else -thL
                            if (d2 < best[p] && signedDist >= minDepth) {
                                best[p] = d2
                                lc[lp * i + p] = j
                            }
                        }
                    }
                    j = next[j]
                }
            }
        }
    }

    fun apply(
        pArr: FloatArray,
        aArr: FloatArray,
        caps: FloatArray?,
        lArr: FloatArray?,
        nArr: FloatArray? = nr
    ): Int {
        val xRef = xr ?: return 0
        var moved = 0
        val kCount = (caps?.size ?: 0) / 7
        val hasL = lArr != null && lArr.isNotEmpty() && nParts > 0
        val sStride = ClothLayers.LAYER_STRIDE
        val lRef = lr
        val near = hasL && lRef != null && lRef.size == lArr!!.size
        val cell = DRAW_NEAR.toDouble()
        val r2 = cell * cell
        if (near) {
            val lArrSafe = lArr!!
            val m = lArrSafe.size / sStride
            if (nextN.size < m) nextN = IntArray(m)
            headN.fill(-1)
            for (j in 0 until m) {
                val k = hashKey(
                    floor(lArrSafe[sStride * j] / cell).toInt(),
                    floor(lArrSafe[sStride * j + 1] / cell).toInt(),
                    floor(lArrSafe[sStride * j + 2] / cell).toInt()
                )
                nextN[j] = headN[k]
                headN[k] = j
            }
        }
        val cRef = cr
        val nRef = nArr ?: nr
        for (i in 0 until n) {
            if (!free[i]) continue
            val o = 3 * i
            var px = pArr[o].toDouble()
            var py = pArr[o + 1].toDouble()
            var pz = pArr[o + 2].toDouble()
            val hasNorm = nRef != null && o + 2 < nRef.size
            var cnx = 0.0; var cny = 0.0; var cnz = 0.0
            if (hasNorm) {
                cnx = nRef!![o].toDouble(); cny = nRef[o + 1].toDouble(); cnz = nRef[o + 2].toDouble()
                val l = hypot(hypot(cnx, cny), cnz)
                if (l > 1e-6) { cnx /= l; cny /= l; cnz /= l }
            }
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
            if (near) {
                val lArrSafe = lArr!!
                val lRefSafe = lRef!!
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
                        val p = lArrSafe[q + 6].toInt()
                        if (p in 0 until lp) {
                            val ndot = if (hasNorm) {
                                cnx * lArrSafe[q + 3] + cny * lArrSafe[q + 4] + cnz * lArrSafe[q + 5]
                            } else 1.0
                            if (!hasNorm || ndot >= -0.15) {
                                val d2 = (px - lArrSafe[q]) * (px - lArrSafe[q]) +
                                    (py - lArrSafe[q + 1]) * (py - lArrSafe[q + 1]) +
                                    (pz - lArrSafe[q + 2]) * (pz - lArrSafe[q + 2])
                                if (d2 < bestN[p]) {
                                    bestN[p] = d2
                                    jN[p] = j
                                }
                            }
                        }
                        j = nextN[j]
                    }
                }
                for (p in 0 until lp) {
                    val j = jN[p]
                    if (j < 0 || j == lc[lp * i + p]) continue
                    val q = sStride * j
                    val rnx = lRefSafe[q + 3].toDouble(); val rny = lRefSafe[q + 4].toDouble(); val rnz = lRefSafe[q + 5].toDouble()
                    val ndot = if (hasNorm) cnx * rnx + cny * rny + cnz * rnz else 1.0
                    val sameFacing = hasNorm && ndot > 0.45
                    val minRefD = if (sameFacing) -0.040 else -thL
                    val refD = (xRef[o] - lRefSafe[q]) * rnx +
                        (xRef[o + 1] - lRefSafe[q + 1]) * rny +
                        (xRef[o + 2] - lRefSafe[q + 2]) * rnz
                    if (refD < minRefD) continue
                    val nx = lArrSafe[q + 3].toDouble(); val ny = lArrSafe[q + 4].toDouble(); val nz = lArrSafe[q + 5].toDouble()
                    val d = (px - lArrSafe[q]) * nx + (py - lArrSafe[q + 1]) * ny + (pz - lArrSafe[q + 2]) * nz
                    if (d >= thL) continue
                    val k2 = thL - d
                    px += k2 * nx; py += k2 * ny; pz += k2 * nz
                    hit = true
                }
            }
            if (hasL) {
                val lArrSafe = lArr!!
                for (p in 0 until nParts) {
                    val j = lc[lp * i + p]
                    if (j < 0) continue
                    val b = sStride * j
                    val nx = lArrSafe[b + 3].toDouble(); val ny = lArrSafe[b + 4].toDouble(); val nz = lArrSafe[b + 5].toDouble()
                    val d = (px - lArrSafe[b]) * nx + (py - lArrSafe[b + 1]) * ny + (pz - lArrSafe[b + 2]) * nz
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
