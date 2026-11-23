package com.example.core.simulation

import kotlin.math.hypot

object ClothSkin {
    fun morphBase(
        out: FloatArray,
        bind: FloatArray,
        targets: Array<FloatArray?>,
        influences: FloatArray
    ): FloatArray {
        bind.copyInto(out)
        for (t in targets.indices) {
            val w = influences[t]
            if (w == 0f) continue
            val d = targets[t] ?: continue
            for (i in out.indices) {
                out[i] += w * d[i]
            }
        }
        return out
    }

    fun skinPositions(
        out: FloatArray,
        base: FloatArray,
        skinIndex: IntArray,
        skinWeight: FloatArray,
        mats: FloatArray,
        list: IntArray? = null
    ): FloatArray {
        val n = list?.size ?: (base.size / 3)
        for (k in 0 until n) {
            val i = list?.get(k) ?: k
            val x = base[3 * i]; val y = base[3 * i + 1]; val z = base[3 * i + 2]
            var ox = 0f; var oy = 0f; var oz = 0f
            for (j in 0 until 4) {
                val w = skinWeight[4 * i + j]
                if (w == 0f) continue
                val m = 16 * skinIndex[4 * i + j]
                ox += w * (mats[m] * x + mats[m + 4] * y + mats[m + 8] * z + mats[m + 12])
                oy += w * (mats[m + 1] * x + mats[m + 5] * y + mats[m + 9] * z + mats[m + 13])
                oz += w * (mats[m + 2] * x + mats[m + 6] * y + mats[m + 10] * z + mats[m + 14])
            }
            out[3 * k] = ox
            out[3 * k + 1] = oy
            out[3 * k + 2] = oz
        }
        return out
    }

    fun skinNormals(
        out: FloatArray,
        normals: FloatArray,
        skinIndex: IntArray,
        skinWeight: FloatArray,
        mats: FloatArray
    ): FloatArray {
        val n = normals.size / 3
        for (i in 0 until n) {
            val x = normals[3 * i]; val y = normals[3 * i + 1]; val z = normals[3 * i + 2]
            var ox = 0f; var oy = 0f; var oz = 0f
            for (j in 0 until 4) {
                val w = skinWeight[4 * i + j]
                if (w == 0f) continue
                val m = 16 * skinIndex[4 * i + j]
                ox += w * (mats[m] * x + mats[m + 4] * y + mats[m + 8] * z)
                oy += w * (mats[m + 1] * x + mats[m + 5] * y + mats[m + 9] * z)
                oz += w * (mats[m + 2] * x + mats[m + 6] * y + mats[m + 10] * z)
            }
            val l = hypot(hypot(ox.toDouble(), oy.toDouble()), oz.toDouble()).toFloat().let { if (it == 0f) 1f else it }
            out[3 * i] = ox / l
            out[3 * i + 1] = oy / l
            out[3 * i + 2] = oz / l
        }
        return out
    }

    fun triNormals(out: FloatArray, x: FloatArray, tris: IntArray): FloatArray {
        out.fill(0f)
        var t = 0
        while (t + 2 < tris.size) {
            val a = 3 * tris[t]
            val b = 3 * tris[t + 1]
            val c = 3 * tris[t + 2]
            val ux = x[b] - x[a]; val uy = x[b + 1] - x[a + 1]; val uz = x[b + 2] - x[a + 2]
            val vx = x[c] - x[a]; val vy = x[c + 1] - x[a + 1]; val vz = x[c + 2] - x[a + 2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            out[a] += nx; out[a + 1] += ny; out[a + 2] += nz
            out[b] += nx; out[b + 1] += ny; out[b + 2] += nz
            out[c] += nx; out[c + 1] += ny; out[c + 2] += nz
            t += 3
        }
        var i = 0
        while (i + 2 < out.size) {
            val l = hypot(hypot(out[i].toDouble(), out[i + 1].toDouble()), out[i + 2].toDouble())
            if (l > 1e-12) {
                val inv = (1.0 / l).toFloat()
                out[i] *= inv; out[i + 1] *= inv; out[i + 2] *= inv
            }
            i += 3
        }
        return out
    }
}
