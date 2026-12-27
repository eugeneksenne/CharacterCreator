package com.example

import com.example.core.character.BodySurfaceIndex
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleSpec
import com.example.render.AssetProvider
import com.example.render.CharacterScene
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RealTightFitValidationTest {

    private class FileAssetProvider(private val root: File) : AssetProvider {
        override fun readAsset(name: String): ByteArray = File(root, name).readBytes()
        override fun readOptionalAsset(name: String): ByteArray? =
            File(root, name).takeIf { it.isFile }?.readBytes()
    }

    private fun assetsRoot(): File {
        val candidates = listOf(File("src/main/assets"), File("app/src/main/assets"))
        return candidates.first { it.isDirectory }
    }

    private fun measureGarmentToBodyStats(
        scene: CharacterScene,
        garmentId: String
    ): Triple<Float, Float, Int> {
        val skel = scene.skeleton!!
        val bp = scene.bodyPart!!
        bp.evaluateMorphsIfDirty()
        val bodySurface = BodySurfaceIndex(
            positions = bp.morphedPositions,
            normals = bp.morphedNormals,
            indices = bp.fullIndex,
            skinIndices = bp.primitive.skinIndices,
            skinWeights = bp.primitive.skinWeights,
            boneNames = skel.boneNames
        )
        val part = scene.clothingCache[garmentId]?.firstOrNull()
            ?: error("Garment $garmentId not loaded")
        part.evaluateMorphsIfDirty()
        val gPos = part.morphedPositions
        val gNrm = part.morphedNormals
        val activeVerts = part.currentIndex.toHashSet()

        val gSkinIdx = part.primitive.skinIndices
        val gSkinW = part.primitive.skinWeights
        val boneRegions = Array(skel.boneNames.size) { com.example.core.character.BodySurfaceIndex.classifyBone(skel.boneNames[it]) }

        var sumDist = 0.0
        var count = 0
        var minSd = Float.POSITIVE_INFINITY
        var deepPen = 0
        for (v in activeVerts) {
            val o = v * 3
            val gnx = gNrm?.getOrNull(o) ?: 0f
            val gny = gNrm?.getOrNull(o + 1) ?: 0f
            val gnz = gNrm?.getOrNull(o + 2) ?: 0f
            var reg = com.example.core.character.BodyRegion.OTHER
            if (gSkinIdx != null && gSkinW != null && v * 4 + 3 < gSkinIdx.size) {
                var bestW = -1f
                for (s in 0 until 4) {
                    val b = gSkinIdx[v * 4 + s]
                    val w = gSkinW[v * 4 + s]
                    if (b in boneRegions.indices && w > bestW) {
                        bestW = w
                        reg = boneRegions[b]
                    }
                }
            }
            val hit = bodySurface.findClosestPoint(
                gPos[o], gPos[o + 1], gPos[o + 2],
                gnx, gny, gnz,
                garmentRegion = reg,
                maxRadius = 0.14f,
                minNormalDot = 0.30f
            ) ?: continue
            if (hit.signedDist < -0.025f) continue
            sumDist += hit.signedDist
            count++
            if (hit.signedDist < minSd) minSd = hit.signedDist
            if (hit.signedDist < -0.005f) deepPen++
        }
        val avg = if (count > 0) (sumDist / count).toFloat() else 0f
        return Triple(avg, if (minSd.isFinite()) minSd else 0f, deepPen)
    }

    @Test
    fun realGlbGarmentsShowClearTightNormalLooseDistinctionAcrossBothSexesAndMorphs() {
        val scene = CharacterScene(FileAssetProvider(assetsRoot()))
        scene.initBase()
        scene.loadInitialHairAndOutfit()

        val testCases = listOf(
            Triple("male", "tshirt", 0f),
            Triple("male", "shirt", 0f),
            Triple("male", "jeans", 0f),
            Triple("female", "tshirt", 0f),
            Triple("female", "dress", 0f),
            Triple("female", "jeans", 0f),
            Triple("female", "tshirt", 0.6f),
            Triple("male", "jeans", 0.6f)
        )

        val byId = scene.clothingCatalog!!.items.associateBy { it.id }

        for ((sex, garmentId, weight) in testCases) {
            scene.setSex(sex)
            scene.setSlider("weight", weight)
            scene.setSlider("muscle", if (weight > 0f) 0.4f else 0f)
            scene.setOutfit(listOf(garmentId))
            val baseSpec = byId[garmentId]?.style ?: GarmentStyleSpec()

            val normalSpec = FashionTaxonomy.applyFitMode(baseSpec, GarmentFitMode.NORMAL, true)
            val looseSpec = FashionTaxonomy.applyFitMode(baseSpec, GarmentFitMode.LOOSE, true)
            val tightSpec = FashionTaxonomy.applyFitMode(baseSpec, GarmentFitMode.TIGHT, true)

            scene.setGarmentStyle(garmentId, tightSpec)
            scene.tick(1f / 60f)
            val (tightAvg, tightMin, tightDeep) = measureGarmentToBodyStats(scene, garmentId)

            scene.setGarmentStyle(garmentId, normalSpec)
            scene.tick(1f / 60f)
            val (normalAvg, _, normalDeep) = measureGarmentToBodyStats(scene, garmentId)

            scene.setGarmentStyle(garmentId, looseSpec)
            scene.tick(1f / 60f)
            val (looseAvg, _, _) = measureGarmentToBodyStats(scene, garmentId)

            println("FIT_REPORT $sex $garmentId w=$weight: tight=${"%.2f".format(tightAvg * 1000)}mm (min=${"%.2f".format(tightMin * 1000)}mm, deep=$tightDeep) | normal=${"%.2f".format(normalAvg * 1000)}mm (deep=$normalDeep) | loose=${"%.2f".format(looseAvg * 1000)}mm")

            assertTrue(
                "Expected $sex $garmentId (w=$weight) Tight (${tightAvg * 1000}mm) strictly closer than Normal (${normalAvg * 1000}mm)",
                tightAvg < normalAvg - 0.002f
            )
            assertTrue(
                "Expected $sex $garmentId (w=$weight) Normal (${normalAvg * 1000}mm) strictly closer than Loose (${looseAvg * 1000}mm)",
                normalAvg < looseAvg - 0.002f
            )
            assertTrue(
                "Expected $sex $garmentId (w=$weight) Tight deep penetrations ($tightDeep) not worse than Normal ($normalDeep) + 6",
                tightDeep <= normalDeep + 6
            )
        }

        // Also validate walk animation stays finite & tight without exploding
        scene.setSex("female")
        scene.setSlider("weight", 0f)
        scene.setOutfit(listOf("tshirt", "jeans"))
        val tBase = byId["tshirt"]?.style ?: GarmentStyleSpec()
        val jBase = byId["jeans"]?.style ?: GarmentStyleSpec()
        scene.setGarmentStyle("tshirt", FashionTaxonomy.applyFitMode(tBase, GarmentFitMode.TIGHT, true))
        scene.setGarmentStyle("jeans", FashionTaxonomy.applyFitMode(jBase, GarmentFitMode.TIGHT, true))
        scene.playClip("walk")
        repeat(30) { scene.tick(1f / 60f) }
        for (id in listOf("tshirt", "jeans")) {
            val part = scene.clothingCache[id]!!.first()
            val proxy = scene.clothProxyFor(part)
            assertTrue("Expected finite proxy for tight $id during walk", proxy != null && proxy.positions.all { it.isFinite() })
        }
    }
}
