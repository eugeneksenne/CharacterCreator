package com.example

import com.example.core.character.BodyFitDeformer
import com.example.core.character.BodySurfaceIndex
import com.example.core.character.CatalogueHierarchy
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.gltf.GlbPrimitiveData
import com.example.core.simulation.ClothFabricPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class BodyFitDeformerTest {

    /** Builds a contoured torso cylinder (chest/bust bulge, pinched waist, flared hips). */
    private fun buildContouredTorsoMesh(
        rows: Int = 24,
        cols: Int = 24,
        radiusFn: (yNorm: Float, angle: Double) -> Float,
        skinIndices: IntArray? = null,
        skinWeights: FloatArray? = null
    ): GlbPrimitiveData {
        val pos = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (r in 0..rows) {
            val yNorm = r.toFloat() / rows
            val y = 0.85f + yNorm * 0.55f // waist/hips 0.85 .. shoulders 1.40
            for (c in 0..cols) {
                val ang = (c.toFloat() / cols) * Math.PI * 2.0
                val rad = radiusFn(yNorm, ang)
                pos.add((cos(ang) * rad).toFloat())
                pos.add(y)
                pos.add((sin(ang) * rad).toFloat())
            }
        }
        val stride = cols + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val a = r * stride + c
                val b = a + stride
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(b); idx.add(b + 1); idx.add(a + 1)
            }
        }
        val posArr = pos.toFloatArray()
        val idxArr = idx.toIntArray()
        val nrmArr = BodyFitDeformer.computeVertexNormals(posArr, idxArr)
        return GlbPrimitiveData(
            materialIndex = null,
            indices = idxArr,
            positions = posArr,
            normals = nrmArr,
            uvs = null,
            skinIndices = skinIndices,
            skinWeights = skinWeights,
            ccZone = null,
            ccHair = null,
            ccEdge = null,
            clothPin = null,
            morphPos = emptyList(),
            morphNrm = emptyList(),
            targetNames = emptyList()
        )
    }

    private fun hourglassRadius(yNorm: Float, ang: Double): Float {
        // Hips (yNorm ~ 0.12): 0.165, Waist (yNorm ~ 0.45): 0.120, Chest/Bust (yNorm ~ 0.78): 0.155
        val hip = 0.045 * Math.exp(-Math.pow((yNorm - 0.12) / 0.16, 2.0))
        val bust = 0.040 * Math.exp(-Math.pow((yNorm - 0.78) / 0.16, 2.0)) *
            (1.0 + 0.35 * sin(ang).coerceAtLeast(0.0)) // extra forward (+Z) contour
        return (0.118 + hip + bust).toFloat()
    }

    private fun avgRadiusAtBand(pos: FloatArray, yMin: Float, yMax: Float): Double {
        var sum = 0.0
        var n = 0
        var i = 0
        while (i + 2 < pos.size) {
            val y = pos[i + 1]
            if (y in yMin..yMax) {
                sum += hypot(pos[i].toDouble(), pos[i + 2].toDouble())
                n++
            }
            i += 3
        }
        return sum / n
    }

    @Test
    fun tightConformsToHourglassContoursAndBeatsNormalAndLoose() {
        val body = buildContouredTorsoMesh(radiusFn = ::hourglassRadius)
        val bodySurface = BodySurfaceIndex(body.positions, body.normals, body.indices)

        // Straight baggy shirt cylinder sitting comfortably around the widest point (0.195m)
        val shirt = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.195f })

        val normalSpec = FashionTaxonomy.applyFitMode(GarmentStyleSpec(), GarmentFitMode.NORMAL, true)
        val looseSpec = FashionTaxonomy.applyFitMode(GarmentStyleSpec(), GarmentFitMode.LOOSE, true)
        val tightSpec = FashionTaxonomy.applyFitMode(GarmentStyleSpec(), GarmentFitMode.TIGHT, true)

        val normalStyled = GarmentStyler.stylePrimitive(shirt, normalSpec)
        val looseStyled = GarmentStyler.stylePrimitive(shirt, looseSpec)
        val tightStyled = GarmentStyler.stylePrimitive(shirt, tightSpec)
        val tightFit = BodyFitDeformer.deformToBody(
            styledPrimitive = tightStyled.primitive,
            garmentMorphedPositions = tightStyled.primitive.positions,
            garmentMorphedNormals = tightStyled.primitive.normals,
            bodySurface = bodySurface,
            spec = tightSpec,
            slot = "top",
            clothingId = "tshirt",
            boneNames = emptyList(),
            fabricPreset = "cotton_jersey"
        )

        val waistYMin = 0.85f + 0.40f * 0.55f
        val waistYMax = 0.85f + 0.50f * 0.55f
        val hipYMin = 0.85f + 0.08f * 0.55f
        val hipYMax = 0.85f + 0.18f * 0.55f
        val chestYMin = 0.85f + 0.72f * 0.55f
        val chestYMax = 0.85f + 0.84f * 0.55f

        val tightWaistR = avgRadiusAtBand(tightFit.fittedPositions, waistYMin, waistYMax)
        val tightHipR = avgRadiusAtBand(tightFit.fittedPositions, hipYMin, hipYMax)
        val tightChestR = avgRadiusAtBand(tightFit.fittedPositions, chestYMin, chestYMax)

        val normalWaistR = avgRadiusAtBand(normalStyled.primitive.positions, waistYMin, waistYMax)
        val looseWaistR = avgRadiusAtBand(looseStyled.primitive.positions, waistYMin, waistYMax)

        // Strict ordering: Tight << Normal < Loose
        assertTrue("Tight waist ($tightWaistR) must be far tighter than Normal ($normalWaistR)", tightWaistR < normalWaistR - 0.05)
        assertTrue("Normal waist ($normalWaistR) must be tighter than Loose ($looseWaistR)", normalWaistR < looseWaistR - 0.005)

        // Proves genuine body-contour hugging (NOT uniform scaling!): waist pulls in narrower than both hips and chest
        assertTrue("Tight waist ($tightWaistR) must cinch inside hips ($tightHipR)", tightWaistR < tightHipR - 0.025)
        assertTrue("Tight waist ($tightWaistR) must cinch inside chest/bust ($tightChestR)", tightWaistR < tightChestR - 0.020)
        assertTrue("Average clearance after Tight (${tightFit.stats.avgDistanceAfter}) must be dramatically lower than before (${tightFit.stats.avgDistanceBefore})", tightFit.stats.avgDistanceAfter < tightFit.stats.avgDistanceBefore * 0.35f)
    }

    @Test
    fun tightPreventsBodyClippingByPushingIntersectingVerticesOutside() {
        val body = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.150f })
        val bodySurface = BodySurfaceIndex(body.positions, body.normals, body.indices)

        // Garment intentionally starts 12mm INSIDE the body mesh!
        val intersecting = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.138f })
        val tightSpec = FashionTaxonomy.applyFitMode(GarmentStyleSpec(), GarmentFitMode.TIGHT, true)
        val fit = BodyFitDeformer.deformToBody(
            styledPrimitive = intersecting,
            garmentMorphedPositions = intersecting.positions,
            garmentMorphedNormals = intersecting.normals,
            bodySurface = bodySurface,
            spec = tightSpec,
            slot = "top",
            clothingId = "tshirt",
            boneNames = emptyList(),
            fabricPreset = "cotton_jersey"
        )

        val avgR = avgRadiusAtBand(fit.fittedPositions, 0.90f, 1.35f)
        assertTrue("Intersecting vertices must be pushed strictly outside body 0.150m (got $avgR)", avgR >= 0.1505)
        assertTrue("Expected pushed-out count > 0", fit.stats.verticesPushedOut > 0)
        assertTrue("Min distance after fit (${fit.stats.minDistanceAfter}) must stay non-penetrating", fit.stats.minDistanceAfter >= BodyFitDeformer.HIGH_STRETCH_PROFILE.minSafeClearance - 1e-4f)
    }

    @Test
    fun stretchFabricHugsCloserThanStructuredFabricAndTightensClothPhysics() {
        val body = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.145f })
        val bodySurface = BodySurfaceIndex(body.positions, body.normals, body.indices)
        val garment = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.185f })
        val tightSpec = FashionTaxonomy.applyFitMode(GarmentStyleSpec(), GarmentFitMode.TIGHT, true)

        val stretchFit = BodyFitDeformer.deformToBody(
            styledPrimitive = garment,
            garmentMorphedPositions = garment.positions,
            garmentMorphedNormals = garment.normals,
            bodySurface = bodySurface,
            spec = tightSpec,
            slot = "top",
            clothingId = "tshirt",
            boneNames = emptyList(),
            fabricPreset = "cotton_jersey"
        )
        val denimFit = BodyFitDeformer.deformToBody(
            styledPrimitive = garment,
            garmentMorphedPositions = garment.positions,
            garmentMorphedNormals = garment.normals,
            bodySurface = bodySurface,
            spec = tightSpec,
            slot = "bottom",
            clothingId = "jeans",
            boneNames = emptyList(),
            fabricPreset = "denim"
        )

        assertTrue(
            "Stretch jersey (${stretchFit.stats.avgDistanceAfter}) must hug closer than structured denim (${denimFit.stats.avgDistanceAfter})",
            stretchFit.stats.avgDistanceAfter < denimFit.stats.avgDistanceAfter
        )

        val normalPhys = ClothFabricPresets.resolveParams("tshirt", "top", null, null, isTightFit = false)
        val tightPhys = ClothFabricPresets.resolveParams("tshirt", "top", null, null, isTightFit = true)
        assertTrue(tightPhys.limitSlack < normalPhys.limitSlack)
        assertTrue(tightPhys.layerThickness < normalPhys.layerThickness)
        assertTrue(tightPhys.maxDistance < normalPhys.maxDistance)
        assertTrue(tightPhys.wind < normalPhys.wind)
    }

    @Test
    fun wideLegRetainsLowerLegSilhouetteWhileOversizedCutStillTightens() {
        val legBody = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.120f })
        val legSurface = BodySurfaceIndex(legBody.positions, legBody.normals, legBody.indices)
        val pants = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.185f })

        val skinnyTight = FashionTaxonomy.applyFitMode(
            CatalogueHierarchy.cutById("skinny")!!.toBaseStyleSpec(),
            GarmentFitMode.TIGHT,
            true
        )
        val wideTight = FashionTaxonomy.applyFitMode(
            CatalogueHierarchy.cutById("wide_leg")!!.toBaseStyleSpec(),
            GarmentFitMode.TIGHT,
            true
        )

        val skinnyFit = BodyFitDeformer.deformToBody(
            pants, pants.positions, pants.normals, legSurface,
            skinnyTight, "bottom", "jeans", emptyList(), "denim"
        )
        val wideFit = BodyFitDeformer.deformToBody(
            pants, pants.positions, pants.normals, legSurface,
            wideTight, "bottom", "jeans", emptyList(), "denim"
        )

        // Lower hem keeps wide-leg character compared to skinny in Tight mode
        val skinnyHem = avgRadiusAtBand(skinnyFit.fittedPositions, 0.85f, 0.96f)
        val wideHem = avgRadiusAtBand(wideFit.fittedPositions, 0.85f, 0.96f)
        assertTrue("Wide-leg hem ($wideHem) must remain wider than skinny hem ($skinnyHem) even in Tight mode", wideHem > skinnyHem + 0.02)

        // Oversized-cut T-shirt must NOT block Tight mode with forced fitEase=0.25f
        val oversizedBase = GarmentStyleSpec(cut = "oversized", fitEase = 0.28f)
        val oversizedTight = FashionTaxonomy.applyFitMode(oversizedBase, GarmentFitMode.TIGHT, true)
        val oversizedNormal = FashionTaxonomy.applyFitMode(oversizedBase, GarmentFitMode.NORMAL, true)
        val resTight = GarmentStyler.stylePrimitive(pants, oversizedTight)
        val resNormal = GarmentStyler.stylePrimitive(pants, oversizedNormal)
        val rTight = avgRadiusAtBand(resTight.primitive.positions, 1.0f, 1.25f)
        val rNormal = avgRadiusAtBand(resNormal.primitive.positions, 1.0f, 1.25f)
        assertEquals("tight", oversizedTight.fitMode)
        assertTrue("Oversized cut in Tight mode ($rTight) must not force outward ease like Normal ($rNormal)", rTight < rNormal - 0.005)
    }

    @Test
    fun tightBlendsBodySkinWeightsForSynchronizedAnimation() {
        val boneNames = listOf("pelvis", "spine_01", "spine_02")
        val vertCount = 25 * 25
        val bodySi = IntArray(vertCount * 4) { idx -> if (idx % 4 == 0) 2 else 0 }
        val bodySw = FloatArray(vertCount * 4) { idx -> if (idx % 4 == 0) 1f else 0f }
        val body = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.145f }, skinIndices = bodySi, skinWeights = bodySw)
        val bodySurface = BodySurfaceIndex(body.positions, body.normals, body.indices, bodySi, bodySw, boneNames)

        val shirtSi = IntArray(vertCount * 4) { idx -> if (idx % 4 == 0) 1 else 0 }
        val shirtSw = FloatArray(vertCount * 4) { idx -> if (idx % 4 == 0) 1f else 0f }
        val shirt = buildContouredTorsoMesh(radiusFn = { _, _ -> 0.175f }, skinIndices = shirtSi, skinWeights = shirtSw)

        val tightSpec = FashionTaxonomy.applyFitMode(GarmentStyleSpec(), GarmentFitMode.TIGHT, true)
        val fit = BodyFitDeformer.deformToBody(
            shirt, shirt.positions, shirt.normals, bodySurface,
            tightSpec, "top", "tshirt", boneNames, "cotton_jersey"
        )

        assertTrue("Expected skin weights blended on tight garment", fit.stats.skinWeightsBlended > 0)
        val outSw = fit.primitive.skinWeights!!
        val wSum = outSw[0] + outSw[1] + outSw[2] + outSw[3]
        assertEquals("Blended weights must stay normalized to 1.0", 1.0f, wSum, 1e-4f)
        val outSi = fit.primitive.skinIndices!!
        val hasBone2 = (0 until 4).any { outSi[it] == 2 && outSw[it] > 0.1f }
        assertTrue("Tight shirt should blend weight from body bone 2", hasBone2)
    }
}
