package com.example.core.character

import com.example.core.simulation.GarmentPhysicsSpec
import kotlinx.serialization.Serializable

/**
 * Shared fashion taxonomy powering separate Men's and Women's Build My Look catalogues
 * over a single reusable 3D garment asset library.
 */
@Serializable
enum class CollectionGender(val id: String, val labelKey: String) {
    MEN("men", "col_men"),
    WOMEN("women", "col_women");

    fun toAvatarSex(): String = if (this == WOMEN) "female" else "male"

    companion object {
        fun fromId(id: String?): CollectionGender =
            if (id.equals("women", ignoreCase = true) || id.equals("female", ignoreCase = true)) WOMEN else MEN

        fun fromSex(sex: String?): CollectionGender =
            if (sex.equals("female", ignoreCase = true)) WOMEN else MEN
    }
}

/**
 * Mandatory shared fit adjustment applied on top of a garment's original cut.
 * Normal is ALWAYS the default when a garment is first added to an outfit.
 */
@Serializable
enum class GarmentFitMode(
    val id: String,
    val labelKey: String,
    val easeDelta: Float,
    val hemFlareDelta: Float = 0f
) {
    TIGHT("tight", "fit_tight", easeDelta = -0.14f, hemFlareDelta = -0.06f),
    NORMAL("normal", "fit_normal", easeDelta = 0.0f, hemFlareDelta = 0.0f),
    LOOSE("loose", "fit_loose", easeDelta = 0.24f, hemFlareDelta = 0.08f);

    companion object {
        val DEFAULT: GarmentFitMode = NORMAL

        fun fromId(id: String?): GarmentFitMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NORMAL
    }
}

@Serializable
enum class GarmentStyleFamily(val id: String, val label: String) {
    CASUAL("casual", "Casual"),
    HOT("hot", "Hot"),
    SMART_CASUAL("smart_casual", "Smart Casual"),
    STREETWEAR("streetwear", "Streetwear"),
    FORMAL("formal", "Formal"),
    BUSINESS("business", "Business"),
    LUXURY("luxury", "Luxury"),
    OLD_MONEY("old_money", "Old Money"),
    MINIMALIST("minimalist", "Minimalist"),
    SPORTY("sporty", "Sporty"),
    ATHLEISURE("athleisure", "Athleisure"),
    VINTAGE("vintage", "Vintage"),
    RETRO("retro", "Retro"),
    Y2K("y2k", "Y2K"),
    EDGY("edgy", "Edgy"),
    ROMANTIC("romantic", "Romantic"),
    BOHEMIAN("bohemian", "Bohemian"),
    PREPPY("preppy", "Preppy"),
    GLAM("glam", "Glam"),
    ELEGANT("elegant", "Elegant"),
    CHIC("chic", "Chic"),
    RESORT("resort", "Resort Wear"),
    COASTAL("coastal", "Coastal"),
    WORKWEAR("workwear", "Workwear"),
    UTILITY("utility", "Utility"),
    CLASSIC("classic", "Classic"),
    CONTEMPORARY("contemporary", "Contemporary")
}

@Serializable
enum class FashionOccasion(val id: String, val label: String) {
    EVERYDAY("everyday", "Everyday"),
    WORK("work", "Work"),
    OFFICE("office", "Office"),
    DATE_NIGHT("date_night", "Date Night"),
    BRUNCH("brunch", "Brunch"),
    PARTY("party", "Party"),
    NIGHTLIFE("nightlife", "Nightlife"),
    CLUBBING("clubbing", "Clubbing"),
    CONCERT("concert", "Concert"),
    FESTIVAL("festival", "Festival"),
    WEDDING_GUEST("wedding_guest", "Wedding Guest"),
    FORMAL_EVENT("formal_event", "Formal Event"),
    TRAVEL("travel", "Travel"),
    BEACH("beach", "Beach"),
    HOLIDAY("holiday", "Holiday"),
    GYM("gym", "Gym"),
    OUTDOOR("outdoor", "Outdoor")
}

@Serializable
enum class FashionSeason(val id: String, val label: String) {
    ALL("all_season", "All-season"),
    SPRING("spring", "Spring"),
    SUMMER("summer", "Summer"),
    AUTUMN("autumn", "Autumn"),
    WINTER("winter", "Winter")
}

@Serializable
enum class FabricMaterial(val id: String, val label: String, val physicsPreset: String) {
    COTTON("cotton", "Cotton", "cotton_jersey"),
    DENIM("denim", "Denim", "denim"),
    LINEN("linen", "Linen", "linen"),
    WOOL("wool", "Wool", "wool_coat"),
    LEATHER("leather", "Leather", "leather"),
    SATIN("satin", "Satin", "satin"),
    SILK("silk", "Silk", "silk_chiffon"),
    CHIFFON("chiffon", "Chiffon", "silk_chiffon"),
    VELVET("velvet", "Velvet", "wool_coat"),
    KNIT("knit", "Knit", "wool_coat"),
    CORDUROY("corduroy", "Corduroy", "denim"),
    FLEECE("fleece", "Fleece", "wool_coat"),
    MESH("mesh", "Mesh", "silk_chiffon");

    fun toPhysicsSpec(existing: GarmentPhysicsSpec = GarmentPhysicsSpec()): GarmentPhysicsSpec =
        existing.copy(fabricPreset = physicsPreset)

