# Extending Hush

Hush is built so that a brand, a model or a feature is added in one place and every surface picks it up: the phone
app, widgets, the quick settings tile, alerts, the watch and the Features page. The shared code never asks which
brand it is talking to; it asks a `DeviceController` what it can do.

## The map

```
protocol/<name>      Pure Kotlin (JVM): frames, commands, parsers, state model. No Android. Tested on the JVM.
devices/api          The contract: DeviceModule, DeviceController, capabilities, Contract checks, phone fallbacks
                     (phone EQ, Android's battery reading, phone sleep timer), scenes, insights, AutoEq.
devices/<brand>      One module per brand: finds its devices, maps its protocol onto the contract, brings its own
                     settings rows, pages and legal notice.
devices/<brand>-core Optional: the brand's engine without UI, kept apart from its pages.
devices/all          The list of brands (Brands), read by all three apps, and any controller mapped onto the watch link.
link                 The phone ↔ watch contract, in no brand's terms.
ui                   Shared Compose components (rows, pages, theme pieces). No device knowledge.
app, wear, tv        Shells. Each has a DeviceDirectory over Brands.on(its Shell) and draws controllers its own way.
plugin/api           What a plugin APK and Hush say to each other (AIDL, snapshots, events, actions). docs/PLUGINS.md.
plugins/<name>       Plugins that ship from this repository, each its own APK (plugins/coloros).
```

A dependency only ever points down this list. A brand module never depends on another brand. The TV and watch apps
depend on `:devices:all` and never on a brand; the phone app reaches a brand through `Brands.all` too, and names
one only where it hosts that brand's own pieces (Sony's service, images in About).

## Add a brand

1. **Protocol.** If the headphones talk over a control channel, add `protocol/<name>` as a `kotlin.jvm` module:
   requests, parsers and a state model, with tests against captured traffic. `protocol/mdr` is the reference.
   Headphones with no control channel (wired EarPods) skip this.
2. **Module.** Add `devices/<brand>` (an Android library depending on `:devices:api`) with an `object` implementing
   `DeviceModule`:
   - `id` (lowercase, it prefixes every device key), `brand`, and `notice` for trademarks and data sources.
   - `models`: one `Model` per product you know, each with a `howTo` the add screen shows.
   - `candidates` (units seen but not added) and `devices` (added units and whether they are in use).
   - `controller(device)`: the `DeviceController` for one unit. `hasDemo`/`demoController` give it a demo.
3. **Controller.** Implement what the hardware does and leave the rest `null`; see the next section.
4. **List it.** One line in `Brands.all` (`devices/all/…/Brands.kt`) and one
   `implementation(project(":devices:<brand>"))` in `devices/all/build.gradle.kts`. That is all three apps: the phone,
   the TV and the watch's standalone route pick the brand up from there. A brand that only makes sense on a phone
   (a USB accessory with a phone-side EQ) says so with `shells = setOf(Shell.PHONE)`.
5. **Check.** `./gradlew testDebugUnitTest` runs `DeviceModulesContractTest` over every brand, and a debug build
   refuses to start while `Contract.check(module)` finds a problem. Controller problems are logged under the
   `Contract` tag as soon as a device opens.

`devices/apple` is the smallest complete brand: no protocol, USB detection, a phone EQ, an authenticity check.

### Three apps, one module

The same `DeviceModule` runs in the phone app, the TV app and the watch app (`Shell.current` says which).

- **Phone-only work is guarded.** Background services, automation, history, weekly checks and anything that opens
  another app start only when `Shell.current.isPhone` (see `SonyModule.init`). On a TV or a watch a module holds a
  session and nothing else.
- **Manifest entries.** A library manifest is merged into every app that depends on it, so `devices/<brand>`'s
  manifest holds only what a session needs everywhere (`BLUETOOTH_CONNECT`). The services, receivers, activities,
  `<queries>` and permissions of the phone-only parts go in `app/src/main/AndroidManifest.xml`, under the brand's
  comment. The TV and watch manifests then need nothing per brand.
