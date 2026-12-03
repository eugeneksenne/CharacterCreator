package com.example.core.character

import com.example.core.gltf.GlbPrimitiveData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class HairTierSet(
    val scalpCap: GlbPrimitiveData,
    val baseVolume: GlbPrimitiveData,
    val silhouetteBreakup: GlbPrimitiveData,
    val flyaways: GlbPrimitiveData
) {
    fun asList(): List<GlbPrimitiveData> = listOf(scalpCap, baseVolume, silhouetteBreakup, flyaways)
}

/**
 * Generates CC4 Smart Hair 3-tier + soft scalp-cap card geometry:
 * - Tier 0 (Scalp Cap): Fitted inner dome with feathered vertex alpha along forehead/temples/nape
 *   (A = 0.0 perimeter -> 1.0 crown) and dark crown AO (R = 0.12..0.28) to prevent light leaks.
 * - Tier 1 (Base Volume): Sculpted hair + modular bangs + updo/braid/loc attachments.
 * - Tier 2 (Silhouette Breakup): Medium-width cards twisted 30°-45° along their normals so side
 *   profiles never look flat.
 * - Tier 3 (Stray / Flyaways): Thin single-strand wisps hovering 2-5mm above the outer surface to
 *   catch rim lighting cleanly.
 *
 * Encodes CC4 RGBA vertex colors (`COLOR_0`) on every vertex:
 * - R: Baked root/inner AO (0.12..1.0)
 * - G: Spring-bone & micro-sway physics pinning weight (0.0 locked root -> 1.0 free tip)
 * - B: Card tier tag (0.0 scalp cap, 0.35 base volume, 0.70 silhouette, 1.0 flyaways)
 * - A: Hairline / edge softness mask (0.0 feathered perimeter -> 1.0 solid core)
 */
object HairCardBuilder {

    const val TIER_SCALP_CAP = 0
    const val TIER_BASE_VOLUME = 1
    const val TIER_SILHOUETTE = 2
    const val TIER_FLYAWAY = 3

