package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.character.AccessoryCatalog
import com.example.core.character.AccessorySelection
import com.example.core.character.AccessorySlot
import com.example.core.character.CharacterModel
import com.example.core.character.CatalogueCategory
import com.example.core.character.CatalogueHierarchy
import com.example.core.character.ClothingCatalog
import com.example.core.character.ClothingColors
import com.example.core.character.ClothingItem
import com.example.core.character.CollectionGender
import com.example.core.character.ColourHarmony
import com.example.core.character.ColourHarmonyPalette
import com.example.core.character.FabricMaterial
import com.example.core.character.FashionOccasion
import com.example.core.character.FashionSeason
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentCutDef
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentTypeDef
import com.example.core.character.WashVariantDef
import com.example.core.character.GarmentStyleFamily
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.character.HairStyle
import com.example.core.character.HairStyleSpec
import com.example.core.character.OutfitTemplate
import com.example.core.character.TattooSelection
import com.example.core.character.TattooZone
import com.example.core.gltf.ExportOptions
import com.example.core.gltf.GlbPack
import com.example.core.gltf.SettingsCodec
import com.example.core.simulation.ClothGarmentStats
import com.example.core.simulation.ClothInteractionMode
import com.example.core.simulation.GarmentPhysicsSpec
import com.example.data.LocalCharacterStore
import com.example.data.LocalWardrobePrefs
import com.example.data.SavedCharacterMeta
import com.example.data.WardrobePrefsData
import com.example.render.AndroidAssetProvider
import com.example.render.AndroidTextureImageProcessor
import com.example.render.CharacterScene
import com.example.render.StageMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioTab { BODY, FACE, LOOK, CLOTHES, MOTION, EXPORT }

enum class WardrobeCategory(val labelKey: String) {
    OUTFITS("cat_outfits"),
    DRESSES("cat_dresses"),
    TOPS("cat_tops"),
    BOTTOMS("cat_bottoms"),
    OUTERWEAR("cat_outerwear"),
    SHOES("cat_shoes"),
    UNDERWEAR("cat_underwear")
}

enum class LookOccasion(val id: String, val labelKey: String) {
    ALL("all", "flt_all"),
    NIGHTLIFE("nightlife", "flt_nightlife"),
    BEACH("beach", "flt_beach"),
    CASUAL("casual", "flt_casual")
}

data class CuratedLook(
    val id: String,
    val labelKey: String,
    val occasion: LookOccasion,
    val accentHex: String,
    val maleItems: List<String>,
    val femaleItems: List<String>,
    val colors: Map<String, ClothingColors> = emptyMap(),
    val styles: Map<String, GarmentStyleSpec> = emptyMap(),
    val physics: Map<String, GarmentPhysicsSpec> = emptyMap()
) {
    fun itemsForSex(sex: String): List<String> =
        if (sex == "female") femaleItems else maleItems
}

