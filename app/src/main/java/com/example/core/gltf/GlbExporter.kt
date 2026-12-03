package com.example.core.gltf

import com.example.core.animation.Animator
import com.example.core.animation.Clips
import com.example.core.animation.HumanoidBinder
import com.example.core.animation.Rig
import com.example.core.animation.SkeletonInstance
import com.example.core.character.AssetLicenseEntry
import com.example.core.character.CharacterModel
import com.example.core.character.ClothConfig
import com.example.core.character.ClothingCatalog
import com.example.core.character.HairManifest
import com.example.core.simulation.BreastPhysics
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

data class ProcessedTexture(val bytes: ByteArray, val mimeType: String)

interface TextureImageProcessor {
    fun processTexture(
        imageBytes: ByteArray,
        mimeType: String,
        maxSize: Int,
        plan: TintPlan,
        maskBytes: ByteArray?,
        forcePng: Boolean
    ): ProcessedTexture
}

data class ExportPartInput(
    val name: String,
    val kind: String,
    val visible: Boolean,
    val covered: Boolean = false,
    val clothingId: String? = null,
    val clothingSlot: String? = null,
    val clothingLayer: Int = 0,
    val clothConfig: ClothConfig? = null,
    val primitive: GlbPrimitiveData,
    val fullIndex: IntArray,
    val filteredIndex: IntArray,
    val material: GlbMaterialData,
    val primaryHex: String? = null,
    val secondaryHex: String? = null,
    val textures: List<GlbTextureData> = emptyList(),
    val images: List<GlbImageData> = emptyList()
)

data class ExportCharacterInput(
    val settings: CharacterSettings,
    val options: ExportOptions,
    val values: Map<String, Float>,
    val skeleton: SkeletonInstance,
    val humanoid: HumanoidBinder?,
    val parts: List<ExportPartInput>,
    val bodyZones: Map<String, Int> = emptyMap(),
    val hiddenZones: List<String> = emptyList(),
    val bodyJiggleJson: JsonObject? = null,
    val breastScale: Float? = null,
    val breastSupport: Float? = null,
    val assetLicenses: List<AssetLicenseEntry> = emptyList(),
    val hairManifest: HairManifest? = null,
    val clothingCatalog: ClothingCatalog? = null,
    val textureProcessor: TextureImageProcessor,
    val onProgress: (Float, String) -> Unit = { _, _ -> }
)

object GlbExporter {
    private const val FLOAT = 5126
    private const val USHORT = 5123
    private const val UINT = 5125

    private val jsonCodec = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun pad4(n: Int): Int = (n + 3) and 3.inv()

    private class BinBuilder {
        private val baos = ByteArrayOutputStream()
        private val views = ArrayList<JsonObject>()
        private val accessors = ArrayList<JsonObject>()

        fun addView(bytes: ByteArray, target: Int? = null, byteStride: Int? = null): Int {
            val cur = baos.size()
            val pad = (4 - (cur % 4)) % 4
            repeat(pad) { baos.write(0) }
            val off = baos.size()
            baos.write(bytes)
            val idx = views.size
            views.add(buildJsonObject {
                put("buffer", 0)
                put("byteOffset", off)
                put("byteLength", bytes.size)
                if (target != null) put("target", target)
                if (byteStride != null) put("byteStride", byteStride)
            })
            return idx
        }

        fun addFloatAccessor(
            data: FloatArray,
            type: String,
            compCount: Int,
            target: Int? = null,
            computeMinMax: Boolean = false
        ): Int {
            val b = ByteArray(data.size * 4)
            val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            for (i in data.indices) bb.putFloat(i * 4, data[i])
            val bv = addView(b, target = target)
            val count = data.size / compCount
            val accIdx = accessors.size
            accessors.add(buildJsonObject {
                put("bufferView", bv)
                put("componentType", FLOAT)
                put("count", count)
                put("type", type)
                if (computeMinMax && count > 0) {
                    val minV = FloatArray(compCount) { Float.POSITIVE_INFINITY }
                    val maxV = FloatArray(compCount) { Float.NEGATIVE_INFINITY }
                    for (i in 0 until count) {
                        for (c in 0 until compCount) {
                            val v = data[i * compCount + c]
                            if (v < minV[c]) minV[c] = v
                            if (v > maxV[c]) maxV[c] = v
                        }
                    }
                    put("min", buildJsonArray { for (v in minV) add(JsonPrimitive(v)) })
                    put("max", buildJsonArray { for (v in maxV) add(JsonPrimitive(v)) })
                }
            })
            return accIdx
        }

        fun addUShort4Accessor(data: IntArray, target: Int? = null): Int {
            val b = ByteArray(data.size * 2)
            val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            for (i in data.indices) bb.putShort(i * 2, data[i].coerceIn(0, 65535).toShort())
            val bv = addView(b, target = target)
            val accIdx = accessors.size
            accessors.add(buildJsonObject {
                put("bufferView", bv)
                put("componentType", USHORT)
                put("count", data.size / 4)
                put("type", "VEC4")
            })
            return accIdx
        }

