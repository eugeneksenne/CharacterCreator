package com.example

import com.example.core.animation.Clips
import com.example.core.character.TattooCatalog
import com.example.core.character.TattooMotif
import com.example.core.character.TattooSelection
import com.example.core.character.TattooZone
import com.example.render.Shaders
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FabricWeaveAndTattooTest {

    @Test
    fun fabricWeaveTextureIsDeterministicRichAndSeamless() {
        val n = Shaders.WEAVE_TEX_SIZE
        val bytesA = Shaders.makeFabricWeaveTextureBytes(n, seed = 47)
        val bytesB = Shaders.makeFabricWeaveTextureBytes(n, seed = 47)

        assertEquals(n * n * 4, bytesA.size)
        assertArrayEquals("Fabric weave texture must be deterministic", bytesA, bytesB)

        val minVal = IntArray(4) { 255 }
        val maxVal = IntArray(4) { 0 }
        val pixels = n * n
        for (i in 0 until pixels) {
            val o = i * 4
            for (c in 0 until 4) {
                val v = bytesA[o + c].toInt() and 0xFF
                if (v < minVal[c]) minVal[c] = v
                if (v > maxVal[c]) maxVal[c] = v
            }
        }

        val channelNames = listOf("twill(R)", "basket(G)", "knit(B)", "leather(A)")
        for (c in 0 until 4) {
            val spread = maxVal[c] - minVal[c]
            assertTrue(
                "Expected rich dynamic range on ${channelNames[c]}, got ${minVal[c]}..${maxVal[c]}",
                spread >= 80
            )
        }

        // Compare periodic border wrap step against interior neighbor step so high-frequency
        // periodic weaves verify seamless tiling without false failures from weave frequency.
        for (c in 0 until 4) {
            var edgeStepSum = 0.0
            var interiorStepSum = 0.0
            for (k in 0 until n) {
                val left = bytesA[(k * n) * 4 + c].toInt() and 0xFF
                val right = bytesA[(k * n + (n - 1)) * 4 + c].toInt() and 0xFF
                val nextLeft = bytesA[(k * n + 1) * 4 + c].toInt() and 0xFF
                val top = bytesA[k * 4 + c].toInt() and 0xFF
                val bot = bytesA[((n - 1) * n + k) * 4 + c].toInt() and 0xFF
                val nextTop = bytesA[(n + k) * 4 + c].toInt() and 0xFF

                edgeStepSum += abs(left - right) + abs(top - bot)
                interiorStepSum += abs(left - nextLeft) + abs(top - nextTop)
            }
            val avgEdge = edgeStepSum / (2.0 * n)
            val avgInterior = interiorStepSum / (2.0 * n)
            assertTrue(
                "Expected seamless borders on ${channelNames[c]} (edge=$avgEdge, interior=$avgInterior)",
                avgEdge <= avgInterior * 1.45 + 2.0
            )
        }
    }

    @Test
    fun fabricWeaveIdMappingCoversAllFabricFamilies() {
        assertEquals(0, Shaders.fabricWeaveIdFor("cotton_jersey"))
        assertEquals(1, Shaders.fabricWeaveIdFor("denim"))
        assertEquals(2, Shaders.fabricWeaveIdFor("wool_coat"))
        assertEquals(2, Shaders.fabricWeaveIdFor("knit"))
        assertEquals(2, Shaders.fabricWeaveIdFor("velvet"))
        assertEquals(2, Shaders.fabricWeaveIdFor("fleece"))
        assertEquals(3, Shaders.fabricWeaveIdFor("leather"))
        assertEquals(4, Shaders.fabricWeaveIdFor("linen"))
        assertEquals(5, Shaders.fabricWeaveIdFor("satin"))
        assertEquals(5, Shaders.fabricWeaveIdFor("silk_chiffon"))
        assertEquals(6, Shaders.fabricWeaveIdFor("corduroy"))
        assertEquals(7, Shaders.fabricWeaveIdFor("mesh"))

        // Fallback inference from clothingId
        assertEquals(1, Shaders.fabricWeaveIdFor(null, "slim_jeans"))
        assertEquals(3, Shaders.fabricWeaveIdFor(null, "biker_leather_jacket"))
        assertEquals(2, Shaders.fabricWeaveIdFor(null, "merino_sweater"))
        assertEquals(4, Shaders.fabricWeaveIdFor(null, "chino_shorts"))
        assertEquals(5, Shaders.fabricWeaveIdFor(null, "satin_slip_dress"))
        assertEquals(6, Shaders.fabricWeaveIdFor(null, "wide_cord_trouser"))
        assertEquals(7, Shaders.fabricWeaveIdFor(null, "athletic_mesh_top"))
        assertEquals(0, Shaders.fabricWeaveIdFor(null, "basic_tee"))
    }

    @Test
    fun fragmentShaderIncludesWeaveAndTattooPipelineWithSafePow() {
        val fs = Shaders.CHARACTER_FRAGMENT_SHADER
        assertTrue(fs.contains("evalBodyTattooInk"))
        assertTrue(fs.contains("uWeaveTex"))
        assertTrue(fs.contains("uFabricWeaveKind"))
        assertTrue(fs.contains("uTattooZoneMask"))
        assertTrue(fs.contains("uTattooMotifPack"))
        assertTrue(fs.contains("uBodyMetrics"))

        val powCalls = Regex("""pow\s*\(([^,]+),""").findAll(fs).map { it.groupValues[1].trim() }.toList()
        assertTrue(powCalls.isNotEmpty())
        for (base in powCalls) {
            assertTrue("Unsafe pow base without max(..., eps): $base", base.startsWith("max("))
        }
    }

    @Test
    fun tattooCatalogPacksAllEightZonesWithoutCollisionAndRoundTripsJson() {
        val motifs = TattooMotif.entries
        val selections = TattooZone.entries.mapIndexed { idx, zone ->
            TattooSelection(
                zone = zone,
                motif = motifs[idx % motifs.size],
                inkHex = TattooCatalog.INKS[idx % TattooCatalog.INKS.size].hex,
                opacity = 0.6f + (idx % 4) * 0.1f,
                scale = 0.8f + (idx % 5) * 0.15f
            )
        }

        val mask = TattooCatalog.zoneMaskOf(selections)
        assertEquals(0xFF, mask)

        val packed = TattooCatalog.packMotifs(selections)
        for (sel in selections) {
            val unpackedShaderId = (packed ushr (sel.zone.bitIndex * 3)) and 0x7
            assertEquals(
                "Zone ${sel.zone} motif collided during packing",
                sel.motif.shaderId,
                unpackedShaderId
            )
        }

        val state = TattooCatalog.toShaderState(selections)
        assertEquals(mask, state.zoneMask)
        assertEquals(packed, state.motifPack)
        assertEquals(selections.last().inkHex, state.inkHex)
        assertTrue(state.opacity in 0.15f..1.0f)
        assertTrue(state.scale in 0.55f..1.65f)

        val emptyState = TattooCatalog.toShaderState(emptyList())
        assertEquals(0, emptyState.zoneMask)
        assertEquals(0, emptyState.motifPack)

        val json = Json { ignoreUnknownKeys = true }
        val encoded = json.encodeToString(selections)
        val decoded = json.decodeFromString<List<TattooSelection>>(encoded)
        assertEquals(selections, decoded)
    }

    @Test
    fun fashionPosesAreAllRegisteredAndValid() {
        assertEquals(6, Clips.FASHION_POSES.size)
        for (key in Clips.FASHION_POSES) {
            val clip = Clips.CLIPS[key]
            assertTrue("Fashion pose '$key' missing from Clips.CLIPS", clip != null)
            assertTrue("Fashion pose '$key' must loop", clip!!.loop)
            assertTrue("Fashion pose '$key' duration must be positive", clip.duration > 0f)
        }
    }
}
