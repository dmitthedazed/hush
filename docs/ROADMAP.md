# Roadmap

Ideas in rough order; nothing here is built yet unless it says *done*. "Unverified on device" means the code is
built and unit-tested but has not run on a phone with headphones yet.

## Hush network: several devices, one pair of headphones

Headphones keep their control channel with only one host, and multipoint holds only two or three audio connections.
Hush instances (phone, TV, watch, later a computer) can cooperate to hide both limits behind one UI.

**Ships as a plugin.** Hush network is not part of the core app: it is a plugin (see Plugins) built on a small core
surface: the `Multipoint` capability, a way for a plugin to publish a remote device as a `DeviceController`
(`RemoteDeviceController`), and to receive state and commands of local devices under a declared "relay" permission.
Discovery, trust, transport and switching policy all live in the plugin. Power-off and firmware
stay closed to it. This also makes it the first real test of the plugin API after the Xposed plugin.

**Two features on one transport**

1. **Remote control.** The host that holds the control channel (the *channel owner*) relays commands from the other
   Hush instances and publishes the device state to them. A `RemoteDeviceController` implements the same
   `DeviceController` contract, so Listen / Sound / Device draw it without knowing it is remote.
2. **Semi-automatic switching** (AirPods-like, without Apple's private link). Each node publishes whether it is
   connected to the headphones and whether it is playing. The node that starts playing takes the audio; when no
   multipoint slot is free the longest-idle host is asked to let go. When the new player stops, the interrupted host
   resumes, only if it was playing and only within a short window.

**Steps**

1. **Multipoint capability** — *done.* `Multipoint` in `devices/api` (`devices/Multipoint.kt`): a live
   `MultipointState` (hosts with connected / playing / this phone, `maxConnected`, `maxPaired`, `freeSlots`,
   `canLetGo`), `disconnect(host)`, optional `connect` / `forget`. Sony maps the headset's own source list onto it
   (`devices/sony/…/SonyMultipoint.kt`; works from any connected host). The "Connected devices" page
   (`app/…/ui/ConnectedDevicesPage.kt`) is drawn from the capability alone. Headsets without source management
   (the WH-1000XM4) leave it `null`. Unverified on device: no headset with a source list was on hand.
2. **Message contract** in `:link`, in terms of capabilities (noise, equalizer, settings, batteries), never of a
   brand's protocol. `:link` already does this for the watch; generalise it.
3. **Transport and trust:** discovery on the local network (NSD/mDNS, BLE as fallback), pairing by QR, an encrypted
   session on a shared key. Power-off and firmware are never proxied.
4. **Channel owner and `RemoteDeviceController`:** ownership follows playback; the old owner closes its channel, the
   new one opens it, clients reconnect; the UI says which node the control goes through.
5. **Switching policy** on top of presence (`AudioPlaybackConfiguration`, `MediaSession`) and the resume window.

**Limits to design around**

- Android has no public API to disconnect another app's A2DP link: use MDR from the headphones' side, and root/Vector
  where available.
- Reconnecting audio takes 1–3 s; it will not be instant like AirPods.
- Only headphones with multipoint can switch; wired and single-point ones can still be controlled remotely.
- If the owner is asleep or gone, control stops until another node takes the channel (on request).

## Activity

- **Activity tab** — *done, unverified on device.* A fourth tab next to Listen / Sound / Device
  (`app/…/ui/ActivityPage.kt`), fed by `ActivityLog` / `ActivityStats` in `devices/api/…/features/ActivityLog.kt`:
  listening time per headphone, by noise mode, by named place and by scene, with a chart per hour (today), day
  (7 and 30 days), month (12 months) or year (all time), active days and the current streak.
- **Switch for the whole feature** — *done.* Settings → Privacy → Activity, off by default. While it is off nothing
  is written and the tab is not there. The history is one small record per device and day in `activity.json`, kept
  until the user deletes it (the tab has "Delete history"); it goes into a backup only with "include history".
  Nothing leaves the phone and no online service is involved, so there is nothing to consent to yet.
- **Badges** — *done as flat badges.* Thirteen milestones (hours listened, streaks, hours with noise cancelling,
  ambient sound and scenes, places, night and morning listening, different headphones) drawn as Material shapes
  with progress. Proper 3D badge art is still to do and needs an artist, not code.
- **Import activity from a Sony account** (with consent): not started, by decision.

## Sony

- **360 Reality Audio** — *dropped after a look.* The personalisation is not on the headphones: Sound Connect's
  setup (its "IASDK" screens) sends ear photos to Sony, which analyses them under a Sony account, and the result is
  handed to each streaming app that supports 360 Reality Audio. There is nothing to read over MDR and nothing Hush
  could carry over without acting as Sony's service and as those apps.
- **Authenticity check over Bluetooth** — *done* (it was already in the code): `SonyCheck`
  (`devices/sony-core/…/diag/SonyCheck.kt`, `SonyCheckTest`) compares what the headset reports over MDR, its
  Bluetooth identity and what Sony's update server knows, and the Device tab shows it in the shared Authenticity
  section.
- **Find: a link to Google Find Hub** — *done, unverified on device.* The Find page (Device tab → Find) shows
  "Open Find Hub" for controllers with `findHub` (Sony's Bluetooth headphones): the Find Hub app when installed,
  else its website. Hush cannot tell whether the headphones were added to that network, and says so.

## App

- **App settings page** — *done.* Device tab → About → Settings (`app/…/ui/SettingsPage.kt`, store
  `ui/…/settings/AppSettings.kt`). Appearance (theme, wallpaper colours or the fixed palette, text size, reduce
  motion), language (Android 13+ per-app language page), notifications (the alerts switch, a link to the system's
  channels), units (distance), privacy (the Activity switch; "Online features", which gates every request through
  `net/Online`), backup and restore of everything Hush keeps for every brand (`devices/api/…/backup/AppBackup.kt`,
  the same `hush-backup` format Sony's page writes), plugins, and closing the app.

- **"Close the app completely"** — *done.* `AppExit.closeCompletely`: every brand's `DeviceModule.release()` lets go
  of its control channel, services and notifications stop, the process ends, and a persisted flag keeps the
  background from reconnecting until Hush is opened again (or a widget, the tile or the watch asks to connect).
  Unverified on device.

## Plugins

- **A plugin system** for optional integrations that don't belong in the core app. *First step done:* the
  "events and actions" API (`:plugin:api`), the host in the app and the settings page; see [PLUGINS.md](PLUGINS.md).
- **The Xposed hook is the first plugin** — *done:* `plugins/coloros` is its own APK
  (`com.occaecat.hush.plugin.coloros`) with the hooks, the My Devices provider and the connect card. Hush has no
  hook classes, Xposed metadata, libxposed dependency or ColorOS manifest entries left. Unverified on device.

**What plugins are for:** keep everything tied to one firmware, root or third-party service out of the core, and let
others add support without a pull request to Hush.

- **Brands:** a `DeviceModule` as a separate APK (Jabra, Bose, Sennheiser…); also keeps brand code and renders out
  of the main app.
- **Shell integrations:** ColorOS cards (first, via Xposed), Samsung Modes and Routines, One UI panel, Pixel Fast
  Pair, MIUI island.
- **Hush network:** device switching and remote control between Hush instances (see above).
- **Automation and smart home:** Tasker/Automate intents, Home Assistant/MQTT sensors (battery, noise mode), Google Home.
- **Scene triggers and actions:** Wi-Fi/geofence, calendar, heart rate from the watch, Do Not Disturb, app launch, car
  Bluetooth; the core keeps the scene engine.
- **Data sources:** AutoEq catalogs, EQ databases, render and firmware catalogs.
- **Analytics and export:** Health Connect, Last.fm, CSV; network only inside the plugin and only with consent.
- **Surfaces:** third-party tiles, widgets, Wear complications, Android Auto.
- **Sound extensions:** custom phone-side DSP (parametric EQ, crossfeed, spatialization).
- **Themes:** renders, colour schemes, icon and badge sets.
- **Debugging:** an MDR/GNP frame sniffer and decoder, capture export for protocol work.

**Safety model:** separate APKs talking through a bound service/AIDL with a signature permission and explicit user
consent; no foreign dex loaded into the app process. A plugin gets limited capabilities declared in its manifest
(read state, set a mode), never the raw headphone channel. Power-off and firmware are closed to plugins.

**Plugin repository:** a public catalog of plugins (a Git repo with an index file, F-Droid style) that Hush can
browse. Each entry has the plugin's name, author, source link, signing certificate hash, required permissions and the
minimum plugin-API version. The app lists plugins in its settings, shows the permissions before install, hands the APK
to the system installer, and warns when a plugin's signature changes. Entries are reviewed by pull request; a plugin
can also be installed by hand from outside the catalog, with a clear warning.

**First step** — *done, unverified on device:* a small "plugin → events and actions" API (automation and scene
triggers), with the Xposed plugin as proof that the cut-out works. Still to do: brand plugins (a `DeviceModule` in an
APK), `RemoteDeviceController` and the relay permission for Hush network, plugin-defined scene triggers shown in the
scene editor, and the repository.

## Localization

- **Move translations to Crowdin** — *plumbing done, extraction partial.* Per-module `strings.xml`, `crowdin.yml`,
  the Translations workflow that pulls approved strings into `values-<lang>` as a pull request, a generated
  per-app language list and [TRANSLATING.md](TRANSLATING.md). About 800 strings are in resources: everything a
  composable draws directly, templates included (as `%1$s` placeholders). What is still a literal in Kotlin is text
  built outside composables: label tables (`Labels`, the capability and settings rows a controller returns as
  data), notifications, widgets, tiles and complications, and error messages; roughly 800 literals. Those need the
  code to carry a resource id instead of a string, so they are a refactor per brand module, not an extraction.
  `scripts/extract-strings.py --deep` redoes the mechanical part after new screens are added. Counted strings
  ("3 devices") were extracted as plain placeholders and still need to become `<plurals>`. Still to do by a
  person: create the Crowdin project and add its two secrets. No translations exist yet.

## Other

- **Marks for all protocols** — *done as text marks; official logos skipped.* `AudioFormat` in `devices/api` names
  the codecs and profiles (SBC, AAC, LDAC, the aptX family, LHDC, LC3, LE Audio) with a one-line description and the
  trademark owner. Any brand makes its codec chip and the "Audio" group of the device details from it, and About
  credits every owner. The official logos were checked and left out: Bluetooth SIG marks (LC3, LE Audio) are
  licensed only to members for qualified products, and LDAC and aptX logos come with Sony's and Qualcomm's licence
  programmes for certified products; AAC's is tied to its patent licence and SBC has none. **Kept by the maintainer's decision
  (2026-11-13):** the Sony module still draws its SBC / AAC / LDAC / aptX / aptX HD chips from the logo bitmaps
  recut from Sound Connect (`devices/sony/…/res/drawable-nodpi/logo_codec_*`, `codecLogo`). New brands get text
  marks from `AudioFormat`.
- Original product renders for non-Sony models; earbud and case glyphs are the fallback (`BatteryGlyphs`).
