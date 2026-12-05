package com.occaecat.hush.heymelody

/** A model to list on the add screen: a catalog entry with a name, or a brand's catch-all for names it does not know. */
data class HeyMelodyModel(val id: String, val name: String, val brand: HeyMelodyBrand, val entry: HeyMelodyEntry?, val matches: (String) -> Boolean)

object HeyMelodyModels {
    private fun slug(name: String) = name.lowercase().replace("+", " plus").replace(Regex("[^a-z0-9]+"), "-").trim('-')

    /** realme models named by Gadgetbridge; their layout comes from the product id once connected. */
    private val REALME_NAMES = listOf("realme Buds Air 5 Pro", "realme Buds Air6 Pro", "realme Buds T100", "realme Buds T110", "realme Buds T200", "realme Buds T300")

    private val PREFIX = mapOf(
        HeyMelodyBrand.ONEPLUS to listOf("oneplus"),
        HeyMelodyBrand.OPPO to listOf("oppo enco", "enco "),
        HeyMelodyBrand.REALME to listOf("realme buds"),
    )

    fun of(brand: HeyMelodyBrand): List<HeyMelodyModel> {
        val named = if (brand == HeyMelodyBrand.REALME) REALME_NAMES.map { name ->
            HeyMelodyModel(slug(name), name, brand, null) { it.trim().equals(name, ignoreCase = true) }
        } else HeyMelodyEntry.catalog
            // Chinese-market variants carry the same name with a suffix in Chinese: the plain one is listed.
            .filter { it.brand == brand && it.name.isNotEmpty() && it.name.all { c -> c.code < 128 } }
            .distinctBy { it.name.lowercase() }
            .map { e -> HeyMelodyModel(slug(e.name), e.name, brand, e) { it.trim().equals(e.name, ignoreCase = true) } }
        val known = named.map { it.name.lowercase() }.toSet()
        val label = when (brand) { HeyMelodyBrand.ONEPLUS -> "OnePlus"; HeyMelodyBrand.OPPO -> "OPPO"; HeyMelodyBrand.REALME -> "realme" }
        val other = HeyMelodyModel("other", "Other $label earbuds", brand, null) { name ->
            val n = name.trim().lowercase()
            n !in known && PREFIX.getValue(brand).any { n.startsWith(it) } && (n.contains("buds") || n.contains("enco"))
        }
        return named.sortedBy { it.name.lowercase() } + other
    }

    /** What a demo of [model] runs on: its own entry, or a catalog entry of the brand with the right layout. */
    fun demoEntry(model: HeyMelodyModel): HeyMelodyEntry = model.entry
        ?: HeyMelodyEntry.catalog.first { it.brand == model.brand && it.modeTypes.size >= 3 && it.features != null && it.eqPresets.isNotEmpty() || (model.brand == HeyMelodyBrand.REALME && it.brand == HeyMelodyBrand.REALME && it.modeTypes.size >= 3) }
}

/** The attribution every brand on this protocol shows in About (the data's licences ask for it). */
const val HEYMELODY_NOTICE = "Protocol and model data: BudsControl by amarsakore (MIT), the oppo-pods plugin by osp54 (MIT) and " +
    "RawS-Music's HeyMelody device profiles (Apache License 2.0); Gadgetbridge (AGPL-3.0) was read for facts only."
