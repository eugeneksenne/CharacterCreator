package com.example

import com.example.core.character.CharacterModel
import com.example.core.character.ClothingCatalog
import com.example.core.character.HairManifest
import com.example.core.gltf.ExportOptions
import com.example.core.gltf.GlbLoader
import com.example.core.gltf.GlbPack
import com.example.core.gltf.ProcessedTexture
import com.example.core.gltf.SettingsCodec
import com.example.core.gltf.TextureImageProcessor
import com.example.render.AssetProvider
import com.example.render.CharacterScene
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GltfAssetsTest {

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

    private val passThroughTextureProcessor = object : TextureImageProcessor {
        override fun processTexture(
            imageBytes: ByteArray,
            mimeType: String,
            maxSize: Int,
            plan: com.example.core.gltf.TintPlan,
            maskBytes: ByteArray?,
            forcePng: Boolean
        ): ProcessedTexture = ProcessedTexture(imageBytes, mimeType)
    }

    @Test
    fun catalogsMatchExpectedAssets() {
        val assets = LocalAssetsProvider()
        val json = Json { ignoreUnknownKeys = true }

        val clothing = json.decodeFromString(
            ClothingCatalog.serializer(),
            assets.readAsset("clothing.json").decodeToString()
        )
        assertEquals(14, clothing.items.size)
        val clothIds = clothing.items.filter { it.cloth != null }.map { it.id }.toSet()
        assertEquals(setOf("dress", "skirt", "trenchcoat"), clothIds)

        val hair = json.decodeFromString(
            HairManifest.serializer(),
            assets.readAsset("hair.json").decodeToString()
        )
        assertEquals(8, hair.styles.size)
        assertEquals("short02", hair.default)
    }

    @Test
    fun loadBaseBodyAndTrenchcoatClothAndExportGlb() {
        val assets = LocalAssetsProvider()
        val scene = CharacterScene(assets)
        scene.initBase()
        assertTrue(scene.ready)

        scene.loadInitialHairAndOutfit()
        assertNotNull(scene.clothingCatalog)
        assertNotNull(scene.hairManifest)
        assertEquals("short02", scene.currentHairId)

        // Switch to female, put on trenchcoat (XPBD cloth) + skirt, and animate walk
        scene.setSex("female")
        scene.wearItem("trenchcoat")
        scene.wearItem("skirt")
        scene.playClip("walk")

        repeat(20) {
            scene.tick(1f / 60f)
        }

        val cStats = synchronized(scene.lock) { scene.clothRuntime?.stats().orEmpty() }
        assertTrue("Expected cloth simulation stats for skirt/trenchcoat", cStats.isNotEmpty())
        for (st in cStats) {
            assertTrue("${st.id} particles > 0", st.particles > 0)
            assertEquals("${st.id} zero resets", 0, st.resets)
        }

        // Verify baked GLB export
        val bakedOpts = SettingsCodec.normalizeExportOptions(
            ExportOptions(shape = "baked", pose = "current", animations = "none")
        )
        val bakedGlb = scene.exportGlb(bakedOpts, passThroughTextureProcessor)
        val (bakedJson, _) = GlbPack.parseGlb(bakedGlb)
        val ccExtras = bakedJson["extras"]?.jsonObject?.get("characterCreator")?.jsonObject
        assertNotNull("Expected extras.characterCreator", ccExtras)
        assertEquals("female", ccExtras?.get("settings")?.jsonObject?.get("sex")?.jsonPrimitive?.content)

        // Re-parse exported GLB via GlbLoader
        val reparsed = GlbLoader.parse(bakedGlb)
        assertTrue(reparsed.meshes.isNotEmpty())
        assertTrue(reparsed.skins.isNotEmpty())

        // Verify morphs + all 12 animations GLB export
        val animOpts = SettingsCodec.normalizeExportOptions(
            ExportOptions(shape = "morphs", pose = "rest", animations = "all", fps = 30)
        )
        val animGlb = scene.exportGlb(animOpts, passThroughTextureProcessor)
        val (animJson, _) = GlbPack.parseGlb(animGlb)
        val animArray = animJson["animations"]?.jsonArray
        assertNotNull(animArray)
        assertEquals(12, animArray?.size)

        // Verify default slider morph count is preserved cleanly on base_body.glb
        val baseParsed = GlbLoader.parse(assets.readAsset("base_body.glb"))
        val bodyMesh = baseParsed.meshes.first { it.primitives.any { p -> p.ccZone != null } }
        assertTrue(bodyMesh.targetNames.isNotEmpty())
        assertTrue(CharacterModel.SLIDER_IDS.size == 24)
    }
}
