package com.example.render

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object Shaders {
    const val PORE_SIZE = 512
    const val PORE_REPEAT = 40f
    const val PORE_STRENGTH = 0.28f

    const val HAIR_TEX_SIZE = 512
    const val WEAVE_TEX_SIZE = 256

    @Volatile
    var cachedPoreBytes: ByteArray? = null
        private set

    @Volatile
    private var poreWarmStarted = false

    @Volatile
    var cachedHairBytes: ByteArray? = null
        private set

    @Volatile
    private var hairWarmStarted = false

    @Volatile
    var cachedWeaveBytes: ByteArray? = null
        private set

    @Volatile
    private var weaveWarmStarted = false

    fun warmPoreTextureAsync() {
        if (cachedPoreBytes != null || poreWarmStarted) return
        synchronized(this) {
            if (cachedPoreBytes != null || poreWarmStarted) return
            poreWarmStarted = true
        }
        val t = Thread {
            cachedPoreBytes = makePoreTextureBytes(PORE_SIZE, 11)
        }
        t.name = "pore-tex-gen"
        t.isDaemon = true
        t.start()
    }

    fun warmHairTextureAsync() {
        if (cachedHairBytes != null || hairWarmStarted) return
        synchronized(this) {
            if (cachedHairBytes != null || hairWarmStarted) return
            hairWarmStarted = true
        }
        val t = Thread {
            cachedHairBytes = makeHairDetailTextureBytes(HAIR_TEX_SIZE, 29)
        }
        t.name = "hair-tex-gen"
        t.isDaemon = true
        t.start()
    }

    fun warmFabricWeaveAsync() {
        if (cachedWeaveBytes != null || weaveWarmStarted) return
        synchronized(this) {
            if (cachedWeaveBytes != null || weaveWarmStarted) return
            weaveWarmStarted = true
        }
        val t = Thread {
            cachedWeaveBytes = makeFabricWeaveTextureBytes(WEAVE_TEX_SIZE, 47)
        }
        t.name = "weave-tex-gen"
        t.isDaemon = true
        t.start()
    }

    /**
     * Maps garment physics preset / material id to GPU weave shader kind:
     * 0=plain cotton, 1=denim twill, 2=ribbed knit/wool, 3=leather grain,
     * 4=linen slub, 5=satin/silk, 6=corduroy, 7=mesh.
     */
    fun fabricWeaveIdFor(presetOrMaterial: String?, clothingId: String? = null): Int {
        val key = presetOrMaterial?.lowercase().orEmpty()
        return when {
            key == "denim" -> 1
            key in setOf("wool_coat", "wool", "knit", "fleece", "velvet") -> 2
            key == "leather" -> 3
            key == "linen" -> 4
            key in setOf("satin", "silk_chiffon", "silk", "chiffon") -> 5
            key == "corduroy" -> 6
            key == "mesh" -> 7
            key in setOf("cotton_jersey", "cotton") -> 0
            else -> {
                val id = clothingId?.lowercase().orEmpty()
                when {
                    id.contains("jean") || id.contains("denim") -> 1
                    id.contains("leather") || id.contains("bomber") || id.contains("boot") -> 3
                    id.contains("sweater") || id.contains("hoodie") || id.contains("coat") || id.contains("blazer") -> 2
                    id.contains("linen") || id.contains("chino") || id.contains("oxford") || id.contains("cargo") -> 4
                    id.contains("satin") || id.contains("silk") || id.contains("slip") || id.contains("cocktail") || id.contains("sundress") -> 5
                    id.contains("cord") -> 6
                    id.contains("mesh") -> 7
                    else -> 0
                }
            }
        }
    }

    /**
     * Deterministic seamless tileable RGBA8 multi-fabric height/grain map:
     * - R: 3/1 diagonal twill weave (denim, corduroy, satin micro-twill)
     * - G: orthogonal basket/slub cross-weave (cotton jersey, linen, mesh)
     * - B: vertical ribbed knit wales (wool, sweaters, fleece, corduroy)
     * - A: organic pebble grain cells (leather, suede)
     */
    fun makeFabricWeaveTextureBytes(n: Int = WEAVE_TEX_SIZE, seed: Int = 47): ByteArray {
        fun hash2(ix: Int, iy: Int, period: Int, salt: Int): Float {
            val wx = ((ix % period) + period) % period
            val wy = ((iy % period) + period) % period
            var h = wx * 374761393 + wy * 668265263 + salt * 1442695041 + seed * 1597334677
            h = (h xor (h ushr 13)) * 1274126177
            val u = (h xor (h ushr 16)).toUInt().toDouble()
            return (u / 4294967296.0).toFloat()
        }

        fun valueNoise(u: Float, v: Float, period: Int, salt: Int): Float {
            val fx = u * period
            val fy = v * period
            val x0 = floor(fx.toDouble()).toInt()
            val y0 = floor(fy.toDouble()).toInt()
            val tx = fx - x0
            val ty = fy - y0
            val sx = tx * tx * (3f - 2f * tx)
            val sy = ty * ty * (3f - 2f * ty)
            val v00 = hash2(x0, y0, period, salt)
            val v10 = hash2(x0 + 1, y0, period, salt)
            val v01 = hash2(x0, y0 + 1, period, salt)
            val v11 = hash2(x0 + 1, y0 + 1, period, salt)
            val a0 = v00 + (v10 - v00) * sx
            val a1 = v01 + (v11 - v01) * sx
            return a0 + (a1 - a0) * sy
        }

        fun worleyPebble(u: Float, v: Float, cells: Int, salt: Int): Float {
            val fx = u * cells
            val fy = v * cells
            val cx = floor(fx.toDouble()).toInt()
            val cy = floor(fy.toDouble()).toInt()
            var d1 = 9f
            var d2 = 9f
            for (dy in -1..1) {
                for (dx in -1..1) {
                    val jx = hash2(cx + dx, cy + dy, cells, salt) * 0.78f + 0.11f
                    val jy = hash2(cx + dx, cy + dy, cells, salt + 17) * 0.78f + 0.11f
                    val px = (cx + dx) + jx - fx
                    val py = (cy + dy) + jy - fy
                    val d = sqrt((px * px + py * py).toDouble()).toFloat()
                    if (d < d1) {
                        d2 = d1
                        d1 = d
                    } else if (d < d2) {
                        d2 = d
                    }
                }
            }
            val ridge = ((d2 - d1) * 1.45f).coerceIn(0f, 1f)
            return ridge * ridge * (3f - 2f * ridge)
        }

        val data = ByteArray(n * n * 4)
        val invN = 1f / n.toFloat()
        val twoPi = (2.0 * PI).toFloat()

        for (y in 0 until n) {
            val v = y * invN
            for (x in 0 until n) {
                val u = x * invN
                // R: Crisp 3/1 diagonal twill ridge + subtle cross yarn (denim)
                val twillPhase = (u * 24f + v * 24f) * twoPi
                val warpCross = sin(u * 48f * twoPi) * 0.25f + cos(v * 24f * twoPi) * 0.2f
                val twillGrain = (valueNoise(u, v, 16, 1) - 0.5f) * 0.22f
                val twill = (0.52f + 0.34f * sin(twillPhase) + 0.14f * warpCross + twillGrain).coerceIn(0f, 1f)

                // G: Orthogonal plain/linen cross-weave with natural slub thickness variation
                val slubX = valueNoise(u, v, 8, 23) * 0.25f
                val slubY = valueNoise(u, v, 12, 37) * 0.25f
                val wx = 0.5f + 0.5f * cos(u * 32f * twoPi)
                val wy = 0.5f + 0.5f * cos(v * 32f * twoPi)
                val checker = 0.5f + 0.5f * sin(u * 16f * twoPi) * sin(v * 16f * twoPi)
                val overUnder = wx * checker + wy * (1f - checker)
                val basket = (0.28f + 0.54f * overUnder + (slubX + slubY - 0.25f) * 0.48f).coerceIn(0f, 1f)

                // B: Vertical ribbed knit / interlocking V-stitches (wool, knit, sweater)
                val ribPhase = u * 16f * twoPi
                val ribCol = 0.5f + 0.5f * cos(ribPhase)
                val vStitch = sin((v * 24f + abs(sin(u * 16f * PI.toFloat())) * 0.85f) * twoPi)
                val fuzz = (valueNoise(u, v, 32, 53) - 0.5f) * 0.18f
                val knit = (0.22f + 0.58f * ribCol + 0.16f * vStitch + fuzz).coerceIn(0f, 1f)

                // A: Organic leather pebble grain (Worley cells + subtle crease)
                val pebble = worleyPebble(u, v, 14, 71)
                val crease = valueNoise(u, v, 6, 89)
                val leather = (pebble * 0.78f + crease * 0.22f).coerceIn(0f, 1f)

                val o = (y * n + x) * 4
                data[o] = (twill * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 1] = (basket * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 2] = (knit * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 3] = (leather * 255f).roundToInt().coerceIn(0, 255).toByte()
            }
        }
        return data
    }

    /**
     * Deterministic tileable procedural CC4 Smart Hair detail map (RGBA8):
     * - R, G: Tangent-space Direction / Flow Map (curved strand tangent vector encoded 0.5 + 0.5*dir)
     * - B: Strand ID Map (0.0..1.0 per-strand brightness variation to break up color & specular)
     * - A: High-frequency Strand Alpha Mask with natural clump gaps and feathered tip taper
     */
    fun makeHairDetailTextureBytes(n: Int = HAIR_TEX_SIZE, seed: Int = 29): ByteArray {
        fun hash1(i: Int, salt: Int): Float {
            var h = i * 374761393 + salt * 668265263 + seed * 1442695041
            h = (h xor (h ushr 13)) * 1274126177
            val u = (h xor (h ushr 16)).toUInt().toDouble()
            return (u / 4294967296.0).toFloat()
        }

        val data = ByteArray(n * n * 4)
        val invN = 1f / n.toFloat()
        val numStrands = 72
        val strandFreq = numStrands.toFloat()

        for (y in 0 until n) {
            val v = y * invN
            val tipFade = if (v > 0.68f) {
                val ft = ((v - 0.68f) / 0.32f).coerceIn(0f, 1f)
                1f - ft * ft * (3f - 2f * ft)
            } else {
                1f
            }
            for (x in 0 until n) {
                val u = x * invN
                // Gentle organic wave along the hair card length
                val wavePhase = v * (2f * PI.toFloat() * 1.5f) + sin(u * PI.toFloat() * 4f) * 0.45f
                val dUdv = cos(wavePhase) * 0.14f + (hash1((u * 12f).toInt(), 7) - 0.5f) * 0.06f
                val uWarped = (u + sin(wavePhase) * 0.018f).coerceIn(0f, 0.9999f)

                val sPos = uWarped * strandFreq
                val sIdx = floor(sPos.toDouble()).toInt()
                val sFrac = sPos - sIdx

                val idBase = hash1(sIdx, 101)
                val fineShift = hash1(sIdx * 3 + if (sFrac > 0.5f) 1 else 0, 211)
                val idVal = (idBase * 0.72f + fineShift * 0.28f).coerceIn(0.05f, 0.98f)

                // Individual strand cross-section profile (0.0 at gap, 1.0 on strand core)
                val strandProfile = sin(sFrac * PI.toFloat()).let { s ->
                    (s * s).coerceIn(0f, 1f)
                }
                val strandLength = 0.58f + 0.42f * hash1(sIdx, 307)
                val tipReach = if (v > strandLength) {
                    val over = ((v - strandLength) / 0.16f).coerceIn(0f, 1f)
                    1f - over
                } else {
                    1f
                }

                // Lateral card feathering at U=0 and U=1 edges so polygon strips blend cleanly
                val cardEdge = sin(u * PI.toFloat()).coerceIn(0f, 1f)
                val edgePower = if (cardEdge < 0.02f) 0f else sqrt(cardEdge.toDouble()).toFloat()
                val coreClump = 0.48f + 0.52f * strandProfile
                val alpha = (edgePower * coreClump * tipReach * (0.35f + 0.65f * tipFade)).coerceIn(0f, 1f)

                // Normalize tangent flow vector (flowX along U, flowY along V strand axis)
                val fx = dUdv
                val fy = 1.0f
                val fl = sqrt((fx * fx + fy * fy).toDouble()).toFloat().coerceAtLeast(1e-4f)
                val nFx = (fx / fl) * 0.5f + 0.5f
                val nFy = (fy / fl) * 0.5f + 0.5f

                val o = (y * n + x) * 4
                data[o] = (nFx * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 1] = (nFy * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 2] = (idVal * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 3] = (alpha * 255f).roundToInt().coerceIn(0, 255).toByte()
            }
        }
        return data
    }

    /**
     * Deterministic tileable procedural skin micro-detail map (RGBA8):
     * - R, G: tangent-space dermal sulci + multi-scale pore normal delta (0.5 neutral)
     * - B: micro-cavity ambient occlusion (1.0 on skin ridges, darker inside pores/creases)
     * - A: micro-roughness / sebum variation (128 = 1.0x nominal roughness)
     */
    fun makePoreTextureBytes(n: Int = PORE_SIZE, seed: Int = 11): ByteArray {
        var a = seed
        fun rnd(): Float {
            a = (a + 0x6D2B79F5)
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            val u = (t xor (t ushr 14)).toUInt().toDouble()
            return (u / 4294967296.0).toFloat()
        }

        fun hash2(ix: Int, iy: Int, period: Int, salt: Int): Float {
            val wx = ((ix % period) + period) % period
            val wy = ((iy % period) + period) % period
            var h = wx * 374761393 + wy * 668265263 + salt * 1442695041 + seed * 1597334677
            h = (h xor (h ushr 13)) * 1274126177
            val u = (h xor (h ushr 16)).toUInt().toDouble()
            return (u / 4294967296.0).toFloat()
        }

        fun smoothValueNoise(u: Float, v: Float, period: Int, salt: Int): Float {
            val fx = u * period
            val fy = v * period
            val x0 = floor(fx.toDouble()).toInt()
            val y0 = floor(fy.toDouble()).toInt()
            val tx = fx - x0
            val ty = fy - y0
            val sx = tx * tx * (3f - 2f * tx)
            val sy = ty * ty * (3f - 2f * ty)
            val v00 = hash2(x0, y0, period, salt)
            val v10 = hash2(x0 + 1, y0, period, salt)
            val v01 = hash2(x0, y0 + 1, period, salt)
            val v11 = hash2(x0 + 1, y0 + 1, period, salt)
            val a0 = v00 + (v10 - v00) * sx
            val a1 = v01 + (v11 - v01) * sx
            return a0 + (a1 - a0) * sy
        }

        fun wrap(i: Int): Int = ((i % n) + n) % n

        val size = n * n
        val h = FloatArray(size)
        val sebum = FloatArray(size)

        // 1. Tileable Voronoi dermal sulci (skin micro-cell crease network) + smooth organic undulation
        val grid = 22
        val cellPtsX = FloatArray(grid * grid)
        val cellPtsY = FloatArray(grid * grid)
        for (cy in 0 until grid) {
            for (cx in 0 until grid) {
                val idx = cy * grid + cx
                cellPtsX[idx] = cx + 0.18f + 0.64f * hash2(cx, cy, grid, 31)
                cellPtsY[idx] = cy + 0.18f + 0.64f * hash2(cx, cy, grid, 97)
            }
        }

        val invN = 1f / n.toFloat()
        for (y in 0 until n) {
            val v = y * invN
            for (x in 0 until n) {
                val u = x * invN
                // Domain warp for natural organic dermal tension lines
                val warpU = u + (smoothValueNoise(u, v, 8, 5) - 0.5f) * 0.035f
                val warpV = v + (smoothValueNoise(u, v, 8, 13) - 0.5f) * 0.035f
                val gx = ((warpU % 1f) + 1f) % 1f * grid
                val gy = ((warpV % 1f) + 1f) % 1f * grid
                val ix = floor(gx.toDouble()).toInt()
                val iy = floor(gy.toDouble()).toInt()

                var d1 = 1e9f
                var d2 = 1e9f
                for (oy in -1..1) {
                    val wy = ((iy + oy) % grid + grid) % grid
                    val offY = (iy + oy - wy).toFloat()
                    for (ox in -1..1) {
                        val wx = ((ix + ox) % grid + grid) % grid
                        val offX = (ix + ox - wx).toFloat()
                        val cIdx = wy * grid + wx
                        val px = cellPtsX[cIdx] + offX - gx
                        val py = cellPtsY[cIdx] + offY - gy
                        val d2sq = px * px + py * py
                        if (d2sq < d1) {
                            d2 = d1
                            d1 = d2sq
                        } else if (d2sq < d2) {
                            d2 = d2sq
                        }
                    }
                }
                val edgeDist = kotlin.math.sqrt(d2.toDouble()).toFloat() - kotlin.math.sqrt(d1.toDouble()).toFloat()
                // Smooth V-trough crease between micro-cells
                val t = (edgeDist / 0.17f).coerceIn(0f, 1f)
                val crease = t * t * (3f - 2f * t)
                val undul = (smoothValueNoise(u, v, 14, 41) - 0.5f) * 0.16f +
                    (smoothValueNoise(u, v, 28, 73) - 0.5f) * 0.08f
                val idx = y * n + x
                h[idx] = (crease - 0.72f) * 0.36f + undul
                sebum[idx] = smoothValueNoise(u, v, 10, 109) * 0.65f +
                    smoothValueNoise(u, v, 24, 151) * 0.35f
            }
        }

        // 2. Multi-scale soft-rimmed sebaceous/follicle pores (elliptical, smooth profile)
        val count = (size * 0.017f).toInt().coerceAtLeast(16)
        for (p in 0 until count) {
            val cx = rnd() * n
            val cy = rnd() * n
            val isMacro = rnd() < 0.22f
            val baseS = if (isMacro) (1.25f + rnd() * 0.95f) else (0.72f + rnd() * 0.65f)
            val sx = baseS * (0.86f + rnd() * 0.28f)
            val sy = baseS * (0.86f + rnd() * 0.28f)
            val d = if (isMacro) (0.52f + rnd() * 0.36f) else (0.28f + rnd() * 0.32f)
            val r = ceil((maxOf(sx, sy) * 3.0f).toDouble()).toInt()
            val fcX = floor(cx.toDouble()).toInt()
            val fcY = floor(cy.toDouble()).toInt()
            val inv2Sx2 = 1f / (2f * sx * sx)
            val inv2Sy2 = 1f / (2f * sy * sy)
            val invRim2 = 1f / (2f * baseS * baseS * 2.4f)
            for (dyCell in -r..r) {
                val py = wrap(fcY + dyCell) * n
                val dy = fcY + dyCell - cy
                val dy2 = dy * dy
                for (dxCell in -r..r) {
                    val dx = fcX + dxCell - cx
                    val norm2 = dx * dx * inv2Sx2 + dy2 * inv2Sy2
                    val rim = exp((-(dx * dx + dy2) * invRim2).toDouble()).toFloat() * 0.14f
                    val pit = exp((-norm2).toDouble()).toFloat()
                    val idx = py + wrap(fcX + dxCell)
                    h[idx] += d * (rim - pit)
                }
            }
        }

        // 3. Sobel 3x3 gradient for smooth, aliasing-free normals + cavity AO + sebum roughness
        val data = ByteArray(size * 4)
        for (y in 0 until n) {
            val ym = wrap(y - 1) * n
            val y0 = y * n
            val yp = wrap(y + 1) * n
            for (x in 0 until n) {
                val xm = wrap(x - 1)
                val xp = wrap(x + 1)
                val gx = (h[ym + xp] + 2f * h[y0 + xp] + h[yp + xp]) -
                    (h[ym + xm] + 2f * h[y0 + xm] + h[yp + xm])
                val gy = (h[yp + xm] + 2f * h[yp + x] + h[yp + xp]) -
                    (h[ym + xm] + 2f * h[ym + x] + h[ym + xp])

                val hv = h[y0 + x]
                val cavity = (1.0f + minOf(hv, 0f) * 0.62f).coerceIn(0.50f, 1.0f)
                // Creases & pores are slightly more matte; raised dermal cells catch gentle lipid sheen
                val roughBias = (-hv * 0.22f).coerceIn(-0.14f, 0.20f)
                val roughNorm = (0.5f + (0.5f - sebum[y0 + x]) * 0.36f + roughBias).coerceIn(0.05f, 0.95f)

                val o = (y0 + x) * 4
                data[o] = ((-gx * 0.28f).coerceIn(-1f, 1f) * 127.5f + 127.5f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 1] = ((-gy * 0.28f).coerceIn(-1f, 1f) * 127.5f + 127.5f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 2] = (cavity * 255f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 3] = (roughNorm * 255f).roundToInt().coerceIn(0, 255).toByte()
            }
        }
        return data
    }

    val CHARACTER_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aJoints;
layout(location = 4) in vec4 aWeights;
layout(location = 5) in float aCcHair;
layout(location = 6) in float aCcEdge;
layout(location = 7) in vec4 aColor;

uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProj;
uniform int uIsSkinned;
uniform highp sampler2D uBoneTex;

uniform int uIsHair;
uniform float uHairCollide;
uniform float uHairCollideFrom;
uniform float uHairCollideTo;
uniform vec3 uCapA[6];
uniform vec3 uCapB[6];
uniform float uCapR[6];
uniform vec3 uHairSwing;
uniform vec3 uHairSwingFront;
uniform vec3 uHairSwingSide;
uniform float uTime;
uniform float uWindStrength;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vViewPos;
out vec2 vUv;
out float vCcLen;
out float vCcEdge;
out vec3 vLocalPos;
out vec4 vColor;

mat4 fetchBoneMat(int idx) {
    return mat4(
        texelFetch(uBoneTex, ivec2(0, idx), 0),
        texelFetch(uBoneTex, ivec2(1, idx), 0),
        texelFetch(uBoneTex, ivec2(2, idx), 0),
        texelFetch(uBoneTex, ivec2(3, idx), 0)
    );
}

void main() {
    vec3 transformed = aPosition;
    vec3 normLocal = aNormal;

    if (uIsHair == 1) {
        // Green vertex color channel encodes physics pinning (0.0 locked root -> 1.0 free tip)
        float pinW = (aColor.b < 0.08) ? 0.0 : max(aColor.g, smoothstep(0.06, 0.95, aCcHair));

        // 3-chain spring displacement (back/ponytail, front/bangs, side locks)
        float frontMask = smoothstep(-0.01, 0.075, aPosition.z);
        float sideMask = smoothstep(0.032, 0.088, abs(aPosition.x)) * (1.0 - smoothstep(-0.08, -0.01, aPosition.z));
        vec3 chainSwing = mix(mix(uHairSwing, uHairSwingSide, sideMask), uHairSwingFront, frontMask);
        transformed += chainSwing * pinW;

        // Zero-CPU vertex-shader micro-sway masked by Green vertex color (tip weight)
        float swayAmp = (0.0018 + 0.0042 * clamp(uWindStrength, 0.0, 1.5)) * pinW;
        float swayPhase = uTime * 2.15 + aPosition.x * 26.0 + aPosition.z * 21.0 + aColor.b * 4.5;
        transformed.x += sin(swayPhase) * swayAmp;
        transformed.z += cos(swayPhase * 0.83 + 1.1) * swayAmp * 0.85;
        transformed.y -= abs(sin(swayPhase * 0.5)) * swayAmp * 0.22;

        // 6-capsule anatomical collision (head, neck/chest, collarbones, upper arms)
        if (uHairCollide > 0.5) {
            float w = uHairCollide * smoothstep(uHairCollideFrom, uHairCollideTo, max(aCcHair, aColor.g * 0.5));
            if (w > 0.0) {
                for (int i = 0; i < 6; i++) {
                    if (uCapR[i] > 1e-4) {
                        vec3 ab = uCapB[i] - uCapA[i];
                        float ab2 = max(dot(ab, ab), 1e-8);
                        float h = clamp(dot(transformed - uCapA[i], ab) / ab2, 0.0, 1.0);
                        vec3 d = transformed - (uCapA[i] + ab * h);
                        float l = length(d);
                        if (l < uCapR[i] && l > 1e-5) {
                            transformed += (d / l) * (uCapR[i] - l) * w;
                        }
                    }
                }
            }
        }
    }

    vec4 worldPos;
    vec3 worldN;
    if (uIsSkinned == 1) {
        mat4 skinMat =
            fetchBoneMat(int(aJoints.x + 0.5)) * aWeights.x +
            fetchBoneMat(int(aJoints.y + 0.5)) * aWeights.y +
            fetchBoneMat(int(aJoints.z + 0.5)) * aWeights.z +
            fetchBoneMat(int(aJoints.w + 0.5)) * aWeights.w;
        mat4 modelSkin = uModel * skinMat;
        worldPos = modelSkin * vec4(transformed, 1.0);
        worldN = normalize(mat3(modelSkin) * normLocal);
    } else {
        worldPos = uModel * vec4(transformed, 1.0);
        worldN = normalize(mat3(uModel) * normLocal);
    }

    vec4 viewPos = uView * worldPos;
    gl_Position = uProj * viewPos;

    vWorldPos = worldPos.xyz;
    vWorldNormal = worldN;
    vViewPos = -viewPos.xyz;
    vUv = aUv;
    vCcLen = aCcHair;
    vCcEdge = aCcEdge;
    vLocalPos = transformed;
    vColor = aColor;
}
""".trimIndent()

    val CHARACTER_FRAGMENT_SHADER = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vViewPos;
in vec2 vUv;
in float vCcLen;
in float vCcEdge;
in vec3 vLocalPos;
in vec4 vColor;

uniform mat4 uView;
uniform vec3 uCamPos;
uniform vec4 uBaseColor;
uniform vec3 uSecondaryColor;
uniform float uRoughness;
uniform float uMetalness;
uniform float uNormalScale;
uniform float uAlphaCutoff;
uniform int uAlphaMode;       // 0=OPAQUE, 1=MASK, 2=BLEND
uniform int uDoubleSided;
uniform int uMatKind;         // 0=standard, 1=skin, 2=hair, 3=cloth, 4=cornea

uniform int uHasBaseTex;
uniform sampler2D uBaseTex;
uniform int uHasNormalTex;
uniform sampler2D uNormalTex;
uniform int uHasRegionsTex;
uniform sampler2D uRegionsTex;
uniform int uHasPoreTex;
uniform sampler2D uPoreTex;
uniform int uHasMaskTex;
uniform sampler2D uMaskTex;
uniform int uHasHairMapTex;
uniform sampler2D uHairMapTex;
uniform int uHasWeaveTex;
uniform sampler2D uWeaveTex;

// Skin parameters
uniform float uCcAreola;
uniform float uCcInvGain;
uniform float uCcSSS;
uniform float uCcPoreRepeat;
uniform float uCcPoreStrength;
uniform vec4 uScalpFade;      // amount, crownY, hairlineHeight, unused
uniform vec3 uScalpHairColor; // linear hair melanin color
uniform int uTattooZoneMask;
uniform int uTattooMotifPack;
uniform vec4 uTattooInk;      // linear rgb + average opacity
uniform float uTattooScale;
uniform vec4 uBodyMetrics;    // minY, height, armSplitX, unused

// Hair parameters (CC4 Smart Hair)
uniform float uCcRootTone;
uniform float uCcTipTone;
uniform float uCcGradLen;
uniform float uCcHairline;
uniform float uCcEdgeFade;
uniform vec4 uHairShaderParams; // shine, rootAO, anisoShift, strandContrast
uniform int uHairPass;          // 0=single, 1=Pass1 Cutout Core, 2=Pass2 Feathered Blend
uniform int uHairTier;          // -1=merged, 0=scalpCap, 1=baseVolume, 2=silhouette, 3=flyaways

// Cloth parameters
uniform float uCcLining;
uniform int uPatternMode;
uniform float uPatternScale;
uniform vec4 uGarmentBounds; // minY, height, torsoHalfW, centerZ
uniform int uTreatmentMask;
uniform int uFabricWeaveKind; // 0=cotton,1=denim,2=knit/wool,3=leather,4=linen,5=satin,6=corduroy,7=mesh
uniform float uSelectHighlight;

// Cornea parameters
uniform float uCcCatch;
uniform vec3 uCcCatchDir;

// Stage Mood lighting uniforms
uniform vec3 uKeyDir;
uniform vec3 uKeyCol;
uniform vec3 uFillDir;
uniform vec3 uFillCol;
uniform vec3 uRimDir;
uniform vec3 uRimCol;
uniform vec3 uSkyCol;
uniform vec3 uGndCol;
uniform vec3 uEnvTop;
uniform vec3 uEnvBot;
uniform float uExposure;

out vec4 fragColor;

const float PI = 3.14159265359;

mat3 cotangentFrame(vec3 N, vec3 p, vec2 uv) {
    vec3 dp1 = dFdx(p);
    vec3 dp2 = dFdy(p);
    vec2 duv1 = dFdx(uv);
    vec2 duv2 = dFdy(uv);
    vec3 dp2perp = cross(dp2, N);
    vec3 dp1perp = cross(N, dp1);
    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
    float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-12);
    return mat3(T * invmax, B * invmax, N);
}

// Procedural dermis-layer tattoo motif generator (anti-aliased fine linework & fills)
float evalTattooMotif(int motif, vec2 p) {
    if (motif == 0) {
        // Botanical vine & delicate leaves
        float stem = 1.0 - smoothstep(0.025, 0.065, abs(p.x - sin(p.y * 5.2) * 0.22));
        float leafY = fract(p.y * 2.2) - 0.5;
        float leafSide = (fract(p.y * 1.1) > 0.5) ? 1.0 : -1.0;
        vec2 lp = vec2(p.x - sin(p.y * 5.2) * 0.22 - leafSide * 0.18, leafY * 1.55);
        float ld = length(vec2(lp.x * 1.1, lp.y - lp.x * leafSide * 0.45));
        float leafOutline = smoothstep(0.16, 0.13, ld) * (1.0 - smoothstep(0.08, 0.03, ld) * 0.45);
        float berry = 1.0 - smoothstep(0.045, 0.075, length(vec2(p.x + leafSide * 0.14, leafY)));
        return clamp(max(max(stem * 0.92, leafOutline * 0.88), berry * 0.72), 0.0, 1.0);
    } else if (motif == 1) {
        // Sacred geometric diamond lattice + dots
        vec2 g = abs(fract(p * 2.4) - 0.5);
        float diamond = 1.0 - smoothstep(0.02, 0.065, abs(g.x + g.y - 0.36));
        float inner = 1.0 - smoothstep(0.02, 0.055, abs(max(g.x, g.y) - 0.16));
        float dotC = 1.0 - smoothstep(0.04, 0.075, length(g));
        return clamp(max(max(diamond, inner * 0.85), dotC * 0.9), 0.0, 1.0);
    } else if (motif == 2) {
        // Layered flowing wave arcs
        float w1 = sin(p.x * 7.5 + sin(p.y * 4.5) * 1.4);
        float w2 = cos(p.y * 11.0 + w1 * 1.3);
        float arc = 1.0 - smoothstep(0.08, 0.22, abs(w2));
        float ridge = smoothstep(0.55, 0.82, w1 * 0.5 + 0.5) * 0.55;
        return clamp(max(arc * 0.92, ridge), 0.0, 1.0);
    } else if (motif == 3) {
        // Celestial crescent, sun rays & stars
        vec2 q = fract(p * 1.35) - 0.5;
        float rOuter = length(q);
        float rInner = length(q - vec2(0.09, 0.06));
        float moon = smoothstep(0.24, 0.21, rOuter) * smoothstep(0.17, 0.20, rInner);
        float ang = atan(q.y, q.x);
        float burst = smoothstep(0.86, 0.97, abs(cos(ang * 4.0))) * smoothstep(0.42, 0.26, rOuter) * smoothstep(0.24, 0.28, rOuter);
        float star = 1.0 - smoothstep(0.025, 0.06, length(q - vec2(-0.24, 0.22)));
        return clamp(max(max(moon, burst * 0.85), star), 0.0, 1.0);
    } else if (motif == 4) {
        // Bold sculpted tribal curves
        float band = sin(p.y * 6.0 + abs(p.x) * 4.8) + 0.55 * cos(p.x * 8.2 - p.y * 2.5);
        float sharp = smoothstep(0.28, 0.42, band) * (1.0 - smoothstep(0.95, 1.15, band));
        float spear = smoothstep(0.14, 0.04, abs(p.x)) * smoothstep(0.65, 0.25, abs(sin(p.y * 3.8)));
        return clamp(max(sharp, spear * 0.82), 0.0, 1.0);
    }
    // motif == 5: Minimalist twin contour bands
    float f = fract(p.y * 3.2);
    float thick = 1.0 - smoothstep(0.055, 0.09, abs(f - 0.36));
    float thin = 1.0 - smoothstep(0.018, 0.04, abs(f - 0.58));
    return clamp(max(thick, thin * 0.88), 0.0, 1.0);
}

float evalBodyTattooInk(vec3 lp, int zoneMask, int motifPack, float scale, vec4 bodyMetrics) {
    if (zoneMask == 0) return 0.0;
    float minY = bodyMetrics.x;
    float bH = max(bodyMetrics.y, 1.0);
    float armX = max(bodyMetrics.z, 0.145);
    float yn = (lp.y - minY) / bH;
    float ax = abs(lp.x);
    float s = max(scale, 0.55);
    float total = 0.0;

    // 0: Left arm sleeve (upper/mid arm, +X)
    if ((zoneMask & 1) != 0 && lp.x > armX * 0.92 && yn > 0.56 && yn < 0.84) {
        float fadeX = smoothstep(armX * 0.92, armX * 1.12, lp.x);
        float fadeY = smoothstep(0.56, 0.60, yn) * (1.0 - smoothstep(0.80, 0.84, yn));
        float wrap = atan(lp.z, max(lp.x - armX * 0.85, 0.01));
        vec2 uvT = vec2(wrap * 0.72, (yn - 0.70) * 8.5) * s;
        total = max(total, evalTattooMotif(motifPack & 7, uvT) * fadeX * fadeY);
    }
    // 1: Right arm sleeve (-X)
    if ((zoneMask & 2) != 0 && lp.x < -armX * 0.92 && yn > 0.56 && yn < 0.84) {
        float fadeX = smoothstep(-armX * 0.92, -armX * 1.12, lp.x);
        float fadeY = smoothstep(0.56, 0.60, yn) * (1.0 - smoothstep(0.80, 0.84, yn));
        float wrap = atan(lp.z, max(-lp.x - armX * 0.85, 0.01));
        vec2 uvT = vec2(wrap * 0.72, (yn - 0.70) * 8.5) * s;
        total = max(total, evalTattooMotif((motifPack >> 3) & 7, uvT) * fadeX * fadeY);
    }
    // 2: Chest piece (front torso)
    if ((zoneMask & 4) != 0 && lp.z > 0.01 && ax < armX * 0.88 && yn > 0.67 && yn < 0.82) {
        float fadeZ = smoothstep(0.01, 0.055, lp.z);
        float fadeX = 1.0 - smoothstep(armX * 0.58, armX * 0.86, ax);
        float fadeY = smoothstep(0.67, 0.70, yn) * (1.0 - smoothstep(0.79, 0.82, yn));
        vec2 uvT = vec2(lp.x * 7.2, (yn - 0.745) * 11.5) * s;
        total = max(total, evalTattooMotif((motifPack >> 6) & 7, uvT) * fadeZ * fadeX * fadeY);
    }
    // 3: Back piece (upper/mid back)
    if ((zoneMask & 8) != 0 && lp.z < -0.01 && ax < armX * 0.92 && yn > 0.59 && yn < 0.83) {
        float fadeZ = smoothstep(-0.01, -0.05, lp.z);
        float fadeX = 1.0 - smoothstep(armX * 0.62, armX * 0.90, ax);
        float fadeY = smoothstep(0.59, 0.63, yn) * (1.0 - smoothstep(0.79, 0.83, yn));
        vec2 uvT = vec2(lp.x * 6.4, (yn - 0.71) * 9.5) * s;
        total = max(total, evalTattooMotif((motifPack >> 9) & 7, uvT) * fadeZ * fadeX * fadeY);
    }
    // 4: Left thigh (+X)
    if ((zoneMask & 16) != 0 && lp.x > 0.015 && yn > 0.30 && yn < 0.49) {
        float fadeX = smoothstep(0.015, 0.045, lp.x);
        float fadeY = smoothstep(0.30, 0.33, yn) * (1.0 - smoothstep(0.46, 0.49, yn));
        float wrap = atan(lp.z, lp.x - 0.09);
        vec2 uvT = vec2(wrap * 0.68, (yn - 0.395) * 10.5) * s;
        total = max(total, evalTattooMotif((motifPack >> 12) & 7, uvT) * fadeX * fadeY);
    }
    // 5: Right thigh (-X)
    if ((zoneMask & 32) != 0 && lp.x < -0.015 && yn > 0.30 && yn < 0.49) {
        float fadeX = smoothstep(-0.015, -0.045, lp.x);
        float fadeY = smoothstep(0.30, 0.33, yn) * (1.0 - smoothstep(0.46, 0.49, yn));
        float wrap = atan(lp.z, -lp.x - 0.09);
        vec2 uvT = vec2(wrap * 0.68, (yn - 0.395) * 10.5) * s;
        total = max(total, evalTattooMotif((motifPack >> 15) & 7, uvT) * fadeX * fadeY);
    }
    // 6: Left forearm / wrist (+X lower arm)
    if ((zoneMask & 64) != 0 && lp.x > armX * 1.48 && yn > 0.47 && yn < 0.72) {
        float fadeX = smoothstep(armX * 1.48, armX * 1.66, lp.x);
        float fadeY = smoothstep(0.47, 0.51, yn) * (1.0 - smoothstep(0.68, 0.72, yn));
        float wrap = atan(lp.z, max(lp.x - armX * 1.42, 0.01));
        vec2 uvT = vec2(wrap * 0.85, (yn - 0.59) * 10.0) * s;
        total = max(total, evalTattooMotif((motifPack >> 18) & 7, uvT) * fadeX * fadeY);
    }
    // 7: Collarbone linework (upper chest front)
    if ((zoneMask & 128) != 0 && lp.z > 0.005 && ax < armX * 0.96 && yn > 0.775 && yn < 0.845) {
        float fadeZ = smoothstep(0.005, 0.038, lp.z);
        float fadeX = 1.0 - smoothstep(armX * 0.72, armX * 0.95, ax);
        float fadeY = smoothstep(0.775, 0.79, yn) * (1.0 - smoothstep(0.83, 0.845, yn));
        vec2 uvT = vec2(abs(lp.x) * 9.5, (yn - 0.81) * 18.0) * s;
        total = max(total, evalTattooMotif((motifPack >> 21) & 7, uvT) * fadeZ * fadeX * fadeY);
    }
    return clamp(total, 0.0, 1.0);
}

vec3 neutralToneMap(vec3 color) {
    const float startCompression = 0.8 - 0.04;
    const float desaturation = 0.15;
    float x = min(color.r, min(color.g, color.b));
    float offset = x < 0.08 ? x - 6.25 * x * x : 0.04;
    color -= offset;
    float peak = max(color.r, max(color.g, color.b));
    if (peak < startCompression) return color;
    float d = 1.0 - startCompression;
    float newPeak = 1.0 - d * d / (peak + d - startCompression);
    color *= newPeak / peak;
    float g = 1.0 - 1.0 / (desaturation * (peak - newPeak) + 1.0);
    return mix(color, vec3(newPeak), g);
}

vec3 linearToSrgb(vec3 c) {
    vec3 lo = c * 12.92;
    vec3 hi = 1.055 * pow(max(c, vec3(0.0001)), vec3(1.0 / 2.4)) - 0.055;
    return mix(lo, hi, step(vec3(0.0031308), c));
}

float ggxD(float NdotH, float r) {
    float a = r * r;
    float a2 = a * a;
    float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
    return a2 / max(PI * denom * denom, 1e-6);
}

float schlickG1(float NdotV, float k) {
    return NdotV / (NdotV * (1.0 - k) + k);
}

float evalGgxSpec(float NdotV, float nlClamped, float NdotH, float rough) {
    float D = ggxD(NdotH, rough);
    float k = (rough + 1.0);
    k = (k * k) / 8.0;
    float G = schlickG1(NdotV, k) * schlickG1(nlClamped, k);
    return (D * G) / max(4.0 * NdotV * nlClamped, 1e-4);
}

vec3 evalDirLight(
    vec3 N,
    vec3 V,
    vec3 L,
    vec3 lightCol,
    vec3 diffuseCol,
    vec3 F0,
    float rough,
    vec3 wrapVec,
    float thinV,
    vec3 transmitCol,
    vec3 scatterTint,
    float sssOn,
    float specOcc,
    float specScale
) {
    vec3 H = normalize(V + L);
    float NdotL = dot(N, L);
    float NdotV = max(dot(N, V), 1e-4);
    float NdotH = max(dot(N, H), 0.0);
    float VdotH = max(dot(V, H), 0.0);
    float nlClamped = max(NdotL, 0.0);

    vec3 diffTerm;
    if (sssOn > 0.5) {
        vec3 wrapNL = clamp((vec3(NdotL) + wrapVec) / (1.0 + wrapVec), 0.0, 1.0);
        wrapNL = mix(vec3(nlClamped), wrapNL, 0.75);
        float termD = (NdotL + 0.02) / 0.22;
        float termGauss = exp(-(termD * termD));
        vec3 bloodBand = scatterTint * termGauss * (1.0 - nlClamped * 0.85) * 0.13;
        float viewOpp = clamp(dot(V, -L), 0.0, 1.0);
        float back = (pow(max(viewOpp, 1e-4), 3.0) * 0.75 + pow(max(dot(V, -L) * 0.5 + 0.5, 1e-4), 3.0) * 0.18) * thinV;
        diffTerm = (wrapNL + bloodBand + back * transmitCol) * (diffuseCol / PI);
    } else {
        diffTerm = nlClamped * (diffuseCol / PI);
    }

    vec3 F = F0 + (1.0 - F0) * pow(max(1.0 - VdotH, 1e-4), 5.0);
    vec3 spec;
    if (sssOn > 0.5) {
        float rMain = clamp(rough, 0.56, 0.78);
        float rLipid = clamp(rough * 0.62, 0.34, 0.48);
        float sMain = evalGgxSpec(NdotV, nlClamped, NdotH, rMain);
        float sLipid = evalGgxSpec(NdotV, nlClamped, NdotH, rLipid);
        spec = mix(sMain, sLipid, 0.13) * F * specOcc * specScale;
    } else {
        spec = evalGgxSpec(NdotV, nlClamped, NdotH, rough) * F * specScale;
    }

    return (diffTerm + spec * nlClamped) * lightCol;
}

float kajiyaSpec(vec3 T, vec3 V, vec3 L, float expPow) {
    vec3 H = normalize(V + L);
    float TdotH = dot(T, H);
    float sinTH = sqrt(max(1.0 - TdotH * TdotH, 0.0));
    float dirAtten = smoothstep(-1.0, 0.0, TdotH);
    return dirAtten * pow(max(sinTH, 1e-4), expPow);
}

// Dual-Lobe Kajiya-Kay / Scheuermann Anisotropic Hair Lighting
// - Primary: Sharp white/tinted specular shifted toward hair tips
// - Secondary: Broader hair-tinted lobe shifted toward roots with ID-map sparkle
vec3 evalHairLight(
    vec3 N,
    vec3 T,
    vec3 V,
    vec3 L,
    vec3 lightCol,
    vec3 diffuseCol,
    float strandShift,
    float idNoise,
    float shine,
    float specScale
) {
    float NdotL = dot(N, L);
    float diffuseWrap = clamp((NdotL + 0.36) / 1.36, 0.0, 1.0);
    vec3 diff = diffuseWrap * (diffuseCol / PI);

    vec3 T1 = normalize(T + N * (-0.14 + strandShift));
    vec3 T2 = normalize(T + N * (0.20 + strandShift * 1.15));
    float roughnessShift = mix(1.12, 0.85, idNoise);
    float s1 = kajiyaSpec(T1, V, L, mix(46.0, 118.0, shine) * roughnessShift);
    float s2 = kajiyaSpec(T2, V, L, mix(11.0, 26.0, shine));
    float vis = smoothstep(-0.15, 0.45, NdotL);
    float sparkle = 0.65 + 0.72 * (idNoise * idNoise);
    vec3 primCol = vec3(0.97, 0.98, 1.0) * (s1 * (0.17 + 0.26 * shine));
    vec3 secCol = (diffuseCol * 1.50 + vec3(0.06, 0.04, 0.02)) * (s2 * sparkle * (0.18 + 0.25 * shine));
    return (diff + (primCol + secCol) * vis * specScale) * lightCol;
}

vec3 evalStudioEnv(vec3 R, float rough, int matKind, vec3 keyDir, vec3 rimDir) {
    vec3 baseGrad = mix(uEnvBot, uEnvTop, smoothstep(-0.7, 0.85, R.y));
    if (matKind == 1 || matKind == 2 || matKind == 3) {
        float softFill = 0.5 + 0.5 * dot(R, normalize(vec3(0.0, 0.85, 0.5)));
        return baseGrad + uSkyCol * (0.045 * softFill);
    }
    float expBroad = mix(24.0, 3.0, clamp(rough, 0.0, 1.0));
    float topSoftbox = pow(max(dot(R, normalize(vec3(0.0, 1.0, 0.22))), 1e-4), expBroad * 0.70);
    float keyPanel = pow(max(dot(R, keyDir), 1e-4), expBroad * 1.25);
    float rimPanel = pow(max(dot(R, rimDir), 1e-4), expBroad * 1.20);
    return baseGrad +
        uSkyCol * (0.34 * topSoftbox) +
        uKeyCol * (0.18 * keyPanel) +
        uRimCol * (0.26 * rimPanel);
}

void main() {
    vec4 diffuse = uBaseColor;
    vec4 sampled = vec4(1.0);
    bool isProcHairCard = (uMatKind == 2 && vCcEdge < -0.5);
    bool isScalpCap = (uMatKind == 2 && (uHairTier == 0 || vCcEdge < -1.8 || vColor.b < 0.08));
    if (uHasBaseTex == 1 && !isProcHairCard && !isScalpCap) {
        sampled = texture(uBaseTex, vUv);
        diffuse *= sampled;
    }

    float thinV = 0.0;
    float vascularRegion = 0.0;
    vec4 hairMap = vec4(0.5, 1.0, 0.5, 1.0);
    float rootGrad = 0.5;
    float hairIdNoise = 0.5;

    if (uMatKind == 1 && uHasRegionsTex == 1) {
        vec3 reg = texture(uRegionsTex, vUv).rgb;
        vascularRegion = reg.r;
        thinV = reg.r * uCcSSS;
        diffuse.rgb = mix(diffuse.rgb, uBaseColor.rgb * uCcInvGain * 0.97, clamp(reg.g * 1.4, 0.0, 1.0) * uCcAreola);
    } else if (uMatKind == 2) {
        rootGrad = smoothstep(0.0, max(uCcGradLen, 0.05), vCcLen);
        if (uHasHairMapTex == 1) {
            hairMap = texture(uHairMapTex, vUv);
        }
        hairIdNoise = hairMap.b;
        float vertexAO = mix(0.28, 1.0, clamp(vColor.r, 0.0, 1.0));
        float effEdge = isProcHairCard ? clamp(-vCcEdge - 1.0, 0.0, 1.0) : vCcEdge;
        float innerAO = mix(0.68, 1.0, smoothstep(0.04, 0.72, effEdge));
        float idContrast = mix(0.84, 1.18, hairIdNoise);

        if (isScalpCap) {
            diffuse.rgb *= uCcRootTone * 0.42 * vertexAO;
            diffuse.a = clamp(vColor.a, 0.0, 1.0);
        } else if (isProcHairCard) {
            float uClamped = clamp(vUv.x, 0.0, 1.0);
            float vClamped = clamp(vUv.y, 0.0, 1.0);
            float edgeEnv = pow(max(sin(uClamped * PI), 0.0), 0.48);
            float tipTaper = 1.0 - smoothstep(0.70, 1.0, vClamped);
            float fineStrands = sin(uClamped * 40.0 + sin(vClamped * 12.0 + uClamped * 6.0) * 1.4) * 0.5 + 0.5;
            float strandVal = mix(fineStrands, hairMap.a, (uHasHairMapTex == 1) ? 0.65 : 0.0);
            float cardAlpha = clamp(edgeEnv * (0.42 + 0.68 * strandVal) * mix(0.45, 1.0, tipTaper) * vColor.a, 0.0, 1.0);
            diffuse.rgb *= mix(uCcRootTone * 0.72, uCcTipTone, rootGrad) * vertexAO * idContrast * (0.78 + 0.34 * strandVal);
            diffuse.a *= cardAlpha;
        } else {
            diffuse.rgb *= mix(uCcRootTone * 0.72, uCcTipTone, rootGrad) * vertexAO * innerAO * idContrast;
            if (uHasHairMapTex == 1 && uHasBaseTex == 1) {
                diffuse.a *= mix(1.0, hairMap.a, 0.28);
            }
            if (uHasBaseTex == 1 && uCcHairline > 0.5) {
                float fade = smoothstep(0.0, uCcEdgeFade, vCcEdge);
                float strand = clamp(dot(sampled.rgb, vec3(0.3333)) * 2.0 - 1.0, -1.0, 1.0);
                float keep = clamp((fade - 0.5) * 2.4 + strand * 0.9 + 0.5, 0.0, 1.0);
                diffuse.a *= mix(1.0, keep, uCcHairline * (1.0 - fade * fade));
            }
        }

        // CC4 2-Pass Hybrid Alpha Cutout + Alpha Blend
        if (uHairPass == 1) {
            // Pass 1: Opaque dense core only (depth write ON)
            if (diffuse.a < uAlphaCutoff) discard;
        } else if (uHairPass == 2) {
            // Pass 2: Feathered strand halo & flyaways (depth write OFF)
            if (uHairTier == 3 || vColor.b > 0.85) {
                if (diffuse.a < 0.03) discard;
            } else {
                if (diffuse.a >= uAlphaCutoff || diffuse.a < 0.015) discard;
            }
        }
    } else if (uMatKind == 3) {
        float m = 0.0;
        if (uHasMaskTex == 1) {
            m = texture(uMaskTex, vUv).r;
        }
        if (uPatternMode > 0) {
            float gMinY = uGarmentBounds.x;
            float gH = max(uGarmentBounds.y, 0.01);
            float gTorsoHW = max(uGarmentBounds.z, 0.05);
            float yNorm = clamp((vLocalPos.y - gMinY) / gH, 0.0, 1.0);
            float pat = 0.0;
            if (uPatternMode == 1) {
                pat = smoothstep(-0.18, 0.18, sin(yNorm * max(uPatternScale, 4.0) * PI));
            } else if (uPatternMode == 2) {
                pat = step(0.68, fract(yNorm * max(uPatternScale, 5.0)));
            } else if (uPatternMode == 3) {
                float seam = abs(vLocalPos.x) - (gTorsoHW * 0.72 - (yNorm - 0.56) * gTorsoHW * 1.15);
                pat = smoothstep(-0.012, 0.012, seam) * smoothstep(0.45, 0.56, yNorm);
                if (yNorm > 0.90) pat = max(pat, 1.0);
            } else if (uPatternMode == 4) {
                pat = smoothstep(0.50, 0.54, yNorm);
            } else if (uPatternMode == 5) {
                pat = smoothstep(0.08, 0.92, yNorm);
            } else if (uPatternMode == 6) {
                pat = smoothstep(0.54, 0.57, yNorm) * (1.0 - smoothstep(0.69, 0.72, yNorm));
            } else if (uPatternMode == 7) {
                pat = step(0.76, fract(vLocalPos.x * max(uPatternScale, 8.0) * 1.8));
            } else if (uPatternMode == 8) {
                float lowBand = 1.0 - smoothstep(0.05, 0.08, yNorm);
                float highBand = smoothstep(0.90, 0.94, yNorm);
                pat = max(lowBand, highBand);
            }
            m = max(m, pat);
        }
        if (!gl_FrontFacing) m = max(m, uCcLining);
        diffuse.rgb = mix(diffuse.rgb, sampled.rgb * uSecondaryColor, clamp(m, 0.0, 1.0));

        // Stackable 7-level Build My Look surface treatments (bitmask)
        if (uTreatmentMask != 0) {
            float tgMinY = uGarmentBounds.x;
            float tgH = max(uGarmentBounds.y, 0.01);
            float ty = clamp((vLocalPos.y - tgMinY) / tgH, 0.0, 1.0);
            float tx = vLocalPos.x;
            float tz = vLocalPos.z;
            float hA = fract(sin(dot(vec2(tx * 37.3 + tz * 11.7, ty * 53.1), vec2(12.9898, 78.233))) * 43758.5453);
            float hB = fract(sin(dot(vec2(floor(tx * 18.0), floor(ty * 22.0)), vec2(41.1, 29.7))) * 28413.21);
            float hWave = 0.5 + 0.5 * sin(tx * 42.0 + sin(ty * 28.0) * 2.4) * cos(ty * 34.0 - tz * 22.0);

            // Raw indigo (bit 8): deeper saturation & crisp dark weave
            if ((uTreatmentMask & 256) != 0) {
                diffuse.rgb = mix(diffuse.rgb, diffuse.rgb * vec3(0.54, 0.60, 0.78), 0.70);
            }
            // Faded wash (bit 1): vintage thigh/knee fade
            if ((uTreatmentMask & 2) != 0) {
                float kd = (ty - 0.48) * 3.8;
                float td = (ty - 0.72) * 3.2;
                float kneeFade = exp(-(kd * kd));
                float thighFade = exp(-(td * td));
                float f = clamp(0.18 + 0.42 * kneeFade + 0.28 * thighFade, 0.0, 0.72);
                diffuse.rgb = mix(diffuse.rgb, diffuse.rgb * 1.45 + vec3(0.12, 0.14, 0.17), f * 0.65);
            }
            // Light distressing (bit 0): horizontal whiskers & subtle abrasion
            if ((uTreatmentMask & 1) != 0) {
                float wd = (ty - 0.68) * 5.0;
                float whisker = smoothstep(0.66, 0.94, sin(ty * 110.0 + abs(tx) * 14.0)) *
                    exp(-(wd * wd));
                float scuff = smoothstep(0.62, 0.95, hA) * smoothstep(0.32, 0.65, ty) * 0.35;
                diffuse.rgb = mix(diffuse.rgb, vec3(0.76, 0.78, 0.82), clamp(whisker * 0.45 + scuff, 0.0, 0.55));
            }
            // Acid wash (bit 2): high-contrast mottled marble bleach
            if ((uTreatmentMask & 4) != 0) {
                float marble = smoothstep(0.28, 0.78, hWave * 0.7 + hA * 0.3);
                diffuse.rgb = mix(diffuse.rgb * 0.78, vec3(0.76, 0.82, 0.90), marble * 0.58);
            }
            // Patchwork (bit 3): multi-tone stitched rectangular denim panels
            if ((uTreatmentMask & 8) != 0) {
                float pTone = hB;
                vec3 patchCol = (pTone < 0.33) ? diffuse.rgb * 0.62 : (pTone < 0.66 ? diffuse.rgb * 1.38 + vec3(0.05) : mix(diffuse.rgb, uSecondaryColor, 0.55));
                float seamX = step(0.92, fract(tx * 18.0));
                float seamY = step(0.92, fract(ty * 22.0));
                diffuse.rgb = mix(diffuse.rgb, patchCol, 0.72);
                diffuse.rgb = mix(diffuse.rgb, vec3(0.82, 0.74, 0.56), max(seamX, seamY) * 0.65);
            }
            // Embroidered (bit 4): crisp tonal gold/ivory accent linework bands
            if ((uTreatmentMask & 16) != 0) {
                float motifBand = (smoothstep(0.08, 0.11, ty) * (1.0 - smoothstep(0.16, 0.19, ty))) +
                    (smoothstep(0.73, 0.76, ty) * (1.0 - smoothstep(0.81, 0.84, ty)));
                float stitch = smoothstep(0.65, 0.95, sin(tx * 95.0) * sin(ty * 130.0));
                diffuse.rgb = mix(diffuse.rgb, vec3(0.86, 0.73, 0.44), clamp(motifBand * stitch, 0.0, 0.9));
            }
            // Paint splatter (bit 5): scattered artistic paint droplets
            if ((uTreatmentMask & 32) != 0) {
                float dotMask = smoothstep(0.945, 0.985, fract(sin(dot(floor(vec2(tx * 72.0, ty * 72.0)), vec2(127.1, 311.7))) * 43758.5453));
                vec3 splatCol = (hA > 0.62) ? vec3(0.92, 0.90, 0.84) : (hA > 0.30 ? vec3(0.82, 0.34, 0.24) : vec3(0.24, 0.52, 0.80));
                diffuse.rgb = mix(diffuse.rgb, splatCol, dotMask * 0.92);
            }
            // Graphic (bit 6): editorial front chest/panel graphic block
            if ((uTreatmentMask & 64) != 0) {
                float inBox = step(abs(tx), 0.105) * step(0.56, ty) * step(ty, 0.76) * step(uGarmentBounds.w, tz);
                float stripes = step(0.55, fract((ty - 0.56) * 26.0));
                vec3 gfx = mix(vec3(0.94, 0.95, 0.97), uSecondaryColor, stripes);
                diffuse.rgb = mix(diffuse.rgb, gfx, inBox * 0.88);
            }
            // Contrast stitch (bit 7): crisp double topstitching lines
            if ((uTreatmentMask & 128) != 0) {
                float hemLine = smoothstep(0.025, 0.032, ty) * (1.0 - smoothstep(0.038, 0.045, ty));
                float waistLine = smoothstep(0.92, 0.93, ty) * (1.0 - smoothstep(0.94, 0.95, ty));
                float sideLine = smoothstep(0.004, 0.009, abs(abs(tx) - uGarmentBounds.z * 0.88));
                float dash = step(0.45, fract(ty * 90.0 + tx * 90.0));
                diffuse.rgb = mix(diffuse.rgb, vec3(0.85, 0.66, 0.34), max(max(hemLine, waistLine), sideLine * 0.7) * dash * 0.95);
            }
        }
    }

    if (uAlphaMode == 1 && diffuse.a < uAlphaCutoff) {
        discard;
    }

    vec3 N = normalize(vWorldNormal);
    if (uDoubleSided == 1 && !gl_FrontFacing) {
        N = -N;
    }

    float poreCavity = 1.0;
    float poreRoughMult = 1.0;
    float weaveCavity = 1.0;
    float weaveRoughOverride = -1.0;
    float weaveSheenBoost = 1.0;

    vec3 mapN = vec3(0.0, 0.0, 1.0);
    bool pertNormal = false;
    if (uHasNormalTex == 1) {
        mapN = texture(uNormalTex, vUv).xyz * 2.0 - 1.0;
        mapN.xy *= uNormalScale;
        pertNormal = true;
    }
    if (uMatKind == 1 && uHasPoreTex == 1) {
        float viewDist = length(vViewPos);
        float distFade = 1.0 - smoothstep(0.32, 1.65, viewDist);
        float fineDistFade = 1.0 - smoothstep(0.24, 0.95, viewDist);
        vec2 uvFw = fwidth(vUv * uCcPoreRepeat);
        float texelFootprint = max(uvFw.x, uvFw.y) * float(textureSize(uPoreTex, 0).x);
        float aaFade = 1.0 - smoothstep(0.65, 2.4, texelFootprint);

        vec4 p1 = texture(uPoreTex, vUv * uCcPoreRepeat);
        vec2 rotUv = vec2(vUv.x * 0.7986 - vUv.y * 0.6018, vUv.x * 0.6018 + vUv.y * 0.7986);
        vec4 p2 = texture(uPoreTex, rotUv * (uCcPoreRepeat * 1.87));

        vec2 pXY = (p1.xy * 2.0 - 1.0) * 0.78 + (p2.xy * 2.0 - 1.0) * (0.34 * fineDistFade);
        mapN.xy += pXY * uCcPoreStrength * distFade * aaFade;
        mapN.z = max(mapN.z, 0.25);

        float cavRaw = p1.b * mix(1.0, p2.b, 0.35 * fineDistFade);
        poreCavity = mix(1.0, cavRaw, 0.65 * distFade);
        poreRoughMult = mix(1.0, 0.88 + p1.a * 0.26, 0.75 * distFade + 0.25);
        pertNormal = true;
    } else if (uMatKind == 3 && uHasWeaveTex == 1) {
        // Tactile procedural fabric weaves (denim twill, ribbed knit, leather grain, linen, satin, corduroy, mesh)
        float viewDist = length(vViewPos);
        float distFade = 1.0 - smoothstep(0.45, 3.2, viewDist);
        float repeat = (uFabricWeaveKind == 1) ? 18.0
            : (uFabricWeaveKind == 2 ? 12.0
            : (uFabricWeaveKind == 3 ? 11.0
            : (uFabricWeaveKind == 4 ? 16.0
            : (uFabricWeaveKind == 5 ? 24.0
            : (uFabricWeaveKind == 6 ? 15.0
            : (uFabricWeaveKind == 7 ? 20.0 : 19.0))))));
        vec2 wUv = (length(vUv) > 1e-4) ? (vUv * repeat) : (vec2(vLocalPos.x * 1.15 + vLocalPos.z * 0.85, vLocalPos.y) * (repeat * 0.38));
        vec2 wFw = fwidth(wUv);
        float footprint = max(wFw.x, wFw.y) * 256.0;
        float aaFade = 1.0 - smoothstep(0.85, 3.6, footprint);
        float dOff = 1.0 / 256.0;

        vec4 wc = texture(uWeaveTex, wUv);
        vec4 wx = texture(uWeaveTex, wUv + vec2(dOff, 0.0));
        vec4 wy = texture(uWeaveTex, wUv + vec2(0.0, dOff));

        float hC;
        float hX;
        float hY;
        float bumpGain = 1.0;
        if (uFabricWeaveKind == 1) {
            // Denim 3/1 diagonal twill
            hC = wc.r; hX = wx.r; hY = wy.r;
            bumpGain = 2.6;
            weaveRoughOverride = 0.78 + (1.0 - hC) * 0.14;
            weaveSheenBoost = 1.18;
            weaveCavity = mix(0.80, 1.06, hC);
        } else if (uFabricWeaveKind == 2) {
            // Ribbed knit / wool
            hC = wc.b; hX = wx.b; hY = wy.b;
            bumpGain = 3.1;
            weaveRoughOverride = 0.86 + (1.0 - hC) * 0.10;
            weaveSheenBoost = 1.55;
            weaveCavity = mix(0.74, 1.04, hC);
        } else if (uFabricWeaveKind == 3) {
            // Leather pebble grain
            hC = wc.a; hX = wx.a; hY = wy.a;
            bumpGain = 2.3;
            weaveRoughOverride = 0.28 + (1.0 - hC) * 0.22;
            weaveSheenBoost = 0.65;
            weaveCavity = mix(0.86, 1.05, hC);
        } else if (uFabricWeaveKind == 4) {
            // Linen airy slub weave
            hC = wc.g; hX = wx.g; hY = wy.g;
            bumpGain = 2.2;
            weaveRoughOverride = 0.80 + (1.0 - hC) * 0.12;
            weaveSheenBoost = 1.05;
            weaveCavity = mix(0.84, 1.04, hC);
        } else if (uFabricWeaveKind == 5) {
            // Satin / silk luminous micro-twill
            hC = wc.r * 0.6 + wc.g * 0.4;
            hX = wx.r * 0.6 + wx.g * 0.4;
            hY = wy.r * 0.6 + wy.g * 0.4;
            bumpGain = 0.85;
            weaveRoughOverride = 0.22 + (1.0 - hC) * 0.10;
            weaveSheenBoost = 1.85;
            weaveCavity = mix(0.92, 1.05, hC);
        } else if (uFabricWeaveKind == 6) {
            // Corduroy vertical wales
            float wale = 0.5 + 0.5 * cos(wUv.x * 12.56637);
            float waleX = 0.5 + 0.5 * cos((wUv.x + dOff) * 12.56637);
            hC = wale * 0.72 + wc.b * 0.28;
            hX = waleX * 0.72 + wx.b * 0.28;
            hY = wale * 0.72 + wy.b * 0.28;
            bumpGain = 3.4;
            weaveRoughOverride = 0.84 + (1.0 - hC) * 0.12;
            weaveSheenBoost = 1.72;
            weaveCavity = mix(0.72, 1.04, hC);
        } else if (uFabricWeaveKind == 7) {
            // Athletic mesh perforation
            vec2 mg = abs(fract(wUv * 2.0) - 0.5);
            float hole = smoothstep(0.16, 0.28, mg.x + mg.y);
            hC = mix(wc.g * 0.4, 0.9, hole);
            hX = mix(wx.g * 0.4, 0.9, hole);
            hY = mix(wy.g * 0.4, 0.9, hole);
            bumpGain = 2.0;
            weaveRoughOverride = 0.68 + (1.0 - hole) * 0.22;
            weaveSheenBoost = 0.95;
            weaveCavity = mix(0.58, 1.04, hole);
        } else {
            // Plain cotton jersey
            hC = wc.g; hX = wx.g; hY = wy.g;
            bumpGain = 1.45;
            weaveRoughOverride = 0.78 + (1.0 - hC) * 0.10;
            weaveSheenBoost = 1.08;
            weaveCavity = mix(0.88, 1.03, hC);
        }

        float wWeight = distFade * aaFade;
        vec2 slope = vec2(hC - hX, hC - hY) * (bumpGain * 3.8 * wWeight);
        mapN.xy += clamp(slope, vec2(-0.72), vec2(0.72));
        mapN.z = max(mapN.z, 0.35);
        weaveCavity = mix(1.0, weaveCavity, 0.78 * distFade + 0.12);
        pertNormal = true;
    }
    mat3 tbn = cotangentFrame(N, vWorldPos, vUv);
    if (pertNormal) {
        N = normalize(tbn * normalize(mapN));
    }

    vec3 V = normalize(uCamPos - vWorldPos);
    float rough = clamp(uRoughness, 0.08, 1.0);
    if (uMatKind == 1) {
        rough = clamp(max(rough, 0.56) * poreRoughMult - vascularRegion * 0.04, 0.50, 0.78);
    } else if (uMatKind == 2) {
        float rootRough = mix(0.42, 0.52, hairIdNoise);
        float tipRough = mix(0.60, 0.78, hairIdNoise);
        rough = isScalpCap ? 0.84 : clamp(mix(rootRough, tipRough, rootGrad), 0.38, 0.84);
    } else if (uMatKind == 3 && weaveRoughOverride > 0.0) {
        rough = clamp(weaveRoughOverride, 0.16, 0.96);
    }

    float f0Val = (uMatKind == 1) ? 0.022 : (uMatKind == 2 ? 0.022 : (uMatKind == 3 && uFabricWeaveKind == 3 ? 0.048 : 0.04));
    vec3 F0 = mix(vec3(f0Val), diffuse.rgb, uMetalness);
    vec3 diffuseCol = diffuse.rgb * (1.0 - uMetalness);
    if (uMatKind == 3) {
        diffuseCol *= weaveCavity;
    }

    if (uMatKind == 1) {
        float mottle = sin(vUv.x * 47.0 + sin(vUv.y * 31.0)) * cos(vUv.y * 53.0 + vLocalPos.x * 18.0);
        diffuseCol *= (1.0 + vec3(0.015, -0.007, -0.012) * mottle);
        float skinLuma = dot(diffuseCol, vec3(0.299, 0.587, 0.114));
        float flushStrength = clamp(vascularRegion, 0.0, 1.0) * (0.04 + 0.03 * smoothstep(0.06, 0.45, skinLuma));
        diffuseCol *= mix(vec3(1.0), vec3(1.05, 0.94, 0.91), flushStrength);

        // Dermis-layer multi-zone tattoos (blended beneath pores, SSS, specular & vellus sheen)
        if (uTattooZoneMask != 0) {
            float inkMask = evalBodyTattooInk(vLocalPos, uTattooZoneMask, uTattooMotifPack, uTattooScale, uBodyMetrics);
            if (inkMask > 0.005) {
                float inkAlpha = clamp(inkMask * uTattooInk.a, 0.0, 0.92);
                // Real settled ink sits inside the dermis and subtly inherits skin warmth
                vec3 dermisInk = mix(uTattooInk.rgb, uTattooInk.rgb * (diffuseCol * 1.65 + vec3(0.24, 0.28, 0.34)), 0.32);
                diffuseCol = mix(diffuseCol, dermisInk, inkAlpha);
                rough = mix(rough, clamp(rough + 0.03, 0.50, 0.80), inkAlpha * 0.5);
            }
        }

        diffuseCol *= mix(vec3(0.87, 0.78, 0.74), vec3(1.0), poreCavity);

        if (uScalpFade.x > 0.01) {
            float dyCrown = uScalpFade.y - vLocalPos.y;
            float lineOffset = uScalpFade.z * 0.018;
            float templeCurve = 0.056 - lineOffset - abs(vLocalPos.x) * 0.44 - smoothstep(0.055, 0.145, dyCrown) * 0.042;
            float maskTop = smoothstep(0.155, 0.052, dyCrown);
            float maskFace = 1.0 - smoothstep(templeCurve - 0.018, templeCurve + 0.012, vLocalPos.z);
            float maskNape = smoothstep(0.185, 0.115, dyCrown) + (1.0 - smoothstep(-0.025, 0.015, vLocalPos.z));
            float scalpZone = clamp(maskTop * maskFace * clamp(maskNape, 0.0, 1.0), 0.0, 1.0);
            float fadeGradient = mix(1.0, smoothstep(0.148, 0.035, dyCrown), uScalpFade.x * 0.85);
            float follicle = fract(sin(dot(floor(vLocalPos.xz * 420.0 + vLocalPos.y * 360.0), vec2(12.9898, 78.233))) * 43758.5453);
            float buzzStipple = 0.70 + 0.30 * smoothstep(0.20, 0.85, follicle);
            float blendAmt = clamp(scalpZone * fadeGradient * uScalpFade.x * buzzStipple, 0.0, 0.92);
            diffuseCol = mix(diffuseCol, uScalpHairColor * 0.70, blendAmt);
            rough = mix(rough, 0.80, blendAmt * 0.55);
        }
    }

    vec3 keyDir = normalize(uKeyDir);
    vec3 keyCol = uKeyCol;
    vec3 fillDir = normalize(uFillDir);
    vec3 fillCol = uFillCol;
    vec3 rimDir = normalize(uRimDir);
    vec3 rimCol = uRimCol;

    float sssOn = (uMatKind == 1) ? uCcSSS : 0.0;
    vec3 wrapV = vec3(0.22, 0.09, 0.035) * uCcSSS;
    vec3 transV = vec3(0.55, 0.16, 0.08);
    float skinLumaForSss = dot(diffuseCol, vec3(0.299, 0.587, 0.114));
    float melaninWeight = 1.0 - smoothstep(0.05, 0.45, skinLumaForSss);
    vec3 scatterTint = mix(vec3(0.92, 0.30, 0.15), vec3(0.74, 0.22, 0.08), melaninWeight);
    float specOcc = (uMatKind == 1) ? mix(0.52, 1.0, poreCavity) : 1.0;

    float fillSpecScale = (uMatKind == 1) ? 0.10 : 0.35;
    float rimSpecScale = (uMatKind == 1) ? 0.42 : 0.75;

    vec3 lo = vec3(0.0);
    if (uMatKind == 2 && !isScalpCap) {
        // Direction / Flow Map tangent bending so specular highlights follow curved hair cards
        vec3 baseFlow = normalize(vec3(vLocalPos.x * 0.28, -1.0, (vLocalPos.z - 0.01) * 0.28));
        vec3 uvBitangent = tbn[1];
        vec3 mainAxis = (dot(uvBitangent, uvBitangent) > 1e-4) ? normalize(uvBitangent) : baseFlow;
        if (dot(mainAxis, baseFlow) < 0.0) mainAxis = -mainAxis;
        vec3 crossAxis = normalize(cross(N, mainAxis) + vec3(1e-5));
        vec2 flow2 = (uHasHairMapTex == 1) ? (hairMap.rg * 2.0 - 1.0) : vec2(0.0, 1.0);
        vec3 flowDir = normalize(mainAxis * max(abs(flow2.y), 0.25) + crossAxis * (flow2.x * 0.65));
        vec3 flowOrtho = flowDir - N * dot(N, flowDir);
        vec3 T = (dot(flowOrtho, flowOrtho) > 1e-4) ? normalize(flowOrtho) : normalize(cross(N, vec3(1.0, 0.0, 0.0)));

        float strandShift = (hairIdNoise - 0.5) * 0.22 * uHairShaderParams.z * 6.0;
        float shine = clamp(uHairShaderParams.x, 0.15, 1.0);
        lo += evalHairLight(N, T, V, keyDir, keyCol, diffuseCol, strandShift, hairIdNoise, shine, 1.0);
        lo += evalHairLight(N, T, V, fillDir, fillCol, diffuseCol, strandShift, hairIdNoise, shine, 0.42);
        lo += evalHairLight(N, T, V, rimDir, rimCol, diffuseCol, strandShift, hairIdNoise, shine, 0.85);
    } else {
        lo += evalDirLight(N, V, keyDir, keyCol, diffuseCol, F0, rough, wrapV, thinV, transV, scatterTint, sssOn, specOcc, 1.0);
        lo += evalDirLight(N, V, fillDir, fillCol, diffuseCol, F0, rough, wrapV, thinV * 0.25, transV, scatterTint, sssOn, specOcc, fillSpecScale);
        lo += evalDirLight(N, V, rimDir, rimCol, diffuseCol, F0, rough, wrapV, thinV * 0.65, transV, scatterTint, sssOn, specOcc, rimSpecScale);
    }

    float hemi = 0.5 + 0.5 * N.y;
    vec3 hemiIrr = mix(uGndCol, uSkyCol, hemi) * 0.74;
    if (uMatKind == 1) {
        hemiIrr *= mix(0.84, 1.0, hemi) * mix(0.82, 1.0, poreCavity);
    }

    vec3 R = reflect(-V, N);
    vec3 envRefl = evalStudioEnv(R, rough, uMatKind, keyDir, rimDir);
    float envScale = (uMatKind == 1) ? (0.28 * specOcc) : (uMatKind == 2 ? (isScalpCap ? 0.14 : 0.34) : (uMatKind == 4 ? 0.90 : 0.50));
    float ndv = max(dot(N, V), 0.0);
    vec3 envMaxF = (uMatKind == 1) ? max(vec3((1.0 - rough) * 0.38), F0) : max(vec3(1.0 - rough), F0);
    vec3 fresnelEnv = F0 + (envMaxF - F0) * pow(max(1.0 - ndv, 1e-4), 5.0);
    lo += (diffuseCol / PI) * hemiIrr + envRefl * fresnelEnv * envScale;

    if (uMatKind == 1) {
        float lightVis = 0.18 + 0.68 * clamp(dot(N, keyDir) * 0.5 + 0.55, 0.0, 1.0) +
            0.35 * max(dot(N, rimDir), 0.0);
        float rimSheen = pow(max(1.0 - ndv, 1e-4), 5.0) * 0.042 * lightVis;
        vec3 vellusTint = mix(diffuseCol * 1.35 + vec3(0.10, 0.08, 0.06), uSkyCol * 0.92, 0.24);
        lo += vellusTint * rimSheen;
    } else if (uMatKind == 3) {
        // Tactile microfiber / satin grazing sheen modulated by active weave type and stage mood rim
        float sheenMask = pow(max(1.0 - ndv, 1e-4), (uFabricWeaveKind == 5 ? 2.8 : 3.6));
        float sheenAmt = mix(0.24, 0.08, clamp(rough, 0.12, 0.95)) * weaveSheenBoost;
        float rimWrap = 0.32 + 0.68 * max(dot(N, rimDir) * 0.5 + 0.5, 0.0);
        vec3 sheenTint = mix(diffuseCol * 1.15 + vec3(0.06), uRimCol * 0.45 + vec3(0.4), 0.36);
        lo += sheenTint * (sheenMask * sheenAmt * rimWrap);
        if (uSelectHighlight > 0.5) {
            float selRim = pow(max(1.0 - ndv, 1e-4), 2.35);
            vec3 selAccent = vec3(0.95, 0.90, 0.80);
            lo += selAccent * (selRim * 0.36 + 0.025) + diffuseCol * 0.045;
        }
    }

    float outAlpha = (uAlphaMode == 2 || uHairPass == 2) ? diffuse.a : 1.0;

    if (uMatKind == 4) {
        vec3 vv = normalize(vViewPos);
        vec3 vn = normalize((uView * vec4(N, 0.0)).xyz);
        vec3 rr = reflect(-vv, vn);
        float catchSp = pow(max(dot(rr, uCcCatchDir), 1e-4), 350.0) * uCcCatch;
        lo += uKeyCol * (0.48 * catchSp);
        outAlpha = max(diffuse.a, catchSp);
    }

    vec3 exposed = max(lo * uExposure, vec3(0.0));
    vec3 mapped = neutralToneMap(exposed);
    fragColor = vec4(linearToSrgb(mapped), outAlpha);
}
""".trimIndent()

    val BACKDROP_VERTEX_SHADER = """#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.999, 1.0);
}
""".trimIndent()

    val BACKDROP_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec3 uBgTop;
uniform vec3 uBgMid;
uniform vec3 uBgBot;
uniform vec3 uGlowCol;
out vec4 fragColor;

void main() {
    float y = clamp(vUv.y, 0.0, 1.0);
    vec3 col = (y > 0.45)
        ? mix(uBgMid, uBgTop, smoothstep(0.45, 1.0, y))
        : mix(uBgBot, uBgMid, smoothstep(0.0, 0.45, y));

    // Soft studio spotlight halo behind avatar torso/head
    vec2 center = vUv - vec2(0.5, 0.56);
    center.x *= 0.82;
    float halo = exp(-dot(center, center) * 6.5);
    col += uGlowCol * halo * 0.55;

    // Subtle edge vignette for depth
    vec2 vig = vUv - vec2(0.5);
    col *= clamp(1.0 - dot(vig, vig) * 0.48, 0.58, 1.0);

    vec3 srgb = mix(col * 12.92, 1.055 * pow(max(col, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), col));
    fragColor = vec4(srgb, 1.0);
}
""".trimIndent()

    val FLOOR_VERTEX_SHADER = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
uniform mat4 uVP;
out vec3 vWorldPos;
void main() {
    vWorldPos = aPosition;
    gl_Position = uVP * vec4(aPosition, 1.0);
}
""".trimIndent()

    val FLOOR_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec3 vWorldPos;
uniform vec2 uCharXZ;
uniform vec3 uFloorCol;
uniform vec3 uGridCol;
uniform vec3 uGridAccentCol;
uniform vec3 uGlowCol;
uniform float uShadowStrength;
out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    float halfExtent = 2.0;

    // Soft contact shadow disc + mood-tinted rim pool beneath character
    float dRoot = length(p - uCharXZ);
    float shadow = 1.0 - uShadowStrength * exp(-(dRoot * dRoot) / 0.14);
    float glow = exp(-(dRoot * dRoot) / 1.35) * 0.42;

    vec3 outCol = uFloorCol * shadow + uGlowCol * glow;

    if (abs(p.x) <= halfExtent && abs(p.y) <= halfExtent) {
        vec2 coord = p / 0.25;
        vec2 grid = abs(fract(coord - 0.5) - 0.5) / max(fwidth(coord), vec2(1e-4));
        float line = min(grid.x, grid.y);
        float gridAlpha = 1.0 - min(line, 1.0);

        bool isCenter = abs(p.x) < 0.015 || abs(p.y) < 0.015;
        vec3 gCol = isCenter ? uGridAccentCol : uGridCol;
        float edgeFade = 1.0 - smoothstep(1.45, 2.0, max(abs(p.x), abs(p.y)));
        outCol = mix(outCol, gCol, gridAlpha * edgeFade * 0.85);
    }

    // Fade outer edge smoothly into background mood gradient
    float outerFade = 1.0 - smoothstep(1.85, 2.95, length(p));
    vec3 srgb = mix(outCol * 12.92, 1.055 * pow(max(outCol, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), outCol));
    fragColor = vec4(srgb, clamp(outerFade, 0.0, 1.0));
}
""".trimIndent()
}
