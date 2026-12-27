package com.example.render

import com.example.core.animation.Animator
import com.example.core.animation.AnimatorState
import com.example.core.animation.Clips
import com.example.core.animation.HairCollider
import com.example.core.animation.HumanoidBinder
import com.example.core.animation.IdleVariation
import com.example.core.animation.RigNode
import com.example.core.animation.SkeletonInstance
import com.example.core.character.AccessoryBuilder
import com.example.core.character.AccessorySelection
import com.example.core.character.AccessorySlot
import com.example.core.character.AssetLicenseEntry
import com.example.core.character.BodyCollidersJson
import com.example.core.character.BodyFitDeformer
import com.example.core.character.BodySurfaceIndex
import com.example.core.character.CharacterModel
import com.example.core.character.ClothConfig
import com.example.core.character.ClothingCatalog
import com.example.core.character.ClothingColors
import com.example.core.character.ClothingItem
import com.example.core.character.ClothingRules
import com.example.core.character.GarmentBounds
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.character.HairManifest
import com.example.core.character.HairStyleSpec
import com.example.core.character.HairStyler
import com.example.core.character.StyledHairResult
import com.example.core.character.StyledPrimitiveResult
import com.example.core.character.TattooCatalog
import com.example.core.character.TattooSelection
import com.example.core.character.TattooShaderState
import com.example.core.character.TattooZone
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
import com.example.core.simulation.ClothInteractionMode
import com.example.core.simulation.ClothPartHandle
import com.example.core.simulation.ClothPinMarker
import com.example.core.simulation.ClothPinSynthesizer
import com.example.core.simulation.ClothProxyOutput
import com.example.core.simulation.ClothRuntime
import com.example.core.simulation.EyeLife
import com.example.core.simulation.GarmentPhysicsSpec
import com.example.core.simulation.HairSpringPhysics
import com.example.core.simulation.HairSpringState
import com.example.core.simulation.PinActionResult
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
    override val clothingSlot: String? = null,
    override val layer: Int = 0,
    override val collidesAsLayer: Boolean = true,
    override val hidesZoneMask: Int = 0,
    override val clothConfig: ClothConfig? = null,
    primitiveInit: GlbPrimitiveData,
    override val defaultWeights: FloatArray,
    val material: GlbMaterialData,
    val textures: List<GlbTextureData>,
    val images: List<GlbImageData>,
    val hairTier: Int = -1
) : ClothPartHandle {
    val rawPrimitive: GlbPrimitiveData = primitiveInit
    override var primitive: GlbPrimitiveData = primitiveInit
        private set
    override var visible: Boolean = true
    var covered: Boolean = false
    var fullIndex: IntArray = primitiveInit.indices.copyOf()
        private set
    override var currentIndex: IntArray = primitiveInit.indices.copyOf()
        set(value) {
            field = value
            indexRevision++
        }
    override val currentInfluences: FloatArray = FloatArray(primitiveInit.morphPos.size) { defaultWeights.getOrElse(it) { 0f } }
    private val lastEvaluated: FloatArray = FloatArray(primitiveInit.morphPos.size) { Float.NaN }
    var morphedPositions: FloatArray = primitiveInit.positions.copyOf()
        private set
    var morphedNormals: FloatArray? = primitiveInit.normals?.copyOf()
        private set
    var geomRevision: Int = 1
        private set
    var indexRevision: Int = 1
        private set
    var skinRevision: Int = 1
        private set

    var styleSpec: GarmentStyleSpec = GarmentStyleSpec()
        private set
    var styledResult: StyledPrimitiveResult? = null
        private set
    var garmentBounds: GarmentBounds = GarmentStyler.measureBounds(primitiveInit.positions)
        private set
    var patternMode: Int = 0
        private set
    var patternScale: Float = 12f
        private set
    var treatmentMask: Int = 0
        private set
    var fabricWeaveKind: Int = Shaders.fabricWeaveIdFor(null, clothingId)
    override val isTightFit: Boolean
        get() = styleSpec.fitMode.equals("tight", ignoreCase = true)
    var lastBodyFitSig: Int = 0
        private set
    var lastBodyFitLayerKey: Float = -1f
        private set

    var hairStyleSpec: HairStyleSpec = HairStyleSpec()
        private set
    var styledHairResult: StyledHairResult? = null
        private set

    fun applyStyleSpec(
        spec: GarmentStyleSpec,
        boneIndexByName: Map<String, Int>,
        bodySurface: BodySurfaceIndex? = null,
        boneNames: List<String> = emptyList(),
        morphInfluences: Map<String, Float> = emptyMap(),
        fabricPreset: String? = null,
        extraLayerClearance: Float = 0f,
        isDressOrSkirt: Boolean = false,
        bodyFitSig: Int = 0
    ) {
        val res = GarmentStyler.stylePrimitive(rawPrimitive, spec, boneIndexByName)
        styleSpec = spec
        styledResult = res
        primitive = res.primitive
        morphedPositions = res.primitive.positions.copyOf()
        morphedNormals = res.primitive.normals?.copyOf()
        fullIndex = res.primitive.indices.copyOf()
        currentIndex = fullIndex.copyOf()
        lastEvaluated.fill(Float.NaN)
        for ((morphName, weight) in morphInfluences) {
            val idx = targetIndexByName[morphName] ?: continue
            currentInfluences[idx] = weight
        }
        evaluateMorphsIfDirty()

        if (spec.fitMode.equals("tight", ignoreCase = true) && bodySurface != null) {
            val fitRes = BodyFitDeformer.deformToBody(
                styledPrimitive = primitive,
                garmentMorphedPositions = morphedPositions,
                garmentMorphedNormals = morphedNormals,
                bodySurface = bodySurface,
                spec = spec,
                slot = clothingSlot,
                clothingId = clothingId,
                boneNames = boneNames,
                fabricPreset = fabricPreset,
                extraLayerClearance = extraLayerClearance,
                isDressOrSkirt = isDressOrSkirt
            )
            primitive = fitRes.primitive
            morphedPositions = fitRes.fittedPositions
            morphedNormals = fitRes.fittedNormals
            garmentBounds = GarmentStyler.measureBounds(
                positions = primitive.positions,
                skinIndices = primitive.skinIndices,
                skinWeights = primitive.skinWeights,
                boneIndexByName = boneIndexByName
            )
            lastBodyFitSig = bodyFitSig
            lastBodyFitLayerKey = extraLayerClearance
            for (i in currentInfluences.indices) lastEvaluated[i] = currentInfluences[i]
        } else {
            garmentBounds = res.bounds
            lastBodyFitSig = 0
            lastBodyFitLayerKey = -1f
        }

        patternMode = res.patternMode
        patternScale = res.patternScale
        treatmentMask = res.treatmentMask
        fabricWeaveKind = Shaders.fabricWeaveIdFor(fabricPreset, clothingId)
        skinRevision++
        geomRevision++
    }

    fun applyHairStyleSpec(spec: HairStyleSpec) {
        val res = HairStyler.stylePrimitive(rawPrimitive, spec)
        hairStyleSpec = spec
        styledHairResult = res
        primitive = res.primitive
        morphedPositions = res.primitive.positions.copyOf()
        morphedNormals = res.primitive.normals?.copyOf()
        fullIndex = res.primitive.indices.copyOf()
        currentIndex = fullIndex.copyOf()
        lastEvaluated.fill(Float.NaN)
        skinRevision++
        geomRevision++
        evaluateMorphsIfDirty()
    }

    fun applyHairTierPrimitive(tierPrim: GlbPrimitiveData, spec: HairStyleSpec) {
        hairStyleSpec = spec
        primitive = tierPrim
        morphedPositions = tierPrim.positions.copyOf()
        morphedNormals = tierPrim.normals?.copyOf()
        fullIndex = tierPrim.indices.copyOf()
        currentIndex = fullIndex.copyOf()
        lastEvaluated.fill(Float.NaN)
        skinRevision++
        geomRevision++
        evaluateMorphsIfDirty()
    }

    fun ensureBoundsWithSkeleton(boneIndexByName: Map<String, Int>) {
        if (styledResult == null && kind == "clothing") {
            garmentBounds = GarmentStyler.measureBounds(
                positions = primitive.positions,
                skinIndices = primitive.skinIndices,
                skinWeights = primitive.skinWeights,
                boneIndexByName = boneIndexByName
            )
        }
    }

    var primaryHex: String? = null
    var secondaryHex: String? = null

    val targetIndexByName: Map<String, Int> = buildMap {
        primitive.targetNames.forEachIndexed { idx, nm -> put(nm, idx) }
    }

    fun evaluateMorphsIfDirty() {
        var dirty = false
        for (i in currentInfluences.indices) {
            val prev = lastEvaluated[i]
            if (prev.isNaN() || abs(currentInfluences[i] - prev) > 1e-6f) {
                dirty = true
                break
            }
        }
        if (!dirty) return

        if (morphedPositions.size != primitive.positions.size) {
            morphedPositions = primitive.positions.copyOf()
        } else {
            primitive.positions.copyInto(morphedPositions)
        }
        val srcNormals = primitive.normals
        if (srcNormals != null) {
            val curNormals = morphedNormals
            if (curNormals == null || curNormals.size != srcNormals.size) {
                morphedNormals = srcNormals.copyOf()
            } else {
                srcNormals.copyInto(curNormals)
            }
        } else {
            morphedNormals = null
        }

        val mNrm = morphedNormals
        for (t in currentInfluences.indices) {
            val w = currentInfluences[t]
            lastEvaluated[t] = w
            if (w == 0f) continue
            val dp = primitive.morphPos.getOrNull(t) ?: continue
            val pCount = min(morphedPositions.size, dp.size)
            for (k in 0 until pCount) morphedPositions[k] += w * dp[k]
            val dn = primitive.morphNrm.getOrNull(t)
            if (mNrm != null && dn != null) {
                val nCount = min(mNrm.size, dn.size)
                for (k in 0 until nCount) mNrm[k] += w * dn[k]
            }
        }
        if (mNrm != null) {
            var k = 0
            while (k + 2 < mNrm.size) {
                val nx = mNrm[k]; val ny = mNrm[k + 1]; val nz = mNrm[k + 2]
                val l = hypot(hypot(nx.toDouble(), ny.toDouble()), nz.toDouble()).toFloat()
                if (l > 1e-6f) {
                    mNrm[k] = nx / l; mNrm[k + 1] = ny / l; mNrm[k + 2] = nz / l
                }
                k += 3
            }
        }
        geomRevision++
    }

    fun replaceGeometry(newPositions: FloatArray, newNormals: FloatArray?) {
        newPositions.copyInto(morphedPositions)
        val curNrm = morphedNormals
        if (newNormals != null && curNrm != null && newNormals.size == curNrm.size) {
            newNormals.copyInto(curNrm)
        }
        geomRevision++
    }
}