    private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val span = e1 - e0
        if (abs(span) < 1e-6f) return if (x >= e1) 1f else 0f
        val t = ((x - e0) / span).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private class CardMeshAccumulator(
        val morphSrcBase: GlbPrimitiveData,
        includeBaseVertices: Boolean,
        baseCurPos: FloatArray,
        baseCurNrm: FloatArray?,
        baseCurIdx: IntArray,
        baseTierCode: Float
    ) {
        val baseSrcVertCount = baseCurPos.size / 3
        val ownedBaseVertCount = if (includeBaseVertices) baseSrcVertCount else 0

        val pos = if (includeBaseVertices) baseCurPos.toMutableList() else ArrayList()
        val nrm = if (morphSrcBase.normals != null) {
            if (includeBaseVertices && baseCurNrm != null) baseCurNrm.toMutableList() else ArrayList()
        } else null
        val uvs = if (includeBaseVertices) {
            (morphSrcBase.uvs ?: FloatArray(baseSrcVertCount * 2)).toMutableList()
        } else ArrayList()
        val skinIdx = if (morphSrcBase.skinIndices != null) {
            if (includeBaseVertices) morphSrcBase.skinIndices.toMutableList() else ArrayList()
        } else null
        val skinW = if (morphSrcBase.skinWeights != null) {
            if (includeBaseVertices) morphSrcBase.skinWeights.toMutableList() else ArrayList()
        } else null
        val ccHair = if (includeBaseVertices) {
            (morphSrcBase.ccHair ?: FloatArray(baseSrcVertCount) { 0.14f }).toMutableList()
        } else ArrayList()
        val ccEdge = if (includeBaseVertices) {
            (morphSrcBase.ccEdge ?: FloatArray(baseSrcVertCount) { 0.95f }).toMutableList()
        } else ArrayList()
        val vertexColors = ArrayList<Float>().apply {
            if (includeBaseVertices) {
                val bHair = morphSrcBase.ccHair
                val bEdge = morphSrcBase.ccEdge
                for (v in 0 until baseSrcVertCount) {
                    val tip = (bHair?.getOrNull(v) ?: 0.16f).coerceIn(0f, 1f)
                    val edge = (bEdge?.getOrNull(v) ?: 0.90f).coerceIn(0f, 1f)
                    val ao = (0.14f + 0.64f * tip + 0.22f * edge).coerceIn(0.12f, 1.0f)
                    val pin = smoothstep(0.06f, 0.94f, tip)
                    val alphaSoft = (0.45f + 0.55f * smoothstep(0.02f, 0.24f, edge)).coerceIn(0.25f, 1f)
                    add(ao); add(pin); add(baseTierCode); add(alphaSoft)
                }
            }
        }
        val indices = if (includeBaseVertices) baseCurIdx.toMutableList() else ArrayList()
        val refVertForAdded = ArrayList<Int>()

        val crownRefVertex: Int

        init {
            var bestV = 0
            var bestScore = Float.NEGATIVE_INFINITY
            val bHair = morphSrcBase.ccHair
            val bEdge = morphSrcBase.ccEdge
            for (v in 0 until baseSrcVertCount) {
                val y = if (v * 3 + 1 < baseCurPos.size) baseCurPos[v * 3 + 1] else 0f
                val h = bHair?.getOrNull(v) ?: 0.2f
                val e = bEdge?.getOrNull(v) ?: 0.8f
                val score = y + (1f - abs(h - 0.35f)) * 0.15f + e * 0.25f
                if (score > bestScore) {
                    bestScore = score
                    bestV = v
                }
            }
            crownRefVertex = bestV
        }

        fun addVertex(
            x: Float,
            y: Float,
            z: Float,
            nx: Float,
            ny: Float,
            nz: Float,
            u: Float,
            v: Float,
            hairTip: Float,
            edgeWeight: Float,
            ao: Float,
            pinWeight: Float,
            tierCode: Float,
            alphaSoft: Float,
            refVertex: Int = crownRefVertex
        ): Int {
            val idx = pos.size / 3
            pos.add(x); pos.add(y); pos.add(z)
            if (nrm != null) {
                val nl = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat()
                if (nl > 1e-6f) {
                    nrm.add(nx / nl); nrm.add(ny / nl); nrm.add(nz / nl)
                } else {
                    nrm.add(0f); nrm.add(1f); nrm.add(0f)
                }
            }
            uvs.add(u); uvs.add(v)
            ccHair.add(hairTip.coerceIn(0f, 1f))
            ccEdge.add(edgeWeight.coerceIn(-2.5f, 1f))
            vertexColors.add(ao.coerceIn(0f, 1f))
            vertexColors.add(pinWeight.coerceIn(0f, 1f))
            vertexColors.add(tierCode.coerceIn(0f, 1f))
            vertexColors.add(alphaSoft.coerceIn(0f, 1f))

            val safeRef = refVertex.coerceIn(0, max(0, baseSrcVertCount - 1))
            refVertForAdded.add(safeRef)

            val srcIdx = morphSrcBase.skinIndices
            if (skinIdx != null) {
                if (srcIdx != null && safeRef * 4 + 3 < srcIdx.size) {
                    val s = safeRef * 4
                    skinIdx.add(srcIdx[s]); skinIdx.add(srcIdx[s + 1]); skinIdx.add(srcIdx[s + 2]); skinIdx.add(srcIdx[s + 3])
                } else {
                    skinIdx.add(0); skinIdx.add(0); skinIdx.add(0); skinIdx.add(0)
                }
            }
            val srcW = morphSrcBase.skinWeights
            if (skinW != null) {
                if (srcW != null && safeRef * 4 + 3 < srcW.size) {
                    val s = safeRef * 4
                    skinW.add(srcW[s]); skinW.add(srcW[s + 1]); skinW.add(srcW[s + 2]); skinW.add(srcW[s + 3])
                } else {
                    skinW.add(1f); skinW.add(0f); skinW.add(0f); skinW.add(0f)
                }
            }
            return idx
        }

        fun addRibbonStrip(
            pts: List<FloatArray>,
            widthStart: Float,
            widthEnd: Float,
            sideDir: FloatArray,
            hairTipStart: Float,
            hairTipEnd: Float,
            edgeCenter: Float,
            tierCode: Float,
            twistRad: Float = 0f,
            aoMin: Float = 0.18f,
            aoMax: Float = 0.96f,
            pinMin: Float = 0.04f,
            pinMax: Float = 0.95f,
            refVertex: Int = crownRefVertex
        ) {
            if (pts.size < 2) return
            val rings = ArrayList<Pair<Int, Int>>(pts.size)
            val nSeg = pts.size - 1
            for (i in pts.indices) {
                val t = i.toFloat() / nSeg.toFloat()
                val w = widthStart + (widthEnd - widthStart) * t
                val p = pts[i]
                val prev = pts[max(0, i - 1)]
                val next = pts[min(nSeg, i + 1)]
                var tx = next[0] - prev[0]
                var ty = next[1] - prev[1]
                var tz = next[2] - prev[2]
                val tl = hypot(hypot(tx.toDouble(), ty.toDouble()), tz.toDouble()).toFloat().coerceAtLeast(1e-5f)
                tx /= tl; ty /= tl; tz /= tl

                // Orthonormal basis from tangent and sideDir so we can twist 30-45 degrees around tangent
                var sx0 = sideDir[0] - tx * (sideDir[0] * tx + sideDir[1] * ty + sideDir[2] * tz)
                var sy0 = sideDir[1] - ty * (sideDir[0] * tx + sideDir[1] * ty + sideDir[2] * tz)
                var sz0 = sideDir[2] - tz * (sideDir[0] * tx + sideDir[1] * ty + sideDir[2] * tz)
                val sl0 = hypot(hypot(sx0.toDouble(), sy0.toDouble()), sz0.toDouble()).toFloat()
                if (sl0 > 1e-5f) {
                    sx0 /= sl0; sy0 /= sl0; sz0 /= sl0
                } else {
                    sx0 = 1f; sy0 = 0f; sz0 = 0f
                }

                // n0 = cross(T, S0)
                var nx0 = ty * sz0 - tz * sy0
                var ny0 = tz * sx0 - tx * sz0
                var nz0 = tx * sy0 - ty * sx0
                val nl0 = hypot(hypot(nx0.toDouble(), ny0.toDouble()), nz0.toDouble()).toFloat().coerceAtLeast(1e-5f)
                nx0 /= nl0; ny0 /= nl0; nz0 /= nl0

                val cTw = cos(twistRad)
                val sTw = sin(twistRad)
                val halfW = w * 0.5f
                val sx = (sx0 * cTw + nx0 * sTw) * halfW
                val sy = (sy0 * cTw + ny0 * sTw) * halfW
                val sz = (sz0 * cTw + nz0 * sTw) * halfW

                val nx = -sx0 * sTw + nx0 * cTw
                val ny = -sy0 * sTw + ny0 * cTw
                val nz = -sz0 * sTw + nz0 * cTw

                val tip = hairTipStart + (hairTipEnd - hairTipStart) * t
                val ao = aoMin + (aoMax - aoMin) * smoothstep(0f, 0.85f, t)
                val pin = (pinMin + (pinMax - pinMin) * smoothstep(0.05f, 0.95f, tip)).coerceIn(0f, 1f)
                val cardEdgeMarker = -1.0f - edgeCenter.coerceIn(0f, 1f) * 0.45f
                val iL = addVertex(
                    p[0] - sx, p[1] - sy, p[2] - sz,
                    nx, ny, nz,
                    0.0f, t,
                    tip, cardEdgeMarker, ao, pin, tierCode, 1.0f, refVertex
                )
                val iR = addVertex(
                    p[0] + sx, p[1] + sy, p[2] + sz,
                    nx, ny, nz,
                    1.0f, t,
                    tip, cardEdgeMarker, ao, pin, tierCode, 1.0f, refVertex
                )
                rings.add(iL to iR)
            }
            for (i in 0 until rings.size - 1) {
                val (a0, b0) = rings[i]
                val (a1, b1) = rings[i + 1]
                indices.add(a0); indices.add(b0); indices.add(a1)
                indices.add(b0); indices.add(b1); indices.add(a1)
            }
        }

        fun addBunSphereCards(
            cx: Float,
            cy: Float,
            cz: Float,
            rx: Float,
            ry: Float,
            rz: Float,
            layers: Int = 3,
            cardsPerLayer: Int = 6,
            tipWeight: Float = 0.22f,
            messiness: Float = 0f,
            tierCode: Float = 0.35f
        ) {
            for (ly in 0 until layers) {
                val lt = (ly + 1f) / layers.toFloat()
                val scale = 0.62f + 0.38f * lt
                val strips = cardsPerLayer + ly * 2
                for (c in 0 until strips) {
                    val ang0 = (c.toFloat() / strips.toFloat()) * (2f * PI.toFloat()) + ly * 0.41f
                    val jitter = if (messiness > 0f) sin(c * 2.7f + ly * 1.9f) * messiness * 0.016f else 0f
                    val pts = ArrayList<FloatArray>(5)
                    for (s in 0..4) {
                        val st = s / 4f
                        val phi = (st - 0.15f) * PI.toFloat() * 0.92f
                        val theta = ang0 + st * 0.85f
                        val rad = sin(phi.coerceIn(0.08f, PI.toFloat() - 0.08f))
                        val py = cy + cos(phi) * ry * scale + jitter * st
                        val px = cx + cos(theta) * rx * scale * rad + jitter
                        val pz = cz + sin(theta) * rz * scale * rad
                        pts.add(floatArrayOf(px, py, pz))
                    }
                    val side = floatArrayOf(-sin(ang0), 0.15f, cos(ang0))
                    addRibbonStrip(
                        pts = pts,
                        widthStart = rx * 0.44f,
                        widthEnd = rx * 0.30f,
                        sideDir = side,
                        hairTipStart = tipWeight * 0.5f,
                        hairTipEnd = tipWeight + 0.14f * lt,
                        edgeCenter = 0.95f,
                        tierCode = tierCode,
                        twistRad = if (ly >= layers - 1) ((c % 2) * 2 - 1) * 0.56f else 0f,
                        aoMin = 0.22f + ly * 0.14f,
                        aoMax = 0.65f + ly * 0.14f,
                        pinMin = 0.02f,
                        pinMax = 0.22f
                    )
                }
            }
        }

        fun build(
            morphPos: List<FloatArray>,
            morphNrm: List<FloatArray?>
        ): GlbPrimitiveData {
            val addedCount = refVertForAdded.size
            val totalVerts = ownedBaseVertCount + addedCount
            val expMorphPos = morphPos.map { src ->
                val out = FloatArray(totalVerts * 3)
                if (ownedBaseVertCount > 0) {
                    src.copyInto(out, 0, 0, min(src.size, ownedBaseVertCount * 3))
                }
                for (a in 0 until addedCount) {
                    val rv = refVertForAdded[a]
                    if (rv * 3 + 2 < src.size) {
                        val d = (ownedBaseVertCount + a) * 3
                        val s = rv * 3
                        out[d] = src[s]; out[d + 1] = src[s + 1]; out[d + 2] = src[s + 2]
                    }
                }
                out
            }
            val expMorphNrm = morphNrm.map { src ->
                src?.let { arr ->
                    val out = FloatArray(totalVerts * 3)
                    if (ownedBaseVertCount > 0) {
                        arr.copyInto(out, 0, 0, min(arr.size, ownedBaseVertCount * 3))
                    }
                    for (a in 0 until addedCount) {
                        val rv = refVertForAdded[a]
                        if (rv * 3 + 2 < arr.size) {
                            val d = (ownedBaseVertCount + a) * 3
                            val s = rv * 3
                            out[d] = arr[s]; out[d + 1] = arr[s + 1]; out[d + 2] = arr[s + 2]
                        }
                    }
                    out
                }
            }

            return morphSrcBase.copy(
                indices = indices.toIntArray(),
                positions = pos.toFloatArray(),
                normals = nrm?.toFloatArray(),
                uvs = uvs.toFloatArray(),
                skinIndices = skinIdx?.toIntArray(),
                skinWeights = skinW?.toFloatArray(),
                ccHair = ccHair.toFloatArray(),
                ccEdge = ccEdge.toFloatArray(),
                vertexColors = vertexColors.toFloatArray(),
                morphPos = expMorphPos,
                morphNrm = expMorphNrm
            )
        }
    }

