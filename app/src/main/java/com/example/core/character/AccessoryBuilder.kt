package com.example.core.character

import com.example.core.gltf.GlbMaterialData
import com.example.core.gltf.GlbPrimitiveData
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
enum class AccessorySlot(val id: String, val labelKey: String, val cameraPreset: String) {
    EYEWEAR("eyewear", "acc_eyewear", "face"),
    HEADWEAR("headwear", "acc_headwear", "face34"),
    NECKLACE("necklace", "acc_necklace", "torso"),
    WRIST("wrist", "acc_wrist", "torso");

    companion object {
        fun fromId(id: String?): AccessorySlot? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

@Serializable
data class AccessorySelection(
    val slot: AccessorySlot,
    val itemId: String,
    val colorHex: String,
    val secondaryHex: String? = null,
    val yOffset: Float = 0f,
    val scale: Float = 1f
)

data class AccessoryFinishOption(
    val id: String,
    val label: String,
    val hex: String,
    val metalness: Float,
    val roughness: Float
)

data class AccessoryCatalogItem(
    val id: String,
    val slot: AccessorySlot,
    val label: String,
    val subtitle: String,
    val defaultColor: String,
    val defaultSecondary: String?,
    val metalness: Float,
    val roughness: Float,
    val boneName: String
)

data class GeneratedAccessoryMesh(
    val name: String,
    val primitive: GlbPrimitiveData,
    val material: GlbMaterialData,
    val primaryHex: String?,
    val secondaryHex: String? = null
)

object AccessoryCatalog {
    val FINISH_PALETTE: List<AccessoryFinishOption> = listOf(
        AccessoryFinishOption("obsidian", "Obsidian", "#15171D", 0.25f, 0.34f),
        AccessoryFinishOption("silver", "Silver", "#D4D8E0", 0.92f, 0.18f),
        AccessoryFinishOption("gold", "Gold", "#D4AF6A", 0.94f, 0.20f),
        AccessoryFinishOption("rose_gold", "Rose Gold", "#D49B8C", 0.90f, 0.22f),
        AccessoryFinishOption("gunmetal", "Gunmetal", "#4B505C", 0.86f, 0.28f),
        AccessoryFinishOption("ivory", "Ivory", "#ECE9E2", 0.08f, 0.48f),
        AccessoryFinishOption("tortoise", "Tortoise", "#6B442A", 0.10f, 0.32f),
        AccessoryFinishOption("navy", "Navy", "#1E2E4A", 0.06f, 0.72f),
        AccessoryFinishOption("olive", "Olive", "#3E4A3D", 0.05f, 0.78f),
        AccessoryFinishOption("burgundy", "Burgundy", "#6E2431", 0.08f, 0.65f)
    )

    val ITEMS: List<AccessoryCatalogItem> = listOf(
        // Eyewear (3)
        AccessoryCatalogItem(
            id = "sunglasses_wayfarer",
            slot = AccessorySlot.EYEWEAR,
            label = "Wayfarer Shades",
            subtitle = "Sculpted frame · smoked lens",
            defaultColor = "#15171D",
            defaultSecondary = "#0D1016",
            metalness = 0.22f,
            roughness = 0.28f,
            boneName = "head"
        ),
        AccessoryCatalogItem(
            id = "sunglasses_aviator",
            slot = AccessorySlot.EYEWEAR,
            label = "Aviator Shades",
            subtitle = "Thin metal · double bridge",
            defaultColor = "#D4AF6A",
            defaultSecondary = "#161E26",
            metalness = 0.92f,
            roughness = 0.18f,
            boneName = "head"
        ),
        AccessoryCatalogItem(
            id = "glasses_optical",
            slot = AccessorySlot.EYEWEAR,
            label = "Optical Frames",
            subtitle = "Clear lens · editorial rim",
            defaultColor = "#6B442A",
            defaultSecondary = "#CFE3EE",
            metalness = 0.18f,
            roughness = 0.30f,
            boneName = "head"
        ),
        // Headwear (3)
        AccessoryCatalogItem(
            id = "cap_baseball",
            slot = AccessorySlot.HEADWEAR,
            label = "Classic Cap",
            subtitle = "Structured crown · curved brim",
            defaultColor = "#15171D",
            defaultSecondary = "#D4D8E0",
            metalness = 0.04f,
            roughness = 0.84f,
            boneName = "head"
        ),
        AccessoryCatalogItem(
            id = "beanie_knit",
            slot = AccessorySlot.HEADWEAR,
            label = "Knit Beanie",
            subtitle = "Cuffed brim · soft dome",
            defaultColor = "#3E4A3D",
            defaultSecondary = "#2B342A",
            metalness = 0.02f,
            roughness = 0.94f,
            boneName = "head"
        ),
        AccessoryCatalogItem(
            id = "headband_sleek",
            slot = AccessorySlot.HEADWEAR,
            label = "Studio Headband",
            subtitle = "Low-profile contoured band",
            defaultColor = "#ECE9E2",
            defaultSecondary = "#D4D8E0",
            metalness = 0.08f,
            roughness = 0.72f,
            boneName = "head"
        ),
        // Necklace (3)
        AccessoryCatalogItem(
            id = "chain_cuban",
            slot = AccessorySlot.NECKLACE,
            label = "Cuban Chain",
            subtitle = "Chunky collar link chain",
            defaultColor = "#D4AF6A",
            defaultSecondary = "#E5C687",
            metalness = 0.94f,
            roughness = 0.18f,
            boneName = "neck_01"
        ),
        AccessoryCatalogItem(
            id = "pendant_minimal",
            slot = AccessorySlot.NECKLACE,
            label = "Bar Pendant",
            subtitle = "Fine chain · vertical charm",
            defaultColor = "#D4D8E0",
            defaultSecondary = "#ECE9E2",
            metalness = 0.92f,
            roughness = 0.16f,
            boneName = "neck_01"
        ),
        AccessoryCatalogItem(
            id = "choker_sleek",
            slot = AccessorySlot.NECKLACE,
            label = "Sculpted Choker",
            subtitle = "Snug satin collar band",
            defaultColor = "#15171D",
            defaultSecondary = "#D4AF6A",
            metalness = 0.40f,
            roughness = 0.34f,
            boneName = "neck_01"
        ),
        // Wrist (3)
        AccessoryCatalogItem(
            id = "watch_classic",
            slot = AccessorySlot.WRIST,
            label = "Classic Watch",
            subtitle = "Leather strap · brushed dial",
            defaultColor = "#15171D",
            defaultSecondary = "#D4D8E0",
            metalness = 0.18f,
            roughness = 0.42f,
            boneName = "lowerarm_l"
        ),
        AccessoryCatalogItem(
            id = "watch_luxury",
            slot = AccessorySlot.WRIST,
            label = "Chrono Steel",
            subtitle = "Integrated metallic bracelet",
            defaultColor = "#D4D8E0",
            defaultSecondary = "#1E2E4A",
            metalness = 0.92f,
            roughness = 0.18f,
            boneName = "lowerarm_l"
        ),
        AccessoryCatalogItem(
            id = "bracelet_cuff",
            slot = AccessorySlot.WRIST,
            label = "Minimal Cuff",
            subtitle = "Open sculpted metal bangle",
            defaultColor = "#D4AF6A",
            defaultSecondary = "#D4AF6A",
            metalness = 0.94f,
            roughness = 0.18f,
            boneName = "lowerarm_l"
        )
    )

    fun itemsForSlot(slot: AccessorySlot): List<AccessoryCatalogItem> =
        ITEMS.filter { it.slot == slot }

    fun itemById(id: String): AccessoryCatalogItem? =
        ITEMS.firstOrNull { it.id == id }

    fun finishForHex(hex: String): AccessoryFinishOption? =
        FINISH_PALETTE.firstOrNull { it.hex.equals(hex, ignoreCase = true) }

    fun defaultSelectionFor(item: AccessoryCatalogItem): AccessorySelection =
        AccessorySelection(
            slot = item.slot,
            itemId = item.id,
            colorHex = item.defaultColor,
            secondaryHex = item.defaultSecondary,
            yOffset = 0f,
            scale = 1f
        )
}

object AccessoryBuilder {
    private val DEFAULT_HEAD = floatArrayOf(0f, 1.51458f, 0.04401f)
    private val DEFAULT_NECK = floatArrayOf(0f, 1.41363f, 0.00513f)
    private val DEFAULT_LOWERARM_L = floatArrayOf(0.33117f, 1.13956f, 0.02006f)
    private val DEFAULT_HAND_L = floatArrayOf(0.4531f, 1.01553f, 0.18323f)

    fun buildMeshes(
        selection: AccessorySelection,
        bonePosByName: Map<String, FloatArray>,
        boneIndexByName: Map<String, Int>
    ): List<GeneratedAccessoryMesh> {
        val item = AccessoryCatalog.itemById(selection.itemId) ?: return emptyList()
        val finish = AccessoryCatalog.finishForHex(selection.colorHex)
        val metalness = finish?.metalness ?: item.metalness
        val roughness = finish?.roughness ?: item.roughness
        val scale = selection.scale.coerceIn(0.80f, 1.25f)
        val yOff = selection.yOffset.coerceIn(-0.08f, 0.08f)

        val headIdx = boneIndexByName["head"] ?: 0
        val neckIdx = boneIndexByName["neck_01"] ?: headIdx
        val forearmIdx = boneIndexByName["lowerarm_l"] ?: boneIndexByName["hand_l"] ?: 0

        val headPos = bonePosByName["head"] ?: DEFAULT_HEAD
        val neckPos = bonePosByName["neck_01"] ?: DEFAULT_NECK
        val forearmPos = bonePosByName["lowerarm_l"] ?: DEFAULT_LOWERARM_L
        val handPos = bonePosByName["hand_l"] ?: DEFAULT_HAND_L

        return when (selection.itemId) {
            "sunglasses_wayfarer" -> buildGlasses(
                name = "acc_wayfarer",
                headPos = headPos,
                boneIdx = headIdx,
                frameColor = selection.colorHex,
                lensColor = selection.secondaryHex ?: "#0D1016",
                lensAlpha = 0.78f,
                metalness = metalness,
                roughness = roughness,
                scale = scale,
                yOff = yOff,
                aviator = false
            )
            "sunglasses_aviator" -> buildGlasses(
                name = "acc_aviator",
                headPos = headPos,
                boneIdx = headIdx,
                frameColor = selection.colorHex,
                lensColor = selection.secondaryHex ?: "#162028",
                lensAlpha = 0.72f,
                metalness = maxOf(metalness, 0.75f),
                roughness = minOf(roughness, 0.28f),
                scale = scale,
                yOff = yOff,
                aviator = true
            )
            "glasses_optical" -> buildGlasses(
                name = "acc_optical",
                headPos = headPos,
                boneIdx = headIdx,
                frameColor = selection.colorHex,
                lensColor = selection.secondaryHex ?: "#CFE3EE",
                lensAlpha = 0.22f,
                metalness = metalness,
                roughness = roughness,
                scale = scale,
                yOff = yOff,
                aviator = false
            )
            "cap_baseball" -> buildBaseballCap(
                headPos = headPos,
                boneIdx = headIdx,
                colorHex = selection.colorHex,
                accentHex = selection.secondaryHex ?: "#D4D8E0",
                metalness = metalness,
                roughness = roughness,
                scale = scale,
                yOff = yOff
            )
            "beanie_knit" -> buildBeanie(
                headPos = headPos,
                boneIdx = headIdx,
                colorHex = selection.colorHex,
                metalness = metalness,
                roughness = maxOf(roughness, 0.85f),
                scale = scale,
                yOff = yOff
            )
            "headband_sleek" -> buildHeadband(
                headPos = headPos,
                boneIdx = headIdx,
                colorHex = selection.colorHex,
                metalness = metalness,
                roughness = roughness,
                scale = scale,
                yOff = yOff
            )
            "chain_cuban" -> buildNecklace(
                name = "acc_cuban",
                neckPos = neckPos,
                boneIdx = neckIdx,
                colorHex = selection.colorHex,
                metalness = maxOf(metalness, 0.78f),
                roughness = minOf(roughness, 0.28f),
                scale = scale,
                yOff = yOff,
                majorRx = 0.088f,
                majorRz = 0.104f,
                tubeR = 0.0068f,
                tiltDeg = 28f,
                withPendant = false,
                dropY = -0.028f
            )
            "pendant_minimal" -> buildNecklace(
                name = "acc_pendant",
                neckPos = neckPos,
                boneIdx = neckIdx,
                colorHex = selection.colorHex,
                metalness = maxOf(metalness, 0.80f),
                roughness = minOf(roughness, 0.25f),
                scale = scale,
                yOff = yOff,
                majorRx = 0.082f,
                majorRz = 0.108f,
                tubeR = 0.0028f,
                tiltDeg = 34f,
                withPendant = true,
                dropY = -0.036f
            )
            "choker_sleek" -> buildNecklace(
                name = "acc_choker",
                neckPos = neckPos,
                boneIdx = neckIdx,
                colorHex = selection.colorHex,
                metalness = metalness,
                roughness = roughness,
                scale = scale,
                yOff = yOff,
                majorRx = 0.070f,
                majorRz = 0.074f,
                tubeR = 0.0072f,
                tiltDeg = 8f,
                withPendant = false,
                dropY = 0.014f
            )
            "watch_classic" -> buildWatch(
                name = "acc_watch_classic",
                forearmPos = forearmPos,
                handPos = handPos,
                boneIdx = forearmIdx,
                strapHex = selection.colorHex,
                bezelHex = selection.secondaryHex ?: "#D4D8E0",
                strapMetal = metalness,
                strapRough = roughness,
                scale = scale,
                yOff = yOff
            )
            "watch_luxury" -> buildWatch(
                name = "acc_watch_luxury",
                forearmPos = forearmPos,
                handPos = handPos,
                boneIdx = forearmIdx,
                strapHex = selection.colorHex,
                bezelHex = selection.secondaryHex ?: "#1E2E4A",
                strapMetal = maxOf(metalness, 0.86f),
                strapRough = minOf(roughness, 0.24f),
                scale = scale,
                yOff = yOff,
                isChrono = true
            )
            "bracelet_cuff" -> buildCuff(
                forearmPos = forearmPos,
                handPos = handPos,
                boneIdx = forearmIdx,
                colorHex = selection.colorHex,
                metalness = maxOf(metalness, 0.84f),
                roughness = minOf(roughness, 0.25f),
                scale = scale,
                yOff = yOff
            )
            else -> emptyList()
        }
    }

    private fun buildGlasses(
        name: String,
        headPos: FloatArray,
        boneIdx: Int,
        frameColor: String,
        lensColor: String,
        lensAlpha: Float,
        metalness: Float,
        roughness: Float,
        scale: Float,
        yOff: Float,
        aviator: Boolean
    ): List<GeneratedAccessoryMesh> {
        val frame = MeshAcc(boneIdx)
        val lenses = MeshAcc(boneIdx)

        val eyeY = headPos[1] + 0.068f + yOff
        val frontZ = headPos[2] + 0.098f * scale
        val templeEndZ = headPos[2] - 0.018f * scale
        val cx = headPos[0]
        val halfSpan = 0.036f * scale
        val lensRx = (if (aviator) 0.029f else 0.027f) * scale
        val lensRy = (if (aviator) 0.024f else 0.020f) * scale
        val rimR = (if (aviator) 0.0022f else 0.0034f) * scale

        for (side in listOf(-1f, 1f)) {
            val lcx = cx + side * halfSpan
            val lcz = frontZ - (if (aviator) 0.002f else 0.0f)
            // Rim loop
            frame.addTorus(
                cx = lcx, cy = eyeY, cz = lcz,
                ux = 1f, uy = 0f, uz = 0f,
                vx = 0f, vy = 1f, vz = 0f,
                majorRx = lensRx, majorRz = lensRy,
                minorR = rimR, majorSeg = 20, minorSeg = 8
            )
            // Temple arm curving back along side of head
            val startX = lcx + side * (lensRx + rimR * 0.4f)
            val endX = cx + side * (0.082f * scale)
            val midZ = (lcz + templeEndZ) * 0.5f + 0.01f * scale
            frame.addCylinder(startX, eyeY + 0.006f * scale, lcz - 0.002f, endX, eyeY + 0.004f * scale, midZ, rimR * 0.9f, rimR * 0.85f, 6)
            frame.addCylinder(endX, eyeY + 0.004f * scale, midZ, endX, eyeY - 0.014f * scale, templeEndZ, rimR * 0.85f, rimR * 0.7f, 6)

            // Slightly recessed curved lens disc
            lenses.addEllipticalDisc(
                cx = lcx, cy = eyeY, cz = lcz - 0.001f * scale,
                rx = lensRx * 0.96f, ry = lensRy * 0.96f,
                thickness = 0.0018f * scale, seg = 20
            )
        }

        // Nose bridge
        frame.addCylinder(
            cx - halfSpan + lensRx * 0.85f, eyeY + 0.005f * scale, frontZ + 0.003f * scale,
            cx + halfSpan - lensRx * 0.85f, eyeY + 0.005f * scale, frontZ + 0.003f * scale,
            rimR * 0.82f, rimR * 0.82f, 6
        )
        if (aviator) {
            // Double top brow bar
            frame.addCylinder(
                cx - halfSpan + lensRx * 0.45f, eyeY + lensRy * 0.94f, frontZ + 0.003f * scale,
                cx + halfSpan - lensRx * 0.45f, eyeY + lensRy * 0.94f, frontZ + 0.003f * scale,
                rimR * 0.78f, rimR * 0.78f, 6
            )
        }

        val frameMat = GlbMaterialData(
            name = "${name}_frame",
            baseColorFactor = floatArrayOf(1f, 1f, 1f, 1f),
            roughness = roughness,
            metalness = metalness,
            alphaMode = "OPAQUE",
            doubleSided = true
        )
        val lensMat = GlbMaterialData(
            name = "${name}_lens",
            baseColorFactor = floatArrayOf(1f, 1f, 1f, lensAlpha),
            roughness = 0.06f,
            metalness = 0.28f,
            alphaMode = "BLEND",
            doubleSided = true
        )
        return listOf(
            GeneratedAccessoryMesh("${name}_frame", frame.build(), frameMat, primaryHex = frameColor),
            GeneratedAccessoryMesh("${name}_lens", lenses.build(), lensMat, primaryHex = lensColor)
        )
    }

    private fun buildBaseballCap(
        headPos: FloatArray,
        boneIdx: Int,
        colorHex: String,
        accentHex: String,
        metalness: Float,
        roughness: Float,
        scale: Float,
        yOff: Float
    ): List<GeneratedAccessoryMesh> {
        val crown = MeshAcc(boneIdx)
        val detail = MeshAcc(boneIdx)

        val cx = headPos[0]
        val cy = headPos[1] + 0.120f + yOff
        val cz = headPos[2] - 0.006f * scale

        val rx = 0.098f * scale
        val ry = 0.096f * scale
        val rz = 0.112f * scale

        crown.addDome(cx, cy, cz, rx, ry, rz, latSeg = 12, lonSeg = 24, tiltBackRad = 0.10f)
        // Lower sweatband cuff ring
        crown.addTorus(
            cx = cx, cy = cy + 0.006f * scale, cz = cz,
            ux = 1f, uy = 0f, uz = 0f,
            vx = 0f, vy = 0f, vz = 1f,
            majorRx = rx * 0.99f, majorRz = rz * 0.99f,
            minorR = 0.0065f * scale, majorSeg = 26, minorSeg = 6
        )
        // Curved front visor
        crown.addCurvedVisor(
            cx = cx, cy = cy + 0.006f * scale, cz = cz + rz * 0.86f,
            width = 0.168f * scale, depth = 0.082f * scale,
            thickness = 0.0048f * scale, curveDrop = 0.022f * scale,
            segW = 14, segD = 6
        )
        // Top button
        detail.addSphere(cx, cy + ry * 0.98f, cz - 0.008f * scale, 0.009f * scale, 0.006f * scale, 0.009f * scale, 6, 10)

        return listOf(
            GeneratedAccessoryMesh(
                name = "acc_cap_body",
                primitive = crown.build(),
                material = GlbMaterialData("acc_cap_body", roughness = roughness, metalness = metalness, doubleSided = true),
                primaryHex = colorHex
            ),
            GeneratedAccessoryMesh(
                name = "acc_cap_button",
                primitive = detail.build(),
                material = GlbMaterialData("acc_cap_button", roughness = 0.45f, metalness = 0.2f, doubleSided = true),
                primaryHex = accentHex
            )
        )
    }

    private fun buildBeanie(
        headPos: FloatArray,
        boneIdx: Int,
        colorHex: String,
        metalness: Float,
        roughness: Float,
        scale: Float,
        yOff: Float
    ): List<GeneratedAccessoryMesh> {
        val acc = MeshAcc(boneIdx)
        val cx = headPos[0]
        val cy = headPos[1] + 0.116f + yOff
        val cz = headPos[2] - 0.010f * scale

        val rx = 0.102f * scale
        val ry = 0.122f * scale
        val rz = 0.116f * scale

        acc.addDome(cx, cy, cz, rx, ry, rz, latSeg = 14, lonSeg = 26, tiltBackRad = 0.14f)
        // Folded knit cuff
        acc.addTorus(
            cx = cx, cy = cy + 0.010f * scale, cz = cz,
            ux = 1f, uy = 0f, uz = 0f,
            vx = 0f, vy = 0f, vz = 1f,
            majorRx = rx * 1.00f, majorRz = rz * 1.00f,
            minorR = 0.020f * scale, majorSeg = 28, minorSeg = 10
        )
        return listOf(
            GeneratedAccessoryMesh(
                name = "acc_beanie",
                primitive = acc.build(),
                material = GlbMaterialData("acc_beanie", roughness = roughness, metalness = metalness, doubleSided = true),
                primaryHex = colorHex
            )
        )
    }

    private fun buildHeadband(
        headPos: FloatArray,
        boneIdx: Int,
        colorHex: String,
        metalness: Float,
        roughness: Float,
        scale: Float,
        yOff: Float
    ): List<GeneratedAccessoryMesh> {
        val acc = MeshAcc(boneIdx)
        val cx = headPos[0]
        val cy = headPos[1] + 0.118f + yOff
        val cz = headPos[2] - 0.002f * scale
        acc.addTorus(
            cx = cx, cy = cy, cz = cz,
            ux = 1f, uy = 0f, uz = 0f,
            vx = 0f, vy = -0.22f, vz = 0.975f,
            majorRx = 0.098f * scale, majorRz = 0.112f * scale,
            minorR = 0.012f * scale, majorSeg = 30, minorSeg = 8
        )
        return listOf(
            GeneratedAccessoryMesh(
                name = "acc_headband",
                primitive = acc.build(),
                material = GlbMaterialData("acc_headband", roughness = roughness, metalness = metalness, doubleSided = true),
                primaryHex = colorHex
            )
        )
    }

    private fun buildNecklace(
        name: String,
        neckPos: FloatArray,
        boneIdx: Int,
        colorHex: String,
        metalness: Float,
        roughness: Float,
        scale: Float,
        yOff: Float,
        majorRx: Float,
        majorRz: Float,
        tubeR: Float,
        tiltDeg: Float,
        withPendant: Boolean,
        dropY: Float
    ): List<GeneratedAccessoryMesh> {
        val acc = MeshAcc(boneIdx)
        val cx = neckPos[0]
        val cy = neckPos[1] + dropY + yOff
        val cz = neckPos[2] + 0.012f * scale

        val tiltRad = tiltDeg * (PI / 180.0).toFloat()
        val vy = -sin(tiltRad)
        val vz = cos(tiltRad)

        acc.addTorus(
            cx = cx, cy = cy, cz = cz,
            ux = 1f, uy = 0f, uz = 0f,
            vx = 0f, vy = vy, vz = vz,
            majorRx = majorRx * scale, majorRz = majorRz * scale,
            minorR = tubeR * scale, majorSeg = 32, minorSeg = 8
        )

        if (withPendant) {
            val frontY = cy + vy * (majorRz * scale) - 0.014f * scale
            val frontZ = cz + vz * (majorRz * scale) + 0.004f * scale
            acc.addBox(cx, frontY, frontZ, 0.008f * scale, 0.022f * scale, 0.0045f * scale)
            acc.addSphere(cx, frontY + 0.013f * scale, frontZ, 0.0038f * scale, 0.0038f * scale, 0.0038f * scale, 6, 8)
        }

        return listOf(
            GeneratedAccessoryMesh(
                name = name,
                primitive = acc.build(),
                material = GlbMaterialData(name, roughness = roughness, metalness = metalness, doubleSided = true),
                primaryHex = colorHex
            )
        )
    }

    private fun buildWatch(
        name: String,
        forearmPos: FloatArray,
        handPos: FloatArray,
        boneIdx: Int,
        strapHex: String,
        bezelHex: String,
        strapMetal: Float,
        strapRough: Float,
        scale: Float,
        yOff: Float,
        isChrono: Boolean = false
    ): List<GeneratedAccessoryMesh> {
        val dir = norm(handPos[0] - forearmPos[0], handPos[1] - forearmPos[1], handPos[2] - forearmPos[2])
        val t = (0.76f + yOff * 1.6f).coerceIn(0.55f, 0.90f)
        val cx = forearmPos[0] + (handPos[0] - forearmPos[0]) * t
        val cy = forearmPos[1] + (handPos[1] - forearmPos[1]) * t
        val cz = forearmPos[2] + (handPos[2] - forearmPos[2]) * t

        val (u, v) = orthoBasis(dir)
        val wristRx = 0.032f * scale
        val wristRz = 0.027f * scale

        val strap = MeshAcc(boneIdx)
        val bezel = MeshAcc(boneIdx)

        strap.addTorus(
            cx = cx, cy = cy, cz = cz,
            ux = u[0], uy = u[1], uz = u[2],
            vx = v[0], vy = v[1], vz = v[2],
            majorRx = wristRx, majorRz = wristRz,
            minorR = 0.0085f * scale, majorSeg = 26, minorSeg = 8
        )

        // Watch face oriented outward along v (top of wrist)
        val faceX = cx + v[0] * (wristRz + 0.006f * scale)
        val faceY = cy + v[1] * (wristRz + 0.006f * scale)
        val faceZ = cz + v[2] * (wristRz + 0.006f * scale)
        val dialR = (if (isChrono) 0.0195f else 0.0175f) * scale
        val caseH = (if (isChrono) 0.0085f else 0.0070f) * scale

        bezel.addCylinder(
            faceX - v[0] * caseH * 0.4f, faceY - v[1] * caseH * 0.4f, faceZ - v[2] * caseH * 0.4f,
            faceX + v[0] * caseH * 0.7f, faceY + v[1] * caseH * 0.7f, faceZ + v[2] * caseH * 0.7f,
            dialR, dialR * 0.94f, 18
        )
        // Crown knob
        bezel.addCylinder(
            faceX + u[0] * dialR * 0.85f, faceY + u[1] * dialR * 0.85f, faceZ + u[2] * dialR * 0.85f,
            faceX + u[0] * (dialR + 0.005f * scale), faceY + u[1] * (dialR + 0.005f * scale), faceZ + u[2] * (dialR + 0.005f * scale),
            0.003f * scale, 0.003f * scale, 8
        )

        return listOf(
            GeneratedAccessoryMesh(
                name = "${name}_strap",
                primitive = strap.build(),
                material = GlbMaterialData("${name}_strap", roughness = strapRough, metalness = strapMetal, doubleSided = true),
                primaryHex = strapHex
            ),
            GeneratedAccessoryMesh(
                name = "${name}_case",
                primitive = bezel.build(),
                material = GlbMaterialData("${name}_case", roughness = 0.16f, metalness = 0.94f, doubleSided = true),
                primaryHex = bezelHex
            )
        )
    }

    private fun buildCuff(
        forearmPos: FloatArray,
        handPos: FloatArray,
        boneIdx: Int,
        colorHex: String,
        metalness: Float,
        roughness: Float,
        scale: Float,
        yOff: Float
    ): List<GeneratedAccessoryMesh> {
        val dir = norm(handPos[0] - forearmPos[0], handPos[1] - forearmPos[1], handPos[2] - forearmPos[2])
        val t = (0.74f + yOff * 1.6f).coerceIn(0.52f, 0.88f)
        val cx = forearmPos[0] + (handPos[0] - forearmPos[0]) * t
        val cy = forearmPos[1] + (handPos[1] - forearmPos[1]) * t
        val cz = forearmPos[2] + (handPos[2] - forearmPos[2]) * t
        val (u, v) = orthoBasis(dir)

        val acc = MeshAcc(boneIdx)
        acc.addTorus(
            cx = cx, cy = cy, cz = cz,
            ux = u[0], uy = u[1], uz = u[2],
            vx = v[0], vy = v[1], vz = v[2],
            majorRx = 0.034f * scale, majorRz = 0.029f * scale,
            minorR = 0.0055f * scale, majorSeg = 26, minorSeg = 8
        )
        return listOf(
            GeneratedAccessoryMesh(
                name = "acc_cuff",
                primitive = acc.build(),
                material = GlbMaterialData("acc_cuff", roughness = roughness, metalness = metalness, doubleSided = true),
                primaryHex = colorHex
            )
        )
    }

    private fun norm(x: Float, y: Float, z: Float): FloatArray {
        val l = sqrt(x * x + y * y + z * z)
        return if (l > 1e-6f) floatArrayOf(x / l, y / l, z / l) else floatArrayOf(0f, 1f, 0f)
    }

    private fun cross(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )

    private fun orthoBasis(dir: FloatArray): Pair<FloatArray, FloatArray> {
        val ref = if (kotlin.math.abs(dir[1]) < 0.85f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val uRaw = cross(ref, dir)
        val u = norm(uRaw[0], uRaw[1], uRaw[2])
        val vRaw = cross(dir, u)
        val v = norm(vRaw[0], vRaw[1], vRaw[2])
        return u to v
    }

    private class MeshAcc(private val boneIdx: Int) {
        private val pos = ArrayList<Float>(512)
        private val nrm = ArrayList<Float>(512)
        private val uv = ArrayList<Float>(256)
        private val idx = ArrayList<Int>(1024)

        private fun addVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Int {
            val l = sqrt(nx * nx + ny * ny + nz * nz)
            val rx = if (l > 1e-6f) nx / l else 0f
            val ry = if (l > 1e-6f) ny / l else 1f
            val rz = if (l > 1e-6f) nz / l else 0f
            val id = pos.size / 3
            pos.add(x); pos.add(y); pos.add(z)
            nrm.add(rx); nrm.add(ry); nrm.add(rz)
            uv.add(u); uv.add(v)
            return id
        }

        private fun addTri(a: Int, b: Int, c: Int) {
            idx.add(a); idx.add(b); idx.add(c)
        }

        fun addTorus(
            cx: Float, cy: Float, cz: Float,
            ux: Float, uy: Float, uz: Float,
            vx: Float, vy: Float, vz: Float,
            majorRx: Float, majorRz: Float,
            minorR: Float, majorSeg: Int, minorSeg: Int
        ) {
            val wx = uy * vz - uz * vy
            val wy = uz * vx - ux * vz
            val wz = ux * vy - uy * vx
            val wLen = sqrt(wx * wx + wy * wy + wz * wz).coerceAtLeast(1e-6f)
            val nwx = wx / wLen; val nwy = wy / wLen; val nwz = wz / wLen

            val base = pos.size / 3
            for (i in 0..majorSeg) {
                val theta = (i.toFloat() / majorSeg) * (2f * PI.toFloat())
                val ct = cos(theta); val st = sin(theta)
                val rx = ux * ct * majorRx + vx * st * majorRz
                val ry = uy * ct * majorRx + vy * st * majorRz
                val rz = uz * ct * majorRx + vz * st * majorRz
                val outX = ux * ct + vx * st
                val outY = uy * ct + vy * st
                val outZ = uz * ct + vz * st
                val oLen = sqrt(outX * outX + outY * outY + outZ * outZ).coerceAtLeast(1e-6f)
                val ox = outX / oLen; val oy = outY / oLen; val oz = outZ / oLen
                for (j in 0..minorSeg) {
                    val phi = (j.toFloat() / minorSeg) * (2f * PI.toFloat())
                    val cp = cos(phi); val sp = sin(phi)
                    val nx = ox * cp + nwx * sp
                    val ny = oy * cp + nwy * sp
                    val nz = oz * cp + nwz * sp
                    addVert(
                        cx + rx + nx * minorR,
                        cy + ry + ny * minorR,
                        cz + rz + nz * minorR,
                        nx, ny, nz,
                        i.toFloat() / majorSeg,
                        j.toFloat() / minorSeg
                    )
                }
            }
            val stride = minorSeg + 1
            for (i in 0 until majorSeg) {
                for (j in 0 until minorSeg) {
                    val a = base + i * stride + j
                    val b = a + stride
                    val c = b + 1
                    val d = a + 1
                    addTri(a, b, d)
                    addTri(b, c, d)
                }
            }
        }

        fun addCylinder(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            r0: Float, r1: Float, seg: Int
        ) {
            val dir = norm(x1 - x0, y1 - y0, z1 - z0)
            val (u, v) = orthoBasis(dir)
            val base = pos.size / 3
            for (i in 0..seg) {
                val a = (i.toFloat() / seg) * (2f * PI.toFloat())
                val ca = cos(a); val sa = sin(a)
                val nx = u[0] * ca + v[0] * sa
                val ny = u[1] * ca + v[1] * sa
                val nz = u[2] * ca + v[2] * sa
                addVert(x0 + nx * r0, y0 + ny * r0, z0 + nz * r0, nx, ny, nz, i.toFloat() / seg, 0f)
                addVert(x1 + nx * r1, y1 + ny * r1, z1 + nz * r1, nx, ny, nz, i.toFloat() / seg, 1f)
            }
            for (i in 0 until seg) {
                val a = base + i * 2
                val b = a + 1
                val c = a + 2
                val d = a + 3
                addTri(a, c, b)
                addTri(b, c, d)
            }
            // End caps
            val c0 = addVert(x0, y0, z0, -dir[0], -dir[1], -dir[2], 0.5f, 0.5f)
            val c1 = addVert(x1, y1, z1, dir[0], dir[1], dir[2], 0.5f, 0.5f)
            for (i in 0 until seg) {
                val a = base + i * 2
                val b = a + 1
                val c = a + 2
                val d = a + 3
                addTri(c0, a, c)
                addTri(c1, d, b)
            }
        }

        fun addEllipticalDisc(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, thickness: Float, seg: Int) {
            val hz = thickness * 0.5f
            val frontCenter = addVert(cx, cy, cz + hz, 0f, 0f, 1f, 0.5f, 0.5f)
            val backCenter = addVert(cx, cy, cz - hz, 0f, 0f, -1f, 0.5f, 0.5f)
            val fRing = IntArray(seg + 1)
            val bRing = IntArray(seg + 1)
            for (i in 0..seg) {
                val a = (i.toFloat() / seg) * (2f * PI.toFloat())
                val ca = cos(a); val sa = sin(a)
                fRing[i] = addVert(cx + ca * rx, cy + sa * ry, cz + hz, 0f, 0f, 1f, 0.5f + ca * 0.5f, 0.5f + sa * 0.5f)
                bRing[i] = addVert(cx + ca * rx, cy + sa * ry, cz - hz, 0f, 0f, -1f, 0.5f + ca * 0.5f, 0.5f + sa * 0.5f)
            }
            for (i in 0 until seg) {
                addTri(frontCenter, fRing[i], fRing[i + 1])
                addTri(backCenter, bRing[i + 1], bRing[i])
            }
        }

        fun addDome(
            cx: Float, cy: Float, cz: Float,
            rx: Float, ry: Float, rz: Float,
            latSeg: Int, lonSeg: Int, tiltBackRad: Float
        ) {
            val ct = cos(tiltBackRad); val st = sin(tiltBackRad)
            val base = pos.size / 3
            for (lat in 0..latSeg) {
                val phi = (lat.toFloat() / latSeg) * (PI.toFloat() * 0.5f)
                val sp = sin(phi); val cp = cos(phi)
                for (lon in 0..lonSeg) {
                    val th = (lon.toFloat() / lonSeg) * (2f * PI.toFloat())
                    val lx = cos(th) * cp * rx
                    val ly = sp * ry
                    val lz = sin(th) * cp * rz
                    // Tilt slightly backward around X
                    val ty = ly * ct - lz * st
                    val tz = ly * st + lz * ct
                    addVert(
                        cx + lx, cy + ty, cz + tz,
                        lx / rx, (sp * ct - sin(th) * cp * st), (sp * st + sin(th) * cp * ct),
                        lon.toFloat() / lonSeg, lat.toFloat() / latSeg
                    )
                }
            }
            val stride = lonSeg + 1
            for (lat in 0 until latSeg) {
                for (lon in 0 until lonSeg) {
                    val a = base + lat * stride + lon
                    val b = a + stride
                    val c = b + 1
                    val d = a + 1
                    addTri(a, d, b)
                    addTri(b, d, c)
                }
            }
        }

        fun addCurvedVisor(
            cx: Float, cy: Float, cz: Float,
            width: Float, depth: Float, thickness: Float,
            curveDrop: Float, segW: Int, segD: Int
        ) {
            val topBase = pos.size / 3
            val botBase = topBase + (segW + 1) * (segD + 1)
            for (layer in 0..1) {
                val ny = if (layer == 0) 1f else -1f
                val tOff = if (layer == 0) thickness * 0.5f else -thickness * 0.5f
                for (d in 0..segD) {
                    val vFrac = d.toFloat() / segD
                    val z = cz + vFrac * depth
                    for (w in 0..segW) {
                        val uFrac = (w.toFloat() / segW) * 2f - 1f
                        val taper = 1f - 0.18f * vFrac * vFrac
                        val x = cx + uFrac * (width * 0.5f) * taper
                        val arch = -curveDrop * (uFrac * uFrac) - 0.012f * vFrac
                        addVert(x, cy + arch + tOff, z, uFrac * 0.25f * ny, ny, 0.08f * ny, (uFrac + 1f) * 0.5f, vFrac)
                    }
                }
            }
            val stride = segW + 1
            for (d in 0 until segD) {
                for (w in 0 until segW) {
                    val ta = topBase + d * stride + w
                    val tb = ta + stride
                    val tc = tb + 1
                    val td = ta + 1
                    addTri(ta, tb, td)
                    addTri(tb, tc, td)

                    val ba = botBase + d * stride + w
                    val bb = ba + stride
                    val bc = bb + 1
                    val bd = ba + 1
                    addTri(ba, bd, bb)
                    addTri(bb, bd, bc)
                }
            }
        }

        fun addSphere(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, latSeg: Int, lonSeg: Int) {
            val base = pos.size / 3
            for (lat in 0..latSeg) {
                val phi = -PI.toFloat() * 0.5f + (lat.toFloat() / latSeg) * PI.toFloat()
                val sp = sin(phi); val cp = cos(phi)
                for (lon in 0..lonSeg) {
                    val th = (lon.toFloat() / lonSeg) * (2f * PI.toFloat())
                    val nx = cos(th) * cp
                    val ny = sp
                    val nz = sin(th) * cp
                    addVert(cx + nx * rx, cy + ny * ry, cz + nz * rz, nx, ny, nz, lon.toFloat() / lonSeg, lat.toFloat() / latSeg)
                }
            }
            val stride = lonSeg + 1
            for (lat in 0 until latSeg) {
                for (lon in 0 until lonSeg) {
                    val a = base + lat * stride + lon
                    val b = a + stride
                    val c = b + 1
                    val d = a + 1
                    addTri(a, d, b)
                    addTri(b, d, c)
                }
            }
        }

        fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
            val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
            val faces = listOf(
                Triple(floatArrayOf(0f, 0f, 1f), floatArrayOf(-hx, -hy, hz), floatArrayOf(hx, -hy, hz)) to Pair(floatArrayOf(hx, hy, hz), floatArrayOf(-hx, hy, hz)),
                Triple(floatArrayOf(0f, 0f, -1f), floatArrayOf(hx, -hy, -hz), floatArrayOf(-hx, -hy, -hz)) to Pair(floatArrayOf(-hx, hy, -hz), floatArrayOf(hx, hy, -hz)),
                Triple(floatArrayOf(1f, 0f, 0f), floatArrayOf(hx, -hy, hz), floatArrayOf(hx, -hy, -hz)) to Pair(floatArrayOf(hx, hy, -hz), floatArrayOf(hx, hy, hz)),
                Triple(floatArrayOf(-1f, 0f, 0f), floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, -hy, hz)) to Pair(floatArrayOf(-hx, hy, hz), floatArrayOf(-hx, hy, -hz)),
                Triple(floatArrayOf(0f, 1f, 0f), floatArrayOf(-hx, hy, hz), floatArrayOf(hx, hy, hz)) to Pair(floatArrayOf(hx, hy, -hz), floatArrayOf(-hx, hy, -hz)),
                Triple(floatArrayOf(0f, -1f, 0f), floatArrayOf(-hx, -hy, -hz), floatArrayOf(hx, -hy, -hz)) to Pair(floatArrayOf(hx, -hy, hz), floatArrayOf(-hx, -hy, hz))
            )
            for ((left, right) in faces) {
                val (n, p0, p1) = left
                val (p2, p3) = right
                val a = addVert(cx + p0[0], cy + p0[1], cz + p0[2], n[0], n[1], n[2], 0f, 0f)
                val b = addVert(cx + p1[0], cy + p1[1], cz + p1[2], n[0], n[1], n[2], 1f, 0f)
                val c = addVert(cx + p2[0], cy + p2[1], cz + p2[2], n[0], n[1], n[2], 1f, 1f)
                val d = addVert(cx + p3[0], cy + p3[1], cz + p3[2], n[0], n[1], n[2], 0f, 1f)
                addTri(a, b, c)
                addTri(a, c, d)
            }
        }

        fun build(): GlbPrimitiveData {
            val vertCount = pos.size / 3
            val skinIdx = IntArray(vertCount * 4)
            val skinW = FloatArray(vertCount * 4)
            for (v in 0 until vertCount) {
                skinIdx[v * 4] = boneIdx
                skinW[v * 4] = 1f
            }
            return GlbPrimitiveData(
                materialIndex = null,
                indices = idx.toIntArray(),
                positions = pos.toFloatArray(),
                normals = nrm.toFloatArray(),
                uvs = uv.toFloatArray(),
                skinIndices = skinIdx,
                skinWeights = skinW,
                ccZone = null,
                ccHair = null,
                ccEdge = null,
                clothPin = null,
                morphPos = emptyList(),
                morphNrm = emptyList(),
                targetNames = emptyList()
            )
        }
    }
}
