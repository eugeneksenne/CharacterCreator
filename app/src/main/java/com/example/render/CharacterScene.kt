package com.example.render

import com.example.core.animation.Animator
import com.example.core.animation.AnimatorState
import com.example.core.animation.Clips
import com.example.core.animation.HairCollider
import com.example.core.animation.HumanoidBinder
import com.example.core.animation.IdleVariation
import com.example.core.animation.RigNode
import com.example.core.animation.SkeletonInstance
import com.example.core.character.AssetLicenseEntry
import com.example.core.character.BodyCollidersJson
import com.example.core.character.CharacterModel
import com.example.core.character.ClothConfig
import com.example.core.character.ClothingCatalog
import com.example.core.character.ClothingColors
import com.example.core.character.ClothingRules
import com.example.core.character.HairManifest
import com.example.core.character.JointsSidecar
import com.example.core.gltf.CharacterSettings
import com.example.core.gltf.ExportCharacterInput
import com.example.core.gltf.ExportOptions
import com.example.core.gltf.ExportPartInput
import com.example.core.gltf.GlbExporter
import com.example.core.gltf.GlbImageData
import com.example.core.gltf.GlbLoader
import com.example.core.gltf.GlbMaterialData
import com.example.core.gltf.GlbPrimitiveData
import com.example.core.gltf.GlbSceneData
import com.example.core.gltf.GlbTextureData
import com.example.core.gltf.SettingsCodec
import com.example.core.gltf.TextureImageProcessor
import com.example.core.math.QMath
import com.example.core.simulation.BodyLayerHandle
import com.example.core.simulation.BreastPhysics
import com.example.core.simulation.ClothPartHandle
import com.example.core.simulation.ClothProxyOutput
import com.example.core.simulation.ClothRuntime
import com.example.core.simulation.EyeLife
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

interface AssetProvider {
    fun readAsset(name: String): ByteArray
    fun readOptionalAsset(name: String): ByteArray?
}

class SceneMeshPart(
    override val key: String,
    val name: String,
    val kind: String,
    override val clothingId: String? = null,
    val clothingSlot: String? = null,
    override val layer: Int = 0,
    override val collidesAsLayer: Boolean = true,
    override val clothConfig: ClothConfig? = null,
    override val primitive: GlbPrimitiveData,
    override val defaultWeights: FloatArray,
    val material: GlbMaterialData,
    val textures: List<GlbTextureData>,
    val images: List<GlbImageData>
) : ClothPartHandle {
    override var visible: Boolean = true
    var covered: Boolean = false
    val fullIndex: IntArray = primitive.indices.copyOf()
    override var currentIndex: IntArray = primitive.indices.copyOf()
        set(value) {
            field = value
            indexRevision++
        }
    override val currentInfluences: FloatArray = defaultWeights.copyOf()
    private val lastEvaluated: FloatArray = FloatArray(defaultWeights.size) { Float.NaN }
    val morphedPositions: FloatArray = primitive.positions.copyOf()
    val morphedNormals: FloatArray? = primitive.normals?.copyOf()
    var geomRevision: Int = 1
        private set
    var indexRevision: Int = 1
        private set

    var primaryHex: String? = null
    var secondaryHex: String? = null

    val targetIndexByName: Map<String, Int> = buildMap {
        primitive.targetNames.forEachIndexed { idx, nm -> put(nm, idx) }
    }

    fun evaluateMorphsIfDirty() {
        var dirty = false
        for (i in currentInfluences.indices) {
            if (abs(currentInfluences[i] - lastEvaluated[i]) > 1e-6f) {
                dirty = true
                break
            }
        }
        if (!dirty) return

        primitive.positions.copyInto(morphedPositions)
        primitive.normals?.copyInto(morphedNormals!!)

        for (t in currentInfluences.indices) {
            val w = currentInfluences[t]
            lastEvaluated[t] = w
            if (w == 0f) continue
            val dp = primitive.morphPos.getOrNull(t) ?: continue
            for (k in morphedPositions.indices) morphedPositions[k] += w * dp[k]
            val dn = primitive.morphNrm.getOrNull(t)
            if (morphedNormals != null && dn != null) {
                for (k in morphedNormals.indices) morphedNormals[k] += w * dn[k]
            }
        }
        if (morphedNormals != null) {
            var k = 0
            while (k + 2 < morphedNormals.size) {
                val nx = morphedNormals[k]; val ny = morphedNormals[k + 1]; val nz = morphedNormals[k + 2]
                val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat()
                if (l > 1e-6f) {
                    morphedNormals[k] = nx / l; morphedNormals[k + 1] = ny / l; morphedNormals[k + 2] = nz / l
                }
                k += 3
            }
        }
        geomRevision++
    }
}