    /**
     * Builds the 4 distinct CC4 Smart Hair tiers (`scalpCap`, `baseVolume`, `silhouetteBreakup`, `flyaways`)
     * for 2-pass rendering (`Cutout Core` -> `Feathered Alpha Blend`).
     */
    fun buildLayeredTiers(
        base: GlbPrimitiveData,
        curPos: FloatArray,
        curNrm: FloatArray?,
        curIdx: IntArray,
        morphPos: List<FloatArray>,
        morphNrm: List<FloatArray?>,
        bounds: HairBounds,
        spec: HairStyleSpec
    ): HairTierSet {
        val crownY = bounds.maxY
        val skullCenterY = crownY - 0.105f
        val skullCenterZ = bounds.minZ + bounds.depth * 0.48f
        val hairlineY = crownY - 0.062f + spec.hairlineHeight.coerceIn(-0.5f, 0.5f) * 0.022f

        val scalpAcc = CardMeshAccumulator(base, false, curPos, curNrm, curIdx, 0.0f)
        appendBaseScalpCap(scalpAcc, crownY, skullCenterY, skullCenterZ, hairlineY)

        val volAcc = CardMeshAccumulator(base, true, curPos, curNrm, curIdx, 0.35f)
        if (spec.bangs.isNotEmpty() && spec.bangs != "none") {
            appendModularBangs(volAcc, spec.bangs, hairlineY, skullCenterZ, spec.waveAmp)
        }
        if (spec.attachmentMode.isNotEmpty() && spec.attachmentMode != "none") {
            appendAttachment(volAcc, spec.attachmentMode, crownY, skullCenterY, skullCenterZ, spec)
        }

        val silAcc = CardMeshAccumulator(base, false, curPos, curNrm, curIdx, 0.70f)
        appendSilhouetteBreakupCards(silAcc, curPos, curNrm, crownY, skullCenterZ, spec.waveAmp, spec.volumeScale)

        val flyAcc = CardMeshAccumulator(base, false, curPos, curNrm, curIdx, 1.0f)
        val flyAmount = spec.flyaways.coerceIn(0f, 1f)
        if (flyAmount > 0.05f) {
            appendFlyawayStrands(flyAcc, curPos, curNrm, crownY, skullCenterZ, flyAmount, spec.waveAmp)
        }

        return HairTierSet(
            scalpCap = scalpAcc.build(morphPos, morphNrm),
            baseVolume = volAcc.build(morphPos, morphNrm),
            silhouetteBreakup = silAcc.build(morphPos, morphNrm),
            flyaways = flyAcc.build(morphPos, morphNrm)
        )
    }

