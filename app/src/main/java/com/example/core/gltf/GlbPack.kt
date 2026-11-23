package com.example.core.gltf

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class GlbChunkPair(val json: JsonObject, val bin: ByteArray)

data class MorphPackStats(
    val targets: Int = 0,
    val sparse: Int = 0,
    val dense: Int = 0,
    val zero: Int = 0,
    val quantized: Int = 0,
    val shared: Int = 0
)

data class GlbPackResult(
    val glb: ByteArray,
    val json: JsonObject,
    val stats: MorphPackStats
)

data class ExportMetadataBundle(
    val generator: String? = null,
    val copyright: String? = null,
    val extras: JsonObject? = null,
    val sceneExtras: JsonObject? = null,
    val animationExtras: Map<String, JsonObject> = emptyMap(),
    val nodeExtras: Map<String, JsonObject> = emptyMap(),
    val meshExtras: Map<String, JsonObject> = emptyMap()
)

object GlbPack {
    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942

    private const val FLOAT = 5126
    private const val SHORT = 5122
    private const val USHORT = 5123
    private const val UINT = 5125

    private val jsonCodec = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun pad4(n: Int): Int = (n + 3) and 3.inv()

    fun parseGlb(bytes: ByteArray): GlbChunkPair {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 12 || bb.getInt(0) != GLB_MAGIC) throw IllegalArgumentException("not a GLB")
        var off = 12
        var json: JsonObject? = null
        var bin = ByteArray(0)
        while (off + 8 <= bytes.size) {
            val len = bb.getInt(off)
            val type = bb.getInt(off + 4)
            val end = (off + 8 + len).coerceAtMost(bytes.size)
            if (type == CHUNK_JSON) {
                val txt = bytes.copyOfRange(off + 8, end).decodeToString().trimEnd('\u0000', ' ')
                json = jsonCodec.parseToJsonElement(txt).jsonObject
            } else if (type == CHUNK_BIN) {
                bin = bytes.copyOfRange(off + 8, end)
            }
            off += 8 + len
        }
        return GlbChunkPair(json ?: throw IllegalArgumentException("GLB without JSON chunk"), bin)
    }

    fun buildGlb(json: JsonObject, bin: ByteArray): ByteArray {
        val jb = jsonCodec.encodeToString(json).encodeToByteArray()
        val jlen = pad4(jb.size)
        val blen = pad4(bin.size)
        val total = 12 + 8 + jlen + if (bin.isNotEmpty()) 8 + blen else 0
        val out = ByteArray(total)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0, GLB_MAGIC)
        bb.putInt(4, 2)
        bb.putInt(8, total)
        bb.putInt(12, jlen)
        bb.putInt(16, CHUNK_JSON)
        jb.copyInto(out, 20)
        for (i in (20 + jb.size) until (20 + jlen)) out[i] = 0x20.toByte()
        if (bin.isNotEmpty()) {
            val o = 20 + jlen
            bb.putInt(o, blen)
            bb.putInt(o + 4, CHUNK_BIN)
            bin.copyInto(out, o + 8)
        }
        return out
    }

    fun readFloatAccessor(json: JsonObject, bin: ByteArray, ai: Int): FloatArray {
        val accessors = json["accessors"]?.jsonArray ?: emptyList()
        val bufferViews = json["bufferViews"]?.jsonArray ?: emptyList()
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        return GlbLoader.readFloatAccessor(accessors, bufferViews, bb, ai)
    }

    private fun hashFloats(f: FloatArray): String {
        var h = 2166136261u
        for (v in f) {
            val bits = v.toRawBits().toUInt()
            h = (h xor bits) * 16777619u
        }
        return "${f.size}:$h"
    }

    private fun sameFloats(a: FloatArray, b: FloatArray): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (a[i] != b[i] && !(a[i] == 0f && b[i] == 0f)) return false
        }
        return true
    }

    private class ExtraView(val bytes: ByteArray, val target: Int? = null, val byteStride: Int? = null)

    fun compactMorphTargets(
        srcJson: JsonObject,
        bin: ByteArray,
        quantize: Boolean = false,
        sparse: Boolean = true
    ): Triple<JsonObject, ByteArray, MorphPackStats> {
        val mutable = srcJson.toMutableMap()
        val targetAcc = LinkedHashSet<Int>()
        val meshes = (srcJson["meshes"]?.jsonArray ?: emptyList()).map { it.jsonObject }
        for (m in meshes) {
            for (p in m["primitives"]?.jsonArray ?: emptyList()) {
                for (t in p.jsonObject["targets"]?.jsonArray ?: emptyList()) {
                    for ((_, v) in t.jsonObject) {
                        v.jsonPrimitive.intOrNull?.let { targetAcc.add(it) }
                    }
                }
            }
        }
        if (targetAcc.isEmpty()) {
            val (dedupedJson, _) = dedupeSkins(JsonObject(mutable), bin)
            val (rj, rb) = repack(dedupedJson, bin, emptyList())
            return Triple(rj, rb, MorphPackStats())
        }

        val accessors = (srcJson["accessors"]?.jsonArray ?: emptyList()).map { it.jsonObject }.toMutableList()
        val extraViews = ArrayList<ExtraView>()
        fun addView(bytes: ByteArray, target: Int? = null, byteStride: Int? = null): Int {
            extraViews.add(ExtraView(bytes, target, byteStride))
            return -extraViews.size
        }

        val byHash = HashMap<String, Pair<Int, FloatArray>>()
        val remapAcc = HashMap<Int, Int>()
        var sparseCount = 0
        var denseCount = 0
        var zeroCount = 0
        var quantCount = 0
        var sharedCount = 0

        for (ai in targetAcc) {
            val a = accessors[ai]
            val compType = a["componentType"]?.jsonPrimitive?.intOrNull
            val type = a["type"]?.jsonPrimitive?.content
            if (compType != FLOAT || type != "VEC3") continue
            val data = readFloatAccessor(srcJson, bin, ai)
            val n = a["count"]?.jsonPrimitive?.intOrNull ?: (data.size / 3)
            val key = hashFloats(data)
            val prev = byHash[key]
            if (prev != null && sameFloats(prev.second, data)) {
                remapAcc[ai] = prev.first
                sharedCount++
                continue
            }
            byHash[key] = ai to data

            var maxAbs = 0f
            for (v in data) {
                val av = abs(v)
                if (av > maxAbs) maxAbs = av
            }
            val q = quantize && maxAbs <= 1f

            val defMap = LinkedHashMap<String, JsonElement>()
            a["name"]?.let { defMap["name"] = it }
            defMap["componentType"] = JsonPrimitive(if (q) SHORT else FLOAT)
            defMap["count"] = JsonPrimitive(n)
            defMap["type"] = JsonPrimitive("VEC3")
            if (q) {
                defMap["normalized"] = JsonPrimitive(true)
                quantCount++
            }

            if (q) {
                val stored = ShortArray(data.size) { i ->
                    (data[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                }
                val nz = ArrayList<Int>()
                for (i in 0 until n) {
                    if (stored[3 * i] != 0.toShort() || stored[3 * i + 1] != 0.toShort() || stored[3 * i + 2] != 0.toShort()) {
                        nz.add(i)
                    }
                }
                val minV = intArrayOf(Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
                val maxV = intArrayOf(Int.MIN_VALUE, Int.MIN_VALUE, Int.MIN_VALUE)
                for (i in 0 until n) {
                    for (c in 0 until 3) {
                        val v = stored[3 * i + c].toInt()
                        if (v < minV[c]) minV[c] = v
                        if (v > maxV[c]) maxV[c] = v
                    }
                }
                if (nz.isEmpty()) {
                    zeroCount++
                    defMap["min"] = buildJsonArray { repeat(3) { add(JsonPrimitive(0)) } }
                    defMap["max"] = buildJsonArray { repeat(3) { add(JsonPrimitive(0)) } }
                } else {
                    defMap["min"] = buildJsonArray { for (c in 0 until 3) add(JsonPrimitive(minV[c])) }
                    defMap["max"] = buildJsonArray { for (c in 0 until 3) add(JsonPrimitive(maxV[c])) }
                    val elem = 6
                    val denseBytes = n * 8
                    val idxSize = if (n < 65536) 2 else 4
                    val sparseBytes = nz.size * (idxSize + elem)
                    if (sparse && sparseBytes < denseBytes) {
                        val ib = ByteArray(nz.size * idxSize)
                        val idv = ByteBuffer.wrap(ib).order(ByteOrder.LITTLE_ENDIAN)
                        for (k in nz.indices) {
                            if (idxSize == 2) idv.putShort(k * 2, nz[k].toShort()) else idv.putInt(k * 4, nz[k])
                        }
                        val vb = ByteArray(nz.size * elem)
                        val vdv = ByteBuffer.wrap(vb).order(ByteOrder.LITTLE_ENDIAN)
                        for (k in nz.indices) {
                            val vIdx = nz[k]
                            for (c in 0 until 3) {
                                vdv.putShort((k * 3 + c) * 2, stored[3 * vIdx + c])
                            }
                        }
                        val ivId = addView(ib)
                        val vvId = addView(vb)
                        defMap["sparse"] = buildJsonObject {
                            put("count", nz.size)
                            put("indices", buildJsonObject {
                                put("bufferView", ivId)
                                put("componentType", if (idxSize == 2) USHORT else UINT)
                            })
                            put("values", buildJsonObject { put("bufferView", vvId) })
                        }
                        sparseCount++
                    } else {
                        val stride = 8
                        val b = ByteArray(n * stride)
                        val dv = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until n) {
                            for (c in 0 until 3) dv.putShort(i * stride + c * 2, stored[3 * i + c])
                        }
                        val bvId = addView(b, target = 34962, byteStride = stride)
                        defMap["bufferView"] = JsonPrimitive(bvId)
                        denseCount++
                    }
                }
            } else {
                val nz = ArrayList<Int>()
                for (i in 0 until n) {
                    if (data[3 * i] != 0f || data[3 * i + 1] != 0f || data[3 * i + 2] != 0f) nz.add(i)
                }
                val minV = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                val maxV = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
                for (i in 0 until n) {
                    for (c in 0 until 3) {
                        val v = data[3 * i + c]
                        if (v < minV[c]) minV[c] = v
                        if (v > maxV[c]) maxV[c] = v
                    }
                }
                if (nz.isEmpty()) {
                    zeroCount++
                    defMap["min"] = buildJsonArray { repeat(3) { add(JsonPrimitive(0f)) } }
                    defMap["max"] = buildJsonArray { repeat(3) { add(JsonPrimitive(0f)) } }
                } else {
                    defMap["min"] = buildJsonArray { for (c in 0 until 3) add(JsonPrimitive(minV[c])) }
                    defMap["max"] = buildJsonArray { for (c in 0 until 3) add(JsonPrimitive(maxV[c])) }
                    val elem = 12
                    val denseBytes = n * 12
                    val idxSize = if (n < 65536) 2 else 4
                    val sparseBytes = nz.size * (idxSize + elem)
                    if (sparse && sparseBytes < denseBytes) {
                        val ib = ByteArray(nz.size * idxSize)
                        val idv = ByteBuffer.wrap(ib).order(ByteOrder.LITTLE_ENDIAN)
                        for (k in nz.indices) {
                            if (idxSize == 2) idv.putShort(k * 2, nz[k].toShort()) else idv.putInt(k * 4, nz[k])
                        }
                        val vb = ByteArray(nz.size * elem)
                        val vdv = ByteBuffer.wrap(vb).order(ByteOrder.LITTLE_ENDIAN)
                        for (k in nz.indices) {
                            val vIdx = nz[k]
                            for (c in 0 until 3) vdv.putFloat((k * 3 + c) * 4, data[3 * vIdx + c])
                        }
                        val ivId = addView(ib)
                        val vvId = addView(vb)
                        defMap["sparse"] = buildJsonObject {
                            put("count", nz.size)
                            put("indices", buildJsonObject {
                                put("bufferView", ivId)
                                put("componentType", if (idxSize == 2) USHORT else UINT)
                            })
                            put("values", buildJsonObject { put("bufferView", vvId) })
                        }
                        sparseCount++
                    } else {
                        val b = ByteArray(n * 12)
                        val dv = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until n) {
                            for (c in 0 until 3) dv.putFloat(i * 12 + c * 4, data[3 * i + c])
                        }
                        val bvId = addView(b, target = 34962, byteStride = 12)
                        defMap["bufferView"] = JsonPrimitive(bvId)
                        denseCount++
                    }
                }
            }
            accessors[ai] = JsonObject(defMap)
        }

        mutable["accessors"] = JsonArray(accessors)

        // Remap shared targets inside meshes
        if (remapAcc.isNotEmpty()) {
            val newMeshes = meshes.map { m ->
                val mm = m.toMutableMap()
                val newPrims = (m["primitives"]?.jsonArray ?: emptyList()).map { pEl ->
                    val pm = pEl.jsonObject.toMutableMap()
                    val tgs = pm["targets"]?.jsonArray
                    if (tgs != null) {
                        pm["targets"] = JsonArray(tgs.map { tEl ->
                            val tm = tEl.jsonObject.toMutableMap()
                            for ((k, v) in tm.entries.toList()) {
                                val oldAi = v.jsonPrimitive.intOrNull
                                if (oldAi != null && oldAi in remapAcc) {
                                    tm[k] = JsonPrimitive(remapAcc.getValue(oldAi))
                                }
                            }
                            JsonObject(tm)
                        })
                    }
                    JsonObject(pm)
                }
                mm["primitives"] = JsonArray(newPrims)
                JsonObject(mm)
            }
            mutable["meshes"] = JsonArray(newMeshes)
        }

        val (dedupedJson, _) = dedupeSkins(JsonObject(mutable), bin)
        val withExt = dedupedJson.toMutableMap()
        if (quantCount > 0) {
            val used = ((withExt["extensionsUsed"]?.jsonArray ?: emptyList()).map { it.jsonPrimitive.content } + "KHR_mesh_quantization").distinct()
            val req = ((withExt["extensionsRequired"]?.jsonArray ?: emptyList()).map { it.jsonPrimitive.content } + "KHR_mesh_quantization").distinct()
            withExt["extensionsUsed"] = JsonArray(used.map { JsonPrimitive(it) })
            withExt["extensionsRequired"] = JsonArray(req.map { JsonPrimitive(it) })
        }

        val (finalJson, finalBin) = repack(JsonObject(withExt), bin, extraViews)
        val stats = MorphPackStats(
            targets = targetAcc.size,
            sparse = sparseCount,
            dense = denseCount,
            zero = zeroCount,
            quantized = quantCount,
            shared = sharedCount
        )
        return Triple(finalJson, finalBin, stats)
    }

    fun dedupeSkins(srcJson: JsonObject, bin: ByteArray): Pair<JsonObject, Boolean> {
        val skinsArr = srcJson["skins"]?.jsonArray ?: return srcJson to false
        if (skinsArr.size < 2) return srcJson to false
        val first = LinkedHashMap<String, Int>()
        val remap = IntArray(skinsArr.size)
        val kept = ArrayList<JsonElement>()
        skinsArr.forEachIndexed { i, el ->
            val s = el.jsonObject
            val jointsKey = (s["joints"]?.jsonArray ?: emptyList()).joinToString(",") { it.jsonPrimitive.content }
            val skel = s["skeleton"]?.jsonPrimitive?.content ?: ""
            val ibmIdx = s["inverseBindMatrices"]?.jsonPrimitive?.intOrNull
            val ibmKey = if (ibmIdx != null) hashFloats(readFloatAccessor(srcJson, bin, ibmIdx)) else ""
            val k = "$jointsKey|$skel|$ibmKey"
            val existing = first[k]
            if (existing == null) {
                first[k] = kept.size
                remap[i] = kept.size
                kept.add(el)
            } else {
                remap[i] = existing
            }
        }
        val m = srcJson.toMutableMap()
        m["skins"] = JsonArray(kept)
        val nodes = srcJson["nodes"]?.jsonArray?.map { el ->
            val nm = el.jsonObject.toMutableMap()
            val skIdx = nm["skin"]?.jsonPrimitive?.intOrNull
            if (skIdx != null) nm["skin"] = JsonPrimitive(remap[skIdx])
            JsonObject(nm)
        }
        if (nodes != null) m["nodes"] = JsonArray(nodes)
        return JsonObject(m) to true
    }

    private fun repack(
        srcJson: JsonObject,
        bin: ByteArray,
        extra: List<ExtraView>
    ): Pair<JsonObject, ByteArray> {
        val usedAcc = LinkedHashSet<Int>()
        fun mark(v: Int?) { if (v != null) usedAcc.add(v) }
        for (m in srcJson["meshes"]?.jsonArray ?: emptyList()) {
            for (p in m.jsonObject["primitives"]?.jsonArray ?: emptyList()) {
                val po = p.jsonObject
                po["attributes"]?.jsonObject?.values?.forEach { mark(it.jsonPrimitive.intOrNull) }
                mark(po["indices"]?.jsonPrimitive?.intOrNull)
                for (t in po["targets"]?.jsonArray ?: emptyList()) {
                    t.jsonObject.values.forEach { mark(it.jsonPrimitive.intOrNull) }
                }
            }
        }
        for (s in srcJson["skins"]?.jsonArray ?: emptyList()) {
            mark(s.jsonObject["inverseBindMatrices"]?.jsonPrimitive?.intOrNull)
        }
        for (an in srcJson["animations"]?.jsonArray ?: emptyList()) {
            for (s in an.jsonObject["samplers"]?.jsonArray ?: emptyList()) {
                mark(s.jsonObject["input"]?.jsonPrimitive?.intOrNull)
                mark(s.jsonObject["output"]?.jsonPrimitive?.intOrNull)
            }
        }

        val srcAccessors = srcJson["accessors"]?.jsonArray ?: emptyList()
        val accMap = HashMap<Int, Int>()
        val keptAccessors = ArrayList<MutableMap<String, JsonElement>>()
        srcAccessors.forEachIndexed { i, el ->
            if (i in usedAcc) {
                accMap[i] = keptAccessors.size
                keptAccessors.add(el.jsonObject.toMutableMap())
            }
        }
        fun ra(i: Int): Int = accMap.getValue(i)

        val root = srcJson.toMutableMap()
        // Remap accessor indices in meshes, skins, animations
        root["meshes"]?.jsonArray?.let { arr ->
            root["meshes"] = JsonArray(arr.map { mEl ->
                val mm = mEl.jsonObject.toMutableMap()
                mm["primitives"] = JsonArray((mm["primitives"]?.jsonArray ?: emptyList()).map { pEl ->
                    val pm = pEl.jsonObject.toMutableMap()
                    pm["attributes"]?.jsonObject?.let { attr ->
                        pm["attributes"] = JsonObject(attr.mapValues { (_, v) -> JsonPrimitive(ra(v.jsonPrimitive.intOrNull!!)) })
                    }
                    pm["indices"]?.jsonPrimitive?.intOrNull?.let { pm["indices"] = JsonPrimitive(ra(it)) }
                    pm["targets"]?.jsonArray?.let { tgs ->
                        pm["targets"] = JsonArray(tgs.map { tEl ->
                            JsonObject(tEl.jsonObject.mapValues { (_, v) -> JsonPrimitive(ra(v.jsonPrimitive.intOrNull!!)) })
                        })
                    }
                    JsonObject(pm)
                })
                JsonObject(mm)
            })
        }
        root["skins"]?.jsonArray?.let { arr ->
            root["skins"] = JsonArray(arr.map { sEl ->
                val sm = sEl.jsonObject.toMutableMap()
                sm["inverseBindMatrices"]?.jsonPrimitive?.intOrNull?.let { sm["inverseBindMatrices"] = JsonPrimitive(ra(it)) }
                JsonObject(sm)
            })
        }
        root["animations"]?.jsonArray?.let { arr ->
            root["animations"] = JsonArray(arr.map { aEl ->
                val am = aEl.jsonObject.toMutableMap()
                am["samplers"] = JsonArray((am["samplers"]?.jsonArray ?: emptyList()).map { sEl ->
                    val sm = sEl.jsonObject.toMutableMap()
                    sm["input"]?.jsonPrimitive?.intOrNull?.let { sm["input"] = JsonPrimitive(ra(it)) }
                    sm["output"]?.jsonPrimitive?.intOrNull?.let { sm["output"] = JsonPrimitive(ra(it)) }
                    JsonObject(sm)
                })
                JsonObject(am)
            })
        }

        // Collect all referenced bufferViews & rebuild bin chunk
        val srcViews = srcJson["bufferViews"]?.jsonArray ?: emptyList()
        val viewMap = HashMap<Int, Int>()
        val views = ArrayList<JsonObject>()
        val baos = ByteArrayOutputStream()
        var off = 0

        fun place(bytes: ByteArray, props: Map<String, JsonElement>): Int {
            val pad = (4 - (off % 4)) % 4
            repeat(pad) { baos.write(0) }
            off += pad
            val idx = views.size
            val viewObj = LinkedHashMap<String, JsonElement>()
            viewObj["buffer"] = JsonPrimitive(0)
            viewObj["byteOffset"] = JsonPrimitive(off)
            viewObj["byteLength"] = JsonPrimitive(bytes.size)
            viewObj.putAll(props)
            views.add(JsonObject(viewObj))
            baos.write(bytes)
            off += bytes.size
            return idx
        }

        fun resolveView(old: Int): Int {
            viewMap[old]?.let { return it }
            val idx = if (old < 0) {
                val e = extra[-old - 1]
                val props = LinkedHashMap<String, JsonElement>()
                e.target?.let { props["target"] = JsonPrimitive(it) }
                e.byteStride?.let { props["byteStride"] = JsonPrimitive(it) }
                place(e.bytes, props)
            } else {
                val bv = srcViews[old].jsonObject
                val bo = bv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
                val bl = bv["byteLength"]?.jsonPrimitive?.intOrNull ?: 0
                val props = LinkedHashMap<String, JsonElement>()
                for (k in listOf("byteStride", "target", "name", "extras")) {
                    bv[k]?.let { props[k] = it }
                }
                val slice = bin.copyOfRange(bo, (bo + bl).coerceAtMost(bin.size))
                place(slice, props)
            }
            viewMap[old] = idx
            return idx
        }

        for (am in keptAccessors) {
            am["bufferView"]?.jsonPrimitive?.intOrNull?.let { old ->
                am["bufferView"] = JsonPrimitive(resolveView(old))
            }
            am["sparse"]?.jsonObject?.let { sp ->
                val spm = sp.toMutableMap()
                spm["indices"]?.jsonObject?.let { ind ->
                    val im = ind.toMutableMap()
                    im["bufferView"]?.jsonPrimitive?.intOrNull?.let { im["bufferView"] = JsonPrimitive(resolveView(it)) }
                    spm["indices"] = JsonObject(im)
                }
                spm["values"]?.jsonObject?.let { vals ->
                    val vm = vals.toMutableMap()
                    vm["bufferView"]?.jsonPrimitive?.intOrNull?.let { vm["bufferView"] = JsonPrimitive(resolveView(it)) }
                    spm["values"] = JsonObject(vm)
                }
                am["sparse"] = JsonObject(spm)
            }
        }

        val imagesArr = root["images"]?.jsonArray?.map { el ->
            val im = el.jsonObject.toMutableMap()
            im["bufferView"]?.jsonPrimitive?.intOrNull?.let { old ->
                im["bufferView"] = JsonPrimitive(resolveView(old))
            }
            JsonObject(im)
        }
        if (imagesArr != null) root["images"] = JsonArray(imagesArr)

        val tailPad = (4 - (off % 4)) % 4
        repeat(tailPad) { baos.write(0) }
        off += tailPad

        root["accessors"] = JsonArray(keptAccessors.map { JsonObject(it) })
        root["bufferViews"] = JsonArray(views)
        if (off > 0) {
            root["buffers"] = buildJsonArray { add(buildJsonObject { put("byteLength", off) }) }
        } else {
            root.remove("buffers")
        }
        return JsonObject(root) to baos.toByteArray()
    }

    fun applyMetadata(srcJson: JsonObject, meta: ExportMetadataBundle): JsonObject {
        val m = srcJson.toMutableMap()
        val asset = (m["asset"]?.jsonObject ?: JsonObject(emptyMap())).toMutableMap()
        asset["version"] = JsonPrimitive("2.0")
        meta.generator?.let { asset["generator"] = JsonPrimitive(it) }
        meta.copyright?.let { asset["copyright"] = JsonPrimitive(it) }
        m["asset"] = JsonObject(asset)

        if (meta.extras != null) {
            val ex = (m["extras"]?.jsonObject ?: JsonObject(emptyMap())).toMutableMap()
            ex.putAll(meta.extras)
            m["extras"] = JsonObject(ex)
        }
        if (meta.sceneExtras != null) {
            val sceneIdx = m["scene"]?.jsonPrimitive?.intOrNull ?: 0
            val scenes = m["scenes"]?.jsonArray?.toMutableList()
            if (scenes != null && sceneIdx in scenes.indices) {
                val sc = scenes[sceneIdx].jsonObject.toMutableMap()
                val ex = (sc["extras"]?.jsonObject ?: JsonObject(emptyMap())).toMutableMap()
                ex.putAll(meta.sceneExtras)
                sc["extras"] = JsonObject(ex)
                scenes[sceneIdx] = JsonObject(sc)
                m["scenes"] = JsonArray(scenes)
            }
        }
        if (meta.animationExtras.isNotEmpty()) {
            m["animations"]?.jsonArray?.let { arr ->
                m["animations"] = JsonArray(arr.map { el ->
                    val am = el.jsonObject.toMutableMap()
                    val name = am["name"]?.jsonPrimitive?.content
                    val add = name?.let { meta.animationExtras[it] }
                    if (add != null) {
                        val ex = (am["extras"]?.jsonObject ?: JsonObject(emptyMap())).toMutableMap()
                        ex.putAll(add)
                        am["extras"] = JsonObject(ex)
                    }
                    JsonObject(am)
                })
            }
        }
        if (meta.nodeExtras.isNotEmpty() || meta.meshExtras.isNotEmpty()) {
            val meshes = m["meshes"]?.jsonArray?.map { it.jsonObject.toMutableMap() }?.toMutableList()
            m["nodes"]?.jsonArray?.let { arr ->
                m["nodes"] = JsonArray(arr.map { el ->
                    val nm = el.jsonObject.toMutableMap()
                    val name = nm["name"]?.jsonPrimitive?.content
                    val addN = name?.let { meta.nodeExtras[it] }
                    if (addN != null) {
                        val ex = (nm["extras"]?.jsonObject ?: JsonObject(emptyMap())).toMutableMap()
                        ex.putAll(addN)
                        nm["extras"] = JsonObject(ex)
                    }
                    val meshIdx = nm["mesh"]?.jsonPrimitive?.intOrNull
                    if (meshIdx != null && meshes != null && meshIdx in meshes.indices) {
                        val mm = meshes[meshIdx]
                        if (mm["name"] == null && name != null) mm["name"] = JsonPrimitive(name)
                        val addM = name?.let { meta.meshExtras[it] }
                        if (addM != null) {
                            val ex = (mm["extras"]?.jsonObject ?: JsonObject(emptyMap())).toMutableMap()
                            ex.putAll(addM)
                            mm["extras"] = JsonObject(ex)
                        }
                    }
                    JsonObject(nm)
                })
            }
            if (meshes != null) m["meshes"] = JsonArray(meshes.map { JsonObject(it) })
        }
        return JsonObject(m)
    }

    fun postProcessGlb(
        rawGlb: ByteArray,
        quantize: Boolean = false,
        metadata: ExportMetadataBundle? = null
    ): GlbPackResult {
        val (json, bin) = parseGlb(rawGlb)
        val (compactedJson, compactedBin, stats) = compactMorphTargets(json, bin, quantize = quantize)
        val finalJson = if (metadata != null) applyMetadata(compactedJson, metadata) else compactedJson
        return GlbPackResult(buildGlb(finalJson, compactedBin), finalJson, stats)
    }
}
