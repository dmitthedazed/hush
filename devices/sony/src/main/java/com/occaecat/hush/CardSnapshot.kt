package com.occaecat.hush

import com.occaecat.hush.mdr.AmbientMode

/** The part of [HeadphonesState] that the notification and the quick panel show. */
data class CardSnapshot(
    val address: String?,
    val name: String?,
    val connected: Boolean,
    val connecting: Boolean,
    val battery: Int?,
    val charging: Boolean,
    val mode: AmbientMode?,
) {
    constructor(s: HeadphonesState) : this(
        address = s.address,
        name = s.displayName,
        connected = s.phase == Phase.CONNECTED,
        connecting = s.phase == Phase.CONNECTING || s.phase == Phase.RECONNECTING,
        battery = s.battery,
        charging = s.charging,
        mode = s.ncAsm?.mode,
    )
}
