package com.occaecat.hush.nothing

import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** Nothing and CMF earbuds over their RFCOMM control channel (docs/NOTHING.md). */
object NothingModule : KitModule(
    id = "nothing",
    brand = "Nothing",
    notice = "Hush is independent and is not made, endorsed or supported by Nothing. Nothing, Ear, CMF and Nothing X are " +
        "trademarks of Nothing Technology Limited. Protocol facts come from Gadgetbridge (AGPL-3.0); no code was taken.",
    kitModels = NothingModel.entries.map { model ->
        KitModel(model.id, model.label, matches = { NothingModel.forName(it) == model },
            driver = { NothingDriver(model) }, demo = { NothingDemo(model) },
            group = if (model.label.startsWith("CMF")) "CMF" else "Nothing", makerApp = "Nothing X")
    },
)