- **What the TV and the watch draw.** Neither calls `Gate`, `listenSections`, `Overlays` or the other phone slots.
  The TV draws `state`, `noise`, `equalizer`, `settings()` rows (by tab), `Render`, `prompt` and `powerOff`; the
  watch reads `state`, `noise`, `quick.toggles` and `equalizer.presets` through `DeviceLink.kt`. So a setting that
  the phone shows in a brand's own section must also exist as a `Setting` row when `!Shell.current.isPhone`
  (Sony's connection quality and multipoint switch do this in `sonySettings`), or the TV will not have it.
- **No network off the phone.** The TV and watch apps hold no `INTERNET` permission and set
  `Online.supported = false`; requests through `Online` fail like any offline request. Bundle what must show there.
- **Auto-reconnect.** Implement `setAutoReconnect` if the module brings sessions back by itself: the watch turns
  it off while the phone is in charge.

## Add a feature to a device

Every universal feature is a capability with a source (`devices/api/…/Capabilities.kt`):

| Source | Meaning | Examples |
|---|---|---|
| `DEVICE` | The headphones do it | noise cancelling, a hardware EQ, the headset's battery |
| `HYBRID` | The phone decides, the headphones do the work | AutoEq fitted onto hardware bands, a sleep timer that fades and switches the headphones off, scenes switching noise control |
| `PHONE` | The phone stands in for missing hardware | an EQ on the output mix, Android's battery reading, the phone's volume |

So a feature can be hardware, software, or software driving hardware, and the same feature can be any of the three
on different headphones. Report hardware from the controller (`noise`, `equalizer`, `sleepTarget`, `firmware`,
`batteries`…); `withPhoneFallbacks` fills what is missing with the phone's version, and `capabilities` works out
the rest. A capability that is phone logic on the device's hardware declares `providedBy = Source.HYBRID`.

What follows from that for free:

- **Listen / Sound / Device pages** draw the noise card, the equalizer, the sleep timer and so on from the
  capabilities, and mark anything that is not plain hardware ("Runs on this phone, on everything it plays").
- **Features page** lists every feature under "On your headphones", "Phone and headphones together", "On this
  phone" or "Not on these headphones".
- **Widgets, tile, watch, alerts** read `quick`, `noise`, `equalizer` and `state` of the current device.
- **Scenes and automation** drive noise, EQ, volume and `sceneSwitches` of every connected device.

Features only one brand has (Speak-to-Chat, button remapping, the multipoint switch) are not capabilities: they are
`SettingsGroup` rows from `settings()` (each group names its tab), `quick.toggles` for the widgets and the watch,
and `sceneSwitches` for scenes. Bigger ones bring their own section through `listenSections`, `soundSections` or
`deviceSections`.

The hosts the headphones are connected to *are* a capability: return a `Multipoint` from `multipoint` and the
Device tab gets a "Connected devices" row and page (who is connected, how many fit, disconnect / connect / remove).
Leave it `null` when the headphones don't report their hosts.

A module that holds a control channel also implements `DeviceModule.release()`: "Close the app completely" calls it
on every brand before the process ends, and nothing may reconnect by itself afterwards.

## Add a universal feature

When most headphones could have it, make it a capability:

1. Add an interface in `devices/api` extending `Capability` and an optional property on `DeviceController`
   (default `null`).
2. Add a `Feature`, map it in `capabilities`, and give it notes for `PHONE` and `HYBRID` in `Feature.note`.
3. If the phone can stand in, add the fallback to `PhoneFallbacks`.
4. Draw it once in `app` from the capability, never from a brand. Add its icon to `FeaturesPage`.
5. Extend `Contract.check(controller)` with whatever must always hold for it, and test it in `CapabilitiesTest`.

## Add a model

Add a `Model` to the brand's `models` (id, name, transport, how to pair, picture). If the model needs different
handling, the controller reads it from the device's `modelId`. Insights take the rated battery life from the
brand's `Insights.Profile`. Nothing outside the brand module changes.
