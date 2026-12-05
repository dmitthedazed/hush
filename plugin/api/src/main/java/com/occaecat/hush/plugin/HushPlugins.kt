package com.occaecat.hush.plugin

/**
 * The contract between Hush and its plugins.
 *
 * A plugin is a separate APK with one exported service:
 *
 * ```xml
 * <service android:name=".MyPlugin" android:exported="true"
 *     android:permission="com.occaecat.hush.permission.BIND_PLUGIN">
 *     <intent-filter><action android:name="com.occaecat.hush.plugin.PLUGIN" /></intent-filter>
 *     <meta-data android:name="com.occaecat.hush.plugin.API" android:value="1" />
 *     <meta-data android:name="com.occaecat.hush.plugin.PERMISSIONS" android:value="read_state,set_noise" />
 *     <meta-data android:name="com.occaecat.hush.plugin.DESCRIPTION" android:value="What it is for" />
 * </service>
 * ```
 *
 * Hush finds it by the action, shows the user what it asks for, and binds it only after they switch it on. The
 * bind permission is a signature permission Hush declares, so nobody but Hush can bind a plugin; the plugin itself
 * can be signed by anyone, which is why Hush pins its signing certificate at the moment of consent and asks again
 * when it changes. Nothing of the plugin is ever loaded into Hush's process.
 */
object HushPlugins {
    /** Bumped when the vocabulary grows; a plugin states the lowest version it needs. */
    const val API_VERSION = 1

    const val HUSH_PACKAGE = "com.occaecat.hush"
    const val ACTION_PLUGIN = "com.occaecat.hush.plugin.PLUGIN"
    const val PERMISSION_BIND = "com.occaecat.hush.permission.BIND_PLUGIN"

    const val META_API = "com.occaecat.hush.plugin.API"
    const val META_PERMISSIONS = "com.occaecat.hush.plugin.PERMISSIONS"
    const val META_DESCRIPTION = "com.occaecat.hush.plugin.DESCRIPTION"

    /**
     * A plugin whose own process was started by somebody else (a system app querying its provider) sends this
     * explicit broadcast to Hush to be bound. It carries nothing and grants nothing: Hush only binds the plugins the
     * user enabled.
     */
    const val ACTION_WAKE = "com.occaecat.hush.plugin.WAKE"

    /** Opens Hush's quick panel for the current device (an exported activity; no data in or out). */
    const val ACTION_PANEL = "com.occaecat.hush.action.DEVICE_PANEL"
}

/**
 * What a plugin may be allowed. A plugin lists the ids it wants in its manifest; the user sees them before switching
 * the plugin on; Hush refuses everything else. Deliberately missing, for every plugin: the raw headphone channel,
 * switching the headphones off, and firmware.
 */
enum class PluginPermission(val id: String, val summary: String) {
    READ_STATE("read_state", "See your headphones' name, connection, battery, noise mode and scenes"),
    DEVICE_IDENTITY("device_identity", "See your headphones' Bluetooth address"),
    SET_NOISE("set_noise", "Switch the noise control mode"),
    SET_TOGGLES("set_toggles", "Flip the quick switches your headphones offer"),
    SCENES("scenes", "Turn your scenes on and off"),
    CONNECTION("connection", "Connect and disconnect the headphones' controls"),
    VOLUME("volume", "Change the volume");

    companion object {
        fun of(id: String): PluginPermission? = entries.firstOrNull { it.id == id.trim() }

        /** The known ids of a manifest value ("read_state, set_noise"); unknown ones are dropped, never granted. */
        fun parse(list: String?): Set<PluginPermission> = list.orEmpty().split(',').mapNotNull(::of).toSet()

        /** Ids in [list] this Hush doesn't know (a plugin built for a newer API), shown to the user as unsupported. */
        fun unknown(list: String?): List<String> = list.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() && of(it) == null }
    }
}

/** Event types of [IHushPlugin.onEvent]. The snapshot that comes with each is the state after it. */
object PluginEvent {
    /** Anything in the snapshot changed. */
    const val STATE = "state"
    /** The controls of a device came up. */
    const val CONNECTED = "connected"
    const val DISCONNECTED = "disconnected"
    /** The battery fell to the low mark (once per drop). */
    const val BATTERY_LOW = "battery_low"
    /** Another noise mode is active, whoever switched it. */
    const val NOISE_CHANGED = "noise_changed"
    /** A scene went on or off. */
    const val SCENE_CHANGED = "scene_changed"
    /** The current device is another one (or none). */
    const val DEVICE_CHANGED = "device_changed"
}
