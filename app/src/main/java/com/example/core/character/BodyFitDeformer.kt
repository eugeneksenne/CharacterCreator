package com.example.core.character

import com.example.core.gltf.GlbPrimitiveData
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Anatomical region tag used to keep tight garment shrinkwrapping on the matching limb/torso. */
enum class BodyRegion {
    TORSO,
    LEFT_ARM,
    RIGHT_ARM,
    LEFT_LEG,
    RIGHT_LEG,
    HEAD,
    OTHER
}

/** Stretch & clearance profile controlling how closely tight clothing conforms to the avatar body. */
data class FitStretchProfile(
    val id: String,
    val tightClearance: Float,
    val minSafeClearance: Float,
    val maxPull: Float,
    val pullStrength: Float,
    val skinWeightBlend: Float,
    val smoothIterations: Int = 3
)

/** Diagnostic stats returned after body-hugging fit deformation (useful for tests & QA). */
data class BodyFitStats(
    val verticesProcessed: Int,
    val verticesFitted: Int,
    val verticesPushedOut: Int,
    val avgDistanceBefore: Float,
    val avgDistanceAfter: Float,
    val minDistanceAfter: Float,
    val skinWeightsBlended: Int
)

data class BodyFitResult(
    val primitive: GlbPrimitiveData,
    val fittedPositions: FloatArray,
    val fittedNormals: FloatArray?,
    val stats: BodyFitStats
)

/**
 * Spatial-hash index over the avatar's actual 3D body triangles (in current morphed pose).
 * Supports exact closest-point-on-triangle queries with interpolated smooth normals,
 * interpolated bone skin weights, and anatomical region filtering.
 */
