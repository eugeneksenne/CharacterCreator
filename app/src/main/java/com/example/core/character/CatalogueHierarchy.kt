package com.example.core.character

import kotlinx.serialization.Serializable

/**
 * 7-level hierarchical fashion taxonomy for Findlyts Build My Look:
 * 1. Department (CollectionGender: Men's / Women's)
 * 2. Category (CatalogueCategory: Tops, Bottoms, Dresses, Outerwear, Footwear, etc.)
 * 3. Garment Type (GarmentTypeDef: Jeans, Trousers, Cargo, Shorts, Skirts, T-shirts, etc.)
 * 4. Cut & Silhouette (GarmentCutDef: Straight-leg, Skinny, Wide-leg, Bootcut, Flared, etc.)
 * 5. Style Treatments (StyleTreatmentDef: multi-selectable surface washes + real mesh cut-outs)
 * 6. Colour / Wash / Material / Pattern variants
 * 7. Fit Selection (GarmentFitMode: Tight / Normal / Loose — strictly separate from cut)
 */
@Serializable
data class GarmentCutDef(
    val id: String,
    val label: String,
    val shortNote: String,
    val baseItemId: String,
    val cut: String = "default",
    val hemLength: Float = 0f,
    val fitEase: Float = 0f,
    val sleeveLength: Float = 0f,
    val necklineDepth: Float = 0f,
    val hemFlare: Float = 0f,
    val thighScale: Float = 0f,
    val kneeScale: Float = 0f,
    val ankleScale: Float = 0f,
    val riseDelta: Float = 0f,
    val stackAmt: Float = 0f,
    val pocketBulge: Float = 0f,
    val pleatAmt: Float = 0f,
    val supportsFit: Boolean = true,
    val menEnabled: Boolean = true,
    val womenEnabled: Boolean = true
) {
    fun toBaseStyleSpec(existing: GarmentStyleSpec = GarmentStyleSpec()): GarmentStyleSpec =
        existing.copy(
            cut = cut,
            cutId = id,
            sleeveLength = sleeveLength,
            hemLength = hemLength,
            fitEase = fitEase,
            necklineDepth = necklineDepth,
            hemFlare = hemFlare,
            thighScale = thighScale,
            kneeScale = kneeScale,
            ankleScale = ankleScale,
            riseDelta = riseDelta,
            stackAmt = stackAmt,
            pocketBulge = pocketBulge,
            pleatAmt = pleatAmt
        )
}

@Serializable
enum class TreatmentKind {
    /** Real vertex/triangle mesh alteration (rips, holes, frayed hems, slits, cut-outs). */
    GEOMETRY_CUTOUT,
    /** GPU shader surface finish/wash/motif layered non-destructively over the mesh. */
    SURFACE_SHADER
}

@Serializable
data class StyleTreatmentDef(
    val id: String,
    val label: String,
    val kind: TreatmentKind,
    val shaderBit: Int = 0,
    val applicableTypes: Set<String> = emptySet(), // empty = all types
    val badge: String = ""
)

data class WashVariantDef(
    val id: String,
    val label: String,
    val primaryHex: String,
    val secondaryHex: String
)

data class GarmentTypeDef(
    val id: String,
    val label: String,
    val category: CatalogueCategory,
    val baseItemIds: List<String>,
    val cuts: List<GarmentCutDef>,
    val washes: List<WashVariantDef> = emptyList(),
    val menEnabled: Boolean = true,
    val womenEnabled: Boolean = true,
    val supportsFit: Boolean = true
)

object CatalogueHierarchy {

    // Bitmask flags passed to GLSL uniform `uTreatmentMask`
    const val BIT_LIGHT_DISTRESS = 1 shl 0
    const val BIT_FADED_WASH = 1 shl 1
    const val BIT_ACID_WASH = 1 shl 2
    const val BIT_PATCHWORK = 1 shl 3
    const val BIT_EMBROIDERED = 1 shl 4
    const val BIT_PAINT_SPLATTER = 1 shl 5
    const val BIT_GRAPHIC = 1 shl 6
    const val BIT_CONTRAST_STITCH = 1 shl 7
    const val BIT_RAW_DENIM = 1 shl 8

    val GEOMETRY_TREATMENT_IDS = setOf(
        "ripped_knees",
        "heavily_distressed",
        "raw_hem",
        "slit_hem",
        "cutout_detail"
    )