class CharacterScene(private val assets: AssetProvider) {
    private val json = Json { ignoreUnknownKeys = true }
    val lock = Any()
    val camera = OrbitCamera()

    var ready: Boolean = false
        private set
    var bodyPart: SceneMeshPart? = null
        private set
    var bodyJiggleJson: JsonObject? = null
        private set
    var skeleton: SkeletonInstance? = null
        private set
    var humanoid: HumanoidBinder? = null
        private set
    var animator: Animator? = null
        private set
    var idleVary: IdleVariation? = null
        private set
    var jointsSidecar: JointsSidecar? = null
        private set
    var hairManifest: HairManifest? = null
        private set
    var clothingCatalog: ClothingCatalog? = null
        private set
    var collidersJson: BodyCollidersJson? = null
        private set
    var assetLicenses: List<AssetLicenseEntry> = emptyList()
        private set
    var clothRuntime: ClothRuntime? = null
        private set

    val values: MutableMap<String, Float> = CharacterModel.defaultValues()
    var skinColor: String = CharacterModel.DEFAULT_TINTS.getValue("skin")
    var hairColor: String = CharacterModel.DEFAULT_TINTS.getValue("hairColor")
    var browColor: String = CharacterModel.DEFAULT_TINTS.getValue("browColor")
    var eyeColor: String = CharacterModel.DEFAULT_TINTS.getValue("eyeColor")
    var lashesColor: String = CharacterModel.DEFAULT_TINTS.getValue("lashes")

    var currentHairId: String? = null
        private set
    var blinkEnabled: Boolean = true
    var lookMode: String = "camera"
    var hairCollideEnabled: Boolean = true
    var clothEnabled: Boolean = true
    var windStrength: Float = 0f
    var breastPhysicsEnabled: Boolean = true
    var idleVaryEnabled: Boolean = true
    var underwearEnabled: Boolean = true

    val eyeLife = EyeLife(blink = true)
    val breastPhysics = BreastPhysics()

    val baseParts = ArrayList<SceneMeshPart>()
    val hairCache = LinkedHashMap<String, List<SceneMeshPart>>()
    val hairColliders = LinkedHashMap<SceneMeshPart, HairCollider>()
    val clothingCache = LinkedHashMap<String, List<SceneMeshPart>>()
    val wornOutfit = ArrayList<String>()
    val clothColors = LinkedHashMap<String, ClothingColors>()

    private var bodyLayerIndex: IntArray = IntArray(0)
    private var eyeHeadNode: RigNode? = null
    private var eyeRestQ: FloatArray = QMath.qIdentity()
    private var eyeLocalPos: FloatArray = floatArrayOf(0f, 0.05f, 0.1f)
    private var breastBone: RigNode? = null
    private var breastRestQInv: FloatArray = QMath.qIdentity()
    private var lastBreastScale: Float = 0f
    private var lastBreastSupport: Float = 0f
    private var lastBreastWeights: Map<String, Float> = BreastPhysics.zeroWeights()
    private var lastEyeWeights: Map<String, Float> = emptyMap()

    @Volatile
    var touchActive: Boolean = false
    @Volatile
    var touchNdcX: Float = 0f
    @Volatile
    var touchNdcY: Float = 0f
    @Volatile
    var touchAspect: Float = 1f

