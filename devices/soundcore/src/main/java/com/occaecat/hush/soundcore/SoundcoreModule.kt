package com.occaecat.hush.soundcore

import com.occaecat.hush.kit.KitForm
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** Anker Soundcore earbuds and headphones on the vendor RFCOMM service (docs/SOUNDCORE.md). */
object SoundcoreModule : KitModule(
    id = "soundcore",
    brand = "Soundcore",
    notice = "Hush is independent and is not made, endorsed or supported by Anker. Anker and Soundcore are trademarks of Anker " +
        "Innovations Limited. Protocol layouts from earshot (MIT, Earshot contributors) and soundcorebridge (MIT); OpenSCQ30 " +
        "(GPL-3.0) and Gadgetbridge (AGPL-3.0) were read for facts only.",
    kitModels = SoundcoreModel.entries.map { model ->
        KitModel(model.id, model.label, matches = { SoundcoreModel.forName(it) == model },
            driver = { SoundcoreDriver(model) }, demo = { SoundcoreDemo(model) },
            form = if (model.headphones) KitForm.HEADPHONES else KitForm.EARBUDS,
            group = if (model.headphones) "Headphones" else "Earbuds", makerApp = "soundcore")
    },
)
