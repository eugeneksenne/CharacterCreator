package com.example

import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.gltf.GlbLoader
import com.example.core.simulation.ClothFabricPresets
import com.example.core.simulation.ClothInteractionMode
import com.example.core.simulation.ClothPinSynthesizer
import com.example.core.simulation.GarmentPhysicsSpec
import com.example.render.AssetProvider
import com.example.render.CharacterScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

class ClothEngineTest {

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

    @Test
    fun universalClothSimulatesAllNonShoeGarmentsWithoutInstability() {
        val scene = CharacterScene(LocalAssetsProvider())
        scene.initBase()
        scene.loadInitialHairAndOutfit()

        // Male outfit: tee + jeans + jacket + sneakers
        scene.setSex("male")
        scene.setOutfit(listOf("tshirt", "jeans", "jacket", "shoes"))
        scene.playClip("run")
        repeat(35) { scene.tick(1f / 60f) }

        val maleStats = synchronized(scene.lock) { scene.clothRuntime!!.stats() }
        val maleStatIds = maleStats.map { it.id.substringAfter("cloth:").substringBefore(":") }.toSet()
        assertTrue("Expected tshirt in cloth stats ($maleStatIds)", "tshirt" in maleStatIds)
        assertTrue("Expected jeans in cloth stats ($maleStatIds)", "jeans" in maleStatIds)
        assertTrue("Expected jacket in cloth stats ($maleStatIds)", "jacket" in maleStatIds)
        assertFalse("Shoes must stay rigged, not cloth", "shoes" in maleStatIds)

        for (st in maleStats) {
            assertTrue("${st.id} particles > 0", st.particles > 0)
            assertTrue("${st.id} freeParticles > 0", st.freeParticles > 0)
            assertEquals("${st.id} unexpected reset (${st.lastResetReason})", 1, st.resets)
            assertEquals("${st.id} particles below floor", 0, st.belowFloor ?: 0)
            val sP99 = st.stretchP99 ?: 1f
            val limitP99 = if (st.id.contains("tshirt") || st.id.contains("briefs")) 1.25f else 1.80f
            assertTrue("${st.id} stretchP99 excessive: $sP99", sP99 < limitP99)
            assertTrue("${st.id} capsule penetrations excessive: ${st.penetrations}", (st.penetrations ?: 0) <= 2)
        }

        // Female outfit: striped_oxford + shorts + camel_overcoat + trainers (no slot conflicts)
        scene.setSex("female")
        scene.setOutfit(listOf("striped_oxford", "shorts", "camel_overcoat", "high_top_trainers"))
        scene.playClip("walk")
        repeat(35) { scene.tick(1f / 60f) }

        val femaleStats = synchronized(scene.lock) { scene.clothRuntime!!.stats() }
        val femaleStatIds = femaleStats.map { it.id.substringAfter("cloth:").substringBefore(":") }.toSet()
        assertTrue("striped_oxford" in femaleStatIds)
        assertTrue("shorts" in femaleStatIds)
        assertTrue("camel_overcoat" in femaleStatIds)
        assertFalse("high_top_trainers" in femaleStatIds)
        for (st in femaleStats) {
            assertTrue("${st.id} particles > 0", st.particles > 0)
            assertTrue("${st.id} freeParticles > 0", st.freeParticles > 0)
            assertEquals("${st.id} reset reason=${st.lastResetReason}", 1, st.resets)
            assertEquals("${st.id} below floor", 0, st.belowFloor ?: 0)
            val sP99 = st.stretchP99 ?: 1f
            assertTrue("${st.id} stretchP99 excessive: $sP99", sP99 < 1.65f)
            assertTrue("${st.id} capsule penetrations excessive: ${st.penetrations}", (st.penetrations ?: 0) <= 2)
        }

        // Also verify standalone hoodie + pleated_midi cloth stability on female walk
        scene.setOutfit(listOf("hoodie", "pleated_midi", "high_top_trainers"))
        repeat(35) { scene.tick(1f / 60f) }
        val hoodieStats = synchronized(scene.lock) { scene.clothRuntime!!.stats() }
        val hoodieIds = hoodieStats.map { it.id.substringAfter("cloth:").substringBefore(":") }.toSet()
        assertTrue("hoodie" in hoodieIds)
        assertTrue("pleated_midi" in hoodieIds)
        for (st in hoodieStats) {
            assertEquals("${st.id} reset reason=${st.lastResetReason}", 1, st.resets)
            assertEquals("${st.id} below floor", 0, st.belowFloor ?: 0)
        }
    }

