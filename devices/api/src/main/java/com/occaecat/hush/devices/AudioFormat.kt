package com.occaecat.hush.devices

/**
 * An audio codec or Bluetooth audio profile Hush can name, for the codec chip and the device details.
 *
 * Text marks only. The official logos of every entry with an [owner] are licensed to the makers of certified
 * products (Sony's LDAC programme, Qualcomm's aptX programme, the Bluetooth SIG's trademark licence for members with
 * qualified products), which an independent app is not; SBC has no logo at all. Naming a format in plain text to
 * say what the headphones are using is fine, with the attribution in About ([trademarkNotice]).
 */
enum class AudioFormat(
    /** The name as its owner writes it. */
    val label: String,
    /** What it is, for the details page. */
    val summary: String,
    /** Who owns the name as a trademark; null for names nobody claims. */
    val owner: String? = null,
) {
    SBC("SBC", "Bluetooth's baseline codec"),
    AAC("AAC", "Advanced Audio Coding"),
    LDAC("LDAC", "High-resolution codec, up to 990 kbps", "Sony Group Corporation"),
    APTX("aptX", "Low-delay codec, 352 kbps", QUALCOMM),
    APTX_HD("aptX HD", "24-bit codec, 576 kbps", QUALCOMM),
    APTX_ADAPTIVE("aptX Adaptive", "Variable bitrate codec", QUALCOMM),
    APTX_LOSSLESS("aptX Lossless", "CD-quality lossless codec", QUALCOMM),
    LHDC("LHDC", "High-resolution codec, up to 900 kbps", "Savitech Corp."),
    LC3("LC3", "LE Audio's codec", BLUETOOTH_SIG),
    LE_AUDIO("LE Audio", "Bluetooth Low Energy audio", BLUETOOTH_SIG);

    companion object {
        /** The format a label names, however it is spelled ("aptX HD", "APTX_HD", "aptx-hd"); null when unknown. */
        fun of(label: String?): AudioFormat? {
            val key = label?.lowercase()?.filter { it.isLetterOrDigit() }?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it.label.lowercase().filter(Char::isLetterOrDigit) == key || it.name.lowercase().replace("_", "") == key }
        }

        /** One sentence per owner, in the order the formats are declared: the attribution About shows. */
        val trademarkNotice: String
            get() = entries.filter { it.owner != null }.groupBy { it.owner!! }.entries.joinToString(" ") { (owner, formats) ->
                val names = formats.map { it.label }
                val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + " and " + names.last()
                "$list ${if (names.size == 1) "is a trademark" else "are trademarks"} of $owner."
            }
    }
}

private const val QUALCOMM = "Qualcomm Technologies International, Ltd."
private const val BLUETOOTH_SIG = "Bluetooth SIG, Inc."
