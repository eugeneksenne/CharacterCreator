package com.example.core.character

import com.example.core.gltf.GlbPrimitiveData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class GarmentBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val minZ: Float,
    val maxZ: Float,
    val torsoHalfW: Float,
    val hasSleeves: Boolean,
    val sleeveDirR: FloatArray,
    val sleeveDirL: FloatArray,
    val torsoCenterZ: Float = (minZ + maxZ) * 0.5f,
    val torsoZHalf: Float = ((maxZ - minZ) * 0.5f).coerceAtLeast(1e-4f)
) {
    val height: Float get() = (maxY - minY).coerceAtLeast(1e-4f)
    val centerZ: Float get() = torsoCenterZ
}

data class StyledPrimitiveResult(
    val primitive: GlbPrimitiveData,
    val droppedVertices: BooleanArray,
    val bounds: GarmentBounds,
    val patternMode: Int,
    val patternScale: Float,
    val cropCutY: Float?,
    val sleeveCutX: Float?,
    val hasNeckCut: Boolean,
    val treatmentMask: Int = 0,
    val exposeBodyUnderCutout: Boolean = false
)

object GarmentStyler {

    private val ARM_BONE_NAMES = setOf(
        "upperarm_l", "lowerarm_l", "hand_l",
        "upperarm_r", "lowerarm_r", "hand_r"
    )

    val PATTERN_IDS = listOf(
        "solid",
        "stripes",
        "breton",
        "raglan",
        "colorblock",
        "ombre",
        "chest_band",
        "pinstripe",
        "hem_trim"
    )

    val SHIRT_CUTS = listOf(
        "default",
        "tank",
        "cap_sleeve",
        "vneck",
        "scoop",
        "crop",
        "long_sleeve",
        "oversized",
        "polo"
    )

    fun patternModeOf(pattern: String?): Int = when (pattern?.lowercase()) {
        "stripes" -> 1
        "breton" -> 2
        "raglan" -> 3
        "colorblock" -> 4
        "ombre" -> 5
        "chest_band" -> 6
        "pinstripe" -> 7
        "hem_trim" -> 8
        else -> 0
    }

    fun presetForCut(cut: String, current: GarmentStyleSpec = GarmentStyleSpec()): GarmentStyleSpec {
        return when (cut) {
            "default", "crew" -> GarmentStyleSpec(
                cut = "default",
                sleeveLength = 0f,
                hemLength = 0f,
                fitEase = 0f,
                necklineDepth = 0f,
                pattern = current.pattern,
                patternScale = current.patternScale,
                styleNote = current.styleNote
            )
            "tank" -> current.copy(cut = "tank", sleeveLength = -1f, necklineDepth = max(current.necklineDepth, 0.35f))
            "cap_sleeve" -> current.copy(cut = "cap_sleeve", sleeveLength = -0.45f)
            "vneck" -> current.copy(cut = "vneck", necklineDepth = max(current.necklineDepth, 0.72f))
            "scoop" -> current.copy(cut = "scoop", necklineDepth = max(current.necklineDepth, 0.65f))
            "crop" -> current.copy(cut = "crop", hemLength = min(current.hemLength, -0.24f))
            "long_sleeve" -> current.copy(cut = "long_sleeve", sleeveLength = max(current.sleeveLength, 0.88f))
            "oversized" -> current.copy(cut = "oversized", fitEase = max(current.fitEase, 0.28f), hemLength = max(current.hemLength, 0.08f))
            "polo" -> current.copy(cut = "polo", necklineDepth = 0.22f)
            else -> current.copy(cut = cut)
        }
    }

