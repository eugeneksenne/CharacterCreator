package com.example.core.character

object ClothingRules {
    fun isUnderwear(cat: ClothingCatalog, id: String): Boolean {
        val item = cat.items.firstOrNull { it.id == id } ?: return false
        return item.slot in cat.underwearSlots
    }

    fun defaultUnderwear(cat: ClothingCatalog, sex: String): List<String> {
        val known = cat.items.map { it.id }.toSet()
        return cat.defaultUnderwear[sex].orEmpty().filter { it in known }
    }

    fun collidesAsLayer(item: ClothingItem): Boolean =
        item.collidesAsLayer ?: (item.layer > 0)

    private fun slotsOf(item: ClothingItem): Set<String> =
        (item.occupies ?: listOf(item.slot)).toSet()

    fun wearRules(cat: ClothingCatalog, worn: List<String>, id: String): List<String> {
        val byId = cat.items.associateBy { it.id }
        val target = byId[id] ?: return worn
        val targetSlots = slotsOf(target)
        val out = ArrayList<String>(worn.size + 1)
        for (wId in worn) {
            if (wId == id) continue
            val existing = byId[wId] ?: continue
            val slotConflict = slotsOf(existing).any { it in targetSlots }
            val explicitConflict = existing.id in target.conflicts || target.id in existing.conflicts
            if (!slotConflict && !explicitConflict) {
                out.add(wId)
            }
        }
        out.add(id)
        return out
    }

    fun resolveOutfit(cat: ClothingCatalog, ids: List<String>): List<String> {
        val byId = cat.items.associateBy { it.id }
        var cur: List<String> = emptyList()
        for (raw in ids) {
            if (raw !in byId) continue
            cur = wearRules(cat, cur, raw)
        }
        return cur
    }

    fun outfitWithUnderwear(
        cat: ClothingCatalog,
        ids: List<String>?,
        sex: String,
        underwearOn: Boolean
    ): List<String> {
        if (ids != null && ids.isEmpty()) return emptyList()
        val base = ids ?: cat.default
        val hasUw = base.any { isUnderwear(cat, it) }
        val combined = if (underwearOn && !hasUw) {
            defaultUnderwear(cat, sex) + base
        } else {
            base
        }
        return resolveOutfit(cat, combined)
    }

    fun swapUnderwearForSex(cat: ClothingCatalog, worn: List<String>, sex: String): List<String> {
        if (worn.none { isUnderwear(cat, it) }) return worn
        val nonUnderwear = worn.filter { !isUnderwear(cat, it) }
        return resolveOutfit(cat, defaultUnderwear(cat, sex) + nonUnderwear)
    }

    fun hiddenZoneMask(cat: ClothingCatalog, worn: List<String>): Int {
        val byId = cat.items.associateBy { it.id }
        var mask = 0
        for (id in worn) {
            val item = byId[id] ?: continue
            for (z in item.hidesBodyZones) {
                mask = mask or (cat.bodyZones[z] ?: 0)
            }
        }
        return mask
    }

    fun layerHiddenZoneMask(cat: ClothingCatalog, worn: List<String>): Int {
        val byId = cat.items.associateBy { it.id }
        var mask = 0
        for (id in worn) {
            val item = byId[id] ?: continue
            if (!collidesAsLayer(item)) continue
            for (z in item.hidesBodyZones) {
                mask = mask or (cat.bodyZones[z] ?: 0)
            }
        }
        return mask
    }

    fun coveringZoneMask(cat: ClothingCatalog, worn: List<String>, targetId: String): Int {
        val byId = cat.items.associateBy { it.id }
        val target = byId[targetId] ?: return 0
        var mask = 0
        for (id in worn) {
            if (id == targetId) continue
            val other = byId[id] ?: continue
            if (other.layer > target.layer) {
                for (z in other.hidesBodyZones) {
                    mask = mask or (cat.bodyZones[z] ?: 0)
                }
            }
        }
        return mask
    }

    fun filterIndex(indices: IntArray, zones: IntArray?, mask: Int): IntArray {
        if (mask == 0 || zones == null) return indices.copyOf()
        val out = IntArray(indices.size)
        var n = 0
        var i = 0
        while (i + 2 < indices.size) {
            val a = indices[i]
            val b = indices[i + 1]
            val c = indices[i + 2]
            val bits = zones[a] and zones[b] and zones[c]
            if ((bits and mask) == 0) {
                out[n++] = a
                out[n++] = b
                out[n++] = c
            }
            i += 3
        }
        return if (n == out.size) out else out.copyOf(n)
    }
}
