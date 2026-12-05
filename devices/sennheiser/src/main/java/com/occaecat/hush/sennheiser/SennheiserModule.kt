package com.occaecat.hush.sennheiser

import com.occaecat.hush.gaia.SennheiserDemo
import com.occaecat.hush.gaia.SennheiserDriver
import com.occaecat.hush.gaia.SennheiserModel
import com.occaecat.hush.kit.KitForm
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** Sennheiser's 2021 and later headphones and earbuds over GAIA v3 (docs/SENNHEISER.md). */
object SennheiserModule : KitModule(
    id = "sennheiser",
    brand = "Sennheiser",
    notice = "Hush is independent and is not made, endorsed or supported by Sennheiser. Sennheiser, MOMENTUM, ACCENTUM and " +
        "Smart Control are trademarks of Sennheiser electronic SE & Co. KG. Protocol knowledge from earshot (MIT, Earshot " +
        "contributors), momentum4-control (MIT) and momentumctl (MIT).",
    kitModels = SennheiserModel.entries.map { model ->
        KitModel(model.id, model.label, matches = { SennheiserModel.forName(it) == model },
            driver = { SennheiserDriver(model) }, demo = { SennheiserDemo(model) },
            form = if (model.earbuds) KitForm.EARBUDS else KitForm.HEADPHONES, makerApp = "Smart Control")
    },
)
