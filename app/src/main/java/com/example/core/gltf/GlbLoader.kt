package com.example.core.gltf

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

data class GlbImageData(
    val name: String,
    val mimeType: String,
    val bytes: ByteArray
)

data class GlbTextureData(
    val imageIndex: Int,
    val wrapS: Int = 10497, // GL_REPEAT
    val wrapT: Int = 10497,
    val magFilter: Int = 9729, // GL_LINEAR
    val minFilter: Int = 9987  // GL_LINEAR_MIPMAP_LINEAR
)

data class GlbMaterialData(
    val name: String,
    val baseColorFactor: FloatArray = floatArrayOf(1f, 1f, 1f, 1f),
    val baseColorTexIndex: Int? = null,
    val normalTexIndex: Int? = null,
    val normalScale: Float = 1f,
    val roughness: Float = 1f,
    val metalness: Float = 0f,
    val alphaMode: String = "OPAQUE",
    val alphaCutoff: Float = 0.5f,
    val doubleSided: Boolean = false,
    val emissiveFactor: FloatArray = floatArrayOf(0f, 0f, 0f),
    val emissiveTexIndex: Int? = null,
    val tintGain: Float = 1f,
    val tintDefault: String? = null,
    val tintLining: Float = 0f,
    val ccRegionsTexIndex: Int? = null,
    val ccMaskTexIndex: Int? = null
)

data class GlbPrimitiveData(
    val materialIndex: Int?,
    val indices: IntArray,
    val positions: FloatArray,
    val normals: FloatArray?,
    val uvs: FloatArray?,
    val skinIndices: IntArray?,
    val skinWeights: FloatArray?,
    val ccZone: IntArray?,
    val ccHair: FloatArray?,
    val ccEdge: FloatArray?,
    val clothPin: FloatArray?,
    val morphPos: List<FloatArray>,
    val morphNrm: List<FloatArray?>,
    val targetNames: List<String>,
    val vertexColors: FloatArray? = null
)

data class GlbMeshData(
    val name: String,
    val primitives: List<GlbPrimitiveData>,
    val defaultWeights: FloatArray,
    val targetNames: List<String>,
    val extras: JsonObject? = null
)

data class GlbSkinData(
    val name: String,
    val skeletonNode: Int?,
    val joints: IntArray,
    val inverseBindMatrices: FloatArray
)

data class GlbNodeData(
    val index: Int,
    val name: String,
    val children: IntArray,
    val translation: FloatArray,
    val rotation: FloatArray,
    val scale: FloatArray,
    val meshIndex: Int?,
    val skinIndex: Int?,
    val extras: JsonObject? = null
)

data class GlbSceneData(
    val rootNodes: IntArray,
    val nodes: List<GlbNodeData>,
    val meshes: List<GlbMeshData>,
    val skins: List<GlbSkinData>,
    val materials: List<GlbMaterialData>,
    val textures: List<GlbTextureData>,
    val images: List<GlbImageData>,
    val rootExtras: JsonObject? = null
)

object GlbLoader {
    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942

    private const val BYTE = 5120
    private const val UBYTE = 5121
    private const val SHORT = 5122
    private const val USHORT = 5123
    private const val UINT = 5125
    private const val FLOAT = 5126

    private val jsonParser = Json { ignoreUnknownKeys = true }

    fun parse(glbBytes: ByteArray): GlbSceneData {
        val bb = ByteBuffer.wrap(glbBytes).order(ByteOrder.LITTLE_ENDIAN)
        if (glbBytes.size < 12 || bb.getInt(0) != GLB_MAGIC) {
            throw IllegalArgumentException("Not a valid GLB binary")
        }
        var off = 12
        var rootJson: JsonObject? = null
        var bin = ByteArray(0)
        while (off + 8 <= glbBytes.size) {
            val len = bb.getInt(off)
            val type = bb.getInt(off + 4)
            val start = off + 8
            val end = (start + len).coerceAtMost(glbBytes.size)
            if (type == CHUNK_JSON) {
                val str = glbBytes.copyOfRange(start, end).decodeToString().trimEnd('\u0000', ' ')
                rootJson = jsonParser.parseToJsonElement(str).jsonObject
            } else if (type == CHUNK_BIN) {
                bin = glbBytes.copyOfRange(start, end)
            }
            off += 8 + len
        }
        val gltf = rootJson ?: throw IllegalArgumentException("GLB missing JSON chunk")
        val binBuf = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)