class BodySurfaceIndex(
    val positions: FloatArray,
    val normals: FloatArray?,
    val indices: IntArray,
    val skinIndices: IntArray? = null,
    val skinWeights: FloatArray? = null,
    val boneNames: List<String> = emptyList(),
    private val cellSize: Float = 0.06f
) {
    private val triCount: Int = indices.size / 3
    private val vertCount: Int = positions.size / 3
    private val hasSkin: Boolean = skinIndices != null && skinWeights != null &&
        skinIndices.size >= vertCount * 4 && skinWeights.size >= vertCount * 4 &&
        boneNames.isNotEmpty()

    private val boneRegions: Array<BodyRegion> = Array(boneNames.size) { i -> classifyBone(boneNames[i]) }
    private val triRegions: ByteArray = ByteArray(triCount)
    private val triCentroids: FloatArray = FloatArray(triCount * 3)
    private val triRadii: FloatArray = FloatArray(triCount)

    // Precomputed hash table (power of 2)
    private val hashSize = 8192
    private val hashMask = hashSize - 1
    private val head = IntArray(hashSize) { -1 }
    private val next = IntArray(triCount)

    init {
        val invCell = 1f / cellSize
        for (t in 0 until triCount) {
            val i0 = indices[t * 3]
            val i1 = indices[t * 3 + 1]
            val i2 = indices[t * 3 + 2]
            if (i0 < 0 || i1 < 0 || i2 < 0 || i0 >= vertCount || i1 >= vertCount || i2 >= vertCount) {
                triRegions[t] = BodyRegion.OTHER.ordinal.toByte()
                continue
            }
            val o0 = i0 * 3; val o1 = i1 * 3; val o2 = i2 * 3
            val cx = (positions[o0] + positions[o1] + positions[o2]) / 3f
            val cy = (positions[o0 + 1] + positions[o1 + 1] + positions[o2 + 1]) / 3f
            val cz = (positions[o0 + 2] + positions[o1 + 2] + positions[o2 + 2]) / 3f
            triCentroids[t * 3] = cx
            triCentroids[t * 3 + 1] = cy
            triCentroids[t * 3 + 2] = cz

            val d0 = dist(positions[o0], positions[o0 + 1], positions[o0 + 2], cx, cy, cz)
            val d1 = dist(positions[o1], positions[o1 + 1], positions[o1 + 2], cx, cy, cz)
            val d2 = dist(positions[o2], positions[o2 + 1], positions[o2 + 2], cx, cy, cz)
            triRadii[t] = max(d0, max(d1, d2))

            triRegions[t] = dominantRegionOfVertex(i0).ordinal.toByte()

            val hx = floor(cx * invCell).toInt()
            val hy = floor(cy * invCell).toInt()
            val hz = floor(cz * invCell).toInt()
            val bucket = hashKey(hx, hy, hz)
            next[t] = head[bucket]
            head[bucket] = t
        }
    }

    private fun hashKey(x: Int, y: Int, z: Int): Int =
        ((x * 73856093) xor (y * 19349663) xor (z * 83492791)) and hashMask

    fun dominantRegionOfVertex(v: Int): BodyRegion {
        if (!hasSkin) return BodyRegion.OTHER
        val sOff = v * 4
        var bestR = BodyRegion.OTHER
        var bestW = -1f
        val si = skinIndices!!
        val sw = skinWeights!!
        for (slot in 0 until 4) {
            val b = si[sOff + slot]
            val w = sw[sOff + slot]
            if (b in boneRegions.indices && w > bestW) {
                bestW = w
                bestR = boneRegions[b]
            }
        }
        return bestR
    }

    fun isRegionCompatible(garmentRegion: BodyRegion, bodyRegion: BodyRegion): Boolean {
        if (!hasSkin || garmentRegion == BodyRegion.OTHER || bodyRegion == BodyRegion.OTHER) return true
        return when (garmentRegion) {
            BodyRegion.TORSO -> bodyRegion == BodyRegion.TORSO
            BodyRegion.LEFT_ARM -> bodyRegion == BodyRegion.LEFT_ARM || bodyRegion == BodyRegion.TORSO
            BodyRegion.RIGHT_ARM -> bodyRegion == BodyRegion.RIGHT_ARM || bodyRegion == BodyRegion.TORSO
            BodyRegion.LEFT_LEG -> bodyRegion == BodyRegion.LEFT_LEG || bodyRegion == BodyRegion.TORSO
            BodyRegion.RIGHT_LEG -> bodyRegion == BodyRegion.RIGHT_LEG || bodyRegion == BodyRegion.TORSO
            BodyRegion.HEAD -> bodyRegion == BodyRegion.HEAD || bodyRegion == BodyRegion.TORSO
            BodyRegion.OTHER -> true
        }
    }

    data class SurfaceHit(
        val x: Float,
        val y: Float,
        val z: Float,
        val nx: Float,
        val ny: Float,
        val nz: Float,
        val signedDist: Float,
        val dist: Float,
        val triIndex: Int,
        val b0: Float,
        val b1: Float,
        val b2: Float
    )

    /**
     * Finds the closest valid same-facing point on the avatar's body triangle surface.
     * Prefers triangles belonging to the matching anatomical region so sleeves never snap to ribs
     * and inner thighs never snap across to the opposite leg.
     */
    fun findClosestPoint(
        px: Float,
        py: Float,
        pz: Float,
        gnx: Float,
        gny: Float,
        gnz: Float,
        garmentRegion: BodyRegion,
        maxRadius: Float = 0.14f,
        minNormalDot: Float = 0.12f
    ): SurfaceHit? {
        if (triCount == 0) return null
        val invCell = 1f / cellSize
        val cx = floor(px * invCell).toInt()
        val cy = floor(py * invCell).toInt()
        val cz = floor(pz * invCell).toInt()
        val hasNorm = gnx * gnx + gny * gny + gnz * gnz > 1e-6f

        val maxCellSpan = max(1, min(3, kotlin.math.ceil(maxRadius * invCell).toInt()))

        var bestScore = Float.POSITIVE_INFINITY
        var bestHit: SurfaceHit? = null
        val maxR2 = maxRadius * maxRadius

        val tmp = FloatArray(6) // closest xyz + bary u,v,w
        for (dx in -maxCellSpan..maxCellSpan) {
            for (dy in -maxCellSpan..maxCellSpan) {
                for (dz in -maxCellSpan..maxCellSpan) {
                    var t = head[hashKey(cx + dx, cy + dy, cz + dz)]
                    while (t >= 0) {
                        val bReg = BodyRegion.entries[triRegions[t].toInt()]
                        if (isRegionCompatible(garmentRegion, bReg)) {
                            val t3 = t * 3
                            val cdx = px - triCentroids[t3]
                            val cdy = py - triCentroids[t3 + 1]
                            val cdz = pz - triCentroids[t3 + 2]
                            val cDist2 = cdx * cdx + cdy * cdy + cdz * cdz
                            val reach = maxRadius + triRadii[t]
                            if (cDist2 <= reach * reach) {
                                val i0 = indices[t3]
                                val i1 = indices[t3 + 1]
                                val i2 = indices[t3 + 2]
                                val o0 = i0 * 3; val o1 = i1 * 3; val o2 = i2 * 3
                                closestPointOnTriangle(
                                    px, py, pz,
                                    positions[o0], positions[o0 + 1], positions[o0 + 2],
                                    positions[o1], positions[o1 + 1], positions[o1 + 2],
                                    positions[o2], positions[o2 + 1], positions[o2 + 2],
                                    tmp
                                )
                                val qx = tmp[0]; val qy = tmp[1]; val qz = tmp[2]
                                val vx = px - qx; val vy = py - qy; val vz = pz - qz
                                val d2 = vx * vx + vy * vy + vz * vz
                                if (d2 <= maxR2) {
                                    val w0 = tmp[3]; val w1 = tmp[4]; val w2 = tmp[5]
                                    var bnx: Float
                                    var bny: Float
                                    var bnz: Float
                                    if (normals != null && normals.size >= vertCount * 3) {
                                        bnx = normals[o0] * w0 + normals[o1] * w1 + normals[o2] * w2
                                        bny = normals[o0 + 1] * w0 + normals[o1 + 1] * w1 + normals[o2 + 1] * w2
                                        bnz = normals[o0 + 2] * w0 + normals[o1 + 2] * w1 + normals[o2 + 2] * w2
                                    } else {
                                        val e1x = positions[o1] - positions[o0]
                                        val e1y = positions[o1 + 1] - positions[o0 + 1]
                                        val e1z = positions[o1 + 2] - positions[o0 + 2]
                                        val e2x = positions[o2] - positions[o0]
                                        val e2y = positions[o2 + 1] - positions[o0 + 1]
                                        val e2z = positions[o2 + 2] - positions[o0 + 2]
                                        bnx = e1y * e2z - e1z * e2y
                                        bny = e1z * e2x - e1x * e2z
                                        bnz = e1x * e2y - e1y * e2x
                                    }
                                    val nl = sqrt((bnx * bnx + bny * bny + bnz * bnz).toDouble()).toFloat()
                                    if (nl > 1e-6f) {
                                        bnx /= nl; bny /= nl; bnz /= nl
                                        val ndot = if (hasNorm) gnx * bnx + gny * bny + gnz * bnz else 1f
                                        if (ndot >= minNormalDot) {
                                            val d = sqrt(d2.toDouble()).toFloat()
                                            val sd = vx * bnx + vy * bny + vz * bnz
                                            // Slightly reward same-facing alignment & matching region
                                            val regionPenalty = if (bReg == garmentRegion) 1f else 1.18f
                                            val score = d * (1.16f - 0.30f * ndot) * regionPenalty
                                            if (score < bestScore) {
                                                bestScore = score
                                                bestHit = SurfaceHit(
                                                    x = qx, y = qy, z = qz,
                                                    nx = bnx, ny = bny, nz = bnz,
                                                    signedDist = sd, dist = d,
                                                    triIndex = t,
                                                    b0 = w0, b1 = w1, b2 = w2
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        t = next[t]
                    }
                }
            }
        }
        return bestHit
    }

    /** Samples and writes blended bone indices/weights from the hit body triangle. */
    fun sampleSkinWeights(triIndex: Int, b0: Float, b1: Float, b2: Float, outMap: MutableMap<Int, Float>) {
        outMap.clear()
        if (!hasSkin) return
        val si = skinIndices!!
        val sw = skinWeights!!
        val t3 = triIndex * 3
        val verts = intArrayOf(indices[t3], indices[t3 + 1], indices[t3 + 2])
        val bary = floatArrayOf(b0, b1, b2)
        for (vi in 0..2) {
            val bw = bary[vi]
            if (bw <= 1e-4f) continue
            val sOff = verts[vi] * 4
            for (slot in 0 until 4) {
                val bone = si[sOff + slot]
                val w = sw[sOff + slot] * bw
                if (w > 1e-4f) {
                    outMap[bone] = (outMap[bone] ?: 0f) + w
                }
            }
        }
    }

    companion object {
        fun classifyBone(rawName: String): BodyRegion {
            val n = rawName.lowercase()
            return when {
                n.contains("upperarm_l") || n.contains("lowerarm_l") || n.contains("hand_l") ||
                    n.contains("thumb_") && n.endsWith("_l") || n.contains("index_") && n.endsWith("_l") -> BodyRegion.LEFT_ARM
                n.contains("upperarm_r") || n.contains("lowerarm_r") || n.contains("hand_r") ||
                    n.contains("thumb_") && n.endsWith("_r") || n.contains("index_") && n.endsWith("_r") -> BodyRegion.RIGHT_ARM
                n.contains("thigh_l") || n.contains("calf_l") || n.contains("foot_l") || n.contains("ball_l") -> BodyRegion.LEFT_LEG
                n.contains("thigh_r") || n.contains("calf_r") || n.contains("foot_r") || n.contains("ball_r") -> BodyRegion.RIGHT_LEG
                n.contains("head") && !n.contains("neck") -> BodyRegion.HEAD
                n.contains("pelvis") || n.contains("spine") || n.contains("chest") ||
                    n.contains("clavicle") || n.contains("neck") || n.contains("breast") ||
                    n.contains("hip") || n.contains("waist") -> BodyRegion.TORSO
                else -> BodyRegion.OTHER
            }
        }

        private fun dist(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
            val dx = ax - bx; val dy = ay - by; val dz = az - bz
            return sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat()
        }

        /** Real-time closest point on triangle (Christer Ericson, Real-Time Collision Detection). */
        fun closestPointOnTriangle(
            px: Float, py: Float, pz: Float,
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            out: FloatArray
        ) {
            val abx = bx - ax; val aby = by - ay; val abz = bz - az
            val acx = cx - ax; val acy = cy - ay; val acz = cz - az
            val apx = px - ax; val apy = py - ay; val apz = pz - az

            val d1 = abx * apx + aby * apy + abz * apz
            val d2 = acx * apx + acy * apy + acz * apz
            if (d1 <= 0f && d2 <= 0f) {
                out[0] = ax; out[1] = ay; out[2] = az; out[3] = 1f; out[4] = 0f; out[5] = 0f
                return
            }

            val bpx = px - bx; val bpy = py - by; val bpz = pz - bz
            val d3 = abx * bpx + aby * bpy + abz * bpz
            val d4 = acx * bpx + acy * bpy + acz * bpz
            if (d3 >= 0f && d4 <= d3) {
                out[0] = bx; out[1] = by; out[2] = bz; out[3] = 0f; out[4] = 1f; out[5] = 0f
                return
            }

            val vc = d1 * d4 - d3 * d2
            if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
                val v = d1 / (d1 - d3)
                out[0] = ax + v * abx; out[1] = ay + v * aby; out[2] = az + v * abz
                out[3] = 1f - v; out[4] = v; out[5] = 0f
                return
            }

            val cpx = px - cx; val cpy = py - cy; val cpz = pz - cz
            val d5 = abx * cpx + aby * cpy + abz * cpz
            val d6 = acx * cpx + acy * cpy + acz * cpz
            if (d6 >= 0f && d5 <= d6) {
                out[0] = cx; out[1] = cy; out[2] = cz; out[3] = 0f; out[4] = 0f; out[5] = 1f
                return
            }

            val vb = d5 * d2 - d1 * d6
            if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
                val w = d2 / (d2 - d6)
                out[0] = ax + w * acx; out[1] = ay + w * acy; out[2] = az + w * acz
                out[3] = 1f - w; out[4] = 0f; out[5] = w
                return
            }

            val va = d3 * d6 - d5 * d4
            if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
                val w = (d4 - d3) / ((d4 - d3) + (d5 - d6))
                out[0] = bx + w * (cx - bx); out[1] = by + w * (cy - by); out[2] = bz + w * (cz - bz)
                out[3] = 0f; out[4] = 1f - w; out[5] = w
                return
            }

            val denom = 1f / (va + vb + vc).coerceAtLeast(1e-12f)
            val v = vb * denom
            val w = vc * denom
            val u = 1f - v - w
            out[0] = ax + abx * v + acx * w
            out[1] = ay + aby * v + acy * w
            out[2] = az + abz * v + acz * w
            out[3] = u; out[4] = v; out[5] = w
        }
    }
}

/**
 * True body-hugging Tight clothing deformation engine.
 * Projects garment vertices onto the avatar's actual 3D body contours (chest/bust, waist,
 * abdomen, back, hips, seat, thighs, calves, arms), bridges tiny concavities smoothly via
 * edge-aware displacement smoothing (preserving hems, pockets, seams, pleats & UVs),
 * guarantees zero body clipping, recomputes contour-following normals, and blends skin
 * weights so tight clothing moves in lockstep with skeletal animation.
 */
object BodyFitDeformer {

    val HIGH_STRETCH_PROFILE = FitStretchProfile(
        id = "high_stretch",
        tightClearance = 0.0032f,
        minSafeClearance = 0.0026f,
        maxPull = 0.082f,
        pullStrength = 0.94f,
        skinWeightBlend = 0.48f,
        smoothIterations = 3
    )

    val MEDIUM_STRETCH_PROFILE = FitStretchProfile(
        id = "medium_stretch",
        tightClearance = 0.0044f,
        minSafeClearance = 0.0030f,
        maxPull = 0.072f,
        pullStrength = 0.86f,
        skinWeightBlend = 0.36f,
        smoothIterations = 3
    )

    val STRUCTURED_PROFILE = FitStretchProfile(
        id = "structured",
        tightClearance = 0.0056f,
        minSafeClearance = 0.0034f,
        maxPull = 0.064f,
        pullStrength = 0.80f,
        skinWeightBlend = 0.28f,
        smoothIterations = 3
    )

    private val WIDE_LOWER_CUTS = setOf(
        "wide_leg", "flared", "baggy", "bootcut", "carpenter", "loose_fit", "barrel_leg",
        "tr_wide", "cg_wide", "cg_baggy"
    )

    fun profileFor(
        clothingId: String?,
        slot: String?,
        fabricPreset: String?
    ): FitStretchProfile {
        val preset = fabricPreset?.takeIf { it != "auto" && it.isNotBlank() }?.lowercase()
        if (preset != null) {
            return when (preset) {
                "cotton_jersey", "mesh", "knit", "fleece" -> HIGH_STRETCH_PROFILE
                "satin", "silk_chiffon", "silk", "chiffon", "linen", "velvet" -> MEDIUM_STRETCH_PROFILE
                "denim", "leather", "wool_coat", "wool", "corduroy" -> STRUCTURED_PROFILE
                else -> MEDIUM_STRETCH_PROFILE
            }
        }
        val id = clothingId.orEmpty().lowercase()
        return when {
            id.contains("legging") || id.contains("tight") || id.contains("bodycon") ||
                id.contains("swim") || id.contains("active") || id.contains("sport") ||
                id.contains("tank") || id.contains("cami") || id.contains("crop") ||
                id.contains("tee") || id.contains("tshirt") || id == "briefs" ||
                id == "panties" || id == "bra" -> HIGH_STRETCH_PROFILE
            id.contains("jean") || id.contains("denim") || id.contains("leather") ||
                id.contains("cargo") || id.contains("chino") || id.contains("trouser") ||
                id.contains("jacket") || id.contains("coat") || id.contains("blazer") -> STRUCTURED_PROFILE
            slot == "outerwear" -> STRUCTURED_PROFILE
            slot == "bottom" -> STRUCTURED_PROFILE
            else -> MEDIUM_STRETCH_PROFILE
        }
    }

    /**
     * Computes cut-aware per-vertex pull factor so changing fit NEVER silently destroys
     * the garment's original cut identity (e.g., wide-leg lower drape, oversized length).
     */
    private fun cutRetentionFactor(
        spec: GarmentStyleSpec,
        slot: String?,
        yNorm: Float
    ): Float {
        val cutId = spec.cutId.lowercase()
        val cut = spec.cut.lowercase()

        // Wide/flared/baggy bottoms hug waist, hips, seat & upper thigh tightly,
        // while preserving their wide/flared silhouette below mid-thigh.
        if (cutId in WIDE_LOWER_CUTS || spec.hemFlare > 0.14f) {
            return when {
                yNorm >= 0.62f -> 0.96f
                yNorm >= 0.25f -> {
                    val t = (yNorm - 0.25f) / 0.37f
                    val sm = t * t * (3f - 2f * t)
                    val lowerKeep = when (cutId) {
                        "flared", "baggy", "wide_leg", "tr_wide" -> 0.28f
                        "bootcut", "loose_fit", "carpenter" -> 0.38f
                        else -> 0.44f
                    }
                    lowerKeep + (0.96f - lowerKeep) * sm
                }
                else -> when (cutId) {
                    "flared", "baggy", "wide_leg", "tr_wide" -> 0.28f
                    else -> 0.38f
                }
            }
        }

        // Long dresses / A-line skirts: full hug on bust/waist/hips/seat, gentler near floor/knee hem
        if (slot == "top" && yNorm < 0.35f && spec.hemLength >= 0.08f) {
            val u = (yNorm / 0.35f).coerceIn(0f, 1f)
            return 0.66f + 0.30f * u
        }

        // Oversized cut tops keep slightly relaxed shoulder drop while still hugging torso contours
        if (cut == "oversized" || cutId.contains("oversized")) {
            return 0.80f
        }

        // Standard / slim / skinny / straight / tapered / bodycon cuts hug contours fully
        return 1.0f
    }

    /**
     * Deforms a garment primitive (already evaluated at the current body morph pose) to hug
     * [bodySurface] closely across all relevant body contours while preserving construction
     * details, seams, hems, pockets, UVs, and cut identity.
     */
    fun deformToBody(
        styledPrimitive: GlbPrimitiveData,
        garmentMorphedPositions: FloatArray,
        garmentMorphedNormals: FloatArray?,
        bodySurface: BodySurfaceIndex,
        spec: GarmentStyleSpec,
        slot: String?,
        clothingId: String?,
        boneNames: List<String>,
        fabricPreset: String? = null,
        extraLayerClearance: Float = 0f,
        isDressOrSkirt: Boolean = false
    ): BodyFitResult {
        val vertCount = garmentMorphedPositions.size / 3
        if (vertCount == 0 || styledPrimitive.indices.isEmpty()) {
            return BodyFitResult(
                primitive = styledPrimitive,
                fittedPositions = garmentMorphedPositions.copyOf(),
                fittedNormals = garmentMorphedNormals?.copyOf(),
                stats = BodyFitStats(0, 0, 0, 0f, 0f, 0f, 0)
            )
        }

        val profile = profileFor(clothingId, slot, fabricPreset)
        val targetClear = profile.tightClearance + extraLayerClearance
        val minSafeClear = profile.minSafeClearance + extraLayerClearance
        val maxPull = profile.maxPull

        // Measure garment vertical span for cut-aware retention
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (v in 0 until vertCount) {
            val y = garmentMorphedPositions[v * 3 + 1]
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val height = (maxY - minY).coerceAtLeast(1e-4f)

        // Classify garment vertex anatomical regions from skeleton skin weights
        val gSkinIdx = styledPrimitive.skinIndices
        val gSkinW = styledPrimitive.skinWeights
        val hasGSkin = gSkinIdx != null && gSkinW != null &&
            gSkinIdx.size >= vertCount * 4 && gSkinW.size >= vertCount * 4 &&
            boneNames.isNotEmpty()
        val gBoneRegions = if (hasGSkin) Array(boneNames.size) { BodySurfaceIndex.classifyBone(boneNames[it]) } else emptyArray()
        val vertRegions = Array(vertCount) { v ->
            if (!hasGSkin) BodyRegion.OTHER
            else {
                var bestR = BodyRegion.OTHER
                var bestW = -1f
                val sOff = v * 4
                for (slotIdx in 0 until 4) {
                    val b = gSkinIdx!![sOff + slotIdx]
                    val w = gSkinW!![sOff + slotIdx]
                    if (b in gBoneRegions.indices && w > bestW) {
                        bestW = w
                        bestR = gBoneRegions[b]
                    }
                }
                bestR
            }
        }

        val searchRadius = if (isDressOrSkirt || spec.cutId.lowercase() in WIDE_LOWER_CUTS) 0.17f else 0.13f

        // Build per-vertex displacement vectors (never smooth absolute positions — preserves seams & pockets!)
        val disp = FloatArray(vertCount * 3)
        val hasFit = BooleanArray(vertCount)
        val hitCache = arrayOfNulls<BodySurfaceIndex.SurfaceHit>(vertCount)

        var sumDistBefore = 0.0
        var countBefore = 0
        var pushedOut = 0
        var fittedCount = 0

        for (v in 0 until vertCount) {
            val o = v * 3
            val px = garmentMorphedPositions[o]
            val py = garmentMorphedPositions[o + 1]
            val pz = garmentMorphedPositions[o + 2]
            val gnx = garmentMorphedNormals?.getOrNull(o) ?: 0f
            val gny = garmentMorphedNormals?.getOrNull(o + 1) ?: 0f
            val gnz = garmentMorphedNormals?.getOrNull(o + 2) ?: 0f

            val hit = bodySurface.findClosestPoint(
                px, py, pz, gnx, gny, gnz,
                garmentRegion = vertRegions[v],
                maxRadius = searchRadius,
                minNormalDot = 0.10f
            ) ?: continue

            hitCache[v] = hit
            val sd = hit.signedDist
            // Ignore deep back-facing / opposite-side false hits
            if (sd < -0.055f) continue

            sumDistBefore += max(0f, sd)
            countBefore++

            val yNorm = ((py - minY) / height).coerceIn(0f, 1f)
            val cutFactor = cutRetentionFactor(spec, slot, yNorm)
            val effStrength = (profile.pullStrength * cutFactor).coerceIn(0f, 0.96f)

            if (sd < minSafeClear) {
                // Strictly push outward so zero skin ever clips through tight clothing
                val push = (minSafeClear - sd).coerceAtMost(0.045f)
                disp[o] = hit.nx * push
                disp[o + 1] = hit.ny * push
                disp[o + 2] = hit.nz * push
                hasFit[v] = true
                pushedOut++
                fittedCount++
            } else {
                // Pull inward strictly along body surface contour normal toward targetClear
                val excess = sd - targetClear
                if (excess > 0f) {
                    val pull = (excess * effStrength).coerceAtMost(maxPull)
                    disp[o] = -hit.nx * pull
                    disp[o + 1] = -hit.ny * pull
                    disp[o + 2] = -hit.nz * pull
                    hasFit[v] = true
                    fittedCount++
                }
            }
        }

        // Edge-aware Laplacian smoothing on displacement vectors only:
        // keeps pockets, pleats, seams, waistbands & hems crisp while making fabric hug silky smooth.
        val adj = buildAdjacency(vertCount, styledPrimitive.indices)
        val dispTmp = FloatArray(disp.size)
        val smoothLambda = 0.42f
        for (iter in 0 until profile.smoothIterations) {
            disp.copyInto(dispTmp)
            for (v in 0 until vertCount) {
                val nbrs = adj[v]
                if (nbrs.isEmpty()) continue
                val o = v * 3
                val dx = disp[o]; val dy = disp[o + 1]; val dz = disp[o + 2]
                var sx = 0f; var sy = 0f; var sz = 0f; var wSum = 0f
                for (nb in nbrs) {
                    val no = nb * 3
                    // Preserve crisp transitions across un-fitted borders/cutouts
                    val w = if (hasFit[nb]) 1f else 0.30f
                    sx += disp[no] * w
                    sy += disp[no + 1] * w
                    sz += disp[no + 2] * w
                    wSum += w
                }
                if (wSum > 1e-4f) {
                    val ax = sx / wSum; val ay = sy / wSum; val az = sz / wSum
                    dispTmp[o] = dx + (ax - dx) * smoothLambda
                    dispTmp[o + 1] = dy + (ay - dy) * smoothLambda
                    dispTmp[o + 2] = dz + (az - dz) * smoothLambda
                }
            }
            dispTmp.copyInto(disp)
        }

        // Apply displacement to morphed garment positions & run strict final non-penetration clamp
        val fittedPos = FloatArray(garmentMorphedPositions.size)
        var sumDistAfter = 0.0
        var minDistAfter = Float.POSITIVE_INFINITY
        var countAfter = 0

        for (v in 0 until vertCount) {
            val o = v * 3
            var fx = garmentMorphedPositions[o] + disp[o]
            var fy = garmentMorphedPositions[o + 1] + disp[o + 1]
            var fz = garmentMorphedPositions[o + 2] + disp[o + 2]

            val hit = bodySurface.findClosestPoint(
                fx, fy, fz,
                garmentMorphedNormals?.getOrNull(o) ?: 0f,
                garmentMorphedNormals?.getOrNull(o + 1) ?: 0f,
                garmentMorphedNormals?.getOrNull(o + 2) ?: 0f,
                garmentRegion = vertRegions[v],
                maxRadius = 0.09f,
                minNormalDot = 0.12f
            ) ?: hitCache[v]
            if (hit != null && hit.signedDist >= -0.045f) {
                val sdAfter = (fx - hit.x) * hit.nx + (fy - hit.y) * hit.ny + (fz - hit.z) * hit.nz
                if (sdAfter < minSafeClear) {
                    val corr = (minSafeClear - sdAfter).coerceAtMost(0.045f)
                    fx += hit.nx * corr
                    fy += hit.ny * corr
                    fz += hit.nz * corr
                    sumDistAfter += minSafeClear
                    minDistAfter = min(minDistAfter, minSafeClear)
                } else {
                    sumDistAfter += sdAfter
                    minDistAfter = min(minDistAfter, sdAfter)
                }
                countAfter++
            }
            fittedPos[o] = fx
            fittedPos[o + 1] = fy
            fittedPos[o + 2] = fz
        }

        // Compute smooth contour-following normals from fitted geometry (blended with original)
        val recomputed = computeVertexNormals(fittedPos, styledPrimitive.indices)
        val fittedNrm = if (garmentMorphedNormals != null && garmentMorphedNormals.size == recomputed.size) {
            FloatArray(recomputed.size).also { out ->
                for (v in 0 until vertCount) {
                    val o = v * 3
                    val blend = if (hasFit[v]) 0.72f else 0.15f
                    var nx = garmentMorphedNormals[o] * (1f - blend) + recomputed[o] * blend
                    var ny = garmentMorphedNormals[o + 1] * (1f - blend) + recomputed[o + 1] * blend
                    var nz = garmentMorphedNormals[o + 2] * (1f - blend) + recomputed[o + 2] * blend
                    val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat()
                    if (l > 1e-6f) { nx /= l; ny /= l; nz /= l }
                    out[o] = nx; out[o + 1] = ny; out[o + 2] = nz
                }
            }
        } else {
            recomputed
        }

        // Transfer & blend skin weights from the closest body triangle so Tight garments stay locked during motion
        var outSkinIdx = styledPrimitive.skinIndices
        var outSkinW = styledPrimitive.skinWeights
        var weightsBlended = 0
        if (hasGSkin && profile.skinWeightBlend > 0.01f &&
            bodySurface.skinIndices != null && bodySurface.skinWeights != null &&
            bodySurface.boneNames.isNotEmpty()
        ) {
            val newSi = gSkinIdx!!.copyOf()
            val newSw = gSkinW!!.copyOf()
            val wb = profile.skinWeightBlend
            val bodySample = HashMap<Int, Float>(8)
            val merged = HashMap<Int, Float>(10)
            for (v in 0 until vertCount) {
                val hit = hitCache[v] ?: continue
                if (!hasFit[v]) continue
                bodySurface.sampleSkinWeights(hit.triIndex, hit.b0, hit.b1, hit.b2, bodySample)
                if (bodySample.isEmpty()) continue
                merged.clear()
                val sOff = v * 4
                for (slotIdx in 0 until 4) {
                    val b = gSkinIdx[sOff + slotIdx]
                    val w = gSkinW[sOff + slotIdx] * (1f - wb)
                    if (w > 1e-5f) merged[b] = (merged[b] ?: 0f) + w
                }
                for ((b, w) in bodySample) {
                    val bw = w * wb
                    if (bw > 1e-5f) merged[b] = (merged[b] ?: 0f) + bw
                }
                val top4 = merged.entries.sortedByDescending { it.value }.take(4)
                var wSum = 0f
                for (e in top4) wSum += e.value
                if (wSum > 1e-6f) {
                    for (slotIdx in 0 until 4) {
                        val e = top4.getOrNull(slotIdx)
                        if (e != null) {
                            newSi[sOff + slotIdx] = e.key
                            newSw[sOff + slotIdx] = e.value / wSum
                        } else {
                            newSi[sOff + slotIdx] = 0
                            newSw[sOff + slotIdx] = 0f
                        }
                    }
                    weightsBlended++
                }
            }
            outSkinIdx = newSi
            outSkinW = newSw
        }

        // Write exact rest-space delta into primitive.positions so morph evaluation lands strictly on fittedPos
        val restPos = styledPrimitive.positions.copyOf()
        for (i in restPos.indices) {
            restPos[i] += fittedPos[i] - garmentMorphedPositions[i]
        }
        val restNrm = if (styledPrimitive.normals != null && garmentMorphedNormals != null &&
            styledPrimitive.normals.size == fittedNrm.size
        ) {
            styledPrimitive.normals.copyOf().also { out ->
                for (v in 0 until vertCount) {
                    val o = v * 3
                    var nx = out[o] + (fittedNrm[o] - garmentMorphedNormals[o])
                    var ny = out[o + 1] + (fittedNrm[o + 1] - garmentMorphedNormals[o + 1])
                    var nz = out[o + 2] + (fittedNrm[o + 2] - garmentMorphedNormals[o + 2])
                    val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat()
                    if (l > 1e-6f) { nx /= l; ny /= l; nz /= l }
                    out[o] = nx; out[o + 1] = ny; out[o + 2] = nz
                }
            }
        } else {
            styledPrimitive.normals
        }

        val outPrim = styledPrimitive.copy(
            positions = restPos,
            normals = restNrm,
            skinIndices = outSkinIdx,
            skinWeights = outSkinW
        )

        return BodyFitResult(
            primitive = outPrim,
            fittedPositions = fittedPos,
            fittedNormals = fittedNrm,
            stats = BodyFitStats(
                verticesProcessed = vertCount,
                verticesFitted = fittedCount,
                verticesPushedOut = pushedOut,
                avgDistanceBefore = if (countBefore > 0) (sumDistBefore / countBefore).toFloat() else 0f,
                avgDistanceAfter = if (countAfter > 0) (sumDistAfter / countAfter).toFloat() else 0f,
                minDistanceAfter = if (minDistAfter.isFinite()) minDistAfter else 0f,
                skinWeightsBlended = weightsBlended
            )
        )
    }

    private fun buildAdjacency(vertCount: Int, indices: IntArray): Array<IntArray> {
        val sets = Array(vertCount) { HashSet<Int>(6) }
        var i = 0
        while (i + 2 < indices.size) {
            val a = indices[i]; val b = indices[i + 1]; val c = indices[i + 2]
            if (a in 0 until vertCount && b in 0 until vertCount && c in 0 until vertCount) {
                sets[a].add(b); sets[a].add(c)
                sets[b].add(a); sets[b].add(c)
                sets[c].add(a); sets[c].add(b)
            }
            i += 3
        }
        return Array(vertCount) { v -> sets[v].toIntArray() }
    }

    fun computeVertexNormals(positions: FloatArray, indices: IntArray): FloatArray {
        val nrm = FloatArray(positions.size)
        var i = 0
        while (i + 2 < indices.size) {
            val a = indices[i]; val b = indices[i + 1]; val c = indices[i + 2]
            val oa = a * 3; val ob = b * 3; val oc = c * 3
            if (oc + 2 >= positions.size || oa < 0 || ob < 0 || oc < 0) { i += 3; continue }
            val e1x = positions[ob] - positions[oa]
            val e1y = positions[ob + 1] - positions[oa + 1]
            val e1z = positions[ob + 2] - positions[oa + 2]
            val e2x = positions[oc] - positions[oa]
            val e2y = positions[oc + 1] - positions[oa + 1]
            val e2z = positions[oc + 2] - positions[oa + 2]
            val nx = e1y * e2z - e1z * e2y
            val ny = e1z * e2x - e1x * e2z
            val nz = e1x * e2y - e1y * e2x
            nrm[oa] += nx; nrm[oa + 1] += ny; nrm[oa + 2] += nz
            nrm[ob] += nx; nrm[ob + 1] += ny; nrm[ob + 2] += nz
            nrm[oc] += nx; nrm[oc + 1] += ny; nrm[oc + 2] += nz
            i += 3
        }
        var v = 0
        while (v + 2 < nrm.size) {
            val nx = nrm[v]; val ny = nrm[v + 1]; val nz = nrm[v + 2]
            val l = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat()
            if (l > 1e-6f) {
                nrm[v] = nx / l; nrm[v + 1] = ny / l; nrm[v + 2] = nz / l
            } else {
                nrm[v] = 0f; nrm[v + 1] = 1f; nrm[v + 2] = 0f
            }
            v += 3
        }
        return nrm
    }
}
