package com.occaecat.hush.devices

/**
 * The app the brand modules are running in. Hush is three apps on one set of brand modules: the phone app draws
 * everything, the TV and watch apps draw a controller's capabilities their own way and leave out what only a phone
 * does (background services, widgets, automation, pages that open other apps).
 *
 * The TV and watch apps set [current] before anything else; a module asks [isPhone] before phone-only work.
 */
enum class Shell {
    PHONE, TV, WATCH;

    val isPhone get() = this == PHONE

    companion object {
        @Volatile var current: Shell = PHONE
    }
}
