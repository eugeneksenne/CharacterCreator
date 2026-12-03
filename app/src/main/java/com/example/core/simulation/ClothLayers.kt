package com.example.core.simulation

import kotlin.math.floor
import kotlin.math.hypot

data class LayerPartSource(
    val positions: FloatArray,
    val normals: FloatArray,
    val skinIndex: IntArray,
    val skinWeight: FloatArray,
    val targets: Array<FloatArray?>,
    val list: IntArray
)

data class DrawnLayerMesh(val positions: FloatArray, val normals: FloatArray)

object ClothLayers {
    const val LAYER_SELECT = 0.12f
    const val LAYER_STRIDE = 7
    const val LAYER_PARTS = 6
    private val BODY_LAYER_BONES = Regex("^(pelvis|spine|chest|clavicle|upperarm|lowerarm|thigh|calf|foot|ball|neck)")

    fun bodyLayerMask(
        index: IntArray,
        skinIndex: IntArray,
        skinWeight: FloatArray,
        boneNames: List<String>,
        n: Int
    ): ByteArray {
        val ok = ByteArray(n)
        val drawn = BooleanArray(n)
        for (i in index) drawn[i] = true
        for (v in 0 until n) {
            if (!drawn[v]) continue
            var bj = 0
            var bw = -1f
            var matched = false
            for (q in 0 until 4) {
                val w = skinWeight[4 * v + q]
                if (w > bw) {
                    bw = w
                    bj = skinIndex[4 * v + q]
                }
                if (w >= 0.25f) {
                    val bName = boneNames.getOrElse(skinIndex[4 * v + q]) { "" }
                    if (BODY_LAYER_BONES.containsMatchIn(bName)) {
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                val bName = boneNames.getOrElse(bj) { "" }
                if (BODY_LAYER_BONES.containsMatchIn(bName)) matched = true
            }
            if (matched) ok[v] = 1
        }
        return ok
    }

    fun selectLayerVertices(
        positions: FloatArray,
        freeBind: FloatArray,
        radius: Float = LAYER_SELECT,
        mask: ByteArray? = null
    ): IntArray {
        val grid = HashMap<Long, MutableList<Int>>()
        fun cellKey(x: Int, y: Int, z: Int): Long =
            ((x.toLong() * 73856093L) xor (y.toLong() * 19349663L) xor (z.toLong() * 83492791L))

        val nFree = freeBind.size / 3
        for (i in 0 until nFree) {
            val k = cellKey(
                floor((freeBind[3 * i] / radius).toDouble()).toInt(),
                floor((freeBind[3 * i + 1] / radius).toDouble()).toInt(),
                floor((freeBind[3 * i + 2] / radius).toDouble()).toInt()
            )
            grid.getOrPut(k) { ArrayList() }.add(i)
        }
        val out = ArrayList<Int>()
        val r2 = radius * radius
        val n = positions.size / 3
        for (v in 0 until n) {
            if (mask != null && mask[v].toInt() == 0) continue
            val x = positions[3 * v]
            val y = positions[3 * v + 1]
            val z = positions[3 * v + 2]
            val cx = floor((x / radius).toDouble()).toInt()
            val cy = floor((y / radius).toDouble()).toInt()
            val cz = floor((z / radius).toDouble()).toInt()
            var hit = false
            loop@ for (a in -1..1) {
                for (b in -1..1) {
                    for (c in -1..1) {
                        val l = grid[cellKey(cx + a, cy + b, cz + c)] ?: continue
                        for (i in l) {
                            val dx = freeBind[3 * i] - x
                            val dy = freeBind[3 * i + 1] - y
                            val dz = freeBind[3 * i + 2] - z
                            if (dx * dx + dy * dy + dz * dz < r2) {
                                hit = true
                                break@loop
                            }
                        }
                    }
                }
            }
            if (hit) out.add(v)
        }
        return out.toIntArray()
    }
}

class ClothLayerSet(parts: List<LayerPartSource>) {
    private class PreparedPart(
        val bind: FloatArray,
        val nrm: FloatArray,
        val si: IntArray,
        val sw: FloatArray,
        val targets: Array<FloatArray?>,
        val used: IntArray,
        val base: FloatArray,
        var last: FloatArray?,
        val pos: FloatArray,
        val count: Int,
        val list: IntArray
    )

    private fun pickFloats(src: FloatArray, list: IntArray, w: Int): FloatArray {
        val out = FloatArray(list.size * w)
        for (k in list.indices) {
            val v = list[k]
            System.arraycopy(src, w * v, out, w * k, w)
        }
        return out
    }

    private fun pickInts(src: IntArray, list: IntArray, w: Int): IntArray {
        val out = IntArray(list.size * w)
        for (k in list.indices) {
            val v = list[k]
            System.arraycopy(src, w * v, out, w * k, w)
        }
        return out
    }

    private val pList: List<PreparedPart> = parts.map { p ->
        val m = p.list.size
        val targets = Array(p.targets.size) { ti ->
            val t = p.targets[ti]
            if (t == null) null else {
                val s = pickFloats(t, p.list, 3)
                if (s.any { it != 0f }) s else null
            }
        }
        val usedList = ArrayList<Int>()
        for (ti in targets.indices) if (targets[ti] != null) usedList.add(ti)
        PreparedPart(
            bind = pickFloats(p.positions, p.list, 3),
            nrm = pickFloats(p.normals, p.list, 3),
            si = pickInts(p.skinIndex, p.list, 4),
            sw = pickFloats(p.skinWeight, p.list, 4),
            targets = targets,
            used = usedList.toIntArray(),
            base = FloatArray(m * 3),
            last = null,
            pos = FloatArray(m * 3),
            count = m,
            list = p.list
        )
    }

    val count: Int = pList.sumOf { it.count }
    val out: FloatArray = FloatArray(count * ClothLayers.LAYER_STRIDE)

    fun update(
        matsOf: (Int) -> FloatArray,
        inflOf: (Int) -> FloatArray,
        drawnOf: ((Int) -> DrawnLayerMesh?)? = null
    ): FloatArray {
        var o = 0
        val stride = ClothLayers.LAYER_STRIDE
        for (k in pList.indices) {
            val p = pList[k]
            val dr = drawnOf?.invoke(k)
            if (dr != null) {
                for (i in 0 until p.count) {
                    val v = 3 * p.list[i]
                    val nx = dr.normals[v]; val ny = dr.normals[v + 1]; val nz = dr.normals[v + 2]
                    val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat().let { if (it == 0f) 1f else it }
                    out[o] = dr.positions[v]; out[o + 1] = dr.positions[v + 1]; out[o + 2] = dr.positions[v + 2]
                    out[o + 3] = nx / l; out[o + 4] = ny / l; out[o + 5] = nz / l; out[o + 6] = k.toFloat()
                    o += stride
                }
                continue
            }
            val infl = inflOf(k)
            val prevLast = p.last
            var changed = prevLast == null || prevLast.size != infl.size
            if (!changed && prevLast != null) {
                for (t in p.used) {
                    val w = if (t < infl.size) infl[t] else 0f
                    if (kotlin.math.abs(w - prevLast[t]) > 1e-6f) {
                        changed = true
                        break
                    }
                }
            }
            if (changed) {
                val nl = FloatArray(infl.size) { idx -> infl[idx] }
                p.last = nl
                val masked = Array(p.targets.size) { i ->
                    if (i < nl.size && nl[i] != 0f) p.targets[i] else null
                }
                ClothSkin.morphBase(p.base, p.bind, masked, nl)
            }
            val mats = matsOf(k)
            ClothSkin.skinPositions(p.pos, p.base, p.si, p.sw, mats)
            for (i in 0 until p.count) {
                val x = p.nrm[3 * i]; val y = p.nrm[3 * i + 1]; val z = p.nrm[3 * i + 2]
                var nx = 0f; var ny = 0f; var nz = 0f
                for (j in 0 until 4) {
                    val w = p.sw[4 * i + j]
                    if (w == 0f) continue
                    val b = 16 * p.si[4 * i + j]
                    nx += w * (mats[b] * x + mats[b + 4] * y + mats[b + 8] * z)
                    ny += w * (mats[b + 1] * x + mats[b + 5] * y + mats[b + 9] * z)
                    nz += w * (mats[b + 2] * x + mats[b + 6] * y + mats[b + 10] * z)
                }
                val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat().let { if (it == 0f) 1f else it }
                out[o] = p.pos[3 * i]; out[o + 1] = p.pos[3 * i + 1]; out[o + 2] = p.pos[3 * i + 2]
                out[o + 3] = nx / l; out[o + 4] = ny / l; out[o + 5] = nz / l; out[o + 6] = k.toFloat()
                o += stride
            }
        }
        return out
    }
}
