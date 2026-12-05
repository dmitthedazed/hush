package com.occaecat.hush.huawei

import com.occaecat.hush.freebuds.FreeBudsDemo
import com.occaecat.hush.freebuds.FreeBudsDriver
import com.occaecat.hush.freebuds.HuaweiModel
import com.occaecat.hush.kit.KitForm
import com.occaecat.hush.kit.KitModel
import com.occaecat.hush.kit.KitModule

/** Huawei FreeBuds, FreeLace and FreeClip, and the Honor Earbuds 2 family (docs/HUAWEI.md). */
object HuaweiModule : KitModule(
    id = "huawei",
    brand = "Huawei",
    notice = "Hush is independent and is not made, endorsed or supported by Huawei or Honor. HUAWEI, FreeBuds, FreeLace, FreeClip " +
        "and AI Life are trademarks of Huawei Technologies Co., Ltd.; HONOR is a trademark of Honor Device Co., Ltd. Protocol facts " +
        "come from OpenFreebuds (GPL-3.0) and Gadgetbridge (AGPL-3.0); no code was taken.",
    kitModels = HuaweiModel.entries.map { model ->
        KitModel(model.id, model.label, matches = { HuaweiModel.forName(it) == model },
            driver = { FreeBudsDriver(model) }, demo = { FreeBudsDemo(model) },
            form = if (model == HuaweiModel.FREEBUDS_STUDIO) KitForm.HEADPHONES else KitForm.EARBUDS,
            group = if (model.label.startsWith("HONOR")) "Honor" else null, makerApp = "AI Life")
    },
)