    val TREATMENTS: List<StyleTreatmentDef> = listOf(
        // Physical geometry cut-outs (never faked with flat textures)
        StyleTreatmentDef(
            id = "ripped_knees",
            label = "Ripped knees",
            kind = TreatmentKind.GEOMETRY_CUTOUT,
            applicableTypes = setOf("jeans", "trousers", "cargo", "suit_trousers", "lounge_bottoms", "training_bottoms"),
            badge = "3D Cut"
        ),
        StyleTreatmentDef(
            id = "heavily_distressed",
            label = "Heavily distressed",
            kind = TreatmentKind.GEOMETRY_CUTOUT,
            applicableTypes = setOf("jeans", "cargo", "shorts", "jackets", "hoodies"),
            badge = "3D Cut"
        ),
        StyleTreatmentDef(
            id = "raw_hem",
            label = "Raw hem",
            kind = TreatmentKind.GEOMETRY_CUTOUT,
            applicableTypes = setOf("jeans", "shorts", "skirts", "tshirts", "hoodies", "mini_dresses", "midi_dresses", "maxi_dresses"),
            badge = "3D Cut"
        ),
        StyleTreatmentDef(
            id = "slit_hem",
            label = "Side slit",
            kind = TreatmentKind.GEOMETRY_CUTOUT,
            applicableTypes = setOf("jeans", "trousers", "skirts", "midi_dresses", "maxi_dresses", "coats"),
            badge = "3D Cut"
        ),
        StyleTreatmentDef(
            id = "cutout_detail",
            label = "Cut-out",
            kind = TreatmentKind.GEOMETRY_CUTOUT,
            applicableTypes = setOf("tshirts", "tanks", "mini_dresses", "midi_dresses", "maxi_dresses", "swim_tops"),
            badge = "3D Cut"
        ),
        // Surface wash / motif / stitch treatments (stackable GPU shader bitmask)
        StyleTreatmentDef(
            id = "light_distress",
            label = "Light distressing",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_LIGHT_DISTRESS,
            applicableTypes = setOf("jeans", "shorts", "cargo", "jackets", "tshirts", "hoodies")
        ),
        StyleTreatmentDef(
            id = "faded_wash",
            label = "Faded wash",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_FADED_WASH,
            applicableTypes = emptySet()
        ),
        StyleTreatmentDef(
            id = "acid_wash",
            label = "Acid wash",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_ACID_WASH,
            applicableTypes = setOf("jeans", "shorts", "jackets", "tshirts", "hoodies", "cargo", "skirts")
        ),
        StyleTreatmentDef(
            id = "patchwork",
            label = "Patchwork",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_PATCHWORK,
            applicableTypes = setOf("jeans", "trousers", "cargo", "jackets", "hoodies", "skirts", "shorts")
        ),
        StyleTreatmentDef(
            id = "embroidered",
            label = "Embroidered",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_EMBROIDERED,
            applicableTypes = emptySet()
        ),
        StyleTreatmentDef(
            id = "paint_splatter",
            label = "Paint splatter",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_PAINT_SPLATTER,
            applicableTypes = setOf("jeans", "cargo", "shorts", "tshirts", "hoodies", "jackets", "sneakers")
        ),
        StyleTreatmentDef(
            id = "graphic",
            label = "Graphic",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_GRAPHIC,
            applicableTypes = setOf("tshirts", "hoodies", "sweaters", "jackets", "tanks", "lounge_tops")
        ),
        StyleTreatmentDef(
            id = "contrast_stitch",
            label = "Contrast stitch",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_CONTRAST_STITCH,
            applicableTypes = setOf("jeans", "trousers", "cargo", "shorts", "jackets", "shirts", "skirts", "blazers")
        ),
        StyleTreatmentDef(
            id = "raw_denim",
            label = "Raw indigo",
            kind = TreatmentKind.SURFACE_SHADER,
            shaderBit = BIT_RAW_DENIM,
            applicableTypes = setOf("jeans", "shorts", "jackets", "skirts")
        )
    )

    fun treatmentBitmask(treatmentIds: Collection<String>): Int {
        var mask = 0
        for (id in treatmentIds) {
            val t = TREATMENTS.firstOrNull { it.id == id } ?: continue
            mask = mask or t.shaderBit
        }
        return mask
    }

    fun hasGeometryTreatment(treatmentIds: Collection<String>): Boolean =
        treatmentIds.any { it in GEOMETRY_TREATMENT_IDS }

    fun treatmentsForType(typeId: String): List<StyleTreatmentDef> =
        TREATMENTS.filter { it.applicableTypes.isEmpty() || typeId in it.applicableTypes }

    private val DENIM_WASHES = listOf(
        WashVariantDef("mid_blue", "Mid Blue", "#3D5F8C", "#8EAAD0"),
        WashVariantDef("light_wash", "Light Wash", "#7F9EC2", "#DDE6F2"),
        WashVariantDef("dark_indigo", "Dark Indigo", "#1D2C45", "#5C7AA3"),
        WashVariantDef("vintage_black", "Vintage Black", "#23252C", "#666C7A"),
        WashVariantDef("stone_grey", "Stone Grey", "#5F646E", "#A6ACB8"),
        WashVariantDef("ecru", "Ecru Denim", "#E3DDD0", "#B9B09E"),
        WashVariantDef("raw_rinse", "Raw Rinse", "#141D2E", "#C48A3E")
    )

    private val CLASSIC_FABRICS = listOf(
        WashVariantDef("obsidian", "Obsidian", "#181A22", "#525866"),
        WashVariantDef("chalk", "Chalk", "#EFECE6", "#B7B1A5"),
        WashVariantDef("espresso", "Espresso", "#3D2B22", "#9A7C6A"),
        WashVariantDef("slate", "Slate", "#4A5464", "#98A4B8"),
        WashVariantDef("olive", "Olive", "#424D3C", "#94A18B"),
        WashVariantDef("sand", "Sand", "#C5B49A", "#806F59"),
        WashVariantDef("burgundy", "Burgundy", "#6D2331", "#C68691"),
        WashVariantDef("navy", "Navy", "#1D2E4B", "#7C93BA")
    )