    /**
     * Merged single-mesh builder combining all 4 CC4 tiers while preserving vertices `0 until curPos.size/3`
     * at the front for backwards compatibility and GLB export.
     */
    fun appendLayeredCards(
        base: GlbPrimitiveData,
        curPos: FloatArray,
        curNrm: FloatArray?,
        curIdx: IntArray,
        morphPos: List<FloatArray>,
        morphNrm: List<FloatArray?>,
        bounds: HairBounds,
        spec: HairStyleSpec
    ): GlbPrimitiveData {
        val acc = CardMeshAccumulator(base, true, curPos, curNrm, curIdx, 0.35f)
        val crownY = bounds.maxY
        val skullCenterY = crownY - 0.105f
        val skullCenterZ = bounds.minZ + bounds.depth * 0.48f
        val hairlineY = crownY - 0.062f + spec.hairlineHeight.coerceIn(-0.5f, 0.5f) * 0.022f

        appendBaseScalpCap(acc, crownY, skullCenterY, skullCenterZ, hairlineY)

        if (spec.bangs.isNotEmpty() && spec.bangs != "none") {
            appendModularBangs(acc, spec.bangs, hairlineY, skullCenterZ, spec.waveAmp)
        }

        if (spec.attachmentMode.isNotEmpty() && spec.attachmentMode != "none") {
            appendAttachment(acc, spec.attachmentMode, crownY, skullCenterY, skullCenterZ, spec)
        }

        appendSilhouetteBreakupCards(acc, curPos, curNrm, crownY, skullCenterZ, spec.waveAmp, spec.volumeScale)

        val flyAmount = spec.flyaways.coerceIn(0f, 1f)
        if (flyAmount > 0.05f) {
            appendFlyawayStrands(acc, curPos, curNrm, crownY, skullCenterZ, flyAmount, spec.waveAmp)
        }

        return acc.build(morphPos, morphNrm)
    }

