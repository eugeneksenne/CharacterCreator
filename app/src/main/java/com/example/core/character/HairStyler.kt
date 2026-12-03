package com.example.core.character

import com.example.core.gltf.GlbPrimitiveData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class HairBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val minZ: Float,
    val maxZ: Float
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(1e-4f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1e-4f)
    val depth: Float get() = (maxZ - minZ).coerceAtLeast(1e-4f)
    val centerZ: Float get() = (minZ + maxZ) * 0.5f
}

data class StyledHairResult(
    val primitive: GlbPrimitiveData,
    val bounds: HairBounds
)

data class StyledHairTiersResult(
    val tiers: HairTierSet,
    val bounds: HairBounds
)

object HairStyler {

    private class SculptedBaseData(
        val baseBounds: HairBounds,
        val pos: FloatArray,
        val nrm: FloatArray?,
        val indices: IntArray,
        val morphPos: List<FloatArray>,
        val morphNrm: List<FloatArray?>,
        val styledBounds: HairBounds
    )

    fun measureBounds(positions: FloatArray): HairBounds {
        if (positions.size < 3) return HairBounds(0f, 0f, 0f, 0f, 0f, 0f)
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var i = 0
        while (i + 2 < positions.size) {
            val x = positions[i]
            val y = positions[i + 1]
            val z = positions[i + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            i += 3
        }
        return HairBounds(minX, maxX, minY, maxY, minZ, maxZ)
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val span = edge1 - edge0
        if (abs(span) < 1e-6f) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / span).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun sculptBase(base: GlbPrimitiveData, spec: HairStyleSpec): SculptedBaseData {
        val baseBounds = measureBounds(base.positions)
        if (!spec.requiresGeometryRebuild()) {
            return SculptedBaseData(
                baseBounds = baseBounds,
                pos = base.positions.copyOf(),
                nrm = base.normals?.copyOf(),
                indices = base.indices.copyOf(),
                morphPos = base.morphPos,
                morphNrm = base.morphNrm,
                styledBounds = baseBounds
            )
        }

        val lengthScale = spec.lengthScale.coerceIn(-0.6f, 1.0f)
        val crownLift = spec.crownLift.coerceIn(-0.4f, 1.0f)
        val sideTaper = spec.sideTaper.coerceIn(-0.6f, 0.85f)
        val volumeScale = spec.volumeScale.coerceIn(-0.5f, 0.85f)
        val waveAmp = spec.waveAmp.coerceIn(0f, 1.0f)
        val sweptBack = spec.sweptBack.coerceIn(-0.5f, 1.0f)
        val asymmetry = spec.asymmetry.coerceIn(-0.6f, 0.6f)
        val hairlineHeight = spec.hairlineHeight.coerceIn(-0.5f, 0.5f)
        val texType = spec.textureType.coerceIn(1, 4)
        val attMode = spec.attachmentMode
        val mirrorX = spec.mirrorX

        val pos = base.positions.copyOf()
        val nrm = base.normals?.copyOf()
        val vertCount = pos.size / 3

        val indices = if (mirrorX) {
            val rev = base.indices.copyOf()
            var i = 0
            while (i + 2 < rev.size) {
                val tmp = rev[i + 1]
                rev[i + 1] = rev[i + 2]
                rev[i + 2] = tmp
                i += 3
            }
            rev
        } else {
            base.indices
        }

        val morphPos = if (mirrorX) {
            base.morphPos.map { dp ->
                val out = dp.copyOf()
                var i = 0
                while (i < out.size) {
                    out[i] = -out[i]
                    i += 3
                }
                out
            }
        } else {
            base.morphPos
        }

        val morphNrm = if (mirrorX) {
            base.morphNrm.map { dn ->
                dn?.let { arr ->
                    val out = arr.copyOf()
                    var i = 0
                    while (i < out.size) {
                        out[i] = -out[i]
                        i += 3
                    }
                    out
                }
            }
        } else {
            base.morphNrm
        }

        val crownY = baseBounds.maxY
        val skullCenterY = crownY - 0.105f
        val skullCenterZ = baseBounds.minZ + baseBounds.depth * 0.46f
        val hangPivotY = crownY - 0.135f
        val sideTopY = crownY - 0.045f
        val sideBotY = crownY - 0.24f
        val ccHair = base.ccHair

        val gatherSleek = attMode in setOf(
            "top_knot", "space_buns", "messy_bun", "claw_clip", "puff_balls", "cornrows", "locs_bun"
        )
        val waveFreqMult = when (texType) {
            4 -> 2.15f
            3 -> 1.55f
            2 -> 1.15f
            else -> 1.0f
        }
        val effectiveWaveAmp = max(
            waveAmp,
            when (texType) {
                4 -> 0.48f
                3 -> 0.34f
                2 -> 0.14f
                else -> 0f
            }
        )

        for (v in 0 until vertCount) {
            val o = v * 3
            var x = pos[o]
            var y = pos[o + 1]
            var z = pos[o + 2]
            if (mirrorX) x = -x

            val ox = x
            val oy = y
            val oz = z

            val rx = ox
            val ry = oy - skullCenterY
            val rz = oz - skullCenterZ
            val origR = sqrt((rx * rx + ry * ry + rz * rz).toDouble()).toFloat().coerceAtLeast(1e-4f)
            val ux = rx / origR
            val uy = ry / origR
            val uz = rz / origR

            val ax = abs(ox)
            val freeFactor = if (ccHair != null && v < ccHair.size) {
                (0.22f + 0.78f * ccHair[v].coerceIn(0f, 1f))
            } else {
                1f
            }

            // 1. Crown lift / pompadour / sleek flattening
            if (abs(crownLift) > 1e-4f) {
                val topW = smoothstep(crownY - 0.135f, crownY - 0.01f, oy)
                val frontBias = if (crownLift > 0f) {
                    val fNorm = ((oz - skullCenterZ) / max(baseBounds.depth * 0.5f, 0.05f)).coerceIn(-1f, 1f)
                    0.45f + 0.55f * ((fNorm + 0.6f) / 1.6f).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val liftDelta = crownLift * 0.046f * topW * frontBias
                y += liftDelta
                if (crownLift > 0f) {
                    z += crownLift * 0.014f * topW * frontBias
                }
            }

            // 1b. Forehead hairline height morph
            if (abs(hairlineHeight) > 1e-4f) {
                val frontLine = smoothstep(skullCenterZ + 0.015f, skullCenterZ + 0.085f, oz) *
                    smoothstep(crownY - 0.14f, crownY - 0.03f, oy)
                y += hairlineHeight * 0.022f * frontLine
                z -= hairlineHeight * 0.008f * frontLine
            }

            // 2. Side taper / fade / temple widen
            if (abs(sideTaper) > 1e-4f && ax > 0.032f) {
                val latW = smoothstep(0.034f, 0.088f, ax)
                val vertBand = smoothstep(sideTopY, sideTopY - 0.05f, oy) *
                    (1f - smoothstep(sideBotY, sideBotY - 0.08f, oy) * 0.45f)
                val zNotRearTail = 1f - smoothstep(-0.075f, -0.14f, oz - skullCenterZ) * 0.55f
                val w = latW * vertBand * zNotRearTail
                val sideSign = if (x >= 0f) 1f else -1f
                if (sideTaper > 0f) {
                    x -= sideSign * sideTaper * 0.022f * w
                    y += sideTaper * 0.012f * w * smoothstep(crownY - 0.11f, crownY - 0.21f, oy)
                } else {
                    x += sideSign * (-sideTaper) * 0.030f * w * freeFactor
                }
            }

            // 3. Radial volume / puffiness
            if (abs(volumeScale) > 1e-4f) {
                val foreheadMask = smoothstep(0.045f, 0.095f, oz - skullCenterZ) *
                    smoothstep(crownY - 0.12f, crownY - 0.06f, oy)
                val rootGuard = (1f - foreheadMask * 0.55f) *
                    (0.35f + 0.65f * smoothstep(0.075f, 0.125f, origR))
                val expand = volumeScale * 0.034f * rootGuard * freeFactor
                x += ux * expand * 1.05f
                y += uy * expand * 0.72f
                z += uz * expand * 0.92f
            }

            // 3b. Updo / Cornrow gather compression
            if (gatherSleek) {
                val pull = smoothstep(0.086f, 0.135f, origR) * 0.35f
                x -= ux * pull * 0.04f
                y += smoothstep(crownY - 0.12f, crownY - 0.28f, oy) * 0.045f
                if (attMode == "cornrows") {
                    val ridge = cos(ox * 96f) * 0.0045f * smoothstep(crownY - 0.12f, crownY - 0.02f, oy)
                    y += ridge
                }
            } else if (attMode == "half_up") {
                val upperSide = smoothstep(crownY - 0.12f, crownY - 0.04f, oy) * smoothstep(0.04f, 0.095f, ax)
                x -= (if (ox >= 0f) 1f else -1f) * upperSide * 0.014f
                z -= upperSide * 0.022f
            }

            // 4. Length adjustment
            if (abs(lengthScale) > 1e-4f && oy < hangPivotY) {
                val depthBelow = hangPivotY - oy
                val ramp = smoothstep(hangPivotY, hangPivotY - 0.065f, oy)
                val dy = -depthBelow * lengthScale * 0.62f * ramp
                y += dy
                if (lengthScale > 0f) {
                    val collarBand = smoothstep(hangPivotY - 0.04f, hangPivotY - 0.20f, oy)
                    val sideSign = if (ox >= 0f) 1f else -1f
                    x += sideSign * lengthScale * 0.014f * collarBand * smoothstep(0.03f, 0.11f, ax)
                    z += (if (oz >= skullCenterZ) 1f else -1f) * lengthScale * 0.014f * collarBand
                }
            }

            // 5. Swept back / curtain fringe shift
            if (abs(sweptBack) > 1e-4f) {
                val bangZone = smoothstep(skullCenterZ - 0.01f, skullCenterZ + 0.075f, oz) *
                    smoothstep(crownY - 0.16f, crownY - 0.035f, oy)
                z -= sweptBack * 0.026f * bangZone
                y += sweptBack * 0.016f * bangZone
            }

            // 6. Asymmetrical side part / sweep
            if (abs(asymmetry) > 1e-4f) {
                val partZone = smoothstep(crownY - 0.18f, crownY - 0.02f, oy) * freeFactor
                val frontZone = smoothstep(skullCenterZ - 0.04f, skullCenterZ + 0.07f, oz)
                x += asymmetry * 0.020f * partZone * (0.45f + 0.55f * frontZone)
                val signMatch = ((ox * asymmetry).coerceIn(-0.08f, 0.08f) / 0.08f)
                y += abs(asymmetry) * 0.010f * signMatch * partZone
            }

            // 7. Organic Type 2-4 waves / curls / coils
            var waveSlopeX = 0f
            var waveSlopeZ = 0f
            if (effectiveWaveAmp > 1e-4f) {
                val dropDist = (crownY - 0.05f - oy).coerceAtLeast(0f)
                val waveZone = smoothstep(0.015f, 0.11f, dropDist) *
                    (0.35f + 0.65f * freeFactor) *
                    (0.55f + 0.45f * smoothstep(0.075f, 0.125f, origR))
                val phase1 = oy * (36.0f * waveFreqMult) + ox * 14.0f
                val phase2 = oy * (58.0f * waveFreqMult) - oz * 18.0f
                val dxW = effectiveWaveAmp * 0.014f * waveZone * (sin(phase1) + 0.35f * cos(phase2))
                val dzW = effectiveWaveAmp * 0.012f * waveZone * (cos(phase1 * 0.9f) + 0.30f * sin(phase2))
                x += dxW
                z += dzW
                waveSlopeX = effectiveWaveAmp * 0.32f * waveZone * cos(phase1)
                waveSlopeZ = effectiveWaveAmp * 0.28f * waveZone * sin(phase1 * 0.9f)
            }

            // 8. Skull envelope clamp so no vertex sinks inside cranium/scalp
            val nx = x
            val ny = y - skullCenterY
            val nz = z - skullCenterZ
            val newR = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat()
            val minAllowedR = if (oy > skullCenterY - 0.02f) {
                max(0.088f, origR * 0.86f)
            } else {
                max(0.068f, origR * 0.80f)
            }
            if (newR < minAllowedR && newR > 1e-5f) {
                val scaleUp = minAllowedR / newR
                x = nx * scaleUp
                y = skullCenterY + ny * scaleUp
                z = skullCenterZ + nz * scaleUp
            }

            pos[o] = x
            pos[o + 1] = y
            pos[o + 2] = z

            if (nrm != null && o + 2 < nrm.size) {
                var nmx = if (mirrorX) -nrm[o] else nrm[o]
                val nmy = nrm[o + 1]
                var nmz = nrm[o + 2]
                if (effectiveWaveAmp > 1e-4f) {
                    nmx += waveSlopeX * 0.35f
                    nmz += waveSlopeZ * 0.35f
                }
                val nl = hypot(hypot(nmx.toDouble(), nmy.toDouble()), nmz.toDouble()).toFloat()
                if (nl > 1e-6f) {
                    nrm[o] = nmx / nl
                    nrm[o + 1] = nmy / nl
                    nrm[o + 2] = nmz / nl
                }
            }
        }

        return SculptedBaseData(
            baseBounds = baseBounds,
            pos = pos,
            nrm = nrm,
            indices = indices,
            morphPos = morphPos,
            morphNrm = morphNrm,
            styledBounds = measureBounds(pos)
        )
    }

    fun stylePrimitive(base: GlbPrimitiveData, spec: HairStyleSpec): StyledHairResult {
        val sc = sculptBase(base, spec)
        val assembled = HairCardBuilder.appendLayeredCards(
            base = base,
            curPos = sc.pos,
            curNrm = sc.nrm,
            curIdx = sc.indices,
            morphPos = sc.morphPos,
            morphNrm = sc.morphNrm,
            bounds = sc.styledBounds,
            spec = spec
        )
        return StyledHairResult(assembled, measureBounds(assembled.positions))
    }

    fun stylePrimitiveTiers(base: GlbPrimitiveData, spec: HairStyleSpec): StyledHairTiersResult {
        val sc = sculptBase(base, spec)
        val tiers = HairCardBuilder.buildLayeredTiers(
            base = base,
            curPos = sc.pos,
            curNrm = sc.nrm,
            curIdx = sc.indices,
            morphPos = sc.morphPos,
            morphNrm = sc.morphNrm,
            bounds = sc.styledBounds,
            spec = spec
        )
        return StyledHairTiersResult(tiers, measureBounds(tiers.baseVolume.positions))
    }
}

object HairCatalogHelper {
    val HAIR_FILTERS = listOf("all", "short", "medium", "long", "updo", "textured")
    val BANGS_OPTIONS = listOf("none", "curtain", "blunt", "wispy", "baby_hairs", "curly_fringe")

    fun categoryOf(style: HairStyle): String {
        val explicit = style.category?.lowercase()
        if (explicit != null && explicit in HAIR_FILTERS) return explicit
        val id = style.id.lowercase()
        return when {
            id.contains("short") || id.contains("buzz") || id.contains("pixie") ||
                id.contains("pomp") || id.contains("quiff") || id.contains("slick") ||
                id.contains("fringe") -> "short"
            id.contains("bob") || id.contains("lob") || id.contains("curtain") || id.contains("wolf") -> "medium"
            id.contains("long") || id.contains("wave") || id.contains("curl") || id.contains("half_up") -> "long"
            id.contains("ponytail") || id.contains("braid") || id.contains("bun") || id.contains("clip") -> "updo"
            id.contains("afro") || id.contains("halo") || id.contains("loc") || id.contains("cornrow") -> "textured"
            else -> "short"
        }
    }

    fun filterStyles(
        styles: List<HairStyle>,
        filter: String,
        sex: String,
        currentHairId: String?
    ): List<HairStyle> {
        return styles.filter { style ->
            val sexOk = style.sex == null || style.sex == sex || style.id == currentHairId
            if (!sexOk) return@filter false
            filter == "all" || categoryOf(style) == filter
        }.sortedWith(
            compareBy<HairStyle>(
                { if (it.sex == sex) 0 else if (it.sex == null) 1 else 2 }
            )
        )
    }
}