    // --- MANDATORY COMPLETE 20 JEANS CUTS ---
    val JEANS_CUTS: List<GarmentCutDef> = listOf(
        GarmentCutDef("straight_leg", "Straight-leg", "Classic balanced column leg", "jeans", thighScale = 0.04f, kneeScale = 0.04f, ankleScale = 0.04f),
        GarmentCutDef("slim_fit", "Slim-fit", "Close thigh, tailored ankle", "jeans", thighScale = -0.06f, kneeScale = -0.07f, ankleScale = -0.09f),
        GarmentCutDef("skinny", "Skinny", "Form-fitting ankle silhouette", "jeans", thighScale = -0.10f, kneeScale = -0.13f, ankleScale = -0.16f),
        GarmentCutDef("wide_leg", "Wide-leg", "Generous straight drape to hem", "jeans", thighScale = 0.16f, kneeScale = 0.24f, ankleScale = 0.30f, fitEase = 0.06f),
        GarmentCutDef("bootcut", "Bootcut", "Fitted thigh, gentle hem flare", "jeans", thighScale = -0.04f, kneeScale = 0.02f, ankleScale = 0.20f),
        GarmentCutDef("flared", "Flared", "Dramatic retro flare from knee", "jeans", thighScale = -0.05f, kneeScale = 0.04f, ankleScale = 0.34f),
        GarmentCutDef("baggy", "Baggy", "Voluminous skater drop leg", "jeans", thighScale = 0.22f, kneeScale = 0.28f, ankleScale = 0.26f, fitEase = 0.12f, stackAmt = 0.35f),
        GarmentCutDef("tapered", "Tapered", "Roomy seat narrowing at cuff", "jeans", thighScale = 0.10f, kneeScale = -0.02f, ankleScale = -0.14f),
        GarmentCutDef("relaxed_fit", "Relaxed-fit", "Easy thigh, straight finish", "jeans", thighScale = 0.12f, kneeScale = 0.10f, ankleScale = 0.08f, fitEase = 0.05f),
        GarmentCutDef("loose_fit", "Loose-fit", "Full cut throughout leg", "jeans", thighScale = 0.18f, kneeScale = 0.20f, ankleScale = 0.18f, fitEase = 0.10f),
        GarmentCutDef("boyfriend", "Boyfriend", "Slouchy straight low-slung", "jeans", thighScale = 0.14f, kneeScale = 0.12f, ankleScale = 0.04f, riseDelta = -0.03f, menEnabled = false, womenEnabled = true),
        GarmentCutDef("mom_jeans", "Mom jeans", "High-waist curved taper leg", "jeans", thighScale = 0.14f, kneeScale = 0.05f, ankleScale = -0.11f, riseDelta = 0.04f, menEnabled = false, womenEnabled = true),
        GarmentCutDef("barrel_leg", "Barrel-leg", "Sculpted curved bow silhouette", "jeans", thighScale = 0.16f, kneeScale = 0.28f, ankleScale = -0.04f, hemFlare = -0.04f),
        GarmentCutDef("high_rise", "High-rise", "Elevated cinched waistband", "jeans", thighScale = 0.04f, kneeScale = 0.05f, ankleScale = 0.06f, riseDelta = 0.045f),
        GarmentCutDef("mid_rise", "Mid-rise", "Natural hip sit, straight leg", "jeans", thighScale = 0.02f, kneeScale = 0.02f, ankleScale = 0.02f, riseDelta = 0.0f),
        GarmentCutDef("low_rise", "Low-rise", "Y2K dropped waist silhouette", "jeans", thighScale = 0.03f, kneeScale = 0.05f, ankleScale = 0.08f, riseDelta = -0.048f),
        GarmentCutDef("cropped", "Cropped", "Above-ankle clean raw cut", "jeans", hemLength = -0.14f, thighScale = 0.04f, kneeScale = 0.04f, ankleScale = 0.02f),
        GarmentCutDef("stacked", "Stacked", "Extended gathered ankle stack", "jeans", thighScale = -0.04f, kneeScale = 0.0f, ankleScale = 0.10f, stackAmt = 0.85f),
        GarmentCutDef("carpenter", "Carpenter", "Utility wide leg · side pockets", "jeans", thighScale = 0.14f, kneeScale = 0.16f, ankleScale = 0.16f, pocketBulge = 0.75f, fitEase = 0.06f),
        GarmentCutDef("pleated", "Pleated", "Front-pleated tailored denim", "jeans", thighScale = 0.14f, kneeScale = 0.10f, ankleScale = 0.0f, pleatAmt = 0.85f, riseDelta = 0.03f)
    )