    private fun appendBaseScalpCap(
        acc: CardMeshAccumulator,
        crownY: Float,
        skullCenterY: Float,
        skullCenterZ: Float,
        hairlineY: Float
    ) {
        // Fitted inner dome with painted vertex alpha (A = 0.0 on forehead/temples/nape, 1.0 on crown)
        // and dark crown AO (R = 0.14..0.28) to prevent light leaking through parted cards.
        val capStepsX = 8
        val capStepsZ = 7
        val grid = Array(capStepsZ + 1) { IntArray(capStepsX + 1) { -1 } }
        for (iz in 0..capStepsZ) {
            val zt = iz.toFloat() / capStepsZ.toFloat()
            val phiZ = (zt - 0.48f) * PI.toFloat() * 0.88f
            for (ix in 0..capStepsX) {
                val xt = ix.toFloat() / capStepsX.toFloat()
                val phiX = (xt - 0.5f) * PI.toFloat() * 0.86f
                val ux = sin(phiX) * cos(phiZ * 0.45f)
                val uy = (cos(phiX) * cos(phiZ)).coerceAtLeast(0.02f)
                val uz = sin(phiZ) * 0.92f
                val rx = 0.070f
                val ry = 0.090f
                val rz = 0.086f
                val px = ux * rx
                val py = skullCenterY + uy * ry
                val pz = skullCenterZ + uz * rz
                if (py > crownY - 0.145f) {
                    // Feather alpha to 0.0 around forehead, temples, and nape perimeters
                    val isPerimeter = iz == 0 || iz == capStepsZ || ix == 0 || ix == capStepsX
                    val frontFade = 1f - smoothstep(skullCenterZ + 0.032f, skullCenterZ + 0.076f, pz)
                    val templeFade = 1f - smoothstep(0.044f, 0.068f, abs(px))
                    val napeFade = smoothstep(hairlineY - 0.062f, hairlineY - 0.015f, py)
                    val perimeterAlpha = if (isPerimeter) 0f else (frontFade * templeFade * napeFade).coerceIn(0f, 1f)
                    val aoVal = (0.14f + 0.14f * (1f - uy)).coerceIn(0.12f, 0.28f)
                    val idx = acc.addVertex(
                        x = px, y = py, z = pz,
                        nx = ux, ny = uy, nz = uz,
                        u = xt, v = zt,
                        hairTip = 0.0f,
                        edgeWeight = -2.0f,
                        ao = aoVal,
                        pinWeight = 0.0f,
                        tierCode = 0.0f,
                        alphaSoft = perimeterAlpha
                    )
                    grid[iz][ix] = idx
                }
            }
        }
        for (iz in 0 until capStepsZ) {
            for (ix in 0 until capStepsX) {
                val a = grid[iz][ix]; val b = grid[iz][ix + 1]
                val c = grid[iz + 1][ix]; val d = grid[iz + 1][ix + 1]
                if (a >= 0 && b >= 0 && c >= 0 && d >= 0) {
                    acc.indices.add(a); acc.indices.add(b); acc.indices.add(c)
                    acc.indices.add(b); acc.indices.add(d); acc.indices.add(c)
                }
            }
        }
    }

    private fun appendSilhouetteBreakupCards(
        acc: CardMeshAccumulator,
        curPos: FloatArray,
        curNrm: FloatArray?,
        crownY: Float,
        skullCenterZ: Float,
        waveAmp: Float,
        volumeScale: Float
    ) {
        val count = acc.baseSrcVertCount
        if (count < 16) return
        val desired = 14
        val stride = max(1, count / (desired * 4))
        var added = 0
        var v = 0
        while (v < count && added < desired) {
            val o = v * 3
            val x = curPos[o]
            val y = curPos[o + 1]
            val z = curPos[o + 2]
            val tipVal = (acc.morphSrcBase.ccHair?.getOrNull(v) ?: 0.22f).coerceIn(0f, 1f)
            // Select outer crown/side/rear silhouette anchors
            if (tipVal > 0.10f || (y > crownY - 0.13f && (abs(x) > 0.042f || z < skullCenterZ - 0.03f))) {
                val nx = curNrm?.getOrNull(o) ?: if (x >= 0f) 0.5f else -0.5f
                val ny = curNrm?.getOrNull(o + 1) ?: 0.25f
                val nz = curNrm?.getOrNull(o + 2) ?: ((z - skullCenterZ) * 4f)
                val nl = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat().coerceAtLeast(1e-4f)
                val ux = nx / nl; val uy = ny / nl; val uz = nz / nl

                // Twist 30°–45° (0.54..0.76 rad) along normal so silhouette never looks flat from side angle
                val sign = if (added % 2 == 0) 1f else -1f
                val twistRad = sign * (0.54f + 0.22f * ((added % 3) / 2f))
                val cardLen = 0.056f + (added % 3) * 0.014f + volumeScale.coerceAtLeast(0f) * 0.015f
                val pts = ArrayList<FloatArray>(4)
                for (s in 0..3) {
                    val t = s / 3f
                    val outOffset = 0.002f + t * 0.0045f
                    val swayX = sin(t * 3.1f + added * 1.4f) * (0.004f + waveAmp * 0.007f)
                    val swayZ = cos(t * 2.6f + added) * 0.003f
                    pts.add(
                        floatArrayOf(
                            x + ux * outOffset + swayX,
                            y + uy * (outOffset * 0.2f) - t * cardLen,
                            z + uz * outOffset + swayZ
                        )
                    )
                }
                acc.addRibbonStrip(
                    pts = pts,
                    widthStart = 0.016f,
                    widthEnd = 0.009f,
                    sideDir = floatArrayOf(-uz, 0.18f, ux),
                    hairTipStart = max(0.18f, tipVal),
                    hairTipEnd = min(1.0f, max(0.45f, tipVal + 0.42f)),
                    edgeCenter = 0.72f,
                    tierCode = 0.70f,
                    twistRad = twistRad,
                    aoMin = 0.46f,
                    aoMax = 0.96f,
                    pinMin = max(0.14f, tipVal * 0.6f),
                    pinMax = 0.92f,
                    refVertex = v
                )
                added++
                v += stride * 3
            } else {
                v += stride
            }
        }
    }

