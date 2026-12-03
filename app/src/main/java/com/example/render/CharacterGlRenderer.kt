package com.example.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.example.core.animation.HairCollider
import com.example.core.character.CharacterModel
import com.example.core.character.HairCardBuilder
import com.example.core.gltf.GlbImageData
import com.example.core.gltf.SettingsCodec
import com.example.core.math.QMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class CharacterGlRenderer(
    private val scene: CharacterScene,
    private val onStatsUpdate: (() -> Unit)? = null
) : GLSurfaceView.Renderer {

    private var charProgram = 0
    private var floorProgram = 0
    private var poreTexId = 0
    private var hairMapTexId = 0
    private var boneTexId = 0
    private var boneTexHeight = 0
    private var msaaSamples = 0

    private var floorVbo = 0
    private var floorVao = 0

    private var viewportW = 1
    private var viewportH = 1
    private var lastFrameNs = 0L
    private var statsTickCounter = 0

    private data class GlPartBuffers(
        val vao: Int,
        val posVbo: Int,
        val nrmVbo: Int,
        val uvVbo: Int,
        val jointsVbo: Int,
        val weightsVbo: Int,
        val ccHairVbo: Int,
        val ccEdgeVbo: Int,
        val colorVbo: Int,
        val ibo: Int,
        var uploadedGeomRev: Int = -1,
        var uploadedIdxRev: Int = -1,
        var uploadedSkinRev: Int = -1,
        var uploadedProxy: Boolean = false,
        var indexCount: Int = 0
    )

    private data class DecodedImage(
        val width: Int,
        val height: Int,
        val rgbaBytes: ByteArray
    )

    private val partBuffers = HashMap<String, GlPartBuffers>()
    private val textureCache = HashMap<Triple<GlbImageData, Boolean, Boolean>, Int>()
    private val decodedImages = ConcurrentHashMap<GlbImageData, DecodedImage>()
    private val submittedDecodes = Collections.synchronizedSet(Collections.newSetFromMap(IdentityHashMap<GlbImageData, Boolean>()))
    private val decodeExecutor = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "glb-tex-decode").apply { isDaemon = true }
    }
    private val charUniforms = HashMap<String, Int>(64)
    private val floorUniforms = HashMap<String, Int>(8)
    private val hairCapFlatA = FloatArray(HairCollider.CAPSULES.size * 3)
    private val hairCapFlatB = FloatArray(HairCollider.CAPSULES.size * 3)

    private var poreDetailUploaded = false
    private var hairMapUploaded = false
    private var uploadsThisFrame = 0
    private var scratchFloatBuf: FloatBuffer? = null
    private var scratchBoneBuf: FloatBuffer? = null
    private var scratchTexBuf: ByteBuffer? = null

    private val identityMat = QMath.mat4Identity()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.035f, 0.039f, 0.059f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)

        val samples = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_SAMPLES, samples, 0)
        msaaSamples = samples[0]

        // Compile only the lightweight floor shader on surface creation so the first swap
        // completes immediately without blocking window/surface synchronization.
        charProgram = 0
        charUniforms.clear()
        floorUniforms.clear()
        floorProgram = buildProgram(Shaders.FLOOR_VERTEX_SHADER, Shaders.FLOOR_FRAGMENT_SHADER)

        poreTexId = createPlaceholderNormalTexture()
        poreDetailUploaded = false
        Shaders.warmPoreTextureAsync()

        hairMapTexId = createPlaceholderHairTexture()
        hairMapUploaded = false
        Shaders.warmHairTextureAsync()

        boneTexId = createEmptyTexture()
        boneTexHeight = 0

        setupFloor()
        partBuffers.clear()
        textureCache.clear()
        lastFrameNs = SystemClock.elapsedRealtimeNanos()
    }

    fun release() {
        partBuffers.clear()
        textureCache.clear()
        decodedImages.clear()
        charUniforms.clear()
        floorUniforms.clear()
        charProgram = 0
        floorProgram = 0
        poreTexId = 0
        hairMapTexId = 0
        boneTexId = 0
        floorVao = 0
        floorVbo = 0
        decodeExecutor.shutdownNow()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = SystemClock.elapsedRealtimeNanos()
        val dt = ((now - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.1f)
        lastFrameNs = now
        uploadsThisFrame = 0

        // Ensure depth writes are enabled before clearing the depth buffer
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        scene.camera.updateMatrices(aspect)

        if (!scene.ready) {
            drawFloor(scene.camera.vpMatrix, floatArrayOf(0f, 0f))
            return
        }

        val snap = scene.tickAndSnapshot(dt)
        if (++statsTickCounter % 15 == 0) {
            onStatsUpdate?.invoke()
        }

        if (snap == null) {
            drawFloor(scene.camera.vpMatrix, floatArrayOf(0f, 0f))
            return
        }

        if (charProgram == 0) {
            charProgram = buildProgram(Shaders.CHARACTER_VERTEX_SHADER, Shaders.CHARACTER_FRAGMENT_SHADER)
            charUniforms.clear()
        }

        if (!poreDetailUploaded) {
            Shaders.cachedPoreBytes?.let { bytes ->
                uploadPoreTextureBytes(bytes)
                poreDetailUploaded = true
            }
        }
        if (!hairMapUploaded) {
            Shaders.cachedHairBytes?.let { bytes ->
                uploadHairMapTextureBytes(bytes)
                hairMapUploaded = true
            }
        }

        val camPos = scene.camera.eyePosition()

        // 1. Floor grid + contact shadow
        drawFloor(scene.camera.vpMatrix, snap.pelvisXZ)

        // 2. Character passes
        uploadBoneTexture(snap.boneMatrices, snap.boneCount)

        GLES30.glUseProgram(charProgram)
        GLES30.glUniformMatrix4fv(charLoc("uModel"), 1, false, identityMat, 0)
        GLES30.glUniformMatrix4fv(charLoc("uView"), 1, false, scene.camera.viewMatrix, 0)
        GLES30.glUniformMatrix4fv(charLoc("uProj"), 1, false, scene.camera.projMatrix, 0)
        GLES30.glUniform3f(charLoc("uCamPos"), camPos[0], camPos[1], camPos[2])

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boneTexId)
        GLES30.glUniform1i(charLoc("uBoneTex"), 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, poreTexId)
        GLES30.glUniform1i(charLoc("uPoreTex"), 3)
        GLES30.glUniform1i(charLoc("uHasPoreTex"), 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE6)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, hairMapTexId)
        GLES30.glUniform1i(charLoc("uHairMapTex"), 6)
        GLES30.glUniform1i(charLoc("uHasHairMapTex"), 1)

        GLES30.glUniform1f(charLoc("uCcPoreRepeat"), Shaders.PORE_REPEAT)
        GLES30.glUniform1f(charLoc("uCcPoreStrength"), Shaders.PORE_STRENGTH)
        GLES30.glUniform1f(charLoc("uCcSSS"), 1f)
        GLES30.glUniform1f(charLoc("uCcAreola"), snap.areolaStrength)
        GLES30.glUniform1f(charLoc("uCcRootTone"), 0.76f)
        GLES30.glUniform1f(charLoc("uCcTipTone"), 1.10f)
        GLES30.glUniform1f(charLoc("uCcGradLen"), 0.22f)
        GLES30.glUniform1f(charLoc("uCcHairline"), 0f)
        GLES30.glUniform1f(charLoc("uCcEdgeFade"), 0.012f)
        GLES30.glUniform1f(charLoc("uCcCatch"), 0.9f)
        val cLen = hypot(hypot(0.22, 0.3), 1.0).toFloat()
        GLES30.glUniform3f(charLoc("uCcCatchDir"), 0.22f / cLen, 0.3f / cLen, 1f / cLen)

        GLES30.glUniform3f(charLoc("uHairSwing"), snap.hairSwing[0], snap.hairSwing[1], snap.hairSwing[2])
        GLES30.glUniform3f(charLoc("uHairSwingFront"), snap.hairSwingFront[0], snap.hairSwingFront[1], snap.hairSwingFront[2])
        GLES30.glUniform3f(charLoc("uHairSwingSide"), snap.hairSwingSide[0], snap.hairSwingSide[1], snap.hairSwingSide[2])
        GLES30.glUniform1f(charLoc("uTime"), snap.elapsedTime)
        GLES30.glUniform1f(charLoc("uWindStrength"), snap.windStrength)

        GLES30.glUniform4f(charLoc("uScalpFade"), snap.scalpFade, snap.headCrownY, snap.hairlineHeight, 0f)
        val scalpHairLin = SettingsCodec.hexToLinear(snap.hairColorHex)
        GLES30.glUniform3f(charLoc("uScalpHairColor"), scalpHairLin[0], scalpHairLin[1], scalpHairLin[2])
        GLES30.glUniform4f(charLoc("uHairShaderParams"), snap.hairShine, 0.85f, 0.14f, 1.0f)

        // Pass A: Solid & standard cutout non-hair geometry (body, clothes, eyes, brows, lashes)
        for (item in snap.drawList) {
            val mat = item.part.material
            val isLateBlend = (mat.alphaMode == "BLEND" || mat.name == "Cornea")
            if (item.part.kind != "hair" && !isLateBlend) {
                drawPart(item, snap.hairCollideEnabled, hairPass = 0)
            }
        }

        // Pass B1 (CC4 Smart Hair Pass 1): Alpha Cutout Core (Depth Write ON, Blend OFF)
        if (msaaSamples > 0) {
            GLES30.glEnable(GLES30.GL_SAMPLE_ALPHA_TO_COVERAGE)
        }
        for (item in snap.drawList) {
            if (item.part.kind == "hair" && item.part.hairTier != HairCardBuilder.TIER_FLYAWAY) {
                drawPart(item, snap.hairCollideEnabled, hairPass = 1)
            }
        }
        if (msaaSamples > 0) {
            GLES30.glDisable(GLES30.GL_SAMPLE_ALPHA_TO_COVERAGE)
        }

        // Pass B2 (CC4 Smart Hair Pass 2): Feathered Strand Edges & Flyaways (Double-Sided, Depth Write OFF)
        for (item in snap.drawList) {
            if (item.part.kind == "hair") {
                drawPart(item, snap.hairCollideEnabled, hairPass = 2)
            }
        }

        // Pass C: Late transparent parts (Cornea, BLEND garments)
        for (item in snap.drawList) {
            val mat = item.part.material
            val isLateBlend = (mat.alphaMode == "BLEND" || mat.name == "Cornea")
            if (item.part.kind != "hair" && isLateBlend) {
                drawPart(item, snap.hairCollideEnabled, hairPass = 0)
            }
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawFloor(vp: FloatArray, charXZ: FloatArray) {
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        GLES30.glUseProgram(floorProgram)
        GLES30.glUniformMatrix4fv(floorLoc("uVP"), 1, false, vp, 0)
        GLES30.glUniform2f(floorLoc("uCharXZ"), charXZ[0], charXZ[1])
        GLES30.glBindVertexArray(floorVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    private fun drawPart(
        item: CharacterScene.RenderPartDrawData,
        hairCollideEnabled: Boolean,
        hairPass: Int
    ) {
        val part = item.part
        val mat = part.material
        val role = CharacterModel.materialRole(mat.name)
        val isCutout = role in setOf("hair", "brows", "lashes") || mat.alphaMode == "MASK"
        val isCornea = mat.name == "Cornea"
        val isBlend = when (hairPass) {
            1 -> false
            2 -> true
            else -> mat.alphaMode == "BLEND" || isCornea
        }
        val doubleSided = when {
            hairPass == 2 -> true
            else -> mat.doubleSided || role in setOf("hair", "brows", "lashes") || part.kind == "clothing"
        }

        if (doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)
        if (isBlend) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
        } else {
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
        }

        val proxy = item.proxy
        val buf = getOrCreateBuffers(part)

        val positions = item.positions
        val normals = item.normals

        if (proxy != null || !buf.uploadedProxy && buf.uploadedGeomRev != part.geomRevision || buf.uploadedProxy) {
            uploadFloatVbo(buf.posVbo, positions)
            uploadFloatVbo(buf.nrmVbo, normals)
            buf.uploadedGeomRev = part.geomRevision
            buf.uploadedProxy = (proxy != null)
        }

        if (buf.uploadedSkinRev != part.skinRevision) {
            val vCount = part.primitive.positions.size / 3
            val uvs = part.primitive.uvs ?: FloatArray(vCount * 2)
            val jArr = part.primitive.skinIndices?.let { FloatArray(it.size) { k -> it[k].toFloat() } } ?: FloatArray(vCount * 4)
            val wArr = part.primitive.skinWeights ?: FloatArray(vCount * 4) { k -> if (k % 4 == 0) 1f else 0f }
            val ccH = part.primitive.ccHair ?: FloatArray(vCount) { 0.1f }
            val ccE = part.primitive.ccEdge ?: FloatArray(vCount) { 1.0f }
            val cols = part.primitive.vertexColors ?: FloatArray(vCount * 4) { 1.0f }
            uploadStaticFloatVbo(buf.uvVbo, uvs)
            uploadStaticFloatVbo(buf.jointsVbo, jArr)
            uploadStaticFloatVbo(buf.weightsVbo, wArr)
            uploadStaticFloatVbo(buf.ccHairVbo, ccH)
            uploadStaticFloatVbo(buf.ccEdgeVbo, ccE)
            uploadStaticFloatVbo(buf.colorVbo, cols)
            buf.uploadedSkinRev = part.skinRevision
        }

        if (buf.uploadedIdxRev != part.indexRevision) {
            uploadIntIbo(buf.ibo, part.currentIndex)
            buf.indexCount = part.currentIndex.size
            buf.uploadedIdxRev = part.indexRevision
        }
        if (buf.indexCount == 0) return

        val isSkinned = if (proxy == null && part.primitive.skinIndices != null) 1 else 0
        GLES30.glUniform1i(charLoc("uIsSkinned"), isSkinned)

        // Hair collision uniforms (6 capsules: head, chest/neck, L/R collarbones, L/R upper arms)
        val hc = item.hairCollider
        val useHairCollide = (part.kind == "hair" && hairCollideEnabled && hc != null && hc.ok && proxy == null)
        GLES30.glUniform1i(charLoc("uIsHair"), if (part.kind == "hair") 1 else 0)
        GLES30.glUniform1i(charLoc("uHairPass"), hairPass)
        GLES30.glUniform1i(charLoc("uHairTier"), part.hairTier)
        GLES30.glUniform1f(charLoc("uHairCollide"), if (useHairCollide) 1f else 0f)
        if (useHairCollide) {
            val capCount = HairCollider.CAPSULES.size
            GLES30.glUniform1f(charLoc("uHairCollideFrom"), hc.collideFrom)
            GLES30.glUniform1f(charLoc("uHairCollideTo"), hc.collideTo)
            for (k in 0 until capCount) {
                hc.capA[k].copyInto(hairCapFlatA, k * 3)
                hc.capB[k].copyInto(hairCapFlatB, k * 3)
            }
            GLES30.glUniform3fv(charLoc("uCapA"), capCount, hairCapFlatA, 0)
            GLES30.glUniform3fv(charLoc("uCapB"), capCount, hairCapFlatB, 0)
            GLES30.glUniform1fv(charLoc("uCapR"), capCount, hc.radii, 0)
        }

        // Colors & Tint
        val gain = if (mat.tintGain > 0f) mat.tintGain else 1f
        val primaryLin = part.primaryHex?.let { SettingsCodec.hexToLinear(it) }
            ?: floatArrayOf(mat.baseColorFactor[0], mat.baseColorFactor[1], mat.baseColorFactor[2])
        val pR = primaryLin[0] * if (part.primaryHex != null) gain else 1f
        val pG = primaryLin[1] * if (part.primaryHex != null) gain else 1f
        val pB = primaryLin[2] * if (part.primaryHex != null) gain else 1f
        val alpha = if (isCornea) 0.14f else mat.baseColorFactor.getOrElse(3) { 1f }
        GLES30.glUniform4f(charLoc("uBaseColor"), pR, pG, pB, alpha)

        val secLin = part.secondaryHex?.let { SettingsCodec.hexToLinear(it) } ?: floatArrayOf(1f, 1f, 1f)
        GLES30.glUniform3f(charLoc("uSecondaryColor"), secLin[0] * gain, secLin[1] * gain, secLin[2] * gain)

        GLES30.glUniform1f(charLoc("uRoughness"), if (isCornea) 0.08f else mat.roughness)
        GLES30.glUniform1f(charLoc("uMetalness"), mat.metalness)
        GLES30.glUniform1f(charLoc("uNormalScale"), mat.normalScale)
        val effectiveCutoff = when {
            hairPass == 1 || hairPass == 2 -> maxOf(mat.alphaCutoff, 0.54f)
            isCutout -> maxOf(mat.alphaCutoff, 0.38f)
            else -> 0f
        }
        GLES30.glUniform1f(charLoc("uAlphaCutoff"), effectiveCutoff)
        GLES30.glUniform1i(charLoc("uAlphaMode"), when {
            hairPass == 2 -> 2
            hairPass == 1 -> 1
            isBlend -> 2
            isCutout -> 1
            else -> 0
        })
        GLES30.glUniform1i(charLoc("uDoubleSided"), if (doubleSided) 1 else 0)

        val matKind = when {
            isCornea -> 4
            role == "skin" -> 1
            role == "hair" || part.kind == "hair" -> 2
            part.kind == "clothing" -> 3
            else -> 0
        }
        GLES30.glUniform1i(charLoc("uMatKind"), matKind)
        GLES30.glUniform1f(charLoc("uCcInvGain"), 1f / gain)
        GLES30.glUniform1f(charLoc("uCcLining"), mat.tintLining.coerceIn(0f, 1f))
        GLES30.glUniform1i(charLoc("uPatternMode"), part.patternMode)
        GLES30.glUniform1f(charLoc("uPatternScale"), part.patternScale)
        val gb = part.garmentBounds
        GLES30.glUniform4f(charLoc("uGarmentBounds"), gb.minY, gb.height, gb.torsoHalfW, gb.centerZ)

        // Textures (use coverage-preserving mipmaps on hair/cutout base textures so strands never fade at distance)
        bindGlbTexture(part, mat.baseColorTexIndex, 0, true, isCutout || part.kind == "hair", "uHasBaseTex", "uBaseTex")
        bindGlbTexture(part, mat.normalTexIndex, 2, false, false, "uHasNormalTex", "uNormalTex")
        bindGlbTexture(part, mat.ccRegionsTexIndex, 4, false, false, "uHasRegionsTex", "uRegionsTex")
        bindGlbTexture(part, mat.ccMaskTexIndex, 5, false, false, "uHasMaskTex", "uMaskTex")

        GLES30.glBindVertexArray(buf.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, buf.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun bindGlbTexture(
        part: SceneMeshPart,
        texIdx: Int?,
        unit: Int,
        srgb: Boolean,
        preserveAlphaMip: Boolean,
        hasUniform: String,
        samplerUniform: String
    ) {
        val imgIdx = texIdx?.let { part.textures.getOrNull(it)?.imageIndex }
        val img = imgIdx?.let { part.images.getOrNull(it) }
        if (img == null || img.bytes.isEmpty()) {
            GLES30.glUniform1i(charLoc(hasUniform), 0)
            return
        }
        val key = Triple(img, srgb, preserveAlphaMip)
        var glTex = textureCache[key]
        if (glTex == null) {
            val decoded = decodedImages[img]
            if (decoded == null) {
                scheduleImageDecode(img)
                GLES30.glUniform1i(charLoc(hasUniform), 0)
                return
            }
            if (uploadsThisFrame >= 2) {
                GLES30.glUniform1i(charLoc(hasUniform), 0)
                return
            }
            glTex = uploadDecodedTexture(decoded, srgb, preserveAlphaMip)
            uploadsThisFrame++
            textureCache[key] = glTex
            decodedImages.remove(img)
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTex)
        GLES30.glUniform1i(charLoc(hasUniform), 1)
        GLES30.glUniform1i(charLoc(samplerUniform), unit)
    }

    private fun scheduleImageDecode(img: GlbImageData) {
        val firstSubmit = synchronized(submittedDecodes) {
            if (submittedDecodes.contains(img)) false else {
                submittedDecodes.add(img)
                true
            }
        }
        if (!firstSubmit) return
        decodeExecutor.execute {
            decodeGlbImage(img)?.let { decodedImages[img] = it }
        }
    }

    private fun decodeGlbImage(img: GlbImageData): DecodedImage? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size, boundsOpts)
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while (maxDim / sample > 2048) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size, decodeOpts) ?: return null
        val argb = if (bmp.config != Bitmap.Config.ARGB_8888) {
            bmp.copy(Bitmap.Config.ARGB_8888, false).also { bmp.recycle() }
        } else bmp

        val w = argb.width
        val h = argb.height
        val buf = ByteBuffer.allocate(w * h * 4)
        argb.copyPixelsToBuffer(buf)
        argb.recycle()
        return DecodedImage(w, h, buf.array())
    }

    private fun uploadDecodedTexture(decoded: DecodedImage, srgb: Boolean, preserveAlphaMip: Boolean): Int {
        val id = createEmptyTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val internalFmt = if (srgb) GLES30.GL_SRGB8_ALPHA8 else GLES30.GL_RGBA8
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)

        if (preserveAlphaMip) {
            uploadRgbaWithAlphaMipPreservation(id, decoded.width, decoded.height, internalFmt, decoded.rgbaBytes)
        } else {
            val size = decoded.rgbaBytes.size
            val bb = scratchTexBuf?.takeIf { it.capacity() >= size }
                ?: ByteBuffer.allocateDirect(size).also { scratchTexBuf = it }
            bb.clear()
            bb.put(decoded.rgbaBytes)
            bb.position(0)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, internalFmt,
                decoded.width, decoded.height, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bb
            )
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        }
        return id
    }

    /**
     * Generates coverage-preserving alpha mipmaps so thin hair strands do not average out
     * and disappear at grazing angles or camera distances.
     */
    private fun uploadRgbaWithAlphaMipPreservation(
        texId: Int,
        width: Int,
        height: Int,
        internalFmt: Int,
        level0Bytes: ByteArray
    ) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        var curW = width
        var curH = height
        var curBytes = level0Bytes
        var level = 0
        while (true) {
            val bb = scratchTexBuf?.takeIf { it.capacity() >= curBytes.size }
                ?: ByteBuffer.allocateDirect(curBytes.size).also { scratchTexBuf = it }
            bb.clear()
            bb.put(curBytes)
            bb.position(0)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, level, internalFmt,
                curW, curH, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bb
            )
            if (curW <= 1 && curH <= 1) break
            val nextW = max(1, curW shr 1)
            val nextH = max(1, curH shr 1)
            val nextBytes = ByteArray(nextW * nextH * 4)
            for (y in 0 until nextH) {
                val sy0 = min(y * 2, curH - 1)
                val sy1 = min(sy0 + 1, curH - 1)
                for (x in 0 until nextW) {
                    val sx0 = min(x * 2, curW - 1)
                    val sx1 = min(sx0 + 1, curW - 1)
                    val i00 = (sy0 * curW + sx0) * 4
                    val i10 = (sy0 * curW + sx1) * 4
                    val i01 = (sy1 * curW + sx0) * 4
                    val i11 = (sy1 * curW + sx1) * 4

                    val dst = (y * nextW + x) * 4
                    for (c in 0 until 3) {
                        val v = ((curBytes[i00 + c].toInt() and 0xFF) +
                            (curBytes[i10 + c].toInt() and 0xFF) +
                            (curBytes[i01 + c].toInt() and 0xFF) +
                            (curBytes[i11 + c].toInt() and 0xFF)) ushr 2
                        nextBytes[dst + c] = v.toByte()
                    }
                    val a00 = curBytes[i00 + 3].toInt() and 0xFF
                    val a10 = curBytes[i10 + 3].toInt() and 0xFF
                    val a01 = curBytes[i01 + 3].toInt() and 0xFF
                    val a11 = curBytes[i11 + 3].toInt() and 0xFF
                    val aAvg = (a00 + a10 + a01 + a11) * 0.25f
                    val aMax = max(max(a00, a10), max(a01, a11)).toFloat()
                    // Blend average & max to preserve thin strand coverage across mip levels
                    val preserved = (aAvg * 0.58f + aMax * 0.45f).roundToInt().coerceIn(0, 255)
                    nextBytes[dst + 3] = preserved.toByte()
                }
            }
            curBytes = nextBytes
            curW = nextW
            curH = nextH
            level++
        }
    }

    private fun createPlaceholderNormalTexture(): Int {
        val bb = ByteBuffer.allocateDirect(4).apply {
            put(128.toByte())
            put(128.toByte())
            put(255.toByte())
            put(128.toByte())
            position(0)
        }
        val id = createEmptyTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bb)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        return id
    }

    private fun createPlaceholderHairTexture(): Int {
        val bb = ByteBuffer.allocateDirect(4).apply {
            put(128.toByte())
            put(255.toByte())
            put(128.toByte())
            put(255.toByte())
            position(0)
        }
        val id = createEmptyTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bb)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        return id
    }

    private fun uploadPoreTextureBytes(bytes: ByteArray) {
        val bb = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); position(0) }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, poreTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
            Shaders.PORE_SIZE, Shaders.PORE_SIZE, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bb
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    }

    private fun uploadHairMapTextureBytes(bytes: ByteArray) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, hairMapTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        uploadRgbaWithAlphaMipPreservation(
            hairMapTexId,
            Shaders.HAIR_TEX_SIZE,
            Shaders.HAIR_TEX_SIZE,
            GLES30.GL_RGBA8,
            bytes
        )
    }

    private fun uploadBoneTexture(mats: FloatArray, boneCount: Int) {
        if (boneCount <= 0) return
        val needed = boneCount * 16
        val fb = scratchBoneBuf?.takeIf { it.capacity() >= needed }
            ?: ByteBuffer.allocateDirect(needed * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { scratchBoneBuf = it }
        fb.clear()
        fb.put(mats, 0, needed)
        fb.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boneTexId)
        if (boneTexHeight != boneCount) {
            boneTexHeight = boneCount
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA32F, 4, boneCount, 0,
                GLES30.GL_RGBA, GLES30.GL_FLOAT, fb
            )
        } else {
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D, 0, 0, 0, 4, boneCount,
                GLES30.GL_RGBA, GLES30.GL_FLOAT, fb
            )
        }
    }

    private fun getOrCreateBuffers(part: SceneMeshPart): GlPartBuffers {
        partBuffers[part.key]?.let { return it }

        val vaoArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        val vboArr = IntArray(9)
        GLES30.glGenBuffers(9, vboArr, 0)

        val vao = vaoArr[0]
        val posVbo = vboArr[0]
        val nrmVbo = vboArr[1]
        val uvVbo = vboArr[2]
        val jointsVbo = vboArr[3]
        val weightsVbo = vboArr[4]
        val ccHairVbo = vboArr[5]
        val ccEdgeVbo = vboArr[6]
        val colorVbo = vboArr[7]
        val ibo = vboArr[8]

        val p = part.primitive
        val vCount = p.positions.size / 3

        GLES30.glBindVertexArray(vao)

        // 0: Position (dynamic)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, posVbo)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(0)

        // 1: Normal (dynamic)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, nrmVbo)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(1)

        // 2: UV
        val uvs = p.uvs ?: FloatArray(vCount * 2)
        uploadStaticFloatVbo(uvVbo, uvs)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(2)

        // 3: JOINTS_0 (as float4 for clean shader binding)
        val joints = p.skinIndices?.let { FloatArray(it.size) { k -> it[k].toFloat() } } ?: FloatArray(vCount * 4)
        uploadStaticFloatVbo(jointsVbo, joints)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(3)

        // 4: WEIGHTS_0
        val weights = p.skinWeights ?: FloatArray(vCount * 4) { k -> if (k % 4 == 0) 1f else 0f }
        uploadStaticFloatVbo(weightsVbo, weights)
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(4)

        // 5: _CCHAIR
        val ccHair = p.ccHair ?: FloatArray(vCount) { 0.1f }
        uploadStaticFloatVbo(ccHairVbo, ccHair)
        GLES30.glVertexAttribPointer(5, 1, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(5)

        // 6: _CCEDGE
        val ccEdge = p.ccEdge ?: FloatArray(vCount) { 1.0f }
        uploadStaticFloatVbo(ccEdgeVbo, ccEdge)
        GLES30.glVertexAttribPointer(6, 1, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(6)

        // 7: COLOR_0 RGBA (R=AO, G=PhysicsPin, B=Tier, A=EdgeSoftness)
        val cols = p.vertexColors ?: FloatArray(vCount * 4) { 1.0f }
        uploadStaticFloatVbo(colorVbo, cols)
        GLES30.glVertexAttribPointer(7, 4, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(7)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBindVertexArray(0)

        return GlPartBuffers(vao, posVbo, nrmVbo, uvVbo, jointsVbo, weightsVbo, ccHairVbo, ccEdgeVbo, colorVbo, ibo).also {
            partBuffers[part.key] = it
        }
    }

    private fun uploadStaticFloatVbo(vbo: Int, data: FloatArray) {
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        bb.put(data).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, bb, GLES30.GL_STATIC_DRAW)
    }

    private fun uploadFloatVbo(vbo: Int, data: FloatArray) {
        val fb = scratchFloatBuf?.takeIf { it.capacity() >= data.size }
            ?: ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { scratchFloatBuf = it }
        fb.clear()
        fb.put(data)
        fb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, fb, GLES30.GL_DYNAMIC_DRAW)
    }

    private fun uploadIntIbo(ibo: Int, data: IntArray) {
        val ib: IntBuffer = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        ib.put(data).position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.size * 4, ib, GLES30.GL_STATIC_DRAW)
    }

    private fun setupFloor() {
        val quad = floatArrayOf(
            -3f, 0.001f, -3f,
            -3f, 0.001f, 3f,
            3f, 0.001f, -3f,
            3f, 0.001f, 3f
        )
        val vaoArr = IntArray(1)
        val vboArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(1, vboArr, 0)
        floorVao = vaoArr[0]
        floorVbo = vboArr[0]

        val fb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(quad).position(0)

        GLES30.glBindVertexArray(floorVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, floorVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glBindVertexArray(0)
    }

    private fun createEmptyTexture(): Int {
        val t = IntArray(1)
        GLES30.glGenTextures(1, t, 0)
        return t[0]
    }

    private fun charLoc(name: String): Int =
        charUniforms.getOrPut(name) { GLES30.glGetUniformLocation(charProgram, name) }

    private fun floorLoc(name: String): Int =
        floorUniforms.getOrPut(name) { GLES30.glGetUniformLocation(floorProgram, name) }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog)
            GLES30.glDeleteProgram(prog)
            throw RuntimeException("GL program link failed: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val sh = GLES30.glCreateShader(type)
        GLES30.glShaderSource(sh, src)
        GLES30.glCompileShader(sh)
        val status = IntArray(1)
        GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(sh)
            GLES30.glDeleteShader(sh)
            throw RuntimeException("GL shader compile failed: $log")
        }
        return sh
    }
}