class CharacterScene(private val assets: AssetProvider) {
    private val json = Json { ignoreUnknownKeys = true }
    val lock = Any()
    val camera = OrbitCamera()

    @Volatile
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
    val hairSpringPhysics = HairSpringPhysics()
    private var lastHairSwing: FloatArray = floatArrayOf(0f, 0f, 0f)
    private var lastHairSwingState: HairSpringState = HairSpringState()
    private var elapsedTime: Float = 0f
    private var headCrownY: Float = 1.72f
    private var bodyMinY: Float = 0.0f
    private var bodyHeight: Float = 1.72f
    private var bodyArmSplitX: Float = 0.165f

    val baseParts = ArrayList<SceneMeshPart>()
    val hairCache = LinkedHashMap<String, List<SceneMeshPart>>()
    val hairColliders = LinkedHashMap<SceneMeshPart, HairCollider>()
    val hairStyleSpecs = LinkedHashMap<String, HairStyleSpec>()
    val clothingCache = LinkedHashMap<String, List<SceneMeshPart>>()
    val wornOutfit = ArrayList<String>()
    val clothColors = LinkedHashMap<String, ClothingColors>()
    val clothStyles = LinkedHashMap<String, GarmentStyleSpec>()
    val accessories = LinkedHashMap<AccessorySlot, AccessorySelection>()
    val tattoos = LinkedHashMap<TattooZone, TattooSelection>()
    @Volatile
    private var cachedTattooShaderState: TattooShaderState = TattooShaderState()
    private val accessoryPartsBySlot = LinkedHashMap<AccessorySlot, List<SceneMeshPart>>()
    private var accessoryRevision: Int = 0

    @Volatile
    var turntableEnabled: Boolean = false
    private val turntableSpeedRadPerSec: Float = 0.42f

    @Volatile
    var selectedGarmentId: String? = null

    // Reusable per-frame scratch buffers to minimize GC pressure and hit smooth 60fps on phones
    private val frameDrawList = ArrayList<RenderPartDrawData>(24)
    private val frameVisibleCloth = ArrayList<ClothPartHandle>(12)
    private var frameBoneMatsCopy = FloatArray(0)
    private val framePelvisXZ = FloatArray(2)
    private val frameHairSwing = FloatArray(3)
    private val frameHairSwingFront = FloatArray(3)
    private val frameHairSwingSide = FloatArray(3)
    private val frameSortedParts = ArrayList<SceneMeshPart>(24)

    private var bodyLayerIndex: IntArray = IntArray(0)
    private var cachedBodySurface: BodySurfaceIndex? = null
    private var bodyMorphVersion: Int = 1
    private var cachedBodySurfaceVersion: Int = -1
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
    @Volatile
    var interactionMode: ClothInteractionMode = ClothInteractionMode.ORBIT
    @Volatile
    var lastPinMarkers: List<ClothPinMarker> = emptyList()
        private set