    private fun appendModularBangs(
        acc: CardMeshAccumulator,
        bangs: String,
        hairlineY: Float,
        skullCenterZ: Float,
        waveAmp: Float
    ) {
        val browZ = skullCenterZ + 0.092f
        val rootY = hairlineY + 0.024f
        when (bangs) {
            "curtain" -> {
                for (side in listOf(-1f, 1f)) {
                    for (layer in 0..1) {
                        val pts = ArrayList<FloatArray>(5)
                        val lOff = layer * 0.004f
                        for (s in 0..4) {
                            val t = s / 4f
                            val x = side * (0.008f + t * 0.068f + layer * 0.007f)
                            val y = rootY + 0.006f - t * (0.072f - layer * 0.010f)
                            val z = browZ - 0.004f + sin(t * PI.toFloat() * 0.72f) * 0.016f + lOff - t * t * 0.028f
                            pts.add(floatArrayOf(x, y, z))
                        }
                        acc.addRibbonStrip(
                            pts = pts,
                            widthStart = 0.024f,
                            widthEnd = 0.016f,
                            sideDir = floatArrayOf(side * 0.55f, 0.1f, -0.82f),
                            hairTipStart = 0.06f,
                            hairTipEnd = 0.48f,
                            edgeCenter = 0.85f,
                            tierCode = 0.35f,
                            twistRad = side * (if (layer == 1) 0.55f else 0.18f),
                            aoMin = 0.22f,
                            aoMax = 0.94f,
                            pinMin = 0.02f,
                            pinMax = 0.72f
                        )
                    }
                }
            }
            "blunt" -> {
                val strips = 5
                for (i in 0 until strips) {
                    val f = (i.toFloat() / (strips - 1f)) * 2f - 1f
                    val pts = ArrayList<FloatArray>(4)
                    for (s in 0..3) {
                        val t = s / 3f
                        val x = f * (0.056f + t * 0.006f)
                        val y = rootY + 0.008f - t * 0.052f
                        val z = browZ - abs(f) * 0.016f + sin(t * PI.toFloat() * 0.6f) * 0.012f
                        pts.add(floatArrayOf(x, y, z))
                    }
                    acc.addRibbonStrip(
                        pts = pts,
                        widthStart = 0.030f,
                        widthEnd = 0.028f,
                        sideDir = floatArrayOf(1f, 0f, -f * 0.35f),
                        hairTipStart = 0.05f,
                        hairTipEnd = 0.40f,
                        edgeCenter = 0.92f,
                        tierCode = 0.35f,
                        aoMin = 0.20f,
                        aoMax = 0.92f,
                        pinMin = 0.02f,
                        pinMax = 0.58f
                    )
                }
            }
            "wispy" -> {
                val offsets = floatArrayOf(-0.048f, -0.022f, 0.0f, 0.024f, 0.050f)
                for ((idx, bx) in offsets.withIndex()) {
                    val pts = ArrayList<FloatArray>(4)
                    val lenMod = if (idx % 2 == 0) 0.056f else 0.044f
                    for (s in 0..3) {
                        val t = s / 3f
                        val x = bx + sin(t * 2.5f + idx) * (0.005f + waveAmp * 0.006f)
                        val y = rootY + 0.008f - t * lenMod
                        val z = browZ - abs(bx) * 0.32f + sin(t * 1.8f) * 0.013f
                        pts.add(floatArrayOf(x, y, z))
                    }
                    acc.addRibbonStrip(
                        pts = pts,
                        widthStart = 0.014f,
                        widthEnd = 0.006f,
                        sideDir = floatArrayOf(1f, 0f, -bx * 2f),
                        hairTipStart = 0.08f,
                        hairTipEnd = 0.50f,
                        edgeCenter = 0.65f,
                        tierCode = 0.35f,
                        twistRad = if (idx % 2 == 0) 0.52f else -0.42f,
                        aoMin = 0.26f,
                        aoMax = 0.95f,
                        pinMin = 0.05f,
                        pinMax = 0.68f
                    )
                }
            }
            "baby_hairs" -> {
                for (side in listOf(-1f, 1f)) {
                    for (swoop in 0..1) {
                        val pts = ArrayList<FloatArray>(4)
                        val yBase = hairlineY - 0.008f - swoop * 0.014f
                        for (s in 0..3) {
                            val t = s / 3f
                            val x = side * (0.024f + swoop * 0.022f + t * 0.026f)
                            val y = yBase - sin(t * PI.toFloat()) * 0.011f
                            val z = browZ - abs(x) * 0.48f - t * 0.010f
                            pts.add(floatArrayOf(x, y, z))
                        }
                        acc.addRibbonStrip(
                            pts = pts,
                            widthStart = 0.008f,
                            widthEnd = 0.003f,
                            sideDir = floatArrayOf(0f, 1f, 0f),
                            hairTipStart = 0.02f,
                            hairTipEnd = 0.16f,
                            edgeCenter = 0.78f,
                            tierCode = 0.35f,
                            aoMin = 0.28f,
                            aoMax = 0.78f,
                            pinMin = 0.0f,
                            pinMax = 0.08f
                        )
                    }
                }
            }
            "curly_fringe" -> {
                val cols = 6
                for (c in 0 until cols) {
                    val f = (c.toFloat() / (cols - 1f)) * 2f - 1f
                    val pts = ArrayList<FloatArray>(6)
                    for (s in 0..5) {
                        val t = s / 5f
                        val spiral = t * 5.2f + c * 1.1f
                        val x = f * 0.056f + cos(spiral) * 0.010f
                        val y = rootY + 0.008f - t * 0.058f
                        val z = browZ - abs(f) * 0.020f + 0.014f * sin(t * 2f) + sin(spiral) * 0.010f
                        pts.add(floatArrayOf(x, y, z))
                    }
                    acc.addRibbonStrip(
                        pts = pts,
                        widthStart = 0.017f,
                        widthEnd = 0.010f,
                        sideDir = floatArrayOf(1f, 0.2f, -f * 0.4f),
                        hairTipStart = 0.08f,
                        hairTipEnd = 0.54f,
                        edgeCenter = 0.85f,
                        tierCode = 0.35f,
                        twistRad = if (c % 2 == 0) 0.58f else -0.58f,
                        aoMin = 0.24f,
                        aoMax = 0.96f,
                        pinMin = 0.04f,
                        pinMax = 0.74f
                    )
                }
            }
        }
    }