    private fun armVertexMask(
        vertCount: Int,
        positions: FloatArray,
        skinIndices: IntArray?,
        skinWeights: FloatArray?,
        boneIndexByName: Map<String, Int>,
        minY: Float,
        height: Float,
        fallbackTorsoHalfW: Float
    ): BooleanArray {
        val out = BooleanArray(vertCount)
        val armBoneIds = if (boneIndexByName.isNotEmpty()) {
            ARM_BONE_NAMES.mapNotNull { boneIndexByName[it] }.toSet()
        } else {
            emptySet()
        }
        if (armBoneIds.isNotEmpty() && skinIndices != null && skinWeights != null) {
            for (v in 0 until vertCount) {
                val sOff = v * 4
                var armW = 0f
                for (slot in 0 until 4) {
                    if (sOff + slot < skinIndices.size && skinIndices[sOff + slot] in armBoneIds) {
                        armW += skinWeights[sOff + slot]
                    }
                }
                out[v] = armW > 0.45f
            }
            return out
        }
        for (v in 0 until vertCount) {
            val o = v * 3
            val yNorm = ((positions[o + 1] - minY) / height).coerceIn(0f, 1f)
            out[v] = abs(positions[o]) > fallbackTorsoHalfW * 1.02f && yNorm > 0.50f
        }
        return out
    }

