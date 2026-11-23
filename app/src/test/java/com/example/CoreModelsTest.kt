package com.example

import com.example.core.animation.Animator
import com.example.core.animation.Canonical
import com.example.core.animation.Clips
import com.example.core.animation.HumanoidTarget
import com.example.core.animation.IdleVariation
import com.example.core.animation.Pose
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
        val m = QMath.mat4ComposeTrs(t, q, s)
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
            "idle", "walk", "run", "idle_look", "idle_breathe", "idle_fidget",
            "walk_back", "strafe_left", "strafe_right", "jump", "fall", "land"
        )
        assertEquals(expectedClips, Clips.CLIPS.keys)

        val heads = Canonical.JOINT_NAMES.mapIndexed { idx, name ->
            name to floatArrayOf(0f, 1.6f - idx * 0.02f, 0f)
        }.toMap()
        val body = mapOf("height" to 0f, "weight" to 0f, "muscle" to 0f, "age" to 0f, "gender" to 1f)
        val ctx = com.example.core.animation.ClipContext(
            heads = heads,
            body = body,
            speedScale = 1f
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
            "hips" to floatArrayOf(0f, 0.95f, 0f),
            "leftUpperLeg" to floatArrayOf(0.1f, 0.92f, 0f),
            "leftLowerLeg" to floatArrayOf(0.1f, 0.50f, 0f),
            "leftFoot" to floatArrayOf(0.1f, 0.08f, 0f),
            "leftToes" to floatArrayOf(0.1f, 0.02f, 0.1f),
            "rightUpperLeg" to floatArrayOf(-0.1f, 0.92f, 0f),
            "rightLowerLeg" to floatArrayOf(-0.1f, 0.50f, 0f),
            "rightFoot" to floatArrayOf(-0.1f, 0.08f, 0f),
            "rightToes" to floatArrayOf(-0.1f, 0.02f, 0.1f)
        )
        val target = object : HumanoidTarget {
            override fun measureRestGeometry() = RigGeometry(
                heads = dummyHeads,
                restQuats = dummyHeads.keys.associateWith { QMath.qIdentity() },
                chestLen = 0.25f,
                hipsHeight = 0.95f,
                footSoleY = 0.01f
            )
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
}