object CuratedWardrobeCatalog {
    val LOOKS: List<CuratedLook> = listOf(
        // NIGHTLIFE GOING-OUT SETS (5)
        CuratedLook(
            id = "velvet_penthouse",
            labelKey = "look_velvet_penthouse",
            occasion = LookOccasion.NIGHTLIFE,
            accentHex = "#8b5cf6",
            maleItems = listOf("vneck_tee", "evening_blazer", "leather_trousers", "chelsea_boots"),
            femaleItems = listOf("satin_slip_dress", "chelsea_boots"),
            colors = mapOf(
                "vneck_tee" to ClothingColors("#14151b", "#8b5cf6"),
                "evening_blazer" to ClothingColors("#161822", "#a78bfa"),
                "leather_trousers" to ClothingColors("#14151b", "#2d313d"),
                "satin_slip_dress" to ClothingColors("#191326", "#c49bff"),
                "chelsea_boots" to ClothingColors("#14151b", "#3e414d")
            ),
            styles = mapOf(
                "vneck_tee" to GarmentStyleSpec(cut = "vneck", necklineDepth = 0.78f, pattern = "solid"),
                "satin_slip_dress" to GarmentStyleSpec(
                    cut = "tank",
                    sleeveLength = -1f,
                    hemLength = -0.14f,
                    necklineDepth = 0.68f,
                    hemFlare = 0.22f,
                    pattern = "ombre",
                    patternScale = 10f
                )
            ),
            physics = mapOf(
                "satin_slip_dress" to GarmentPhysicsSpec(fabricPreset = "satin"),
                "evening_blazer" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "leather_trousers" to GarmentPhysicsSpec(fabricPreset = "leather")
            )
        ),
        CuratedLook(
            id = "cocktail_emerald",
            labelKey = "look_cocktail_emerald",
            occasion = LookOccasion.NIGHTLIFE,
            accentHex = "#10b981",
            maleItems = listOf("shirt", "evening_blazer", "tailored_trousers", "chelsea_boots"),
            femaleItems = listOf("cocktail_dress", "chelsea_boots"),
            colors = mapOf(
                "shirt" to ClothingColors("#14161c", "#10b981"),
                "evening_blazer" to ClothingColors("#12312a", "#d8c39e"),
                "tailored_trousers" to ClothingColors("#181a22", "#385249"),
                "cocktail_dress" to ClothingColors("#0d5c46", "#d8c39e"),
                "chelsea_boots" to ClothingColors("#17181d", "#2e313b")
            ),
            physics = mapOf(
                "cocktail_dress" to GarmentPhysicsSpec(fabricPreset = "satin"),
                "shirt" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        ),
        CuratedLook(
            id = "neon_afterhours",
            labelKey = "look_neon_afterhours",
            occasion = LookOccasion.NIGHTLIFE,
            accentHex = "#ec4899",
            maleItems = listOf("oversized_tee", "cropped_jacket", "leather_trousers", "high_top_trainers"),
            femaleItems = listOf("satin_camisole", "mini_skirt", "cropped_jacket", "high_top_trainers"),
            colors = mapOf(
                "oversized_tee" to ClothingColors("#171422", "#ec4899"),
                "satin_camisole" to ClothingColors("#26142e", "#f472b6"),
                "mini_skirt" to ClothingColors("#14151b", "#ec4899"),
                "cropped_jacket" to ClothingColors("#191a22", "#7c3aed"),
                "leather_trousers" to ClothingColors("#14151b", "#2f2640"),
                "high_top_trainers" to ClothingColors("#16171e", "#ec4899")
            ),
            styles = mapOf(
                "mini_skirt" to GarmentStyleSpec(
                    cut = "crop",
                    hemLength = -0.28f,
                    hemFlare = 0.20f,
                    pattern = "hem_trim",
                    patternScale = 12f
                ),
                "satin_camisole" to GarmentStyleSpec(
                    cut = "tank",
                    sleeveLength = -1f,
                    hemLength = -0.18f,
                    necklineDepth = 0.62f,
                    pattern = "hem_trim",
                    patternScale = 12f
                )
            ),
            physics = mapOf(
                "cropped_jacket" to GarmentPhysicsSpec(fabricPreset = "leather"),
                "mini_skirt" to GarmentPhysicsSpec(fabricPreset = "leather"),
                "satin_camisole" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        ),
        CuratedLook(
            id = "atelier_evening",
            labelKey = "look_atelier_evening",
            occasion = LookOccasion.NIGHTLIFE,
            accentHex = "#d97706",
            maleItems = listOf("striped_oxford", "tailored_trousers", "camel_overcoat", "chelsea_boots"),
            femaleItems = listOf("wrap_dress", "chelsea_boots"),
            colors = mapOf(
                "striped_oxford" to ClothingColors("#1f1c24", "#c7a36f"),
                "tailored_trousers" to ClothingColors("#232028", "#c7a36f"),
                "camel_overcoat" to ClothingColors("#3b2a22", "#c7a36f"),
                "wrap_dress" to ClothingColors("#262230", "#d9a44a"),
                "chelsea_boots" to ClothingColors("#1a1b20", "#5c432c")
            ),
            physics = mapOf(
                "wrap_dress" to GarmentPhysicsSpec(fabricPreset = "silk_chiffon"),
                "camel_overcoat" to GarmentPhysicsSpec(fabricPreset = "wool_coat")
            )
        ),
        CuratedLook(
            id = "club_monochrome",
            labelKey = "look_club_monochrome",
            occasion = LookOccasion.NIGHTLIFE,
            accentHex = "#6366f1",
            maleItems = listOf("polo_tee", "tailored_trousers", "chelsea_boots"),
            femaleItems = listOf("colorblock_midi", "chelsea_boots"),
            colors = mapOf(
                "polo_tee" to ClothingColors("#1a1c26", "#a5b4fc"),
                "tailored_trousers" to ClothingColors("#14151b", "#4f46e5"),
                "colorblock_midi" to ClothingColors("#221a36", "#e8dce6"),
                "chelsea_boots" to ClothingColors("#14151b", "#3e414d")
            ),
            physics = mapOf(
                "colorblock_midi" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        ),

        // BEACH & RESORT GOING-OUT SETS (4)
        CuratedLook(
            id = "sunset_cabana",
            labelKey = "look_sunset_cabana",
            occasion = LookOccasion.BEACH,
            accentHex = "#f59e0b",
            maleItems = listOf("linen_camp_shirt", "board_shorts"),
            femaleItems = listOf("sundress"),
            colors = mapOf(
                "linen_camp_shirt" to ClothingColors("#f7efe2", "#e08a2c"),
                "board_shorts" to ClothingColors("#107c8c", "#f59e0b"),
                "sundress" to ClothingColors("#f7ede2", "#e07a5f")
            ),
            styles = mapOf(
                "linen_camp_shirt" to GarmentStyleSpec(
                    cut = "polo",
                    necklineDepth = 0.60f,
                    fitEase = 0.14f,
                    pattern = "stripes",
                    patternScale = 14f
                ),
                "sundress" to GarmentStyleSpec(
                    cut = "tank",
                    sleeveLength = -1f,
                    necklineDepth = 0.45f,
                    hemFlare = 0.34f,
                    pattern = "ombre",
                    patternScale = 10f
                )
            ),
            physics = mapOf(
                "linen_camp_shirt" to GarmentPhysicsSpec(fabricPreset = "linen"),
                "board_shorts" to GarmentPhysicsSpec(fabricPreset = "linen"),
                "sundress" to GarmentPhysicsSpec(fabricPreset = "silk_chiffon")
            )
        ),
        CuratedLook(
            id = "coral_boardwalk",
            labelKey = "look_coral_boardwalk",
            occasion = LookOccasion.BEACH,
            accentHex = "#fb7185",
            maleItems = listOf("tank_top", "board_shorts", "canvas_slipons"),
            femaleItems = listOf("ribbed_crop_tank", "sarong_skirt", "canvas_slipons"),
            colors = mapOf(
                "tank_top" to ClothingColors("#f8fafc", "#0ea5e9"),
                "board_shorts" to ClothingColors("#0f766e", "#fda4af"),
                "ribbed_crop_tank" to ClothingColors("#fff7f5", "#fb7185"),
                "sarong_skirt" to ClothingColors("#e15b64", "#fde68a"),
                "canvas_slipons" to ClothingColors("#f5efe4", "#c2a57a")
            ),
            styles = mapOf(
                "sarong_skirt" to GarmentStyleSpec(
                    cut = "default",
                    fitEase = 0.08f,
                    hemFlare = 0.38f,
                    pattern = "ombre",
                    patternScale = 10f
                )
            ),
            physics = mapOf(
                "sarong_skirt" to GarmentPhysicsSpec(fabricPreset = "silk_chiffon"),
                "ribbed_crop_tank" to GarmentPhysicsSpec(fabricPreset = "cotton_jersey")
            )
        ),
        CuratedLook(
            id = "island_breeze",
            labelKey = "look_island_breeze",
            occasion = LookOccasion.BEACH,
            accentHex = "#06b6d4",
            maleItems = listOf("vneck_tee", "shorts", "canvas_slipons"),
            femaleItems = listOf("satin_camisole", "shorts", "canvas_slipons"),
            colors = mapOf(
                "vneck_tee" to ClothingColors("#f4f5fa", "#38bdf8"),
                "satin_camisole" to ClothingColors("#e0f7fa", "#0284c7"),
                "shorts" to ClothingColors("#d6c4a5", "#9c8a64"),
                "canvas_slipons" to ClothingColors("#f0ece1", "#7ea8be")
            ),
            styles = mapOf(
                "vneck_tee" to GarmentStyleSpec(
                    cut = "vneck",
                    necklineDepth = 0.65f,
                    pattern = "ombre",
                    patternScale = 10f
                ),
                "shorts" to GarmentStyleSpec(hemLength = -0.05f, pattern = "solid")
            ),
            physics = mapOf(
                "satin_camisole" to GarmentPhysicsSpec(fabricPreset = "linen"),
                "shorts" to GarmentPhysicsSpec(fabricPreset = "linen")
            )
        ),
        CuratedLook(
            id = "riviera_breton",
            labelKey = "look_riviera_breton",
            occasion = LookOccasion.BEACH,
            accentHex = "#2563eb",
            maleItems = listOf("longsleeve_tee", "shorts", "canvas_slipons"),
            femaleItems = listOf("crop_tee", "sarong_skirt", "canvas_slipons"),
            colors = mapOf(
                "longsleeve_tee" to ClothingColors("#f2f1ec", "#20334f"),
                "shorts" to ClothingColors("#c8b594", "#20334f"),
                "crop_tee" to ClothingColors("#f2f1ec", "#20334f"),
                "sarong_skirt" to ClothingColors("#1d4ed8", "#f2f1ec"),
                "canvas_slipons" to ClothingColors("#f2efe8", "#1e40af")
            ),
            styles = mapOf(
                "crop_tee" to GarmentStyleSpec(
                    cut = "crop",
                    hemLength = -0.22f,
                    pattern = "breton",
                    patternScale = 16f
                )
            ),
            physics = mapOf(
                "sarong_skirt" to GarmentPhysicsSpec(fabricPreset = "silk_chiffon"),
                "longsleeve_tee" to GarmentPhysicsSpec(fabricPreset = "linen")
            )
        ),

        // CASUAL GOING-OUT SETS (5)
        CuratedLook(
            id = "downtown_denim",
            labelKey = "look_downtown_denim",
            occasion = LookOccasion.CASUAL,
            accentHex = "#3b82f6",
            maleItems = listOf("tshirt", "denim_jacket", "jeans", "high_top_trainers"),
            femaleItems = listOf("crop_tee", "denim_jacket", "mini_skirt", "high_top_trainers"),
            colors = mapOf(
                "tshirt" to ClothingColors("#f4f5fa", "#1e293b"),
                "crop_tee" to ClothingColors("#f4f5fa", "#db6b97"),
                "denim_jacket" to ClothingColors("#38577e", "#d4a96a"),
                "jeans" to ClothingColors("#1f2937", "#374151"),
                "mini_skirt" to ClothingColors("#2c476b", "#d4a96a"),
                "high_top_trainers" to ClothingColors("#eceef2", "#38577e")
            ),
            physics = mapOf(
                "denim_jacket" to GarmentPhysicsSpec(fabricPreset = "denim"),
                "jeans" to GarmentPhysicsSpec(fabricPreset = "denim"),
                "mini_skirt" to GarmentPhysicsSpec(fabricPreset = "denim")
            )
        ),
        CuratedLook(
            id = "street_bomber",
            labelKey = "look_street_bomber",
            occasion = LookOccasion.CASUAL,
            accentHex = "#a78bfa",
            maleItems = listOf("tshirt", "bomber_jacket", "cargo_pants", "high_top_trainers"),
            femaleItems = listOf("crop_tee", "bomber_jacket", "cargo_pants", "high_top_trainers"),
            colors = mapOf(
                "tshirt" to ClothingColors("#f4f5fa", "#14151b"),
                "crop_tee" to ClothingColors("#f4f5fa", "#7c3aed"),
                "bomber_jacket" to ClothingColors("#1d2a42", "#e8decb"),
                "cargo_pants" to ClothingColors("#3d4533", "#262b1f"),
                "high_top_trainers" to ClothingColors("#eceef2", "#7c3aed")
            ),
            physics = mapOf(
                "bomber_jacket" to GarmentPhysicsSpec(fabricPreset = "leather"),
                "cargo_pants" to GarmentPhysicsSpec(fabricPreset = "linen")
            )
        ),
        CuratedLook(
            id = "weekend_brunch",
            labelKey = "look_weekend_brunch",
            occasion = LookOccasion.CASUAL,
            accentHex = "#b88e5b",
            maleItems = listOf("crew_sweater", "slim_chinos", "shoes"),
            femaleItems = listOf("cap_sleeve_tee", "pleated_midi", "shoes"),
            colors = mapOf(
                "crew_sweater" to ClothingColors("#5a4638", "#cbb89d"),
                "slim_chinos" to ClothingColors("#b8a382", "#8c7654"),
                "cap_sleeve_tee" to ClothingColors("#f4ebe6", "#a85566"),
                "pleated_midi" to ClothingColors("#8b5e71", "#eadad1"),
                "shoes" to ClothingColors("#6b3f24", "#e9e3d7")
            ),
            physics = mapOf(
                "crew_sweater" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "pleated_midi" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        ),
        CuratedLook(
            id = "cafe_espresso",
            labelKey = "look_cafe_espresso",
            occasion = LookOccasion.CASUAL,
            accentHex = "#a16207",
            maleItems = listOf("striped_oxford", "jeans", "chelsea_boots"),
            femaleItems = listOf("scoop_tee", "camel_overcoat", "jeans", "chelsea_boots"),
            colors = mapOf(
                "striped_oxford" to ClothingColors("#eef2f7", "#2c4c7e"),
                "scoop_tee" to ClothingColors("#e8e2d8", "#5c4636"),
                "camel_overcoat" to ClothingColors("#b88e5b", "#4f3723"),
                "jeans" to ClothingColors("#324f78", "#233754"),
                "chelsea_boots" to ClothingColors("#3b2a1e", "#231810")
            ),
            physics = mapOf(
                "camel_overcoat" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "jeans" to GarmentPhysicsSpec(fabricPreset = "denim")
            )
        ),
        CuratedLook(
            id = "campus_cozy",
            labelKey = "look_campus_cozy",
            occasion = LookOccasion.CASUAL,
            accentHex = "#db6b97",
            maleItems = listOf("colorblock_hoodie", "jeans", "high_top_trainers"),
            femaleItems = listOf("cropped_hoodie", "pleated_midi", "high_top_trainers"),
            colors = mapOf(
                "colorblock_hoodie" to ClothingColors("#243044", "#d9a44a"),
                "cropped_hoodie" to ClothingColors("#8a6d82", "#f0eaf2"),
                "jeans" to ClothingColors("#3d5f8c", "#2a4468"),
                "pleated_midi" to ClothingColors("#4b3b4e", "#d8c6dc"),
                "high_top_trainers" to ClothingColors("#eceef2", "#db6b97")
            ),
            physics = mapOf(
                "colorblock_hoodie" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "cropped_hoodie" to GarmentPhysicsSpec(fabricPreset = "wool_coat"),
                "pleated_midi" to GarmentPhysicsSpec(fabricPreset = "satin")
            )
        )
    )

    fun looksForOccasion(filter: String): List<CuratedLook> = when (filter) {
        LookOccasion.NIGHTLIFE.id -> LOOKS.filter { it.occasion == LookOccasion.NIGHTLIFE }
        LookOccasion.BEACH.id -> LOOKS.filter { it.occasion == LookOccasion.BEACH }
        LookOccasion.CASUAL.id -> LOOKS.filter { it.occasion == LookOccasion.CASUAL }
        else -> LOOKS
    }
}

object WardrobeCatalogHelper {
    private val DRESS_IDS = setOf(
        "dress", "sundress", "cocktail_dress", "wrap_dress", "colorblock_midi", "satin_slip_dress"
    )

    fun categoryForItem(item: ClothingItem): WardrobeCategory = when {
        item.id in DRESS_IDS -> WardrobeCategory.DRESSES
        item.slot == "top" -> WardrobeCategory.TOPS
        item.slot == "bottom" -> WardrobeCategory.BOTTOMS
        item.slot == "outerwear" -> WardrobeCategory.OUTERWEAR
        item.slot == "shoes" -> WardrobeCategory.SHOES
        else -> WardrobeCategory.UNDERWEAR
    }

    fun filtersForCategory(category: WardrobeCategory): List<String> = when (category) {
        WardrobeCategory.OUTFITS -> listOf("all", "nightlife", "beach", "casual")
        WardrobeCategory.DRESSES -> listOf("all", "maxi", "midi", "cocktail", "sundress")
        WardrobeCategory.TOPS -> listOf("all", "crop", "tank", "vneck", "long_sleeve", "tee_polo", "sweater", "hoodie")
        WardrobeCategory.BOTTOMS -> listOf("all", "pants", "trousers", "skirts", "mini", "shorts")
        WardrobeCategory.OUTERWEAR -> listOf("all", "jacket", "cropped", "coat")
        WardrobeCategory.SHOES -> listOf("all", "sneakers", "boots")
        WardrobeCategory.UNDERWEAR -> listOf("all", "briefs", "bra")
    }

    fun filterItems(
        catalog: ClothingCatalog?,
        category: WardrobeCategory,
        cutFilter: String,
        sex: String,
        wornIds: Set<String>
    ): List<ClothingItem> {
        if (category == WardrobeCategory.OUTFITS) return emptyList()
        val items = catalog?.items.orEmpty()
        return items.filter { item ->
            if (categoryForItem(item) != category) return@filter false
            val sexOk = item.sex == null || item.sex == sex || item.id in wornIds
            if (!sexOk) return@filter false
            matchesCutFilter(item, cutFilter)
        }
    }

    private fun matchesCutFilter(item: ClothingItem, filter: String): Boolean {
        if (filter == "all") return true
        return when (filter) {
            "maxi" -> item.id in setOf("dress", "wrap_dress")
            "midi" -> item.id == "colorblock_midi"
            "cocktail" -> item.id in setOf("cocktail_dress", "satin_slip_dress")
            "sundress" -> item.id == "sundress"
            "crop" -> item.id in setOf("crop_tee", "cropped_hoodie", "ribbed_crop_tank") || item.style?.cut == "crop"
            "tank" -> item.id in setOf("tank_top", "ribbed_crop_tank", "satin_camisole") || item.style?.cut == "tank"
            "vneck" -> item.id in setOf("vneck_tee", "scoop_tee")
            "long_sleeve" -> item.id in setOf("longsleeve_tee", "raglan_tee", "shirt", "striped_oxford", "crew_sweater")
            "tee_polo" -> item.id in setOf("tshirt", "cap_sleeve_tee", "oversized_tee", "polo_tee", "linen_camp_shirt")
            "sweater" -> item.id == "crew_sweater"
            "hoodie" -> item.id in setOf("hoodie", "cropped_hoodie", "colorblock_hoodie")
            "pants" -> item.id in setOf("jeans", "slim_chinos", "cargo_pants", "tailored_trousers", "leather_trousers")
            "trousers" -> item.id in setOf("slim_chinos", "cargo_pants", "tailored_trousers", "leather_trousers")
            "skirts" -> item.id in setOf("skirt", "mini_skirt", "pleated_midi", "sarong_skirt")
            "mini" -> item.id == "mini_skirt"
            "shorts" -> item.id in setOf("shorts", "athletic_shorts", "board_shorts")
            "jacket" -> item.id in setOf("jacket", "cropped_jacket", "bomber_jacket", "denim_jacket", "evening_blazer")
            "cropped" -> item.id in setOf("cropped_jacket", "bomber_jacket")
            "coat" -> item.id in setOf("trenchcoat", "duster_coat", "camel_overcoat")
            "sneakers" -> item.id in setOf("shoes", "high_top_trainers", "canvas_slipons")
            "boots" -> item.id in setOf("boots", "chelsea_boots")
            "briefs" -> item.slot == "underwear"
            "bra" -> item.slot == "bra"
            else -> true
        }
    }
}

data class CharacterUiState(
    val isReady: Boolean = false,
    val isBusy: Boolean = true,
    val statusMessage: String? = "Loading model...",
    val isError: Boolean = false,
    val lang: String = "en",
    val activeTab: StudioTab = StudioTab.CLOTHES,
    val selectedCategory: WardrobeCategory = WardrobeCategory.OUTFITS,
    val selectedCutFilter: String = "all",
    val focusedGarmentId: String? = null,
    val selectedGarmentId: String? = null,
    val showStylistSheet: Boolean = false,
    val activeCameraPreset: String = "front",
    val sex: String = "male",
    val values: Map<String, Float> = CharacterModel.defaultValues(),
    val skinColor: String = CharacterModel.DEFAULT_TINTS.getValue("skin"),
    val hairColor: String = CharacterModel.DEFAULT_TINTS.getValue("hairColor"),
    val browColor: String = CharacterModel.DEFAULT_TINTS.getValue("browColor"),
    val eyeColor: String = CharacterModel.DEFAULT_TINTS.getValue("eyeColor"),
    val currentHairId: String? = null,
    val hairStyles: List<HairStyle> = emptyList(),
    val hairStyleSpecs: Map<String, HairStyleSpec> = emptyMap(),
    val selectedHairFilter: String = "all",
    val hairCollide: Boolean = true,
    val blink: Boolean = true,
    val lookMode: String = "camera",
    val clothingCatalog: ClothingCatalog? = null,
    val wornOutfit: List<String> = emptyList(),
    val clothColors: Map<String, ClothingColors> = emptyMap(),
    val clothStyles: Map<String, GarmentStyleSpec> = emptyMap(),
    val underwearEnabled: Boolean = true,
    val clothEnabled: Boolean = true,
    val windStrength: Float = 0f,
    val breastPhysics: Boolean = true,
    val interactionMode: ClothInteractionMode = ClothInteractionMode.ORBIT,
    val clothPhysics: Map<String, GarmentPhysicsSpec> = emptyMap(),
    val clothPinCount: Int = 0,
    val hasDroppedGarment: Boolean = false,
    val clothStats: List<ClothGarmentStats> = emptyList(),
    val activeLookId: String? = null,
    val activeClip: String? = null,
    val animPaused: Boolean = false,
    val animOneShot: Boolean = false,
    val animSpeed: Float = 1f,
    val idleVary: Boolean = true,
    val exportOptions: ExportOptions = ExportOptions(),
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportStatus: String? = null,
    val shareCode: String? = null,
    val stageMood: StageMood = StageMood.STUDIO,
    val savedCharacters: List<SavedCharacterMeta> = emptyList(),
    // Findlyts Build My Look state
    val collectionGender: CollectionGender = CollectionGender.MEN,
    val catalogueCategory: CatalogueCategory = CatalogueCategory.FEATURED,
    val searchQuery: String = "",
    val filterStyle: GarmentStyleFamily? = null,
    val filterOccasion: FashionOccasion? = null,
    val filterSeason: FashionSeason? = null,
    val filterMaterial: FabricMaterial? = null,
    val filterFitOnly: Boolean = false,
    val showSavedOnly: Boolean = false,
    val garmentFits: Map<String, GarmentFitMode> = emptyMap(),
    val garmentMaterials: Map<String, FabricMaterial> = emptyMap(),
    val recentlyViewedIds: List<String> = emptyList(),
    val savedGarmentIds: Set<String> = emptySet(),
    val detailGarmentId: String? = null,
    val activeTemplateId: String? = null,
    val accessories: Map<AccessorySlot, AccessorySelection> = emptyMap(),
    val activeHarmonyId: String? = null,
    // 7-level hierarchical catalogue state (Department -> Category -> Type -> Cut -> Treatments -> Wash/Colour -> Fit)
    val selectedGarmentTypeId: String? = null,
    val selectedCuts: Map<String, String> = emptyMap(),
    val selectedTreatments: Map<String, List<String>> = emptyMap(),
    val tattoos: Map<TattooZone, TattooSelection> = emptyMap(),
    val turntableEnabled: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
)

private data class OutfitUndoSnapshot(
    val collectionGender: CollectionGender,
    val sex: String,
    val outfit: List<String>,
    val colors: Map<String, ClothingColors>,
    val styles: Map<String, GarmentStyleSpec>,
    val fits: Map<String, GarmentFitMode>,
    val materials: Map<String, FabricMaterial>,
    val hairId: String?,
    val accessories: Map<AccessorySlot, AccessorySelection> = emptyMap(),
    val selectedCuts: Map<String, String> = emptyMap(),
    val selectedTreatments: Map<String, List<String>> = emptyMap()
)

class CharacterViewModel(application: Application) : AndroidViewModel(application) {
    private val assetProvider = AndroidAssetProvider(application.assets)
    private val textureProcessor = AndroidTextureImageProcessor()
    private val localStore = LocalCharacterStore(application)
    private val wardrobePrefs = LocalWardrobePrefs(application)
    val scene = CharacterScene(assetProvider)

    private val undoStack = ArrayDeque<OutfitUndoSnapshot>()
    private val redoStack = ArrayDeque<OutfitUndoSnapshot>()
    private val baseCutCache = mutableMapOf<String, GarmentStyleSpec>()

    private val _uiState = MutableStateFlow(CharacterUiState())
    val uiState: StateFlow<CharacterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = localStore.listAll()
            val prefs = wardrobePrefs.load()
            val restoredCollection = CollectionGender.fromId(prefs.collectionGender)
            val restoredAcc = prefs.accessories.associateBy { it.slot }
            val restoredTattoos = prefs.tattoos.associateBy { it.zone }
            _uiState.update {
                it.copy(
                    savedCharacters = saved,
                    savedGarmentIds = prefs.savedGarmentIds,
                    recentlyViewedIds = prefs.recentlyViewedIds,
                    collectionGender = restoredCollection,
                    accessories = restoredAcc,
                    tattoos = restoredTattoos
                )
            }
            try {
                // Allow MainActivity's initial window frame sync to commit before heavy GLB decoding.
                delay(120L)
                scene.initBase()
                scene.loadInitialHairAndOutfit()
                if (prefs.accessories.isNotEmpty()) {
                    scene.setAccessories(prefs.accessories)
                }
                if (prefs.tattoos.isNotEmpty()) {
                    scene.setTattoos(prefs.tattoos)
                }
                syncStateFromScene(status = null, isBusy = false, isError = false)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isError = true,
                        statusMessage = e.message ?: "Failed to load character assets"
                    )
                }
            }
        }
    }

