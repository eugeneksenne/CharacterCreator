package com.example.core.character

import kotlinx.serialization.Serializable
import kotlin.math.max

@Serializable
data class JointsSidecar(
    val version: Int = 1,
    val rig: String = "game_engine",
    val bones: Map<String, List<Float>> = emptyMap(),
    val morphs: Map<String, Map<String, List<Float>>> = emptyMap()
)

data class SliderDef(
    val id: String,
    val minMorph: String,
    val maxMorph: String,
    val default: Float = 0f
)

object CharacterModel {
    const val SEX_MALE: Float = 1f
    const val SEX_FEMALE: Float = -1f

    val BODY_SLIDERS: List<SliderDef> = listOf(
        SliderDef("age", "age_child", "age_old"),
        SliderDef("height", "height_short", "height_tall"),
        SliderDef("weight", "weight_min", "weight_max"),
        SliderDef("muscle", "muscle_min", "muscle_max"),
        SliderDef("proportions", "proportions_ideal", "proportions_uncommon")
    )

    val BREAST_SLIDERS: List<SliderDef> = listOf(
        SliderDef("breastSize", "breast_cup_min", "breast_cup_max"),
        SliderDef("breastFirmness", "breast_firm_min", "breast_firm_max"),
        SliderDef("breastHeight", "bdet_breast_height_decr", "bdet_breast_height_incr"),
        SliderDef("breastSpacing", "bdet_breast_dist_decr", "bdet_breast_dist_incr"),
        SliderDef("breastProjection", "bdet_breast_point_decr", "bdet_breast_point_incr")
    )

    val FACE_SLIDERS: List<SliderDef> = listOf(
        SliderDef("noseWidth", "face_nose_width_decr", "face_nose_width_incr"),
        SliderDef("noseLength", "face_nose_length_decr", "face_nose_length_incr"),
        SliderDef("noseHeight", "face_nose_height_decr", "face_nose_height_incr"),
        SliderDef("jawWidth", "face_jaw_width_decr", "face_jaw_width_incr"),
        SliderDef("chin", "face_chin_decr", "face_chin_incr"),
        SliderDef("cheekbones", "face_cheekbones_decr", "face_cheekbones_incr"),
        SliderDef("eyeSize", "face_eye_size_decr", "face_eye_size_incr"),
        SliderDef("eyeSpacing", "face_eye_spacing_decr", "face_eye_spacing_incr"),
        SliderDef("eyeTilt", "face_eye_tilt_decr", "face_eye_tilt_incr"),
        SliderDef("lips", "face_lips_decr", "face_lips_incr"),
        SliderDef("mouthWidth", "face_mouth_width_decr", "face_mouth_width_incr"),
        SliderDef("earSize", "face_ear_size_decr", "face_ear_size_incr"),
        SliderDef("forehead", "face_forehead_decr", "face_forehead_incr")
    )

    val SLIDER_IDS: List<String> = buildList {
        add("gender")
        BODY_SLIDERS.forEach { add(it.id) }
        BREAST_SLIDERS.forEach { add(it.id) }
        FACE_SLIDERS.forEach { add(it.id) }
    }

    val CORRECTIVES: List<Triple<String, String, String>> = listOf(
        Triple("corr_gender_female__age_child", "gender_female", "age_child"),
        Triple("corr_gender_female__age_old", "gender_female", "age_old"),
        Triple("corr_gender_male__age_child", "gender_male", "age_child"),
        Triple("corr_gender_male__age_old", "gender_male", "age_old"),

        Triple("corr_weight_min__muscle_min", "weight_min", "muscle_min"),
        Triple("corr_weight_min__muscle_max", "weight_min", "muscle_max"),
        Triple("corr_weight_max__muscle_min", "weight_max", "muscle_min"),
        Triple("corr_weight_max__muscle_max", "weight_max", "muscle_max"),

        Triple("corr_gender_female__muscle_min", "gender_female", "muscle_min"),
        Triple("corr_gender_female__muscle_max", "gender_female", "muscle_max"),
        Triple("corr_gender_male__muscle_min", "gender_male", "muscle_min"),
        Triple("corr_gender_male__muscle_max", "gender_male", "muscle_max"),

        Triple("corr_gender_female__weight_min", "gender_female", "weight_min"),
        Triple("corr_gender_female__weight_max", "gender_female", "weight_max"),
        Triple("corr_gender_male__weight_min", "gender_male", "weight_min"),
        Triple("corr_gender_male__weight_max", "gender_male", "weight_max"),

        Triple("corr_breast_cup_min__breast_firm_min", "breast_cup_min", "breast_firm_min"),
        Triple("corr_breast_cup_min__breast_firm_max", "breast_cup_min", "breast_firm_max"),
        Triple("corr_breast_cup_max__breast_firm_min", "breast_cup_max", "breast_firm_min"),
        Triple("corr_breast_cup_max__breast_firm_max", "breast_cup_max", "breast_firm_max"),

        Triple("corr_breast_cup_min__age_child", "breast_cup_min", "age_child"),
        Triple("corr_breast_cup_min__age_old", "breast_cup_min", "age_old"),
        Triple("corr_breast_cup_max__age_child", "breast_cup_max", "age_child"),
        Triple("corr_breast_cup_max__age_old", "breast_cup_max", "age_old"),

        Triple("corr_breast_cup_min__muscle_min", "breast_cup_min", "muscle_min"),
        Triple("corr_breast_cup_min__muscle_max", "breast_cup_min", "muscle_max"),
        Triple("corr_breast_cup_max__muscle_min", "breast_cup_max", "muscle_min"),
        Triple("corr_breast_cup_max__muscle_max", "breast_cup_max", "muscle_max"),

        Triple("corr_breast_firm_min__age_child", "breast_firm_min", "age_child"),
        Triple("corr_breast_firm_min__age_old", "breast_firm_min", "age_old"),
        Triple("corr_breast_firm_max__age_child", "breast_firm_max", "age_child"),
        Triple("corr_breast_firm_max__age_old", "breast_firm_max", "age_old")
    )