        val bufferViews = gltf["bufferViews"]?.jsonArray ?: emptyList()
        val accessors = gltf["accessors"]?.jsonArray ?: emptyList()

        // Images
        val images = (gltf["images"]?.jsonArray ?: emptyList()).mapIndexed { idx, el ->
            val im = el.jsonObject
            val bvIdx = im["bufferView"]?.jsonPrimitive?.intOrNull
            val imgBytes = if (bvIdx != null) {
                val bv = bufferViews[bvIdx].jsonObject
                val bo = bv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
                val bl = bv["byteLength"]?.jsonPrimitive?.intOrNull ?: 0
                bin.copyOfRange(bo, (bo + bl).coerceAtMost(bin.size))
            } else ByteArray(0)
            GlbImageData(
                name = im["name"]?.jsonPrimitive?.content ?: "image_$idx",
                mimeType = im["mimeType"]?.jsonPrimitive?.content ?: "image/png",
                bytes = imgBytes
            )
        }

        // Samplers & Textures
        val samplers = gltf["samplers"]?.jsonArray ?: emptyList()
        val textures = (gltf["textures"]?.jsonArray ?: emptyList()).map { el ->
            val tx = el.jsonObject
            val imgIdx = tx["source"]?.jsonPrimitive?.intOrNull ?: 0
            val sampIdx = tx["sampler"]?.jsonPrimitive?.intOrNull
            val samp = sampIdx?.let { samplers.getOrNull(it)?.jsonObject }
            GlbTextureData(
                imageIndex = imgIdx,
                wrapS = samp?.get("wrapS")?.jsonPrimitive?.intOrNull ?: 10497,
                wrapT = samp?.get("wrapT")?.jsonPrimitive?.intOrNull ?: 10497,
                magFilter = samp?.get("magFilter")?.jsonPrimitive?.intOrNull ?: 9729,
                minFilter = samp?.get("minFilter")?.jsonPrimitive?.intOrNull ?: 9987
            )
        }