    fun initBase() {
        val bodyBytes = assets.readAsset("base_body.glb")
        val glb = GlbLoader.parse(bodyBytes)

        jointsSidecar = assets.readOptionalAsset("base_body.joints.json")?.let {
            json.decodeFromString(JointsSidecar.serializer(), it.decodeToString())
        }
        hairManifest = assets.readOptionalAsset("hair.json")?.let {
            json.decodeFromString(HairManifest.serializer(), it.decodeToString())
        }
        clothingCatalog = assets.readOptionalAsset("clothing.json")?.let {
            json.decodeFromString(ClothingCatalog.serializer(), it.decodeToString())
        }
        collidersJson = assets.readOptionalAsset("body_colliders.json")?.let {
            json.decodeFromString(BodyCollidersJson.serializer(), it.decodeToString())
        }
        assetLicenses = assets.readOptionalAsset("asset_licenses.json")?.let {
            json.decodeFromString(ListSerializer(AssetLicenseEntry.serializer()), it.decodeToString())
        } ?: emptyList()

        synchronized(lock) {
            val skel = SkeletonInstance.fromGlbScene(glb)
            skeleton = skel
            baseParts.clear()

            for (node in glb.nodes) {
                val mIdx = node.meshIndex ?: continue
                val mesh = glb.meshes.getOrNull(mIdx) ?: continue
                val srcSkin = node.skinIndex?.let { glb.skins.getOrNull(it) }
                mesh.primitives.forEachIndexed { pi, prim ->
                    val remappedPrim = if (srcSkin != null && prim.skinIndices != null) {
                        val (mapped, _) = SkeletonInstance.remapSkinIndices(prim, srcSkin.joints, glb.nodes, skel)
                        if (mapped != null) prim.copy(skinIndices = mapped) else prim
                    } else prim
                    val mat = prim.materialIndex?.let { glb.materials.getOrNull(it) }
                        ?: GlbMaterialData("Default")
                    val partName = if (mesh.primitives.size > 1) "${mesh.name}_${pi + 1}" else mesh.name
                    val kind = classifyBasePart(partName, mat.name)
                    if (kind == "body") {
                        bodyJiggleJson = mesh.extras?.get("ccJiggle") as? JsonObject
                    }
                    val part = SceneMeshPart(
                        key = "base:$partName",
                        name = partName,
                        kind = kind,
                        primitive = remappedPrim,
                        defaultWeights = mesh.defaultWeights,
                        material = mat,
                        textures = glb.textures,
                        images = glb.images
                    )
                    baseParts.add(part)
                    if (kind == "body" && bodyPart == null) bodyPart = part
                }
            }

            if (bodyPart == null) bodyPart = baseParts.firstOrNull()
            bodyLayerIndex = bodyPart?.fullIndex ?: IntArray(0)

            applyAllSlidersAndSkeletonLocked()

            val h = HumanoidBinder(skel)
            humanoid = h
            animator = Animator(h, Clips.CLIPS) { values.toMap() }
            idleVary = IdleVariation(seed = 1)

            initEyeAndBreastRigsLocked()
            clothRuntime = ClothRuntime(collidersJson).apply {
                setEnabled(clothEnabled)
                setWind(windStrength)
            }

            // Initialize default clothing colors
            clothingCatalog?.items?.forEach { item ->
                clothColors[item.id] = item.colors
            }

            ready = true
        }
    }

    fun loadInitialHairAndOutfit() {
        val defaultHair = hairManifest?.default
        if (defaultHair != null) {
            setHair(defaultHair)
        }
        setOutfit(null)
    }

    private fun classifyBasePart(name: String, matName: String): String {
        if (name == "Body" || matName == "Skin") return "body"
        if (name.startsWith("Eyebrows") || matName == "Eyebrow") return "brows"
        if (name.startsWith("Eyelashes") || matName == "Eyelash") return "lashes"
        if (name.startsWith("Teeth") || matName == "Teeth") return "teeth"
        if (name.startsWith("Tongue") || matName == "Tongue") return "tongue"
        if (name.startsWith("Eyes") || matName in setOf("Eye", "Iris", "Cornea", "Sclera")) return "eyes"
        return "other"
    }

    private fun initEyeAndBreastRigsLocked() {
        val skel = skeleton ?: return
        skel.root.updateWorldMatrices()
        val headIdx = skel.byName["head"]
        if (headIdx != null) {
            val head = skel.bones[headIdx]
            eyeHeadNode = head
            eyeRestQ = head.worldQuaternion()

            // Eye center in world -> local
            val eyeParts = baseParts.filter { it.kind == "eyes" }
            var cx = 0f; var cy = 1.553f; var cz = 0.118f
            if (eyeParts.isNotEmpty()) {
                var x0 = Float.POSITIVE_INFINITY; var y0 = Float.POSITIVE_INFINITY; var z0 = Float.POSITIVE_INFINITY
                var x1 = Float.NEGATIVE_INFINITY; var y1 = Float.NEGATIVE_INFINITY; var z1 = Float.NEGATIVE_INFINITY
                for (ep in eyeParts) {
                    ep.evaluateMorphsIfDirty()
                    val pos = ep.morphedPositions
                    var i = 0
                    while (i + 2 < pos.size) {
                        x0 = min(x0, pos[i]); y0 = min(y0, pos[i + 1]); z0 = min(z0, pos[i + 2])
                        x1 = max(x1, pos[i]); y1 = max(y1, pos[i + 1]); z1 = max(z1, pos[i + 2])
                        i += 3
                    }
                }
                if (x0.isFinite()) {
                    cx = (x0 + x1) * 0.5f; cy = (y0 + y1) * 0.5f; cz = (z0 + z1) * 0.5f
                }
            }
            val headInv = QMath.mat4Invert(head.worldMatrix)
            eyeLocalPos = QMath.mat4TransformPoint(headInv, floatArrayOf(cx, cy, cz))
        }

        val chestIdx = skel.byName["spine_03"]
        if (chestIdx != null) {
            val cb = skel.bones[chestIdx]
            breastBone = cb
            breastRestQInv = QMath.qConj(cb.worldQuaternion())
        }
    }

    fun allPartsSnapshot(): List<SceneMeshPart> {
        val out = ArrayList<SceneMeshPart>(baseParts.size + hairCache.size * 2 + clothingCache.size * 2)
        out.addAll(baseParts)
        for (list in hairCache.values) out.addAll(list)
        for (list in clothingCache.values) out.addAll(list)
        return out
    }

