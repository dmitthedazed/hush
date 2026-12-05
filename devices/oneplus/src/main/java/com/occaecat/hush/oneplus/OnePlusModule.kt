package com.occaecat.hush.oneplus

import com.occaecat.hush.heymelody.HeyMelodyBrand
import com.occaecat.hush.heymelody.HeyMelodyDemo
import com.occaecat.hush.heymelody.HeyMelodyDriver
import com.occaecat.hush.heymelody.HeyMelodyModels
import com.occaecat.hush.heymelody.HEYMELODY_NOTICE
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** OnePlus earbuds over the HeyMelody channel they share with their sister brands (docs/HEYMELODY.md). */
object OnePlusModule : KitModule(
    id = "oneplus",
    brand = "OnePlus",
    notice = "Hush is independent and is not made, endorsed or supported by OnePlus. OnePlus and Nord are trademarks of OnePlus Technology (Shenzhen) Co., Ltd. " + HEYMELODY_NOTICE,
    kitModels = HeyMelodyModels.of(HeyMelodyBrand.ONEPLUS).map { model ->
        KitModel(model.id, model.name, matches = model.matches,
            driver = { HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, model.entry) }, demo = { HeyMelodyDemo(HeyMelodyModels.demoEntry(model)) },
            makerApp = "OnePlus Buds",
            note = if (model.id == "other") "Not tested on hardware; features are read from the earbuds" else KitModel.UNTESTED)
    },
)
