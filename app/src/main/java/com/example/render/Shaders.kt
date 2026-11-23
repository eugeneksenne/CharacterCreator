package com.example.render

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt

object Shaders {
    const val PORE_SIZE = 256
    const val PORE_REPEAT = 42f
    const val PORE_STRENGTH = 0.35f

    /**
     * Deterministic tileable procedural skin pore normal map (RGBA8), matching web/materials.js makePoreTexture().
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
        fun wrap(i: Int): Int = ((i % n) + n) % n
        val h = FloatArray(n * n)
        val count = (n * n * 0.035f).toInt()
        for (p in 0 until count) {
            val cx = rnd() * n
            val cy = rnd() * n
            val s = 0.7f + rnd() * 0.9f
            val d = 0.5f + rnd() * 0.5f
            val r = ceil((s * 3f).toDouble()).toInt()
            val fcX = floor(cx.toDouble()).toInt()
            val fcY = floor(cy.toDouble()).toInt()
            for (y in -r..r) {
                for (x in -r..r) {
                    val dx = fcX + x - cx
                    val dy = fcY + y - cy
                    val idx = wrap(fcY + y) * n + wrap(fcX + x)
                    h[idx] -= d * exp(-((dx * dx + dy * dy) / (2f * s * s)).toDouble()).toFloat()
                }
            }
        }
        for (i in h.indices) h[i] += (rnd() - 0.5f) * 0.25f

        val data = ByteArray(n * n * 4)
        for (y in 0 until n) {
            for (x in 0 until n) {
                val gx = h[y * n + wrap(x + 1)] - h[y * n + wrap(x - 1)]
                val gy = h[wrap(y + 1) * n + x] - h[wrap(y - 1) * n + x]
                val o = (y * n + x) * 4
                data[o] = ((-gx * 0.5f).coerceIn(-1f, 1f) * 127.5f + 127.5f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 1] = ((-gy * 0.5f).coerceIn(-1f, 1f) * 127.5f + 127.5f).roundToInt().coerceIn(0, 255).toByte()
                data[o + 2] = 255.toByte()
                data[o + 3] = 255.toByte()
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

uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProj;
uniform int uIsSkinned;
uniform highp sampler2D uBoneTex;

uniform int uIsHair;
uniform float uHairCollide;
uniform float uHairCollideFrom;
uniform float uHairCollideTo;
uniform vec3 uCapA[3];
uniform vec3 uCapB[3];
uniform float uCapR[3];

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vViewPos;
out vec2 vUv;
out float vCcLen;
out float vCcEdge;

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

    if (uIsHair == 1 && uHairCollide > 0.5) {
        float w = uHairCollide * smoothstep(uHairCollideFrom, uHairCollideTo, aCcHair);
        if (w > 0.0) {
            for (int i = 0; i < 3; i++) {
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

// Skin parameters
uniform float uCcAreola;
uniform float uCcInvGain;
uniform float uCcSSS;
uniform float uCcPoreRepeat;
uniform float uCcPoreStrength;

// Hair parameters
uniform float uCcRootTone;
uniform float uCcTipTone;
uniform float uCcGradLen;
uniform float uCcHairline;
uniform float uCcEdgeFade;

// Cloth parameters
uniform float uCcLining;

// Cornea parameters
uniform float uCcCatch;
uniform vec3 uCcCatchDir;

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
    vec3 hi = 1.055 * pow(max(c, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055;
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

vec3 evalDirLight(vec3 N, vec3 V, vec3 L, vec3 lightCol, vec3 diffuseCol, vec3 F0, float rough, vec3 wrapVec, float thinV, vec3 transmitCol, float sssOn) {
    vec3 H = normalize(V + L);
    float NdotL = dot(N, L);
    float NdotV = max(dot(N, V), 1e-4);
    float NdotH = max(dot(N, H), 0.0);
    float VdotH = max(dot(V, H), 0.0);

    vec3 diffTerm;
    if (sssOn > 0.5) {
        vec3 w = wrapVec;
        vec3 wrapNL = clamp((vec3(NdotL) + w) / (1.0 + w), 0.0, 1.0);
        float back = pow(clamp(dot(V, -L), 0.0, 1.0), 3.0) * thinV;
        diffTerm = (wrapNL + back * transmitCol) * (diffuseCol / PI);
    } else {
        diffTerm = max(NdotL, 0.0) * (diffuseCol / PI);
    }

    float nlClamped = max(NdotL, 0.0);
    float D = ggxD(NdotH, rough);
    float k = (rough + 1.0);
    k = (k * k) / 8.0;
    float G = schlickG1(NdotV, k) * schlickG1(nlClamped, k);
    vec3 F = F0 + (1.0 - F0) * pow(1.0 - VdotH, 5.0);
    vec3 spec = (D * G * F) / max(4.0 * NdotV * nlClamped, 1e-4);

    return (diffTerm + spec * nlClamped) * lightCol;
}

void main() {
    vec4 diffuse = uBaseColor;
    vec4 sampled = vec4(1.0);
    if (uHasBaseTex == 1) {
        sampled = texture(uBaseTex, vUv);
        diffuse *= sampled;
    }

    float thinV = 0.0;
    if (uMatKind == 1 && uHasRegionsTex == 1) {
        vec3 reg = texture(uRegionsTex, vUv).rgb;
        thinV = reg.r * uCcSSS;
        diffuse.rgb = mix(diffuse.rgb, uBaseColor.rgb * uCcInvGain * 0.97, clamp(reg.g * 1.4, 0.0, 1.0) * uCcAreola);
    } else if (uMatKind == 2) {
        diffuse.rgb *= mix(uCcRootTone, uCcTipTone, smoothstep(0.0, uCcGradLen, vCcLen));
        if (uHasBaseTex == 1 && uCcHairline > 0.5) {
            float fade = smoothstep(0.0, uCcEdgeFade, vCcEdge);
            float strand = clamp(dot(sampled.rgb, vec3(0.3333)) * 2.0 - 1.0, -1.0, 1.0);
            float keep = clamp((fade - 0.5) * 2.4 + strand * 0.9 + 0.5, 0.0, 1.0);
            diffuse.a *= mix(1.0, keep, uCcHairline * (1.0 - fade * fade));
        }
    } else if (uMatKind == 3 && uHasBaseTex == 1 && uHasMaskTex == 1) {
        float m = texture(uMaskTex, vUv).r;
        if (!gl_FrontFacing) m = max(m, uCcLining);
        diffuse.rgb = mix(diffuse.rgb, sampled.rgb * uSecondaryColor, m);
    }

    if (uAlphaMode == 1 && diffuse.a < uAlphaCutoff) {
        discard;
    }

    vec3 N = normalize(vWorldNormal);
    if (uDoubleSided == 1 && !gl_FrontFacing) {
        N = -N;
    }

    vec3 mapN = vec3(0.0, 0.0, 1.0);
    bool pertNormal = false;
    if (uHasNormalTex == 1) {
        mapN = texture(uNormalTex, vUv).xyz * 2.0 - 1.0;
        mapN.xy *= uNormalScale;
        pertNormal = true;
    }
    if (uMatKind == 1 && uHasPoreTex == 1) {
        float fade = 1.0 - smoothstep(0.35, 1.2, length(vViewPos));
        vec2 p = texture(uPoreTex, vUv * uCcPoreRepeat).xy * 2.0 - 1.0;
        mapN.xy += p * uCcPoreStrength * fade;
        pertNormal = true;
    }
    if (pertNormal) {
        mat3 tbn = cotangentFrame(N, vWorldPos, vUv);
        N = normalize(tbn * normalize(mapN));
    }

    vec3 V = normalize(uCamPos - vWorldPos);
    float rough = clamp(uRoughness, 0.08, 1.0);
    if (uMatKind == 1) rough = max(rough, 0.56);
    if (uMatKind == 2) rough = max(rough, 0.66);

    float f0Val = (uMatKind == 1) ? 0.026 : (uMatKind == 2 ? 0.022 : 0.04);
    vec3 F0 = mix(vec3(f0Val), diffuse.rgb, uMetalness);
    vec3 diffuseCol = diffuse.rgb * (1.0 - uMetalness);

    vec3 keyDir = normalize(vec3(2.0, 3.2, 3.0));
    vec3 keyCol = vec3(1.0, 0.957, 0.910) * 2.2;
    vec3 rimDir = normalize(vec3(-2.5, 2.5, -2.5));
    vec3 rimCol = vec3(0.867, 0.902, 1.0) * 0.8;

    float sssOn = (uMatKind == 1) ? uCcSSS : 0.0;
    vec3 wrapV = vec3(0.2, 0.08, 0.045) * uCcSSS;
    vec3 transV = vec3(0.55, 0.16, 0.08);

    vec3 lo = vec3(0.0);
    lo += evalDirLight(N, V, keyDir, keyCol, diffuseCol, F0, rough, wrapV, thinV, transV, sssOn);
    lo += evalDirLight(N, V, rimDir, rimCol, diffuseCol, F0, rough, wrapV, thinV * 0.5, transV, sssOn);

    // Hemisphere + subtle studio RoomEnvironment ambient
    float hemi = 0.5 + 0.5 * N.y;
    vec3 skyCol = vec3(1.0, 1.0, 1.0);
    vec3 gndCol = vec3(0.267, 0.267, 0.333);
    vec3 hemiIrr = mix(gndCol, skyCol, hemi) * 0.82;
    vec3 envRefl = mix(vec3(0.18, 0.20, 0.24), vec3(0.55, 0.58, 0.64), 0.5 + 0.5 * reflect(-V, N).y);
    float envScale = (uMatKind == 1) ? 0.85 : (uMatKind == 2 ? 0.45 : (uMatKind == 4 ? 0.70 : 0.55));
    vec3 fresnelEnv = F0 + (max(vec3(1.0 - rough), F0) - F0) * pow(1.0 - max(dot(N, V), 0.0), 5.0);
    lo += (diffuseCol / PI) * hemiIrr + envRefl * fresnelEnv * envScale;

    if (uMatKind == 1) {
        float rimSheen = pow(1.0 - max(dot(N, V), 0.0), 4.0) * 0.14;
        lo += vec3(0.95, 0.8, 0.75) * rimSheen;
    }

    float outAlpha = (uAlphaMode == 2) ? diffuse.a : 1.0;

    if (uMatKind == 4) {
        vec3 vv = normalize(vViewPos);
        vec3 vn = normalize((uView * vec4(N, 0.0)).xyz);
        vec3 rr = reflect(-vv, vn);
        float catchSp = pow(max(dot(rr, uCcCatchDir), 0.0), 350.0) * uCcCatch;
        lo += vec3(catchSp);
        outAlpha = max(diffuse.a, catchSp);
    }

    vec3 mapped = neutralToneMap(max(lo, vec3(0.0)));
    fragColor = vec4(linearToSrgb(mapped), outAlpha);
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
out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    // Grid: 4x4 metres, 16 divisions -> 0.25m step
    float halfExtent = 2.0;
    vec3 col = vec3(0.165, 0.176, 0.204); // #2a2d34 in linear-ish approx
    // Convert linear background approx
    vec3 bg = vec3(0.023, 0.026, 0.035);

    // Subtle soft contact shadow disc beneath character root
    float dRoot = length(p - uCharXZ);
    float shadow = 1.0 - 0.34 * exp(-(dRoot * dRoot) / 0.14);

    vec3 outCol = bg * shadow;

    if (abs(p.x) <= halfExtent && abs(p.y) <= halfExtent) {
        vec2 coord = p / 0.25;
        vec2 grid = abs(fract(coord - 0.5) - 0.5) / max(fwidth(coord), vec2(1e-4));
        float line = min(grid.x, grid.y);
        float gridAlpha = 1.0 - min(line, 1.0);

        bool isCenter = abs(p.x) < 0.015 || abs(p.y) < 0.015;
        vec3 gridCol = isCenter ? vec3(0.11, 0.11, 0.12) : vec3(0.055, 0.058, 0.068);
        float edgeFade = 1.0 - smoothstep(1.6, 2.0, max(abs(p.x), abs(p.y)));
        outCol = mix(outCol, gridCol, gridAlpha * edgeFade * 0.85);
    }

    vec3 srgb = mix(outCol * 12.92, 1.055 * pow(max(outCol, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), outCol));
    fragColor = vec4(srgb, 1.0);
}
""".trimIndent()
}
