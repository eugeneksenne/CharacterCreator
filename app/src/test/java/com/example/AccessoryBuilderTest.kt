package com.example

import com.example.core.character.AccessoryBuilder
import com.example.core.character.AccessoryCatalog
import com.example.core.character.AccessorySlot
import com.example.core.character.CatalogueCategory
import com.example.core.character.ClothingColors
import com.example.core.character.ClothingItem
import com.example.core.character.CollectionGender
import com.example.core.character.ColourHarmony
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessoryBuilderTest {
    private val bonePos = mapOf(
        "head" to floatArrayOf(0f, 1.51458f, 0.04401f),
        "neck_01" to floatArrayOf(0f, 1.41363f, 0.00513f),
        "lowerarm_l" to floatArrayOf(0.33117f, 1.13956f, 0.02006f),
        "hand_l" to floatArrayOf(0.4531f, 1.01553f, 0.18323f)
    )
    private val boneIdx = mapOf(
        "head" to 12,
        "neck_01" to 11,
        "lowerarm_l" to 24,
        "hand_l" to 25
    )

    @Test
    fun allTwelveAccessoriesProduceValidSkinnedMeshes() {
        assertEquals(12, AccessoryCatalog.ITEMS.size)
        for (item in AccessoryCatalog.ITEMS) {
            val sel = AccessoryCatalog.defaultSelectionFor(item)
            val meshes = AccessoryBuilder.buildMeshes(sel, bonePos, boneIdx)
            assertTrue("Expected meshes for ${item.id}", meshes.isNotEmpty())
            val expectedBone = boneIdx.getValue(item.boneName)
            for (mesh in meshes) {
                val p = mesh.primitive
                assertTrue("Positions empty for ${mesh.name}", p.positions.isNotEmpty())
                assertEquals(0, p.positions.size % 3)
                assertTrue("Indices empty for ${mesh.name}", p.indices.isNotEmpty())
                assertEquals(0, p.indices.size % 3)
                val vertCount = p.positions.size / 3
                assertTrue(p.positions.all { it.isFinite() })
                val normals = p.normals!!
                assertEquals(vertCount * 3, normals.size)
                assertTrue(normals.all { it.isFinite() })
                assertTrue(p.indices.all { it in 0 until vertCount })
                val si = p.skinIndices!!
                val sw = p.skinWeights!!
                assertEquals(vertCount * 4, si.size)
                assertEquals(vertCount * 4, sw.size)
                for (v in 0 until vertCount) {
                    assertEquals(expectedBone, si[v * 4])
                    assertEquals(1f, sw[v * 4], 1e-5f)
                }
            }
        }
    }

    @Test
    fun eyewearIncludesTranslucentBlendLensPass() {
        val eyewear = AccessoryCatalog.itemsForSlot(AccessorySlot.EYEWEAR)
        assertEquals(3, eyewear.size)
        for (item in eyewear) {
            val meshes = AccessoryBuilder.buildMeshes(AccessoryCatalog.defaultSelectionFor(item), bonePos, boneIdx)
            assertTrue("Frame mesh expected", meshes.any { it.material.alphaMode == "OPAQUE" })
            assertTrue("Blend lens mesh expected", meshes.any { it.material.alphaMode == "BLEND" })
        }
    }

    @Test
    fun offsetAndScaleTransformVerticesDeterministically() {
        val item = AccessoryCatalog.itemById("cap_baseball")!!
        val base = AccessoryBuilder.buildMeshes(AccessoryCatalog.defaultSelectionFor(item), bonePos, boneIdx)
        val raised = AccessoryBuilder.buildMeshes(
            AccessoryCatalog.defaultSelectionFor(item).copy(yOffset = 0.04f, scale = 1.15f),
            bonePos,
            boneIdx
        )
        val baseAvgY = base.first().primitive.positions.filterIndexed { i, _ -> i % 3 == 1 }.average()
        val raisedAvgY = raised.first().primitive.positions.filterIndexed { i, _ -> i % 3 == 1 }.average()
        assertTrue("Expected raised cap to sit higher", raisedAvgY > baseAvgY + 0.03)
    }

    @Test
    fun accessoriesCategoryPresentInBothCollections() {
        assertTrue(CatalogueCategory.ACCESSORIES in CatalogueCategory.forCollection(CollectionGender.MEN))
        assertTrue(CatalogueCategory.ACCESSORIES in CatalogueCategory.forCollection(CollectionGender.WOMEN))
    }

    @Test
    fun colourHarmonyAssignsCohesiveColorsToOutfitSlots() {
        val items = listOf(
            ClothingItem(id = "tshirt", file = "tshirt.glb", label = mapOf("en" to "Tee"), slot = "top", colors = ClothingColors("#000", "#fff")),
            ClothingItem(id = "jeans", file = "jeans.glb", label = mapOf("en" to "Jeans"), slot = "bottom", colors = ClothingColors("#000", "#fff")),
            ClothingItem(id = "shoes", file = "shoes.glb", label = mapOf("en" to "Shoes"), slot = "shoes", colors = ClothingColors("#000", "#fff")),
            ClothingItem(id = "briefs", file = "briefs.glb", label = mapOf("en" to "Briefs"), slot = "underwear", colors = ClothingColors("#000", "#fff"))
        )
        for (pal in ColourHarmony.PALETTES) {
            val map = ColourHarmony.assignOutfitColors(items, pal)
            assertEquals(pal.top, map["tshirt"])
            assertEquals(pal.bottom, map["jeans"])
            assertEquals(pal.shoes, map["shoes"])
            assertTrue("Underwear should not be recoloured", "briefs" !in map)
        }
    }
}