    private fun persistWardrobePrefs() {
        val st = _uiState.value
        val data = WardrobePrefsData(
            savedGarmentIds = st.savedGarmentIds,
            recentlyViewedIds = st.recentlyViewedIds,
            collectionGender = st.collectionGender.id,
            accessories = st.accessories.values.toList(),
            tattoos = st.tattoos.values.toList()
        )
        viewModelScope.launch(Dispatchers.IO) {
            wardrobePrefs.save(data)
        }
    }

    fun syncRuntimeStats() {
        if (!scene.ready) return
        val anim = scene.animatorState()
        val cStats = synchronized(scene.lock) { scene.clothRuntime?.stats().orEmpty() }
        val pinCount = scene.activePinCount()
        val hasDropped = scene.hasAnyDroppedGarment()
        val cur = _uiState.value
        if (anim?.clip != cur.activeClip || anim?.paused != cur.animPaused ||
            anim?.oneShot != cur.animOneShot || cStats != cur.clothStats ||
            pinCount != cur.clothPinCount || hasDropped != cur.hasDroppedGarment
        ) {
            _uiState.update {
                it.copy(
                    activeClip = anim?.clip,
                    animPaused = anim?.paused == true,
                    animOneShot = anim?.oneShot == true,
                    clothStats = cStats,
                    clothPinCount = pinCount,
                    hasDroppedGarment = hasDropped
                )
            }
        }
    }

