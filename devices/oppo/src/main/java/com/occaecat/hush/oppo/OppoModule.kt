package com.occaecat.hush.oppo

import com.occaecat.hush.heymelody.HeyMelodyBrand
import com.occaecat.hush.heymelody.HeyMelodyDemo
import com.occaecat.hush.heymelody.HeyMelodyDriver
import com.occaecat.hush.heymelody.HeyMelodyModels
import com.occaecat.hush.heymelody.HEYMELODY_NOTICE
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** OPPO earbuds over the HeyMelody channel they share with their sister brands (docs/HEYMELODY.md). */
object OppoModule : KitModule(
    id = "oppo",
    brand = "OPPO",
    notice = "Hush is independent and is not made, endorsed or supported by OPPO. OPPO, Enco and HeyMelody are trademarks of Guangdong Oppo Mobile Telecommunications Corp., Ltd. " + HEYMELODY_NOTICE,
    kitModels = HeyMelodyModels.of(HeyMelodyBrand.OPPO).map { model ->
        KitModel(model.id, model.name, matches = model.matches,
            driver = { HeyMelodyDriver(HeyMelodyBrand.OPPO, model.entry) }, demo = { HeyMelodyDemo(HeyMelodyModels.demoEntry(model)) },
            makerApp = "HeyMelody",
            note = if (model.id == "other") "Not tested on hardware; features are read from the earbuds" else KitModel.UNTESTED)
    },
)
