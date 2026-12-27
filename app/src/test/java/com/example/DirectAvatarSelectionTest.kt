package com.example

import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.gltf.GlbLoader
import com.example.data.SavedCharacterMeta
import com.example.render.AssetProvider
import com.example.render.CharacterScene
import com.example.render.Shaders
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class DirectAvatarSelectionTest {

    private class LocalAssetsProvider : AssetProvider {
        private val root: File = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/assets from ${File(".").absolutePath}")

        override fun readAsset(name: String): ByteArray {
            val f = File(root, name)
            require(f.isFile) { "Missing asset: ${f.absolutePath}" }
            return f.readBytes()
        }

        override fun readOptionalAsset(name: String): ByteArray? {
            val f = File(root, name)
            return if (f.isFile) f.readBytes() else null
        }
    }

    private fun setupScene(sex: String): CharacterScene {
        val scene = CharacterScene(LocalAssetsProvider())
        scene.initBase()
        scene.loadInitialHairAndOutfit()
        if (sex != "male") {
            scene.setSex(sex)
        }
        scene.applyCuratedOutfit(
            ids = listOf("shirt", "jeans", "jacket", "shoes"),
            colors = emptyMap(),
            styles = emptyMap(),
            physics = emptyMap()
        )
        scene.tick(0.016f)
        return scene
    }

    private fun verifyRayPickingForSex(sex: String) {
        val scene = setupScene(sex)
        val dir = floatArrayOf(0f, 0f, -1f)

        // Ray aimed at jacket panel (left chest) & back torso MUST hit jacket (outer layer), never shirt behind it
        val chestPanelRay = floatArrayOf(0.11f, 1.30f, 2.0f)
        val chestHit = scene.pickWornGarmentAtRay(chestPanelRay, dir)
        assertNotNull("$sex jacket panel ray should hit a garment", chestHit)
        assertEquals("$sex jacket panel ray should select jacket over shirt", "jacket", chestHit?.clothingId)

        val backHit = scene.pickWornGarmentAtRay(floatArrayOf(0f, 1.30f, -2.0f), floatArrayOf(0f, 0f, 1f))
        assertNotNull("$sex back torso ray should hit a garment", backHit)
        assertEquals("$sex back torso ray should select jacket over shirt", "jacket", backHit?.clothingId)

        // Removing jacket exposes the shirt at the exact same rays
        scene.removeItem("jacket")
        scene.tick(0.016f)
        val shirtHit = scene.pickWornGarmentAtRay(chestPanelRay, dir)
        assertNotNull("$sex chest ray after removing jacket should hit shirt", shirtHit)
        assertEquals("$sex chest ray should now select shirt", "shirt", shirtHit?.clothingId)
        val shirtBackHit = scene.pickWornGarmentAtRay(floatArrayOf(0f, 1.30f, -2.0f), floatArrayOf(0f, 0f, 1f))
        assertEquals("$sex back ray after removing jacket should now select shirt", "shirt", shirtBackHit?.clothingId)

        // Thigh / leg ray hits jeans
        val legHit = scene.pickWornGarmentAtRay(floatArrayOf(0.09f, 0.72f, 2.0f), dir)
        assertNotNull("$sex leg ray should hit jeans", legHit)
        assertEquals("$sex leg ray should select jeans", "jeans", legHit?.clothingId)

        // Foot ray (aimed at actual front forefoot of shoes from GLB bounds) hits shoes
        val shoeGlb = GlbLoader.parse(LocalAssetsProvider().readAsset("clothing_shoes.glb"))
        val shoePos = shoeGlb.meshes.first().primitives.first().positions
        var sMinX = Float.POSITIVE_INFINITY
        var sMaxX = Float.NEGATIVE_INFINITY
        var sMinY = Float.POSITIVE_INFINITY
        var sMaxY = Float.NEGATIVE_INFINITY
        var sMaxZ = Float.NEGATIVE_INFINITY
        for (i in shoePos.indices step 3) {
            val x = shoePos[i]
            val y = shoePos[i + 1]
            val z = shoePos[i + 2]
            if (x > 0f) {
                if (x < sMinX) sMinX = x
                if (x > sMaxX) sMaxX = x
            }
            if (y < sMinY) sMinY = y
            if (y > sMaxY) sMaxY = y
            if (z > sMaxZ) sMaxZ = z
        }
        val hitsSeen = mutableListOf<String>()
        var footHit: String? = null
        val yCandidates = listOf(0.25f, 0.45f, 0.65f, 0.85f).map { t -> sMinY + (sMaxY - sMinY) * t }
        val xCandidates = listOf(0.25f, 0.50f, 0.75f).map { t -> sMinX + (sMaxX - sMinX) * t }
        for (y in yCandidates) {
            for (x in xCandidates) {
                val h = scene.pickWornGarmentAtRay(floatArrayOf(x, y, 2.0f), dir)
                hitsSeen.add("(${String.format("%.3f", x)},${String.format("%.3f", y)})->${h?.clothingId}")
                if (h?.clothingId == "shoes") {
                    footHit = h.clothingId
                    break
                }
            }
            if (footHit != null) break
        }
        assertEquals(
            "$sex foot ray should select shoes (shoeX=[$sMinX,$sMaxX] shoeY=[$sMinY,$sMaxY] maxZ=$sMaxZ hits=$hitsSeen)",
            "shoes",
            footHit
        )

        // Exposed face ray should NOT select any clothing garment
        val faceHit = scene.pickWornGarmentAtRay(floatArrayOf(0f, 1.62f, 2.0f), dir)
        assertNull("$sex exposed face ray should not select clothing", faceHit)
    }

    @Test
    fun rayPickingSelectsOuterLayersAndUpdatesAfterRemoval_maleAndFemale() {
        verifyRayPickingForSex("male")
        verifyRayPickingForSex("female")
    }

    @Test
    fun footwearSizeWidthAndSoleVariantsDeformSafelyAnchoredAtFloor() {
        val assets = LocalAssetsProvider()
        val shoeGlb = GlbLoader.parse(assets.readAsset("clothing_shoes.glb"))
        val prim = shoeGlb.meshes.first().primitives.first()

        val base = GarmentStyler.stylePrimitive(prim, GarmentStyleSpec()).primitive
        val larger = GarmentStyler.stylePrimitive(prim, GarmentStyleSpec(shoeSize = 0.06f)).primitive
        val narrow = GarmentStyler.stylePrimitive(prim, GarmentStyleSpec(shoeWidth = "narrow")).primitive
        val wide = GarmentStyler.stylePrimitive(prim, GarmentStyleSpec(shoeWidth = "wide")).primitive
        val chunky = GarmentStyler.stylePrimitive(prim, GarmentStyleSpec(shoeSoleVariant = "chunky")).primitive
        val lowProfile = GarmentStyler.stylePrimitive(prim, GarmentStyleSpec(shoeSoleVariant = "low_profile")).primitive

        fun stats(arr: FloatArray): Triple<Float, Float, Float> {
            var minY = Float.POSITIVE_INFINITY
            var maxXRight = Float.NEGATIVE_INFINITY
            var minXRight = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (i in arr.indices step 3) {
                val x = arr[i]
                val y = arr[i + 1]
                val z = arr[i + 2]
                assertTrue("Vertex coordinate must be finite", x.isFinite() && y.isFinite() && z.isFinite())
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x >= 0f) {
                    if (x < minXRight) minXRight = x
                    if (x > maxXRight) maxXRight = x
                }
            }
            return Triple(minY, maxXRight - minXRight, maxY - minY)
        }

        val baseStats = stats(base.positions)
        val largerStats = stats(larger.positions)
        val narrowStats = stats(narrow.positions)
        val wideStats = stats(wide.positions)
        val chunkyStats = stats(chunky.positions)
        val lowStats = stats(lowProfile.positions)

        // All footwear variants stay anchored cleanly to the floor minY
        assertTrue("Larger shoe stays grounded", abs(largerStats.first - baseStats.first) < 1e-4f)
        assertTrue("Wide shoe stays grounded", abs(wideStats.first - baseStats.first) < 1e-4f)
        assertTrue("Chunky shoe stays grounded", abs(chunkyStats.first - baseStats.first) < 1e-4f)
        assertTrue("Low-profile shoe stays grounded", abs(lowStats.first - baseStats.first) < 1e-4f)

        // Size & width ordering
        assertTrue("Larger shoe must be taller/bigger than base", largerStats.third > baseStats.third)
        assertTrue(
            "Width ordering wide > standard > narrow (got ${wideStats.second}, ${baseStats.second}, ${narrowStats.second})",
            wideStats.second > baseStats.second && baseStats.second > narrowStats.second
        )

        // Sole variants must actually modify mesh geometry differently
        var chunkyDiff = 0f
        for (i in chunky.positions.indices) {
            chunkyDiff += abs(chunky.positions[i] - lowProfile.positions[i])
        }
        assertTrue("Chunky and low-profile sole variants must produce distinct geometry", chunkyDiff > 0.05f)
    }

    @Test
    fun savedCharacterMetaRoundTripsIndependentGarmentStylesAndFootwear() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val meta = SavedCharacterMeta(
            id = "abc123",
            name = "Editorial Look",
            sex = "female",
            stageMoodId = "studio",
            lookId = null,
            savedAtMillis = 123456L,
            collection = "women",
            fitModes = mapOf("shirt" to "tight", "jeans" to "loose"),
            materialOverrides = mapOf("jacket" to "leather", "shoes" to "linen"),
            selectedCuts = mapOf("jeans" to "jeans_wide_leg"),
            selectedTreatments = mapOf("jeans" to listOf("distressed", "washed")),
            garmentStyles = mapOf(
                "shirt" to GarmentStyleSpec(fitMode = "tight", pattern = "breton"),
                "jeans" to GarmentStyleSpec(fitMode = "loose", treatments = listOf("distressed", "washed")),
                "shoes" to GarmentStyleSpec(shoeSize = 0.045f, shoeWidth = "wide", shoeSoleVariant = "chunky")
            )
        )
        val encoded = json.encodeToString(meta)
        val decoded = json.decodeFromString<SavedCharacterMeta>(encoded)

        assertEquals("tight", decoded.garmentStyles["shirt"]?.fitMode)
        assertEquals("breton", decoded.garmentStyles["shirt"]?.pattern)
        assertEquals("loose", decoded.garmentStyles["jeans"]?.fitMode)
        assertEquals(listOf("distressed", "washed"), decoded.garmentStyles["jeans"]?.treatments)
        assertEquals(0.045f, decoded.garmentStyles["shoes"]?.shoeSize ?: 0f, 1e-5f)
        assertEquals("wide", decoded.garmentStyles["shoes"]?.shoeWidth)
        assertEquals("chunky", decoded.garmentStyles["shoes"]?.shoeSoleVariant)
        assertEquals("leather", decoded.materialOverrides["jacket"])
        assertEquals("jeans_wide_leg", decoded.selectedCuts["jeans"])
    }

    @Test
    fun shaderSelectionHighlightUniformExistsAndPowCallsAreSafe() {
        val frag = Shaders.CHARACTER_FRAGMENT_SHADER
        assertTrue("Fragment shader must declare uSelectHighlight uniform", frag.contains("uniform float uSelectHighlight;"))
        assertTrue("Fragment shader must branch on uSelectHighlight", frag.contains("uSelectHighlight"))
        val powRegex = Regex("""pow\s*\(\s*([^,]+),""")
        for (match in powRegex.findAll(frag)) {
            val base = match.groupValues[1].trim()
            assertTrue(
                "GLSL pow() base must start with max( to avoid NaN on mobile GPUs: found '$base'",
                base.startsWith("max(")
            )
        }
    }
}