    companion object {
        fun fromId(id: String?): FabricMaterial? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

enum class CatalogueCategory(val id: String, val labelKey: String) {
    FEATURED("featured", "cat_featured"),
    TOPS("tops", "cat_tops"),
    BOTTOMS("bottoms", "cat_bottoms"),
    DRESSES("dresses", "cat_dresses"),
    SUITS_FORMAL("suits", "cat_suits"),
    COORDS("coords", "cat_coords"),
    ONE_PIECE("one_piece", "cat_one_piece"),
    OUTERWEAR("outerwear", "cat_outerwear"),
    FOOTWEAR("footwear", "cat_footwear"),
    UNDERWEAR("underwear", "cat_underwear"),
    SLEEP_LOUNGE("lounge", "cat_lounge"),
    ACTIVEWEAR("activewear", "cat_activewear"),
    SWIMWEAR("swimwear", "cat_swimwear"),
    ACCESSORIES("accessories", "cat_accessories"),
    HAIRSTYLES("hairstyles", "cat_hairstyles");

    companion object {
        val MEN_ORDER: List<CatalogueCategory> = listOf(
            FEATURED,
            TOPS,
            BOTTOMS,
            SUITS_FORMAL,
            OUTERWEAR,
            FOOTWEAR,
            UNDERWEAR,
            SLEEP_LOUNGE,
            ACTIVEWEAR,
            SWIMWEAR,
            ACCESSORIES,
            HAIRSTYLES
        )

        val WOMEN_ORDER: List<CatalogueCategory> = listOf(
            FEATURED,
            TOPS,
            BOTTOMS,
            DRESSES,
            COORDS,
            OUTERWEAR,
            FOOTWEAR,
            UNDERWEAR,
            SLEEP_LOUNGE,
            ACTIVEWEAR,
            SWIMWEAR,
            ACCESSORIES,
            HAIRSTYLES
        )

        fun forCollection(collection: CollectionGender): List<CatalogueCategory> =
            if (collection == CollectionGender.WOMEN) WOMEN_ORDER else MEN_ORDER
    }
}

data class GarmentMetadata(
    val id: String,
    val subtype: String,
    val originalCut: String,
    val lengthLabel: String? = null,
    val necklineLabel: String? = null,
    val sleeveLabel: String? = null,
    val waistLabel: String? = null,
    val legLabel: String? = null,
    val defaultMaterial: FabricMaterial = FabricMaterial.COTTON,
    val supportedMaterials: List<FabricMaterial> = listOf(
        FabricMaterial.COTTON,
        FabricMaterial.LINEN,
        FabricMaterial.SATIN,
        FabricMaterial.DENIM,
        FabricMaterial.LEATHER,
        FabricMaterial.WOOL
    ),
    val styles: Set<GarmentStyleFamily> = setOf(GarmentStyleFamily.CASUAL),
    val occasions: Set<FashionOccasion> = setOf(FashionOccasion.EVERYDAY),
    val seasons: Set<FashionSeason> = setOf(FashionSeason.ALL),
    val colorFamily: String = "Neutral",
    val supportsFit: Boolean = true,
    val menCategories: Set<CatalogueCategory> = emptySet(),
    val womenCategories: Set<CatalogueCategory> = emptySet(),
    val isFeatured: Boolean = false,
    val isNewArrival: Boolean = false
)

data class OutfitTemplate(
    val id: String,
    val name: String,
    val styleFamily: GarmentStyleFamily,
    val occasion: FashionOccasion,
    val season: FashionSeason,
    val accentHex: String,
    val menItems: List<String>,
    val womenItems: List<String>,
    val fitModes: Map<String, GarmentFitMode> = emptyMap(),
    val colors: Map<String, ClothingColors> = emptyMap(),
    val styles: Map<String, GarmentStyleSpec> = emptyMap(),
    val physics: Map<String, GarmentPhysicsSpec> = emptyMap()
) {
    fun itemsFor(collection: CollectionGender): List<String> =
        if (collection == CollectionGender.WOMEN) womenItems else menItems
}

object FashionTaxonomy {

    /** Computes effective GarmentStyleSpec separating original cut from user Tight/Normal/Loose fit. */
    fun applyFitMode(
        baseStyle: GarmentStyleSpec,
        fitMode: GarmentFitMode,
        supportsFit: Boolean
    ): GarmentStyleSpec {
        if (!supportsFit) return baseStyle.copy(fitMode = "normal")
        return when (fitMode) {
            GarmentFitMode.TIGHT -> baseStyle.copy(
                fitMode = GarmentFitMode.TIGHT.id,
                fitEase = (baseStyle.fitEase + fitMode.easeDelta).coerceIn(-0.22f, 0.50f),
                hemFlare = if (baseStyle.hemFlare > 0.14f) baseStyle.hemFlare * 0.70f else 0f
            )
            GarmentFitMode.NORMAL -> baseStyle.copy(
                fitMode = GarmentFitMode.NORMAL.id,
                fitEase = baseStyle.fitEase,
                hemFlare = baseStyle.hemFlare
            )
            GarmentFitMode.LOOSE -> {
                val adjustedEase = (baseStyle.fitEase + fitMode.easeDelta).coerceIn(0f, 0.50f)
                val adjustedFlare = if (baseStyle.hemFlare != 0f || fitMode == GarmentFitMode.LOOSE) {
                    (baseStyle.hemFlare + fitMode.hemFlareDelta).coerceIn(-0.15f, 0.55f)
                } else {
                    0f
                }
                baseStyle.copy(
                    fitMode = GarmentFitMode.LOOSE.id,
                    fitEase = adjustedEase,
                    hemFlare = adjustedFlare
                )
            }
        }
    }

    fun metadataFor(item: ClothingItem): GarmentMetadata {
        return REGISTRY[item.id] ?: fallbackMetadata(item)
    }

    fun supportsFit(item: ClothingItem): Boolean = metadataFor(item).supportsFit

    fun filterCatalog(
        items: List<ClothingItem>,
        collection: CollectionGender,
        category: CatalogueCategory,
        searchQuery: String = "",
        styleFilter: GarmentStyleFamily? = null,
        occasionFilter: FashionOccasion? = null,
        seasonFilter: FashionSeason? = null,
        materialFilter: FabricMaterial? = null,
        onlyFitAdjustable: Boolean = false,
        savedIds: Set<String>? = null
    ): List<ClothingItem> {
        if (category == CatalogueCategory.FEATURED || category == CatalogueCategory.HAIRSTYLES) {
            return emptyList()
        }
        val q = searchQuery.trim().lowercase()
        val targetSex = collection.toAvatarSex()
        return items.filter { item ->
            val meta = metadataFor(item)
            if (savedIds != null && item.id !in savedIds) return@filter false
            // Collection & compatibility mapping
            val cats = if (collection == CollectionGender.WOMEN) meta.womenCategories else meta.menCategories
            if (category !in cats) return@filter false
            if (item.sex != null && item.sex != targetSex) return@filter false
            if (styleFilter != null && styleFilter !in meta.styles) return@filter false
            if (occasionFilter != null && occasionFilter !in meta.occasions) return@filter false
            if (seasonFilter != null && seasonFilter != FashionSeason.ALL &&
                seasonFilter !in meta.seasons && FashionSeason.ALL !in meta.seasons
            ) return@filter false
            if (materialFilter != null && materialFilter != meta.defaultMaterial &&
                materialFilter !in meta.supportedMaterials
            ) return@filter false
            if (onlyFitAdjustable && !meta.supportsFit) return@filter false
            if (q.isNotEmpty()) {
                val enName = item.label["en"].orEmpty().lowercase()
                val daName = item.label["da"].orEmpty().lowercase()
                val matches = enName.contains(q) ||
                    daName.contains(q) ||
                    meta.subtype.lowercase().contains(q) ||
                    meta.originalCut.lowercase().contains(q) ||
                    meta.defaultMaterial.label.lowercase().contains(q) ||
                    meta.styles.any { it.label.lowercase().contains(q) } ||
                    meta.occasions.any { it.label.lowercase().contains(q) }
                if (!matches) return@filter false
            }
            true
        }
    }

    fun featuredGarments(items: List<ClothingItem>, collection: CollectionGender): List<ClothingItem> {
        val targetSex = collection.toAvatarSex()
        return items.filter { item ->
            val meta = metadataFor(item)
            meta.isFeatured && (item.sex == null || item.sex == targetSex)
        }
    }

    fun newArrivalGarments(items: List<ClothingItem>, collection: CollectionGender): List<ClothingItem> {
        val targetSex = collection.toAvatarSex()
        return items.filter { item ->
            val meta = metadataFor(item)
            meta.isNewArrival && (item.sex == null || item.sex == targetSex)
        }
    }

    /** Recommends outfits scored by style family, occasion, and season relevance. */
    fun recommendTemplates(
        collection: CollectionGender,
        styleFilter: GarmentStyleFamily? = null,
        occasionFilter: FashionOccasion? = null,
        seasonFilter: FashionSeason? = null
    ): List<OutfitTemplate> {
        return OUTFIT_TEMPLATES
            .map { tpl ->
                var score = 0
                if (styleFilter != null && tpl.styleFamily == styleFilter) score += 5
                if (occasionFilter != null && tpl.occasion == occasionFilter) score += 5
                if (seasonFilter != null && (tpl.season == seasonFilter || tpl.season == FashionSeason.ALL)) score += 2
                // Keep Casual & Hot easy to discover first when unfiltered
                if (styleFilter == null && occasionFilter == null) {
                    if (tpl.styleFamily == GarmentStyleFamily.CASUAL || tpl.styleFamily == GarmentStyleFamily.HOT) {
                        score += 2
                    }
                }
                tpl to score
            }
            .filter { (tpl, score) ->
                (styleFilter == null || tpl.styleFamily == styleFilter) &&
                    (occasionFilter == null || tpl.occasion == occasionFilter) &&
                    (seasonFilter == null || seasonFilter == FashionSeason.ALL ||
                        tpl.season == seasonFilter || tpl.season == FashionSeason.ALL) &&
                    score >= 0
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun fallbackMetadata(item: ClothingItem): GarmentMetadata {
        val cat = when (item.slot) {
            "top" -> CatalogueCategory.TOPS
            "bottom" -> CatalogueCategory.BOTTOMS
            "outerwear" -> CatalogueCategory.OUTERWEAR
            "shoes" -> CatalogueCategory.FOOTWEAR
            else -> CatalogueCategory.UNDERWEAR
        }
        val canFit = item.slot in setOf("top", "bottom", "outerwear")
        return GarmentMetadata(
            id = item.id,
            subtype = item.slot.replaceFirstChar { it.uppercase() },
            originalCut = item.style?.cut?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "Regular",
            defaultMaterial = FabricMaterial.COTTON,
            supportsFit = canFit,
            menCategories = if (item.sex != "female") setOf(cat) else emptySet(),
            womenCategories = if (item.sex != "male") setOf(cat) else emptySet()
        )
    }

    val OUTFIT_TEMPLATES: List<OutfitTemplate> = listOf(
        OutfitTemplate(
            id = "everyday_casual",
            name = "Everyday Casual",
            styleFamily = GarmentStyleFamily.CASUAL,
            occasion = FashionOccasion.EVERYDAY,
            season = FashionSeason.ALL,
            accentHex = "#94A3B8",
            menItems = listOf("tshirt", "jeans", "shoes"),
            womenItems = listOf("tshirt", "jeans", "canvas_slipons"),
            colors = mapOf(
                "tshirt" to ClothingColors("#F2F3F7", "#232732"),
                "jeans" to ClothingColors("#2E435E", "#1F2D40"),
                "shoes" to ClothingColors("#1E2028", "#E8EAF0"),
                "canvas_slipons" to ClothingColors("#EAE6DF", "#2E3340")
            ),
            physics = mapOf("jeans" to GarmentPhysicsSpec(fabricPreset = "denim"))
        ),
        OutfitTemplate(
            id = "hot_statement",
            name = "Hot Looks",
            styleFamily = GarmentStyleFamily.HOT,
            occasion = FashionOccasion.NIGHTLIFE,
            season = FashionSeason.SUMMER,
            accentHex = "#E29578",
            menItems = listOf("vneck_tee", "evening_blazer", "leather_trousers", "chelsea_boots"),
            womenItems = listOf("satin_slip_dress", "chelsea_boots"),
            fitModes = mapOf(
                "vneck_tee" to GarmentFitMode.TIGHT,
                "satin_slip_dress" to GarmentFitMode.TIGHT,
                "leather_trousers" to GarmentFitMode.TIGHT
            ),
            colors = mapOf(
                "vneck_tee" to ClothingColors("#111318", "#C8A98A"),
                "evening_blazer" to ClothingColors("#14161D", "#D6C5B3"),
                "leather_trousers" to ClothingColors("#111216", "#2C2E38"),
                "satin_slip_dress" to ClothingColors("#1C1118", "#E29578"),
                "chelsea_boots" to ClothingColors("#121318", "#2B2D36")
            ),
            physics = mapOf(
                "satin_slip_dress" to GarmentPhysicsSpec(fabricPreset = "satin"),
                "leather_trousers" to GarmentPhysicsSpec(fabricPreset = "leather")
            )
        ),
        OutfitTemplate(
            id = "smart_casual",
            name = "Smart Casual",
            styleFamily = GarmentStyleFamily.SMART_CASUAL,
            occasion = FashionOccasion.BRUNCH,
            season = FashionSeason.SPRING,
            accentHex = "#B8A58E",
            menItems = listOf("polo_tee", "slim_chinos", "shoes"),
            womenItems = listOf("cap_sleeve_tee", "pleated_midi", "shoes"),
            colors = mapOf(
                "polo_tee" to ClothingColors("#EAE6DF", "#263142"),
                "slim_chinos" to ClothingColors("#B5A287", "#7F6D54"),
                "cap_sleeve_tee" to ClothingColors("#F2ECE6", "#8B7565"),
                "pleated_midi" to ClothingColors("#564C49", "#EAE6DF"),
                "shoes" to ClothingColors("#4A3426", "#E6DFD3")
            ),
            physics = mapOf("pleated_midi" to GarmentPhysicsSpec(fabricPreset = "satin"))
        ),
        OutfitTemplate(
            id = "streetwear",
            name = "Streetwear",
            styleFamily = GarmentStyleFamily.STREETWEAR,
            occasion = FashionOccasion.CONCERT,
            season = FashionSeason.AUTUMN,
            accentHex = "#9CA3AF",
            menItems = listOf("oversized_tee", "bomber_jacket", "cargo_pants", "high_top_trainers"),
            womenItems = listOf("crop_tee", "bomber_jacket", "cargo_pants", "high_top_trainers"),
            fitModes = mapOf(
                "oversized_tee" to GarmentFitMode.LOOSE,
                "cargo_pants" to GarmentFitMode.LOOSE
            ),
            colors = mapOf(
                "oversized_tee" to ClothingColors("#171920", "#D1D5DB"),
                "crop_tee" to ClothingColors("#ECEEF2", "#181B22"),
                "bomber_jacket" to ClothingColors("#1F242D", "#D7D2C8"),
                "cargo_pants" to ClothingColors("#3A4035", "#242820"),
                "high_top_trainers" to ClothingColors("#E6E8EE", "#22252E")
            ),
            physics = mapOf(
                "bomber_jacket" to GarmentPhysicsSpec(fabricPreset = "leather"),
                "cargo_pants" to GarmentPhysicsSpec(fabricPreset = "linen")
            )
        ),
        OutfitTemplate(
            id = "formal",
            name = "Formal",
            styleFamily = GarmentStyleFamily.FORMAL,
            occasion = FashionOccasion.FORMAL_EVENT,
            season = FashionSeason.ALL,
            accentHex = "#CBD5E1",
            menItems = listOf("shirt", "evening_blazer", "tailored_trousers", "chelsea_boots"),
            womenItems = listOf("cocktail_dress", "chelsea_boots"),
            colors = mapOf(
                "shirt" to ClothingColors("#F2F3F6", "#D4D7DF"),
                "evening_blazer" to ClothingColors("#13151B", "#2D323E"),
                "tailored_trousers" to ClothingColors("#13151B", "#2D323E"),
                "cocktail_dress" to ClothingColors("#151821", "#C8C3B8"),
                "chelsea_boots" to ClothingColors("#111216", "#2B2E38")
            ),
            physics = mapOf(
                "cocktail_dress" to GarmentPhysicsSpec(fabricPreset = "satin"),
                "evening_blazer" to GarmentPhysicsSpec(fabricPreset = "wool_coat")
            )
        ),
        OutfitTemplate(
            id = "date_night",
            name = "Date Night",
            styleFamily = GarmentStyleFamily.ELEGANT,
            occasion = FashionOccasion.DATE_NIGHT,
            season = FashionSeason.AUTUMN,
            accentHex = "#D4A373",
            menItems = listOf("striped_oxford", "tailored_trousers", "chelsea_boots"),
            womenItems = listOf("wrap_dress", "chelsea_boots"),
            colors = mapOf(
                "striped_oxford" to ClothingColors("#1D1F27", "#C8B39A"),
                "tailored_trousers" to ClothingColors("#16181F", "#3A3E4B"),
                "wrap_dress" to ClothingColors("#261B22", "#D4A373"),
                "chelsea_boots" to ClothingColors("#181617", "#3A2C23")
            ),
            physics = mapOf("wrap_dress" to GarmentPhysicsSpec(fabricPreset = "silk_chiffon"))
        ),
        OutfitTemplate(
            id = "party",
            name = "Party",
            styleFamily = GarmentStyleFamily.GLAM,
            occasion = FashionOccasion.PARTY,
            season = FashionSeason.ALL,
            accentHex = "#C4A484",
            menItems = listOf("shirt", "leather_trousers", "chelsea_boots"),
            womenItems = listOf("satin_camisole", "mini_skirt", "cropped_jacket", "chelsea_boots"),
            colors = mapOf(
                "shirt" to ClothingColors("#1B1D26", "#D6C5B3"),
                "satin_camisole" to ClothingColors("#282126", "#E2C4A8"),
                "mini_skirt" to ClothingColors("#121318", "#2B2D36"),
                "cropped_jacket" to ClothingColors("#16171E", "#C4A484"),
                "leather_trousers" to ClothingColors("#111216", "#2B2D36"),
                "chelsea_boots" to ClothingColors("#111216", "#2B2D36")
            ),
            physics = mapOf(
                "mini_skirt" to GarmentPhysicsSpec(fabricPreset = "leather"),
                "satin_camisole" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        ),
        OutfitTemplate(
            id = "nightlife",
            name = "Nightlife",
            styleFamily = GarmentStyleFamily.EDGY,
            occasion = FashionOccasion.CLUBBING,
            season = FashionSeason.ALL,
            accentHex = "#A1A1AA",
            menItems = listOf("tshirt", "cropped_jacket", "leather_trousers", "high_top_trainers"),
            womenItems = listOf("ribbed_crop_tank", "leather_trousers", "cropped_jacket", "high_top_trainers"),
            colors = mapOf(
                "tshirt" to ClothingColors("#14151A", "#52525B"),
                "ribbed_crop_tank" to ClothingColors("#14151A", "#D4D4D8"),
                "cropped_jacket" to ClothingColors("#111216", "#3F3F46"),
                "leather_trousers" to ClothingColors("#101114", "#27272A"),
                "high_top_trainers" to ClothingColors("#181920", "#E4E4E7")
            ),
            physics = mapOf(
                "cropped_jacket" to GarmentPhysicsSpec(fabricPreset = "leather"),
                "leather_trousers" to GarmentPhysicsSpec(fabricPreset = "leather")
            )
        ),
        OutfitTemplate(
            id = "office",
            name = "Office",
            styleFamily = GarmentStyleFamily.BUSINESS,
            occasion = FashionOccasion.OFFICE,
            season = FashionSeason.ALL,
            accentHex = "#64748B",
            menItems = listOf("striped_oxford", "tailored_trousers", "shoes"),
            womenItems = listOf("shirt", "evening_blazer", "tailored_trousers", "shoes"),
            colors = mapOf(
                "striped_oxford" to ClothingColors("#EEF1F6", "#2B3C55"),
                "shirt" to ClothingColors("#F2F3F7", "#CBD5E1"),
                "evening_blazer" to ClothingColors("#1F2430", "#384152"),
                "tailored_trousers" to ClothingColors("#222630", "#3A4050"),
                "shoes" to ClothingColors("#1B1D24", "#2E323D")
            ),
            physics = mapOf("evening_blazer" to GarmentPhysicsSpec(fabricPreset = "wool_coat"))
        ),
        OutfitTemplate(
            id = "holiday",
            name = "Holiday",
            styleFamily = GarmentStyleFamily.RESORT,
            occasion = FashionOccasion.HOLIDAY,
            season = FashionSeason.SUMMER,
            accentHex = "#7DD3C0",
            menItems = listOf("linen_camp_shirt", "board_shorts", "canvas_slipons"),
            womenItems = listOf("sundress", "canvas_slipons"),
            colors = mapOf(
                "linen_camp_shirt" to ClothingColors("#F4EFE6", "#7B8C82"),
                "board_shorts" to ClothingColors("#2E5358", "#E6DFD3"),
                "sundress" to ClothingColors("#F3ECE2", "#C98D73"),
                "canvas_slipons" to ClothingColors("#EFECE5", "#B3A189")
            ),
            physics = mapOf(
                "linen_camp_shirt" to GarmentPhysicsSpec(fabricPreset = "linen"),
                "sundress" to GarmentPhysicsSpec(fabricPreset = "silk_chiffon")
            )
        ),
        OutfitTemplate(
            id = "sporty",
            name = "Sporty",
            styleFamily = GarmentStyleFamily.ATHLEISURE,
            occasion = FashionOccasion.GYM,
            season = FashionSeason.ALL,
            accentHex = "#93C5FD",
            menItems = listOf("tank_top", "athletic_shorts", "high_top_trainers"),
            womenItems = listOf("sports_bra", "athletic_shorts", "high_top_trainers"),
            colors = mapOf(
                "tank_top" to ClothingColors("#1C1F27", "#D1D5DB"),
                "sports_bra" to ClothingColors("#1C1F27", "#9CA3AF"),
                "athletic_shorts" to ClothingColors("#171920", "#6B7280"),
                "high_top_trainers" to ClothingColors("#E5E7EB", "#1F2937")
            ),
            physics = mapOf("athletic_shorts" to GarmentPhysicsSpec(fabricPreset = "cotton_jersey"))
        ),
        OutfitTemplate(
            id = "minimalist",
            name = "Minimalist",
            styleFamily = GarmentStyleFamily.MINIMALIST,
            occasion = FashionOccasion.EVERYDAY,
            season = FashionSeason.AUTUMN,
            accentHex = "#D6D3D1",
            menItems = listOf("crew_sweater", "tailored_trousers", "shoes"),
            womenItems = listOf("scoop_tee", "camel_overcoat", "tailored_trousers", "chelsea_boots"),
            colors = mapOf(
                "crew_sweater" to ClothingColors("#3A3835", "#D6D3D1"),
                "scoop_tee" to ClothingColors("#EFECE6", "#B8B2A6"),
                "camel_overcoat" to ClothingColors("#A58A6E", "#4A3A2B"),
                "tailored_trousers" to ClothingColors("#1A1A1D", "#333338"),
                "shoes" to ClothingColors("#18181B", "#27272A"),
                "chelsea_boots" to ClothingColors("#1C1917", "#3A332E")
            ),
            physics = mapOf(
                "camel_overcoat" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "crew_sweater" to GarmentPhysicsSpec(fabricPreset = "wool_coat")
            )
        ),
        OutfitTemplate(
            id = "luxury",
            name = "Luxury",
            styleFamily = GarmentStyleFamily.LUXURY,
            occasion = FashionOccasion.FORMAL_EVENT,
            season = FashionSeason.WINTER,
            accentHex = "#D8C3A5",
            menItems = listOf("crew_sweater", "camel_overcoat", "tailored_trousers", "chelsea_boots"),
            womenItems = listOf("colorblock_midi", "camel_overcoat", "chelsea_boots"),
            colors = mapOf(
                "crew_sweater" to ClothingColors("#222024", "#D8C3A5"),
                "camel_overcoat" to ClothingColors("#8C6F51", "#3D2F22"),
                "colorblock_midi" to ClothingColors("#1D1B22", "#D8C3A5"),
                "tailored_trousers" to ClothingColors("#18181B", "#D8C3A5"),
                "chelsea_boots" to ClothingColors("#141312", "#3A3128")
            ),
            physics = mapOf(
                "camel_overcoat" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "colorblock_midi" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        )
    )

    private val ALL_TOPS = setOf(CatalogueCategory.TOPS)
    private val BOTH_GENDERS_TOPS = setOf(CatalogueCategory.TOPS)

    private val REGISTRY: Map<String, GarmentMetadata> = mapOf(
        // UNDERWEAR & INTIMATES
        "briefs" to GarmentMetadata(
            id = "briefs", subtype = "Briefs", originalCut = "Fitted",
            waistLabel = "Mid-rise", defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.MESH),
            styles = setOf(GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.EVERYDAY),
            colorFamily = "Black", supportsFit = false,
            menCategories = setOf(CatalogueCategory.UNDERWEAR, CatalogueCategory.SWIMWEAR)
        ),
        "panties" to GarmentMetadata(
            id = "panties", subtype = "Briefs", originalCut = "Fitted",
            waistLabel = "Mid-rise", defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.SATIN, FabricMaterial.MESH),
            styles = setOf(GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.ROMANTIC),
            occasions = setOf(FashionOccasion.EVERYDAY),
            colorFamily = "Black", supportsFit = false,
            womenCategories = setOf(CatalogueCategory.UNDERWEAR)
        ),
        "bra" to GarmentMetadata(
            id = "bra", subtype = "Strapless Bra", originalCut = "Fitted",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.SATIN),
            styles = setOf(GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.EVERYDAY),
            colorFamily = "Black", supportsFit = false,
            womenCategories = setOf(CatalogueCategory.UNDERWEAR)
        ),
        "sports_bra" to GarmentMetadata(
            id = "sports_bra", subtype = "Sports Bra", originalCut = "Compression",
            necklineLabel = "Scoop neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.MESH),
            styles = setOf(GarmentStyleFamily.SPORTY, GarmentStyleFamily.ATHLEISURE, GarmentStyleFamily.HOT),
            occasions = setOf(FashionOccasion.GYM, FashionOccasion.OUTDOOR, FashionOccasion.BEACH),
            seasons = setOf(FashionSeason.ALL, FashionSeason.SUMMER),
            colorFamily = "Neutral", supportsFit = true,
            womenCategories = setOf(CatalogueCategory.ACTIVEWEAR, CatalogueCategory.UNDERWEAR, CatalogueCategory.SWIMWEAR),
            isFeatured = true
        ),

        // TOPS
        "tshirt" to GarmentMetadata(
            id = "tshirt", subtype = "Basic T-shirt", originalCut = "Regular",
            lengthLabel = "Regular", necklineLabel = "Crew neck", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.TRAVEL, FashionOccasion.BRUNCH),
            colorFamily = "White", menCategories = BOTH_GENDERS_TOPS, womenCategories = BOTH_GENDERS_TOPS,
            isFeatured = true
        ),
        "crop_tee" to GarmentMetadata(
            id = "crop_tee", subtype = "Cropped T-shirt", originalCut = "Fitted",
            lengthLabel = "Cropped", necklineLabel = "Crew neck", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.HOT, GarmentStyleFamily.Y2K, GarmentStyleFamily.STREETWEAR),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.PARTY, FashionOccasion.FESTIVAL),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "White", menCategories = ALL_TOPS,
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.COORDS, CatalogueCategory.ACTIVEWEAR),
            isFeatured = true
        ),
        "vneck_tee" to GarmentMetadata(
            id = "vneck_tee", subtype = "V-neck T-shirt", originalCut = "Slim",
            lengthLabel = "Regular", necklineLabel = "V-neck", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.HOT, GarmentStyleFamily.MINIMALIST),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.DATE_NIGHT, FashionOccasion.BRUNCH),
            colorFamily = "Black", menCategories = ALL_TOPS, womenCategories = ALL_TOPS
        ),
        "scoop_tee" to GarmentMetadata(
            id = "scoop_tee", subtype = "Scoop-neck T-shirt", originalCut = "Regular",
            lengthLabel = "Regular", necklineLabel = "Scoop neck", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CHIC, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.BRUNCH, FashionOccasion.WORK),
            colorFamily = "Beige", menCategories = ALL_TOPS, womenCategories = ALL_TOPS
        ),
        "raglan_tee" to GarmentMetadata(
            id = "raglan_tee", subtype = "Raglan T-shirt", originalCut = "Regular",
            lengthLabel = "Regular", necklineLabel = "Crew neck", sleeveLabel = "Raglan sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.SPORTY, GarmentStyleFamily.RETRO),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.OUTDOOR, FashionOccasion.TRAVEL),
            colorFamily = "Neutral", menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR)
        ),
        "longsleeve_tee" to GarmentMetadata(
            id = "longsleeve_tee", subtype = "Long-sleeve T-shirt", originalCut = "Regular",
            lengthLabel = "Regular", necklineLabel = "Crew neck", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.MINIMALIST),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.TRAVEL, FashionOccasion.WORK),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Neutral",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SLEEP_LOUNGE),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SLEEP_LOUNGE)
        ),
        "oversized_tee" to GarmentMetadata(
            id = "oversized_tee", subtype = "Oversized T-shirt", originalCut = "Oversized",
            lengthLabel = "Long", necklineLabel = "Crew neck", sleeveLabel = "Drop shoulder",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.CASUAL, GarmentStyleFamily.CONTEMPORARY),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.CONCERT, FashionOccasion.FESTIVAL, FashionOccasion.TRAVEL),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SLEEP_LOUNGE),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SLEEP_LOUNGE),
            isFeatured = true, isNewArrival = true
        ),
        "cap_sleeve_tee" to GarmentMetadata(
            id = "cap_sleeve_tee", subtype = "Fitted Cap-sleeve Tee", originalCut = "Fitted",
            lengthLabel = "Regular", necklineLabel = "Crew neck", sleeveLabel = "Cap sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CHIC, GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.MINIMALIST),
            occasions = setOf(FashionOccasion.BRUNCH, FashionOccasion.OFFICE, FashionOccasion.EVERYDAY),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Cream", womenCategories = ALL_TOPS, menCategories = ALL_TOPS
        ),
        "tank_top" to GarmentMetadata(
            id = "tank_top", subtype = "Basic Tank", originalCut = "Slim",
            lengthLabel = "Regular", necklineLabel = "Scoop neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.SPORTY, GarmentStyleFamily.RESORT, GarmentStyleFamily.HOT),
            occasions = setOf(FashionOccasion.GYM, FashionOccasion.BEACH, FashionOccasion.HOLIDAY, FashionOccasion.EVERYDAY),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "White",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR, CatalogueCategory.SWIMWEAR),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR)
        ),
        "ribbed_crop_tank" to GarmentMetadata(
            id = "ribbed_crop_tank", subtype = "Ribbed Crop Tank", originalCut = "Fitted",
            lengthLabel = "Cropped", necklineLabel = "Scoop neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.KNIT,
            styles = setOf(GarmentStyleFamily.HOT, GarmentStyleFamily.Y2K, GarmentStyleFamily.CASUAL, GarmentStyleFamily.ATHLEISURE),
            occasions = setOf(FashionOccasion.FESTIVAL, FashionOccasion.BEACH, FashionOccasion.PARTY, FashionOccasion.GYM),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Cream",
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR, CatalogueCategory.SWIMWEAR),
            isNewArrival = true
        ),
        "satin_camisole" to GarmentMetadata(
            id = "satin_camisole", subtype = "Satin Camisole", originalCut = "Draped",
            lengthLabel = "Cropped", necklineLabel = "Scoop neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.SATIN,
            styles = setOf(GarmentStyleFamily.HOT, GarmentStyleFamily.GLAM, GarmentStyleFamily.ELEGANT, GarmentStyleFamily.ROMANTIC),
            occasions = setOf(FashionOccasion.NIGHTLIFE, FashionOccasion.DATE_NIGHT, FashionOccasion.PARTY),
            seasons = setOf(FashionSeason.ALL, FashionSeason.SUMMER),
            colorFamily = "Pink",
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SLEEP_LOUNGE, CatalogueCategory.COORDS),
            isFeatured = true, isNewArrival = true
        ),
        "polo_tee" to GarmentMetadata(
            id = "polo_tee", subtype = "Classic Polo", originalCut = "Regular",
            lengthLabel = "Regular", necklineLabel = "Collar", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.PREPPY, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.BRUNCH, FashionOccasion.OFFICE, FashionOccasion.HOLIDAY),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Navy",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SUITS_FORMAL),
            womenCategories = ALL_TOPS,
            isFeatured = true
        ),
        "linen_camp_shirt" to GarmentMetadata(
            id = "linen_camp_shirt", subtype = "Cuban-collar Linen Shirt", originalCut = "Relaxed",
            lengthLabel = "Regular", necklineLabel = "Collar", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.LINEN,
            styles = setOf(GarmentStyleFamily.RESORT, GarmentStyleFamily.COASTAL, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.SMART_CASUAL),
            occasions = setOf(FashionOccasion.BEACH, FashionOccasion.HOLIDAY, FashionOccasion.BRUNCH, FashionOccasion.DATE_NIGHT),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Cream",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SWIMWEAR),
            womenCategories = ALL_TOPS,
            isFeatured = true, isNewArrival = true
        ),
        "shirt" to GarmentMetadata(
            id = "shirt", subtype = "Formal Dress Shirt", originalCut = "Tailored",
            lengthLabel = "Regular", necklineLabel = "Collar", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.LINEN, FabricMaterial.SATIN, FabricMaterial.SILK),
            styles = setOf(GarmentStyleFamily.FORMAL, GarmentStyleFamily.BUSINESS, GarmentStyleFamily.CLASSIC, GarmentStyleFamily.OLD_MONEY),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.WORK, FashionOccasion.FORMAL_EVENT, FashionOccasion.WEDDING_GUEST),
            colorFamily = "White",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SUITS_FORMAL),
            womenCategories = ALL_TOPS,
            isFeatured = true
        ),
        "striped_oxford" to GarmentMetadata(
            id = "striped_oxford", subtype = "Striped Oxford Shirt", originalCut = "Tailored",
            lengthLabel = "Regular", necklineLabel = "Collar", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.BUSINESS, GarmentStyleFamily.PREPPY, GarmentStyleFamily.OLD_MONEY),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.BRUNCH, FashionOccasion.DATE_NIGHT),
            colorFamily = "Blue",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SUITS_FORMAL),
            womenCategories = ALL_TOPS,
            isNewArrival = true
        ),
        "crew_sweater" to GarmentMetadata(
            id = "crew_sweater", subtype = "Crewneck Sweater", originalCut = "Regular",
            lengthLabel = "Regular", necklineLabel = "Crew neck", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.WOOL,
            supportedMaterials = listOf(FabricMaterial.WOOL, FabricMaterial.KNIT, FabricMaterial.COTTON),
            styles = setOf(GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.BRUNCH, FashionOccasion.EVERYDAY, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Brown",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.SLEEP_LOUNGE),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.COORDS),
            isFeatured = true
        ),
        "hoodie" to GarmentMetadata(
            id = "hoodie", subtype = "Pullover Hoodie", originalCut = "Relaxed",
            lengthLabel = "Regular", necklineLabel = "Hood", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.FLEECE,
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.CASUAL, GarmentStyleFamily.ATHLEISURE),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.TRAVEL, FashionOccasion.GYM),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Grey",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR, CatalogueCategory.SLEEP_LOUNGE),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR, CatalogueCategory.SLEEP_LOUNGE)
        ),
        "cropped_hoodie" to GarmentMetadata(
            id = "cropped_hoodie", subtype = "Cropped Hoodie", originalCut = "Boxy",
            lengthLabel = "Cropped", necklineLabel = "Hood", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.FLEECE,
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.ATHLEISURE, GarmentStyleFamily.Y2K),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.GYM, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.SPRING),
            colorFamily = "Neutral",
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR),
            menCategories = setOf(CatalogueCategory.TOPS)
        ),
        "colorblock_hoodie" to GarmentMetadata(
            id = "colorblock_hoodie", subtype = "Graphic / Colorblock Hoodie", originalCut = "Oversized",
            lengthLabel = "Regular", necklineLabel = "Hood", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.FLEECE,
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.RETRO, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.CONCERT, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Navy",
            menCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR),
            womenCategories = setOf(CatalogueCategory.TOPS, CatalogueCategory.ACTIVEWEAR),
            isNewArrival = true
        ),

        // BOTTOMS
        "jeans" to GarmentMetadata(
            id = "jeans", subtype = "Straight-leg Jeans", originalCut = "Straight",
            lengthLabel = "Long", waistLabel = "Mid-rise", legLabel = "Straight",
            defaultMaterial = FabricMaterial.DENIM,
            supportedMaterials = listOf(FabricMaterial.DENIM, FabricMaterial.COTTON, FabricMaterial.CORDUROY),
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.CLASSIC, GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.WORKWEAR),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.BRUNCH, FashionOccasion.TRAVEL),
            colorFamily = "Blue",
            menCategories = setOf(CatalogueCategory.BOTTOMS),
            womenCategories = setOf(CatalogueCategory.BOTTOMS),
            isFeatured = true
        ),
        "slim_chinos" to GarmentMetadata(
            id = "slim_chinos", subtype = "Chinos", originalCut = "Slim",
            lengthLabel = "Long", waistLabel = "Mid-rise", legLabel = "Tapered",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.LINEN, FabricMaterial.CORDUROY),
            styles = setOf(GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.PREPPY, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.BUSINESS),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.BRUNCH, FashionOccasion.DATE_NIGHT),
            colorFamily = "Beige",
            menCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.SUITS_FORMAL),
            womenCategories = setOf(CatalogueCategory.BOTTOMS)
        ),
        "cargo_pants" to GarmentMetadata(
            id = "cargo_pants", subtype = "Cargo Trousers", originalCut = "Relaxed",
            lengthLabel = "Long", waistLabel = "Mid-rise", legLabel = "Wide-leg",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.DENIM, FabricMaterial.LINEN),
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.UTILITY, GarmentStyleFamily.WORKWEAR, GarmentStyleFamily.EDGY),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.CONCERT, FashionOccasion.FESTIVAL, FashionOccasion.OUTDOOR),
            colorFamily = "Olive",
            menCategories = setOf(CatalogueCategory.BOTTOMS),
            womenCategories = setOf(CatalogueCategory.BOTTOMS),
            isFeatured = true, isNewArrival = true
        ),
        "tailored_trousers" to GarmentMetadata(
            id = "tailored_trousers", subtype = "Tailored Trousers", originalCut = "Tailored",
            lengthLabel = "Long", waistLabel = "High-rise", legLabel = "Straight",
            defaultMaterial = FabricMaterial.WOOL,
            supportedMaterials = listOf(FabricMaterial.WOOL, FabricMaterial.LINEN, FabricMaterial.COTTON, FabricMaterial.SATIN),
            styles = setOf(GarmentStyleFamily.FORMAL, GarmentStyleFamily.BUSINESS, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.LUXURY),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.FORMAL_EVENT, FashionOccasion.WEDDING_GUEST, FashionOccasion.DATE_NIGHT),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.SUITS_FORMAL),
            womenCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.COORDS),
            isFeatured = true
        ),
        "leather_trousers" to GarmentMetadata(
            id = "leather_trousers", subtype = "Leather Trousers", originalCut = "Slim",
            lengthLabel = "Long", waistLabel = "High-rise", legLabel = "Straight",
            defaultMaterial = FabricMaterial.LEATHER,
            styles = setOf(GarmentStyleFamily.HOT, GarmentStyleFamily.EDGY, GarmentStyleFamily.LUXURY, GarmentStyleFamily.CONTEMPORARY),
            occasions = setOf(FashionOccasion.NIGHTLIFE, FashionOccasion.CLUBBING, FashionOccasion.PARTY, FashionOccasion.CONCERT),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER, FashionSeason.ALL),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.BOTTOMS),
            womenCategories = setOf(CatalogueCategory.BOTTOMS),
            isFeatured = true, isNewArrival = true
        ),
        "shorts" to GarmentMetadata(
            id = "shorts", subtype = "Chino Shorts", originalCut = "Regular",
            lengthLabel = "Short", waistLabel = "Mid-rise",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.DENIM, FabricMaterial.LINEN),
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.RESORT, GarmentStyleFamily.COASTAL),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.HOLIDAY, FashionOccasion.BEACH),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Beige",
            menCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.SLEEP_LOUNGE),
            womenCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.SLEEP_LOUNGE)
        ),
        "athletic_shorts" to GarmentMetadata(
            id = "athletic_shorts", subtype = "Training Shorts", originalCut = "Relaxed",
            lengthLabel = "Short", waistLabel = "Elastic waist",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.SPORTY, GarmentStyleFamily.ATHLEISURE, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.GYM, FashionOccasion.OUTDOOR, FashionOccasion.EVERYDAY),
            seasons = setOf(FashionSeason.ALL, FashionSeason.SUMMER),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.ACTIVEWEAR, CatalogueCategory.SLEEP_LOUNGE),
            womenCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.ACTIVEWEAR, CatalogueCategory.SLEEP_LOUNGE)
        ),
        "board_shorts" to GarmentMetadata(
            id = "board_shorts", subtype = "Board Shorts", originalCut = "Relaxed",
            lengthLabel = "Short", waistLabel = "Drawstring waist",
            defaultMaterial = FabricMaterial.LINEN,
            styles = setOf(GarmentStyleFamily.RESORT, GarmentStyleFamily.COASTAL, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.BEACH, FashionOccasion.HOLIDAY),
            seasons = setOf(FashionSeason.SUMMER),
            colorFamily = "Blue",
            menCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.SWIMWEAR),
            womenCategories = setOf(CatalogueCategory.SWIMWEAR),
            isNewArrival = true
        ),
        "skirt" to GarmentMetadata(
            id = "skirt", subtype = "A-line Skirt", originalCut = "A-line",
            lengthLabel = "Midi", waistLabel = "Natural waist",
            defaultMaterial = FabricMaterial.COTTON,
            supportedMaterials = listOf(FabricMaterial.COTTON, FabricMaterial.DENIM, FabricMaterial.SATIN, FabricMaterial.LINEN),
            styles = setOf(GarmentStyleFamily.CLASSIC, GarmentStyleFamily.CHIC, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.BRUNCH, FashionOccasion.OFFICE),
            colorFamily = "Neutral", womenCategories = setOf(CatalogueCategory.BOTTOMS)
        ),
        "mini_skirt" to GarmentMetadata(
            id = "mini_skirt", subtype = "Mini Skirt", originalCut = "Fitted",
            lengthLabel = "Short", waistLabel = "High-rise",
            defaultMaterial = FabricMaterial.DENIM,
            supportedMaterials = listOf(FabricMaterial.DENIM, FabricMaterial.LEATHER, FabricMaterial.SATIN),
            styles = setOf(GarmentStyleFamily.HOT, GarmentStyleFamily.Y2K, GarmentStyleFamily.EDGY, GarmentStyleFamily.GLAM),
            occasions = setOf(FashionOccasion.PARTY, FashionOccasion.NIGHTLIFE, FashionOccasion.CLUBBING, FashionOccasion.FESTIVAL),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER, FashionSeason.ALL),
            colorFamily = "Black",
            womenCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.COORDS),
            isFeatured = true
        ),
        "pleated_midi" to GarmentMetadata(
            id = "pleated_midi", subtype = "Pleated Midi Skirt", originalCut = "A-line",
            lengthLabel = "Midi", waistLabel = "High-rise",
            defaultMaterial = FabricMaterial.SATIN,
            styles = setOf(GarmentStyleFamily.ELEGANT, GarmentStyleFamily.CHIC, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.ROMANTIC),
            occasions = setOf(FashionOccasion.BRUNCH, FashionOccasion.OFFICE, FashionOccasion.DATE_NIGHT, FashionOccasion.WEDDING_GUEST),
            colorFamily = "Brown",
            womenCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.COORDS),
            isFeatured = true
        ),
        "sarong_skirt" to GarmentMetadata(
            id = "sarong_skirt", subtype = "Sarong Wrap Skirt", originalCut = "Draped",
            lengthLabel = "Midi", waistLabel = "Adjustable waist",
            defaultMaterial = FabricMaterial.CHIFFON,
            styles = setOf(GarmentStyleFamily.RESORT, GarmentStyleFamily.COASTAL, GarmentStyleFamily.BOHEMIAN, GarmentStyleFamily.HOT),
            occasions = setOf(FashionOccasion.BEACH, FashionOccasion.HOLIDAY, FashionOccasion.FESTIVAL),
            seasons = setOf(FashionSeason.SUMMER),
            colorFamily = "Red",
            womenCategories = setOf(CatalogueCategory.BOTTOMS, CatalogueCategory.SWIMWEAR),
            isNewArrival = true
        ),

        // DRESSES
        "dress" to GarmentMetadata(
            id = "dress", subtype = "Formal Maxi Dress", originalCut = "A-line",
            lengthLabel = "Maxi", necklineLabel = "Scoop neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.SATIN,
            styles = setOf(GarmentStyleFamily.FORMAL, GarmentStyleFamily.ELEGANT, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.FORMAL_EVENT, FashionOccasion.WEDDING_GUEST, FashionOccasion.DATE_NIGHT),
            colorFamily = "Black", womenCategories = setOf(CatalogueCategory.DRESSES)
        ),
        "sundress" to GarmentMetadata(
            id = "sundress", subtype = "Sundress", originalCut = "Fit-and-flare",
            lengthLabel = "Midi", necklineLabel = "Square neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.CHIFFON,
            supportedMaterials = listOf(FabricMaterial.CHIFFON, FabricMaterial.LINEN, FabricMaterial.COTTON),
            styles = setOf(GarmentStyleFamily.RESORT, GarmentStyleFamily.BOHEMIAN, GarmentStyleFamily.ROMANTIC, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.BEACH, FashionOccasion.HOLIDAY, FashionOccasion.BRUNCH),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Beige", womenCategories = setOf(CatalogueCategory.DRESSES, CatalogueCategory.SWIMWEAR),
            isFeatured = true
        ),
        "cocktail_dress" to GarmentMetadata(
            id = "cocktail_dress", subtype = "Cocktail Dress", originalCut = "Fitted",
            lengthLabel = "Short", necklineLabel = "V-neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.SATIN,
            styles = setOf(GarmentStyleFamily.GLAM, GarmentStyleFamily.FORMAL, GarmentStyleFamily.HOT, GarmentStyleFamily.ELEGANT),
            occasions = setOf(FashionOccasion.PARTY, FashionOccasion.NIGHTLIFE, FashionOccasion.FORMAL_EVENT, FashionOccasion.DATE_NIGHT),
            colorFamily = "Green", womenCategories = setOf(CatalogueCategory.DRESSES),
            isFeatured = true
        ),
        "wrap_dress" to GarmentMetadata(
            id = "wrap_dress", subtype = "Wrap Dress", originalCut = "Draped",
            lengthLabel = "Maxi", necklineLabel = "V-neck", sleeveLabel = "Short sleeve",
            defaultMaterial = FabricMaterial.SILK,
            styles = setOf(GarmentStyleFamily.ELEGANT, GarmentStyleFamily.ROMANTIC, GarmentStyleFamily.CHIC),
            occasions = setOf(FashionOccasion.DATE_NIGHT, FashionOccasion.WEDDING_GUEST, FashionOccasion.BRUNCH),
            colorFamily = "Purple", womenCategories = setOf(CatalogueCategory.DRESSES),
            isNewArrival = true
        ),
        "colorblock_midi" to GarmentMetadata(
            id = "colorblock_midi", subtype = "Midi Column Dress", originalCut = "Structured",
            lengthLabel = "Midi", necklineLabel = "Crew neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.SATIN,
            styles = setOf(GarmentStyleFamily.LUXURY, GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CONTEMPORARY),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.FORMAL_EVENT, FashionOccasion.PARTY),
            colorFamily = "Neutral", womenCategories = setOf(CatalogueCategory.DRESSES)
        ),
        "satin_slip_dress" to GarmentMetadata(
            id = "satin_slip_dress", subtype = "Satin Slip Dress", originalCut = "Draped",
            lengthLabel = "Short", necklineLabel = "Scoop neck", sleeveLabel = "Sleeveless",
            defaultMaterial = FabricMaterial.SATIN,
            styles = setOf(GarmentStyleFamily.HOT, GarmentStyleFamily.GLAM, GarmentStyleFamily.LUXURY, GarmentStyleFamily.MINIMALIST),
            occasions = setOf(FashionOccasion.NIGHTLIFE, FashionOccasion.CLUBBING, FashionOccasion.DATE_NIGHT, FashionOccasion.PARTY),
            colorFamily = "Black", womenCategories = setOf(CatalogueCategory.DRESSES, CatalogueCategory.SLEEP_LOUNGE),
            isFeatured = true, isNewArrival = true
        ),

        // OUTERWEAR
        "jacket" to GarmentMetadata(
            id = "jacket", subtype = "Tailored Jacket", originalCut = "Structured",
            lengthLabel = "Regular", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.WOOL,
            styles = setOf(GarmentStyleFamily.CLASSIC, GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.CONTEMPORARY),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.WORK, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.SPRING),
            colorFamily = "Black", menCategories = setOf(CatalogueCategory.OUTERWEAR), womenCategories = setOf(CatalogueCategory.OUTERWEAR)
        ),
        "cropped_jacket" to GarmentMetadata(
            id = "cropped_jacket", subtype = "Cropped Leather Jacket", originalCut = "Cropped",
            lengthLabel = "Cropped", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.LEATHER,
            styles = setOf(GarmentStyleFamily.EDGY, GarmentStyleFamily.HOT, GarmentStyleFamily.STREETWEAR),
            occasions = setOf(FashionOccasion.NIGHTLIFE, FashionOccasion.CONCERT, FashionOccasion.PARTY),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.SPRING, FashionSeason.ALL),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.OUTERWEAR),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR),
            isNewArrival = true
        ),
        "bomber_jacket" to GarmentMetadata(
            id = "bomber_jacket", subtype = "Bomber Jacket", originalCut = "Boxy",
            lengthLabel = "Cropped", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.LEATHER,
            supportedMaterials = listOf(FabricMaterial.LEATHER, FabricMaterial.COTTON, FabricMaterial.SATIN),
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.CASUAL, GarmentStyleFamily.RETRO),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.CONCERT, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.SPRING),
            colorFamily = "Navy",
            menCategories = setOf(CatalogueCategory.OUTERWEAR),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR),
            isFeatured = true
        ),
        "denim_jacket" to GarmentMetadata(
            id = "denim_jacket", subtype = "Denim Jacket", originalCut = "Regular",
            lengthLabel = "Regular", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.DENIM,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.VINTAGE, GarmentStyleFamily.WORKWEAR),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.FESTIVAL, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.AUTUMN),
            colorFamily = "Blue",
            menCategories = setOf(CatalogueCategory.OUTERWEAR),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR)
        ),
        "evening_blazer" to GarmentMetadata(
            id = "evening_blazer", subtype = "Single-breasted Blazer", originalCut = "Tailored",
            lengthLabel = "Regular", necklineLabel = "Collar", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.WOOL,
            supportedMaterials = listOf(FabricMaterial.WOOL, FabricMaterial.SATIN, FabricMaterial.VELVET, FabricMaterial.LINEN),
            styles = setOf(GarmentStyleFamily.FORMAL, GarmentStyleFamily.BUSINESS, GarmentStyleFamily.LUXURY, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.HOT),
            occasions = setOf(FashionOccasion.FORMAL_EVENT, FashionOccasion.OFFICE, FashionOccasion.NIGHTLIFE, FashionOccasion.DATE_NIGHT),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.OUTERWEAR, CatalogueCategory.SUITS_FORMAL),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR, CatalogueCategory.COORDS),
            isFeatured = true, isNewArrival = true
        ),
        "trenchcoat" to GarmentMetadata(
            id = "trenchcoat", subtype = "Trench Coat", originalCut = "Relaxed",
            lengthLabel = "Long", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.COTTON,
            styles = setOf(GarmentStyleFamily.CLASSIC, GarmentStyleFamily.CHIC, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.MINIMALIST),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.TRAVEL, FashionOccasion.OUTDOOR),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.SPRING),
            colorFamily = "Beige",
            menCategories = setOf(CatalogueCategory.OUTERWEAR),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR)
        ),
        "duster_coat" to GarmentMetadata(
            id = "duster_coat", subtype = "Long Coat", originalCut = "Draped",
            lengthLabel = "Extra-long", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.WOOL,
            styles = setOf(GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CONTEMPORARY, GarmentStyleFamily.ELEGANT),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.DATE_NIGHT, FashionOccasion.TRAVEL),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Grey",
            menCategories = setOf(CatalogueCategory.OUTERWEAR),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR)
        ),
        "camel_overcoat" to GarmentMetadata(
            id = "camel_overcoat", subtype = "Wool Overcoat", originalCut = "Tailored",
            lengthLabel = "Long", sleeveLabel = "Long sleeve",
            defaultMaterial = FabricMaterial.WOOL,
            styles = setOf(GarmentStyleFamily.LUXURY, GarmentStyleFamily.OLD_MONEY, GarmentStyleFamily.CLASSIC, GarmentStyleFamily.BUSINESS),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.FORMAL_EVENT, FashionOccasion.DATE_NIGHT),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Brown",
            menCategories = setOf(CatalogueCategory.OUTERWEAR, CatalogueCategory.SUITS_FORMAL),
            womenCategories = setOf(CatalogueCategory.OUTERWEAR),
            isFeatured = true
        ),

        // FOOTWEAR (rigid assets: fit adjustment honestly disabled)
        "shoes" to GarmentMetadata(
            id = "shoes", subtype = "Low-top Sneakers", originalCut = "Regular",
            defaultMaterial = FabricMaterial.LEATHER, supportsFit = false,
            styles = setOf(GarmentStyleFamily.CASUAL, GarmentStyleFamily.MINIMALIST, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.TRAVEL, FashionOccasion.BRUNCH),
            colorFamily = "White",
            menCategories = setOf(CatalogueCategory.FOOTWEAR),
            womenCategories = setOf(CatalogueCategory.FOOTWEAR)
        ),
        "high_top_trainers" to GarmentMetadata(
            id = "high_top_trainers", subtype = "High-top Sneakers", originalCut = "Structured",
            defaultMaterial = FabricMaterial.LEATHER, supportsFit = false,
            styles = setOf(GarmentStyleFamily.STREETWEAR, GarmentStyleFamily.SPORTY, GarmentStyleFamily.ATHLEISURE),
            occasions = setOf(FashionOccasion.EVERYDAY, FashionOccasion.CONCERT, FashionOccasion.GYM),
            colorFamily = "White",
            menCategories = setOf(CatalogueCategory.FOOTWEAR, CatalogueCategory.ACTIVEWEAR),
            womenCategories = setOf(CatalogueCategory.FOOTWEAR, CatalogueCategory.ACTIVEWEAR),
            isFeatured = true
        ),
        "canvas_slipons" to GarmentMetadata(
            id = "canvas_slipons", subtype = "Canvas Loafers / Espadrilles", originalCut = "Regular",
            defaultMaterial = FabricMaterial.LINEN, supportsFit = false,
            styles = setOf(GarmentStyleFamily.RESORT, GarmentStyleFamily.COASTAL, GarmentStyleFamily.CASUAL),
            occasions = setOf(FashionOccasion.BEACH, FashionOccasion.HOLIDAY, FashionOccasion.BRUNCH),
            seasons = setOf(FashionSeason.SPRING, FashionSeason.SUMMER),
            colorFamily = "Cream",
            menCategories = setOf(CatalogueCategory.FOOTWEAR, CatalogueCategory.SWIMWEAR),
            womenCategories = setOf(CatalogueCategory.FOOTWEAR, CatalogueCategory.SWIMWEAR),
            isNewArrival = true
        ),
        "boots" to GarmentMetadata(
            id = "boots", subtype = "Combat Boots", originalCut = "Structured",
            defaultMaterial = FabricMaterial.LEATHER, supportsFit = false,
            styles = setOf(GarmentStyleFamily.EDGY, GarmentStyleFamily.WORKWEAR, GarmentStyleFamily.UTILITY),
            occasions = setOf(FashionOccasion.CONCERT, FashionOccasion.OUTDOOR, FashionOccasion.EVERYDAY),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.FOOTWEAR),
            womenCategories = setOf(CatalogueCategory.FOOTWEAR)
        ),
        "chelsea_boots" to GarmentMetadata(
            id = "chelsea_boots", subtype = "Chelsea Boots", originalCut = "Tailored",
            defaultMaterial = FabricMaterial.LEATHER, supportsFit = false,
            styles = setOf(GarmentStyleFamily.FORMAL, GarmentStyleFamily.SMART_CASUAL, GarmentStyleFamily.LUXURY, GarmentStyleFamily.CLASSIC),
            occasions = setOf(FashionOccasion.OFFICE, FashionOccasion.DATE_NIGHT, FashionOccasion.NIGHTLIFE, FashionOccasion.FORMAL_EVENT),
            seasons = setOf(FashionSeason.AUTUMN, FashionSeason.WINTER, FashionSeason.ALL),
            colorFamily = "Black",
            menCategories = setOf(CatalogueCategory.FOOTWEAR, CatalogueCategory.SUITS_FORMAL),
            womenCategories = setOf(CatalogueCategory.FOOTWEAR),
            isFeatured = true
        )
    )
}