    fun visiblePartsSnapshot(): List<SceneMeshPart> =
        allPartsSnapshot().filter { it.visible && !it.covered }

    private fun applySlidersToPart(part: SceneMeshPart, infl: Map<String, Float>) {
        for ((morphName, weight) in infl) {
            val idx = part.targetIndexByName[morphName] ?: continue
            part.currentInfluences[idx] = weight
        }
    }

    private fun applyMorphDictToAll(weights: Map<String, Float>) {
        for (part in allPartsSnapshot()) {
            for ((morphName, w) in weights) {
                val idx = part.targetIndexByName[morphName] ?: continue
                part.currentInfluences[idx] = w
            }
        }
    }

    fun applyAllSlidersAndSkeletonLocked() {
        val infl = CharacterModel.sliderInfluences(values)
        for (part in allPartsSnapshot()) {
            applySlidersToPart(part, infl)
            part.evaluateMorphsIfDirty()
        }
        skeleton?.applySkeleton(jointsSidecar, values)
        animator?.bodyChanged()
        syncTintsLocked()
        calibrateHairLocked()
    }

    private fun syncTintsLocked() {
        for (part in allPartsSnapshot()) {
            val role = CharacterModel.materialRole(part.material.name)
            when (role) {
                "skin" -> part.primaryHex = skinColor
                "hair" -> part.primaryHex = hairColor
                "brows" -> part.primaryHex = browColor
                "eyes" -> part.primaryHex = eyeColor
                "lashes" -> part.primaryHex = lashesColor
            }
        }
        for (id in wornOutfit) {
            val c = clothColors[id] ?: continue
            clothingCache[id]?.forEach { part ->
                part.primaryHex = c.primary
                part.secondaryHex = c.secondary
            }
        }
    }

    private fun calibrateHairLocked() {
        val activeGarments = wornOutfit.flatMap { id ->
            clothingCache[id]?.filter { it.visible && !it.covered }?.map {
                it.evaluateMorphsIfDirty()
                it.morphedPositions
            } ?: emptyList()
        }
        for ((part, col) in hairColliders) {
            if (!part.visible) continue
            part.evaluateMorphsIfDirty()
            col.calibrate(part.morphedPositions, activeGarments)
        }
    }

    fun setSlider(id: String, value: Float) {
        synchronized(lock) {
            values[id] = value.coerceIn(-1f, 1f)
            applyAllSlidersAndSkeletonLocked()
        }
    }

    fun setSex(sex: String) {
        val g = CharacterModel.genderOfSex(sex) ?: return
        synchronized(lock) {
            values["gender"] = g
            applyAllSlidersAndSkeletonLocked()
        }
        clothingCatalog?.let { cat ->
            val next = ClothingRules.swapUnderwearForSex(cat, synchronized(lock) { wornOutfit.toList() }, sex)
            if (next != synchronized(lock) { wornOutfit.toList() }) {
                applyOutfit(next)
            }
        }
    }

    fun setColor(key: String, hex: String) {
        synchronized(lock) {
            when (key) {
                "skin" -> skinColor = hex
                "hairColor" -> hairColor = hex
                "browColor" -> browColor = hex
                "eyeColor" -> eyeColor = hex
                "lashes" -> lashesColor = hex
            }
            syncTintsLocked()
        }
    }

    fun setHair(id: String?) {
        val targetId = id?.takeIf { it.isNotEmpty() && it != "none" }
        if (targetId == null) {
            synchronized(lock) {
                currentHairId = null
                for (list in hairCache.values) for (p in list) p.visible = false
            }
            return
        }
        val alreadyLoaded = synchronized(lock) { hairCache.containsKey(targetId) }
        if (!alreadyLoaded) {
            val style = hairManifest?.styles?.firstOrNull { it.id == targetId } ?: return
            val bytes = assets.readOptionalAsset(style.file) ?: return
            val glb = GlbLoader.parse(bytes)
            synchronized(lock) {
                val skel = skeleton ?: return
                val created = ArrayList<SceneMeshPart>()
                for (node in glb.nodes) {
                    val mIdx = node.meshIndex ?: continue
                    val mesh = glb.meshes.getOrNull(mIdx) ?: continue
                    val srcSkin = node.skinIndex?.let { glb.skins.getOrNull(it) }
                    mesh.primitives.forEachIndexed { pi, prim ->
                        val remapped = if (srcSkin != null && prim.skinIndices != null) {
                            val (mapped, _) = SkeletonInstance.remapSkinIndices(prim, srcSkin.joints, glb.nodes, skel)
                            if (mapped != null) prim.copy(skinIndices = mapped) else prim
                        } else prim
                        val mat = prim.materialIndex?.let { glb.materials.getOrNull(it) } ?: GlbMaterialData("Hair")
                        val p = SceneMeshPart(
                            key = "hair:$targetId:$pi",
                            name = if (mesh.primitives.size > 1) "${mesh.name}_${pi + 1}" else mesh.name,
                            kind = "hair",
                            primitive = remapped,
                            defaultWeights = mesh.defaultWeights,
                            material = mat,
                            textures = glb.textures,
                            images = glb.images
                        )
                        p.primaryHex = hairColor
                        val col = HairCollider(skel, remapped)
                        if (col.ok && col.weightedVertices > 0) hairColliders[p] = col
                        created.add(p)
                    }
                }
                hairCache[targetId] = created
            }
        }
        synchronized(lock) {
            currentHairId = targetId
            for ((k, list) in hairCache) {
                for (p in list) p.visible = (k == targetId)
            }
            applyMorphDictToAll(CharacterModel.sliderInfluences(values))
            applyMorphDictToAll(lastEyeWeights)
            applyMorphDictToAll(lastBreastWeights)
            for (p in hairCache[targetId].orEmpty()) p.evaluateMorphsIfDirty()
            syncTintsLocked()
            calibrateHairLocked()
        }
    }

