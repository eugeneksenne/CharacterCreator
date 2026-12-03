package com.example.core.simulation

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object ClothPinSynthesizer {

    fun isClothEligible(slot: String?): Boolean =
        slot != null && slot != "shoes"

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val span = (edge1 - edge0).coerceAtLeast(1e-5f)
        val t = ((x - edge0) / span).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Synthesizes realistic per-vertex structural anchor pin weights [0f..1f] for garments
     * that do not carry a pre-authored _CLOTH_PIN attribute in GLB, using anatomical bone weights
     * and garment seam geometry so shoulders/waistbands hold naturally while hems, sleeves,
     * pant legs, and torsos drape freely under gravity, motion, wind, and collision.
     */
    fun synthesizePins(
        positions: FloatArray,
        indices: IntArray,
        skinIndices: IntArray?,
        skinWeights: FloatArray?,
        boneNames: List<String>,
        slot: String?,
        clothingId: String?
    ): FloatArray {
        val n = positions.size / 3
        if (n == 0) return FloatArray(0)
        if (!isClothEligible(slot)) return FloatArray(n) { 1f }

        // Compute garment bounds across the entire mesh (never clipped to unhidden triangles,
        // otherwise a jacket hiding the waistband of jeans would re-pin the crotch as a fake waistband)
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        val activeVerts = BooleanArray(n)
        if (indices.isNotEmpty()) {
            for (vi in indices) {
                if (vi in 0 until n) activeVerts[vi] = true
            }
        } else {
            activeVerts.fill(true)
        }

        for (v in 0 until n) {
            val y = positions[3 * v + 1]
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        if (!minY.isFinite() || !maxY.isFinite()) return FloatArray(n) { 1f }
        val height = (maxY - minY).coerceAtLeast(1e-4f)

        // Bone index classification
        val collarBones = HashSet<Int>()
        val upperChestBones = HashSet<Int>()
        val waistBones = HashSet<Int>()
        val upperArmBones = HashSet<Int>()
        val lowerArmBones = HashSet<Int>()
        val thighBones = HashSet<Int>()
        val calfBones = HashSet<Int>()
        boneNames.forEachIndexed { idx, name ->
            when {
                name.startsWith("neck") || name == "head" || name.startsWith("clavicle") -> collarBones.add(idx)
                name == "spine_03" -> upperChestBones.add(idx)
                name == "pelvis" || name == "spine_01" -> waistBones.add(idx)
                name.startsWith("upperarm") -> upperArmBones.add(idx)
                name.startsWith("lowerarm") || name.startsWith("hand") -> lowerArmBones.add(idx)
                name.startsWith("thigh") -> thighBones.add(idx)
                name.startsWith("calf") || name.startsWith("foot") -> calfBones.add(idx)
            }
        }

        val idLower = clothingId.orEmpty().lowercase()
        val isOpenSkirt = idLower == "skirt" || idLower.contains("skirt") || idLower == "pleated_midi"

        val out = FloatArray(n)
        for (v in 0 until n) {
            val o = 3 * v
            val x = positions[o]
            val y = positions[o + 1]
            val distFromTop = (maxY - y).coerceAtLeast(0f)
            val yNorm = ((y - minY) / height).coerceIn(0f, 1f)

            var collarW = 0f
            var chestW = 0f
            var waistW = 0f
            var upperArmW = 0f
            var lowerArmW = 0f
            var thighW = 0f
            var calfW = 0f
            if (skinIndices != null && skinWeights != null && 4 * v + 3 < skinIndices.size) {
                val so = 4 * v
                for (k in 0 until 4) {
                    val b = skinIndices[so + k]
                    val bw = skinWeights[so + k]
                    if (bw <= 0f) continue
                    if (b in collarBones) collarW += bw
                    if (b in upperChestBones) chestW += bw
                    if (b in waistBones) waistW += bw
                    if (b in upperArmBones) upperArmW += bw
                    if (b in lowerArmBones) lowerArmW += bw
                    if (b in thighBones) thighW += bw
                    if (b in calfBones) calfW += bw
                }
            }

            out[v] = when (slot) {
                "underwear" -> {
                    val waistAnchor = if (distFromTop <= 0.045f || yNorm >= 0.78f) {
                        1f
                    } else {
                        0.64f + 0.24f * (1f - smoothstep(0.045f, 0.14f, distFromTop))
                    }
                    waistAnchor.coerceIn(0.62f, 1f)
                }

                "bra" -> {
                    val isRimOrBand = distFromTop <= 0.036f || yNorm <= 0.16f || (abs(x) > 0.115f && yNorm > 0.40f)
                    if (isRimOrBand) 1f else 0.62f
                }

                "bottom" -> {
                    val isWaistband = distFromTop <= 0.052f || (waistW > 0.65f && distFromTop <= 0.066f && yNorm >= 0.86f)
                    if (isOpenSkirt) {
                        when {
                            isWaistband -> 1f
                            distFromTop < 0.145f -> 0.82f * (1f - smoothstep(0.052f, 0.145f, distFromTop))
                            else -> 0f
                        }
                    } else {
                        // Tailored pants/jeans/shorts: waistband fixed (1.0), snug hip/pelvis yoke (0.94 -> 0.78)
                        // prevents seat sagging off buttocks while lower thighs/cuffs drape and react to stride/wind.
                        val isShortsLength = height < 0.56f && calfW < 0.10f
                        val isCrotchArea = abs(x) < 0.085f && yNorm in 0.56f..0.86f
                        val legFollow = when {
                            isCrotchArea -> 0.68f
                            isShortsLength -> {
                                // Snug upper thigh tapering to freer hem cuff so shorts cuffs sway naturally
                                val hemRelease = 1f - smoothstep(0.0f, 0.32f, yNorm)
                                (0.74f - 0.18f * hemRelease).coerceIn(0.54f, 0.76f)
                            }
                            else -> (0.72f + 0.14f * calfW).coerceIn(0.68f, 0.86f)
                        }
                        when {
                            isWaistband -> 1f
                            distFromTop < 0.155f -> {
                                val hipSupport = 0.94f - 0.16f * smoothstep(0.052f, 0.155f, distFromTop)
                                max(legFollow, hipSupport)
                            }
                            else -> legFollow
                        }
                    }
                }

                "outerwear", "top" -> {
                    val isCollarShoulder =
                        distFromTop <= 0.088f ||
                            (collarW >= 0.32f && distFromTop <= 0.145f && abs(x) < 0.22f)
                    val isUpperYoke = distFromTop < 0.175f && chestW > 0.15f && upperArmW < 0.45f
                    val isShoulderCap = upperArmW > 0.35f && distFromTop < 0.135f
                    val sleeveFollow = if (lowerArmW > 0.15f || upperArmW > 0.45f) {
                        (0.76f * lowerArmW + 0.42f * upperArmW).coerceIn(0f, 0.84f)
                    } else 0f

                    when {
                        isCollarShoulder -> 1f
                        isUpperYoke -> max(sleeveFollow, 0.72f * (1f - smoothstep(0.088f, 0.175f, distFromTop)))
                        isShoulderCap -> max(sleeveFollow, 0.56f * (1f - smoothstep(0.075f, 0.135f, distFromTop)))
                        else -> sleeveFollow
                    }
                }

                else -> {
                    if (distFromTop <= 0.06f) 1f else 0f
                }
            }
        }

        // Guard: if layering (e.g. jacket over jeans) hid the true waistband/collar ring,
        // anchor the highest visible rim softly (~0.88, < PIN_FIXED) so it holds position without infinite-mass edge ripping
        var activeMaxY = Float.NEGATIVE_INFINITY
        var fixedActiveCount = 0
        for (v in 0 until n) {
            if (!activeVerts[v]) continue
            val y = positions[3 * v + 1]
            if (y > activeMaxY) activeMaxY = y
            if (out[v] >= ClothModel.PIN_FIXED) fixedActiveCount++
        }
        if (fixedActiveCount < 4 && activeMaxY.isFinite()) {
            for (v in 0 until n) {
                if (activeVerts[v] && (activeMaxY - positions[3 * v + 1]) <= 0.032f) {
                    out[v] = max(out[v], 0.88f)
                }
            }
        }

        return out
    }
}