    val DEFAULT_TINTS: Map<String, String> = mapOf(
        "skin" to "#dfbaa3",
        "hairColor" to "#3b2820",
        "browColor" to "#2f201a",
        "eyeColor" to "#557799",
        "lashes" to "#181414"
    )

    fun defaultValues(): MutableMap<String, Float> {
        val m = LinkedHashMap<String, Float>(SLIDER_IDS.size)
        m["gender"] = SEX_MALE
        for (s in BODY_SLIDERS) m[s.id] = s.default
        for (s in BREAST_SLIDERS) m[s.id] = s.default
        for (s in FACE_SLIDERS) m[s.id] = s.default
        return m
    }

    fun genderOfSex(sex: String?): Float? = when (sex?.lowercase()) {
        "male" -> SEX_MALE
        "female" -> SEX_FEMALE
        else -> null
    }

    fun sexOf(values: Map<String, Float>): String =
        if ((values["gender"] ?: SEX_MALE) < 0f) "female" else "male"

    fun breastGate(values: Map<String, Float>): Float {
        val g = (values["gender"] ?: SEX_MALE).coerceIn(-1f, 1f)
        val female = max(0f, -g)
        val child = max(0f, -(values["age"] ?: 0f).coerceIn(-1f, 1f))
        return female * (1f - child)
    }

    fun areolaStrength(gender: Float): Float =
        0.7f * ((gender.coerceIn(-1f, 1f) + 1f) * 0.5f)

    fun sliderInfluences(values: Map<String, Float>): Map<String, Float> {
        val out = LinkedHashMap<String, Float>(88)
        val g = (values["gender"] ?: SEX_MALE).coerceIn(-1f, 1f)
        out["gender_female"] = max(0f, -g)
        out["gender_male"] = max(0f, g)

        for (s in BODY_SLIDERS) {
            val v = (values[s.id] ?: s.default).coerceIn(-1f, 1f)
            out[s.minMorph] = max(0f, -v)
            out[s.maxMorph] = max(0f, v)
        }
        val gate = breastGate(values)
        for (s in BREAST_SLIDERS) {
            val v = (values[s.id] ?: s.default).coerceIn(-1f, 1f)
            out[s.minMorph] = max(0f, -v) * gate
            out[s.maxMorph] = max(0f, v) * gate
        }
        for (s in FACE_SLIDERS) {
            val v = (values[s.id] ?: s.default).coerceIn(-1f, 1f)
            out[s.minMorph] = max(0f, -v)
            out[s.maxMorph] = max(0f, v)
        }
        for ((corr, a, b) in CORRECTIVES) {
            out[corr] = (out[a] ?: 0f) * (out[b] ?: 0f)
        }
        return out
    }

    fun materialRole(matName: String?): String? {
        val n = matName?.trim()?.lowercase() ?: return null
        return when {
            n == "skin" || n.startsWith("skin_") -> "skin"
            n == "hair" || n.startsWith("hair_") || n.endsWith("_hair") -> "hair"
            n == "eyebrow" || n == "eyebrows" || n.startsWith("brow") -> "brows"
            n == "eyelash" || n == "eyelashes" || n.startsWith("lash") -> "lashes"
            n in setOf("eye", "eyes", "iris", "cornea", "sclera") -> "eyes"
            n == "teeth" -> "teeth"
            n == "tongue" -> "tongue"
            else -> null
        }
    }

    fun sanitizeNodeName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9_.-]+"), "_").trim('_')
}