    fun setOutfit(ids: List<String>?) {
        val cat = clothingCatalog ?: return
        val sex = CharacterModel.sexOf(values)
        val uwOn = synchronized(lock) { underwearEnabled }
        val resolved = ClothingRules.outfitWithUnderwear(cat, ids, sex, uwOn)
        applyOutfit(resolved)
    }

    fun wearItem(id: String) {
        val cat = clothingCatalog ?: return
        val next = synchronized(lock) { ClothingRules.wearRules(cat, wornOutfit, id) }
        applyOutfit(next)
    }

    fun takeOffSlot(slot: String) {
        val cat = clothingCatalog ?: return
        val byId = cat.items.associateBy { it.id }
        val next = synchronized(lock) { wornOutfit.filter { byId[it]?.slot != slot } }
        applyOutfit(next)
    }

    fun setUnderwear(on: Boolean) {
        val cat = clothingCatalog ?: return
        val next = synchronized(lock) {
            underwearEnabled = on
            val rest = wornOutfit.filter { !ClothingRules.isUnderwear(cat, it) }
            if (on) ClothingRules.defaultUnderwear(cat, CharacterModel.sexOf(values)) + rest else rest
        }
        applyOutfit(next)
    }

    fun applyOutfit(ids: List<String>) {
        val cat = clothingCatalog ?: return
        val resolved = ClothingRules.resolveOutfit(cat, ids.filter { it != "none" })
        val toLoad = synchronized(lock) { resolved.filter { it !in clothingCache } }

        val loaded = LinkedHashMap<String, List<SceneMeshPart>>()
        for (id in toLoad) {
            val item = cat.items.firstOrNull { it.id == id } ?: continue
            val bytes = assets.readOptionalAsset(item.file) ?: continue
            val glb = GlbLoader.parse(bytes)
            loaded[id] = buildClothingParts(item.id, item.slot, item.layer, ClothingRules.collidesAsLayer(item), item.cloth, glb)
        }

        synchronized(lock) {
            for ((id, parts) in loaded) clothingCache[id] = parts
            wornOutfit.clear()
            wornOutfit.addAll(resolved)

            val wornSet = resolved.toSet()
            for ((id, list) in clothingCache) {
                val isOn = id in wornSet
                for (p in list) {
                    p.visible = isOn
                    p.covered = false
                }
            }

            applyMorphDictToAll(CharacterModel.sliderInfluences(values))
            applyMorphDictToAll(lastEyeWeights)
            applyMorphDictToAll(lastBreastWeights)
            applyZonesLocked()
            syncTintsLocked()
            for (p in allPartsSnapshot()) if (p.visible) p.evaluateMorphsIfDirty()
            calibrateHairLocked()
            clothRuntime?.reset()
        }
    }