    private fun syncStateFromScene(
        status: String? = _uiState.value.statusMessage,
        isBusy: Boolean = _uiState.value.isBusy,
        isError: Boolean = false
    ) {
        val snap = synchronized(scene.lock) {
            val anim = scene.animator?.state()
            _uiState.value.copy(
                isReady = scene.ready,
                isBusy = isBusy,
                statusMessage = status,
                isError = isError,
                sex = CharacterModel.sexOf(scene.values),
                values = scene.values.toMap(),
                skinColor = scene.skinColor,
                hairColor = scene.hairColor,
                browColor = scene.browColor,
                eyeColor = scene.eyeColor,
                currentHairId = scene.currentHairId,
                hairStyles = scene.hairManifest?.styles.orEmpty(),
                hairStyleSpecs = scene.hairStyleSpecs.toMap(),
                hairCollide = scene.hairCollideEnabled,
                blink = scene.blinkEnabled,
                lookMode = scene.lookMode,
                clothingCatalog = scene.clothingCatalog,
                wornOutfit = scene.wornOutfit.toList(),
                clothColors = scene.clothColors.toMap(),
                clothStyles = scene.clothStyles.toMap(),
                underwearEnabled = scene.underwearEnabled,
                clothEnabled = scene.clothEnabled,
                windStrength = scene.windStrength,
                breastPhysics = scene.breastPhysicsEnabled,
                interactionMode = scene.interactionMode,
                clothPhysics = scene.allGarmentPhysicsSpecs(),
                clothPinCount = scene.activePinCount(),
                hasDroppedGarment = scene.hasAnyDroppedGarment(),
                activeClip = anim?.clip,
                animPaused = anim?.paused == true,
                animOneShot = anim?.oneShot == true,
                animSpeed = anim?.speedScale ?: 1f,
                idleVary = scene.idleVaryEnabled,
                stageMood = scene.stageMood,
                accessories = scene.accessories.toMap()
            )
        }
        _uiState.value = snap
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectWardrobeCategory(category: WardrobeCategory) {
        _uiState.update { st ->
            if (category == WardrobeCategory.OUTFITS) {
                val activeFirst = st.wornOutfit.firstOrNull { id ->
                    st.clothingCatalog?.items?.any { it.id == id && it.slot != "underwear" && it.slot != "bra" } == true
                }
                st.copy(
                    selectedCategory = category,
                    selectedCutFilter = "all",
                    focusedGarmentId = activeFirst ?: st.focusedGarmentId
                )
            } else {
                val items = WardrobeCatalogHelper.filterItems(
                    catalog = st.clothingCatalog,
                    category = category,
                    cutFilter = "all",
                    sex = st.sex,
                    wornIds = st.wornOutfit.toSet()
                )
                val wornInCategory = items.firstOrNull { it.id in st.wornOutfit }?.id
                st.copy(
                    selectedCategory = category,
                    selectedCutFilter = "all",
                    focusedGarmentId = wornInCategory ?: items.firstOrNull()?.id
                )
            }
        }
    }

    fun selectCutFilter(filter: String) {
        _uiState.update { st ->
            if (st.selectedCategory == WardrobeCategory.OUTFITS) {
                st.copy(selectedCutFilter = filter)
            } else {
                val items = WardrobeCatalogHelper.filterItems(
                    catalog = st.clothingCatalog,
                    category = st.selectedCategory,
                    cutFilter = filter,
                    sex = st.sex,
                    wornIds = st.wornOutfit.toSet()
                )
                val keepFocused = st.focusedGarmentId?.takeIf { fid -> items.any { it.id == fid } }
                st.copy(
                    selectedCutFilter = filter,
                    focusedGarmentId = keepFocused ?: items.firstOrNull()?.id
                )
            }
        }
    }

    fun focusGarment(id: String) {
        _uiState.update { it.copy(focusedGarmentId = id) }
    }

    /** Selects or deselects a worn garment directly on the 3D avatar (highlights it on the mesh). */
    fun selectGarmentOnAvatar(id: String?) {
        val validId = id?.takeIf { target -> target in _uiState.value.wornOutfit }
        scene.selectedGarmentId = validId
        _uiState.update { st ->
            st.copy(
                selectedGarmentId = validId,
                focusedGarmentId = validId ?: st.focusedGarmentId,
                detailGarmentId = null
            )
        }
    }

    fun clearSelectedGarment() {
        selectGarmentOnAvatar(null)
    }

    fun focusCameraOnGarment(id: String) {
        val item = _uiState.value.clothingCatalog?.items?.firstOrNull { it.id == id } ?: return
        val preset = when (item.slot) {
            "top", "outerwear" -> "torso"
            "bottom", "shoes" -> "legs"
            else -> "front"
        }
        setCameraPreset(preset)
    }

    fun setShowStylistSheet(open: Boolean) {
        _uiState.update { it.copy(showStylistSheet = open) }
    }

    fun toggleLang() {
        _uiState.update { it.copy(lang = if (it.lang == "en") "da" else "en") }
    }

    fun setCameraPreset(preset: String) {
        scene.applyCameraPreset(preset)
        _uiState.update { it.copy(activeCameraPreset = preset) }
    }

    fun setStageMood(mood: StageMood) {
        scene.stageMood = mood
        _uiState.update { it.copy(stageMood = mood) }
    }

    private fun captureUndoSnapshot(): OutfitUndoSnapshot = synchronized(scene.lock) {
        val st = _uiState.value
        OutfitUndoSnapshot(
            collectionGender = st.collectionGender,
            sex = CharacterModel.sexOf(scene.values),
            outfit = scene.wornOutfit.toList(),
            colors = scene.clothColors.toMap(),
            styles = scene.clothStyles.toMap(),
            fits = st.garmentFits.toMap(),
            materials = st.garmentMaterials.toMap(),
            hairId = scene.currentHairId,
            accessories = scene.accessories.toMap(),
            selectedCuts = st.selectedCuts.toMap(),
            selectedTreatments = st.selectedTreatments.toMap()
        )
    }

    private fun pushUndo() {
        val snap = captureUndoSnapshot()
        if (undoStack.size >= 24) undoStack.removeFirst()
        undoStack.addLast(snap)
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = captureUndoSnapshot()
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        restoreUndoSnapshot(prev)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = captureUndoSnapshot()
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        restoreUndoSnapshot(next)
    }

    private fun restoreUndoSnapshot(snap: OutfitUndoSnapshot) {
        viewModelScope.launch(Dispatchers.IO) {
            if (CharacterModel.sexOf(scene.values) != snap.sex) {
                scene.setSex(snap.sex)
            }
            scene.setHair(snap.hairId)
            scene.applyCuratedOutfit(
                ids = snap.outfit,
                colors = snap.colors,
                styles = snap.styles,
                physics = snap.materials.mapValues { (_, mat) -> mat.toPhysicsSpec() }
            )
            scene.setAccessories(snap.accessories.values.toList())
            syncStateFromScene(status = null, isBusy = false)
            _uiState.update {
                it.copy(
                    collectionGender = snap.collectionGender,
                    garmentFits = snap.fits,
                    garmentMaterials = snap.materials,
                    accessories = snap.accessories,
                    selectedCuts = snap.selectedCuts,
                    selectedTreatments = snap.selectedTreatments,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            persistWardrobePrefs()
        }
    }

    fun setCollectionGender(collection: CollectionGender) {
        val targetSex = collection.toAvatarSex()
        val validCats = CatalogueCategory.forCollection(collection)
        _uiState.update { st ->
            val nextCat = if (st.catalogueCategory in validCats) st.catalogueCategory else CatalogueCategory.FEATURED
            val firstType = CatalogueHierarchy.typesFor(collection, nextCat).firstOrNull()?.id
            st.copy(collectionGender = collection, catalogueCategory = nextCat, selectedGarmentTypeId = firstType)
        }
        persistWardrobePrefs()
        if (_uiState.value.sex != targetSex) {
            setSex(targetSex)
        }
    }

    fun selectCatalogueCategory(category: CatalogueCategory) {
        _uiState.update { st ->
            val firstType = CatalogueHierarchy.typesFor(st.collectionGender, category).firstOrNull()?.id
            st.copy(
                catalogueCategory = category,
                showSavedOnly = false,
                selectedGarmentTypeId = firstType
            )
        }
    }

    fun selectGarmentType(typeId: String?) {
        _uiState.update { it.copy(selectedGarmentTypeId = typeId) }
    }

    private fun focusCameraForSlot(slot: String) {
        val focusPreset = when (slot) {
            "top", "outerwear" -> "torso"
            "bottom" -> "legs"
            else -> "front"
        }
        if (_uiState.value.activeCameraPreset != focusPreset) {
            setCameraPreset(focusPreset)
        }
    }

    /**
     * Applies a real 3D garment cut/silhouette inside the 7-level hierarchy while keeping
     * garment cut strictly separate from Tight/Normal/Loose fit and preserving active style treatments.
     */
    fun applyGarmentCut(type: GarmentTypeDef, cut: GarmentCutDef) {
        val baseId = cut.baseItemId
        val st = _uiState.value
        val item = st.clothingCatalog?.items?.firstOrNull { it.id == baseId } ?: return
        val wasWorn = baseId in st.wornOutfit
        val fitMode = if (wasWorn) (st.garmentFits[baseId] ?: GarmentFitMode.DEFAULT) else GarmentFitMode.DEFAULT
        val activeTreatments = st.selectedTreatments[baseId].orEmpty()
        val existingSpec = st.clothStyles[baseId] ?: item.style ?: GarmentStyleSpec()
        val baseSpec = cut.toBaseStyleSpec(existingSpec).copy(treatments = activeTreatments)
        baseCutCache[baseId] = baseSpec
        val effective = FashionTaxonomy.applyFitMode(baseSpec, fitMode, cut.supportsFit && FashionTaxonomy.supportsFit(item))

        pushUndo()
        _uiState.update { cur ->
            cur.copy(
                focusedGarmentId = baseId,
                selectedGarmentTypeId = type.id,
                activeLookId = null,
                activeTemplateId = null,
                selectedCuts = cur.selectedCuts.toMutableMap().apply { put(baseId, cut.id) },
                garmentFits = cur.garmentFits.toMutableMap().apply { if (!wasWorn) put(baseId, GarmentFitMode.DEFAULT) },
                clothStyles = cur.clothStyles.toMutableMap().apply { put(baseId, effective) },
                recentlyViewedIds = (listOf(baseId) + cur.recentlyViewedIds.filterNot { it == baseId }).take(12)
            )
        }
        persistWardrobePrefs()
        focusCameraForSlot(item.slot)

        viewModelScope.launch(Dispatchers.IO) {
            if (!wasWorn) {
                scene.wearItem(baseId)
            }
            scene.setGarmentStyle(baseId, effective)
            scene.relaxCloth(baseId)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    /** Multi-select style treatment toggle (supports physical 3D cut-outs + shader washes stacking). */
    fun toggleStyleTreatment(baseItemId: String, treatmentId: String) {
        val st = _uiState.value
        val item = st.clothingCatalog?.items?.firstOrNull { it.id == baseItemId } ?: return
        val currentList = st.selectedTreatments[baseItemId].orEmpty()
        val nextList = if (treatmentId in currentList) {
            currentList - treatmentId
        } else {
            currentList + treatmentId
        }
        val fitMode = st.garmentFits[baseItemId] ?: GarmentFitMode.DEFAULT
        val currentBase = baseCutCache[baseItemId] ?: st.clothStyles[baseItemId] ?: item.style ?: GarmentStyleSpec()
        val nextBase = currentBase.copy(treatments = nextList)
        baseCutCache[baseItemId] = nextBase
        val effective = FashionTaxonomy.applyFitMode(nextBase, fitMode, FashionTaxonomy.supportsFit(item))

        pushUndo()
        scene.setGarmentStyle(baseItemId, effective)
        scene.relaxCloth(baseItemId)
        _uiState.update { cur ->
            cur.copy(
                selectedTreatments = cur.selectedTreatments.toMutableMap().apply {
                    if (nextList.isEmpty()) remove(baseItemId) else put(baseItemId, nextList)
                },
                clothStyles = cur.clothStyles.toMutableMap().apply { put(baseItemId, effective) }
            )
        }
    }

    fun clearStyleTreatments(baseItemId: String) {
        val st = _uiState.value
        if (st.selectedTreatments[baseItemId].isNullOrEmpty()) return
        val item = st.clothingCatalog?.items?.firstOrNull { it.id == baseItemId } ?: return
        val fitMode = st.garmentFits[baseItemId] ?: GarmentFitMode.DEFAULT
        val currentBase = baseCutCache[baseItemId] ?: st.clothStyles[baseItemId] ?: item.style ?: GarmentStyleSpec()
        val nextBase = currentBase.copy(treatments = emptyList())
        baseCutCache[baseItemId] = nextBase
        val effective = FashionTaxonomy.applyFitMode(nextBase, fitMode, FashionTaxonomy.supportsFit(item))

        pushUndo()
        scene.setGarmentStyle(baseItemId, effective)
        _uiState.update { cur ->
            cur.copy(
                selectedTreatments = cur.selectedTreatments.toMutableMap().apply { remove(baseItemId) },
                clothStyles = cur.clothStyles.toMutableMap().apply { put(baseItemId, effective) }
            )
        }
    }

    fun applyWashVariant(baseItemId: String, wash: WashVariantDef) {
        pushUndo()
        setClothColor(baseItemId, wash.primaryHex, wash.secondaryHex)
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setStyleFilter(style: GarmentStyleFamily?) {
        _uiState.update { it.copy(filterStyle = style) }
    }

    fun setOccasionFilter(occasion: FashionOccasion?) {
        _uiState.update { it.copy(filterOccasion = occasion) }
    }

    fun setSeasonFilter(season: FashionSeason?) {
        _uiState.update { it.copy(filterSeason = season) }
    }

    fun setMaterialFilter(material: FabricMaterial?) {
        _uiState.update { it.copy(filterMaterial = material) }
    }

    fun setFitOnlyFilter(onlyFit: Boolean) {
        _uiState.update { it.copy(filterFitOnly = onlyFit) }
    }

    fun setShowSavedOnly(savedOnly: Boolean) {
        _uiState.update { it.copy(showSavedOnly = savedOnly) }
    }

    fun clearCatalogueFilters() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                filterStyle = null,
                filterOccasion = null,
                filterSeason = null,
                filterMaterial = null,
                filterFitOnly = false,
                showSavedOnly = false
            )
        }
    }

    fun openGarmentDetail(id: String) {
        _uiState.update { st ->
            val recents = (listOf(id) + st.recentlyViewedIds.filterNot { it == id }).take(12)
            st.copy(detailGarmentId = id, focusedGarmentId = id, recentlyViewedIds = recents)
        }
        persistWardrobePrefs()
    }

    fun closeGarmentDetail() {
        _uiState.update { it.copy(detailGarmentId = null) }
    }

    fun toggleSavedGarment(id: String) {
        _uiState.update { st ->
            val next = if (id in st.savedGarmentIds) st.savedGarmentIds - id else st.savedGarmentIds + id
            st.copy(savedGarmentIds = next)
        }
        persistWardrobePrefs()
    }

    fun setAccessory(selection: AccessorySelection) {
        val prev = _uiState.value.accessories[selection.slot]
        if (prev?.itemId != selection.itemId) {
            pushUndo()
        }
        scene.setAccessory(selection)
        _uiState.update { st ->
            st.copy(accessories = st.accessories.toMutableMap().apply { put(selection.slot, selection) })
        }
        persistWardrobePrefs()
        if (prev?.itemId != selection.itemId) {
            setCameraPreset(selection.slot.cameraPreset)
        }
    }

    fun removeAccessory(slot: AccessorySlot) {
        if (slot !in _uiState.value.accessories) return
        pushUndo()
        scene.removeAccessory(slot)
        _uiState.update { st ->
            st.copy(accessories = st.accessories.toMutableMap().apply { remove(slot) })
        }
        persistWardrobePrefs()
    }

    fun clearAllAccessories() {
        if (_uiState.value.accessories.isEmpty()) return
        pushUndo()
        scene.clearAccessories()
        _uiState.update { it.copy(accessories = emptyMap()) }
        persistWardrobePrefs()
    }

    fun applyColourHarmony(palette: ColourHarmonyPalette) {
        val st = _uiState.value
        val byId = st.clothingCatalog?.items?.associateBy { it.id }.orEmpty()
        val wornItems = st.wornOutfit.mapNotNull { byId[it] }
        if (wornItems.isEmpty()) return
        pushUndo()
        val assigned = ColourHarmony.assignOutfitColors(wornItems, palette)
        for ((gid, colors) in assigned) {
            scene.setClothColor(gid, colors.primary, colors.secondary)
        }
        // Harmonize active metallic accessories (chains, watches, aviators) subtly
        val nextAcc = st.accessories.toMutableMap()
        var accChanged = false
        for ((slot, sel) in st.accessories) {
            val catItem = AccessoryCatalog.itemById(sel.itemId) ?: continue
            if (catItem.metalness >= 0.7f) {
                val updated = sel.copy(colorHex = palette.accessoryMetal)
                scene.setAccessory(updated)
                nextAcc[slot] = updated
                accChanged = true
            }
        }
        syncStateFromScene()
        _uiState.update { it.copy(activeHarmonyId = palette.id, accessories = nextAcc) }
        if (accChanged) persistWardrobePrefs()
    }

    /** Mandatory shared fit adjustment (Tight / Normal / Loose) applied strictly to the selected 3D garment. */
    fun setGarmentFitMode(id: String, mode: GarmentFitMode) {
        val stNow = _uiState.value
        val item = stNow.clothingCatalog?.items?.firstOrNull { it.id == id } ?: return
        val supports = FashionTaxonomy.supportsFit(item)
        if (!supports) return
        pushUndo()
        val liveStyle = stNow.clothStyles[id] ?: item.style ?: GarmentStyleSpec()
        val cachedBase = baseCutCache[id] ?: item.style ?: liveStyle
        // Preserve the garment's active pattern, treatments, cut and footwear options when changing fit.
        val mergedBase = cachedBase.copy(
            pattern = liveStyle.pattern,
            patternScale = liveStyle.patternScale,
            treatments = liveStyle.treatments,
            shoeSize = liveStyle.shoeSize,
            shoeWidth = liveStyle.shoeWidth,
            shoeSoleVariant = liveStyle.shoeSoleVariant
        )
        baseCutCache[id] = mergedBase
        val effective = FashionTaxonomy.applyFitMode(mergedBase, mode, supportsFit = true)
        scene.setGarmentStyle(id, effective)
        scene.relaxCloth(id)
        _uiState.update { st ->
            st.copy(
                garmentFits = st.garmentFits.toMutableMap().apply { put(id, mode) },
                clothStyles = st.clothStyles.toMutableMap().apply { put(id, effective) }
            )
        }
    }

    fun setGarmentPattern(id: String, pattern: String) {
        val stNow = _uiState.value
        val item = stNow.clothingCatalog?.items?.firstOrNull { it.id == id } ?: return
        pushUndo()
        val current = stNow.clothStyles[id] ?: item.style ?: GarmentStyleSpec()
        val nextSpec = current.copy(pattern = pattern)
        baseCutCache[id] = (baseCutCache[id] ?: current).copy(pattern = pattern)
        scene.setGarmentStyle(id, nextSpec)
        _uiState.update { st ->
            st.copy(clothStyles = st.clothStyles.toMutableMap().apply { put(id, nextSpec) })
        }
    }

    fun setShoeSize(id: String, shoeSizeDelta: Float) {
        val clamped = shoeSizeDelta.coerceIn(-0.08f, 0.12f)
        val stNow = _uiState.value
        val item = stNow.clothingCatalog?.items?.firstOrNull { it.id == id } ?: return
        val current = stNow.clothStyles[id] ?: item.style ?: GarmentStyleSpec()
        val nextSpec = current.copy(shoeSize = clamped)
        baseCutCache[id] = (baseCutCache[id] ?: current).copy(shoeSize = clamped)
        scene.setGarmentStyle(id, nextSpec)
        _uiState.update { st ->
            st.copy(clothStyles = st.clothStyles.toMutableMap().apply { put(id, nextSpec) })
        }
    }

    fun setShoeWidth(id: String, width: String) {
        val stNow = _uiState.value
        val item = stNow.clothingCatalog?.items?.firstOrNull { it.id == id } ?: return
        pushUndo()
        val current = stNow.clothStyles[id] ?: item.style ?: GarmentStyleSpec()
        val nextSpec = current.copy(shoeWidth = width)
        baseCutCache[id] = (baseCutCache[id] ?: current).copy(shoeWidth = width)
        scene.setGarmentStyle(id, nextSpec)
        _uiState.update { st ->
            st.copy(clothStyles = st.clothStyles.toMutableMap().apply { put(id, nextSpec) })
        }
    }

    fun setShoeSoleVariant(id: String, soleVariant: String) {
        val stNow = _uiState.value
        val item = stNow.clothingCatalog?.items?.firstOrNull { it.id == id } ?: return
        pushUndo()
        val current = stNow.clothStyles[id] ?: item.style ?: GarmentStyleSpec()
        val nextSpec = current.copy(shoeSoleVariant = soleVariant)
        baseCutCache[id] = (baseCutCache[id] ?: current).copy(shoeSoleVariant = soleVariant)
        scene.setGarmentStyle(id, nextSpec)
        _uiState.update { st ->
            st.copy(clothStyles = st.clothStyles.toMutableMap().apply { put(id, nextSpec) })
        }
    }

    fun setGarmentMaterial(id: String, material: FabricMaterial) {
        pushUndo()
        val currentPhys = scene.getGarmentPhysics(id)
        val nextPhys = material.toPhysicsSpec(currentPhys)
        scene.setGarmentPhysics(id, nextPhys)
        _uiState.update { st ->
            st.copy(
                garmentMaterials = st.garmentMaterials.toMutableMap().apply { put(id, material) },
                clothPhysics = st.clothPhysics.toMutableMap().apply { put(id, nextPhys) }
            )
        }
    }

    fun applyOutfitTemplate(template: OutfitTemplate) {
        if (!scene.ready) return
        pushUndo()
        val collection = _uiState.value.collectionGender
        val itemIds = template.itemsFor(collection)
        val nextFits = itemIds.associateWith { id -> template.fitModes[id] ?: GarmentFitMode.DEFAULT }
        val resolvedStyles = mutableMapOf<String, GarmentStyleSpec>()
        val catalogById = _uiState.value.clothingCatalog?.items?.associateBy { it.id }.orEmpty()
        for (id in itemIds) {
            val item = catalogById[id]
            val base = template.styles[id] ?: item?.style ?: GarmentStyleSpec()
            baseCutCache[id] = base
            val supports = item?.let { FashionTaxonomy.supportsFit(it) } ?: false
            resolvedStyles[id] = FashionTaxonomy.applyFitMode(base, nextFits[id] ?: GarmentFitMode.NORMAL, supports)
        }
        _uiState.update {
            it.copy(
                isBusy = true,
                activeTemplateId = template.id,
                activeLookId = template.id,
                focusedGarmentId = itemIds.firstOrNull(),
                garmentFits = nextFits,
                statusMessage = Strings.t(it.lang, "clothLoading")
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            scene.applyCuratedOutfit(
                ids = itemIds,
                colors = template.colors,
                styles = resolvedStyles,
                physics = template.physics
            )
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun saveCurrentCharacter(name: String, thumbnail: Bitmap?) {
        val st = _uiState.value
        val settingsJson = buildSettingsJson()
        val fitMap = st.wornOutfit.associateWith { id -> (st.garmentFits[id] ?: GarmentFitMode.NORMAL).id }
        val matMap = st.garmentMaterials.mapValues { (_, m) -> m.id }
        val styleMap = st.wornOutfit.mapNotNull { id ->
            (st.clothStyles[id] ?: scene.clothStyles[id])?.let { id to it }
        }.toMap()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                localStore.save(
                    name = name,
                    sex = st.sex,
                    stageMoodId = st.stageMood.id,
                    lookId = st.activeLookId,
                    settingsJson = settingsJson,
                    thumbnail = thumbnail,
                    collection = st.collectionGender.id,
                    fitModes = fitMap,
                    materialOverrides = matMap,
                    styleTag = st.filterStyle?.id,
                    occasionTag = st.filterOccasion?.id,
                    accessories = st.accessories.values.toList(),
                    selectedCuts = st.selectedCuts,
                    selectedTreatments = st.selectedTreatments,
                    garmentStyles = styleMap,
                    tattoos = st.tattoos.values.toList()
                )
            }.onSuccess {
                val updated = localStore.listAll()
                _uiState.update {
                    it.copy(
                        savedCharacters = updated,
                        exportStatus = Strings.t(it.lang, "snapshotSavedSlotOk")
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(exportStatus = err.message ?: Strings.t(it.lang, "snapshotSaveErr"))
                }
            }
        }
    }

    fun renameSavedCharacter(id: String, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = localStore.rename(id, newName)
            _uiState.update { it.copy(savedCharacters = updated) }
        }
    }

    fun duplicateSavedCharacter(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            localStore.duplicate(id)
            val updated = localStore.listAll()
            _uiState.update { it.copy(savedCharacters = updated) }
        }
    }

    fun loadSavedCharacter(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val meta = localStore.listAll().firstOrNull { it.id == id } ?: return@launch
            val raw = localStore.loadSettingsJson(id) ?: return@launch
            pushUndo()
            val mood = StageMood.fromId(meta.stageMoodId)
            val collection = CollectionGender.fromId(meta.collection)
            val restoredFits = meta.fitModes.mapValues { (_, v) -> GarmentFitMode.fromId(v) }
            val restoredMats = meta.materialOverrides.mapNotNull { (k, v) ->
                FabricMaterial.fromId(v)?.let { k to it }
            }.toMap()
            scene.stageMood = mood
            _uiState.update {
                it.copy(
                    isBusy = true,
                    activeLookId = meta.lookId,
                    stageMood = mood,
                    collectionGender = collection,
                    garmentFits = restoredFits,
                    garmentMaterials = restoredMats,
                    statusMessage = Strings.t(it.lang, "loading")
                )
            }
            try {
                val settings = SettingsCodec.parseSettingsJson(raw, CharacterModel.SLIDER_IDS)
                scene.applySettings(settings)
                // Re-apply saved cuts, treatments, patterns, footwear sizing/width/sole, and fit adjustments onto the actual 3D meshes
                val byId = scene.clothingCatalog?.items?.associateBy { it.id }.orEmpty()
                val allIds = (
                    restoredFits.keys +
                        meta.selectedCuts.keys +
                        meta.selectedTreatments.keys +
                        meta.garmentStyles.keys
                    ).distinct()
                val restoredStyles = LinkedHashMap<String, GarmentStyleSpec>()
                for (gid in allIds) {
                    val item = byId[gid] ?: continue
                    val savedStyle = meta.garmentStyles[gid]
                    val cutId = meta.selectedCuts[gid]
                    val cutDef = cutId?.let { CatalogueHierarchy.cutById(it) }
                    val treatments = meta.selectedTreatments[gid] ?: savedStyle?.treatments.orEmpty()
                    val baseFromItem = savedStyle ?: item.style ?: GarmentStyleSpec()
                    val base = (if (savedStyle == null && cutDef != null) {
                        cutDef.toBaseStyleSpec(baseFromItem)
                    } else {
                        baseFromItem
                    }).copy(treatments = treatments)
                    baseCutCache[gid] = base
                    val fit = restoredFits[gid] ?: GarmentFitMode.fromId(base.fitMode)
                    val effective = if (savedStyle != null) {
                        base.copy(fitMode = if (FashionTaxonomy.supportsFit(item)) fit.id else "normal")
                    } else {
                        FashionTaxonomy.applyFitMode(base, fit, FashionTaxonomy.supportsFit(item))
                    }
                    restoredStyles[gid] = effective
                    scene.setGarmentStyle(gid, effective)
                }
                for ((gid, mat) in restoredMats) {
                    scene.setGarmentPhysics(gid, mat.toPhysicsSpec(scene.getGarmentPhysics(gid)))
                }
                scene.setAccessories(meta.accessories)
                scene.setTattoos(meta.tattoos)
                scene.selectedGarmentId = null
                syncStateFromScene(status = null, isBusy = false)
                _uiState.update {
                    it.copy(
                        selectedGarmentId = null,
                        accessories = meta.accessories.associateBy { a -> a.slot },
                        selectedCuts = meta.selectedCuts,
                        selectedTreatments = meta.selectedTreatments,
                        clothStyles = it.clothStyles + restoredStyles,
                        tattoos = meta.tattoos.associateBy { t -> t.zone },
                        exportStatus = Strings.t(it.lang, "exLoaded")
                    )
                }
                persistWardrobePrefs()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        exportStatus = e.message ?: "Failed to load saved look"
                    )
                }
            }
        }
    }

