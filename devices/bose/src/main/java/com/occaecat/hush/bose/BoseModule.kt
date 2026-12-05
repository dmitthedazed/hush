package com.occaecat.hush.bose

import com.occaecat.hush.bmap.BoseDemo
import com.occaecat.hush.bmap.BoseDriver
import com.occaecat.hush.bmap.BoseModel
import com.occaecat.hush.kit.KitForm
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** Bose headphones and earbuds over BMAP (docs/BOSE.md). */
object BoseModule : KitModule(
    id = "bose",
    brand = "Bose",
    notice = "Hush is independent and is not made, endorsed or supported by Bose. Bose, QuietComfort and Bose Music are trademarks " +
        "of Bose Corporation. Protocol knowledge from bosectl by Aaron Bockelie (MIT) and earshot (MIT, Earshot contributors).",
    kitModels = BoseModel.entries.map { model ->
        KitModel(model.id, model.label, matches = { BoseModel.forName(it) == model },
            driver = { BoseDriver(model) }, demo = { BoseDemo(model) },
            form = if (model.earbuds) KitForm.EARBUDS else KitForm.HEADPHONES, makerApp = "Bose")
    },
)