        fun addIndexAccessor(indices: IntArray): Int {
            val useUInt = indices.any { it >= 65535 }
            val b = if (useUInt) {
                ByteArray(indices.size * 4).also { arr ->
                    val bb = ByteBuffer.wrap(arr).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in indices.indices) bb.putInt(i * 4, indices[i])
                }
            } else {
                ByteArray(indices.size * 2).also { arr ->
                    val bb = ByteBuffer.wrap(arr).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in indices.indices) bb.putShort(i * 2, indices[i].toShort())
                }
            }
            val bv = addView(b, target = 34963)
            val accIdx = accessors.size
            accessors.add(buildJsonObject {
                put("bufferView", bv)
                put("componentType", if (useUInt) UINT else USHORT)
                put("count", indices.size)
                put("type", "SCALAR")
            })
            return accIdx
        }

        fun viewsJson(): JsonArray = JsonArray(views)
        fun accessorsJson(): JsonArray = JsonArray(accessors)
        fun buildBin(): ByteArray {
            val pad = (4 - (baos.size() % 4)) % 4
            repeat(pad) { baos.write(0) }
            return baos.toByteArray()
        }
    }

    private data class PrepMorph(val name: String, val w: Float, val pos: FloatArray, val nrm: FloatArray?)

    private data class PrepPrim(
        val part: ExportPartInput,
        val vertexCount: Int,
        val index: IntArray,
        val pos: FloatArray,
        val nrm: FloatArray?,
        val uv: FloatArray?,
        val joints: IntArray?,
        val weights: FloatArray?,
        val ccZone: FloatArray?,
        val clothPin: FloatArray?,
        val color0: FloatArray?,
        val color0Comps: Int,
        val targets: List<PrepMorph>
    )

    private fun prepGeometry(
        part: ExportPartInput,
        o: ExportOptions,
        infl: Map<String, Float>,
        breasts: Boolean
    ): PrepPrim {
        val g = part.primitive
        val n = g.positions.size / 3
        val pos = g.positions.copyOf()
        val nrm = g.normals?.copyOf()
        val names = g.targetNames
        val keep = ArrayList<Triple<String, Int, Float>>()

        for (i in g.morphPos.indices) {
            val name = names.getOrElse(i) { "target_$i" }
            val w = infl[name] ?: 0f
            if (o.shape == "baked") {
                if (w != 0f) {
                    val dp = g.morphPos[i]
                    for (k in pos.indices) pos[k] += w * dp[k]
                    val dn = g.morphNrm.getOrNull(i)
                    if (nrm != null && dn != null) {
                        for (k in nrm.indices) nrm[k] += w * dn[k]
                    }
                }
                if (o.dynamicMorphs && SettingsCodec.dynamicMorph(name, breasts)) {
                    keep.add(Triple(name, i, 0f))
                }
            } else {
                keep.add(Triple(name, i, if (SettingsCodec.dynamicMorph(name, true)) 0f else w))
            }
        }
        if (nrm != null) {
            var k = 0
            while (k + 2 < nrm.size) {
                val l = hypot(hypot(nrm[k].toDouble(), nrm[k + 1].toDouble()), nrm[k + 2].toDouble()).toFloat()
                    .let { if (it == 0f) 1f else it }
                nrm[k] /= l; nrm[k + 1] /= l; nrm[k + 2] /= l
                k += 3
            }
        }
        val targets = keep.map { (nm, i, w) ->
            PrepMorph(nm, w, g.morphPos[i].copyOf(), g.morphNrm.getOrNull(i)?.copyOf())
        }

        val srcIndex = if (!o.removeHiddenSkin) part.fullIndex else part.filteredIndex
        val index = srcIndex.copyOf()

        var uv = g.uvs?.copyOf()
        var joints = g.skinIndices?.copyOf()
        var weights = g.skinWeights?.copyOf()
        if (weights != null) {
            var k = 0
            while (k + 3 < weights.size) {
                val s = weights[k] + weights[k + 1] + weights[k + 2] + weights[k + 3]
                if (s > 0f && abs(s - 1f) > 1e-7f) {
                    for (c in 0 until 4) weights[k + c] /= s
                }
                k += 4
            }
        }
        var ccZone = if (g.ccZone != null && !o.removeHiddenSkin) FloatArray(n) { g.ccZone[it].toFloat() } else null
        val hasPin = g.clothPin != null && part.kind == "clothing" && part.clothConfig != null
        var clothPin = if (hasPin) g.clothPin!!.copyOf() else null
        var color0Comps = 3
        var color0: FloatArray? = if (hasPin && o.pinAsColor) {
            val cp = g.clothPin!!
            FloatArray(n * 3) { k -> cp[k / 3] }
        } else if (g.vertexColors != null && g.vertexColors.size >= n * 4) {
            color0Comps = 4
            g.vertexColors.copyOf(n * 4)
        } else null

        val used = IntArray(n) { -1 }
        var cnt = 0
        for (v in index) if (used[v] < 0) used[v] = cnt++

        var finalPos = pos
        var finalNrm = nrm
        val finalTargets: List<PrepMorph>
        if (cnt < n) {
            val order = IntArray(cnt)
            for (v in 0 until n) if (used[v] >= 0) order[used[v]] = v

            fun pickFloat(arr: FloatArray, stride: Int): FloatArray {
                val out = FloatArray(cnt * stride)
                for (j in 0 until cnt) {
                    val src = order[j] * stride
                    val dst = j * stride
                    for (c in 0 until stride) out[dst + c] = arr[src + c]
                }
                return out
            }

            fun pickInt(arr: IntArray, stride: Int): IntArray {
                val out = IntArray(cnt * stride)
                for (j in 0 until cnt) {
                    val src = order[j] * stride
                    val dst = j * stride
                    for (c in 0 until stride) out[dst + c] = arr[src + c]
                }
                return out
            }

            finalPos = pickFloat(pos, 3)
            finalNrm = nrm?.let { pickFloat(it, 3) }
            uv = uv?.let { pickFloat(it, 2) }
            joints = joints?.let { pickInt(it, 4) }
            weights = weights?.let { pickFloat(it, 4) }
            ccZone = ccZone?.let { pickFloat(it, 1) }
            clothPin = clothPin?.let { pickFloat(it, 1) }
            color0 = color0?.let { pickFloat(it, color0Comps) }
            finalTargets = targets.map { tg ->
                PrepMorph(tg.name, tg.w, pickFloat(tg.pos, 3), tg.nrm?.let { pickFloat(it, 3) })
            }
            for (k in index.indices) index[k] = used[index[k]]
        } else {
            finalTargets = targets
        }

        return PrepPrim(
            part = part,
            vertexCount = cnt,
            index = index,
            pos = finalPos,
            nrm = finalNrm,
            uv = uv,
            joints = joints,
            weights = weights,
            ccZone = ccZone,
            clothPin = clothPin,
            color0 = color0,
            color0Comps = color0Comps,
            targets = finalTargets
        )
    }

    fun exportGlb(input: ExportCharacterInput): ByteArray {
        val o = SettingsCodec.normalizeExportOptions(input.options)
        val st = input.settings
        val values = input.values
        val infl = CharacterModel.sliderInfluences(values)
        val breasts = CharacterModel.breastGate(values) > 0f

        input.onProgress(0.05f, "Preparing geometry...")

        val picked = input.parts.filter { p ->
            when (p.kind) {
                "clothing" -> o.clothing && p.visible && !(o.removeHiddenSkin && p.covered)
                "hair" -> o.hair && p.visible
                "eyes" -> o.eyes
                "teeth" -> o.teeth
                "tongue" -> o.tongue
                "brows" -> o.brows
                "lashes" -> o.lashes
                "body" -> true
                else -> p.visible
            }
        }

        val bin = BinBuilder()
        val namer = UniqueNamer()
        val nodes = ArrayList<MutableMap<String, JsonElement>>()
        val meshes = ArrayList<JsonObject>()
        val materials = ArrayList<JsonObject>()
        val textures = ArrayList<JsonObject>()
        val images = ArrayList<JsonObject>()
        val samplers = listOf(
            buildJsonObject {
                put("wrapS", 10497); put("wrapT", 10497)
                put("magFilter", 9729); put("minFilter", 9987)
            }
        )

        // Build skeleton nodes & bone map
        val skel = input.skeleton
        val armatureNodeIdx = nodes.size
        val arm = skel.armature
        val restQMap = input.humanoid?.restLocal
        val boneIndexByName = HashMap<String, Int>()
        val boneNamesSet = HashSet<String>()
        val srcBoneToNodeIdx = HashMap<com.example.core.animation.RigNode, Int>()

        // Allocate Armature node (children filled below)
        nodes.add(LinkedHashMap())

        val boneSafeNames = ArrayList<String>(skel.bones.size)
        val boneNodeIndices = IntArray(skel.bones.size)
        for (bi in skel.bones.indices) {
            val b = skel.bones[bi]
            val safeName = namer(b.name, "bone_$bi")
            boneSafeNames.add(safeName)
            boneIndexByName[b.name] = bi
            boneNamesSet.add(safeName)
            val nodeIdx = nodes.size
            boneNodeIndices[bi] = nodeIdx
            srcBoneToNodeIdx[b] = nodeIdx
            nodes.add(LinkedHashMap())
        }

        val armChildren = ArrayList<Int>()
        val boneChildren = Array(skel.bones.size) { ArrayList<Int>() }
        for (bi in skel.bones.indices) {
            val b = skel.bones[bi]
            val pNodeIdx = b.parent?.let { srcBoneToNodeIdx[it] }
            if (pNodeIdx != null) {
                val pBi = skel.bones.indexOf(b.parent)
                boneChildren[pBi].add(boneNodeIndices[bi])
            } else {
                armChildren.add(boneNodeIndices[bi])
            }
        }

        val rootOffset = if (o.pose == "current") input.humanoid?.rootOffset() ?: floatArrayOf(0f, 0f, 0f) else floatArrayOf(0f, 0f, 0f)
        nodes[armatureNodeIdx].apply {
            put("name", JsonPrimitive(namer(arm.name, "Armature")))
            if (armChildren.isNotEmpty()) put("children", buildJsonArray { armChildren.forEach { add(JsonPrimitive(it)) } })
            if (arm.localPos.any { it != 0f }) put("translation", buildJsonArray { arm.localPos.forEach { add(JsonPrimitive(it)) } })
            if (arm.localRot[0] != 0f || arm.localRot[1] != 0f || arm.localRot[2] != 0f || arm.localRot[3] != 1f) {
                put("rotation", buildJsonArray { arm.localRot.forEach { add(JsonPrimitive(it)) } })
            }
            if (arm.localScale.any { it != 1f }) put("scale", buildJsonArray { arm.localScale.forEach { add(JsonPrimitive(it)) } })
        }

        // Lookup canonical rest rotation for each bone when exporting rest pose
        val restRotByBone = HashMap<com.example.core.animation.RigNode, FloatArray>()
        if (restQMap != null) {
            for ((j, node) in input.humanoid.bones) {
                restQMap[j]?.let { restRotByBone[node] = it }
            }
        }

        for (bi in skel.bones.indices) {
            val b = skel.bones[bi]
            val nMap = nodes[boneNodeIndices[bi]]
            nMap["name"] = JsonPrimitive(boneSafeNames[bi])
            if (boneChildren[bi].isNotEmpty()) {
                nMap["children"] = buildJsonArray { boneChildren[bi].forEach { add(JsonPrimitive(it)) } }
            }
            val pos = b.localPos.copyOf()
            if (b.name == Rig.MPFB_ROOT_BONE && o.pose == "current") {
                pos[0] += rootOffset[0]; pos[1] += rootOffset[1]; pos[2] += rootOffset[2]
            }
            val rot = if (o.pose == "current") b.localRot else (restRotByBone[b] ?: b.localRot)
            nMap["translation"] = buildJsonArray { pos.forEach { add(JsonPrimitive(it)) } }
            nMap["rotation"] = buildJsonArray { rot.forEach { add(JsonPrimitive(it)) } }
            nMap["scale"] = buildJsonArray { b.localScale.forEach { add(JsonPrimitive(it)) } }
        }

        // Single rest-pose InverseBindMatrices accessor
        // Compute rest world matrices using rest rotations + current bone positions (applySkeleton)
        val restWorld = Array(skel.bones.size) { FloatArray(16) }
        val armWorld = com.example.core.math.QMath.mat4FromTrs(arm.localPos, arm.localRot, arm.localScale)
        fun computeRestWorld(bi: Int, visited: BooleanArray) {
            if (visited[bi]) return
            val b = skel.bones[bi]
            val pNode = b.parent
            val pWorld = if (pNode != null && pNode in srcBoneToNodeIdx) {
                val pBi = skel.bones.indexOf(pNode)
                computeRestWorld(pBi, visited)
                restWorld[pBi]
            } else {
                armWorld
            }
            val rRot = restRotByBone[b] ?: b.localRot
            val local = com.example.core.math.QMath.mat4FromTrs(b.localPos, rRot, b.localScale)
            com.example.core.math.QMath.mat4Mul(pWorld, local, restWorld[bi])
            visited[bi] = true
        }
        val vis = BooleanArray(skel.bones.size)
        for (bi in skel.bones.indices) computeRestWorld(bi, vis)

        val ibmFlat = FloatArray(skel.bones.size * 16)
        for (bi in skel.bones.indices) {
            val inv = com.example.core.math.QMath.mat4Invert(restWorld[bi])
            inv.copyInto(ibmFlat, bi * 16)
        }
        val ibmAcc = bin.addFloatAccessor(ibmFlat, "MAT4", 16)
        val skins = listOf(buildJsonObject {
            put("inverseBindMatrices", ibmAcc)
            put("joints", buildJsonArray { boneNodeIndices.forEach { add(JsonPrimitive(it)) } })
        })

        // Materials & texture helper
        val matCache = HashMap<Pair<GlbMaterialData, String>, Int>()
        val rawTexCache = HashMap<Pair<GlbImageData, Int>, Int>()

        fun addRawImage(img: GlbImageData, maxSize: Int): Int {
            val key = img to maxSize
            rawTexCache[key]?.let { return it }
            val processed = if (maxSize > 0 && img.bytes.isNotEmpty()) {
                input.textureProcessor.processTexture(
                    img.bytes,
                    img.mimeType,
                    maxSize,
                    TintPlan(floatArrayOf(1f, 1f, 1f), false, floatArrayOf(1f, 1f, 1f), null),
                    null,
                    forcePng = false
                )
            } else {
                ProcessedTexture(img.bytes, img.mimeType)
            }
            val bv = bin.addView(processed.bytes)
            val imIdx = images.size
            images.add(buildJsonObject {
                put("name", namer(img.name, "img"))
                put("bufferView", bv)
                put("mimeType", processed.mimeType)
            })
            val txIdx = textures.size
            textures.add(buildJsonObject { put("sampler", 0); put("source", imIdx) })
            rawTexCache[key] = txIdx
            return txIdx
        }

        fun resolveMat(part: ExportPartInput): Int {
            val m = part.material
            val key = m to "${part.primaryHex ?: ""}|${part.secondaryHex ?: ""}"
            matCache[key]?.let { return it }

            val primary = part.primaryHex?.let { SettingsCodec.hexToLinear(it) }
                ?: floatArrayOf(m.baseColorFactor[0], m.baseColorFactor[1], m.baseColorFactor[2])
            val hasMask = m.ccMaskTexIndex != null && part.secondaryHex != null
            val secondary = if (hasMask) SettingsCodec.hexToLinear(part.secondaryHex!!) else null
            val plan = SettingsCodec.planTint(primary, secondary)

            val baseTexIdx = m.baseColorTexIndex?.let { ti ->
                val srcTex = part.textures.getOrNull(ti)
                val srcImg = srcTex?.let { part.images.getOrNull(it.imageIndex) }
                if (srcImg == null) null
                else if (plan.bake && srcImg.bytes.isNotEmpty()) {
                    val maskBytes = if (hasMask) {
                        val mTex = part.textures.getOrNull(m.ccMaskTexIndex!!)
                        mTex?.let { part.images.getOrNull(it.imageIndex)?.bytes }
                    } else null
                    val forcePng = m.alphaMode != "OPAQUE"
                    val proc = input.textureProcessor.processTexture(
                        srcImg.bytes,
                        srcImg.mimeType,
                        o.textureSize,
                        plan,
                        maskBytes,
                        forcePng
                    )
                    val bv = bin.addView(proc.bytes)
                    val imIdx = images.size
                    images.add(buildJsonObject {
                        put("name", namer("${m.name}_tinted", "tex"))
                        put("bufferView", bv)
                        put("mimeType", proc.mimeType)
                    })
                    val txIdx = textures.size
                    textures.add(buildJsonObject { put("sampler", 0); put("source", imIdx) })
                    txIdx
                } else {
                    addRawImage(srcImg, o.textureSize)
                }
            }

            val nrmTexIdx = m.normalTexIndex?.let { ti ->
                val srcTex = part.textures.getOrNull(ti)
                val srcImg = srcTex?.let { part.images.getOrNull(it.imageIndex) }
                srcImg?.let { addRawImage(it, o.textureSize) }
            }

            val factor = if (plan.bake && m.baseColorTexIndex == null) {
                floatArrayOf(min(1f, primary[0]), min(1f, primary[1]), min(1f, primary[2]))
            } else plan.factor

            val role = CharacterModel.materialRole(m.name)
            val matJson = buildJsonObject {
                put("name", m.name)
                put("pbrMetallicRoughness", buildJsonObject {
                    put("baseColorFactor", buildJsonArray {
                        add(JsonPrimitive(factor[0]))
                        add(JsonPrimitive(factor[1]))
                        add(JsonPrimitive(factor[2]))
                        add(JsonPrimitive(m.baseColorFactor.getOrElse(3) { 1f }))
                    })
                    if (baseTexIdx != null) put("baseColorTexture", buildJsonObject { put("index", baseTexIdx) })
                    put("roughnessFactor", m.roughness)
                    put("metallicFactor", m.metalness)
                })
                if (nrmTexIdx != null) {
                    put("normalTexture", buildJsonObject {
                        put("index", nrmTexIdx)
                        if (m.normalScale != 1f) put("scale", m.normalScale)
                    })
                }
                if (m.doubleSided) put("doubleSided", true)
                if (m.alphaMode != "OPAQUE") {
                    put("alphaMode", m.alphaMode)
                    if (m.alphaMode == "MASK") put("alphaCutoff", m.alphaCutoff)
                }
                if (role != null) {
                    put("extras", buildJsonObject { put("ccTintRole", role) })
                }
            }
            val matIdx = materials.size
            materials.add(matJson)
            matCache[key] = matIdx
            return matIdx
        }

        // Group parts into mesh nodes
        val groups = LinkedHashMap<String, MutableList<ExportPartInput>>()
        for (p in picked) {
            val key = when {
                o.merge -> "Character"
                p.kind == "eyes" -> "Eyes"
                p.kind == "body" -> "Body"
                else -> p.name
            }
            groups.getOrPut(key) { ArrayList() }.add(p)
        }

        val meshNodeIndices = ArrayList<Int>()
        val nodeExtras = LinkedHashMap<String, JsonObject>()
        val meshExtras = LinkedHashMap<String, JsonObject>()

        var gi = 0
        for ((key, list) in groups) {
            val prepared = list.map { prepGeometry(it, o, infl, breasts) }
            gi++
            input.onProgress(0.05f + 0.35f * (gi.toFloat() / max(1, groups.size)), "Preparing geometry...")

            val targetNames = ArrayList<String>()
            for (pr in prepared) for (tg in pr.targets) if (tg.name !in targetNames) targetNames.add(tg.name)
            val hasNormals = prepared.all { it.nrm != null }
            val anyTargetNormals = prepared.any { pr -> pr.targets.any { it.nrm != null } } && hasNormals

            val weights = targetNames.map { nm ->
                prepared.firstNotNullOfOrNull { pr -> pr.targets.firstOrNull { it.name == nm }?.w } ?: 0f
            }

            val primJsons = ArrayList<JsonObject>()
            for (pr in prepared) {
                val matIdx = resolveMat(pr.part)
                val posAcc = bin.addFloatAccessor(pr.pos, "VEC3", 3, target = 34962, computeMinMax = true)
                val idxAcc = bin.addIndexAccessor(pr.index)
                val nrmAcc = pr.nrm?.let { bin.addFloatAccessor(it, "VEC3", 3, target = 34962) }
                val uvAcc = pr.uv?.let { bin.addFloatAccessor(it, "VEC2", 2, target = 34962) }
                val jntAcc = pr.joints?.let { bin.addUShort4Accessor(it, target = 34962) }
                val wgtAcc = pr.weights?.let { bin.addFloatAccessor(it, "VEC4", 4, target = 34962) }
                val zoneAcc = pr.ccZone?.let { bin.addFloatAccessor(it, "SCALAR", 1, target = 34962) }
                val pinAcc = pr.clothPin?.let { bin.addFloatAccessor(it, "SCALAR", 1, target = 34962) }
                val colAcc = pr.color0?.let {
                    val cType = if (pr.color0Comps == 4) "VEC4" else "VEC3"
                    bin.addFloatAccessor(it, cType, pr.color0Comps, target = 34962)
                }

                val targetsJson = if (targetNames.isNotEmpty()) {
                    val byName = pr.targets.associateBy { it.name }
                    buildJsonArray {
                        for (nm in targetNames) {
                            val tg = byName[nm]
                            val tp = tg?.pos ?: FloatArray(pr.vertexCount * 3)
                            val pAcc = bin.addFloatAccessor(tp, "VEC3", 3, computeMinMax = true)
                            val nAcc = if (anyTargetNormals) {
                                val tn = tg?.nrm ?: FloatArray(pr.vertexCount * 3)
                                bin.addFloatAccessor(tn, "VEC3", 3)
                            } else null
                            add(buildJsonObject {
                                put("POSITION", pAcc)
                                if (nAcc != null) put("NORMAL", nAcc)
                            })
                        }
                    }
                } else null

                primJsons.add(buildJsonObject {
                    put("attributes", buildJsonObject {
                        put("POSITION", posAcc)
                        if (nrmAcc != null) put("NORMAL", nrmAcc)
                        if (uvAcc != null) put("TEXCOORD_0", uvAcc)
                        if (jntAcc != null) put("JOINTS_0", jntAcc)
                        if (wgtAcc != null) put("WEIGHTS_0", wgtAcc)
                        if (zoneAcc != null) put("_CCZONE", zoneAcc)
                        if (pinAcc != null) put("_CLOTH_PIN", pinAcc)
                        if (colAcc != null) put("COLOR_0", colAcc)
                    })
                    put("indices", idxAcc)
                    put("material", matIdx)
                    if (targetsJson != null) put("targets", targetsJson)
                })
            }

            val nodeName = namer(key)
            val meshIdx = meshes.size
            val exMap = LinkedHashMap<String, JsonElement>()
            val partDescriptors = prepared.map { pr ->
                val p = pr.part
                buildJsonObject {
                    put("name", p.name)
                    put("kind", p.kind)
                    put("material", p.material.name)
                    if (p.clothingId != null) {
                        put("clothing", p.clothingId)
                        p.clothingSlot?.let { put("slot", it) }
                        put("layer", p.clothingLayer)
                    }
                    if (p.primitive.clothPin != null && p.clothConfig != null) {
                        put("ccCloth", jsonCodec.encodeToJsonElement(p.clothConfig))
                    }
                }
            }
            if (prepared.size == 1) {
                val p = prepared[0].part
                if (p.clothingId != null) {
                    exMap["ccClothing"] = JsonPrimitive(p.clothingId)
                    p.clothingSlot?.let { exMap["ccSlot"] = JsonPrimitive(it) }
                    exMap["ccLayer"] = JsonPrimitive(p.clothingLayer)
                }
                if (prepared[0].clothPin != null && p.clothConfig != null) {
                    exMap["ccCloth"] = jsonCodec.encodeToJsonElement(p.clothConfig)
                }
            } else {
                exMap["ccParts"] = JsonArray(partDescriptors)
            }
            if (list.any { it.kind == "body" }) {
                if (input.bodyJiggleJson != null && breasts) {
                    val jm = input.bodyJiggleJson.toMutableMap()
                    jm["driverBone"] = JsonPrimitive("spine_03")
                    jm["morphs"] = jsonCodec.encodeToJsonElement(BreastPhysics.DYN_MORPHS)
                    jm["params"] = jsonCodec.encodeToJsonElement(BreastPhysics.DEFAULT_CONFIG)
                    if (input.breastScale != null && input.breastSupport != null) {
                        jm["runtime"] = buildJsonObject {
                            put("scale", input.breastScale)
                            put("support", input.breastSupport)
                        }
                    }
                    if (o.shape == "baked" && !o.dynamicMorphs) {
                        jm["note"] = JsonPrimitive("dyn_breast_* morphs not exported (dynamicMorphs off)")
                    }
                    exMap["ccJiggle"] = JsonObject(jm)
                }
                if (input.bodyZones.isNotEmpty()) {
                    exMap["ccBodyZones"] = jsonCodec.encodeToJsonElement(input.bodyZones)
                    exMap["ccHiddenZones"] = jsonCodec.encodeToJsonElement(input.hiddenZones)
                    exMap["ccHiddenSkin"] = JsonPrimitive(
                        if (o.removeHiddenSkin) "removed"
                        else "kept; _CCZONE marks the zones (drop triangles whose 3 vertices are in ccHiddenZones)"
                    )
                }
            }

            meshes.add(buildJsonObject {
                put("name", nodeName)
                put("primitives", JsonArray(primJsons))
                if (weights.isNotEmpty()) put("weights", buildJsonArray { weights.forEach { add(JsonPrimitive(it)) } })
                if (targetNames.isNotEmpty()) {
                    put("extras", buildJsonObject {
                        put("targetNames", buildJsonArray { targetNames.forEach { add(JsonPrimitive(it)) } })
                    })
                }
            })

            val meshNodeIdx = nodes.size
            meshNodeIndices.add(meshNodeIdx)
            nodes.add(LinkedHashMap<String, JsonElement>().apply {
                put("name", JsonPrimitive(nodeName))
                put("mesh", JsonPrimitive(meshIdx))
                put("skin", JsonPrimitive(0))
                if (arm.localPos.any { it != 0f }) put("translation", buildJsonArray { arm.localPos.forEach { add(JsonPrimitive(it)) } })
                if (arm.localRot[0] != 0f || arm.localRot[1] != 0f || arm.localRot[2] != 0f || arm.localRot[3] != 1f) {
                    put("rotation", buildJsonArray { arm.localRot.forEach { add(JsonPrimitive(it)) } })
                }
                if (arm.localScale.any { it != 1f }) put("scale", buildJsonArray { arm.localScale.forEach { add(JsonPrimitive(it)) } })
            })

            if (exMap.isNotEmpty()) {
                val exObj = JsonObject(exMap)
                nodeExtras[nodeName] = exObj
                meshExtras[nodeName] = exObj
            }
        }

        // Animations
        input.onProgress(0.55f, "Animations...")
        val animJsons = ArrayList<JsonObject>()
        val animExtras = LinkedHashMap<String, JsonObject>()
        val exportedClipNames = ArrayList<String>()
        if (o.animations != "none" && input.humanoid != null) {
            val h = input.humanoid
            val rig = h.measureRestGeometry()
            val ctx = Clips.makeContext(rig, 1f, st.values)
            val clipNames = if (o.animations == "all") Clips.CLIPS.keys.toList()
            else (o.animationClips ?: emptyList()).filter { it in Clips.CLIPS }

            val activeJoints = h.bones.keys.filter { j ->
                val bn = h.bones[j]?.name
                bn != null && bn in boneIndexByName
            }
            val rootBi = boneIndexByName[Rig.MPFB_ROOT_BONE]
            val restRoot = if (rootBi != null) skel.bones[rootBi].localPos.copyOf() else floatArrayOf(0f, 0f, 0f)

            val savedRot = h.bones.mapValues { (_, b) -> b.localRot.copyOf() }

            for (cName in clipNames) {
                val clip = Clips.CLIPS.getValue(cName)
                val tm = clip.timing(ctx)
                val tDur = tm.duration
                val times = SettingsCodec.keyTimes(tDur, o.fps)
                val nKeys = times.size - 1
                val qTracks = activeJoints.associateWith { FloatArray(times.size * 4) }
                val rTrack = FloatArray(times.size * 3)

                for (i in 0..nKeys) {
                    val pose = clip.sample((i * tDur) / nKeys, ctx)
                    val lift = Animator.groundLift(rig.heads, pose)
                    h.applyPose(pose)
                    for (j in activeJoints) {
                        val b = h.bones.getValue(j)
                        b.localRot.copyInto(qTracks.getValue(j), i * 4)
                    }
                    rTrack[i * 3] = restRoot[0] + pose.root[0]
                    rTrack[i * 3 + 1] = restRoot[1] + pose.root[1] + max(0f, lift)
                    rTrack[i * 3 + 2] = restRoot[2] + pose.root[2]
                }

                // Restore skeleton rotations to original live state
                for ((j, rot) in savedRot) rot.copyInto(h.bones.getValue(j).localRot)

                val samplersList = ArrayList<JsonObject>()
                val channelsList = ArrayList<JsonObject>()
                for (j in activeJoints) {
                    val boneIdx = boneIndexByName.getValue(h.bones.getValue(j).name)
                    val nodeIdx = boneNodeIndices[boneIdx]
                    val aligned = SettingsCodec.alignQuaternionTrack(qTracks.getValue(j))
                    val (ct, cv) = SettingsCodec.collapseConstantTrack(times, aligned, 4)
                    val tAcc = bin.addFloatAccessor(ct, "SCALAR", 1, computeMinMax = true)
                    val vAcc = bin.addFloatAccessor(cv, "VEC4", 4)
                    val sIdx = samplersList.size
                    samplersList.add(buildJsonObject {
                        put("input", tAcc)
                        put("output", vAcc)
                        put("interpolation", "LINEAR")
                    })
                    channelsList.add(buildJsonObject {
                        put("sampler", sIdx)
                        put("target", buildJsonObject {
                            put("node", nodeIdx)
                            put("path", "rotation")
                        })
                    })
                }
                if (rootBi != null) {
                    val rootNodeIdx = boneNodeIndices[rootBi]
                    val (ct, cv) = SettingsCodec.collapseConstantTrack(times, rTrack, 3)
                    val tAcc = bin.addFloatAccessor(ct, "SCALAR", 1, computeMinMax = true)
                    val vAcc = bin.addFloatAccessor(cv, "VEC3", 3)
                    val sIdx = samplersList.size
                    samplersList.add(buildJsonObject {
                        put("input", tAcc)
                        put("output", vAcc)
                        put("interpolation", "LINEAR")
                    })
                    channelsList.add(buildJsonObject {
                        put("sampler", sIdx)
                        put("target", buildJsonObject {
                            put("node", rootNodeIdx)
                            put("path", "translation")
                        })
                    })
                }
                exportedClipNames.add(cName)
                animJsons.add(buildJsonObject {
                    put("name", cName)
                    put("samplers", JsonArray(samplersList))
                    put("channels", JsonArray(channelsList))
                })

                val v = tm.velocity ?: floatArrayOf(0f, 0f, tm.speed)
                val vl = hypot(hypot(v[0].toDouble(), v[1].toDouble()), v[2].toDouble()).toFloat()
                animExtras[cName] = buildJsonObject {
                    put("loop", clip.loop)
                    if (!clip.loop && clip.next != null) put("next", clip.next)
                    tm.events?.let { ev ->
                        put("events", buildJsonObject {
                            if (ev.takeoff != 0f) put("takeoff", ev.takeoff)
                            if (ev.apex != 0f) put("apex", ev.apex)
                            if (ev.touchdown != 0f) put("touchdown", ev.touchdown)
                            if (ev.settled != 0f) put("settled", ev.settled)
                        })
                    }
                    put("rootMotion", buildJsonObject {
                        put("mode", "in-place")
                        put("speed", round(vl * 10000f) / 10000f)
                        put("axis", buildJsonArray {
                            if (vl > 0f) {
                                add(JsonPrimitive(round((v[0] / vl) * 1e6f) / 1e6f))
                                add(JsonPrimitive(round((v[1] / vl) * 1e6f) / 1e6f))
                                add(JsonPrimitive(round((v[2] / vl) * 1e6f) / 1e6f))
                            } else {
                                add(JsonPrimitive(0f)); add(JsonPrimitive(0f)); add(JsonPrimitive(1f))
                            }
                        })
                        put("stride", round(tm.stride * 10000f) / 10000f)
                    })
                    put("fps", o.fps)
                    put("fittedTo", buildJsonObject {
                        put("legLength", round(rig.legLength * 10000f) / 10000f)
                        put("hipHeight", round(rig.hipHeight * 10000f) / 10000f)
                    })
                }
            }
        }

        input.onProgress(0.8f, "Packing glTF...")

        val binBytes = bin.buildBin()
        val sceneNodeList = ArrayList<Int>().apply {
            add(armatureNodeIdx)
            addAll(meshNodeIndices)
        }

        val rawGltf = buildJsonObject {
            put("asset", buildJsonObject { put("version", "2.0") })
            put("scene", 0)
            put("scenes", buildJsonArray {
                add(buildJsonObject {
                    put("name", "Character")
                    put("nodes", buildJsonArray { sceneNodeList.forEach { add(JsonPrimitive(it)) } })
                })
            })
            put("nodes", JsonArray(nodes.map { JsonObject(it) }))
            put("meshes", JsonArray(meshes))
            put("skins", JsonArray(skins))
            put("materials", JsonArray(materials))
            if (textures.isNotEmpty()) put("textures", JsonArray(textures))
            if (images.isNotEmpty()) put("images", JsonArray(images))
            if (textures.isNotEmpty()) put("samplers", JsonArray(samplers))
            if (animJsons.isNotEmpty()) put("animations", JsonArray(animJsons))
            put("accessors", bin.accessorsJson())
            put("bufferViews", bin.viewsJson())
            if (binBytes.isNotEmpty()) put("buffers", buildJsonArray { add(buildJsonObject { put("byteLength", binBytes.size) }) })
        }

        val rawGlb = GlbPack.buildGlb(rawGltf, binBytes)

        val credits = SettingsCodec.buildCredits(
            assetLicenses = input.assetLicenses,
            hairManifest = input.hairManifest,
            catalog = input.clothingCatalog,
            hair = if (o.hair) st.hair else null,
            outfit = if (o.clothing) st.outfit else emptyList()
        )
        val ccExtras = buildJsonObject {
            put("format", "charactercreator.export")
            put("version", SettingsCodec.EXPORT_VERSION)
            put("settings", jsonCodec.encodeToJsonElement(st))
            put("sex", st.sex)
            put("values", jsonCodec.encodeToJsonElement(st.values))
            put("outfit", jsonCodec.encodeToJsonElement(if (o.clothing) st.outfit else emptyList<String>()))
            put("hair", if (o.hair && st.hair != null) JsonPrimitive(st.hair) else kotlinx.serialization.json.JsonNull)
            put("colors", buildJsonObject {
                for ((k, v) in st.colors) put(k, v)
                put("clothing", jsonCodec.encodeToJsonElement(st.clothColors))
            })
            put("export", buildJsonObject {
                put("shape", o.shape)
                put("pose", o.pose)
                put("animations", if (o.animations == "none") JsonPrimitive("none") else jsonCodec.encodeToJsonElement(exportedClipNames))
                put("fps", o.fps)
                put("textureSize", o.textureSize)
                put("clothing", o.clothing)
                put("hair", o.hair)
                put("eyes", o.eyes)
                put("teeth", o.teeth)
                put("tongue", o.tongue)
                put("brows", o.brows)
                put("lashes", o.lashes)
                put("removeHiddenSkin", o.removeHiddenSkin)
                put("merge", o.merge)
                put("dynamicMorphs", o.dynamicMorphs)
                put("quantize", o.quantize == true)
            })
            put("units", "metres, glTF Y-up, character faces +Z")
            put("rig", "mpfb-game_engine")
            put("rootBone", Rig.MPFB_ROOT_BONE)
            put("humanoid", jsonCodec.encodeToJsonElement(SettingsCodec.humanoidBoneTable(Rig.MPFB_GAME_ENGINE)))
            put("notInExport", buildJsonArray {
                add(JsonPrimitive("skin SSS / pore / region shader (plain PBR)"))
                add(JsonPrimitive("hair gradient / hairline shader"))
                add(JsonPrimitive("garment lining colour on back faces"))
                add(JsonPrimitive("cloth and breast simulation (data in extras only)"))
                add(JsonPrimitive("eye catchlight"))
            })
            put("credits", jsonCodec.encodeToJsonElement(credits))
        }

        val packed = GlbPack.postProcessGlb(
            rawGlb = rawGlb,
            quantize = o.quantize == true,
            metadata = ExportMetadataBundle(
                generator = "CharacterCreator Android glTF export v${SettingsCodec.EXPORT_VERSION}",
                copyright = SettingsCodec.CREDITS_SUMMARY,
                extras = buildJsonObject { put("characterCreator", ccExtras) },
                sceneExtras = buildJsonObject { put("characterCreator", buildJsonObject { put("settings", jsonCodec.encodeToJsonElement(st)) }) },
                animationExtras = animExtras,
                nodeExtras = nodeExtras,
                meshExtras = meshExtras
            )
        )
        input.onProgress(1f, "Done")
        return packed.glb
    }
}