    @Test
    fun skinSurfaceCollisionAndMultiLayerCollisionWorkOnMorphedBody() {
        val scene = CharacterScene(LocalAssetsProvider())
        scene.initBase()
        scene.loadInitialHairAndOutfit()
        scene.setSex("female")
        scene.setSlider("breastSize", 1.0f)
        scene.setSlider("breastProjection", 0.65f)
        scene.setOutfit(listOf("tshirt", "trenchcoat"))
        scene.playClip("walk")

        repeat(35) { scene.tick(1f / 60f) }

        val stats = synchronized(scene.lock) { scene.clothRuntime!!.stats() }
        val teeStats = stats.firstOrNull { it.id.startsWith("cloth:tshirt") }
        val coatStats = stats.firstOrNull { it.id.startsWith("cloth:trenchcoat") }
        assertNotNull("Expected tshirt stats", teeStats)
        assertNotNull("Expected trenchcoat stats", coatStats)
        assertTrue("Expected skin-surface layer collision points on tshirt", teeStats!!.layerPoints > 0)
        assertTrue("Expected multi-layer collision points on trenchcoat", coatStats!!.layerPoints > 0)
        assertEquals(1, teeStats.resets)
        assertEquals(1, coatStats.resets)

        val teePart = scene.clothingCache["tshirt"]!!.first()
        val proxy = scene.clothProxyFor(teePart)!!
        assertTrue("All cloth proxy vertices must remain finite", proxy.positions.all { it.isFinite() })
    }

    @Test
    fun fabricPresetsShrinkageAndPressureModifySimulationLiveWithoutReset() {
        val silkParams = ClothFabricPresets.resolveParams(
            clothingId = "skirt",
            slot = "bottom",
            baseConfig = null,
            overrides = GarmentPhysicsSpec(fabricPreset = "silk_chiffon", pressure = 0.6f, shrinkage = 0.94f)
        )
        val leatherParams = ClothFabricPresets.resolveParams(
            clothingId = "skirt",
            slot = "bottom",
            baseConfig = null,
            overrides = GarmentPhysicsSpec(fabricPreset = "leather")
        )
        assertTrue("Leather bend stiffness should exceed silk", leatherParams.bend > silkParams.bend * 4f)
        assertTrue("Silk wind response should exceed leather", silkParams.wind > leatherParams.wind * 3f)
        assertEquals(0.6f, silkParams.pressure, 1e-4f)
        assertEquals(0.94f, silkParams.restScale, 1e-4f)

        val scene = CharacterScene(LocalAssetsProvider())
        scene.initBase()
        scene.loadInitialHairAndOutfit()
        scene.setSex("female")
        scene.setOutfit(listOf("tshirt", "skirt"))
        repeat(20) { scene.tick(1f / 60f) }

        val baselineResets = synchronized(scene.lock) {
            scene.clothRuntime!!.stats().first { it.id.startsWith("cloth:skirt") }.resets
        }

        // Apply live CLO material, pressure loft & shrinkage updates without resetting solver
        scene.setGarmentPhysics(
            "skirt",
            GarmentPhysicsSpec(
                fabricPreset = "silk_chiffon",
                gravityScale = 1.4f,
                pressure = 0.75f,
                shrinkage = 0.92f
            )
        )
        repeat(25) { scene.tick(1f / 60f) }

        val afterStats = synchronized(scene.lock) {
            scene.clothRuntime!!.stats().first { it.id.startsWith("cloth:skirt") }
        }
        assertEquals("Live fabric change must not reset simulation", baselineResets, afterStats.resets)
        val skirtProxy = scene.clothProxyFor(scene.clothingCache["skirt"]!!.first())!!
        assertTrue(skirtProxy.positions.all { it.isFinite() })
    }