    val TYPES: List<GarmentTypeDef> = listOf(
        // === BOTTOMS ===
        GarmentTypeDef(
            id = "jeans",
            label = "Jeans",
            category = CatalogueCategory.BOTTOMS,
            baseItemIds = listOf("jeans"),
            cuts = JEANS_CUTS,
            washes = DENIM_WASHES
        ),
        GarmentTypeDef(
            id = "trousers",
            label = "Trousers",
            category = CatalogueCategory.BOTTOMS,
            baseItemIds = listOf("tailored_trousers", "slim_chinos", "leather_trousers"),
            cuts = listOf(
                GarmentCutDef("tr_straight", "Straight tailored", "Clean pressed straight leg", "tailored_trousers", thighScale = 0.04f, kneeScale = 0.04f, ankleScale = 0.04f),
                GarmentCutDef("tr_slim", "Slim chino", "Sharp narrow leg", "slim_chinos", thighScale = -0.06f, kneeScale = -0.07f, ankleScale = -0.10f),
                GarmentCutDef("tr_wide", "Wide-leg drape", "Flowing editorial trouser", "tailored_trousers", thighScale = 0.16f, kneeScale = 0.24f, ankleScale = 0.28f, pleatAmt = 0.4f),
                GarmentCutDef("tr_pleated", "Double-pleated", "High-waist tailored pleats", "tailored_trousers", thighScale = 0.14f, kneeScale = 0.10f, ankleScale = -0.02f, pleatAmt = 0.90f, riseDelta = 0.035f),
                GarmentCutDef("tr_tapered", "Tapered ankle", "Cropped tailored cuff", "slim_chinos", hemLength = -0.08f, thighScale = 0.06f, kneeScale = -0.02f, ankleScale = -0.12f),
                GarmentCutDef("tr_leather_slim", "Leather slim", "Sleek evening leather cut", "leather_trousers", thighScale = -0.06f, kneeScale = -0.06f, ankleScale = -0.08f),
                GarmentCutDef("tr_leather_wide", "Leather wide", "Statement loose leather", "leather_trousers", thighScale = 0.14f, kneeScale = 0.20f, ankleScale = 0.24f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "cargo",
            label = "Cargo Pants",
            category = CatalogueCategory.BOTTOMS,
            baseItemIds = listOf("cargo_pants"),
            cuts = listOf(
                GarmentCutDef("cg_relaxed", "Relaxed cargo", "Classic utility side pockets", "cargo_pants", thighScale = 0.12f, kneeScale = 0.14f, ankleScale = 0.10f, pocketBulge = 0.85f),
                GarmentCutDef("cg_wide", "Wide-leg cargo", "Full streetwear parachute", "cargo_pants", thighScale = 0.20f, kneeScale = 0.26f, ankleScale = 0.26f, pocketBulge = 0.95f),
                GarmentCutDef("cg_tapered", "Tapered jogger", "Cinched utility ankle", "cargo_pants", thighScale = 0.10f, kneeScale = 0.0f, ankleScale = -0.15f, pocketBulge = 0.70f),
                GarmentCutDef("cg_stacked", "Stacked cargo", "Long bunched cuff utility", "cargo_pants", thighScale = 0.12f, kneeScale = 0.10f, ankleScale = 0.08f, stackAmt = 0.80f, pocketBulge = 0.85f),
                GarmentCutDef("cg_cropped", "Cropped cargo", "Capri-length utility cut", "cargo_pants", hemLength = -0.18f, thighScale = 0.10f, kneeScale = 0.08f, pocketBulge = 0.75f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "shorts",
            label = "Shorts",
            category = CatalogueCategory.BOTTOMS,
            baseItemIds = listOf("shorts", "athletic_shorts", "board_shorts"),
            cuts = listOf(
                GarmentCutDef("sh_classic", "Classic chino", "Mid-thigh everyday short", "shorts", hemLength = 0f),
                GarmentCutDef("sh_bermuda", "Bermuda", "Relaxed knee-length cut", "shorts", hemLength = 0.18f, thighScale = 0.06f),
                GarmentCutDef("sh_tailored", "Tailored pleated", "Smart pressed waist short", "shorts", pleatAmt = 0.65f, riseDelta = 0.02f),
                GarmentCutDef("sh_relaxed", "Relaxed denim", "Easy wide leg opening", "shorts", thighScale = 0.14f, kneeScale = 0.16f),
                GarmentCutDef("sh_cargo", "Utility cargo", "Pocketed wide short", "shorts", thighScale = 0.12f, pocketBulge = 0.8f),
                GarmentCutDef("sh_athletic", "Athletic runner", "Short split training cut", "athletic_shorts", hemLength = -0.22f),
                GarmentCutDef("sh_board", "Board short", "Long beach surf short", "board_shorts", hemLength = 0.10f, thighScale = 0.08f),
                GarmentCutDef("sh_micro", "High-rise micro", "Cropped summer silhouette", "athletic_shorts", hemLength = -0.28f, riseDelta = 0.03f, menEnabled = false, womenEnabled = true)
            ),
            washes = DENIM_WASHES + CLASSIC_FABRICS.take(4)
        ),
        GarmentTypeDef(
            id = "skirts",
            label = "Skirts",
            category = CatalogueCategory.BOTTOMS,
            baseItemIds = listOf("skirt", "mini_skirt", "pleated_midi", "sarong_skirt"),
            cuts = listOf(
                GarmentCutDef("sk_mini", "Mini skirt", "High-thigh clean edge", "mini_skirt", hemLength = -0.28f, hemFlare = 0.12f),
                GarmentCutDef("sk_aline", "A-line knee", "Flared classic silhouette", "skirt", hemFlare = 0.24f),
                GarmentCutDef("sk_pencil", "Pencil skirt", "Sleek tapered midi", "skirt", hemFlare = -0.14f, hemLength = 0.06f),
                GarmentCutDef("sk_pleated", "Pleated midi", "Structured motion pleats", "pleated_midi", hemFlare = 0.30f, pleatAmt = 0.85f),
                GarmentCutDef("sk_maxi", "Column maxi", "Long dramatic drape", "pleated_midi", hemLength = 0.24f, hemFlare = 0.12f),
                GarmentCutDef("sk_sarong", "Wrap sarong", "Tied resort wrap skirt", "sarong_skirt", hemFlare = 0.18f),
                GarmentCutDef("sk_micro", "Micro Y2K", "Ultra-short low-rise", "mini_skirt", hemLength = -0.34f, riseDelta = -0.03f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = false,
            womenEnabled = true
        ),

        // === TOPS ===
        GarmentTypeDef(
            id = "tshirts",
            label = "T-shirts",
            category = CatalogueCategory.TOPS,
            baseItemIds = listOf("tshirt", "vneck_tee", "scoop_tee", "crop_tee", "oversized_tee", "cap_sleeve_tee", "longsleeve_tee", "raglan_tee", "polo_tee"),
            cuts = listOf(
                GarmentCutDef("tee_regular", "Regular crew", "Timeless everyday crew neck", "tshirt"),
                GarmentCutDef("tee_slim", "Slim-fit", "Fitted chest and shoulders", "tshirt", fitEase = -0.02f),
                GarmentCutDef("tee_boxy", "Boxy cut", "Wide cropped modern block", "oversized_tee", hemLength = -0.06f, fitEase = 0.18f),
                GarmentCutDef("tee_oversized", "Oversized", "Dropped shoulder drape", "oversized_tee", sleeveLength = 0.18f, hemLength = 0.12f, fitEase = 0.28f),
                GarmentCutDef("tee_longline", "Longline", "Extended hem streetwear cut", "tshirt", hemLength = 0.22f, fitEase = 0.06f),
                GarmentCutDef("tee_crop", "Cropped tee", "Above-waist summer cut", "crop_tee", hemLength = -0.26f, sleeveLength = -0.22f),
                GarmentCutDef("tee_vneck", "V-neck", "Clean angular neckline", "vneck_tee", cut = "vneck", necklineDepth = 0.72f),
                GarmentCutDef("tee_scoop", "Scoop-neck", "Wide open curved neck", "scoop_tee", cut = "scoop", necklineDepth = 0.65f),
                GarmentCutDef("tee_cap", "Cap-sleeve", "Short angled shoulder cap", "cap_sleeve_tee", cut = "cap_sleeve", sleeveLength = -0.45f, menEnabled = false),
                GarmentCutDef("tee_long", "Long-sleeve", "Full sleeve ribbed tee", "longsleeve_tee", cut = "long_sleeve", sleeveLength = 0.88f),
                GarmentCutDef("tee_raglan", "Raglan baseball", "Contrast seam 3/4 sleeve", "raglan_tee", cut = "long_sleeve"),
                GarmentCutDef("tee_polo", "Polo collar", "Classic collared placket tee", "polo_tee", cut = "polo", necklineDepth = 0.22f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "tanks",
            label = "Tanks & Camis",
            category = CatalogueCategory.TOPS,
            baseItemIds = listOf("tank_top", "ribbed_crop_tank", "satin_camisole"),
            cuts = listOf(
                GarmentCutDef("tk_classic", "Classic tank", "Sleeveless athletic basic", "tank_top", cut = "tank", sleeveLength = -1f, necklineDepth = 0.35f),
                GarmentCutDef("tk_crop", "Ribbed crop", "Cropped fitted sleeveless", "ribbed_crop_tank", cut = "crop", sleeveLength = -1f, hemLength = -0.25f, necklineDepth = 0.35f),
                GarmentCutDef("tk_cami", "Satin camisole", "Sleek evening drape strap", "satin_camisole", cut = "tank", sleeveLength = -1f, hemLength = -0.18f, necklineDepth = 0.62f, menEnabled = false),
                GarmentCutDef("tk_muscle", "Relaxed muscle", "Boxy sleeveless gym cut", "tank_top", cut = "tank", sleeveLength = -1f, fitEase = 0.14f, necklineDepth = 0.25f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "shirts",
            label = "Shirts",
            category = CatalogueCategory.TOPS,
            baseItemIds = listOf("shirt", "striped_oxford", "linen_camp_shirt"),
            cuts = listOf(
                GarmentCutDef("shrt_classic", "Button-down", "Tailored everyday collar", "shirt"),
                GarmentCutDef("shrt_oxford", "Relaxed Oxford", "Crisp woven striped cut", "striped_oxford", fitEase = 0.06f),
                GarmentCutDef("shrt_oversized", "Oversized shirt", "Loose effortless layering", "shirt", fitEase = 0.24f, hemLength = 0.10f),
                GarmentCutDef("shrt_camp", "Camp collar", "Short-sleeve resort collar", "linen_camp_shirt", sleeveLength = -0.45f, necklineDepth = 0.45f),
                GarmentCutDef("shrt_cropped", "Cropped shirt", "Boxy waist-length woven", "shirt", hemLength = -0.22f, menEnabled = false)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "hoodies",
            label = "Hoodies",
            category = CatalogueCategory.TOPS,
            baseItemIds = listOf("hoodie", "cropped_hoodie", "colorblock_hoodie"),
            cuts = listOf(
                GarmentCutDef("hd_classic", "Pullover hoodie", "Classic fleece drape", "hoodie"),
                GarmentCutDef("hd_oversized", "Oversized boxy", "Heavyweight street silhouette", "hoodie", fitEase = 0.26f, hemLength = 0.08f),
                GarmentCutDef("hd_crop", "Cropped hoodie", "Waist-skimming cut", "cropped_hoodie", cut = "crop", hemLength = -0.25f, menEnabled = false),
                GarmentCutDef("hd_colorblock", "Colorblock", "Two-panel contrast fleece", "colorblock_hoodie", fitEase = 0.10f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "sweaters",
            label = "Sweaters & Knits",
            category = CatalogueCategory.TOPS,
            baseItemIds = listOf("crew_sweater"),
            cuts = listOf(
                GarmentCutDef("sw_crew", "Crewneck knit", "Ribbed timeless jumper", "crew_sweater", fitEase = 0.10f),
                GarmentCutDef("sw_oversized", "Relaxed knit", "Dropped slouchy fit", "crew_sweater", fitEase = 0.24f, hemLength = 0.08f),
                GarmentCutDef("sw_cropped", "Cropped knit", "Short waist-length knit", "crew_sweater", hemLength = -0.22f, menEnabled = false),
                GarmentCutDef("sw_slim", "Fine gauge slim", "Close tailored layering knit", "crew_sweater", fitEase = 0f)
            ),
            washes = CLASSIC_FABRICS
        ),

        // === DRESSES (Women's) ===
        GarmentTypeDef(
            id = "mini_dresses",
            label = "Mini Dresses",
            category = CatalogueCategory.DRESSES,
            baseItemIds = listOf("cocktail_dress", "satin_slip_dress"),
            cuts = listOf(
                GarmentCutDef("dr_cocktail", "Cocktail mini", "Fitted sculpted party hem", "cocktail_dress", cut = "crop", hemLength = -0.20f, necklineDepth = 0.45f),
                GarmentCutDef("dr_slip_mini", "Satin slip mini", "Bias-cut evening shimmer", "satin_slip_dress", cut = "tank", sleeveLength = -1f, hemLength = -0.20f, necklineDepth = 0.68f, hemFlare = 0.16f),
                GarmentCutDef("dr_aline_mini", "Flared skater", "Soft flared A-line hem", "cocktail_dress", cut = "crop", hemLength = -0.22f, hemFlare = 0.34f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = false,
            womenEnabled = true
        ),
        GarmentTypeDef(
            id = "midi_dresses",
            label = "Midi Dresses",
            category = CatalogueCategory.DRESSES,
            baseItemIds = listOf("colorblock_midi", "wrap_dress"),
            cuts = listOf(
                GarmentCutDef("dr_wrap", "Wrap midi", "V-neck waist-defining drape", "wrap_dress", cut = "vneck", necklineDepth = 0.72f),
                GarmentCutDef("dr_colorblock", "Colorblock midi", "Two-tone editorial silhouette", "colorblock_midi", cut = "scoop", necklineDepth = 0.55f),
                GarmentCutDef("dr_flared_midi", "Pleated midi", "Wide sweeping skirt hem", "wrap_dress", cut = "vneck", necklineDepth = 0.55f, hemFlare = 0.36f, pleatAmt = 0.6f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = false,
            womenEnabled = true
        ),
        GarmentTypeDef(
            id = "maxi_dresses",
            label = "Maxi & Resort",
            category = CatalogueCategory.DRESSES,
            baseItemIds = listOf("dress", "sundress"),
            cuts = listOf(
                GarmentCutDef("dr_evening", "Evening gown", "Long sweeping occasion skirt", "dress", hemLength = 0.18f, hemFlare = 0.28f),
                GarmentCutDef("dr_sundress", "Striped sundress", "Sleeveless holiday drape", "sundress", cut = "tank", sleeveLength = -1f, necklineDepth = 0.40f, hemFlare = 0.22f),
                GarmentCutDef("dr_column", "Column maxi", "Minimal straight floor hem", "dress", hemLength = 0.20f, hemFlare = -0.06f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = false,
            womenEnabled = true
        ),

        // === SUITS & FORMAL (Men's) ===
        GarmentTypeDef(
            id = "blazers",
            label = "Blazers",
            category = CatalogueCategory.SUITS_FORMAL,
            baseItemIds = listOf("evening_blazer"),
            cuts = listOf(
                GarmentCutDef("bz_slim", "Slim evening", "Sharp tailored lapel", "evening_blazer", fitEase = 0.0f),
                GarmentCutDef("bz_relaxed", "Relaxed drape", "Modern double-breasted volume", "evening_blazer", fitEase = 0.16f, hemLength = 0.06f),
                GarmentCutDef("bz_cropped", "Cropped tailored", "Short architectural blazer", "evening_blazer", hemLength = -0.18f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = true,
            womenEnabled = false
        ),
        GarmentTypeDef(
            id = "suit_trousers",
            label = "Suit Trousers",
            category = CatalogueCategory.SUITS_FORMAL,
            baseItemIds = listOf("tailored_trousers"),
            cuts = listOf(
                GarmentCutDef("st_slim", "Slim flat-front", "Clean sharp taper", "tailored_trousers", thighScale = -0.05f, kneeScale = -0.06f, ankleScale = -0.10f),
                GarmentCutDef("st_pleated", "Wide pleated", "Classic sartorial drape", "tailored_trousers", thighScale = 0.14f, kneeScale = 0.14f, ankleScale = 0.12f, pleatAmt = 0.90f),
                GarmentCutDef("st_cropped", "Cropped ankle", "Modern no-break hem", "tailored_trousers", hemLength = -0.10f, ankleScale = -0.08f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = true,
            womenEnabled = false
        ),

        // === CO-ORDS (Women's) ===
        GarmentTypeDef(
            id = "coord_sets",
            label = "Matching Sets",
            category = CatalogueCategory.COORDS,
            baseItemIds = listOf("satin_camisole", "pleated_midi", "mini_skirt", "crop_tee"),
            cuts = listOf(
                GarmentCutDef("co_satin_cami", "Satin cami top", "Bias cut matching top", "satin_camisole", cut = "tank", sleeveLength = -1f, hemLength = -0.18f, necklineDepth = 0.62f),
                GarmentCutDef("co_midi_skirt", "Matching midi", "Fluid coordinated skirt", "pleated_midi", hemFlare = 0.26f),
                GarmentCutDef("co_mini_skirt", "Matching mini", "Short coordinated skirt", "mini_skirt", hemLength = -0.28f),
                GarmentCutDef("co_crop_top", "Boxy crop top", "Structured set top", "crop_tee", hemLength = -0.24f)
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = false,
            womenEnabled = true
        ),

        // === OUTERWEAR ===
        GarmentTypeDef(
            id = "jackets",
            label = "Jackets",
            category = CatalogueCategory.OUTERWEAR,
            baseItemIds = listOf("jacket", "cropped_jacket", "bomber_jacket", "denim_jacket", "evening_blazer"),
            cuts = listOf(
                GarmentCutDef("jk_classic", "Classic jacket", "Structured everyday layer", "jacket"),
                GarmentCutDef("jk_cropped", "Cropped moto", "Waist-high sharp cut", "cropped_jacket", hemLength = -0.22f),
                GarmentCutDef("jk_bomber", "Bomber", "Rounded voluminous blouson", "bomber_jacket", fitEase = 0.16f),
                GarmentCutDef("jk_denim", "Denim trucker", "Boxy heritage jean jacket", "denim_jacket", fitEase = 0.08f),
                GarmentCutDef("jk_oversized", "Oversized shacket", "Heavy layering drape", "jacket", fitEase = 0.24f, hemLength = 0.10f),
                GarmentCutDef("jk_blazer", "Tailored blazer", "Smart lapel jacket", "evening_blazer", fitEase = 0.02f)
            ),
            washes = DENIM_WASHES.take(4) + CLASSIC_FABRICS.take(4)
        ),
        GarmentTypeDef(
            id = "coats",
            label = "Coats & Trench",
            category = CatalogueCategory.OUTERWEAR,
            baseItemIds = listOf("trenchcoat", "duster_coat", "camel_overcoat"),
            cuts = listOf(
                GarmentCutDef("ct_trench", "Classic trench", "Belted mid-calf coat", "trenchcoat"),
                GarmentCutDef("ct_duster", "Oversized duster", "Long flowing silhouette", "duster_coat", fitEase = 0.16f, hemLength = 0.08f),
                GarmentCutDef("ct_overcoat", "Tailored overcoat", "Structured wool coat", "camel_overcoat", fitEase = 0.08f),
                GarmentCutDef("ct_cropped", "Cropped trench", "Modern hip-length coat", "trenchcoat", hemLength = -0.24f)
            ),
            washes = CLASSIC_FABRICS
        ),

        // === FOOTWEAR ===
        GarmentTypeDef(
            id = "sneakers",
            label = "Sneakers",
            category = CatalogueCategory.FOOTWEAR,
            baseItemIds = listOf("shoes", "high_top_trainers", "canvas_slipons"),
            cuts = listOf(
                GarmentCutDef("sn_low", "Low-top classic", "Clean court trainer", "shoes", supportsFit = false),
                GarmentCutDef("sn_high", "High-top trainer", "Raised collar street sneaker", "high_top_trainers", supportsFit = false),
                GarmentCutDef("sn_slipon", "Canvas slip-on", "Minimal casual shoe", "canvas_slipons", supportsFit = false)
            ),
            washes = CLASSIC_FABRICS,
            supportsFit = false
        ),
        GarmentTypeDef(
            id = "boots",
            label = "Boots",
            category = CatalogueCategory.FOOTWEAR,
            baseItemIds = listOf("boots", "chelsea_boots"),
            cuts = listOf(
                GarmentCutDef("bt_chelsea", "Chelsea boot", "Sleek ankle elastic shaft", "chelsea_boots", supportsFit = false),
                GarmentCutDef("bt_combat", "Lace-up calf", "Mid-calf structured boot", "boots", supportsFit = false)
            ),
            washes = CLASSIC_FABRICS,
            supportsFit = false
        ),

        // === UNDERWEAR ===
        GarmentTypeDef(
            id = "underwear_bottoms",
            label = "Briefs & Intimates",
            category = CatalogueCategory.UNDERWEAR,
            baseItemIds = listOf("briefs", "panties"),
            cuts = listOf(
                GarmentCutDef("uw_briefs", "Short-leg briefs", "Clean contoured fit", "briefs", menEnabled = true, womenEnabled = false),
                GarmentCutDef("uw_panties", "Classic bikini", "Everyday seamless edge", "panties", menEnabled = false, womenEnabled = true)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "bras",
            label = "Bras & Bralettes",
            category = CatalogueCategory.UNDERWEAR,
            baseItemIds = listOf("bra", "sports_bra"),
            cuts = listOf(
                GarmentCutDef("br_classic", "Strapless bra", "Minimal sculpted support", "bra"),
                GarmentCutDef("br_sports", "Sports bra", "High-hold athletic band", "sports_bra")
            ),
            washes = CLASSIC_FABRICS,
            menEnabled = false,
            womenEnabled = true
        ),

        // === SLEEP & LOUNGE ===
        GarmentTypeDef(
            id = "lounge_tops",
            label = "Lounge Tops",
            category = CatalogueCategory.SLEEP_LOUNGE,
            baseItemIds = listOf("oversized_tee", "hoodie", "crew_sweater"),
            cuts = listOf(
                GarmentCutDef("lg_tee", "Relaxed sleep tee", "Soft wide jersey tee", "oversized_tee", fitEase = 0.24f),
                GarmentCutDef("lg_hoodie", "Fleece hoodie", "Cozy everyday pullover", "hoodie", fitEase = 0.20f),
                GarmentCutDef("lg_knit", "Soft knit", "Easy weekend sweater", "crew_sweater", fitEase = 0.18f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "lounge_bottoms",
            label = "Lounge Bottoms",
            category = CatalogueCategory.SLEEP_LOUNGE,
            baseItemIds = listOf("shorts", "cargo_pants"),
            cuts = listOf(
                GarmentCutDef("lg_shorts", "Relaxed shorts", "Easy lounge hem", "shorts", thighScale = 0.14f),
                GarmentCutDef("lg_joggers", "Soft joggers", "Tapered cuff lounge pant", "cargo_pants", thighScale = 0.12f, ankleScale = -0.14f)
            ),
            washes = CLASSIC_FABRICS
        ),

        // === ACTIVEWEAR ===
        GarmentTypeDef(
            id = "training_tops",
            label = "Training Tops",
            category = CatalogueCategory.ACTIVEWEAR,
            baseItemIds = listOf("tank_top", "ribbed_crop_tank", "raglan_tee"),
            cuts = listOf(
                GarmentCutDef("ac_tank", "Performance tank", "Sleeveless airflow cut", "tank_top", cut = "tank", sleeveLength = -1f),
                GarmentCutDef("ac_crop", "Crop studio top", "Close-fitting gym crop", "ribbed_crop_tank", cut = "crop", sleeveLength = -1f, hemLength = -0.24f, menEnabled = false),
                GarmentCutDef("ac_raglan", "Warmup raglan", "Breathable long sleeve", "raglan_tee", cut = "long_sleeve")
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "training_bottoms",
            label = "Training Bottoms",
            category = CatalogueCategory.ACTIVEWEAR,
            baseItemIds = listOf("athletic_shorts", "cargo_pants"),
            cuts = listOf(
                GarmentCutDef("ac_short", "Runner shorts", "Light split hem short", "athletic_shorts", hemLength = -0.22f),
                GarmentCutDef("ac_jogger", "Track jogger", "Tapered training pant", "cargo_pants", thighScale = 0.04f, ankleScale = -0.15f)
            ),
            washes = CLASSIC_FABRICS
        ),

        // === SWIMWEAR ===
        GarmentTypeDef(
            id = "swim_shorts",
            label = "Swim Shorts",
            category = CatalogueCategory.SWIMWEAR,
            baseItemIds = listOf("board_shorts", "athletic_shorts"),
            cuts = listOf(
                GarmentCutDef("swm_board", "Board shorts", "Classic surf mid-length", "board_shorts"),
                GarmentCutDef("swm_short", "Riviera swim trunk", "Tailored shorter thigh cut", "athletic_shorts", hemLength = -0.18f)
            ),
            washes = CLASSIC_FABRICS
        ),
        GarmentTypeDef(
            id = "swim_tops",
            label = "Beachwear & Cover-ups",
            category = CatalogueCategory.SWIMWEAR,
            baseItemIds = listOf("linen_camp_shirt", "sarong_skirt", "sundress"),
            cuts = listOf(
                GarmentCutDef("swm_camp", "Linen beach shirt", "Relaxed open collar", "linen_camp_shirt", sleeveLength = -0.45f, necklineDepth = 0.45f),
                GarmentCutDef("swm_sarong", "Tie sarong wrap", "Resort waist wrap", "sarong_skirt", menEnabled = false),
                GarmentCutDef("swm_sundress", "Beach cover dress", "Airy sleeveless drape", "sundress", cut = "tank", sleeveLength = -1f, menEnabled = false)
            ),
            washes = CLASSIC_FABRICS
        )
    )

    fun typesFor(collection: CollectionGender, category: CatalogueCategory): List<GarmentTypeDef> {
        val isWomen = collection == CollectionGender.WOMEN
        return TYPES.filter { t ->
            t.category == category && (if (isWomen) t.womenEnabled else t.menEnabled)
        }
    }

    fun cutsFor(type: GarmentTypeDef, collection: CollectionGender): List<GarmentCutDef> {
        val isWomen = collection == CollectionGender.WOMEN
        return type.cuts.filter { if (isWomen) it.womenEnabled else it.menEnabled }
    }

    fun typeById(id: String): GarmentTypeDef? = TYPES.firstOrNull { it.id == id }

    fun typeForItem(itemId: String): GarmentTypeDef? =
        TYPES.firstOrNull { itemId in it.baseItemIds }

    fun cutById(cutId: String): GarmentCutDef? {
        for (t in TYPES) {
            val found = t.cuts.firstOrNull { it.id == cutId }
            if (found != null) return found
        }
        return null
    }
}