    private fun buildClothingParts(
        id: String,
        slot: String,
        layer: Int,
        collidesAsLayer: Boolean,
        clothConfig: ClothConfig?,
        glb: GlbSceneData
    ): List<SceneMeshPart> {
        val skel = skeleton ?: return emptyList()
        val out = ArrayList<SceneMeshPart>()
        for (node in glb.nodes) {
            val mIdx = node.meshIndex ?: continue
            val mesh = glb.meshes.getOrNull(mIdx) ?: continue
            val srcSkin = node.skinIndex?.let { glb.skins.getOrNull(it) }
            mesh.primitives.forEachIndexed { pi, prim ->
                val remapped = if (srcSkin != null && prim.skinIndices != null) {
                    val (mapped, _) = SkeletonInstance.remapSkinIndices(prim, srcSkin.joints, glb.nodes, skel)
                    if (mapped != null) prim.copy(skinIndices = mapped) else prim
                } else prim
                val mat = prim.materialIndex?.let { glb.materials.getOrNull(it) } ?: GlbMaterialData("Cloth")
                val p = SceneMeshPart(
                    key = "cloth:$id:$pi",
                    name = if (mesh.primitives.size > 1) "${mesh.name}_${pi + 1}" else mesh.name,
                    kind = "clothing",
                    clothingId = id,
                    clothingSlot = slot,
                    layer = layer,
                    collidesAsLayer = collidesAsLayer,
                    clothConfig = clothConfig,
                    primitive = remapped,
                    // Start newly loaded garment weights at 0 for dyn_* etc. unless active
                    defaultWeights = FloatArray(remapped.morphPos.size),
                    material = mat,
                    textures = glb.textures,
                    images = glb.images
                )
                out.add(p)
            }
        }
        return out
    }

    private fun applyZonesLocked() {
        val cat = clothingCatalog ?: return
        val bp = bodyPart ?: return
        bp.currentIndex = ClothingRules.filterIndex(bp.fullIndex, bp.primitive.ccZone, ClothingRules.hiddenZoneMask(cat, wornOutfit))
        bodyLayerIndex = ClothingRules.filterIndex(bp.fullIndex, bp.primitive.ccZone, ClothingRules.layerHiddenZoneMask(cat, wornOutfit))
        for (id in wornOutfit) {
            val mask = ClothingRules.coveringZoneMask(cat, wornOutfit, id)
            for (p in clothingCache[id].orEmpty()) {
                val filtered = ClothingRules.filterIndex(p.fullIndex, p.primitive.ccZone, mask)
                p.currentIndex = filtered
                p.covered = filtered.isEmpty()
                if (p.covered) p.visible = false
            }
        }
    }

    fun setClothColor(id: String, primary: String?, secondary: String?) {
        synchronized(lock) {
            val prev = clothColors[id] ?: return
            clothColors[id] = ClothingColors(
                primary = primary ?: prev.primary,
                secondary = secondary ?: prev.secondary
            )
            syncTintsLocked()
        }
    }

    fun playClip(clip: String?) {
        synchronized(lock) {
            val anim = animator ?: return
            val was = anim.state().clip
            if (clip.isNullOrEmpty()) anim.stop() else anim.play(clip)
            if (was == null || clip.isNullOrEmpty()) {
                clothRuntime?.reset()
                breastPhysics.reset()
            }
        }
    }

    fun togglePause() {
        synchronized(lock) {
            val anim = animator ?: return
            if (anim.state().paused) anim.resume() else anim.pause()
        }
    }

    fun triggerJump() {
        synchronized(lock) {
            val anim = animator ?: return
            val st = anim.state()
            if (st.oneShot) return
            val back = if (st.clip != null && Clips.CLIPS[st.clip]?.loop != false &&
                !st.clip.startsWith("idle_") && st.clip != "fall"
            ) st.clip else "idle"
            if (st.clip == null) {
                clothRuntime?.reset()
                breastPhysics.reset()
            }
            if (st.paused) anim.resume()
            anim.play("jump", fade = 0.15f, then = back)
        }
    }

    fun setAnimSpeed(speed: Float) {
        synchronized(lock) {
            animator?.setSpeed(speed)
        }
    }

    fun applyCameraPreset(name: String) {
        val headPos = synchronized(lock) {
            val skel = skeleton
            if (skel != null) {
                skel.root.updateWorldMatrices()
                val bi = skel.byName["head"]
                if (bi != null) skel.bones[bi].worldPosition() else floatArrayOf(0f, 1.55f, 0f)
            } else floatArrayOf(0f, 1.55f, 0f)
        }
        camera.applyPreset(name, headPos)
    }

    fun resetAll() {
        synchronized(lock) {
            values.clear()
            values.putAll(CharacterModel.defaultValues())
            skinColor = CharacterModel.DEFAULT_TINTS.getValue("skin")
            hairColor = CharacterModel.DEFAULT_TINTS.getValue("hairColor")
            browColor = CharacterModel.DEFAULT_TINTS.getValue("browColor")
            eyeColor = CharacterModel.DEFAULT_TINTS.getValue("eyeColor")
            lashesColor = CharacterModel.DEFAULT_TINTS.getValue("lashes")
            blinkEnabled = true
            lookMode = "camera"
            hairCollideEnabled = true
            clothEnabled = true
            windStrength = 0f
            breastPhysicsEnabled = true
            idleVaryEnabled = true
            underwearEnabled = true
            clothingCatalog?.items?.forEach { clothColors[it.id] = it.colors }
            breastPhysics.reset()
            clothRuntime?.setEnabled(true)
            clothRuntime?.setWind(0f)
            clothRuntime?.reset()
            applyAllSlidersAndSkeletonLocked()
        }
        setHair(hairManifest?.default)
        setOutfit(null)
    }