    fun initBase() {
        Shaders.warmPoreTextureAsync()
        Shaders.warmHairTextureAsync()
        val bodyBytes = assets.readAsset("base_body.glb")
        val glb = GlbLoader.parse(bodyBytes)

        val loadedJoints = assets.readOptionalAsset("base_body.joints.json")?.let {
            json.decodeFromString(JointsSidecar.serializer(), it.decodeToString())
        }
        val loadedHair = assets.readOptionalAsset("hair.json")?.let {
            json.decodeFromString(HairManifest.serializer(), it.decodeToString())
        }
        val loadedClothing = assets.readOptionalAsset("clothing.json")?.let {
            json.decodeFromString(ClothingCatalog.serializer(), it.decodeToString())
        }
        val loadedColliders = assets.readOptionalAsset("body_colliders.json")?.let {
            json.decodeFromString(BodyCollidersJson.serializer(), it.decodeToString())
        }
        val loadedLicenses = assets.readOptionalAsset("asset_licenses.json")?.let {
            json.decodeFromString(ListSerializer(AssetLicenseEntry.serializer()), it.decodeToString())
        } ?: emptyList()

        // Construct skeleton, remapped mesh parts, initial morphs, and simulation runtimes off-lock
        // so the GL render thread never blocks on scene.lock during startup.
        val skel = SkeletonInstance.fromGlbScene(glb)
        val builtParts = ArrayList<SceneMeshPart>()
        var builtBodyPart: SceneMeshPart? = null
        var builtJiggleJson: JsonObject? = null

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
                    builtJiggleJson = mesh.extras?.get("ccJiggle") as? JsonObject
                }
                val part = SceneMeshPart(
                    key = "base:$partName",
                    name = partName,
                    kind = kind,
                    primitiveInit = remappedPrim,
                    defaultWeights = mesh.defaultWeights,
                    material = mat,
                    textures = glb.textures,
                    images = glb.images
                )
                builtParts.add(part)
                if (kind == "body" && builtBodyPart == null) builtBodyPart = part
            }
        }
        if (builtBodyPart == null) builtBodyPart = builtParts.firstOrNull()
        val builtBodyLayerIndex = builtBodyPart?.fullIndex ?: IntArray(0)

        val initValues = CharacterModel.defaultValues()
        val initInfl = CharacterModel.sliderInfluences(initValues)
        for (part in builtParts) {
            applySlidersToPart(part, initInfl)
            val role = CharacterModel.materialRole(part.material.name)
            when (role) {
                "skin" -> part.primaryHex = skinColor
                "hair" -> part.primaryHex = hairColor
                "brows" -> part.primaryHex = browColor
                "eyes" -> part.primaryHex = eyeColor
                "lashes" -> part.primaryHex = lashesColor
            }
            part.evaluateMorphsIfDirty()
        }
        skel.applySkeleton(loadedJoints, initValues)

        val h = HumanoidBinder(skel)
        val builtAnimator = Animator(h, Clips.CLIPS) { values.toMap() }
        builtAnimator.bodyChanged()
        val builtIdleVary = IdleVariation(seed = 1)
        val builtClothRuntime = ClothRuntime(loadedColliders).apply {
            setEnabled(clothEnabled)
            setWind(windStrength)
        }

        synchronized(lock) {
            jointsSidecar = loadedJoints
            hairManifest = loadedHair
            clothingCatalog = loadedClothing
            collidersJson = loadedColliders
            assetLicenses = loadedLicenses

            skeleton = skel
            baseParts.clear()
            baseParts.addAll(builtParts)
            bodyPart = builtBodyPart
            bodyJiggleJson = builtJiggleJson
            bodyLayerIndex = builtBodyLayerIndex
            humanoid = h
            animator = builtAnimator
            idleVary = builtIdleVary
            clothRuntime = builtClothRuntime

            initEyeAndBreastRigsLocked()
            loadedClothing?.items?.forEach { item ->
                clothColors[item.id] = item.colors
                item.style?.let { clothStyles[item.id] = it }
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
        val out = ArrayList<SceneMeshPart>(baseParts.size + hairCache.size * 2 + clothingCache.size * 2 + accessoryPartsBySlot.size * 2)
        out.addAll(baseParts)
        for (list in hairCache.values) out.addAll(list)
        for (list in clothingCache.values) out.addAll(list)
        for (list in accessoryPartsBySlot.values) out.addAll(list)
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
        bodyPart?.let { bp ->
            val pos = bp.morphedPositions
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var k = 1
            while (k < pos.size) {
                val y = pos[k]
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                k += 3
            }
            if (maxY.isFinite() && maxY > 0.5f) {
                headCrownY = maxY
                bodyMinY = if (minY.isFinite()) minY else 0f
                bodyHeight = (maxY - bodyMinY).coerceAtLeast(1.0f)
                // Estimate shoulder/torso half-width near chest band (yn ~ 0.72..0.77) for tattoo arm separation
                val chestLo = bodyMinY + bodyHeight * 0.72f
                val chestHi = bodyMinY + bodyHeight * 0.77f
                var torsoEdge = 0f
                var v = 0
                while (v + 2 < pos.size) {
                    val vy = pos[v + 1]
                    if (vy in chestLo..chestHi) {
                        val ax = kotlin.math.abs(pos[v])
                        if (ax in 0.08f..0.24f && ax > torsoEdge) torsoEdge = ax
                    }
                    v += 3
                }
                bodyArmSplitX = if (torsoEdge > 0.12f) torsoEdge * 0.90f else if (CharacterModel.sexOf(values) == "female") 0.155f else 0.175f
            }
        }
        bodyMorphVersion++
        cachedBodySurface = null
        reapplyTightFitsLocked()
        syncTintsLocked()
        calibrateHairLocked()
    }

    private fun getBodySurfaceLocked(skel: SkeletonInstance): BodySurfaceIndex? {
        val bp = bodyPart ?: return null
        val cached = cachedBodySurface
        if (cached != null && cachedBodySurfaceVersion == bodyMorphVersion) return cached
        bp.evaluateMorphsIfDirty()
        val built = BodySurfaceIndex(
            positions = bp.morphedPositions,
            normals = bp.morphedNormals,
            indices = bp.fullIndex,
            skinIndices = bp.primitive.skinIndices,
            skinWeights = bp.primitive.skinWeights,
            boneNames = skel.boneNames
        )
        cachedBodySurface = built
        cachedBodySurfaceVersion = bodyMorphVersion
        return built
    }

    private fun extraLayerClearanceForLocked(id: String): Float {
        val cat = clothingCatalog ?: return 0f
        val byId = cat.items.associateBy { it.id }
        val item = byId[id] ?: return 0f
        if (item.slot != "outerwear") return 0f
        val hasInnerTop = wornOutfit.any { otherId ->
            if (otherId == id) return@any false
            val other = byId[otherId] ?: return@any false
            other.slot == "top"
        }
        return if (hasInnerTop) 0.0062f else 0f
    }

    private fun isDressOrSkirtId(id: String): Boolean {
        val s = id.lowercase()
        return s.contains("dress") || s.contains("skirt") || s.contains("midi") ||
            s.contains("maxi") || s.contains("sarong")
    }

    private fun applyStyleToPartLocked(
        id: String,
        part: SceneMeshPart,
        spec: GarmentStyleSpec,
        skel: SkeletonInstance,
        infl: Map<String, Float> = CharacterModel.sliderInfluences(values)
    ) {
        val isTight = spec.fitMode.equals("tight", ignoreCase = true)
        val bodySurface = if (isTight) getBodySurfaceLocked(skel) else null
        val fabricPreset = clothRuntime?.getGarmentPhysics(id)?.fabricPreset
        val layerClear = if (isTight) extraLayerClearanceForLocked(id) else 0f
        part.applyStyleSpec(
            spec = spec,
            boneIndexByName = skel.byName,
            bodySurface = bodySurface,
            boneNames = skel.boneNames,
            morphInfluences = infl,
            fabricPreset = fabricPreset,
            extraLayerClearance = layerClear,
            isDressOrSkirt = isDressOrSkirtId(id),
            bodyFitSig = bodyMorphVersion
        )
    }

    private fun reapplyTightFitsLocked(forceFabricId: String? = null) {
        val skel = skeleton ?: return
        val infl = CharacterModel.sliderInfluences(values)
        var anyRefitted = false
        for (id in wornOutfit) {
            val spec = clothStyles[id] ?: continue
            if (!spec.fitMode.equals("tight", ignoreCase = true)) continue
            val parts = clothingCache[id].orEmpty()
            val layerClear = extraLayerClearanceForLocked(id)
            for (p in parts) {
                if (forceFabricId == id || p.lastBodyFitSig != bodyMorphVersion ||
                    abs(p.lastBodyFitLayerKey - layerClear) > 1e-4f
                ) {
                    applyStyleToPartLocked(id, p, spec, skel, infl)
                    anyRefitted = true
                }
            }
        }
        if (anyRefitted) {
            applyMorphDictToAll(lastEyeWeights)
            applyMorphDictToAll(lastBreastWeights)
            for (id in wornOutfit) {
                clothingCache[id]?.forEach { it.evaluateMorphsIfDirty() }
            }
            applyZonesLocked()
            clothRuntime?.reset()
        }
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
                hairSpringPhysics.reset()
                lastHairSwing.fill(0f)
                lastHairSwingState = HairSpringState()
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
                val initialSpec = hairStyleSpecs[targetId]
                    ?: style.style
                    ?: style.variations.firstOrNull()?.style
                    ?: HairStyleSpec()
                hairStyleSpecs[targetId] = initialSpec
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
                        val baseName = if (mesh.primitives.size > 1) "${mesh.name}_${pi + 1}" else mesh.name
                        val tiered = HairStyler.stylePrimitiveTiers(remapped, initialSpec).tiers
                        val tierPrims = tiered.asList()
                        for (tierIdx in tierPrims.indices) {
                            val tierName = when (tierIdx) {
                                0 -> "${baseName}_scalp_cap"
                                1 -> baseName
                                2 -> "${baseName}_silhouette"
                                else -> "${baseName}_flyaways"
                            }
                            val p = SceneMeshPart(
                                key = "hair:$targetId:$pi:t$tierIdx",
                                name = tierName,
                                kind = "hair",
                                primitiveInit = remapped,
                                defaultWeights = mesh.defaultWeights,
                                material = mat,
                                textures = glb.textures,
                                images = glb.images,
                                hairTier = tierIdx
                            )
                            p.primaryHex = hairColor
                            p.applyHairTierPrimitive(tierPrims[tierIdx], initialSpec)
                            val col = HairCollider(skel, p.primitive)
                            if (col.ok && col.weightedVertices > 0) hairColliders[p] = col
                            created.add(p)
                        }
                    }
                }
                hairCache[targetId] = created
            }
        }
        synchronized(lock) {
            if (currentHairId != targetId) {
                hairSpringPhysics.reset()
                lastHairSwing.fill(0f)
                lastHairSwingState = HairSpringState()
            }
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

    private fun applySpecToHairPartsLocked(parts: List<SceneMeshPart>, spec: HairStyleSpec, skel: SkeletonInstance) {
        val grouped = parts.groupBy { it.rawPrimitive }
        for ((srcRaw, subParts) in grouped) {
            if (subParts.any { it.hairTier >= 0 }) {
                val tierPrims = HairStyler.stylePrimitiveTiers(srcRaw, spec).tiers.asList()
                for (p in subParts) {
                    val tIdx = p.hairTier.coerceIn(0, tierPrims.lastIndex)
                    p.applyHairTierPrimitive(tierPrims[tIdx], spec)
                    val col = HairCollider(skel, p.primitive)
                    if (col.ok && col.weightedVertices > 0) {
                        hairColliders[p] = col
                    } else {
                        hairColliders.remove(p)
                    }
                }
            } else {
                for (p in subParts) {
                    p.applyHairStyleSpec(spec)
                    val col = HairCollider(skel, p.primitive)
                    if (col.ok && col.weightedVertices > 0) {
                        hairColliders[p] = col
                    } else {
                        hairColliders.remove(p)
                    }
                }
            }
        }
    }

    fun setHairStyle(id: String, spec: HairStyleSpec) {
        synchronized(lock) {
            val skel = skeleton ?: return
            hairStyleSpecs[id] = spec
            val parts = hairCache[id].orEmpty()
            applySpecToHairPartsLocked(parts, spec, skel)
            applyMorphDictToAll(CharacterModel.sliderInfluences(values))
            applyMorphDictToAll(lastEyeWeights)
            applyMorphDictToAll(lastBreastWeights)
            for (p in parts) p.evaluateMorphsIfDirty()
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

    fun applyCuratedOutfit(
        ids: List<String>,
        colors: Map<String, ClothingColors>,
        styles: Map<String, GarmentStyleSpec>,
        physics: Map<String, GarmentPhysicsSpec>
    ) {
        val cat = clothingCatalog ?: return
        val byId = cat.items.associateBy { it.id }
        synchronized(lock) {
            val skel = skeleton
            for (id in ids) {
                val item = byId[id] ?: continue
                clothColors[id] = colors[id] ?: item.colors
                val targetStyle = styles[id] ?: item.style
                if (targetStyle != null) clothStyles[id] = targetStyle else clothStyles.remove(id)
                val parts = clothingCache[id].orEmpty()
                if (skel != null && parts.isNotEmpty()) {
                    val effective = targetStyle ?: GarmentStyleSpec()
                    for (p in parts) applyStyleToPartLocked(id, p, effective, skel)
                }
            }
        }
        setOutfit(ids)
        synchronized(lock) {
            for (id in ids) {
                clothRuntime?.setGarmentPhysics(id, physics[id] ?: GarmentPhysicsSpec())
            }
        }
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

    fun removeItem(id: String) {
        val next = synchronized(lock) { wornOutfit.filter { it != id } }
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
            var hidesMask = 0
            for (z in item.hidesBodyZones) hidesMask = hidesMask or (cat.bodyZones[z] ?: 0)
            loaded[id] = buildClothingParts(
                id = item.id,
                slot = item.slot,
                layer = item.layer,
                collidesAsLayer = ClothingRules.collidesAsLayer(item),
                hidesZoneMask = hidesMask,
                clothConfig = item.cloth,
                glb = glb
            )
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
            reapplyTightFitsLocked()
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
        hidesZoneMask: Int,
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
                    hidesZoneMask = hidesZoneMask,
                    clothConfig = clothConfig,
                    primitiveInit = remapped,
                    // Start newly loaded garment weights at 0 for dyn_* etc. unless active
                    defaultWeights = FloatArray(remapped.morphPos.size),
                    material = mat,
                    textures = glb.textures,
                    images = glb.images
                )
                val initialSpec = clothStyles[id]
                if (initialSpec != null) {
                    applyStyleToPartLocked(id, p, initialSpec, skel)
                } else {
                    p.ensureBoundsWithSkeleton(skel.byName)
                }
                p.evaluateMorphsIfDirty()
                out.add(p)
            }
        }
        return out
    }

    private fun isExposedByCut(st: StyledPrimitiveResult, cx: Float, cy: Float, cz: Float): Boolean {
        if (st.exposeBodyUnderCutout) return true
        val cropY = st.cropCutY
        val slX = st.sleeveCutX
        val exposedCrop = cropY != null && cy < cropY + 0.014f
        val exposedSleeve = slX != null && abs(cx) > slX - 0.014f
        val exposedNeck = st.hasNeckCut &&
            cz > st.bounds.torsoCenterZ &&
            cy > st.bounds.maxY - 0.18f &&
            abs(cx) < st.bounds.torsoHalfW * 0.56f
        return exposedCrop || exposedSleeve || exposedNeck
    }

    private fun filterWithCutGuards(
        full: IntArray,
        zones: IntArray?,
        pos: FloatArray,
        nonCutMask: Int,
        cutGuards: List<Pair<Int, StyledPrimitiveResult>>
    ): IntArray {
        if (zones == null || (nonCutMask == 0 && cutGuards.isEmpty())) return full.copyOf()
        if (cutGuards.isEmpty()) return ClothingRules.filterIndex(full, zones, nonCutMask)

        val out = IntArray(full.size)
        var n = 0
        var i = 0
        while (i + 2 < full.size) {
            val a = full[i]; val b = full[i + 1]; val c = full[i + 2]
            val bits = zones[a] and zones[b] and zones[c]
            var hide = (bits and nonCutMask) != 0
            if (!hide) {
                val cx = (pos[a * 3] + pos[b * 3] + pos[c * 3]) / 3f
                val cy = (pos[a * 3 + 1] + pos[b * 3 + 1] + pos[c * 3 + 1]) / 3f
                val cz = (pos[a * 3 + 2] + pos[b * 3 + 2] + pos[c * 3 + 2]) / 3f
                for ((itemMask, st) in cutGuards) {
                    if ((bits and itemMask) != 0 && !isExposedByCut(st, cx, cy, cz)) {
                        hide = true
                        break
                    }
                }
            }
            if (!hide) {
                out[n++] = a; out[n++] = b; out[n++] = c
            }
            i += 3
        }
        return if (n == out.size) out else out.copyOf(n)
    }

    private fun applyZonesLocked() {
        val cat = clothingCatalog ?: return
        val bp = bodyPart ?: return
        val bodyZoneAttr = bp.primitive.ccZone
        val bpPos = bp.primitive.positions
        val byId = cat.items.associateBy { it.id }

        var bodyNonCutMask = 0
        val bodyCutGuards = ArrayList<Pair<Int, StyledPrimitiveResult>>()
        for (id in wornOutfit) {
            val item = byId[id] ?: continue
            var itemMask = 0
            for (z in item.hidesBodyZones) itemMask = itemMask or (cat.bodyZones[z] ?: 0)
            if (itemMask == 0) continue
            val styled = clothingCache[id]?.firstOrNull()?.styledResult
            if (styled != null && (styled.exposeBodyUnderCutout || styled.cropCutY != null || styled.sleeveCutX != null || styled.hasNeckCut)) {
                bodyCutGuards.add(itemMask to styled)
            } else {
                bodyNonCutMask = bodyNonCutMask or itemMask
            }
        }

        bp.currentIndex = filterWithCutGuards(bp.fullIndex, bodyZoneAttr, bpPos, bodyNonCutMask, bodyCutGuards)
        bodyLayerIndex = ClothingRules.filterIndex(
            bp.fullIndex,
            bodyZoneAttr,
            ClothingRules.layerHiddenZoneMask(cat, wornOutfit)
        )

        for (id in wornOutfit) {
            val targetItem = byId[id]
            val targetLayer = targetItem?.layer ?: 0
            var layerNonCutMask = 0
            val layerCutGuards = ArrayList<Pair<Int, StyledPrimitiveResult>>()
            for (otherId in wornOutfit) {
                if (otherId == id) continue
                val other = byId[otherId] ?: continue
                if (other.layer <= targetLayer) continue
                var otherMask = 0
                for (z in other.hidesBodyZones) otherMask = otherMask or (cat.bodyZones[z] ?: 0)
                if (otherMask == 0) continue
                val styled = clothingCache[otherId]?.firstOrNull()?.styledResult
                if (styled != null && (styled.cropCutY != null || styled.sleeveCutX != null || styled.hasNeckCut)) {
                    layerCutGuards.add(otherMask to styled)
                } else {
                    layerNonCutMask = layerNonCutMask or otherMask
                }
            }

            for (p in clothingCache[id].orEmpty()) {
                val filtered = filterWithCutGuards(
                    full = p.fullIndex,
                    zones = p.primitive.ccZone,
                    pos = p.primitive.positions,
                    nonCutMask = layerNonCutMask,
                    cutGuards = layerCutGuards
                )
                p.currentIndex = filtered
                p.covered = filtered.isEmpty()
                p.visible = !p.covered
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

    fun setGarmentStyle(id: String, spec: GarmentStyleSpec) {
        synchronized(lock) {
            val skel = skeleton ?: return
            clothStyles[id] = spec
            val parts = clothingCache[id].orEmpty()
            val infl = CharacterModel.sliderInfluences(values)
            for (p in parts) {
                applyStyleToPartLocked(id, p, spec, skel, infl)
            }
            applyMorphDictToAll(infl)
            applyMorphDictToAll(lastEyeWeights)
            applyMorphDictToAll(lastBreastWeights)
            for (p in parts) p.evaluateMorphsIfDirty()
            applyZonesLocked()
            clothRuntime?.reset()
        }
    }

    fun setGarmentPhysics(id: String, spec: GarmentPhysicsSpec) {
        synchronized(lock) {
            val prevPreset = clothRuntime?.getGarmentPhysics(id)?.fabricPreset
            clothRuntime?.setGarmentPhysics(id, spec)
            // Update cached GPU fabric weave kind immediately when material changes
            val newWeave = Shaders.fabricWeaveIdFor(spec.fabricPreset, id)
            clothingCache[id]?.forEach { part ->
                part.fabricWeaveKind = newWeave
            }
            // When fabric stretch changes on a Tight garment, refit 3D clearance immediately
            if (prevPreset != spec.fabricPreset &&
                clothStyles[id]?.fitMode.equals("tight", ignoreCase = true)
            ) {
                reapplyTightFitsLocked(forceFabricId = id)
            }
        }
    }

    fun getGarmentPhysics(id: String): GarmentPhysicsSpec =
        synchronized(lock) { clothRuntime?.getGarmentPhysics(id) ?: GarmentPhysicsSpec() }

    fun allGarmentPhysicsSpecs(): Map<String, GarmentPhysicsSpec> =
        synchronized(lock) { clothRuntime?.allGarmentPhysicsSpecs() ?: emptyMap() }

    fun releaseAllPins(id: String? = null) {
        synchronized(lock) {
            val cr = clothRuntime ?: return
            cr.releaseAllPins(id)
            lastPinMarkers = cr.pinMarkers()
        }
    }

    fun restoreDefaultPins(id: String? = null) {
        synchronized(lock) {
            val cr = clothRuntime ?: return
            cr.restoreDefaultPins(id)
            lastPinMarkers = cr.pinMarkers()
        }
    }

    fun relaxCloth(id: String? = null) {
        synchronized(lock) {
            clothRuntime?.relax(id)
        }
    }

    fun resetClothDrape() {
        synchronized(lock) {
            clothRuntime?.reset()
        }
    }

    fun activePinCount(id: String? = null): Int =
        if (!ready) 0 else synchronized(lock) { clothRuntime?.activePinCount(id) ?: 0 }

    fun hasAnyDroppedGarment(): Boolean =
        if (!ready) false else synchronized(lock) { clothRuntime?.hasAnyDroppedGarment() == true }

    fun onClothTouchDown(ndcX: Float, ndcY: Float, aspect: Float): Boolean {
        if (!ready) return false
        return synchronized(lock) {
            val cr = clothRuntime ?: return false
            val (orig, dir) = camera.ndcRay(ndcX, ndcY, aspect)
            cr.beginGrab(orig, dir) != null
        }
    }

    fun onClothTouchMove(ndcX: Float, ndcY: Float, aspect: Float) {
        if (!ready) return
        synchronized(lock) {
            val cr = clothRuntime ?: return
            if (!cr.isGrabbing()) return
            val (orig, dir) = camera.ndcRay(ndcX, ndcY, aspect)
            val fwd = camera.forwardDir()
            cr.moveGrab(orig, dir, fwd)
        }
    }

    fun onClothTouchUp() {
        if (!ready) return
        synchronized(lock) {
            clothRuntime?.endGrab()
        }
    }

    fun onClothPinTap(ndcX: Float, ndcY: Float, aspect: Float): PinActionResult? {
        if (!ready) return null
        return synchronized(lock) {
            val cr = clothRuntime ?: return null
            val (orig, dir) = camera.ndcRay(ndcX, ndcY, aspect)
            val res = cr.togglePinAtRay(orig, dir)
            if (res != null) {
                lastPinMarkers = cr.pinMarkers()
            }
            res
        }
    }

    data class GarmentRayHit(
        val clothingId: String,
        val rayT: Float,
        val layer: Int,
        val hitPoint: FloatArray
    )

    /**
     * Exact ray-triangle picking against all visible posed/morphed/cloth-simulated worn garments
     * and the visible base body mesh. Overlapping garments resolve to the strictly closest hit
     * (ties within 2mm favor higher garment layer so outerwear always wins over underlayers).
     */
    fun pickWornGarmentAtNdc(ndcX: Float, ndcY: Float, aspect: Float): String? {
        if (!ready) return null
        val (orig, dir) = camera.ndcRay(ndcX, ndcY, aspect)
        return pickWornGarmentAtRay(orig, dir)?.clothingId
    }

    fun pickWornGarmentAtRay(orig: FloatArray, dir: FloatArray): GarmentRayHit? {
        if (!ready) return null
        return synchronized(lock) {
            val skel = skeleton ?: return null
            val skinMats = skel.skinMatrices
            val boneCount = skel.bones.size
            val cr = clothRuntime
            val byId = clothingCatalog?.items?.associateBy { it.id }.orEmpty()

            // First find nearest visible body hit so garments behind exposed skin cannot be picked through it.
            var nearestBodyT = Float.POSITIVE_INFINITY
            val bp = bodyPart
            if (bp != null && bp.visible && !bp.covered && bp.currentIndex.isNotEmpty()) {
                val bodyPos = computeWorldPositionsForPart(bp, null, skinMats, boneCount)
                val bHit = raycastPartTriangles(orig, dir, bodyPos, bp.currentIndex)
                if (bHit != null) {
                    nearestBodyT = bHit
                }
            }

            var best: GarmentRayHit? = null
            for (id in wornOutfit) {
                val item = byId[id]
                // Skip invisible/base underwear from direct tap unless user explicitly picks it via layer switcher
                if (item != null && (item.slot == "underwear" || item.slot == "bra")) continue
                val parts = clothingCache[id] ?: continue
                for (part in parts) {
                    if (!part.visible || part.covered || part.currentIndex.isEmpty()) continue
                    val proxy = cr?.proxyFor(part)
                    val worldPos = computeWorldPositionsForPart(part, proxy, skinMats, boneCount)
                    val hitT = raycastPartTriangles(orig, dir, worldPos, part.currentIndex) ?: continue
                    // Allow slight 8mm tolerance so body-hugging tight garments on the skin still win cleanly.
                    if (hitT > nearestBodyT + 0.008f) continue
                    val better = when {
                        best == null -> true
                        hitT < best.rayT - 0.002f -> true
                        abs(hitT - best.rayT) <= 0.002f && part.layer > best.layer -> true
                        else -> false
                    }
                    if (better) {
                        best = GarmentRayHit(
                            clothingId = id,
                            rayT = hitT,
                            layer = part.layer,
                            hitPoint = floatArrayOf(
                                orig[0] + dir[0] * hitT,
                                orig[1] + dir[1] * hitT,
                                orig[2] + dir[2] * hitT
                            )
                        )
                    }
                }
            }
            best
        }
    }

    private fun computeWorldPositionsForPart(
        part: SceneMeshPart,
        proxy: ClothProxyOutput?,
        skinMats: FloatArray,
        boneCount: Int
    ): FloatArray {
        if (proxy != null) return proxy.positions
        val src = part.morphedPositions
        val joints = part.primitive.skinIndices
        val weights = part.primitive.skinWeights
        if (joints == null || weights == null || boneCount <= 0) return src
        val vCount = src.size / 3
        val out = FloatArray(src.size)
        for (v in 0 until vCount) {
            val pOff = v * 3
            val sOff = v * 4
            val x = src[pOff]
            val y = src[pOff + 1]
            val z = src[pOff + 2]
            var rx = 0f
            var ry = 0f
            var rz = 0f
            var wSum = 0f
            for (k in 0 until 4) {
                val w = if (sOff + k < weights.size) weights[sOff + k] else 0f
                if (w <= 1e-6f) continue
                val bi = if (sOff + k < joints.size) joints[sOff + k] else 0
                if (bi !in 0 until boneCount) continue
                val m = bi * 16
                rx += w * (skinMats[m] * x + skinMats[m + 4] * y + skinMats[m + 8] * z + skinMats[m + 12])
                ry += w * (skinMats[m + 1] * x + skinMats[m + 5] * y + skinMats[m + 9] * z + skinMats[m + 13])
                rz += w * (skinMats[m + 2] * x + skinMats[m + 6] * y + skinMats[m + 10] * z + skinMats[m + 14])
                wSum += w
            }
            if (wSum > 1e-6f) {
                out[pOff] = rx
                out[pOff + 1] = ry
                out[pOff + 2] = rz
            } else {
                out[pOff] = x
                out[pOff + 1] = y
                out[pOff + 2] = z
            }
        }
        return out
    }

    private fun raycastPartTriangles(
        orig: FloatArray,
        dir: FloatArray,
        worldPos: FloatArray,
        indices: IntArray
    ): Float? {
        if (worldPos.isEmpty() || indices.size < 3) return null
        // Fast AABB slab reject before testing triangles
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var k = 0
        while (k + 2 < worldPos.size) {
            val px = worldPos[k]; val py = worldPos[k + 1]; val pz = worldPos[k + 2]
            if (px < minX) minX = px; if (px > maxX) maxX = px
            if (py < minY) minY = py; if (py > maxY) maxY = py
            if (pz < minZ) minZ = pz; if (pz > maxZ) maxZ = pz
            k += 3
        }
        if (!rayIntersectsAabb(orig, dir, minX - 0.01f, minY - 0.01f, minZ - 0.01f, maxX + 0.01f, maxY + 0.01f, maxZ + 0.01f)) {
            return null
        }

        val ox = orig[0]; val oy = orig[1]; val oz = orig[2]
        val dx = dir[0]; val dy = dir[1]; val dz = dir[2]
        var bestT = Float.POSITIVE_INFINITY
        var found = false
        var i = 0
        while (i + 2 < indices.size) {
            val ia = indices[i] * 3
            val ib = indices[i + 1] * 3
            val ic = indices[i + 2] * 3
            val ax = worldPos[ia]; val ay = worldPos[ia + 1]; val az = worldPos[ia + 2]
            val e1x = worldPos[ib] - ax; val e1y = worldPos[ib + 1] - ay; val e1z = worldPos[ib + 2] - az
            val e2x = worldPos[ic] - ax; val e2y = worldPos[ic + 1] - ay; val e2z = worldPos[ic + 2] - az
            val px = dy * e2z - dz * e2y
            val py = dz * e2x - dx * e2z
            val pz = dx * e2y - dy * e2x
            val det = e1x * px + e1y * py + e1z * pz
            if (abs(det) > 1e-6f) {
                val invDet = 1f / det
                val tx = ox - ax; val ty = oy - ay; val tz = oz - az
                val u = (tx * px + ty * py + tz * pz) * invDet
                if (u in 0f..1f) {
                    val qx = ty * e1z - tz * e1y
                    val qy = tz * e1x - tx * e1z
                    val qz = tx * e1y - ty * e1x
                    val v = (dx * qx + dy * qy + dz * qz) * invDet
                    if (v >= 0f && u + v <= 1f) {
                        val t = (e2x * qx + e2y * qy + e2z * qz) * invDet
                        if (t > 0.02f && t < bestT) {
                            bestT = t
                            found = true
                        }
                    }
                }
            }
            i += 3
        }
        return if (found) bestT else null
    }

    private fun rayIntersectsAabb(
        orig: FloatArray,
        dir: FloatArray,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ): Boolean {
        var tMin = Float.NEGATIVE_INFINITY
        var tMax = Float.POSITIVE_INFINITY
        val mins = floatArrayOf(minX, minY, minZ)
        val maxs = floatArrayOf(maxX, maxY, maxZ)
        for (axis in 0 until 3) {
            val d = dir[axis]
            val o = orig[axis]
            if (abs(d) < 1e-6f) {
                if (o < mins[axis] || o > maxs[axis]) return false
            } else {
                var t1 = (mins[axis] - o) / d
                var t2 = (maxs[axis] - o) / d
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                if (t1 > tMin) tMin = t1
                if (t2 < tMax) tMax = t2
                if (tMin > tMax) return false
            }
        }
        return tMax >= 0.02f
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
            hairManifest?.styles?.forEach { st ->
                val defaultSpec = st.style ?: st.variations.firstOrNull()?.style ?: HairStyleSpec()
                hairStyleSpecs[st.id] = defaultSpec
                val parts = hairCache[st.id].orEmpty()
                val skel = skeleton
                if (skel != null && parts.isNotEmpty()) {
                    applySpecToHairPartsLocked(parts, defaultSpec, skel)
                }
            }
            clothingCatalog?.items?.forEach {
                clothColors[it.id] = it.colors
                if (it.style != null) clothStyles[it.id] = it.style else clothStyles.remove(it.id)
                val parts = clothingCache[it.id].orEmpty()
                val skel = skeleton
                if (skel != null) {
                    val resetSpec = it.style ?: GarmentStyleSpec()
                    for (p in parts) applyStyleToPartLocked(it.id, p, resetSpec, skel)
                }
            }
            breastPhysics.reset()
            hairSpringPhysics.reset()
            lastHairSwing.fill(0f)
            lastHairSwingState = HairSpringState()
            elapsedTime = 0f
            interactionMode = ClothInteractionMode.ORBIT
            clothingCatalog?.items?.forEach {
                clothRuntime?.setGarmentPhysics(it.id, GarmentPhysicsSpec())
            }
            clothRuntime?.restoreDefaultPins(null)
            clothRuntime?.setEnabled(true)
            clothRuntime?.setWind(0f)
            clothRuntime?.reset()
            lastPinMarkers = emptyList()
            accessories.clear()
            accessoryPartsBySlot.clear()
            applyAllSlidersAndSkeletonLocked()
        }
        setHair(hairManifest?.default)
        setOutfit(null)
    }

    private fun boneRestPositionsLocked(skel: SkeletonInstance): Map<String, FloatArray> {
        val out = HashMap<String, FloatArray>()
        for (name in listOf("head", "neck_01", "lowerarm_l", "hand_l", "lowerarm_r", "hand_r")) {
            val bi = skel.byName[name] ?: continue
            val restWorld = QMath.mat4Invert(skel.boneInverses[bi])
            out[name] = floatArrayOf(restWorld[12], restWorld[13], restWorld[14])
        }
        return out
    }

    private fun rebuildAccessorySlotLocked(selection: AccessorySelection) {
        val skel = skeleton ?: return
        val bonePos = boneRestPositionsLocked(skel)
        val built = AccessoryBuilder.buildMeshes(selection, bonePos, skel.byName)
        val existingList = accessoryPartsBySlot[selection.slot]
        val canReuse = existingList != null &&
            existingList.size == built.size &&
            existingList.indices.all { i ->
                val ex = existingList[i].primitive
                val nw = built[i].primitive
                existingList[i].name == built[i].name &&
                    ex.positions.size == nw.positions.size &&
                    ex.indices.size == nw.indices.size
            }
        if (canReuse && existingList != null) {
            for (i in built.indices) {
                val part = existingList[i]
                val gen = built[i]
                part.replaceGeometry(gen.primitive.positions, gen.primitive.normals)
                part.primaryHex = gen.primaryHex
                part.secondaryHex = gen.secondaryHex
            }
            return
        }
        val rev = ++accessoryRevision
        val parts = built.map { gen ->
            SceneMeshPart(
                key = "acc:${selection.slot.id}:${gen.name}:$rev",
                name = gen.name,
                kind = "accessory",
                primitiveInit = gen.primitive,
                defaultWeights = FloatArray(0),
                material = gen.material,
                textures = emptyList(),
                images = emptyList()
            ).apply {
                primaryHex = gen.primaryHex
                secondaryHex = gen.secondaryHex
                visible = true
            }
        }
        accessoryPartsBySlot[selection.slot] = parts
    }

    fun setAccessory(selection: AccessorySelection) {
        synchronized(lock) {
            accessories[selection.slot] = selection
            rebuildAccessorySlotLocked(selection)
        }
    }

    fun removeAccessory(slot: AccessorySlot) {
        synchronized(lock) {
            accessories.remove(slot)
            accessoryPartsBySlot.remove(slot)
        }
    }

    fun setAccessories(list: List<AccessorySelection>) {
        synchronized(lock) {
            accessories.clear()
            accessoryPartsBySlot.clear()
            for (sel in list) {
                accessories[sel.slot] = sel
                rebuildAccessorySlotLocked(sel)
            }
        }
    }

    fun clearAccessories() {
        synchronized(lock) {
            accessories.clear()
            accessoryPartsBySlot.clear()
        }
    }

    fun setTattoo(selection: TattooSelection) {
        synchronized(lock) {
            tattoos[selection.zone] = selection
            cachedTattooShaderState = TattooCatalog.toShaderState(tattoos.values)
        }
    }

    fun removeTattoo(zone: TattooZone) {
        synchronized(lock) {
            tattoos.remove(zone)
            cachedTattooShaderState = TattooCatalog.toShaderState(tattoos.values)
        }
    }

    fun setTattoos(list: List<TattooSelection>) {
        synchronized(lock) {
            tattoos.clear()
            for (sel in list) tattoos[sel.zone] = sel
            cachedTattooShaderState = TattooCatalog.toShaderState(tattoos.values)
        }
    }

    fun clearTattoos() {
        synchronized(lock) {
            tattoos.clear()
            cachedTattooShaderState = TattooShaderState()
        }
    }

    fun allTattoos(): List<TattooSelection> = synchronized(lock) { tattoos.values.toList() }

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

    data class RenderPartDrawData(
        val part: SceneMeshPart,
        val proxy: ClothProxyOutput?,
        val hairCollider: HairCollider?,
        val positions: FloatArray,
        val normals: FloatArray
    )

    data class RenderFrameSnapshot(
        val boneCount: Int,
        val boneMatrices: FloatArray,
        val pelvisXZ: FloatArray,
        val areolaStrength: Float,
        val hairCollideEnabled: Boolean,
        val hairSwing: FloatArray,
        val hairSwingFront: FloatArray,
        val hairSwingSide: FloatArray,
        val elapsedTime: Float,
        val windStrength: Float,
        val scalpFade: Float,
        val hairlineHeight: Float,
        val headCrownY: Float,
        val hairShine: Float,
        val hairColorHex: String,
        val stageMood: StageMood,
        val tattooState: TattooShaderState,
        val bodyMinY: Float,
        val bodyHeight: Float,
        val bodyArmSplitX: Float,
        val selectedGarmentId: String?,
        val drawList: List<RenderPartDrawData>
    )

    @Volatile
    var stageMood: StageMood = StageMood.STUDIO

    fun animatorState(): AnimatorState? = synchronized(lock) { animator?.state() }

    /** Advances simulation & updates CPU morphed geometry + skinning matrices. Must run under lock. */
    fun tick(dt: Float) {
        if (!ready) return
        synchronized(lock) {
            if (!ready) return
            tickLocked(dt)
        }
    }

    /** Single-lock tick + snapshot for the GL thread to avoid lock thrashing, GC spikes, and torn state. */
    fun tickAndSnapshot(dt: Float): RenderFrameSnapshot? {
        if (!ready) return null
        if (turntableEnabled && !touchActive) {
            camera.orbit(turntableSpeedRadPerSec * dt.coerceIn(0f, 0.1f), 0f)
        }
        synchronized(lock) {
            if (!ready) return null
            tickLocked(dt)
            val skel = skeleton ?: return null
            val bi = skel.byName["pelvis"]
            if (bi != null) {
                val p = skel.bones[bi].worldPosition()
                framePelvisXZ[0] = p[0]
                framePelvisXZ[1] = p[2]
            } else {
                framePelvisXZ[0] = 0f
                framePelvisXZ[1] = 0f
            }
            val hcEnabled = hairCollideEnabled
            val cr = clothRuntime
            val curHairSpec = currentHairId?.let { hairStyleSpecs[it] } ?: HairStyleSpec()
            val scalpFadeVal = if (currentHairId == null) 0f else curHairSpec.scalpFade

            frameSortedParts.clear()
            for (p in baseParts) if (p.visible && !p.covered) frameSortedParts.add(p)
            for (list in hairCache.values) for (p in list) if (p.visible && !p.covered) frameSortedParts.add(p)
            for (list in clothingCache.values) for (p in list) if (p.visible && !p.covered) frameSortedParts.add(p)
            for (list in accessoryPartsBySlot.values) for (p in list) if (p.visible && !p.covered) frameSortedParts.add(p)
            frameSortedParts.sortBy { partSortOrder(it) }

            frameDrawList.clear()
            for (i in frameSortedParts.indices) {
                val part = frameSortedParts[i]
                val proxy = cr?.proxyFor(part)
                val hc = if (part.kind == "hair" && hcEnabled) hairColliders[part] else null
                val pos = proxy?.positions ?: part.morphedPositions
                val nrm = proxy?.normals ?: part.morphedNormals ?: pos
                frameDrawList.add(
                    RenderPartDrawData(
                        part = part,
                        proxy = proxy,
                        hairCollider = hc,
                        positions = pos,
                        normals = nrm
                    )
                )
            }

            val neededFloats = skel.bones.size * 16
            if (frameBoneMatsCopy.size < neededFloats) {
                frameBoneMatsCopy = FloatArray(neededFloats)
            }
            skel.skinMatrices.copyInto(frameBoneMatsCopy, 0, 0, neededFloats)

            lastHairSwing.copyInto(frameHairSwing, 0, 0, 3)
            lastHairSwingState.front.copyInto(frameHairSwingFront, 0, 0, 3)
            lastHairSwingState.side.copyInto(frameHairSwingSide, 0, 0, 3)

            return RenderFrameSnapshot(
                boneCount = skel.bones.size,
                boneMatrices = frameBoneMatsCopy,
                pelvisXZ = framePelvisXZ,
                areolaStrength = CharacterModel.areolaStrength(values["gender"] ?: 1f),
                hairCollideEnabled = hcEnabled,
                hairSwing = frameHairSwing,
                hairSwingFront = frameHairSwingFront,
                hairSwingSide = frameHairSwingSide,
                elapsedTime = elapsedTime,
                windStrength = windStrength,
                scalpFade = scalpFadeVal,
                hairlineHeight = curHairSpec.hairlineHeight,
                headCrownY = headCrownY,
                hairShine = curHairSpec.shine,
                hairColorHex = hairColor,
                stageMood = stageMood,
                tattooState = cachedTattooShaderState,
                bodyMinY = bodyMinY,
                bodyHeight = bodyHeight,
                bodyArmSplitX = bodyArmSplitX,
                selectedGarmentId = selectedGarmentId,
                drawList = frameDrawList
            )
        }
    }

    private fun partSortOrder(p: SceneMeshPart): Int = when {
        p.material.name == "Cornea" -> 6
        p.material.alphaMode == "BLEND" -> 5
        p.kind == "hair" -> 1 + p.hairTier.coerceIn(0, 3)
        p.kind in setOf("brows", "lashes") || p.material.alphaMode == "MASK" -> 1
        else -> 0
    }

    private fun tickLocked(dt: Float) {
        elapsedTime += dt.coerceIn(0f, 0.25f)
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

        // Hair capsule collision & 3-chain spring-bone tip dynamics
        if (hairCollideEnabled) {
            for ((p, col) in hairColliders) {
                if (p.visible) col.update()
            }
        }
        val headNode = eyeHeadNode
        if (headNode != null && currentHairId != null) {
            lastHairSwingState = hairSpringPhysics.stepChains(
                dt = dt,
                headWorldPos = headNode.worldPosition(),
                headWorldQuat = headNode.worldQuaternion(),
                windStrength = windStrength,
                mobilityScale = 1f
            )
            lastHairSwing = lastHairSwingState.back
        } else {
            lastHairSwing.fill(0f)
            lastHairSwingState = HairSpringState()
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

        // Evaluate morph targets for all visible parts using reusable buffer
        frameVisibleCloth.clear()
        val visibleCloth = frameVisibleCloth
        for (p in baseParts) {
            if (p.visible && !p.covered) p.evaluateMorphsIfDirty()
        }
        for (list in hairCache.values) {
            for (p in list) if (p.visible && !p.covered) p.evaluateMorphsIfDirty()
        }
        for (list in clothingCache.values) {
            for (p in list) {
                if (p.visible && !p.covered) {
                    p.evaluateMorphsIfDirty()
                    if (p.kind == "clothing" && (ClothPinSynthesizer.isClothEligible(p.clothingSlot) || p.primitive.clothPin != null)) {
                        visibleCloth.add(p)
                    }
                }
            }
        }
        for (list in accessoryPartsBySlot.values) {
            for (p in list) if (p.visible && !p.covered) p.evaluateMorphsIfDirty()
        }

        // Cloth simulation
        val bp = bodyPart
        val bodyHandle = if (bp != null) object : BodyLayerHandle {
            override val primitive: GlbPrimitiveData = bp.primitive
            override val fullIndex: IntArray = bp.fullIndex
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
            lastPinMarkers = if (interactionMode != ClothInteractionMode.ORBIT || cr.hasAnyDroppedGarment()) {
                cr.pinMarkers()
            } else {
                emptyList()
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

    fun clothProxyFor(part: SceneMeshPart): ClothProxyOutput? {
        if (!ready) return null
        return synchronized(lock) {
            clothRuntime?.proxyFor(part)
        }
    }

    fun pelvisXZ(): FloatArray {
        if (!ready) return floatArrayOf(0f, 0f)
        return synchronized(lock) {
            val skel = skeleton ?: return floatArrayOf(0f, 0f)
            val bi = skel.byName["pelvis"] ?: return floatArrayOf(0f, 0f)
            val p = skel.bones[bi].worldPosition()
            floatArrayOf(p[0], p[2])
        }
    }
}
