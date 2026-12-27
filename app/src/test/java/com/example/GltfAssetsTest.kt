package com.example

import com.example.core.animation.Clips
import com.example.core.character.CharacterModel
import com.example.core.character.ClothingCatalog
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.character.HairManifest
import com.example.core.character.HairStyleSpec
import com.example.core.character.HairStyler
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
        assertEquals(54, clothing.items.size)
        val allIds = clothing.items.map { it.id }.toSet()
        assertTrue("tank_top" in allIds)
        assertTrue("crop_tee" in allIds)
        assertTrue("vneck_tee" in allIds)
        assertTrue("longsleeve_tee" in allIds)
        assertTrue("polo_tee" in allIds)
        assertTrue("mini_skirt" in allIds)
        assertTrue("cocktail_dress" in allIds)
        assertTrue("wrap_dress" in allIds)
        assertTrue("bomber_jacket" in allIds)
        assertTrue("high_top_trainers" in allIds)
        assertTrue("satin_slip_dress" in allIds)
        assertTrue("linen_camp_shirt" in allIds)
        assertTrue("satin_camisole" in allIds)
        assertTrue("evening_blazer" in allIds)
        assertTrue("board_shorts" in allIds)
        assertTrue("sarong_skirt" in allIds)
        assertTrue("leather_trousers" in allIds)
        assertTrue("canvas_slipons" in allIds)
        val clothIds = clothing.items.filter { it.cloth != null }.map { it.id }.toSet()
        assertEquals(
            setOf(
                "dress", "sundress", "cocktail_dress", "wrap_dress", "colorblock_midi", "satin_slip_dress",
                "skirt", "mini_skirt", "pleated_midi", "sarong_skirt",
                "trenchcoat", "duster_coat", "camel_overcoat"
            ),
            clothIds
        )

        val hair = json.decodeFromString(
            HairManifest.serializer(),
            assets.readAsset("hair.json").decodeToString()
        )
        assertEquals(28, hair.styles.size)
        assertEquals("short02", hair.default)
        assertTrue(hair.styles.count { it.sex == "male" } >= 7)
        assertTrue(hair.styles.count { it.sex == "female" } >= 10)
        assertTrue(hair.styles.count { it.sex == null } >= 5)
        for (st in hair.styles) {
            assertTrue("${st.id} should define at least 3 variations", st.variations.size >= 3)
        }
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
            assertEquals(
                "${st.id} unexpected resets (steps=${st.steps}, reason=${st.lastResetReason})",
                1,
                st.resets
            )
        }

        // Verify baked GLB export
        val bakedOpts = SettingsCodec.normalizeExportOptions(
            ExportOptions(shape = "baked", pose = "current", animations = "none")
        )
        val bakedGlb = scene.exportGlb(bakedOpts, passThroughTextureProcessor) { _, _ -> }
        val (bakedJson, _) = GlbPack.parseGlb(bakedGlb)
        val ccExtras = bakedJson["extras"]?.jsonObject?.get("characterCreator")?.jsonObject
        assertNotNull("Expected extras.characterCreator", ccExtras)
        assertEquals("female", ccExtras?.get("settings")?.jsonObject?.get("sex")?.jsonPrimitive?.content)

        // Re-parse exported GLB via GlbLoader
        val reparsed = GlbLoader.parse(bakedGlb)
        assertTrue(reparsed.meshes.isNotEmpty())
        assertTrue(reparsed.skins.isNotEmpty())

        // Verify morphs + all animations (12 base + 6 fashion poses) GLB export
        val animOpts = SettingsCodec.normalizeExportOptions(
            ExportOptions(shape = "morphs", pose = "rest", animations = "all", fps = 30)
        )
        val animGlb = scene.exportGlb(animOpts, passThroughTextureProcessor) { _, _ -> }
        val (animJson, _) = GlbPack.parseGlb(animGlb)
        val animArray = animJson["animations"]?.jsonArray
        assertNotNull(animArray)
        assertEquals(Clips.CLIPS.size, animArray?.size)

        // Verify default slider morph count is preserved cleanly on base_body.glb
        val baseParsed = GlbLoader.parse(assets.readAsset("base_body.glb"))
        val bodyMesh = baseParsed.meshes.first { it.primitives.any { p -> p.ccZone != null } }
        assertTrue(bodyMesh.targetNames.isNotEmpty())
        assertTrue(CharacterModel.SLIDER_IDS.size == 24)
    }

    @Test
    fun garmentStylerTransformsTshirtAndPreservesExposedSkin() {
        val assets = LocalAssetsProvider()
        val teeGlb = GlbLoader.parse(assets.readAsset("clothing_tshirt.glb"))
        val teePrim = teeGlb.meshes.first().primitives.first()
        val baseBounds = GarmentStyler.measureBounds(teePrim.positions)

        // 1. Tank cut removes outer sleeve triangles
        val tankRes = GarmentStyler.stylePrimitive(teePrim, GarmentStyler.presetForCut("tank"))
        assertTrue("Tank should drop triangles", tankRes.primitive.indices.size < teePrim.indices.size)
        assertNotNull(tankRes.sleeveCutX)

        // 2. Crop cut raises hem boundary and trims lower torso triangles
        val cropRes = GarmentStyler.stylePrimitive(teePrim, GarmentStyler.presetForCut("crop"))
        assertTrue("Crop should drop bottom triangles", cropRes.primitive.indices.size < teePrim.indices.size)
        assertNotNull(cropRes.cropCutY)

        // 3. Long sleeve extends X reach along sleeve axis & preserves valid geometry
        val bodyGlb = GlbLoader.parse(assets.readAsset("base_body.glb"))
        val scene = CharacterScene(assets)
        scene.initBase()
        val boneMap = scene.skeleton!!.byName
        val remapped = com.example.core.animation.SkeletonInstance.remapSkinIndices(
            teePrim,
            teeGlb.nodes.firstOrNull { it.skinIndex != null }?.skinIndex?.let { teeGlb.skins[it].joints } ?: IntArray(0),
            teeGlb.nodes,
            scene.skeleton!!
        ).first ?: teePrim.skinIndices
        val remappedPrim = if (remapped != null) teePrim.copy(skinIndices = remapped) else teePrim
        val longRes = GarmentStyler.stylePrimitive(
            remappedPrim,
            GarmentStyler.presetForCut("long_sleeve").copy(pattern = "breton", patternScale = 14f),
            boneMap
        )
        assertTrue(
            "Long sleeve should widen sleeve span (${longRes.bounds.maxX} vs ${baseBounds.maxX})",
            longRes.bounds.maxX > baseBounds.maxX + 0.08f
        )
        assertEquals(2, longRes.patternMode)

        // 4. CharacterScene cut-guard keeps exposed arm/midriff skin intact when styling & wearing tank/crop tees
        scene.loadInitialHairAndOutfit()
        val fullShirtBodyIdxCount = run {
            scene.wearItem("tshirt")
            scene.bodyPart!!.currentIndex.size
        }
        scene.wearItem("tank_top")
        val tankBodyIdxCount = scene.bodyPart!!.currentIndex.size
        assertTrue(
            "Tank top should keep more exposed arm/neck skin visible ($tankBodyIdxCount vs $fullShirtBodyIdxCount)",
            tankBodyIdxCount > fullShirtBodyIdxCount
        )
        val croppedTankSpec = GarmentStyler.presetForCut("crop", GarmentStyler.presetForCut("tank")).copy(
            hemLength = -0.30f,
            pattern = "colorblock"
        )
        scene.setGarmentStyle("tank_top", croppedTankSpec)
        scene.tick(1f / 60f)
        assertTrue("Cropped tank preserves even more skin", scene.bodyPart!!.currentIndex.size >= tankBodyIdxCount)

        // 5. V-neck neckline tracks forward sternum slope (+Z), never penetrating backward into chest
        val vneckRes = GarmentStyler.stylePrimitive(remappedPrim, GarmentStyler.presetForCut("vneck"), boneMap)
        assertTrue(vneckRes.hasNeckCut)
        var checkedNeck = 0
        for (v in 0 until vneckRes.primitive.positions.size / 3) {
            if (vneckRes.droppedVertices[v]) continue
            val yNorm = ((teePrim.positions[v * 3 + 1] - baseBounds.minY) / baseBounds.height).coerceIn(0f, 1f)
            val ax = kotlin.math.abs(teePrim.positions[v * 3])
            val zOrig = teePrim.positions[v * 3 + 2]
            if (yNorm > 0.78f && ax < baseBounds.torsoHalfW * 0.30f && zOrig > baseBounds.torsoCenterZ + 0.02f) {
                checkedNeck++
                assertTrue(
                    "V-neck vertex $v moved inward into sternum (${vneckRes.primitive.positions[v * 3 + 2]} < $zOrig)",
                    vneckRes.primitive.positions[v * 3 + 2] >= zOrig - 1e-4f
                )
            }
        }
        assertTrue("Expected upper chest V-neck vertices to be verified", checkedNeck > 0)

        // 6. Layered cut-guards: wearing cropped_jacket over tshirt keeps lower tshirt visible
        scene.wearItem("tshirt")
        val bareTeeTris = scene.clothingCache["tshirt"]!!.first().currentIndex.size
        scene.wearItem("jacket")
        val fullJacketTeeTris = scene.clothingCache["tshirt"]!!.first().currentIndex.size
        assertTrue("Full jacket covers more of tshirt", fullJacketTeeTris < bareTeeTris)

        scene.wearItem("cropped_jacket")
        val croppedJacketTeeTris = scene.clothingCache["tshirt"]!!.first().currentIndex.size
        assertTrue(
            "Cropped jacket exposes lower tshirt compared to full jacket ($croppedJacketTeeTris vs $fullJacketTeeTris)",
            croppedJacketTeeTris > fullJacketTeeTris
        )
    }

    @Test
    fun allWardrobeItemsWearCleanlyOnMaleAndFemale() {
        val assets = LocalAssetsProvider()
        val scene = CharacterScene(assets)
        scene.initBase()
        scene.loadInitialHairAndOutfit()
        val catalog = scene.clothingCatalog!!

        // Verify all 46 items load and produce valid non-empty geometry
        for (item in catalog.items) {
            val targetSex = item.sex ?: "female"
            if (com.example.core.character.CharacterModel.sexOf(scene.values) != targetSex) {
                scene.setSex(targetSex)
            }
            scene.wearItem(item.id)
            assertTrue("Expected ${item.id} in wornOutfit", item.id in scene.wornOutfit)
            val parts = scene.clothingCache[item.id]
            assertNotNull("Expected loaded mesh parts for ${item.id}", parts)
            assertTrue("Expected visible triangles for ${item.id}", parts!!.any { it.currentIndex.isNotEmpty() })
        }

        // Verify Curated Looks (Nightlife, Beach, Casual) resolve cleanly with styles & physics on both male & female
        for (sex in listOf("male", "female")) {
            scene.setSex(sex)
            for (look in com.example.ui.CuratedWardrobeCatalog.LOOKS) {
                val ids = look.itemsForSex(sex)
                scene.applyCuratedOutfit(ids, look.colors, look.styles, look.physics)
                for (id in ids) {
                    assertTrue("${look.id} ($sex) should keep $id worn", id in scene.wornOutfit)
                    val parts = scene.clothingCache[id]
                    assertTrue(
                        "${look.id} ($sex) should have visible geometry for $id",
                        parts != null && parts.any { it.currentIndex.isNotEmpty() }
                    )
                }
            }
            // Verify Nightlife & Beach looks simulate stably with XPBD cloth physics
            val testLooks = listOf("velvet_penthouse", "sunset_cabana")
            for (lookId in testLooks) {
                val look = com.example.ui.CuratedWardrobeCatalog.LOOKS.first { it.id == lookId }
                val ids = look.itemsForSex(sex)
                scene.applyCuratedOutfit(ids, look.colors, look.styles, look.physics)
                scene.playClip("idle")
                scene.tick(1f / 60f)
                val initialStats = synchronized(scene.lock) { scene.clothRuntime?.stats().orEmpty() }
                assertTrue("Expected cloth stats for $lookId ($sex)", initialStats.isNotEmpty())
                val initialResets = initialStats.associate { it.id to it.resets }
                repeat(9) { scene.tick(1f / 60f) }
                val stats = synchronized(scene.lock) { scene.clothRuntime?.stats().orEmpty() }
                for (st in stats) {
                    assertTrue("${lookId} ($sex) ${st.id} should advance steps", st.steps > 0)
                    assertEquals(
                        "${lookId} ($sex) ${st.id} unexpected reset mid-sim: ${st.lastResetReason}",
                        initialResets[st.id] ?: st.resets,
                        st.resets
                    )
                    assertEquals(
                        "${lookId} ($sex) ${st.id} reset reason",
                        "job_reset",
                        st.lastResetReason
                    )
                }
            }
        }
    }

    @Test
    fun allMaleAndFemaleHairStylesLoadSculptAndCalibrateCleanly() {
        val assets = LocalAssetsProvider()
        val scene = CharacterScene(assets)
        scene.initBase()
        scene.loadInitialHairAndOutfit()
        val styles = scene.hairManifest!!.styles
        assertEquals(28, styles.size)

        for (style in styles) {
            style.sex?.let { scene.setSex(it) }
            scene.setHair(style.id)
            assertEquals(style.id, scene.currentHairId)
            val parts = scene.hairCache[style.id]
            assertNotNull("Expected hair parts for ${style.id}", parts)
            assertTrue("Expected visible triangles for ${style.id}", parts!!.any { it.currentIndex.isNotEmpty() })
            for (p in parts) {
                assertTrue("${style.id} positions finite", p.morphedPositions.all { it.isFinite() })
                p.morphedNormals?.let { nrm ->
                    assertTrue("${style.id} normals finite", nrm.all { it.isFinite() })
                }
                scene.hairColliders[p]?.let { col ->
                    assertTrue("${style.id} collider radii finite", col.radii.all { it.isFinite() && it >= 0f })
                }
            }
            // Verify every variation of this hairstyle rebuilds cleanly with matched morph target sizes
            for (v in style.variations) {
                scene.setHairStyle(style.id, v.style)
                for (p in parts) {
                    assertTrue("${style.id}/${v.id} positions finite", p.morphedPositions.all { it.isFinite() })
                    if (p.primitive.morphPos.isNotEmpty()) {
                        assertEquals(
                            "${style.id}/${v.id} morph target count matches positions",
                            p.primitive.positions.size,
                            p.primitive.morphPos[0].size
                        )
                    }
                }
            }
        }

        // Verify live HairStyler sculpting + 3-tier layered hair card builder
        val shortGlb = GlbLoader.parse(assets.readAsset("hair_short02.glb"))
        val shortPrim = shortGlb.meshes.first().primitives.first()
        val baseShort = HairStyler.measureBounds(shortPrim.positions)
        val lifted = HairStyler.stylePrimitive(shortPrim, HairStyleSpec(crownLift = 0.8f))
        assertTrue("Crown lift raises maxY", lifted.bounds.maxY > baseShort.maxY + 0.015f)
        assertTrue(
            "3-tier cards append vertices cleanly (${lifted.primitive.positions.size} vs ${shortPrim.positions.size})",
            lifted.primitive.positions.size > shortPrim.positions.size
        )

        val longGlb = GlbLoader.parse(assets.readAsset("hair_long01.glb"))
        val longPrim = longGlb.meshes.first().primitives.first()
        val baseLong = HairStyler.measureBounds(longPrim.positions)
        val longer = HairStyler.stylePrimitive(
            longPrim,
            HairStyleSpec(lengthScale = 0.6f, mirrorX = true, bangs = "curtain")
        )
        assertTrue("Positive lengthScale lowers minY", longer.bounds.minY < baseLong.minY - 0.02f)
        assertTrue("Modular curtain bangs append triangles", longer.primitive.indices.size > longPrim.indices.size)
        assertEquals("Positions and UVs stay synchronized", longer.primitive.positions.size / 3 * 2, longer.primitive.uvs!!.size)
        if (longPrim.morphPos.isNotEmpty()) {
            assertEquals(-longPrim.morphPos[0][0], longer.primitive.morphPos[0][0], 1e-6f)
            assertEquals(longer.primitive.positions.size, longer.primitive.morphPos[0].size)
        }

        // Verify procedural card ccEdge markers (scalp cap < -1.8, ribbon cards in [-1.8, -0.5))
        val longerCcEdge = longer.primitive.ccEdge!!
        assertTrue("Expected scalp cap vertices (ccEdge < -1.8)", longerCcEdge.any { it < -1.8f })
        assertTrue("Expected ribbon card vertices (-1.8 <= ccEdge < -0.5)", longerCcEdge.any { it in -1.8f..-0.5f })
        assertEquals(longer.primitive.positions.size / 3, longerCcEdge.size)

        // Verify snapping modular bangs & updos + CC4 4-tier sub-meshes + multi-chain spring-bone snapshot + GLB export
        scene.setHair("bob02")
        scene.setHairStyle("bob02", HairStyleSpec(bangs = "baby_hairs", hairlineHeight = 0.25f, shine = 0.85f, scalpFade = 0.65f, flyaways = 0.65f))
        val bobParts = scene.hairCache["bob02"]!!
        val bobTiers = bobParts.map { it.hairTier }.toSet()
        assertEquals(setOf(0, 1, 2, 3), bobTiers)
        val scalpPart = bobParts.first { it.hairTier == 0 }
        val scalpCols = scalpPart.primitive.vertexColors!!
        val scalpAlphas = (0 until scalpCols.size / 4).map { scalpCols[it * 4 + 3] }
        val scalpPins = (0 until scalpCols.size / 4).map { scalpCols[it * 4 + 1] }
        val scalpAOs = (0 until scalpCols.size / 4).map { scalpCols[it * 4] }
        assertTrue("Scalp cap perimeter vertex alpha fades to 0.0", scalpAlphas.any { it <= 0.01f })
        assertTrue("Scalp cap crown vertex alpha reaches > 0.5", scalpAlphas.any { it > 0.5f })
        assertTrue("Scalp cap pins stay locked (0.0)", scalpPins.all { it == 0f })
        assertTrue("Scalp cap crown has dark AO", scalpAOs.all { it in 0.1f..0.3f })

        val flyPart = bobParts.first { it.hairTier == 3 }
        val flyCols = flyPart.primitive.vertexColors!!
        assertTrue("Flyaways encode tier 1.0 in Blue channel", (0 until flyCols.size / 4).all { flyCols[it * 4 + 2] > 0.9f })
        assertTrue("Flyaways carry non-zero physics pinning in Green channel", (0 until flyCols.size / 4).any { flyCols[it * 4 + 1] > 0.25f })

        scene.setHair("space_buns")
        scene.windStrength = 0.8f
        scene.playClip("walk")
        repeat(5) { scene.tick(1f / 60f) }
        val snap = scene.tickAndSnapshot(1f / 60f)
        assertNotNull("Expected valid RenderFrameSnapshot during hair walk animation", snap)
        assertTrue("Expected finite hairSwing", snap!!.hairSwing.all { it.isFinite() })
        assertTrue("Expected finite hairSwingFront", snap.hairSwingFront.all { it.isFinite() })
        assertTrue("Expected finite hairSwingSide", snap.hairSwingSide.all { it.isFinite() })
        assertTrue("Expected advancing elapsedTime", snap.elapsedTime > 0f)
        assertEquals(0.8f, snap.windStrength, 1e-5f)
        assertTrue("Expected valid scalpFade in [0,1]", snap.scalpFade in 0f..1f)
        assertTrue("Expected valid hairShine in [0,1]", snap.hairShine in 0f..1f)
        assertTrue("Expected positive headCrownY", snap.headCrownY > 1.2f)
        assertTrue(scene.hairCache["space_buns"]!!.first().morphedPositions.all { it.isFinite() })
        val hairExport = scene.exportGlb(
            ExportOptions(shape = "baked", pose = "rest", animations = "none"),
            passThroughTextureProcessor
        ) { _, _ -> }
        assertTrue("Exported GLB with CC4 Smart Hair cards non-empty", hairExport.isNotEmpty())
        val reparsedHair = GlbLoader.parse(hairExport)
        val hasHairColors = reparsedHair.meshes.any { m -> m.primitives.any { it.vertexColors != null } }
        assertTrue("Exported GLB preserves CC4 RGBA COLOR_0 vertexColors", hasHairColors)
    }

    @Test
    fun garmentsRemainOutsideMorphedBodyAndUnderwearCleanly() {
        val assets = LocalAssetsProvider()
        val scene = CharacterScene(assets)
        scene.initBase()
        scene.loadInitialHairAndOutfit()

        fun assertGarmentsOutsideSameFacingBody(
            garmentIds: List<String>,
            sex: String,
            weightVal: Float = 0f,
            muscleVal: Float = 0f,
            clip: String = "idle",
            frames: Int = 20
        ) {
            scene.setSex(sex)
            scene.setSlider("weight", weightVal)
            scene.setSlider("muscle", muscleVal)
            scene.setOutfit(garmentIds)
            scene.playClip(clip)
            scene.tick(1f / 60f)
            val startResets = synchronized(scene.lock) {
                scene.clothRuntime!!.stats().associate { it.id to it.resets }
            }
            repeat((frames - 1).coerceAtLeast(1)) { scene.tick(1f / 60f) }

            val bp = scene.bodyPart!!
            val skinMatrices = scene.skeleton!!.skinMatrices
            val fullBodyPos = FloatArray(bp.morphedPositions.size)
            val fullBodyNrm = FloatArray(bp.morphedPositions.size)
            com.example.core.simulation.ClothSkin.skinPositions(
                fullBodyPos,
                bp.morphedPositions,
                bp.primitive.skinIndices!!,
                bp.primitive.skinWeights!!,
                skinMatrices
            )
            com.example.core.simulation.ClothSkin.skinNormals(
                fullBodyNrm,
                bp.morphedNormals!!,
                bp.primitive.skinIndices!!,
                bp.primitive.skinWeights!!,
                skinMatrices
            )
            val nBody = fullBodyPos.size / 3

            val statsList = synchronized(scene.lock) { scene.clothRuntime!!.stats() }
            for (st in statsList) {
                assertTrue("${st.id} should have finite stats", st.particles > 0)
                val initialResets = startResets[st.id] ?: st.resets
                assertEquals(
                    "${st.id} unexpected mid-sim reset (${st.lastResetReason})",
                    initialResets,
                    st.resets
                )
                assertTrue(
                    "${st.id} invalid reset reason: ${st.lastResetReason}",
                    st.lastResetReason?.startsWith("teleport") != true && st.lastResetReason != "non_finite"
                )
                assertEquals("${st.id} particles below floor", 0, st.belowFloor ?: 0)
                if (clip == "walk") {
                    assertTrue(
                        "${st.id} penetrations=${st.penetrations} (${st.penetrationMm}mm) on $sex $garmentIds",
                        (st.penetrations ?: 0) <= 6 && (st.penetrationMm ?: 0f) < 12f
                    )
                }
            }

            for (garmentId in garmentIds) {
                val parts = scene.clothingCache[garmentId].orEmpty()
                for (p in parts) {
                    if (!p.visible || p.currentIndex.isEmpty()) continue
                    val proxy = scene.clothProxyFor(p) ?: continue
                    val gPos = proxy.positions
                    val gNrm = proxy.normals
                    assertTrue("$garmentId proxy positions must be finite", gPos.all { it.isFinite() })

                    var deepSinkCount = 0
                    var grossSinkCount = 0
                    val gVerts = p.currentIndex.toHashSet()
                    for (gv in gVerts) {
                        val gx = gPos[3 * gv]; val gy = gPos[3 * gv + 1]; val gz = gPos[3 * gv + 2]
                        val gnx = gNrm[3 * gv]; val gny = gNrm[3 * gv + 1]; val gnz = gNrm[3 * gv + 2]
                        var bestD2 = Float.POSITIVE_INFINITY
                        var bestJ = -1
                        for (bv in 0 until nBody) {
                            val dx = gx - fullBodyPos[3 * bv]
                            val dy = gy - fullBodyPos[3 * bv + 1]
                            val dz = gz - fullBodyPos[3 * bv + 2]
                            val d2 = dx * dx + dy * dy + dz * dz
                            if (d2 < bestD2) {
                                bestD2 = d2
                                bestJ = bv
                            }
                        }
                        if (bestJ >= 0 && bestD2 < 0.025f * 0.025f) {
                            val ndot = gnx * fullBodyNrm[3 * bestJ] +
                                gny * fullBodyNrm[3 * bestJ + 1] +
                                gnz * fullBodyNrm[3 * bestJ + 2]
                            if (ndot >= 0.35f) {
                                val sd = (gx - fullBodyPos[3 * bestJ]) * fullBodyNrm[3 * bestJ] +
                                    (gy - fullBodyPos[3 * bestJ + 1]) * fullBodyNrm[3 * bestJ + 1] +
                                    (gz - fullBodyPos[3 * bestJ + 2]) * fullBodyNrm[3 * bestJ + 2]
                                if (sd < -0.002f) deepSinkCount++
                                if (sd < -0.005f) grossSinkCount++
                            }
                        }
                    }
                    val isTopOrDress = garmentId in setOf("tshirt", "linen_camp_shirt", "ribbed_crop_tank", "evening_blazer", "satin_slip_dress", "cocktail_dress")
                    val maxDeep = when {
                        isTopOrDress -> 4
                        clip == "idle" -> 0
                        else -> 2
                    }
                    val maxGross = if (isTopOrDress) 4 else 0
                    assertTrue(
                        "Expected $garmentId ($sex w=$weightVal m=$muscleVal $clip) to remain outside body surface (deepSinkCount=$deepSinkCount grossSinkCount=$grossSinkCount)",
                        deepSinkCount <= maxDeep && grossSinkCount <= maxGross
                    )
                }
            }
        }

        // Verify bottoms and tops remain cleanly outside body skin across both sexes and morph extremes
        for (sex in listOf("male", "female")) {
            for (item in listOf("shorts", "athletic_shorts", "board_shorts", "jeans", "skirt", "tshirt")) {
                assertGarmentsOutsideSameFacingBody(listOf(item), sex, 0f, 0f, "idle", 20)
            }
            assertGarmentsOutsideSameFacingBody(listOf("shorts"), sex, 0f, 0f, "walk", 25)
            assertGarmentsOutsideSameFacingBody(listOf("shorts"), sex, 0.8f, 0.6f, "idle", 20)
            assertGarmentsOutsideSameFacingBody(listOf("shorts"), sex, -0.6f, 0f, "idle", 20)
        }

        // Verify nightlife / beach / casual layered outfits simulate cleanly without floor/capsule errors
        val outfits = listOf(
            "male" to listOf("tshirt", "shorts", "shoes"),
            "male" to listOf("linen_camp_shirt", "board_shorts", "canvas_slipons"),
            "male" to listOf("satin_camisole", "leather_trousers", "evening_blazer", "chelsea_boots"),
            "female" to listOf("tshirt", "shorts", "high_top_trainers"),
            "female" to listOf("ribbed_crop_tank", "athletic_shorts", "high_top_trainers"),
            "female" to listOf("satin_camisole", "mini_skirt", "evening_blazer", "boots"),
            "female" to listOf("satin_slip_dress", "boots"),
            "female" to listOf("cocktail_dress", "boots"),
            "female" to listOf("linen_camp_shirt", "sarong_skirt", "canvas_slipons")
        )
        for ((sex, items) in outfits) {
            assertGarmentsOutsideSameFacingBody(items, sex, 0f, 0f, "walk", 30)
        }

        // Verify visible underwear remains tucked cleanly inside worn bottoms without gross bleed-through
        for (sex in listOf("male", "female")) {
            val uwId = if (sex == "male") "briefs" else "panties"
            for (bottom in listOf("shorts", "athletic_shorts", "board_shorts", "skirt", "jeans")) {
                for (clip in listOf("idle", "walk")) {
                    scene.setSex(sex)
                    scene.setSlider("weight", 0f)
                    scene.setSlider("muscle", 0f)
                    scene.setOutfit(listOf(bottom))
                    scene.playClip(clip)
                    repeat(25) { scene.tick(1f / 60f) }

                    val uwPart = scene.clothingCache[uwId]?.firstOrNull() ?: continue
                    val outerPart = scene.clothingCache[bottom]?.firstOrNull() ?: continue
                    val uwProxy = scene.clothProxyFor(uwPart) ?: continue
                    val outerProxy = scene.clothProxyFor(outerPart) ?: continue
                    val uwPos = uwProxy.positions
                    val uwNrm = uwProxy.normals
                    val oPos = outerProxy.positions
                    val oNrm = outerProxy.normals
                    val oVerts = outerPart.currentIndex.toHashSet()
                    for (uv in uwPart.currentIndex.toHashSet()) {
                        val ux = uwPos[3 * uv]; val uy = uwPos[3 * uv + 1]; val uz = uwPos[3 * uv + 2]
                        val unx = uwNrm[3 * uv]; val uny = uwNrm[3 * uv + 1]; val unz = uwNrm[3 * uv + 2]
                        var bestD2 = Float.POSITIVE_INFINITY
                        var bestOv = -1
                        for (ov in oVerts) {
                            val ndot = unx * oNrm[3 * ov] + uny * oNrm[3 * ov + 1] + unz * oNrm[3 * ov + 2]
                            if (ndot < 0.65f) continue
                            val dx = ux - oPos[3 * ov]
                            val dy = uy - oPos[3 * ov + 1]
                            val dz = uz - oPos[3 * ov + 2]
                            val d2 = dx * dx + dy * dy + dz * dz
                            if (d2 < bestD2) {
                                bestD2 = d2
                                bestOv = ov
                            }
                        }
                        if (bestOv >= 0 && bestD2 < 0.025f * 0.025f) {
                            val sd = (ux - oPos[3 * bestOv]) * oNrm[3 * bestOv] +
                                (uy - oPos[3 * bestOv + 1]) * oNrm[3 * bestOv + 1] +
                                (uz - oPos[3 * bestOv + 2]) * oNrm[3 * bestOv + 2]
                            assertTrue(
                                "Underwear $uwId should not bleed through $bottom ($sex $clip uv=$uv sd=${sd * 1000}mm)",
                                sd <= 0.006f
                            )
                        }
                    }
                }
            }
        }
    }
}
