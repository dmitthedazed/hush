package com.occaecat.hush

import com.occaecat.hush.apple.AppleModule
import com.occaecat.hush.bose.BoseModule
import com.occaecat.hush.devices.DeviceModule
import com.occaecat.hush.devices.Shell
import com.occaecat.hush.huawei.HuaweiModule
import com.occaecat.hush.jabra.JabraModule
import com.occaecat.hush.nothing.NothingModule
import com.occaecat.hush.oneplus.OnePlusModule
import com.occaecat.hush.oppo.OppoModule
import com.occaecat.hush.realme.RealmeModule
import com.occaecat.hush.samsung.SamsungModule
import com.occaecat.hush.sennheiser.SennheiserModule
import com.occaecat.hush.sony.SonyModule
import com.occaecat.hush.soundcore.SoundcoreModule

/**
 * Every brand Hush supports, in the order the add screens list them. Adding a brand = one line here (and its
 * dependency in this module's build file): the phone, TV and watch apps all read this list.
 */
object Brands {
    val all: List<DeviceModule> = listOf(
        SonyModule, AppleModule, JabraModule,
        // Driver-based brands, alphabetically. None of them has run on hardware yet (docs/BRANDS.md).
        BoseModule,
        HuaweiModule,
        NothingModule,
        OnePlusModule,
        OppoModule,
        RealmeModule,
        SamsungModule,
        SennheiserModule,
        SoundcoreModule,
    )

    /** The brands that run in [shell] ([DeviceModule.shells]). */
    fun on(shell: Shell): List<DeviceModule> = all.filter { shell in it.shells }
}
