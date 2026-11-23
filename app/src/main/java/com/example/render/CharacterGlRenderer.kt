package com.example.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.example.core.character.CharacterModel
import com.example.core.gltf.GlbImageData
import com.example.core.gltf.SettingsCodec
import com.example.core.math.QMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot

class CharacterGlRenderer(
    private val scene: CharacterScene,
    private val onStatsUpdate: (() -> Unit)? = null
) : GLSurfaceView.Renderer {

    private var charProgram = 0
    private var floorProgram = 0
    private var poreTexId = 0
    private var boneTexId = 0
    private var boneTexHeight = 0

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
        val ibo: Int,
        var uploadedGeomRev: Int = -1,
        var uploadedIdxRev: Int = -1,
        var uploadedProxy: Boolean = false,
        var indexCount: Int = 0
    )

    private val partBuffers = HashMap<String, GlPartBuffers>()
    private val textureCache = HashMap<Pair<GlbImageData, Boolean>, Int>()
    private var scratchFloatBuf: FloatBuffer? = null
    private var scratchBoneBuf: FloatBuffer? = null

    private val identityMat = QMath.mat4Identity()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.165f, 0.176f, 0.204f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)

        charProgram = buildProgram(Shaders.CHARACTER_VERTEX_SHADER, Shaders.CHARACTER_FRAGMENT_SHADER)
        floorProgram = buildProgram(Shaders.FLOOR_VERTEX_SHADER, Shaders.FLOOR_FRAGMENT_SHADER)

        poreTexId = createPoreTexture()
        boneTexId = createEmptyTexture()
        boneTexHeight = 0

        setupFloor()
        partBuffers.clear()
        textureCache.clear()
        lastFrameNs = SystemClock.elapsedRealtimeNanos()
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

        scene.tick(dt)
        if (++statsTickCounter % 15 == 0) {
            onStatsUpdate?.invoke()
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        scene.camera.updateMatrices(aspect)

        val camPos = scene.camera.eyePosition()
        val pelvisXZ = scene.pelvisXZ()

        // 1. Floor grid + contact shadow
        drawFloor(scene.camera.vpMatrix, pelvisXZ)

        // 2. Character passes (sorted: opaque -> alpha-cutout -> transparent/cornea)
        val drawList = synchronized(scene.lock) {
            if (!scene.ready) return
            val skel = scene.skeleton ?: return
            uploadBoneTexture(skel.skinMatrices, skel.bones.size)
            scene.visiblePartsSnapshot().sortedBy { partSortOrder(it) }
        }

        GLES30.glUseProgram(charProgram)
        GLES30.glUniformMatrix4fv(loc(charProgram, "uModel"), 1, false, identityMat, 0)
        GLES30.glUniformMatrix4fv(loc(charProgram, "uView"), 1, false, scene.camera.viewMatrix, 0)
        GLES30.glUniformMatrix4fv(loc(charProgram, "uProj"), 1, false, scene.camera.projMatrix, 0)
        GLES30.glUniform3f(loc(charProgram, "uCamPos"), camPos[0], camPos[1], camPos[2])

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boneTexId)
        GLES30.glUniform1i(loc(charProgram, "uBoneTex"), 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, poreTexId)
        GLES30.glUniform1i(loc(charProgram, "uPoreTex"), 3)
        GLES30.glUniform1i(loc(charProgram, "uHasPoreTex"), 1)
        GLES30.glUniform1f(loc(charProgram, "uCcPoreRepeat"), Shaders.PORE_REPEAT)
        GLES30.glUniform1f(loc(charProgram, "uCcPoreStrength"), Shaders.PORE_STRENGTH)
        GLES30.glUniform1f(loc(charProgram, "uCcSSS"), 1f)
        GLES30.glUniform1f(loc(charProgram, "uCcAreola"), CharacterModel.areolaStrength(scene.values["gender"] ?: 1f))
        GLES30.glUniform1f(loc(charProgram, "uCcRootTone"), 0.78f)
        GLES30.glUniform1f(loc(charProgram, "uCcTipTone"), 1.08f)
        GLES30.glUniform1f(loc(charProgram, "uCcGradLen"), 0.22f)
        GLES30.glUniform1f(loc(charProgram, "uCcHairline"), 0f)
        GLES30.glUniform1f(loc(charProgram, "uCcEdgeFade"), 0.012f)
        GLES30.glUniform1f(loc(charProgram, "uCcCatch"), 0.9f)
        val cLen = hypot(hypot(0.22, 0.3), 1.0).toFloat()
        GLES30.glUniform3f(loc(charProgram, "uCcCatchDir"), 0.22f / cLen, 0.3f / cLen, 1f / cLen)

        for (part in drawList) {
            drawPart(part)
        }
    }

    private fun partSortOrder(p: SceneMeshPart): Int = when {
        p.material.name == "Cornea" -> 3
        p.material.alphaMode == "BLEND" -> 2
        p.kind in setOf("hair", "brows", "lashes") || p.material.alphaMode == "MASK" -> 1
        else -> 0
    }

    private fun drawFloor(vp: FloatArray, charXZ: FloatArray) {
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(floorProgram)
        GLES30.glUniformMatrix4fv(loc(floorProgram, "uVP"), 1, false, vp, 0)
        GLES30.glUniform2f(loc(floorProgram, "uCharXZ"), charXZ[0], charXZ[1])
        GLES30.glBindVertexArray(floorVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    private fun drawPart(part: SceneMeshPart) {
        val mat = part.material
        val role = CharacterModel.materialRole(mat.name)
        val isCutout = role in setOf("hair", "brows", "lashes") || mat.alphaMode == "MASK"
        val isCornea = mat.name == "Cornea"
        val isBlend = mat.alphaMode == "BLEND" || isCornea
        val doubleSided = mat.doubleSided || role in setOf("hair", "brows", "lashes") || part.kind == "clothing"

        if (doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)
        if (isBlend) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
        } else {
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
        }

        val proxy = scene.clothProxyFor(part)
        val buf = getOrCreateBuffers(part)

        val positions = proxy?.positions ?: part.morphedPositions
        val normals = proxy?.normals ?: part.morphedNormals ?: part.morphedPositions

        if (proxy != null || !buf.uploadedProxy && buf.uploadedGeomRev != part.geomRevision || buf.uploadedProxy) {
            uploadFloatVbo(buf.posVbo, positions)
            uploadFloatVbo(buf.nrmVbo, normals)
            buf.uploadedGeomRev = part.geomRevision
            buf.uploadedProxy = (proxy != null)
        }

        if (buf.uploadedIdxRev != part.indexRevision) {
            uploadIntIbo(buf.ibo, part.currentIndex)
            buf.indexCount = part.currentIndex.size
            buf.uploadedIdxRev = part.indexRevision
        }
        if (buf.indexCount == 0) return

        val isSkinned = if (proxy == null && part.primitive.skinIndices != null) 1 else 0
        GLES30.glUniform1i(loc(charProgram, "uIsSkinned"), isSkinned)

        // Hair collision uniforms
        val hc = if (part.kind == "hair") synchronized(scene.lock) { scene.hairColliders[part] } else null
        val useHairCollide = (part.kind == "hair" && scene.hairCollideEnabled && hc != null && hc.ok && proxy == null)
        GLES30.glUniform1i(loc(charProgram, "uIsHair"), if (part.kind == "hair") 1 else 0)
        GLES30.glUniform1f(loc(charProgram, "uHairCollide"), if (useHairCollide) 1f else 0f)
        if (useHairCollide && hc != null) {
            GLES30.glUniform1f(loc(charProgram, "uHairCollideFrom"), hc.collideFrom)
            GLES30.glUniform1f(loc(charProgram, "uHairCollideTo"), hc.collideTo)
            val flatA = FloatArray(9)
            val flatB = FloatArray(9)
            for (k in 0 until 3) {
                hc.capA[k].copyInto(flatA, k * 3)
                hc.capB[k].copyInto(flatB, k * 3)
            }
            GLES30.glUniform3fv(loc(charProgram, "uCapA"), 3, flatA, 0)
            GLES30.glUniform3fv(loc(charProgram, "uCapB"), 3, flatB, 0)
            GLES30.glUniform1fv(loc(charProgram, "uCapR"), 3, hc.radii, 0)
        }

        // Colors & Tint
        val gain = if (mat.tintGain > 0f) mat.tintGain else 1f
        val primaryLin = part.primaryHex?.let { SettingsCodec.hexToLinear(it) }
            ?: floatArrayOf(mat.baseColorFactor[0], mat.baseColorFactor[1], mat.baseColorFactor[2])
        val pR = primaryLin[0] * if (part.primaryHex != null) gain else 1f
        val pG = primaryLin[1] * if (part.primaryHex != null) gain else 1f
        val pB = primaryLin[2] * if (part.primaryHex != null) gain else 1f
        val alpha = if (isCornea) 0.14f else mat.baseColorFactor.getOrElse(3) { 1f }
        GLES30.glUniform4f(loc(charProgram, "uBaseColor"), pR, pG, pB, alpha)

        val secLin = part.secondaryHex?.let { SettingsCodec.hexToLinear(it) } ?: floatArrayOf(1f, 1f, 1f)
        GLES30.glUniform3f(loc(charProgram, "uSecondaryColor"), secLin[0] * gain, secLin[1] * gain, secLin[2] * gain)

        GLES30.glUniform1f(loc(charProgram, "uRoughness"), if (isCornea) 0.08f else mat.roughness)
        GLES30.glUniform1f(loc(charProgram, "uMetalness"), mat.metalness)
        GLES30.glUniform1f(loc(charProgram, "uNormalScale"), mat.normalScale)
        GLES30.glUniform1f(loc(charProgram, "uAlphaCutoff"), if (isCutout) maxOf(mat.alphaCutoff, 0.38f) else 0f)
        GLES30.glUniform1i(loc(charProgram, "uAlphaMode"), when {
            isBlend -> 2
            isCutout -> 1
            else -> 0
        })
        GLES30.glUniform1i(loc(charProgram, "uDoubleSided"), if (doubleSided) 1 else 0)

        val matKind = when {
            isCornea -> 4
            role == "skin" -> 1
            role == "hair" -> 2
            part.kind == "clothing" -> 3
            else -> 0
        }
        GLES30.glUniform1i(loc(charProgram, "uMatKind"), matKind)
        GLES30.glUniform1f(loc(charProgram, "uCcInvGain"), 1f / gain)
        GLES30.glUniform1f(loc(charProgram, "uCcLining"), mat.tintLining.coerceIn(0f, 1f))

        // Textures
        bindGlbTexture(part, mat.baseColorTexIndex, 0, true, "uHasBaseTex", "uBaseTex")
        bindGlbTexture(part, mat.normalTexIndex, 2, false, "uHasNormalTex", "uNormalTex")
        bindGlbTexture(part, mat.ccRegionsTexIndex, 4, false, "uHasRegionsTex", "uRegionsTex")
        bindGlbTexture(part, mat.ccMaskTexIndex, 5, false, "uHasMaskTex", "uMaskTex")

        GLES30.glBindVertexArray(buf.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, buf.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun bindGlbTexture(
        part: SceneMeshPart,
        texIdx: Int?,
        unit: Int,
        srgb: Boolean,
        hasUniform: String,
        samplerUniform: String
    ) {
        val imgIdx = texIdx?.let { part.textures.getOrNull(it)?.imageIndex }
        val img = imgIdx?.let { part.images.getOrNull(it) }
        if (img == null || img.bytes.isEmpty()) {
            GLES30.glUniform1i(loc(charProgram, hasUniform), 0)
            return
        }
        val glTex = textureCache.getOrPut(img to srgb) { uploadImageTexture(img, srgb) }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTex)
        GLES30.glUniform1i(loc(charProgram, hasUniform), 1)
        GLES30.glUniform1i(loc(charProgram, samplerUniform), unit)
    }

    private fun uploadImageTexture(img: GlbImageData, srgb: Boolean): Int {
        val bmp = BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size) ?: return 0
        val argb = if (bmp.config != Bitmap.Config.ARGB_8888) {
            bmp.copy(Bitmap.Config.ARGB_8888, false).also { bmp.recycle() }
        } else bmp

        val w = argb.width
        val h = argb.height
        val bb = ByteBuffer.allocateDirect(w * h * 4)
        argb.copyPixelsToBuffer(bb)
        bb.position(0)
        argb.recycle()

        val id = createEmptyTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val internalFmt = if (srgb) GLES30.GL_SRGB8_ALPHA8 else GLES30.GL_RGBA8
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bb)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return id
    }

    private fun createPoreTexture(): Int {
        val bytes = Shaders.makePoreTextureBytes(Shaders.PORE_SIZE, 11)
        val bb = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); position(0) }
        val id = createEmptyTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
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
        return id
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
        val vboArr = IntArray(8)
        GLES30.glGenBuffers(8, vboArr, 0)

        val vao = vaoArr[0]
        val posVbo = vboArr[0]
        val nrmVbo = vboArr[1]
        val uvVbo = vboArr[2]
        val jointsVbo = vboArr[3]
        val weightsVbo = vboArr[4]
        val ccHairVbo = vboArr[5]
        val ccEdgeVbo = vboArr[6]
        val ibo = vboArr[7]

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

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBindVertexArray(0)

        return GlPartBuffers(vao, posVbo, nrmVbo, uvVbo, jointsVbo, weightsVbo, ccHairVbo, ccEdgeVbo, ibo).also {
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

    private fun loc(prog: Int, name: String): Int = GLES30.glGetUniformLocation(prog, name)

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