    fun currentSettings(): CharacterSettings = synchronized(lock) {
        SettingsCodec.makeSettings(
            sex = CharacterModel.sexOf(values),
            values = values,
            colors = mapOf(
                "skin" to skinColor,
                "eyeColor" to eyeColor,
                "hairColor" to hairColor,
                "browColor" to browColor
            ),
            hair = currentHairId,
            outfit = wornOutfit,
            clothColors = clothColors,
            sliderIds = CharacterModel.SLIDER_IDS
        )
    }

    fun applySettings(settings: CharacterSettings) {
        val norm = SettingsCodec.normalizeSettings(settings, CharacterModel.SLIDER_IDS)
        setSex(norm.sex)
        synchronized(lock) {
            for (id in CharacterModel.SLIDER_IDS) {
                if (id != "gender" && id in norm.values) {
                    values[id] = norm.values.getValue(id)
                }
            }
            norm.colors["skin"]?.let { skinColor = it }
            norm.colors["eyeColor"]?.let { eyeColor = it }
            norm.colors["hairColor"]?.let { hairColor = it }
            norm.colors["browColor"]?.let { browColor = it }
            applyAllSlidersAndSkeletonLocked()
        }
        setHair(norm.hair)
        val cat = clothingCatalog
        if (cat != null) {
            val known = norm.outfit.filter { id -> cat.items.any { it.id == id } }
            val hasUw = known.any { ClothingRules.isUnderwear(cat, it) }
            if (known.isEmpty()) {
                applyOutfit(emptyList())
            } else {
                synchronized(lock) { if (!hasUw) underwearEnabled = false }
                applyOutfit(known)
            }
            for ((id, c) in norm.clothColors) {
                if (id in known) setClothColor(id, c.primary, c.secondary)
            }
        }
    }

    fun exportGlb(
        options: ExportOptions,
        textureProcessor: TextureImageProcessor,
        onProgress: (Float, String) -> Unit
    ): ByteArray {
        val input: ExportCharacterInput = synchronized(lock) {
            val skel = skeleton ?: throw IllegalStateException("Body not loaded yet")
            val cat = clothingCatalog
            val bp = bodyPart
            val exportParts = allPartsSnapshot().map { p ->
                val item = p.clothingId?.let { cid -> cat?.items?.firstOrNull { it.id == cid } }
                ExportPartInput(
                    name = p.name,
                    kind = p.kind,
                    visible = p.visible,
                    covered = p.covered,
                    clothingId = p.clothingId,
                    clothingSlot = p.clothingSlot,
                    clothingLayer = p.layer,
                    clothConfig = p.clothConfig,
                    primitive = p.primitive,
                    fullIndex = p.fullIndex,
                    filteredIndex = p.currentIndex,
                    material = p.material,
                    primaryHex = p.primaryHex,
                    secondaryHex = p.secondaryHex,
                    textures = p.textures,
                    images = p.images
                )
            }
            val hiddenZones = if (cat != null) {
                val mask = ClothingRules.hiddenZoneMask(cat, wornOutfit)
                cat.bodyZones.keys.filter { (cat.bodyZones[it] ?: 0) and mask != 0 }
            } else emptyList()

            ExportCharacterInput(
                settings = currentSettings(),
                options = options,
                values = values.toMap(),
                skeleton = skel,
                humanoid = humanoid,
                parts = exportParts,
                bodyZones = cat?.bodyZones ?: emptyMap(),
                hiddenZones = hiddenZones,
                bodyJiggleJson = bodyJiggleJson,
                breastScale = lastBreastScale,
                breastSupport = lastBreastSupport,
                assetLicenses = assetLicenses,
                hairManifest = hairManifest,
                clothingCatalog = cat,
                textureProcessor = textureProcessor,
                onProgress = onProgress
            )
        }
        return GlbExporter.exportGlb(input)
    }

    fun animatorState(): AnimatorState? = synchronized(lock) { animator?.state() }