    fun measureBounds(
        positions: FloatArray,
        skinIndices: IntArray? = null,
        skinWeights: FloatArray? = null,
        boneIndexByName: Map<String, Int> = emptyMap()
    ): GarmentBounds {
        val count = positions.size / 3
        if (count == 0) {
            return GarmentBounds(
                0f, 0f, 0f, 0f, 0f, 0f, 0.2f, false,
                floatArrayOf(0.74f, -0.67f, 0.01f), floatArrayOf(-0.74f, -0.67f, 0.01f)
            )
        }
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var i = 0
        while (i + 2 < positions.size) {
            val x = positions[i]; val y = positions[i + 1]; val z = positions[i + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            i += 3
        }
        val h = (maxY - minY).coerceAtLeast(1e-4f)
        val maxAbsX = max(abs(minX), abs(maxX))

        // Estimate ribcage/waist width ignoring arm vertices & flared lower dress skirts
        var lowerMaxAbsX = 0f
        i = 0
        while (i + 2 < positions.size) {
            val yNorm = (positions[i + 1] - minY) / h
            if (yNorm <= 0.50f) {
                lowerMaxAbsX = max(lowerMaxAbsX, abs(positions[i]))
            }
            i += 3
        }
        val roughTorsoHW = if (lowerMaxAbsX > 0.04f) min(lowerMaxAbsX, 0.205f) else maxAbsX * 0.65f

        val armMask = armVertexMask(
            vertCount = count,
            positions = positions,
            skinIndices = skinIndices,
            skinWeights = skinWeights,
            boneIndexByName = boneIndexByName,
            minY = minY,
            height = h,
            fallbackTorsoHalfW = roughTorsoHW
        )

        var nonArmUpperMaxX = 0f
        var torsoMinZ = Float.POSITIVE_INFINITY
        var torsoMaxZ = Float.NEGATIVE_INFINITY
        var anyArm = false
        for (v in 0 until count) {
            if (armMask[v]) {
                anyArm = true
                continue
            }
            val o = v * 3
            val yNorm = (positions[o + 1] - minY) / h
            if (yNorm > 0.50f) {
                nonArmUpperMaxX = max(nonArmUpperMaxX, abs(positions[o]))
                val z = positions[o + 2]
                if (z < torsoMinZ) torsoMinZ = z
                if (z > torsoMaxZ) torsoMaxZ = z
            }
        }

        val torsoHalfW = when {
            nonArmUpperMaxX > 0.08f -> min(nonArmUpperMaxX, 0.22f)
            lowerMaxAbsX > 0.04f -> lowerMaxAbsX
            else -> maxAbsX * 0.65f
        }
        val hasSleeves = anyArm || maxAbsX > torsoHalfW * 1.14f
        val torsoCenterZ = if (torsoMinZ.isFinite() && torsoMaxZ.isFinite()) {
            (torsoMinZ + torsoMaxZ) * 0.5f
        } else {
            (minZ + maxZ) * 0.5f
        }
        val torsoZHalf = if (torsoMinZ.isFinite() && torsoMaxZ.isFinite()) {
            ((torsoMaxZ - torsoMinZ) * 0.5f).coerceAtLeast(1e-4f)
        } else {
            ((maxZ - minZ) * 0.5f).coerceAtLeast(1e-4f)
        }

        fun sleeveDir(sideSign: Float): FloatArray {
            if (!hasSleeves) return floatArrayOf(sideSign * 0.74f, -0.67f, 0.01f)
            var shX = 0f; var shY = 0f; var shZ = 0f; var shN = 0
            var cuX = 0f; var cuY = 0f; var cuZ = 0f; var cuN = 0
            val shLo = torsoHalfW * 0.90f
            val shHi = torsoHalfW * 1.12f
            val cuLo = torsoHalfW + (maxAbsX - torsoHalfW) * 0.65f
            for (v in 0 until count) {
                if (!armMask[v]) continue
                val o = v * 3
                val x = positions[o]; val y = positions[o + 1]; val z = positions[o + 2]
                if (x * sideSign > 0f && y > minY + h * 0.45f) {
                    val ax = abs(x)
                    if (ax in shLo..shHi) {
                        shX += x; shY += y; shZ += z; shN++
                    } else if (ax >= cuLo) {
                        cuX += x; cuY += y; cuZ += z; cuN++
                    }
                }
            }
            if (shN > 0 && cuN > 0) {
                val dx = cuX / cuN - shX / shN
                val dy = cuY / cuN - shY / shN
                val dz = cuZ / cuN - shZ / shN
                val l = sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat()
                if (l > 1e-4f) return floatArrayOf(dx / l, dy / l, dz / l)
            }
            return floatArrayOf(sideSign * 0.74f, -0.67f, 0.01f)
        }

        return GarmentBounds(
            minX = minX,
            maxX = maxX,
            minY = minY,
            maxY = maxY,
            minZ = minZ,
            maxZ = maxZ,
            torsoHalfW = torsoHalfW,
            hasSleeves = hasSleeves,
            sleeveDirR = sleeveDir(1f),
            sleeveDirL = sleeveDir(-1f),
            torsoCenterZ = torsoCenterZ,
            torsoZHalf = torsoZHalf
        )
    }

    fun isNeutral(spec: GarmentStyleSpec?): Boolean {
        if (spec == null) return true
        return (spec.cut == "default" || spec.cut == "crew") &&
            abs(spec.sleeveLength) < 1e-3f &&
            abs(spec.hemLength) < 1e-3f &&
            abs(spec.fitEase) < 1e-3f &&
            spec.necklineDepth < 1e-3f &&
            abs(spec.hemFlare) < 1e-3f &&
            abs(spec.thighScale) < 1e-3f &&
            abs(spec.kneeScale) < 1e-3f &&
            abs(spec.ankleScale) < 1e-3f &&
            abs(spec.riseDelta) < 1e-3f &&
            abs(spec.stackAmt) < 1e-3f &&
            abs(spec.pocketBulge) < 1e-3f &&
            abs(spec.pleatAmt) < 1e-3f &&
            spec.treatments.isEmpty() &&
            spec.fitMode.equals("normal", ignoreCase = true) &&
            abs(spec.shoeSize) < 1e-3f &&
            (spec.shoeWidth.isBlank() || spec.shoeWidth.equals("standard", ignoreCase = true)) &&
            (spec.shoeSoleVariant.isBlank() || spec.shoeSoleVariant.equals("standard", ignoreCase = true)) &&
            (spec.pattern == "solid" || spec.pattern.isBlank())
    }

    fun stylePrimitive(
        base: GlbPrimitiveData,
        rawSpec: GarmentStyleSpec?,
        boneIndexByName: Map<String, Int> = emptyMap()
    ): StyledPrimitiveResult {
        val bounds = measureBounds(
            positions = base.positions,
            skinIndices = base.skinIndices,
            skinWeights = base.skinWeights,
            boneIndexByName = boneIndexByName
        )
        val spec = rawSpec ?: GarmentStyleSpec()
        val vertCount = base.positions.size / 3
        val drop = BooleanArray(vertCount)

        val treatmentMask = CatalogueHierarchy.treatmentBitmask(spec.treatments)
        val hasRippedKnees = "ripped_knees" in spec.treatments
        val hasHeavyDistress = "heavily_distressed" in spec.treatments
        val hasRawHem = "raw_hem" in spec.treatments
        val hasSlitHem = "slit_hem" in spec.treatments
        val hasCutoutDetail = "cutout_detail" in spec.treatments
        val hasAnyPhysicalCutout = hasRippedKnees || hasHeavyDistress || hasRawHem || hasSlitHem || hasCutoutDetail || spec.riseDelta < -0.02f

        if (isNeutral(spec)) {
            return StyledPrimitiveResult(
                primitive = base,
                droppedVertices = drop,
                bounds = bounds,
                patternMode = patternModeOf(spec.pattern),
                patternScale = spec.patternScale.coerceIn(2f, 40f),
                cropCutY = null,
                sleeveCutX = null,
                hasNeckCut = false,
                treatmentMask = treatmentMask,
                exposeBodyUnderCutout = false
            )
        }

        val pos = base.positions.copyOf()
        val nrm = base.normals?.copyOf()
        val skinIdx = base.skinIndices?.copyOf()
        val skinW = base.skinWeights?.copyOf()

        val h = bounds.height
        val minY = bounds.minY
        val torsoHW = bounds.torsoHalfW
        val maxAbsX = max(abs(bounds.minX), abs(bounds.maxX))
        val cz = bounds.torsoCenterZ
        val zHalf = bounds.torsoZHalf
        val isShortSleeveBase = maxAbsX < 0.36f

        val armMask = armVertexMask(
            vertCount = vertCount,
            positions = base.positions,
            skinIndices = base.skinIndices,
            skinWeights = base.skinWeights,
            boneIndexByName = boneIndexByName,
            minY = minY,
            height = h,
            fallbackTorsoHalfW = torsoHW
        )

        // Determine trimming thresholds
        val sleeveLen = when {
            spec.cut == "tank" -> min(spec.sleeveLength, -1f)
            spec.cut == "cap_sleeve" -> min(spec.sleeveLength, -0.45f)
            spec.cut == "long_sleeve" -> max(spec.sleeveLength, 0.85f)
            else -> spec.sleeveLength
        }.coerceIn(-1f, 1f)

        val hemLen = when (spec.cut) {
            "crop" -> min(spec.hemLength, -0.24f)
            "oversized" -> max(spec.hemLength, 0.08f)
            else -> spec.hemLength
        }.coerceIn(-0.45f, 0.30f)

        // Never blindly shrink meshes uniformly into the underlying body skin;
        // true Tight mode is performed via BodyFitDeformer against the actual avatar body surface.
        val isTightMode = spec.fitMode.equals("tight", ignoreCase = true)
        val fitEase = when (spec.cut) {
            "oversized" -> if (isTightMode) 0f else max(spec.fitEase, 0.25f)
            else -> spec.fitEase
        }.coerceIn(0f, 0.50f)

        val neckDepth = when (spec.cut) {
            "vneck" -> max(spec.necklineDepth, 0.72f)
            "scoop" -> max(spec.necklineDepth, 0.65f)
            "tank" -> max(spec.necklineDepth, 0.35f)
            else -> spec.necklineDepth
        }.coerceIn(0f, 1f)

        var sleeveCutX: Float? = null
        if (bounds.hasSleeves && sleeveLen < -0.10f) {
            val keepFrac = if (sleeveLen <= -0.78f) 0f else ((sleeveLen + 0.78f) / 0.68f).coerceIn(0f, 1f)
            sleeveCutX = torsoHW * 0.94f + (maxAbsX - torsoHW * 0.94f) * keepFrac
        }

        var cropCutY: Float? = null
        if (hemLen < -0.04f) {
            cropCutY = minY + h * (-hemLen).coerceIn(0f, 0.45f)
        }

        val hasNeckCut = (spec.cut == "vneck" || spec.cut == "scoop" || neckDepth > 0.2f)

        val upperArmL = boneIndexByName["upperarm_l"]
        val lowerArmL = boneIndexByName["lowerarm_l"]
        val upperArmR = boneIndexByName["upperarm_r"]
        val lowerArmR = boneIndexByName["lowerarm_r"]
        val elbowAx = 0.331f

        for (v in 0 until vertCount) {
            val o = v * 3
            var x = pos[o]
            var y = pos[o + 1]
            var z = pos[o + 2]
            val nx = nrm?.getOrNull(o) ?: 0f
            val ny = nrm?.getOrNull(o + 1) ?: 0f
            val nz = nrm?.getOrNull(o + 2) ?: 0f

            val yNorm = ((y - minY) / h).coerceIn(0f, 1f)
            val ax = abs(x)
            val isSleeveVert = bounds.hasSleeves && armMask[v]

            // 1. Cut checks
            if (cropCutY != null && y < cropCutY) {
                drop[v] = true
            }
            if (sleeveCutX != null && isSleeveVert && ax > sleeveCutX) {
                drop[v] = true
            }

            // 2. Fit / ease inflation strictly outward along normals (Loose / roomy cuts)
            if (fitEase > 1e-4f) {
                val neckFade = (1f - ((yNorm - 0.86f) / 0.14f).coerceIn(0f, 1f))
                val amt = fitEase * 0.032f * (0.25f + 0.75f * neckFade)
                x += nx * amt
                y += ny * amt * 0.40f
                z += nz * amt
            }

            // 3. Hem lengthening (longline / tunic) and CLO-style radial hem flare / taper
            if (hemLen > 0.02f && yNorm < 0.38f) {
                val u = 1f - yNorm / 0.38f
                y -= hemLen * h * 0.55f * u * u
            }
            val flareAmt = spec.hemFlare.coerceIn(-0.25f, 0.65f)
            if (abs(flareAmt) > 1e-3f && yNorm < 0.62f && !isSleeveVert) {
                val u = 1f - yNorm / 0.62f
                val k = flareAmt * u * u * 0.78f
                val dz = z - cz
                x += x * k
                z += dz * k
                if (flareAmt > 0f) {
                    y -= flareAmt * 0.018f * u
                }
            }

            // 4. Sleeve extension
            if (isSleeveVert && sleeveLen > 0.04f) {
                val armStart = torsoHW * 0.86f
                val t = ((ax - armStart) / (maxAbsX - armStart).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                val extRamp = t * t * (3f - 2f * t)
                val sideSign = if (x >= 0f) 1f else -1f

                if (isShortSleeveBase) {
                    // Two-segment bent-elbow arm extension matching skeleton rest arm chain
                    // Upper arm follows shoulder->elbow (~0.74, -0.67, 0.01); past |X|=0.331
                    // remaining cuff length bends forward/down along forearm (~0.51, -0.52, +0.68).
                    val upperDir = if (x >= 0f) bounds.sleeveDirR else bounds.sleeveDirL
                    val upperX = abs(upperDir[0]).coerceAtLeast(0.45f)
                    val extDist = extRamp * sleeveLen * 0.25f
                    val upperRoom = max(0f, (elbowAx - ax) / upperX)
                    val uDist = min(extDist, upperRoom)
                    val fDist = max(0f, extDist - uDist)

                    x += upperDir[0] * uDist + sideSign * 0.51f * fDist
                    y += upperDir[1] * uDist - 0.52f * fDist
                    z += upperDir[2] * uDist + 0.68f * fDist

                    // Keep cuff cross-section outside arm mesh
                    val pad = 0.008f * extRamp * sleeveLen
                    x += nx * pad
                    y += ny * pad
                    z += nz * pad

                    // Shift cuff skinning toward lowerarm bone when reaching past elbow
                    if (t > 0.50f && skinIdx != null && skinW != null) {
                        val uBone = if (x >= 0f) upperArmL else upperArmR
                        val lBone = if (x >= 0f) lowerArmL else lowerArmR
                        if (uBone != null && lBone != null) {
                            val blend = ((t - 0.50f) / 0.50f * sleeveLen * 0.90f).coerceIn(0f, 0.92f)
                            val sOff = v * 4
                            var moved = 0f
                            for (slot in 0 until 4) {
                                if (skinIdx[sOff + slot] == uBone) {
                                    val delta = skinW[sOff + slot] * blend
                                    skinW[sOff + slot] -= delta
                                    moved += delta
                                }
                            }
                            if (moved > 0f) {
                                var placed = false
                                for (slot in 0 until 4) {
                                    if (skinIdx[sOff + slot] == lBone) {
                                        skinW[sOff + slot] += moved
                                        placed = true
                                        break
                                    }
                                }
                                if (!placed) {
                                    var minSlot = 0
                                    for (slot in 1 until 4) {
                                        if (skinW[sOff + slot] < skinW[sOff + minSlot]) minSlot = slot
                                    }
                                    skinIdx[sOff + minSlot] = lBone
                                    skinW[sOff + minSlot] = moved
                                }
                                var wSum = 0f
                                for (slot in 0 until 4) wSum += skinW[sOff + slot]
                                if (wSum > 1e-6f) {
                                    for (slot in 0 until 4) skinW[sOff + slot] /= wSum
                                }
                            }
                        }
                    }
                } else {
                    // Long-sleeve meshes (shirt / hoodie / jacket / coat) already wrap the bent arm:
                    // only nudge cuff slightly outward and distally along lower arm
                    val fDist = extRamp * sleeveLen * 0.035f
                    x += sideSign * 0.51f * fDist + nx * (0.004f * extRamp * sleeveLen)
                    y -= 0.52f * fDist - ny * (0.004f * extRamp * sleeveLen)
                    z += 0.68f * fDist + nz * (0.004f * extRamp * sleeveLen)
                }
            }

            // 5. Neckline sculpting (V-neck / Scoop / Polo collar)
            if (yNorm > 0.64f && ax < torsoHW * 0.62f && !isSleeveVert) {
                val yv = ((yNorm - 0.64f) / 0.36f).coerceIn(0f, 1f)
                val zFront = ((z - cz) / zHalf).coerceIn(0f, 1f)
                if (spec.cut == "polo") {
                    if (yNorm > 0.86f && ax < torsoHW * 0.44f) {
                        val rim = ((yNorm - 0.86f) / 0.14f).coerceIn(0f, 1f)
                        y += 0.022f * rim
                        x += nx * 0.012f * rim
                        z += nz * 0.012f * rim
                    }
                } else if (neckDepth > 0.04f && z > cz - 0.01f) {
                    val latNorm = (ax / (torsoHW * (if (spec.cut == "scoop") 0.58f else 0.44f))).coerceIn(0f, 1f)
                    val latShape = if (spec.cut == "scoop") {
                        cos(latNorm * PI * 0.5).toFloat().pow(1.4f)
                    } else {
                        (1f - latNorm)
                    }
                    // Use anatomical chest drop capped at ~10cm so dresses and tops behave uniformly
                    val dropScale = min(h, 0.58f) * 0.15f
                    val dropAmt = dropScale * neckDepth * latShape * yv * (0.35f + 0.65f * zFront)
                    y -= dropAmt
                    // Track the forward slope of the chest/sternum so vertices never sink into chest
                    z += dropAmt * 0.64f
                    if (neckDepth > 0.52f && latShape > 0.56f && yv > 0.86f && zFront > 0.14f) {
                        drop[v] = true
                    }
                }
            }

            // 6. Real 3D bottom/jeans silhouette sculpting (all 20 cuts: leg width, flare, taper, rise, stack, pocket, pleats)
            val isBottomMesh = !bounds.hasSleeves && bounds.minY < 0.72f && bounds.maxY < 1.25f
            if (isBottomMesh) {
                val isTwoLegged = bounds.minY < 0.35f
                val legCenterX = if (isTwoLegged) (if (x >= 0f) 0.095f else -0.095f) else 0f
                val dx = x - legCenterX
                val dz = z - cz

                // Smooth continuous ankle -> knee -> thigh radial leg shaping around EACH leg axis
                // Knot positions: ankle = 0.0, knee = 0.44, thigh = 0.76
                val radialDelta = when {
                    yNorm <= 0.44f -> {
                        val u = (yNorm / 0.44f).coerceIn(0f, 1f)
                        val sm = u * u * (3f - 2f * u)
                        spec.ankleScale + (spec.kneeScale - spec.ankleScale) * sm
                    }
                    yNorm <= 0.76f -> {
                        val u = ((yNorm - 0.44f) / 0.32f).coerceIn(0f, 1f)
                        val sm = u * u * (3f - 2f * u)
                        spec.kneeScale + (spec.thighScale - spec.kneeScale) * sm
                    }
                    else -> {
                        val fade = 1f - ((yNorm - 0.76f) / 0.24f).coerceIn(0f, 1f)
                        spec.thighScale * fade
                    }
                }
                if (abs(radialDelta) > 1e-4f) {
                    val s = (radialDelta * 0.76f).coerceIn(-0.20f, 0.44f)
                    x = legCenterX + dx * (1f + s)
                    z = cz + dz * (1f + s)
                    // Keep subtle skin clearance so slim/skinny cuts hug closely without clipping leg skin
                    if (s < 0f) {
                        x += nx * 0.0012f
                        z += nz * 0.0012f
                    }
                }

                // Rise adjustment (High-rise / Mid-rise / Low-rise)
                if (abs(spec.riseDelta) > 1e-3f && yNorm > 0.76f) {
                    val ru = ((yNorm - 0.76f) / 0.24f).coerceIn(0f, 1f)
                    if (spec.riseDelta > 0f) {
                        y += spec.riseDelta * ru * ru
                        z += nz * 0.003f * ru
                    } else if (y > bounds.minY + h * (1f + spec.riseDelta * 1.45f)) {
                        drop[v] = true
                    }
                }

                // Stacked ankle accordion gathering
                if (spec.stackAmt > 0.02f && yNorm < 0.30f) {
                    val su = (1f - yNorm / 0.30f)
                    val wave = kotlin.math.sin(yNorm * 68.0).toFloat() * 0.011f * spec.stackAmt * su
                    x += nx * (wave + 0.008f * spec.stackAmt * su * su)
                    z += nz * (wave + 0.008f * spec.stackAmt * su * su)
                    y -= 0.022f * spec.stackAmt * su
                }

                // Carpenter / Cargo outer-thigh utility pocket bulge
                if (spec.pocketBulge > 0.02f && yNorm in 0.46f..0.72f && abs(x) > abs(legCenterX) + 0.032f) {
                    val pu = (1f - abs(yNorm - 0.59f) / 0.13f).coerceIn(0f, 1f)
                    val pAmt = 0.016f * spec.pocketBulge * pu
                    x += nx * pAmt
                    z += nz * pAmt * 0.65f
                }

                // Front tailoring pleats (Pleated jeans / trousers / skirts)
                if (spec.pleatAmt > 0.02f && yNorm in 0.42f..0.90f && z > cz) {
                    val plFade = (1f - abs(yNorm - 0.68f) / 0.26f).coerceIn(0f, 1f)
                    val rib = kotlin.math.sin(dx * 115.0).toFloat() * 0.009f * spec.pleatAmt * plFade
                    z += rib
                }
            }

            // 7. PHYSICAL GEOMETRY CUT-OUTS (Ripped knees, heavy distress, raw hem, side slit, waist cutout)
            // Organic deterministic noise so tears look genuinely frayed & asymmetrical, never flat texture stamps.
            val tearHash = kotlin.math.abs(kotlin.math.sin((x * 57.3 + y * 91.7 + z * 23.1).toDouble())).toFloat()
            val frontFace = z > cz + 0.01f
            if (isBottomMesh && frontFace) {
                val legDist = if (bounds.minY < 0.35f) abs(abs(x) - 0.095f) else abs(x)
                // Ripped knees: jagged horizontal slashes revealing real 3D skin on BOTH knees
                if (hasRippedKnees || hasHeavyDistress) {
                    val kneeBand = yNorm in 0.41f..0.52f && legDist < 0.072f
                    val kneeCut = kneeBand && (tearHash > 0.34f || yNorm in 0.445f..0.485f)
                    if (kneeCut) {
                        drop[v] = true
                    } else if (yNorm in 0.39f..0.54f && legDist < 0.088f) {
                        // Subtle frayed edge lift off the skin
                        z += nz * 0.005f
                        x += nx * 0.004f
                    }
                }
                // Heavily distressed: additional upper thigh and shin slash openings
                if (hasHeavyDistress) {
                    val thighTear = yNorm in 0.60f..0.72f && legDist < 0.068f && tearHash > 0.42f
                    val shinTear = yNorm in 0.22f..0.33f && legDist < 0.062f && tearHash > 0.48f
                    if (thighTear || shinTear) drop[v] = true
                }
            }
            if (hasRawHem && yNorm < 0.055f && tearHash > 0.56f) {
                drop[v] = true
            }
            if (hasSlitHem && yNorm < 0.22f && abs(x) > maxAbsX * 0.78f && abs(z - cz) < zHalf * 0.42f) {
                drop[v] = true
            }
            if (hasCutoutDetail && !isBottomMesh && !isSleeveVert && frontFace) {
                val inWaistWindow = yNorm in 0.26f..0.40f && abs(x) < torsoHW * 0.36f
                if (inWaistWindow) drop[v] = true
            }

            // 8. FOOTWEAR 3D SIZING, WIDTH & SOLE PROFILE (anchored at sole minY per foot)
            val isFootwearMesh = minY < 0.08f && (bounds.maxY - minY) < 0.46f
            val hasFootwearAdjust = isFootwearMesh && (
                abs(spec.shoeSize) >= 1e-3f ||
                    !spec.shoeWidth.equals("standard", ignoreCase = true) ||
                    !spec.shoeSoleVariant.equals("standard", ignoreCase = true)
                )
            if (hasFootwearAdjust) {
                val sideSign = if (x >= 0f) 1f else -1f
                // Compute approximate per-foot rest anchor on first pass (cheap constant estimate from bounds)
                val footCenterX = sideSign * (maxAbsX * 0.56f).coerceAtLeast(0.06f)
                val footCenterZ = cz
                val sizeScale = (1f + spec.shoeSize.coerceIn(-0.08f, 0.12f))
                val widthMult = when (spec.shoeWidth.lowercase()) {
                    "narrow" -> 0.90f
                    "wide" -> 1.12f
                    else -> 1.0f
                }
                val soleYNorm = ((y - minY) / h).coerceIn(0f, 1f)
                var soleThicknessMult = 1f
                var soleFlare = 1f
                when (spec.shoeSoleVariant.lowercase()) {
                    "chunky" -> {
                        if (soleYNorm < 0.28f) {
                            val t = 1f - (soleYNorm / 0.28f)
                            soleThicknessMult = 1f + 0.34f * t
                            soleFlare = 1f + 0.085f * t * t
                        }
                    }
                    "low_profile" -> {
                        if (soleYNorm < 0.26f) {
                            val t = 1f - (soleYNorm / 0.26f)
                            soleThicknessMult = 1f - 0.18f * t
                            soleFlare = 1f - 0.025f * t
                        }
                    }
                }
                val relX = x - footCenterX
                val relY = y - minY
                val relZ = z - footCenterZ
                x = footCenterX + relX * sizeScale * widthMult * soleFlare
                // Scale sole Y softly while keeping minY pinned on the floor
                val scaledY = relY * sizeScale * (if (soleYNorm < 0.28f) soleThicknessMult else 1f)
                y = minY + scaledY
                z = footCenterZ + relZ * sizeScale * (if (soleYNorm < 0.28f) (1f + (soleFlare - 1f) * 0.7f) else 1f)
            }

            pos[o] = x
            pos[o + 1] = y
            pos[o + 2] = z
        }

        val styledIndices = filterTrianglesByDropped(base.indices, drop)
        val styledPrim = base.copy(
            indices = styledIndices,
            positions = pos,
            normals = nrm,
            skinIndices = skinIdx,
            skinWeights = skinW
        )
        return StyledPrimitiveResult(
            primitive = styledPrim,
            droppedVertices = drop,
            bounds = measureBounds(pos, skinIdx, skinW, boneIndexByName),
            patternMode = patternModeOf(spec.pattern),
            patternScale = spec.patternScale.coerceIn(2f, 40f),
            cropCutY = cropCutY,
            sleeveCutX = sleeveCutX,
            hasNeckCut = hasNeckCut,
            treatmentMask = treatmentMask,
            exposeBodyUnderCutout = hasAnyPhysicalCutout
        )
    }

    fun filterTrianglesByDropped(indices: IntArray, drop: BooleanArray): IntArray {
        var anyDropped = false
        for (b in drop) {
            if (b) { anyDropped = true; break }
        }
        if (!anyDropped) return indices
        val out = IntArray(indices.size)
        var n = 0
        var i = 0
        while (i + 2 < indices.size) {
            val a = indices[i]; val b = indices[i + 1]; val c = indices[i + 2]
            if (drop.getOrElse(a) { false } || drop.getOrElse(b) { false } || drop.getOrElse(c) { false }) {
                i += 3
                continue
            }
            out[n++] = a
            out[n++] = b
            out[n++] = c
            i += 3
        }
        return out.copyOf(n)
    }
}
