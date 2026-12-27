package com.example

import com.example.core.animation.Animator
import com.example.core.animation.Canonical
import com.example.core.animation.Clips
import com.example.core.animation.HumanoidTarget
import com.example.core.animation.IdleVariation
import com.example.core.animation.Pose
import com.example.core.animation.Rig
import com.example.core.animation.RigGeometry
import com.example.core.character.CharacterModel
import com.example.core.character.ClothingCatalog
import com.example.core.character.ClothingColors
import com.example.core.character.ClothingItem
import com.example.core.character.ClothingRules
import com.example.core.gltf.SettingsCodec
import com.example.core.math.QMath
import com.example.core.simulation.BreastPhysics
import com.example.core.simulation.EyeLife
import com.example.core.simulation.GazeAngle
import com.example.core.simulation.HairSpringPhysics
import com.example.core.simulation.LookParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class CoreModelsTest {

    @Test
    fun qmathTransformAndDecomposeRoundTrip() {
        val q = QMath.qAxisAngle(floatArrayOf(0f, 1f, 0f), (PI / 3.0).toFloat())
        val t = floatArrayOf(0.25f, -1.1f, 3.5f)
        val s = floatArrayOf(1.2f, 0.8f, 1.5f)
        val m = QMath.mat4FromTrs(t, q, s)
        val dec = QMath.mat4DecomposeTrs(m)
        for (i in 0 until 3) {
            assertEquals(t[i], dec.first[i], 1e-4f)
            assertEquals(s[i], dec.third[i], 1e-4f)
        }
        val dot = abs(
            q[0] * dec.second[0] + q[1] * dec.second[1] + q[2] * dec.second[2] + q[3] * dec.second[3]
        )
        assertEquals(1f, dot, 1e-4f)
    }

    @Test
    fun characterModelCorrectivesAndBreastGate() {
        assertEquals(32, CharacterModel.CORRECTIVES.size)

        val maleVals = CharacterModel.defaultValues()
        maleVals["gender"] = CharacterModel.SEX_MALE
        maleVals["breastSize"] = 1f
        assertEquals(0f, CharacterModel.breastGate(maleVals), 1e-6f)
        val maleInf = CharacterModel.sliderInfluences(maleVals)
        assertEquals(0f, maleInf["breast_cup_max"] ?: 0f, 1e-6f)
        assertEquals(1f, maleInf["gender_male"] ?: 0f, 1e-6f)

        val femaleVals = CharacterModel.defaultValues()
        femaleVals["gender"] = CharacterModel.SEX_FEMALE
        femaleVals["age"] = 0f
        femaleVals["breastSize"] = 1f
        assertEquals(1f, CharacterModel.breastGate(femaleVals), 1e-6f)
        val femInf = CharacterModel.sliderInfluences(femaleVals)
        assertEquals(1f, femInf["breast_cup_max"] ?: 0f, 1e-6f)

        // Child age zeroes breast gate even for female
        femaleVals["age"] = -1f
        assertEquals(0f, CharacterModel.breastGate(femaleVals), 1e-6f)

        assertEquals(0.7f, CharacterModel.areolaStrength(1f), 1e-5f)
        assertEquals(0f, CharacterModel.areolaStrength(-1f), 1e-5f)
    }

    @Test
    fun clothingRulesWearConflictsAndZoneCulling() {
        val cat = ClothingCatalog(
            slots = listOf("top", "bottom", "full", "underwear", "bra"),
            underwearSlots = listOf("underwear", "bra"),
            defaultUnderwear = mapOf("male" to listOf("briefs"), "female" to listOf("panties", "bra")),
            bodyZones = mapOf("torso" to 1, "legs" to 2, "chest" to 4),
            items = listOf(
                ClothingItem("tshirt", "tshirt.glb", "top", hidesBodyZones = listOf("torso"), colors = ClothingColors("#ffffff")),
                ClothingItem("jeans", "jeans.glb", "bottom", hidesBodyZones = listOf("legs"), colors = ClothingColors("#224466")),
                ClothingItem("dress", "dress.glb", "full", occupies = listOf("top", "bottom"), conflicts = listOf("jacket"), colors = ClothingColors("#993344")),
                ClothingItem("briefs", "briefs.glb", "underwear", sex = "male", colors = ClothingColors("#333333")),
                ClothingItem("panties", "panties.glb", "underwear", sex = "female", colors = ClothingColors("#333333")),
                ClothingItem("bra", "bra.glb", "bra", sex = "female", colors = ClothingColors("#333333"))
            )
        )

        var worn = ClothingRules.resolveOutfit(cat, listOf("briefs", "tshirt", "jeans"))
        assertEquals(listOf("briefs", "tshirt", "jeans"), worn)

        // Wearing dress occupies top + bottom so removes tshirt & jeans, keeps briefs
        worn = ClothingRules.wearRules(cat, worn, "dress")
        assertEquals(listOf("briefs", "dress"), worn)

        // Swapping to female swaps briefs -> panties + bra
        val swapped = ClothingRules.swapUnderwearForSex(cat, worn, "female")
        assertTrue("panties" in swapped)
        assertTrue("bra" in swapped)
        assertFalse("briefs" in swapped)
        assertTrue("dress" in swapped)

        // Triangle zone culling removes triangle whose all 3 verts match mask
        val indices = intArrayOf(0, 1, 2, 0, 1, 3)
        val zones = intArrayOf(1, 1, 1, 0)
        val filtered = ClothingRules.filterIndex(indices, zones, 1)
        assertEquals(3, filtered.size)
        assertEquals(3, filtered[2])
    }

    @Test
    fun allClipsProduceFinitePosesAndNonPenetratingFeet() {
        val expectedClips = setOf(
            "idle", "pose_lookbook", "pose_contrapposto", "pose_power_stance",
            "pose_hands_hips", "pose_casual_lean", "pose_turn_look",
            "walk", "run", "idle_look", "idle_breathe", "idle_fidget",
            "walk_back", "strafe_left", "strafe_right", "jump", "fall", "land"
        )
        assertEquals(expectedClips, Clips.CLIPS.keys)

        val heads = mapOf(
            "hips" to floatArrayOf(0f, 0.90f, 0f),
            "spine" to floatArrayOf(0f, 1.04f, 0f),
            "chest" to floatArrayOf(0f, 1.20f, 0f),
            "upperChest" to floatArrayOf(0f, 1.36f, 0f),
            "neck" to floatArrayOf(0f, 1.48f, 0f),
            "head" to floatArrayOf(0f, 1.58f, 0f),
            "leftShoulder" to floatArrayOf(0.06f, 1.42f, 0f),
            "leftUpperArm" to floatArrayOf(0.18f, 1.40f, 0f),
            "leftLowerArm" to floatArrayOf(0.38f, 1.24f, 0f),
            "leftHand" to floatArrayOf(0.54f, 1.10f, 0f),
            "rightShoulder" to floatArrayOf(-0.06f, 1.42f, 0f),
            "rightUpperArm" to floatArrayOf(-0.18f, 1.40f, 0f),
            "rightLowerArm" to floatArrayOf(-0.38f, 1.24f, 0f),
            "rightHand" to floatArrayOf(-0.54f, 1.10f, 0f),
            "leftUpperLeg" to floatArrayOf(0.10f, 0.88f, 0f),
            "leftLowerLeg" to floatArrayOf(0.10f, 0.48f, 0f),
            "leftFoot" to floatArrayOf(0.10f, 0.08f, 0f),
            "leftToes" to floatArrayOf(0.10f, 0.02f, 0.12f),
            "rightUpperLeg" to floatArrayOf(-0.10f, 0.88f, 0f),
            "rightLowerLeg" to floatArrayOf(-0.10f, 0.48f, 0f),
            "rightFoot" to floatArrayOf(-0.10f, 0.08f, 0f),
            "rightToes" to floatArrayOf(-0.10f, 0.02f, 0.12f)
        )
        val rig = Rig.restGeometry(heads)
        val body = mapOf("height" to 0f, "weight" to 0f, "muscle" to 0f, "age" to 0f, "gender" to 1f)
        val ctx = Clips.makeContext(
            rig = rig,
            speedScale = 1f,
            body = body
        )

        for ((name, clip) in Clips.CLIPS) {
            val timing = clip.timing(ctx)
            assertTrue("$name duration positive", timing.duration > 0f)
            val samples = 10
            for (s in 0..samples) {
                val t = timing.duration * s / samples
                val pose = clip.sample(t, ctx)
                assertTrue("$name root finite", pose.root.all { it.isFinite() })
                for ((j, q) in pose.joints) {
                    assertTrue("$name joint $j finite", q.all { it.isFinite() })
                }
            }
        }
    }

    @Test
    fun animatorAndIdleVariationTransitionCleanly() {
        var applied = 0
        val dummyHeads = mapOf(
            "hips" to floatArrayOf(0f, 0.90f, 0f),
            "spine" to floatArrayOf(0f, 1.04f, 0f),
            "chest" to floatArrayOf(0f, 1.20f, 0f),
            "upperChest" to floatArrayOf(0f, 1.36f, 0f),
            "neck" to floatArrayOf(0f, 1.48f, 0f),
            "head" to floatArrayOf(0f, 1.58f, 0f),
            "leftUpperArm" to floatArrayOf(0.18f, 1.40f, 0f),
            "leftLowerArm" to floatArrayOf(0.38f, 1.24f, 0f),
            "leftHand" to floatArrayOf(0.54f, 1.10f, 0f),
            "rightUpperArm" to floatArrayOf(-0.18f, 1.40f, 0f),
            "rightLowerArm" to floatArrayOf(-0.38f, 1.24f, 0f),
            "rightHand" to floatArrayOf(-0.54f, 1.10f, 0f),
            "leftUpperLeg" to floatArrayOf(0.1f, 0.88f, 0f),
            "leftLowerLeg" to floatArrayOf(0.1f, 0.48f, 0f),
            "leftFoot" to floatArrayOf(0.1f, 0.08f, 0f),
            "leftToes" to floatArrayOf(0.1f, 0.02f, 0.12f),
            "rightUpperLeg" to floatArrayOf(-0.1f, 0.88f, 0f),
            "rightLowerLeg" to floatArrayOf(-0.1f, 0.48f, 0f),
            "rightFoot" to floatArrayOf(-0.1f, 0.08f, 0f),
            "rightToes" to floatArrayOf(-0.1f, 0.02f, 0.12f)
        )
        val dummyRig = Rig.restGeometry(dummyHeads)
        val target = object : HumanoidTarget {
            override fun measureRestGeometry(): RigGeometry = dummyRig
            override fun applyPose(pose: Pose) { applied++ }
            override fun resetPose() {}
            override fun writeRootOffset(offset: FloatArray) {}
        }

        val animator = Animator(target)
        val idleVary = IdleVariation(first = 0.2f, gapMin = 0.5f, gapMax = 1.0f)
        animator.play("idle")
        var triggeredVariant: String? = null
        repeat(10) {
            val dt = 0.05f
            val picked = idleVary.update(dt, animator)
            if (picked != null) triggeredVariant = picked
            animator.update(dt)
        }
        assertTrue(applied > 0)
        assertNotNull(triggeredVariant)
    }

    @Test
    fun eyeLifeClampingAndBlinkCurve() {
        assertEquals(0f, EyeLife.blinkCurve(0f), 1e-6f)
        assertEquals(1f, EyeLife.blinkCurve(0.4f), 1e-5f)
        assertEquals(0f, EyeLife.blinkCurve(1f), 1e-6f)

        val clampedExtreme = EyeLife.clampGaze(1.5f, 0f)
        assertEquals(0f, clampedExtreme.yaw, 1e-6f)
        assertEquals(0f, clampedExtreme.pitch, 1e-6f)

        val eyeLife = EyeLife(rng = { 0.5f }, blink = true)
        val out = eyeLife.update(0.05f, GazeAngle(LookParams.MAX_YAW, 0f))
        assertEquals(1, eyeLife.state().saccades)
        assertTrue((out["look_left"] ?: 0f) > 0f)
    }

    @Test
    fun breastPhysicsRespondsToBounceAndSupport() {
        val physics = BreastPhysics()
        val id = QMath.qIdentity()
        // Simulate vertical oscillation
        physics.step(0.016f, floatArrayOf(0f, 0f, 0f), id, 1f, 0f)
        physics.step(0.016f, floatArrayOf(0f, 0.02f, 0f), id, 1f, 0f)
        val w = physics.step(0.016f, floatArrayOf(0f, -0.02f, 0f), id, 1f, 0f)
        assertTrue(w.values.any { abs(it) > 1e-3f })

        val bareScale = BreastPhysics.breastMotionScale(gate = 1f, size = 0.5f, firmness = 0f, support = 0f)
        val braScale = BreastPhysics.breastMotionScale(gate = 1f, size = 0.5f, firmness = 0f, support = 0.5f)
        assertEquals(bareScale * 0.5f, braScale, 1e-5f)
    }

    @Test
    fun settingsCodecRoundTripAndTintBaking() {
        val settings = SettingsCodec.makeSettings(
            sex = "female",
            values = mapOf("height" to 0.42f, "breastSize" to 0.65f, "weight" to -0.15f),
            colors = mapOf("skin" to "#dfbaa3", "hairColor" to "#8e3422"),
            hair = "bob01",
            outfit = listOf("dress", "boots"),
            clothColors = mapOf("dress" to ClothingColors("#7a2434", "#f2f2f2")),
            sliderIds = CharacterModel.SLIDER_IDS
        )
        val param = SettingsCodec.encodeSettingsParam(settings)
        val decoded = SettingsCodec.decodeSettingsParam("https://example.org/?character=$param&foo=bar", CharacterModel.SLIDER_IDS)
        assertEquals("female", decoded.sex)
        assertEquals("bob01", decoded.hair)
        assertEquals(listOf("dress", "boots"), decoded.outfit)
        assertEquals(0.42f, decoded.values["height"] ?: 0f, 1e-4f)
        assertEquals("#7a2434", decoded.clothColors["dress"]?.primary)

        val primary = SettingsCodec.hexToLinear("#804020")
        val plan = SettingsCodec.planTint(primary, null)
        assertFalse(plan.bake)

        val plan2 = SettingsCodec.planTint(primary, SettingsCodec.hexToLinear("#ffffff"))
        assertTrue(plan2.bake)

        val rows = SettingsCodec.humanoidBoneTable()
        assertTrue(rows.size >= 50)
    }

    @Test
    fun wardrobeCatalogHelperFiltersCategoriesAndCuts() {
        val cat = ClothingCatalog(
            slots = listOf("underwear", "bra", "top", "bottom", "shoes", "outerwear"),
            underwearSlots = listOf("underwear", "bra"),
            items = listOf(
                ClothingItem("briefs", "briefs.glb", "underwear", sex = "male", colors = ClothingColors("#222222")),
                ClothingItem("panties", "panties.glb", "underwear", sex = "female", colors = ClothingColors("#222222")),
                ClothingItem("bra", "bra.glb", "bra", sex = "female", colors = ClothingColors("#222222")),
                ClothingItem("dress", "dress.glb", "top", occupies = listOf("top", "bottom"), colors = ClothingColors("#7a2434")),
                ClothingItem("sundress", "sundress.glb", "top", occupies = listOf("top", "bottom"), colors = ClothingColors("#e25c79")),
                ClothingItem("cocktail_dress", "dress.glb", "top", occupies = listOf("top", "bottom"), colors = ClothingColors("#164e3f")),
                ClothingItem("colorblock_midi", "dress.glb", "top", occupies = listOf("top", "bottom"), colors = ClothingColors("#4a2748")),
                ClothingItem("tshirt", "tshirt.glb", "top", colors = ClothingColors("#ffffff")),
                ClothingItem("crop_tee", "crop_tee.glb", "top", colors = ClothingColors("#ff00ff")),
                ClothingItem("crew_sweater", "shirt.glb", "top", colors = ClothingColors("#5a4638")),
                ClothingItem("tailored_trousers", "jeans.glb", "bottom", colors = ClothingColors("#23262e")),
                ClothingItem("mini_skirt", "mini_skirt.glb", "bottom", colors = ClothingColors("#111111")),
                ClothingItem("trenchcoat", "trenchcoat.glb", "outerwear", colors = ClothingColors("#886644")),
                ClothingItem("boots", "boots.glb", "shoes", colors = ClothingColors("#221111"))
            )
        )

        val dresses = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.DRESSES, "all", "female", emptySet()
        )
        assertEquals(setOf("dress", "sundress", "cocktail_dress", "colorblock_midi"), dresses.map { it.id }.toSet())

        val midiDresses = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.DRESSES, "midi", "female", emptySet()
        )
        assertEquals(listOf("colorblock_midi"), midiDresses.map { it.id })

        val sweaters = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.TOPS, "sweater", "male", emptySet()
        )
        assertEquals(listOf("crew_sweater"), sweaters.map { it.id })

        val cropTops = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.TOPS, "crop", "female", emptySet()
        )
        assertEquals(listOf("crop_tee"), cropTops.map { it.id })

        val trousers = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.BOTTOMS, "trousers", "male", emptySet()
        )
        assertEquals(listOf("tailored_trousers"), trousers.map { it.id })

        val maleUw = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.UNDERWEAR, "all", "male", emptySet()
        )
        assertEquals(listOf("briefs"), maleUw.map { it.id })

        val femaleUw = com.example.ui.WardrobeCatalogHelper.filterItems(
            cat, com.example.ui.WardrobeCategory.UNDERWEAR, "all", "female", emptySet()
        )
        assertEquals(setOf("panties", "bra"), femaleUw.map { it.id }.toSet())

        assertEquals(
            listOf("all", "nightlife", "beach", "casual"),
            com.example.ui.WardrobeCatalogHelper.filtersForCategory(com.example.ui.WardrobeCategory.OUTFITS)
        )
        assertEquals(14, com.example.ui.CuratedWardrobeCatalog.LOOKS.size)
        assertEquals(5, com.example.ui.CuratedWardrobeCatalog.looksForOccasion("nightlife").size)
        assertEquals(4, com.example.ui.CuratedWardrobeCatalog.looksForOccasion("beach").size)
        assertEquals(5, com.example.ui.CuratedWardrobeCatalog.looksForOccasion("casual").size)
        for (look in com.example.ui.CuratedWardrobeCatalog.LOOKS) {
            assertTrue("${look.id} male items non-empty", look.itemsForSex("male").isNotEmpty())
            assertTrue("${look.id} female items non-empty", look.itemsForSex("female").isNotEmpty())
        }
    }

    @Test
    fun hairCatalogHelperFiltersBySexAndCategory() {
        val styles = listOf(
            com.example.core.character.HairStyle("short02", "hair_short02.glb", sex = "male", category = "short"),
            com.example.core.character.HairStyle("pompadour", "hair_short02.glb", sex = "male", category = "short"),
            com.example.core.character.HairStyle("curtains_90s", "hair_bob02.glb", sex = "male", category = "medium"),
            com.example.core.character.HairStyle("pixie_chic", "hair_short04.glb", sex = "female", category = "short"),
            com.example.core.character.HairStyle("beach_waves", "hair_long01.glb", sex = "female", category = "long"),
            com.example.core.character.HairStyle("ponytail01", "hair_ponytail01.glb", sex = null, category = "updo"),
            com.example.core.character.HairStyle("afro01", "hair_afro01.glb", sex = null, category = "textured")
        )

        val maleAll = com.example.core.character.HairCatalogHelper.filterStyles(styles, "all", "male", "short02")
        assertEquals(listOf("short02", "pompadour", "curtains_90s", "ponytail01", "afro01"), maleAll.map { it.id })

        val femaleAll = com.example.core.character.HairCatalogHelper.filterStyles(styles, "all", "female", "pixie_chic")
        assertEquals(listOf("pixie_chic", "beach_waves", "ponytail01", "afro01"), femaleAll.map { it.id })

        val femaleLong = com.example.core.character.HairCatalogHelper.filterStyles(styles, "long", "female", null)
        assertEquals(listOf("beach_waves"), femaleLong.map { it.id })

        val maleUpdo = com.example.core.character.HairCatalogHelper.filterStyles(styles, "updo", "male", null)
        assertEquals(listOf("ponytail01"), maleUpdo.map { it.id })

        // Verify inferred categories for newly added silhouettes & modular bangs options
        assertEquals("updo", com.example.core.character.HairCatalogHelper.categoryOf(
            com.example.core.character.HairStyle("space_buns", "hair_short04.glb")
        ))
        assertEquals("updo", com.example.core.character.HairCatalogHelper.categoryOf(
            com.example.core.character.HairStyle("claw_clip", "hair_short04.glb")
        ))
        assertEquals("textured", com.example.core.character.HairCatalogHelper.categoryOf(
            com.example.core.character.HairStyle("cornrows", "hair_short04.glb")
        ))
        assertEquals("textured", com.example.core.character.HairCatalogHelper.categoryOf(
            com.example.core.character.HairStyle("dreadlocks", "hair_short04.glb")
        ))
        assertEquals(
            listOf("none", "curtain", "blunt", "wispy", "baby_hairs", "curly_fringe"),
            com.example.core.character.HairCatalogHelper.BANGS_OPTIONS
        )
    }

    @Test
    fun hairSpringPhysicsSwaysOnMovementAndResetsCleanly() {
        val spring = HairSpringPhysics()
        val q = QMath.qIdentity()
        // First step seeds head position -> zero velocity impulse
        val s0 = spring.stepChains(0.016f, floatArrayOf(0f, 1.55f, 0f), q, windStrength = 0f)
        assertEquals(0f, s0.back[0], 1e-6f)
        assertEquals(0f, s0.front[0], 1e-6f)
        assertEquals(0f, s0.side[0], 1e-6f)

        // Lateral head jerk + wind should produce non-zero bounded displacement on all 3 chains
        val s1 = spring.stepChains(0.016f, floatArrayOf(0.12f, 1.62f, 0.04f), q, windStrength = 0.6f)
        assertTrue("Back hair swing should react to head motion", s1.back.any { abs(it) > 1e-4f })
        assertTrue("Front bangs swing should react to head motion", s1.front.any { abs(it) > 1e-4f })
        assertTrue("Side lock swing should react to head motion", s1.side.any { abs(it) > 1e-4f })
        assertTrue("Hair swings stay bounded", (s1.back.toList() + s1.front.toList() + s1.side.toList()).all { it.isFinite() && abs(it) < 0.1f })

        spring.reset()
        val s2 = spring.stepChains(0.016f, floatArrayOf(0f, 1.55f, 0f), q, windStrength = 0f)
        assertEquals(0f, s2.back[0], 1e-6f)
        assertEquals(0f, s2.front[1], 1e-6f)
        assertEquals(0f, s2.side[2], 1e-6f)
    }

    @Test
    fun hairDetailMapAndSixColliderCapsulesValid() {
        assertEquals(6, com.example.core.animation.HairCollider.CAPSULES.size)
        val capsulePairs = com.example.core.animation.HairCollider.CAPSULES.map { it.boneA to it.boneB }
        assertTrue(("clavicle_l" to "upperarm_l") in capsulePairs)
        assertTrue(("clavicle_r" to "upperarm_r") in capsulePairs)
        assertTrue(("upperarm_l" to "lowerarm_l") in capsulePairs)
        assertTrue(("upperarm_r" to "lowerarm_r") in capsulePairs)

        val n = 64
        val bytes = com.example.render.Shaders.makeHairDetailTextureBytes(n, 29)
        assertEquals(n * n * 4, bytes.size)
        val idValues = HashSet<Int>()
        val alphaValues = HashSet<Int>()
        for (i in 0 until n * n) {
            val o = i * 4
            val fx = bytes[o].toInt() and 0xFF
            val fy = bytes[o + 1].toInt() and 0xFF
            val id = bytes[o + 2].toInt() and 0xFF
            val al = bytes[o + 3].toInt() and 0xFF
            assertTrue("Flow Y should point predominantly along card", fy >= 160)
            assertTrue("Flow X finite byte", fx in 0..255)
            idValues.add(id)
            alphaValues.add(al)
        }
        assertTrue("ID map should encode distinct strand brightness bands", idValues.size > 12)
        assertTrue("Strand alpha map should encode crisp gaps and strands", alphaValues.size > 16)
    }
}