    /** Advances simulation & updates CPU morphed geometry + skinning matrices. Must run under lock. */
    fun tick(dt: Float) {
        synchronized(lock) {
            if (!ready) return
            val skel = skeleton ?: return
            val anim = animator
            if (anim != null) {
                if (idleVaryEnabled) idleVary?.update(dt, anim)
                anim.update(dt)
            }
            skel.updateSkinMatrices()

            // Eye gaze & blink
            eyeLife.blinkEnabled = blinkEnabled
            val gaze = computeGazeLocked()
            lastEyeWeights = eyeLife.update(dt, gaze)
            applyMorphDictToAll(lastEyeWeights)

            // Hair capsule collision
            if (hairCollideEnabled) {
                for ((p, col) in hairColliders) {
                    if (p.visible) col.update()
                }
            }

            // Breast physics
            val support = BreastPhysics.combineSupport(
                wornOutfit.map { BreastPhysics.BREAST_SUPPORT[it] ?: 0f }
            )
            lastBreastSupport = support
            val cb = breastBone
            val bScale = if (breastPhysicsEnabled && cb != null) {
                BreastPhysics.breastMotionScale(
                    gate = CharacterModel.breastGate(values),
                    size = values["breastSize"] ?: 0f,
                    firmness = values["breastFirmness"] ?: 0f,
                    support = support
                )
            } else 0f
            lastBreastScale = bScale

            if (bScale > 0f && cb != null) {
                val bp = cb.worldPosition()
                val bq = QMath.qMul(cb.worldQuaternion(), breastRestQInv)
                lastBreastWeights = breastPhysics.step(dt, bp, bq, bScale, support)
            } else {
                breastPhysics.reset()
                lastBreastWeights = BreastPhysics.zeroWeights()
            }
            applyMorphDictToAll(lastBreastWeights)

            // Evaluate morph targets for all visible parts
            val visibleCloth = ArrayList<ClothPartHandle>()
            for (p in allPartsSnapshot()) {
                if (p.visible && !p.covered) {
                    p.evaluateMorphsIfDirty()
                    if (p.kind == "clothing" && p.primitive.clothPin != null) {
                        visibleCloth.add(p)
                    }
                }
            }

            // Cloth simulation
            val bp = bodyPart
            val bodyHandle = if (bp != null) object : BodyLayerHandle {
                override val primitive: GlbPrimitiveData = bp.primitive
                override val layerIndex: IntArray = bodyLayerIndex
                override val currentInfluences: FloatArray = bp.currentInfluences
                override val boneNames: List<String> = skel.boneNames
            } else null

            val cr = clothRuntime
            if (cr != null) {
                cr.setEnabled(clothEnabled)
                cr.setWind(windStrength)
                val rv = anim?.state()?.rootVelocity ?: floatArrayOf(0f, 0f, 0f)
                cr.update(
                    dt = dt,
                    skeleton = skel,
                    parts = visibleCloth,
                    bodyLayer = bodyHandle,
                    influences = CharacterModel.sliderInfluences(values),
                    rootVelocity = rv
                )
            }
        }
    }

    private fun computeGazeLocked(): com.example.core.simulation.GazeAngle? {
        val head = eyeHeadNode ?: return null
        if (lookMode == "off") return null
        val eyeWorld = QMath.mat4TransformPoint(head.worldMatrix, eyeLocalPos)
        val targetWorld = if (lookMode == "camera") {
            camera.eyePosition()
        } else {
            if (!touchActive) return null
            val (orig, dir) = camera.ndcRay(touchNdcX, touchNdcY, touchAspect)
            val camFwd = camera.forwardDir()
            val planePoint = floatArrayOf(
                eyeWorld[0] - camFwd[0] * 0.6f,
                eyeWorld[1] - camFwd[1] * 0.6f,
                eyeWorld[2] - camFwd[2] * 0.6f
            )
            val denom = QMath.vDot(dir, camFwd)
            if (abs(denom) < 1e-5f) return null
            val t = QMath.vDot(QMath.vSub(planePoint, orig), camFwd) / denom
            if (t < 0f) return null
            floatArrayOf(orig[0] + dir[0] * t, orig[1] + dir[1] * t, orig[2] + dir[2] * t)
        }
        val d = floatArrayOf(
            targetWorld[0] - eyeWorld[0],
            targetWorld[1] - eyeWorld[1],
            targetWorld[2] - eyeWorld[2]
        )
        val invDelta = QMath.qConj(QMath.qMul(head.worldQuaternion(), QMath.qConj(eyeRestQ)))
        val dLocal = QMath.qRotate(invDelta, d)
        val yaw = atan2(dLocal[0].toDouble(), dLocal[2].toDouble()).toFloat()
        val pitch = atan2(dLocal[1].toDouble(), hypot(dLocal[0].toDouble(), dLocal[2].toDouble())).toFloat()
        return com.example.core.simulation.GazeAngle(yaw, pitch)
    }

    fun clothProxyFor(part: SceneMeshPart): ClothProxyOutput? = synchronized(lock) {
        clothRuntime?.proxyFor(part)
    }

    fun pelvisXZ(): FloatArray = synchronized(lock) {
        val skel = skeleton ?: return floatArrayOf(0f, 0f)
        val bi = skel.byName["pelvis"] ?: return floatArrayOf(0f, 0f)
        val p = skel.bones[bi].worldPosition()
        floatArrayOf(p[0], p[2])
    }
}