        // Materials
        val materials = (gltf["materials"]?.jsonArray ?: emptyList()).mapIndexed { idx, el ->
            val m = el.jsonObject
            val pbr = m["pbrMetallicRoughness"]?.jsonObject
            val bcf = pbr?.get("baseColorFactor")?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 1f }
                ?.toFloatArray() ?: floatArrayOf(1f, 1f, 1f, 1f)
            val bct = pbr?.get("baseColorTexture")?.jsonObject?.get("index")?.jsonPrimitive?.intOrNull
            val normObj = m["normalTexture"]?.jsonObject
            val nrmIdx = normObj?.get("index")?.jsonPrimitive?.intOrNull
            val nrmScale = normObj?.get("scale")?.jsonPrimitive?.floatOrNull ?: 1f
            val emFactor = m["emissiveFactor"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 0f }
                ?.toFloatArray() ?: floatArrayOf(0f, 0f, 0f)
            val emIdx = m["emissiveTexture"]?.jsonObject?.get("index")?.jsonPrimitive?.intOrNull
            val extras = m["extras"]?.jsonObject
            val tint = extras?.get("tint")?.jsonObject
            GlbMaterialData(
                name = m["name"]?.jsonPrimitive?.content ?: "mat_$idx",
                baseColorFactor = bcf,
                baseColorTexIndex = bct,
                normalTexIndex = nrmIdx,
                normalScale = nrmScale,
                roughness = pbr?.get("roughnessFactor")?.jsonPrimitive?.floatOrNull ?: 1f,
                metalness = pbr?.get("metallicFactor")?.jsonPrimitive?.floatOrNull ?: 0f,
                alphaMode = m["alphaMode"]?.jsonPrimitive?.content ?: "OPAQUE",
                alphaCutoff = m["alphaCutoff"]?.jsonPrimitive?.floatOrNull ?: 0.5f,
                doubleSided = m["doubleSided"]?.jsonPrimitive?.booleanOrNull ?: false,
                emissiveFactor = emFactor,
                emissiveTexIndex = emIdx,
                tintGain = tint?.get("gain")?.jsonPrimitive?.floatOrNull ?: 1f,
                tintDefault = tint?.get("default")?.jsonPrimitive?.content,
                tintLining = tint?.get("lining")?.jsonPrimitive?.floatOrNull ?: 0f,
                ccRegionsTexIndex = extras?.get("ccRegions")?.jsonObject?.get("index")?.jsonPrimitive?.intOrNull,
                ccMaskTexIndex = extras?.get("ccMask")?.jsonObject?.get("index")?.jsonPrimitive?.intOrNull
            )
        }

        // Meshes
        val meshes = (gltf["meshes"]?.jsonArray ?: emptyList()).mapIndexed { idx, el ->
            val mo = el.jsonObject
            val meshExtras = mo["extras"]?.jsonObject
            val meshTargetNames = meshExtras?.get("targetNames")?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
            val defaultWeights = mo["weights"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 0f }?.toFloatArray()
                ?: FloatArray(meshTargetNames.size)
            val prims = (mo["primitives"]?.jsonArray ?: emptyList()).map { pel ->
                val p = pel.jsonObject
                val attrs = p["attributes"]?.jsonObject ?: JsonObject(emptyMap())
                val posIdx = attrs["POSITION"]?.jsonPrimitive?.intOrNull
                    ?: throw IllegalArgumentException("Primitive missing POSITION")
                val positions = readFloatAccessor(accessors, bufferViews, binBuf, posIdx)
                val vCount = positions.size / 3
                val normals = attrs["NORMAL"]?.jsonPrimitive?.intOrNull?.let {
                    readFloatAccessor(accessors, bufferViews, binBuf, it)
                }
                val uvs = attrs["TEXCOORD_0"]?.jsonPrimitive?.intOrNull?.let {
                    readFloatAccessor(accessors, bufferViews, binBuf, it)
                }
                val skinIndices = attrs["JOINTS_0"]?.jsonPrimitive?.intOrNull?.let {
                    readIntAccessor(accessors, bufferViews, binBuf, it)
                }
                val skinWeights = attrs["WEIGHTS_0"]?.jsonPrimitive?.intOrNull?.let {
                    readFloatAccessor(accessors, bufferViews, binBuf, it)
                }
                val ccZone = attrs["_CCZONE"]?.jsonPrimitive?.intOrNull?.let {
                    readZoneAccessor(accessors, bufferViews, binBuf, it)
                }
                val ccHair = attrs["_CCHAIR"]?.jsonPrimitive?.intOrNull?.let {
                    readFloatAccessor(accessors, bufferViews, binBuf, it)
                }
                val ccEdge = attrs["_CCEDGE"]?.jsonPrimitive?.intOrNull?.let {
                    readFloatAccessor(accessors, bufferViews, binBuf, it)
                }
                val clothPin = attrs["_CLOTH_PIN"]?.jsonPrimitive?.intOrNull?.let {
                    readFloatAccessor(accessors, bufferViews, binBuf, it)
                }
                val vertexColors = attrs["COLOR_0"]?.jsonPrimitive?.intOrNull?.let { accIdx ->
                    val raw = readFloatAccessor(accessors, bufferViews, binBuf, accIdx)
                    val accType = accessors[accIdx].jsonObject["type"]?.jsonPrimitive?.content ?: "VEC4"
                    if (accType == "VEC3") {
                        FloatArray(vCount * 4).also { out ->
                            for (v in 0 until vCount) {
                                out[v * 4] = raw.getOrElse(v * 3) { 1f }
                                out[v * 4 + 1] = raw.getOrElse(v * 3 + 1) { 1f }
                                out[v * 4 + 2] = raw.getOrElse(v * 3 + 2) { 1f }
                                out[v * 4 + 3] = 1f
                            }
                        }
                    } else raw
                }
                val indices = p["indices"]?.jsonPrimitive?.intOrNull?.let {
                    readIntAccessor(accessors, bufferViews, binBuf, it)
                } ?: IntArray(vCount) { it }

                val primExtras = p["extras"]?.jsonObject
                val primTargetNames = primExtras?.get("targetNames")?.jsonArray?.map { it.jsonPrimitive.content }
                    ?: meshTargetNames
                val targets = p["targets"]?.jsonArray ?: emptyList()
                val morphPos = ArrayList<FloatArray>(targets.size)
                val morphNrm = ArrayList<FloatArray?>(targets.size)
                for (tEl in targets) {
                    val tObj = tEl.jsonObject
                    val mp = tObj["POSITION"]?.jsonPrimitive?.intOrNull?.let {
                        readFloatAccessor(accessors, bufferViews, binBuf, it)
                    } ?: FloatArray(vCount * 3)
                    val mn = tObj["NORMAL"]?.jsonPrimitive?.intOrNull?.let {
                        readFloatAccessor(accessors, bufferViews, binBuf, it)
                    }
                    morphPos.add(mp)
                    morphNrm.add(mn)
                }
                val resolvedNames = if (primTargetNames.size >= morphPos.size) primTargetNames.take(morphPos.size)
                else List(morphPos.size) { ti -> primTargetNames.getOrElse(ti) { "target_$ti" } }

                GlbPrimitiveData(
                    materialIndex = p["material"]?.jsonPrimitive?.intOrNull,
                    indices = indices,
                    positions = positions,
                    normals = normals,
                    uvs = uvs,
                    skinIndices = skinIndices,
                    skinWeights = skinWeights,
                    ccZone = ccZone,
                    ccHair = ccHair,
                    ccEdge = ccEdge,
                    clothPin = clothPin,
                    morphPos = morphPos,
                    morphNrm = morphNrm,
                    targetNames = resolvedNames,
                    vertexColors = vertexColors
                )
            }
            val finalNames = prims.firstOrNull()?.targetNames ?: meshTargetNames
            GlbMeshData(
                name = mo["name"]?.jsonPrimitive?.content ?: "mesh_$idx",
                primitives = prims,
                defaultWeights = if (defaultWeights.size == finalNames.size) defaultWeights else FloatArray(finalNames.size),
                targetNames = finalNames,
                extras = meshExtras
            )
        }

        // Skins
        val skins = (gltf["skins"]?.jsonArray ?: emptyList()).mapIndexed { idx, el ->
            val s = el.jsonObject
            val joints = (s["joints"]?.jsonArray ?: emptyList()).map { it.jsonPrimitive.intOrNull ?: 0 }.toIntArray()
            val ibm = s["inverseBindMatrices"]?.jsonPrimitive?.intOrNull?.let {
                readFloatAccessor(accessors, bufferViews, binBuf, it)
            } ?: FloatArray(joints.size * 16).apply {
                for (j in joints.indices) {
                    val o = j * 16
                    this[o] = 1f; this[o + 5] = 1f; this[o + 10] = 1f; this[o + 15] = 1f
                }
            }
            GlbSkinData(
                name = s["name"]?.jsonPrimitive?.content ?: "skin_$idx",
                skeletonNode = s["skeleton"]?.jsonPrimitive?.intOrNull,
                joints = joints,
                inverseBindMatrices = ibm
            )
        }

        // Nodes
        val nodes = (gltf["nodes"]?.jsonArray ?: emptyList()).mapIndexed { idx, el ->
            val n = el.jsonObject
            val mat = n["matrix"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 0f }?.toFloatArray()
            val tr: FloatArray
            val rot: FloatArray
            val sc: FloatArray
            if (mat != null && mat.size == 16) {
                val dec = com.example.core.math.QMath.mat4DecomposeTrs(mat)
                tr = dec.first; rot = dec.second; sc = dec.third
            } else {
                tr = n["translation"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 0f }?.toFloatArray()
                    ?: floatArrayOf(0f, 0f, 0f)
                rot = n["rotation"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 0f }?.toFloatArray()
                    ?: floatArrayOf(0f, 0f, 0f, 1f)
                sc = n["scale"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 1f }?.toFloatArray()
                    ?: floatArrayOf(1f, 1f, 1f)
            }
            GlbNodeData(
                index = idx,
                name = n["name"]?.jsonPrimitive?.content ?: "node_$idx",
                children = (n["children"]?.jsonArray ?: emptyList()).map { it.jsonPrimitive.intOrNull ?: 0 }.toIntArray(),
                translation = tr,
                rotation = rot,
                scale = sc,
                meshIndex = n["mesh"]?.jsonPrimitive?.intOrNull,
                skinIndex = n["skin"]?.jsonPrimitive?.intOrNull,
                extras = n["extras"]?.jsonObject
            )
        }

        val activeSceneIdx = gltf["scene"]?.jsonPrimitive?.intOrNull ?: 0
        val scenes = gltf["scenes"]?.jsonArray
        val rootNodes = scenes?.getOrNull(activeSceneIdx)?.jsonObject?.get("nodes")?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.intOrNull }?.toIntArray()
            ?: if (nodes.isNotEmpty()) intArrayOf(0) else intArrayOf()

        return GlbSceneData(
            rootNodes = rootNodes,
            nodes = nodes,
            meshes = meshes,
            skins = skins,
            materials = materials,
            textures = textures,
            images = images,
            rootExtras = gltf["extras"]?.jsonObject
        )
    }

    private fun nComp(type: String): Int = when (type) {
        "SCALAR" -> 1
        "VEC2" -> 2
        "VEC3" -> 3
        "VEC4" -> 4
        "MAT2" -> 4
        "MAT3" -> 9
        "MAT4" -> 16
        else -> 1
    }

    private fun compBytes(componentType: Int): Int = when (componentType) {
        BYTE, UBYTE -> 1
        SHORT, USHORT -> 2
        UINT, FLOAT -> 4
        else -> 4
    }

    private fun readCompAsFloat(bb: ByteBuffer, byteOffset: Int, componentType: Int, normalized: Boolean): Float {
        return when (componentType) {
            FLOAT -> bb.getFloat(byteOffset)
            BYTE -> {
                val v = bb.get(byteOffset).toFloat()
                if (normalized) max(v / 127f, -1f) else v
            }
            UBYTE -> {
                val v = (bb.get(byteOffset).toInt() and 0xFF).toFloat()
                if (normalized) v / 255f else v
            }
            SHORT -> {
                val v = bb.getShort(byteOffset).toFloat()
                if (normalized) max(v / 32767f, -1f) else v
            }
            USHORT -> {
                val v = (bb.getShort(byteOffset).toInt() and 0xFFFF).toFloat()
                if (normalized) v / 65535f else v
            }
            UINT -> (bb.getInt(byteOffset).toLong() and 0xFFFFFFFFL).toFloat()
            else -> 0f
        }
    }

    private fun readCompAsInt(bb: ByteBuffer, byteOffset: Int, componentType: Int): Int {
        return when (componentType) {
            BYTE -> bb.get(byteOffset).toInt()
            UBYTE -> bb.get(byteOffset).toInt() and 0xFF
            SHORT -> bb.getShort(byteOffset).toInt()
            USHORT -> bb.getShort(byteOffset).toInt() and 0xFFFF
            UINT -> bb.getInt(byteOffset)
            FLOAT -> bb.getFloat(byteOffset).toInt()
            else -> 0
        }
    }

    fun readFloatAccessor(
        accessors: List<kotlinx.serialization.json.JsonElement>,
        bufferViews: List<kotlinx.serialization.json.JsonElement>,
        bin: ByteBuffer,
        accessorIndex: Int
    ): FloatArray {
        val acc = accessors[accessorIndex].jsonObject
        val count = acc["count"]?.jsonPrimitive?.intOrNull ?: 0
        val type = acc["type"]?.jsonPrimitive?.content ?: "SCALAR"
        val compType = acc["componentType"]?.jsonPrimitive?.intOrNull ?: FLOAT
        val normalized = acc["normalized"]?.jsonPrimitive?.booleanOrNull ?: false
        val k = nComp(type)
        val cSize = compBytes(compType)
        val out = FloatArray(count * k)

        val bvIdx = acc["bufferView"]?.jsonPrimitive?.intOrNull
        if (bvIdx != null) {
            val bv = bufferViews[bvIdx].jsonObject
            val bvOff = bv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
            val aOff = acc["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
            val stride = bv["byteStride"]?.jsonPrimitive?.intOrNull ?: (k * cSize)
            val base = bvOff + aOff
            for (i in 0 until count) {
                val row = base + i * stride
                for (c in 0 until k) {
                    out[i * k + c] = readCompAsFloat(bin, row + c * cSize, compType, normalized)
                }
            }
        }

        acc["sparse"]?.jsonObject?.let { sp ->
            val scount = sp["count"]?.jsonPrimitive?.intOrNull ?: 0
            val indObj = sp["indices"]!!.jsonObject
            val valObj = sp["values"]!!.jsonObject
            val iBv = bufferViews[indObj["bufferView"]!!.jsonPrimitive.intOrNull!!].jsonObject
            val vBv = bufferViews[valObj["bufferView"]!!.jsonPrimitive.intOrNull!!].jsonObject
            val iBase = (iBv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0) +
                (indObj["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0)
            val vBase = (vBv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0) +
                (valObj["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0)
            val iCompType = indObj["componentType"]!!.jsonPrimitive.intOrNull!!
            val iSize = compBytes(iCompType)
            val vStride = vBv["byteStride"]?.jsonPrimitive?.intOrNull ?: (k * cSize)
            for (s in 0 until scount) {
                val targetIdx = readCompAsInt(bin, iBase + s * iSize, iCompType)
                val vRow = vBase + s * vStride
                for (c in 0 until k) {
                    out[targetIdx * k + c] = readCompAsFloat(bin, vRow + c * cSize, compType, normalized)
                }
            }
        }
        return out
    }

    private fun readIntAccessor(
        accessors: List<kotlinx.serialization.json.JsonElement>,
        bufferViews: List<kotlinx.serialization.json.JsonElement>,
        bin: ByteBuffer,
        accessorIndex: Int
    ): IntArray {
        val acc = accessors[accessorIndex].jsonObject
        val count = acc["count"]?.jsonPrimitive?.intOrNull ?: 0
        val type = acc["type"]?.jsonPrimitive?.content ?: "SCALAR"
        val compType = acc["componentType"]?.jsonPrimitive?.intOrNull ?: USHORT
        val k = nComp(type)
        val cSize = compBytes(compType)
        val out = IntArray(count * k)

        val bvIdx = acc["bufferView"]?.jsonPrimitive?.intOrNull
        if (bvIdx != null) {
            val bv = bufferViews[bvIdx].jsonObject
            val bvOff = bv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
            val aOff = acc["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
            val stride = bv["byteStride"]?.jsonPrimitive?.intOrNull ?: (k * cSize)
            val base = bvOff + aOff
            for (i in 0 until count) {
                val row = base + i * stride
                for (c in 0 until k) {
                    out[i * k + c] = readCompAsInt(bin, row + c * cSize, compType)
                }
            }
        }
        return out
    }

    private fun readZoneAccessor(
        accessors: List<kotlinx.serialization.json.JsonElement>,
        bufferViews: List<kotlinx.serialization.json.JsonElement>,
        bin: ByteBuffer,
        accessorIndex: Int
    ): IntArray {
        val acc = accessors[accessorIndex].jsonObject
        val compType = acc["componentType"]?.jsonPrimitive?.intOrNull ?: FLOAT
        return if (compType == FLOAT) {
            val f = readFloatAccessor(accessors, bufferViews, bin, accessorIndex)
            IntArray(f.size) { f[it].toInt() }
        } else {
            readIntAccessor(accessors, bufferViews, bin, accessorIndex)
        }
    }
}
