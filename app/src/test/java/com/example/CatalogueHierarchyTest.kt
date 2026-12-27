package com.example

import com.example.core.character.CatalogueCategory
import com.example.core.character.CatalogueHierarchy
import com.example.core.character.CollectionGender
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyler
import com.example.core.gltf.GlbPrimitiveData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueHierarchyTest {

    private fun buildSyntheticLegMesh(): GlbPrimitiveData {
        // Two legs spanning y = 0.0..1.0, centered at x = +/- 0.095, z = 0.0
        val pos = ArrayList<Float>()
        val nrm = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val rows = 20
        val cols = 12
        for (side in listOf(-1f, 1f)) {
            val legCx = side * 0.095f
            val base = pos.size / 3
            for (r in 0..rows) {
                val y = r.toFloat() / rows
                for (c in 0..cols) {
                    val ang = (c.toFloat() / cols) * Math.PI * 2.0
                    val nx = Math.cos(ang).toFloat()
                    val nz = Math.sin(ang).toFloat()
                    pos.add(legCx + nx * 0.06f)
                    pos.add(y)
                    pos.add(nz * 0.06f)
                    nrm.add(nx)
                    nrm.add(0f)
                    nrm.add(nz)
                }
            }
            val stride = cols + 1
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val a = base + r * stride + c
                    val b = a + stride
                    idx.add(a); idx.add(b); idx.add(a + 1)
                    idx.add(b); idx.add(b + 1); idx.add(a + 1)
                }
            }
        }
        return GlbPrimitiveData(
            materialIndex = null,
            indices = idx.toIntArray(),
            positions = pos.toFloatArray(),
            normals = nrm.toFloatArray(),
            uvs = null,
            skinIndices = null,
            skinWeights = null,
            ccZone = null,
            ccHair = null,
            ccEdge = null,
            clothPin = null,
            morphPos = emptyList(),
            morphNrm = emptyList(),
            targetNames = emptyList()
        )
    }

    @Test
    fun jeansIncludesAllTwentyMandatoryCuts() {
        val jeansType = CatalogueHierarchy.typeById("jeans")!!
        val expectedLabels = listOf(
            "Straight-leg", "Slim-fit", "Skinny", "Wide-leg", "Bootcut",
            "Flared", "Baggy", "Tapered", "Relaxed-fit", "Loose-fit",
            "Boyfriend", "Mom jeans", "Barrel-leg", "High-rise", "Mid-rise",
            "Low-rise", "Cropped", "Stacked", "Carpenter", "Pleated"
        )
        val actualLabels = jeansType.cuts.map { it.label }.toSet()
        for (req in expectedLabels) {
            assertTrue("Missing mandatory jeans cut: $req", req in actualLabels)
        }
        assertEquals(20, jeansType.cuts.size)
    }

    @Test
    fun menAndWomenCollectionsAreSeparateAndHierarchical() {
        val menBottoms = CatalogueHierarchy.typesFor(CollectionGender.MEN, CatalogueCategory.BOTTOMS)
        val womenBottoms = CatalogueHierarchy.typesFor(CollectionGender.WOMEN, CatalogueCategory.BOTTOMS)
        assertTrue(menBottoms.any { it.id == "jeans" })
        assertTrue(menBottoms.none { it.id == "skirts" })
        assertTrue(womenBottoms.any { it.id == "jeans" })
        assertTrue(womenBottoms.any { it.id == "skirts" })

        val menJeans = CatalogueHierarchy.cutsFor(CatalogueHierarchy.typeById("jeans")!!, CollectionGender.MEN)
        val womenJeans = CatalogueHierarchy.cutsFor(CatalogueHierarchy.typeById("jeans")!!, CollectionGender.WOMEN)
        assertTrue(womenJeans.any { it.label == "Mom jeans" })
        assertTrue(womenJeans.any { it.label == "Boyfriend" })
        assertTrue(menJeans.none { it.label == "Mom jeans" })
    }

    @Test
    fun rippedKneesRemovesActualTrianglesAndExposesBodySkin() {
        val legMesh = buildSyntheticLegMesh()
        val straight = CatalogueHierarchy.cutById("straight_leg")!!
        val cleanRes = GarmentStyler.stylePrimitive(legMesh, straight.toBaseStyleSpec())
        val rippedRes = GarmentStyler.stylePrimitive(
            legMesh,
            straight.toBaseStyleSpec().copy(treatments = listOf("ripped_knees"))
        )
        assertFalse(cleanRes.exposeBodyUnderCutout)
        assertTrue(rippedRes.exposeBodyUnderCutout)
        assertTrue(
            "Expected ripped knees to physically drop triangles (clean=${cleanRes.primitive.indices.size}, ripped=${rippedRes.primitive.indices.size})",
            rippedRes.primitive.indices.size < cleanRes.primitive.indices.size
        )
    }

    @Test
    fun skinnyVsWideLegActuallyChangeLegRadiusIn3D() {
        val legMesh = buildSyntheticLegMesh()
        val skinny = GarmentStyler.stylePrimitive(legMesh, CatalogueHierarchy.cutById("skinny")!!.toBaseStyleSpec())
        val wide = GarmentStyler.stylePrimitive(legMesh, CatalogueHierarchy.cutById("wide_leg")!!.toBaseStyleSpec())

        fun avgDistFromLegAxis(pos: FloatArray): Double {
            var sum = 0.0
            var n = 0
            var i = 0
            while (i + 2 < pos.size) {
                val x = pos[i]
                val y = pos[i + 1]
                val z = pos[i + 2]
                if (y < 0.45f) {
                    val cx = if (x >= 0f) 0.095f else -0.095f
                    val dx = x - cx
                    sum += Math.hypot(dx.toDouble(), z.toDouble())
                    n++
                }
                i += 3
            }
            return sum / n
        }

        val skinnyR = avgDistFromLegAxis(skinny.primitive.positions)
        val wideR = avgDistFromLegAxis(wide.primitive.positions)
        assertTrue("Wide-leg radius ($wideR) must exceed skinny radius ($skinnyR)", wideR > skinnyR + 0.01)
    }

    @Test
    fun treatmentsStackBitmasksAndFitKeepsCutAndTreatmentsIntact() {
        val mask = CatalogueHierarchy.treatmentBitmask(listOf("faded_wash", "acid_wash", "patchwork", "embroidered"))
        assertNotEquals(0, mask and CatalogueHierarchy.BIT_FADED_WASH)
        assertNotEquals(0, mask and CatalogueHierarchy.BIT_ACID_WASH)
        assertNotEquals(0, mask and CatalogueHierarchy.BIT_PATCHWORK)
        assertNotEquals(0, mask and CatalogueHierarchy.BIT_EMBROIDERED)

        val cut = CatalogueHierarchy.cutById("bootcut")!!
        val baseSpec = cut.toBaseStyleSpec().copy(treatments = listOf("ripped_knees", "acid_wash"))
        val loose = FashionTaxonomy.applyFitMode(baseSpec, GarmentFitMode.LOOSE, supportsFit = true)
        assertEquals("bootcut", loose.cutId)
        assertEquals(cut.ankleScale, loose.ankleScale, 1e-5f)
        assertEquals(listOf("ripped_knees", "acid_wash"), loose.treatments)
    }
}
