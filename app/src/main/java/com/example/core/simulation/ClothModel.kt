package com.example.core.simulation

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToLong

data class ClothSimData(
    val count: Int,
    val particles: IntArray,
    val pin: FloatArray,
    val edges: IntArray,
    val bends: IntArray,
    val bendVertical: ByteArray,
    val mirrors: IntArray,
    val tris: IntArray
)

data class ClothModelData(
    val vertexCount: Int,
    val particleCount: Int,
    val vmap: IntArray,
    val rep: IntArray,
    val pin: FloatArray,
    val tris: IntArray,
    val sim: ClothSimData
)

object ClothModel {
    const val PIN_FIXED = 0.999f

    private fun keyOf(p: FloatArray, i: Int): String =
        "${(p[3 * i] * 1e5f).roundToLong()},${(p[3 * i + 1] * 1e5f).roundToLong()},${(p[3 * i + 2] * 1e5f).roundToLong()}"

    fun buildClothModel(
        positions: FloatArray,
        index: IntArray,
        pin: FloatArray?,
        includeAll: Boolean = false
    ): ClothModelData {
        val n = positions.size / 3
        val vmap = IntArray(n)
        val rep = ArrayList<Int>()
        val keys = HashMap<String, Int>(n)
        for (i in 0 until n) {
            val k = keyOf(positions, i)
            var p = keys[k]
            if (p == null) {
                p = rep.size
                keys[k] = p
                rep.add(i)
            }
            vmap[i] = p
        }
        val pCount = rep.size
        val ppin = FloatArray(pCount) { 1f }
        for (i in 0 until n) {
            val w = pin?.get(i) ?: 1f
            ppin[vmap[i]] = min(ppin[vmap[i]], w)
        }
        val trisList = ArrayList<Int>(index.size)
        var tIdx = 0
        while (tIdx + 2 < index.size) {
            val a = vmap[index[tIdx]]
            val b = vmap[index[tIdx + 1]]
            val c = vmap[index[tIdx + 2]]
            if (a != b && b != c && a != c) {
                trisList.add(a); trisList.add(b); trisList.add(c)
            }
            tIdx += 3
        }
        val edgeUse = LinkedHashMap<Long, Int>()
        val pLong = pCount.toLong()
        fun ek(a: Int, b: Int): Long = if (a < b) a * pLong + b else b * pLong + a
        var t = 0
        while (t + 2 < trisList.size) {
            val ta = trisList[t]; val tb = trisList[t + 1]; val tc = trisList[t + 2]
            for ((a, b) in arrayOf(ta to tb, tb to tc, tc to ta)) {
                val k = ek(a, b)
                edgeUse[k] = (edgeUse[k] ?: 0) + 1
            }
            t += 3
        }

        val nbr = Array(pCount) { ArrayList<Int>() }
        data class EdgeInfo(val a: Int, val b: Int, val isOpen: Boolean)
        val allEdges = ArrayList<EdgeInfo>(edgeUse.size)
        for ((k, c) in edgeUse) {
            val a = (k / pLong).toInt()
            val b = (k % pLong).toInt()
            nbr[a].add(b)
            nbr[b].add(a)
            allEdges.add(EdgeInfo(a, b, c == 1))
        }

        fun posX(p: Int) = positions[3 * rep[p]]
        fun posY(p: Int) = positions[3 * rep[p] + 1]
        fun posZ(p: Int) = positions[3 * rep[p] + 2]
        fun free(p: Int) = ppin[p] < PIN_FIXED

        val bendSet = LinkedHashMap<Long, Byte>()
        for (b in 0 until pCount) {
            val bx = posX(b); val by = posY(b); val bz = posZ(b)
            val ns = nbr[b]
            for (i in 0 until ns.size) {
                for (j in i + 1 until ns.size) {
                    val a = ns[i]; val c = ns[j]
                    if (!free(a) && !free(b) && !free(c)) continue
                    val ux = posX(a) - bx; val uy = posY(a) - by; val uz = posZ(a) - bz
                    val vx = posX(c) - bx; val vy = posY(c) - by; val vz = posZ(c) - bz
                    val lu = hypot(hypot(ux.toDouble(), uy.toDouble()), uz.toDouble())
                    val lv = hypot(hypot(vx.toDouble(), vy.toDouble()), vz.toDouble())
                    if (lu < 1e-6 || lv < 1e-6) continue
                    val cosA = (ux * vx + uy * vy + uz * vz) / (lu * lv)
                    if (cosA > -0.866) continue
                    val k = ek(a, c)
                    if (k in edgeUse || k in bendSet) continue
                    val dx = posX(c) - posX(a)
                    val dy = posY(c) - posY(a)
                    val dz = posZ(c) - posZ(a)
                    val l = hypot(hypot(dx.toDouble(), dy.toDouble()), dz.toDouble())
                    bendSet[k] = if (abs(dy) / l > 0.7) 1.toByte() else 0.toByte()
                }
            }
        }

        val inSim = IntArray(pCount) { -1 }
        val simList = ArrayList<Int>()
        fun addSim(p: Int) {
            if (inSim[p] < 0) {
                inSim[p] = simList.size
                simList.add(p)
            }
        }
        for (p in 0 until pCount) if (includeAll || free(p)) addSim(p)
        for (e in allEdges) if (includeAll || free(e.a) || free(e.b)) { addSim(e.a); addSim(e.b) }
        for (k in bendSet.keys) { addSim((k / pLong).toInt()); addSim((k % pLong).toInt()) }

        val sCount = simList.size
        val edges = ArrayList<Int>()
        for (e in allEdges) if (includeAll || free(e.a) || free(e.b)) {
            edges.add(inSim[e.a]); edges.add(inSim[e.b])
        }
        val bends = ArrayList<Int>(bendSet.size * 2)
        val bendVert = ArrayList<Byte>(bendSet.size)
        for ((k, vert) in bendSet) {
            bends.add(inSim[(k / pLong).toInt()])
            bends.add(inSim[(k % pLong).toInt()])
            bendVert.add(vert)
        }
        val simTris = ArrayList<Int>()
        t = 0
        while (t + 2 < trisList.size) {
            val a = inSim[trisList[t]]
            val b = inSim[trisList[t + 1]]
            val c = inSim[trisList[t + 2]]
            if (a >= 0 && b >= 0 && c >= 0) {
                simTris.add(a); simTris.add(b); simTris.add(c)
            }
            t += 3
        }

        val open = BooleanArray(pCount)
        for (e in allEdges) if (e.isOpen) { open[e.a] = true; open[e.b] = true }
        val cand = ArrayList<Int>()
        val right = ArrayList<Int>()
        for (p in 0 until pCount) {
            if (open[p] && inSim[p] >= 0) {
                val px = posX(p)
                if (px > 0f && px < 0.12f) cand.add(p)
                else if (px < 0f && px > -0.12f) right.add(p)
            }
        }
        val mirrors = ArrayList<Int>()
        for (l in cand) {
            val lx = posX(l); val ly = posY(l); val lz = posZ(l)
            var best = -1
            var bd = 0.02
            for (r in right) {
                val d = hypot(hypot((lx + posX(r)).toDouble(), (ly - posY(r)).toDouble()), (lz - posZ(r)).toDouble())
                if (d < bd) { bd = d; best = r }
            }
            if (best >= 0 && (free(l) || free(best))) {
                mirrors.add(inSim[l]); mirrors.add(inSim[best])
            }
        }

        val simPin = FloatArray(sCount) { s -> ppin[simList[s]] }
        return ClothModelData(
            vertexCount = n,
            particleCount = pCount,
            vmap = vmap,
            rep = rep.toIntArray(),
            pin = ppin,
            tris = trisList.toIntArray(),
            sim = ClothSimData(
                count = sCount,
                particles = simList.toIntArray(),
                pin = simPin,
                edges = edges.toIntArray(),
                bends = bends.toIntArray(),
                bendVertical = bendVert.toByteArray(),
                mirrors = mirrors.toIntArray(),
                tris = simTris.toIntArray()
            )
        )
    }

    fun restLengths(pairs: IntArray, x: FloatArray): FloatArray {
        val count = pairs.size / 2
        val out = FloatArray(count)
        for (k in 0 until count) {
            val a = pairs[2 * k]
            val b = pairs[2 * k + 1]
            out[k] = hypot(
                hypot((x[3 * a] - x[3 * b]).toDouble(), (x[3 * a + 1] - x[3 * b + 1]).toDouble()),
                (x[3 * a + 2] - x[3 * b + 2]).toDouble()
            ).toFloat()
        }
        return out
    }

    fun mirrorRest(mirrors: IntArray, x: FloatArray): FloatArray {
        val count = mirrors.size / 2
        return FloatArray(count) { k -> x[3 * mirrors[2 * k]] - x[3 * mirrors[2 * k + 1]] }
    }
}