    @Test
    fun interactiveGrabPinToggleAndGravityDropWorkLikeRealCloth() {
        val scene = CharacterScene(LocalAssetsProvider())
        scene.initBase()
        scene.loadInitialHairAndOutfit()
        scene.setSex("female")
        scene.setOutfit(listOf("tshirt", "skirt"))
        scene.applyCameraPreset("front")
        scene.camera.updateMatrices(1f)
        scene.interactionMode = ClothInteractionMode.PIN

        repeat(25) { scene.tick(1f / 60f) }
        assertTrue("Expected initial structural pins", scene.activePinCount("skirt") > 0)
        assertFalse(scene.hasAnyDroppedGarment())

        // Pin & unpin lower skirt area via raycast
        val skirtPart = scene.clothingCache["skirt"]!!.first()
        val beforeProxy = scene.clothProxyFor(skirtPart)!!.positions.copyOf()
        var sumYBefore = 0f
        var countV = 0
        for (v in 0 until beforeProxy.size / 3) {
            sumYBefore += beforeProxy[v * 3 + 1]
            countV++
        }
        val avgYBefore = sumYBefore / countV.coerceAtLeast(1)

        // Probe NDC rays across skirt vertical region (-0.30..0.15) to hit skirt triangle
        scene.interactionMode = ClothInteractionMode.GRAB
        var grabbed = false
        for (ny in listOf(-0.18f, -0.10f, -0.05f, -0.25f)) {
            if (scene.onClothTouchDown(0f, ny, 1f)) {
                grabbed = true
                break
            }
        }
        assertTrue("Expected raycast grab to hit garment mesh", grabbed)
        scene.onClothTouchMove(0.42f, 0.15f, 1f)
        repeat(10) { scene.tick(1f / 60f) }
        val draggedProxy = scene.clothProxyFor(skirtPart)!!.positions.copyOf()
        var maxDisp = 0f
        for (i in draggedProxy.indices) {
            maxDisp = maxOf(maxDisp, abs(draggedProxy[i] - beforeProxy[i]))
        }
        assertTrue("Grab drag must noticeably deform cloth ($maxDisp)", maxDisp > 0.03f)
        scene.onClothTouchUp()

        // Toggle user pin via PIN mode raycast
        scene.interactionMode = ClothInteractionMode.PIN
        val pinsBeforeTap = scene.activePinCount()
        var pinRes = scene.onClothPinTap(0.05f, -0.15f, 1f)
        if (pinRes == null) pinRes = scene.onClothPinTap(0f, 0.05f, 1f)
        assertNotNull("Expected raycast pin tap to hit garment", pinRes)
        assertTrue("Expected user pin added or toggled cleanly", pinRes!!.totalPins != pinsBeforeTap || scene.activePinCount() != pinsBeforeTap)
        scene.tick(1f / 60f)
        assertTrue("Expected projected pin markers while in PIN mode", scene.lastPinMarkers.isNotEmpty())

        // Release all pins on skirt and verify real gravity drops garment toward floor without sinking below Y=0
        scene.releaseAllPins("skirt")
        assertTrue("Releasing skirt pins should flag dropped garment", scene.hasAnyDroppedGarment())
        assertEquals(0, scene.activePinCount("skirt"))

        repeat(90) { scene.tick(1f / 60f) }

        val droppedProxy = scene.clothProxyFor(skirtPart)!!.positions
        var sumYAfter = 0f
        var minYAfter = Float.POSITIVE_INFINITY
        for (v in 0 until droppedProxy.size / 3) {
            val y = droppedProxy[v * 3 + 1]
            assertTrue("Dropped vertex Y must remain finite", y.isFinite())
            sumYAfter += y
            if (y < minYAfter) minYAfter = y
        }
        val avgYAfter = sumYAfter / countV.coerceAtLeast(1)
        assertTrue(
            "Dropped skirt must fall downward under gravity (before=$avgYBefore, after=$avgYAfter)",
            avgYAfter < avgYBefore - 0.15f
        )
        assertTrue("Dropped skirt must collide with floor Y >= 0 (minY=$minYAfter)", minYAfter >= -0.005f)

        // Steam relax + restore pins cleanly recovers garment
        scene.relaxCloth("skirt")
        scene.restoreDefaultPins("skirt")
        assertFalse(scene.hasAnyDroppedGarment())
        assertTrue(scene.activePinCount("skirt") > 0)
    }

    @Test
    fun garmentStylerHemFlareExpandsLowerSkirtRadius() {
        val assets = LocalAssetsProvider()
        val skirtGlb = GlbLoader.parse(assets.readAsset("clothing_skirt.glb"))
        val skirtPrim = skirtGlb.meshes.first().primitives.first()

        val neutral = GarmentStyler.stylePrimitive(skirtPrim, GarmentStyleSpec())
        val flared = GarmentStyler.stylePrimitive(skirtPrim, GarmentStyleSpec(hemFlare = 0.50f))

        fun avgBottomRadius(pos: FloatArray): Float {
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (v in 0 until pos.size / 3) {
                val y = pos[v * 3 + 1]
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            val cutoff = minY + (maxY - minY) * 0.25f
            var sum = 0f
            var count = 0
            for (v in 0 until pos.size / 3) {
                if (pos[v * 3 + 1] <= cutoff) {
                    sum += hypot(pos[v * 3].toDouble(), pos[v * 3 + 2].toDouble()).toFloat()
                    count++
                }
            }
            return sum / count.coerceAtLeast(1)
        }

        val rNeutral = avgBottomRadius(neutral.primitive.positions)
        val rFlared = avgBottomRadius(flared.primitive.positions)
        assertTrue(
            "Hem flare should expand lower skirt radius (neutral=$rNeutral, flared=$rFlared)",
            rFlared > rNeutral + 0.04f
        )

        assertFalse(ClothPinSynthesizer.isClothEligible("shoes"))
        assertTrue(ClothPinSynthesizer.isClothEligible("top"))
        assertTrue(ClothPinSynthesizer.isClothEligible("bottom"))
        assertTrue(ClothPinSynthesizer.isClothEligible("outerwear"))
    }
}