    fun deleteSavedCharacter(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            localStore.delete(id)
            val updated = localStore.listAll()
            _uiState.update { it.copy(savedCharacters = updated) }
        }
    }

    fun setSex(sex: String) {
        val activeLook = _uiState.value.activeLookId?.let { id ->
            CuratedWardrobeCatalog.LOOKS.firstOrNull { it.id == id }
        }
        viewModelScope.launch(Dispatchers.IO) {
            scene.setSex(sex)
            if (activeLook != null) {
                val itemIds = activeLook.itemsForSex(sex)
                scene.applyCuratedOutfit(itemIds, activeLook.colors, activeLook.styles, activeLook.physics)
            }
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setSlider(id: String, value: Float) {
        scene.setSlider(id, value)
        _uiState.update { st ->
            st.copy(values = st.values.toMutableMap().apply { put(id, value) })
        }
    }

    fun setColor(key: String, hex: String) {
        scene.setColor(key, hex)
        _uiState.update {
            when (key) {
                "skin" -> it.copy(skinColor = hex)
                "hairColor" -> it.copy(hairColor = hex)
                "browColor" -> it.copy(browColor = hex)
                "eyeColor" -> it.copy(eyeColor = hex)
                else -> it
            }
        }
    }

    fun setHair(id: String?) {
        _uiState.update { it.copy(isBusy = true, statusMessage = Strings.t(it.lang, "hairLoading")) }
        viewModelScope.launch(Dispatchers.IO) {
            scene.setHair(id)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun selectHairFilter(filter: String) {
        _uiState.update { it.copy(selectedHairFilter = filter) }
    }

    fun setHairStyle(id: String, spec: HairStyleSpec) {
        scene.setHairStyle(id, spec)
        _uiState.update { st ->
            st.copy(hairStyleSpecs = st.hairStyleSpecs.toMutableMap().apply { put(id, spec) })
        }
    }

    fun resetHairStyle(id: String) {
        val st = _uiState.value.hairStyles.firstOrNull { it.id == id }
        val defaultSpec = st?.style ?: st?.variations?.firstOrNull()?.style ?: HairStyleSpec()
        setHairStyle(id, defaultSpec)
    }

    fun setHairCollide(on: Boolean) {
        synchronized(scene.lock) { scene.hairCollideEnabled = on }
        _uiState.update { it.copy(hairCollide = on) }
    }

    fun setBlink(on: Boolean) {
        synchronized(scene.lock) { scene.blinkEnabled = on }
        _uiState.update { it.copy(blink = on) }
    }

    fun setLookMode(mode: String) {
        synchronized(scene.lock) { scene.lookMode = mode }
        _uiState.update { it.copy(lookMode = mode) }
    }

    fun setBreastPhysics(on: Boolean) {
        synchronized(scene.lock) { scene.breastPhysicsEnabled = on }
        _uiState.update { it.copy(breastPhysics = on) }
    }

    fun wearItem(id: String) {
        pushUndo()
        _uiState.update { st ->
            // Mandatory rule: Normal is always default selection when a garment is first added
            val nextFits = st.garmentFits.toMutableMap().apply {
                if (id !in this) put(id, GarmentFitMode.DEFAULT)
            }
            st.copy(
                isBusy = true,
                focusedGarmentId = id,
                activeLookId = null,
                activeTemplateId = null,
                garmentFits = nextFits,
                recentlyViewedIds = (listOf(id) + st.recentlyViewedIds.filterNot { it == id }).take(12),
                statusMessage = Strings.t(st.lang, "clothLoading")
            )
        }
        persistWardrobePrefs()
        viewModelScope.launch(Dispatchers.IO) {
            scene.wearItem(id)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun removeOutfitItem(id: String) {
        pushUndo()
        if (scene.selectedGarmentId == id) {
            scene.selectedGarmentId = null
        }
        _uiState.update {
            it.copy(
                selectedGarmentId = if (it.selectedGarmentId == id) null else it.selectedGarmentId,
                activeLookId = null,
                activeTemplateId = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            scene.removeItem(id)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun takeOffSlot(slot: String) {
        viewModelScope.launch(Dispatchers.IO) {
            scene.takeOffSlot(slot)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setUnderwear(on: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            scene.setUnderwear(on)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setClothColor(id: String, primary: String? = null, secondary: String? = null) {
        scene.setClothColor(id, primary, secondary)
        syncStateFromScene()
    }

    fun setClothEnabled(on: Boolean) {
        synchronized(scene.lock) { scene.clothEnabled = on }
        _uiState.update { it.copy(clothEnabled = on) }
    }

    fun setWindStrength(w: Float) {
        synchronized(scene.lock) { scene.windStrength = w }
        _uiState.update { it.copy(windStrength = w) }
    }

    fun setShirtStyle(id: String, spec: GarmentStyleSpec) {
        baseCutCache[id] = spec
        scene.setGarmentStyle(id, spec)
        _uiState.update { st ->
            st.copy(clothStyles = st.clothStyles.toMutableMap().apply { put(id, spec) })
        }
    }

    fun applyCutPreset(id: String, cut: String) {
        val current = _uiState.value.clothStyles[id] ?: GarmentStyleSpec()
        val preset = GarmentStyler.presetForCut(cut, current)
        setShirtStyle(id, preset)
    }

    fun setInteractionMode(mode: ClothInteractionMode) {
        scene.interactionMode = mode
        _uiState.update { it.copy(interactionMode = mode) }
    }

    fun setGarmentPhysics(id: String, spec: GarmentPhysicsSpec) {
        scene.setGarmentPhysics(id, spec)
        _uiState.update { st ->
            st.copy(clothPhysics = st.clothPhysics.toMutableMap().apply { put(id, spec) })
        }
    }

    fun releaseAllClothPins(id: String? = null) {
        scene.releaseAllPins(id)
        syncRuntimeStats()
    }

    fun restoreClothPins(id: String? = null) {
        scene.restoreDefaultPins(id)
        syncRuntimeStats()
    }

    fun relaxCloth(id: String? = null) {
        scene.relaxCloth(id)
    }

    fun resetClothDrape() {
        scene.resetClothDrape()
        syncRuntimeStats()
    }

    fun applyCuratedLook(look: CuratedLook) {
        if (!scene.ready) return
        val sex = _uiState.value.sex
        val itemIds = look.itemsForSex(sex)
        _uiState.update {
            it.copy(
                isBusy = true,
                activeLookId = look.id,
                focusedGarmentId = itemIds.firstOrNull(),
                statusMessage = Strings.t(it.lang, "clothLoading")
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            scene.applyCuratedOutfit(
                ids = itemIds,
                colors = look.colors,
                styles = look.styles,
                physics = look.physics
            )
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun playClip(clip: String?) {
        scene.playClip(clip)
        syncRuntimeStats()
    }

    fun togglePause() {
        scene.togglePause()
        syncRuntimeStats()
    }

    fun triggerJump() {
        scene.triggerJump()
        syncRuntimeStats()
    }

    fun setAnimSpeed(speed: Float) {
        scene.setAnimSpeed(speed)
        _uiState.update { it.copy(animSpeed = speed) }
    }

    fun setIdleVary(on: Boolean) {
        synchronized(scene.lock) { scene.idleVaryEnabled = on }
        _uiState.update { it.copy(idleVary = on) }
    }

    fun setTurntableEnabled(enabled: Boolean) {
        scene.turntableEnabled = enabled
        _uiState.update { it.copy(turntableEnabled = enabled) }
    }

    fun toggleTurntable() {
        setTurntableEnabled(!_uiState.value.turntableEnabled)
    }

    fun setTattoo(selection: TattooSelection) {
        scene.setTattoo(selection)
        _uiState.update { st ->
            st.copy(tattoos = st.tattoos + (selection.zone to selection))
        }
        persistWardrobePrefs()
    }

    fun removeTattoo(zone: TattooZone) {
        scene.removeTattoo(zone)
        _uiState.update { st ->
            st.copy(tattoos = st.tattoos - zone)
        }
        persistWardrobePrefs()
    }

    fun clearTattoos() {
        scene.clearTattoos()
        _uiState.update { it.copy(tattoos = emptyMap()) }
        persistWardrobePrefs()
    }

    fun resetAll() {
        scene.selectedGarmentId = null
        _uiState.update {
            it.copy(
                isBusy = true,
                selectedGarmentId = null,
                statusMessage = Strings.t(it.lang, "loading")
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            scene.resetAll()
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun updateExportOptions(transform: (ExportOptions) -> ExportOptions) {
        _uiState.update { it.copy(exportOptions = transform(it.exportOptions)) }
    }

    fun generateShareCode(): String {
        val code = SettingsCodec.encodeSettingsParam(scene.currentSettings())
        _uiState.update { it.copy(shareCode = code, exportStatus = Strings.t(it.lang, "exCopied")) }
        return code
    }

    fun buildSettingsJson(): String = SettingsCodec.toJson(scene.currentSettings(), pretty = true)

    fun importSettingsFromBytes(fileName: String, bytes: ByteArray) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val settings = if (fileName.endsWith(".glb", ignoreCase = true)) {
                    val (json, _) = GlbPack.parseGlb(bytes)
                    val extras = json["extras"] ?: throw IllegalArgumentException("No extras in GLB")
                    val cc = SettingsCodec.settingsFromJsonElement(extras)
                    SettingsCodec.parseSettingsJson(cc.toString(), CharacterModel.SLIDER_IDS)
                } else {
                    SettingsCodec.parseSettingsJson(bytes.decodeToString(), CharacterModel.SLIDER_IDS)
                }
                scene.applySettings(settings)
                syncStateFromScene(status = null, isBusy = false)
                _uiState.update { it.copy(exportStatus = Strings.t(it.lang, "exLoaded")) }
            } catch (e: Exception) {
                _uiState.update { it.copy(exportStatus = e.message ?: "Failed to load settings") }
            }
        }
    }

    fun importShareCode(raw: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val settings = SettingsCodec.decodeSettingsParam(raw, CharacterModel.SLIDER_IDS)
                scene.applySettings(settings)
                syncStateFromScene(status = null, isBusy = false)
                _uiState.update { it.copy(exportStatus = Strings.t(it.lang, "exLoaded")) }
            } catch (e: Exception) {
                _uiState.update { it.copy(exportStatus = e.message ?: "Invalid share code") }
            }
        }
    }

    fun exportGlb(onResult: (String, ByteArray) -> Unit) {
        val opts = SettingsCodec.normalizeExportOptions(_uiState.value.exportOptions)
        _uiState.update {
            it.copy(
                isExporting = true,
                exportProgress = 0.02f,
                exportStatus = Strings.t(it.lang, "exBusy")
            )
        }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val bytes = scene.exportGlb(opts, textureProcessor) { frac, msg ->
                    _uiState.update { it.copy(exportProgress = frac, exportStatus = msg) }
                }
                val fileName = SettingsCodec.exportFileName(_uiState.value.sex, opts)
                val sizeLabel = if (bytes.size > 1048576) {
                    String.format("%.1f MB", bytes.size / 1048576f)
                } else {
                    "${bytes.size / 1024} kB"
                }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 1f,
                        exportStatus = "${Strings.t(it.lang, "exDone")}: $fileName ($sizeLabel)"
                    )
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onResult(fileName, bytes)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportStatus = "Export failed: ${e.message ?: e}"
                    )
                }
            }
        }
    }
}