    private fun appendAttachment(
        acc: CardMeshAccumulator,
        mode: String,
        crownY: Float,
        skullCenterY: Float,
        skullCenterZ: Float,
        spec: HairStyleSpec
    ) {
        when (mode) {
            "top_knot" -> {
                acc.addBunSphereCards(
                    cx = 0f,
                    cy = crownY + 0.018f,
                    cz = skullCenterZ - 0.030f,
                    rx = 0.044f,
                    ry = 0.036f,
                    rz = 0.044f,
                    layers = 3,
                    cardsPerLayer = 6,
                    tipWeight = 0.18f,
                    messiness = 0.1f
                )
            }
            "messy_bun" -> {
                acc.addBunSphereCards(
                    cx = 0f,
                    cy = crownY - 0.008f,
                    cz = skullCenterZ - 0.068f,
                    rx = 0.058f,
                    ry = 0.048f,
                    rz = 0.055f,
                    layers = 3,
                    cardsPerLayer = 7,
                    tipWeight = 0.28f,
                    messiness = 0.85f
                )
            }
            "space_buns" -> {
                for (side in listOf(-1f, 1f)) {
                    acc.addBunSphereCards(
                        cx = side * 0.068f,
                        cy = crownY + 0.008f,
                        cz = skullCenterZ - 0.024f,
                        rx = 0.042f,
                        ry = 0.038f,
                        rz = 0.042f,
                        layers = 3,
                        cardsPerLayer = 6,
                        tipWeight = 0.22f,
                        messiness = 0.25f
                    )
                }
            }
            "puff_balls" -> {
                for (side in listOf(-1f, 1f)) {
                    acc.addBunSphereCards(
                        cx = side * 0.076f,
                        cy = crownY + 0.012f,
                        cz = skullCenterZ - 0.018f,
                        rx = 0.062f,
                        ry = 0.058f,
                        rz = 0.060f,
                        layers = 4,
                        cardsPerLayer = 7,
                        tipWeight = 0.34f,
                        messiness = 0.95f
                    )
                }
            }
            "claw_clip" -> {
                val topY = crownY - 0.025f
                val backZ = skullCenterZ - 0.095f
                for (c in -2..2) {
                    val pts = ArrayList<FloatArray>(5)
                    for (s in 0..4) {
                        val t = s / 4f
                        val x = c * 0.014f * (1f - t * 0.45f)
                        val y = topY - 0.095f + t * 0.125f
                        val z = backZ - sin(t * PI.toFloat()) * 0.022f - t * 0.008f
                        pts.add(floatArrayOf(x, y, z))
                    }
                    acc.addRibbonStrip(
                        pts = pts,
                        widthStart = 0.024f,
                        widthEnd = 0.016f,
                        sideDir = floatArrayOf(1f, 0f, 0f),
                        hairTipStart = 0.18f,
                        hairTipEnd = 0.62f,
                        edgeCenter = 0.90f,
                        tierCode = 0.35f,
                        twistRad = if (c % 2 == 0) 0.35f else -0.35f,
                        aoMin = 0.24f,
                        aoMax = 0.92f
                    )
                }
            }
            "half_up" -> {
                acc.addBunSphereCards(
                    cx = 0f,
                    cy = crownY - 0.038f,
                    cz = skullCenterZ - 0.088f,
                    rx = 0.038f,
                    ry = 0.028f,
                    rz = 0.034f,
                    layers = 2,
                    cardsPerLayer = 5,
                    tipWeight = 0.25f,
                    messiness = 0.35f
                )
            }
            "box_braids", "twists", "locs_loose" -> {
                val strandCount = if (mode == "box_braids") 16 else 14
                val lenScale = (1f + spec.lengthScale * 0.55f).coerceIn(0.45f, 1.65f)
                val dropLen = 0.26f * lenScale
                val thickness = when (mode) {
                    "box_braids" -> 0.013f
                    "twists" -> 0.016f
                    else -> 0.018f
                }
                for (i in 0 until strandCount) {
                    val frac = i.toFloat() / (strandCount - 1f)
                    val az = -PI.toFloat() * 0.88f + frac * (PI.toFloat() * 1.76f)
                    val rootR = 0.088f
                    val rx = sin(az) * rootR
                    val rz = skullCenterZ - cos(az) * rootR
                    val ry = crownY - 0.068f
                    val pts = ArrayList<FloatArray>(6)
                    for (s in 0..5) {
                        val t = s / 5f
                        val flare = 0.034f * t + (if (abs(rx) > 0.045f) 0.015f * t else 0f)
                        val wave = sin(t * 9f + i * 1.3f) * (if (mode == "twists") 0.008f else 0.005f)
                        val px = rx + sin(az) * flare + wave
                        val py = ry - t * dropLen
                        val pz = rz - cos(az) * flare + cos(t * 7f + i) * 0.004f
                        pts.add(floatArrayOf(px, py, pz))
                    }
                    acc.addRibbonStrip(
                        pts = pts,
                        widthStart = thickness,
                        widthEnd = thickness * 0.78f,
                        sideDir = floatArrayOf(cos(az), 0f, sin(az)),
                        hairTipStart = 0.12f,
                        hairTipEnd = 0.92f,
                        edgeCenter = 0.92f,
                        tierCode = 0.35f,
                        twistRad = if (i % 2 == 0) 0.54f else -0.54f,
                        aoMin = 0.18f,
                        aoMax = 0.98f,
                        pinMin = 0.04f,
                        pinMax = 1.0f
                    )
                }
            }
            "locs_bun" -> {
                acc.addBunSphereCards(
                    cx = 0f,
                    cy = crownY + 0.022f,
                    cz = skullCenterZ - 0.040f,
                    rx = 0.056f,
                    ry = 0.048f,
                    rz = 0.054f,
                    layers = 3,
                    cardsPerLayer = 8,
                    tipWeight = 0.25f,
                    messiness = 0.45f
                )
            }
            "cornrows" -> {
                val rows = 7
                for (r in 0 until rows) {
                    val f = (r.toFloat() / (rows - 1f)) * 2f - 1f
                    val pts = ArrayList<FloatArray>(6)
                    for (s in 0..5) {
                        val t = s / 5f
                        val arch = sin(t * PI.toFloat()) * 0.072f
                        val x = f * 0.068f * (1f - t * 0.35f)
                        val y = skullCenterY + 0.025f + arch - t * 0.055f
                        val z = skullCenterZ + 0.078f - t * 0.175f
                        pts.add(floatArrayOf(x, y, z))
                    }
                    acc.addRibbonStrip(
                        pts = pts,
                        widthStart = 0.015f,
                        widthEnd = 0.012f,
                        sideDir = floatArrayOf(1f, 0f, 0f),
                        hairTipStart = 0.04f,
                        hairTipEnd = 0.25f,
                        edgeCenter = 0.96f,
                        tierCode = 0.35f,
                        aoMin = 0.20f,
                        aoMax = 0.85f,
                        pinMin = 0.0f,
                        pinMax = 0.06f
                    )
                }
            }
        }
    }

