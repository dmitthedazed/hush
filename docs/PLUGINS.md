# Plugins

A plugin is a separate APK that adds something optional to Hush: an integration with one phone maker's system, an
automation trigger, another surface. It never runs inside Hush. Status: the first step of the roadmap is built
(events and actions, with the ColorOS integration as the first plugin); brand plugins, a remote `DeviceController`
and the plugin repository are not. **Unverified on device**: built and unit-tested, not yet run on a phone.

## Safety model

- **Separate APK, separate process.** Hush loads no foreign code. The two sides talk over a bound service and AIDL
  (`plugin/api/src/main/aidl`).
- **Only Hush can bind a plugin.** The plugin's service demands `com.occaecat.hush.permission.BIND_PLUGIN`, a
  signature permission Hush declares. The plugin itself may be signed by anyone.
- **Explicit consent, pinned.** Hush lists what the plugin asks for; switching it on is the consent. Hush stores the
  plugin's signing certificate (SHA-256) and the granted permissions. A different signer, or an update that asks
  for more, switches it off until the user agrees again (`pluginStatus`).
- **Limited capabilities.** A plugin gets an `IHushHost` backed by its own `PluginGate`: state it may read, actions it
  may run, each checked against its grant and against what the device actually has. The Bluetooth address (and
  Hush's device key, which contains it) needs `device_identity`.
- **Closed to every plugin:** the raw headphone channel, switching the headphones off, firmware. They are not
  permissions that could be granted; they are not in the vocabulary (`PluginAction`), and tests assert that.
- "Close the app completely" detaches and unbinds every plugin.

Limits to know: an app installed before Hush could declare the same permission name; Android then refuses to
install Hush next to it, which is loud rather than silent. A plugin can do anything its own Android permissions
allow in its own process; Hush's grant only covers what it gets from Hush.

## The API (version 1)

`:plugin:api` is the only module a plugin depends on.

| Piece | What |
|---|---|
| `IHushPlugin` | the plugin's service: `onAttach(host, apiVersion, granted)`, `onEvent(type, snapshot)`, `onDetach()` |
| `IHushHost` | Hush's side: `apiVersion()`, `state()`, `perform(action)` |
| `HushPluginService` | base class that does the binder work: override `onAttached`, `onEvent`, `onDetached`, call `perform` |
| `PluginSnapshot` | the current device as JSON: name, model, transport, connection, batteries, noise modes (with a `kind`: cancelling / ambient / adaptive / off), quick toggles, scenes, volume |
| `PluginEvent` | `state`, `connected`, `disconnected`, `battery_low`, `noise_changed`, `scene_changed`, `device_changed` |
| `PluginAction` | `set_noise_mode`, `cycle_noise_mode`, `set_toggle`, `apply_scene`, `clear_scene`, `connect`, `disconnect`, `set_volume` |
| `PluginPermission` | `read_state`, `device_identity`, `set_noise`, `set_toggles`, `scenes`, `connection`, `volume` |

Events are the automation triggers (a plugin reacts to "connected" or "battery low"); `apply_scene` / `clear_scene`
are how a plugin acts as a scene trigger (Wi-Fi, calendar, a car's Bluetooth): the scene engine stays in Hush.
Everything is in terms of capabilities, so a plugin works with any brand Hush supports.

## Writing one

```xml
<service android:name=".MyPlugin" android:exported="true"
    android:label="My plugin"
    android:permission="com.occaecat.hush.permission.BIND_PLUGIN">
    <intent-filter><action android:name="com.occaecat.hush.plugin.PLUGIN" /></intent-filter>
    <meta-data android:name="com.occaecat.hush.plugin.API" android:value="1" />
    <meta-data android:name="com.occaecat.hush.plugin.PERMISSIONS" android:value="read_state,scenes" />
    <meta-data android:name="com.occaecat.hush.plugin.DESCRIPTION" android:value="Turns Commute on in the car" />
</service>
```

```kotlin
class MyPlugin : HushPluginService() {
    override fun onEvent(type: String, snapshot: PluginSnapshot?) {
        if (type == PluginEvent.CONNECTED) perform(PluginAction.ApplyScene("commute"))
    }
}
```

The user installs the APK and switches it on in Hush: Device → About → Settings → Plugins. Hush keeps the plugin's
process alive while it is bound. A plugin that somebody else woke (a system app querying its provider) can ask to be
bound with an explicit `com.occaecat.hush.plugin.WAKE` broadcast to Hush; it carries and grants nothing.

## In the app

- `app/…/plugins/PluginGate.kt`: permissions and validation, pure and unit-tested (`PluginGateTest`); `PluginEvents.diff`.
- `app/…/plugins/PluginBridge.kt`: the current device as a snapshot and the hands that run an allowed action.
- `app/…/plugins/PluginHost.kt`: discovery (`queryIntentServices`), consent, binding, event fan-out.
- `app/…/ui/PluginsPage.kt`: the list and the consent dialog.

## The ColorOS plugin (`plugins/coloros`)

`com.occaecat.hush.plugin.coloros`: the My Devices card, the switches in Bluetooth settings and the quick connect
card on ColorOS / realme UI, through libxposed (API 102, scope `com.heytap.mydevices`, `com.oplus.wirelesssettings`,
`com.heytap.accessory`). It asks for `read_state`, `device_identity` (the card's id is the md5 of the address, so the
system's own Bluetooth card steps aside), `set_noise` and `connection`.

- `ColorOsPlugin`: keeps the latest snapshot (`CardState`, persisted so a cold query still draws the card) and asks
  for the connect card on `connected`.
- `DeviceCardProvider`, `DeviceCard`: the card My Devices reads; its buttons speak in noise kinds and go back to
  Hush as `set_noise_mode`.
- `xposed/`: the hooks, as before, with the plugin as the "device app". A card tap opens Hush's quick panel through
  the neutral `com.occaecat.hush.action.DEVICE_PANEL` action.

Hush itself has no hook classes, no Xposed metadata, no libxposed dependency and no ColorOS manifest entries.
Build: `./gradlew :plugins:coloros:assembleRelease`, sign, install, enable it in the Xposed manager and in Hush.
Upgrading from 0.18: the card's provider authority and package changed, so My Devices shows the plugin's card as a
new one; the old Hush module entry in the Xposed manager disappears with the update.
