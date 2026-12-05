# Contributing

## Build

```sh
git clone https://github.com/dmitthedazed/hush.git
cd hush
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 21 and the Android SDK. Apps: `app` (phone), `wear`, `tv`. Brands live in `devices/<brand>` on the contract in `devices/api`; protocols in `protocol/<name>`.

## Adding headphones

A new brand, model or feature: [docs/EXTENDING.md](docs/EXTENDING.md). Every brand is checked by `DeviceModulesContractTest`.

## Before you change the protocol

[docs/NOTES.md](docs/NOTES.md) describes the MDR protocol, Sony's services and where each piece lives in the decompiled Sound Connect. Read the part you're touching first. Frame encoding is covered by tests in `devices/sony-core/src/test`, keep them passing and add one for anything new.

## Rules of thumb

- No analytics, accounts or trackers. The app only talks to GitHub and the headphone makers' own servers.
- Keep device identifiers (serial, Bluetooth address) hidden by default in the UI.

## Text and translations

User-visible text goes into the module's `res/values/strings.xml`, never into Kotlin: [docs/TRANSLATING.md](docs/TRANSLATING.md).

## Pull requests

Keep them small. Say which headphones and firmware you tested with, and add screenshots for UI changes.
