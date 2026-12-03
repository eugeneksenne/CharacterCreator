package com.example.core.simulation

import com.example.core.character.BodyCollidersJson
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlin.math.max

data class ClothCapsuleDef(
    val name: String,
    val from: String,
    val to: String,
    val t0: Float,
    val t1: Float,
    val radius: Float,
    val clothLimit: String?,
    val radiusMorphs: Map<String, Float>
)

object ClothColliders {
    fun clothColliderDefs(json: BodyCollidersJson?): List<ClothCapsuleDef> {
        if (json == null) return emptyList()
        val set = json.cloth?.capsules
        if (!set.isNullOrEmpty()) {
            val mapped = set.map { c ->
                val lim = when (val el = c.clothLimit) {
                    is JsonPrimitive -> when {
                        el.booleanOrNull == true -> "arms"
                        el.isString -> el.content
                        else -> null
                    }
                    else -> null
                } ?: if (c.name.startsWith("thigh") || c.name.startsWith("calf")) "thighs" else null
                ClothCapsuleDef(
                    name = c.name,
                    from = c.from,
                    to = c.to,
                    t0 = c.t0 ?: 0f,
                    t1 = c.t1 ?: 1f,
                    radius = c.radius,
                    clothLimit = lim,
                    radiusMorphs = c.radiusMorphs
                )
            }
            // Resolve external limb colliders (arms/hands) before core torso/hips/legs so hanging arms
            // cannot drive garment vertices inward through covered torso, hip, or thigh capsules.
            return mapped.sortedBy { if (it.clothLimit == "arms") 0 else 1 }
        }
        return json.capsules.filter { !it.sphere }.map { c ->
            ClothCapsuleDef(
                name = c.name,
                from = c.from,
                to = c.to,
                t0 = 0f,
                t1 = 1f,
                radius = c.radius,
                clothLimit = null,
                radiusMorphs = c.radiusMorphs
            )
        }
    }

    fun limitFlags(defs: List<ClothCapsuleDef>, groups: String = "arms,hips"): ByteArray {
        val gs = groups.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return ByteArray(defs.size) { k ->
            val cl = defs[k].clothLimit
            if (cl != null && cl in gs) 1.toByte() else 0.toByte()
        }
    }

    fun evalColliders(
        out: FloatArray,
        defs: List<ClothCapsuleDef>,
        jointPos: (String) -> FloatArray?,
        influences: Map<String, Float>,
        scale: Float = 1f
    ): FloatArray {
        for (k in defs.indices) {
            val d = defs[k]
            val a = jointPos(d.from)
            val b = jointPos(d.to)
            val o = 7 * k
            if (a == null || b == null) {
                for (i in 0 until 7) out[o + i] = 0f
                out[o + 1] = -100f
                out[o + 4] = -100f
                continue
            }
            for (c in 0 until 3) {
                out[o + c] = a[c] + (b[c] - a[c]) * d.t0
                out[o + 3 + c] = a[c] + (b[c] - a[c]) * d.t1
            }
            var r = d.radius
            for ((m, dr) in d.radiusMorphs) {
                r += (influences[m] ?: 0f) * dr
            }
            out[o + 6] = max(0.005f, r * scale)
        }
        return out
    }
}
