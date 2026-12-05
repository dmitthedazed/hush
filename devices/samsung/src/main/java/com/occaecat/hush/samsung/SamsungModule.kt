package com.occaecat.hush.samsung

import com.occaecat.hush.galaxybuds.BudsModel
import com.occaecat.hush.galaxybuds.GalaxyBudsDemo
import com.occaecat.hush.galaxybuds.GalaxyBudsDriver
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** Samsung Galaxy Buds over their RFCOMM control channel (docs/GALAXY_BUDS.md). */
object SamsungModule : KitModule(
    id = "samsung",
    brand = "Samsung",
    notice = "Hush is independent and is not made, endorsed or supported by Samsung. Samsung, Galaxy Buds and Galaxy Wearable are " +
        "trademarks of Samsung Electronics Co., Ltd. Protocol knowledge builds on budsy by Vedat Kılıç (MIT); Gadgetbridge " +
        "(AGPL-3.0) and GalaxyBudsClient (GPL-3.0) were read for protocol facts only.",
    kitModels = BudsModel.entries.map { model ->
        KitModel(model.id, model.label, matches = { BudsModel.forName(it) == model },
            driver = { GalaxyBudsDriver(model) }, demo = { GalaxyBudsDemo(model) }, makerApp = "Galaxy Wearable")
    },
)
