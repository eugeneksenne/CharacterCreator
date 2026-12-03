package com.example

import com.example.render.Shaders
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RenderShadersTest {

    @Test
    fun dermalMicroDetailTextureIsDeterministicSeamlessAndBalanced() {
        val n = Shaders.PORE_SIZE
        val bytesA = Shaders.makePoreTextureBytes(n, seed = 11)
        val bytesB = Shaders.makePoreTextureBytes(n, seed = 11)

        assertEquals(n * n * 4, bytesA.size)
        assertArrayEquals("Pore texture must be deterministic", bytesA, bytesB)

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var sumA = 0L
        var minB = 255
        var maxB = 0
        var minA = 255
        var maxA = 0
        var nonNeutralNormals = 0

        val pixels = n * n
        for (i in 0 until pixels) {
            val o = i * 4
            val r = bytesA[o].toInt() and 0xFF
            val g = bytesA[o + 1].toInt() and 0xFF
            val b = bytesA[o + 2].toInt() and 0xFF
            val a = bytesA[o + 3].toInt() and 0xFF
            sumR += r
            sumG += g
            sumB += b
            sumA += a
            if (b < minB) minB = b
            if (b > maxB) maxB = b
            if (a < minA) minA = a
            if (a > maxA) maxA = a
            if (abs(r - 128) > 3 || abs(g - 128) > 3) nonNeutralNormals++
        }

        val meanR = sumR.toDouble() / pixels
        val meanG = sumG.toDouble() / pixels
        val meanB = sumB.toDouble() / pixels
        val meanA = sumA.toDouble() / pixels

        // Normals should be balanced around 127.5 and contain genuine relief
        assertEquals(127.5, meanR, 3.0)
        assertEquals(127.5, meanG, 3.0)
        assertTrue("Expected rich normal relief across skin map", nonNeutralNormals > pixels / 4)

        // Cavity AO (B) should keep ridges bright and darken pores/creases without crushing black
        assertTrue("Expected realistic cavity min ($minB)", minB in 120..240)
        assertEquals(255, maxB)
        assertTrue("Expected balanced cavity mean ($meanB)", meanB in 200.0..254.0)

        // Sebum roughness multiplier (A) should stay centered near neutral 128 with organic spread
        assertTrue("Expected sebum variation range ($minA..$maxA)", maxA - minA >= 40)
        assertTrue("Expected sebum mean near neutral ($meanA)", meanA in 105.0..150.0)

        // Check periodic wrapping continuity along horizontal and vertical borders
        var edgeDiffSum = 0.0
        for (k in 0 until n) {
            val leftB = bytesA[(k * n) * 4 + 2].toInt() and 0xFF
            val rightB = bytesA[(k * n + (n - 1)) * 4 + 2].toInt() and 0xFF
            val topB = bytesA[k * 4 + 2].toInt() and 0xFF
            val botB = bytesA[((n - 1) * n + k) * 4 + 2].toInt() and 0xFF
            edgeDiffSum += abs(leftB - rightB) + abs(topB - botB)
        }
        val avgEdgeStep = edgeDiffSum / (2.0 * n)
        assertTrue("Expected seamless periodic tile borders (avgEdgeStep=$avgEdgeStep)", avgEdgeStep < 8.0)
    }

    @Test
    fun fragmentShaderIncludesRealisticSkinPipelineAndEs3Header() {
        val vs = Shaders.CHARACTER_VERTEX_SHADER
        val fs = Shaders.CHARACTER_FRAGMENT_SHADER
        assertTrue(vs.startsWith("#version 300 es"))
        assertTrue(fs.startsWith("#version 300 es"))
        assertTrue(fs.contains("evalStudioEnv"))
        assertTrue(fs.contains("evalGgxSpec"))
        assertTrue(fs.contains("scatterTint"))
        assertTrue(fs.contains("poreCavity"))
        assertTrue(fs.contains("poreRoughMult"))
        assertTrue(fs.contains("vellusTint"))
        assertTrue("Pore relief should stay natural", Shaders.PORE_STRENGTH in 0.20f..0.35f)
        val powCalls = Regex("""pow\s*\(([^,]+),""").findAll(fs).map { it.groupValues[1].trim() }.toList()
        assertTrue(powCalls.isNotEmpty())
        for (base in powCalls) {
            assertTrue("Unsafe pow base without max(..., eps): $base", base.startsWith("max("))
        }
    }
}