    private fun appendFlyawayStrands(
        acc: CardMeshAccumulator,
        curPos: FloatArray,
        curNrm: FloatArray?,
        crownY: Float,
        skullCenterZ: Float,
        flyAmount: Float,
        waveAmp: Float
    ) {
        val count = acc.baseSrcVertCount
        if (count < 12) return
        val desired = (8 + (flyAmount * 12f).toInt()).coerceIn(6, 20)
        val stride = max(1, count / (desired * 4))
        var added = 0
        var v = 0
        while (v < count && added < desired) {
            val o = v * 3
            val x = curPos[o]
            val y = curPos[o + 1]
            val z = curPos[o + 2]
            val tipVal = (acc.morphSrcBase.ccHair?.getOrNull(v) ?: 0.2f).coerceIn(0f, 1f)
            if (tipVal > 0.14f || (y > crownY - 0.12f && abs(x) > 0.045f)) {
                val nx = curNrm?.getOrNull(o) ?: if (x >= 0f) 0.5f else -0.5f
                val ny = curNrm?.getOrNull(o + 1) ?: 0.2f
                val nz = curNrm?.getOrNull(o + 2) ?: ((z - skullCenterZ) * 4f)
                val nl = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat().coerceAtLeast(1e-4f)
                val ux = nx / nl; val uy = ny / nl; val uz = nz / nl

                val pts = ArrayList<FloatArray>(4)
                val flyLen = 0.040f + flyAmount * 0.034f
                for (s in 0..3) {
                    val t = s / 3f
                    // Hover strictly 2–5 mm above the main surface so flyaways catch rim lighting cleanly
                    val liftOut = 0.0022f + t * (0.0012f + flyAmount * 0.0016f)
                    val curl = sin(t * 4.5f + added * 1.7f) * (0.0025f + waveAmp * 0.0055f)
                    pts.add(
                        floatArrayOf(
                            x + ux * liftOut + curl,
                            y + uy * (liftOut * 0.3f) - t * flyLen,
                            z + uz * liftOut
                        )
                    )
                }
                acc.addRibbonStrip(
                    pts = pts,
                    widthStart = 0.0052f,
                    widthEnd = 0.0018f,
                    sideDir = floatArrayOf(-uz, 0.2f, ux),
                    hairTipStart = max(0.25f, tipVal),
                    hairTipEnd = 1.0f,
                    edgeCenter = 0.35f,
                    tierCode = 1.0f,
                    twistRad = if (added % 2 == 0) 0.62f else -0.62f,
                    aoMin = 0.86f,
                    aoMax = 1.0f,
                    pinMin = max(0.28f, tipVal),
                    pinMax = 1.0f,
                    refVertex = v
                )
                added++
                v += stride * 3
            } else {
                v += stride
            }
        }
    }
}
