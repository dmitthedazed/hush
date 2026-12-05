package com.occaecat.hush.plugin;

/**
 * What Hush offers a plugin. Handed to the plugin when Hush binds it; every call is checked against the permissions
 * the user granted that plugin. There is no call for the raw headphone channel, power-off or firmware.
 */
interface IHushHost {
    /** The plugin API version Hush speaks (HushPlugins.API_VERSION). */
    int apiVersion();

    /** The current device as JSON (PluginSnapshot), or null when there is none or "read_state" was not granted. */
    String state();

    /** Runs one action (PluginAction as JSON). Returns {"ok":true} or {"ok":false,"error":"…"}. */
    String perform(String action);
}
