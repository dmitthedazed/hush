package com.occaecat.hush.realme

import com.occaecat.hush.heymelody.HeyMelodyBrand
import com.occaecat.hush.heymelody.HeyMelodyDemo
import com.occaecat.hush.heymelody.HeyMelodyDriver
import com.occaecat.hush.heymelody.HeyMelodyModels
import com.occaecat.hush.heymelody.HEYMELODY_NOTICE
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** realme earbuds over the HeyMelody channel they share with their sister brands (docs/HEYMELODY.md). */
object RealmeModule : KitModule(
    id = "realme",
    brand = "realme",
    notice = "Hush is independent and is not made, endorsed or supported by realme. realme and realme Link are trademarks of Realme Chongqing Mobile Telecommunications Corp., Ltd. " + HEYMELODY_NOTICE,
    kitModels = HeyMelodyModels.of(HeyMelodyBrand.REALME).map { model ->
        KitModel(model.id, model.name, matches = model.matches,
            driver = { HeyMelodyDriver(HeyMelodyBrand.REALME, model.entry) }, demo = { HeyMelodyDemo(HeyMelodyModels.demoEntry(model)) },
            makerApp = "realme Link",
            note = if (model.id == "other") "Not tested on hardware; features are read from the earbuds" else KitModel.UNTESTED)
    },
)
