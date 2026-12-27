package com.example

import com.example.core.character.CatalogueCategory
import com.example.core.character.ClothingCatalog
import com.example.core.character.CollectionGender
import com.example.core.character.FabricMaterial
import com.example.core.character.FashionOccasion
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleFamily
import com.example.core.character.GarmentStyleSpec
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FashionTaxonomyTest {

    private fun loadCatalog(): ClothingCatalog {
        val file = listOf(
            File("app/src/main/assets/clothing.json"),
            File("src/main/assets/clothing.json")
        ).first { it.exists() }
        val json = Json { ignoreUnknownKeys = true }
        return json.decodeFromString(file.readText())
    }

    @Test
    fun fitModeDefaultIsNormalAndSeparatesFromOriginalCut() {
        assertEquals(GarmentFitMode.NORMAL, GarmentFitMode.DEFAULT)
        val oversizedBase = GarmentStyleSpec(cut = "oversized", fitEase = 0.28f)

        val tight = FashionTaxonomy.applyFitMode(oversizedBase, GarmentFitMode.TIGHT, supportsFit = true)
        val normal = FashionTaxonomy.applyFitMode(oversizedBase, GarmentFitMode.NORMAL, supportsFit = true)
        val loose = FashionTaxonomy.applyFitMode(oversizedBase, GarmentFitMode.LOOSE, supportsFit = true)

        assertEquals("oversized", tight.cut)
        assertEquals("oversized", normal.cut)
        assertEquals("oversized", loose.cut)
        assertTrue("Tight must be tighter than Normal", tight.fitEase < normal.fitEase)
        assertTrue("Loose must be looser than Normal", loose.fitEase > normal.fitEase)
    }

    @Test
    fun unsupportedFitItemsDoNotMutate() {
        val catalog = loadCatalog()
        val shoes = catalog.items.first { it.id == "shoes" }
        val briefs = catalog.items.first { it.id == "briefs" }

        assertFalse(FashionTaxonomy.supportsFit(shoes))
        assertFalse(FashionTaxonomy.supportsFit(briefs))

        val base = GarmentStyleSpec(cut = "default", fitEase = 0.0f)
        val unchanged = FashionTaxonomy.applyFitMode(base, GarmentFitMode.LOOSE, supportsFit = false)
        assertEquals(base, unchanged)
    }

    @Test
    fun separateCollectionsReuseSharedGarments() {
        val catalog = loadCatalog()
        val menTops = FashionTaxonomy.filterCatalog(catalog.items, CollectionGender.MEN, CatalogueCategory.TOPS).map { it.id }.toSet()
        val womenTops = FashionTaxonomy.filterCatalog(catalog.items, CollectionGender.WOMEN, CatalogueCategory.TOPS).map { it.id }.toSet()

        assertTrue("tshirt" in menTops && "tshirt" in womenTops)
        assertTrue("evening_blazer" in FashionTaxonomy.filterCatalog(catalog.items, CollectionGender.MEN, CatalogueCategory.SUITS_FORMAL).map { it.id })
        assertTrue("satin_slip_dress" in FashionTaxonomy.filterCatalog(catalog.items, CollectionGender.WOMEN, CatalogueCategory.DRESSES).map { it.id })
        assertTrue(CatalogueCategory.SUITS_FORMAL in CatalogueCategory.MEN_ORDER)
        assertTrue(CatalogueCategory.DRESSES in CatalogueCategory.WOMEN_ORDER)
    }

    @Test
    fun allOutfitTemplatesReferenceRealCatalogAssetsAndIncludeCasualAndHot() {
        val catalog = loadCatalog()
        val validIds = catalog.items.map { it.id }.toSet()
        val templates = FashionTaxonomy.OUTFIT_TEMPLATES

        assertEquals(13, templates.size)
        assertTrue(templates.any { it.styleFamily == GarmentStyleFamily.CASUAL })
        assertTrue(templates.any { it.styleFamily == GarmentStyleFamily.HOT })

        for (tpl in templates) {
            for (id in tpl.menItems + tpl.womenItems) {
                assertTrue("Template ${tpl.id} references unknown item '$id'", id in validIds)
            }
        }
    }

    @Test
    fun searchAndFiltersMatchExpectedGarments() {
        val catalog = loadCatalog()
        val hotBottoms = FashionTaxonomy.filterCatalog(
            items = catalog.items,
            collection = CollectionGender.WOMEN,
            category = CatalogueCategory.BOTTOMS,
            styleFilter = GarmentStyleFamily.HOT,
            occasionFilter = FashionOccasion.NIGHTLIFE,
            materialFilter = FabricMaterial.LEATHER
        ).map { it.id }

        assertTrue("leather_trousers" in hotBottoms)
        assertFalse("athletic_shorts" in hotBottoms)
    }
}
