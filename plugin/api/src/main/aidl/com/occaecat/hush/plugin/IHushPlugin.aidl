package com.occaecat.hush.plugin;

import com.occaecat.hush.plugin.IHushHost;

/** What a plugin's bound service implements. Only Hush can bind it (HushPlugins.PERMISSION_BIND). */
interface IHushPlugin {
    /** Hush bound the plugin after the user enabled it. grantedPermissions are PluginPermission ids. */
    void onAttach(IHushHost host, int hostApiVersion, in String[] grantedPermissions);

    /** Something happened (PluginEvent type, snapshot as JSON). Sent only with "read_state". */
    oneway void onEvent(String type, String snapshot);

    /** Hush is letting go (the plugin was switched off, or Hush is closing). The host must not be used after this. */
    oneway void onDetach();
}
