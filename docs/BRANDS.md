# Brands: what open-source projects know, and what Hush builds on it

Surveyed 2026-11-16 on GitHub (about 90 searches across brands, chips and transports) and Codeberg (Gadgetbridge).
Projects marked *read* were cloned and their protocol code or notes read; *seen* means only the repository page and
description were looked at. **Nothing Hush adds here has run on real headphones**: every model of the new brands
shows "Not tested on hardware", and each brand has a demo device that runs the real driver against an in-memory fake.

## Licence rule

Hush is MIT.

- **Permissive (MIT, Apache-2.0, BSD):** data and layouts may be used with the attribution the licence asks for, in
  the brand's `notice` (About page) and below.
- **GPL, AGPL, LGPL:** protocol facts only (UUIDs, frame layout, opcodes, value ranges), written in our own words in
  `docs/<BRAND>.md`; no code copied or translated line by line.
- **No licence:** all rights reserved, facts only.

## Built in this round

| Brand (module) | Models | Transport | Capabilities in Hush | Sources | Tested by the source | Licence case | Doc |
|---|---|---|---|---|---|---|---|
| Nothing, CMF (`nothing`) | Ear (1), Ear (2), Ear (stick), Ear (a), CMF Buds Pro 2, CMF Buds 2, 2 Plus, 2a | RFCOMM `aeac4a03-…` | battery L/R/case, firmware, noise modes per model, EQ presets, in-ear detection, Ultra Bass + level, spatial audio, low latency, gesture remapping (Ear 1, Buds 2 Plus, 2a) | Gadgetbridge *read*; omarchy-nothing-ear (MIT) *read* to cross-check | Gadgetbridge per-model coordinators, user-contributed | AGPL → facts only | NOTHING.md |
| Samsung (`samsung`) | Galaxy Buds (2019), Buds+, Live, Pro, Buds2, 2 Pro, FE, Core, Buds3, 3 Pro, 3 FE, Buds4, 4 Pro | RFCOMM, four service records by generation | battery L/R/case, placement, firmware, serials, noise control (ambient / ANC / adaptive per model), EQ presets, seamless connection, touch lock (Buds+, Live, Pro) | budsy (MIT) *read*; GalaxyBudsClient (GPL-3.0) and Gadgetbridge *read* for facts | budsy: author's Buds4 Pro; GalaxyBudsClient widely used | MIT for layouts; GPL/AGPL facts only | GALAXY_BUDS.md |
| Huawei, Honor (`huawei`) | FreeBuds 3, 4i, 5i, 6i, Pro, Pro 2, 3, 4, 5, SE, SE 2, SE 4 ANC, Studio, FreeClip, FreeClip 2, FreeLace Pro, Pro 2, HONOR Earbuds 2 / SE / Lite | RFCOMM, SPP then channel 1 or 16 | battery, firmware, serial, noise modes + strength + voice boost, connection preference, low latency, pause when taken out, EQ presets, dual connection, wearing state | OpenFreebuds (GPL-3.0) *read*; Gadgetbridge *read* | OpenFreebuds: maintained per model, community reports | GPL/AGPL → facts only | HUAWEI.md |
| OnePlus, OPPO, realme (`oneplus`, `oppo`, `realme`) | 27 OnePlus + 48 OPPO catalog models, 6 realme models, plus one catch-all per brand | RFCOMM `0000079a-…`, `00001107-…`, SPP | battery L/R/case, noise modes with per-model bit layout and ANC levels, EQ presets, low latency; model settled by product id | BudsControl (MIT) *read*, with data from oppo-pods (MIT) and RawS-Music (Apache-2.0); Gadgetbridge *read* for realme names | BudsControl: author's OnePlus buds; oppo-pods layouts proven on hardware per its notes | MIT + Apache-2.0 data with notices | HEYMELODY.md |
| Sennheiser (`sennheiser`) | MOMENTUM 4, 5, ACCENTUM, ACCENTUM Plus, MOMENTUM True Wireless 3, 4, ACCENTUM True Wireless, MOMENTUM Sport | RFCOMM GAIA v3 `a2129ff3-…842ec` | battery, charging, firmware, model string, ANC / transparency / off, cancelling strength, transparency level, anti-wind, adaptive, comfort, pause in transparency, bass boost, on-head, smart pause, auto answer, comfort call, sidetone, auto off | earshot (MIT) *read*, built on momentum4-control (MIT) and momentumctl (MIT) captures | captures from a Momentum 4 (momentum4-control); earshot itself untested on Sennheiser | MIT | SENNHEISER.md |
| Bose (`bose`) | QuietComfort 35, 45, SE, Headphones, Earbuds, Ultra Headphones, Ultra Earbuds, Ultra Open Earbuds | RFCOMM BMAP, channel 8 (via SPP) or 2 | battery (L/R/case on earbuds), firmware, ANR (QC35) or listening modes, QC Earbuds noise level, 3-band EQ, multipoint, self voice | bosectl (MIT) *read*; earshot (MIT) *read* | bosectl: every layout run by its author on the hardware named | MIT | BOSE.md |
| Soundcore (`soundcore`) | Liberty 4 NC, Liberty 5, P40i, R50i NC / P30i, A30i, P31i, R60i NC, Space A40, Liberty 3 Pro, Space One, Space One Pro, Space Q45 | RFCOMM vendor service `0cf12d31-…` | battery L/R/case, charging, firmware, serial, ANC / transparency / normal, ANC type and strength, wind reduction, per-model switches, auto off; writes only when layout, size and serial match | earshot (MIT) *read*; soundcorebridge (MIT) *read*; OpenSCQ30 (GPL-3.0) and Gadgetbridge for facts | earshot ran only the Sleep A30 (not built here); these layouts are from captures and notes | MIT; GPL/AGPL facts only | SOUNDCORE.md |

All of them use the new driver engine (below). None changes `devices/api`.

## Existing brands

| Brand | What the survey found | Done |
|---|---|---|
| Sony (MDR v1/v2) | SonyHeadphonesClient by mos9527 (MIT) *seen* covers the same protocol and more models (WF-1000XM5/XM6, LinkBuds, ULT WEAR); earshot (MIT) *read* has a Sony module | Nothing added: adding models means checking each against `devices/sony`'s model table, and Sony behaviour must not change. Proposal. |
| Jabra (GNP) | Gadgetbridge *read* has Evolve 65, Evolve2 55/65 coordinators; JabraLibre (GPL-3.0) *seen* covers the Elite 10 | Nothing added: the Evolve models are headsets on another firmware family; adding them needs their product ids and checks in `devices/jabra`. Proposal. |
| Apple EarPods USB-C | — | unchanged |

## Surveyed, not built

| Brand | Projects | Transport | What is known | Licence | Why not built |
|---|---|---|---|---|---|
| Apple AirPods, Beats | LibrePods (GPL-3.0) *read*, CAPod (GPL-3.0), OpenPods (GPL-3.0), MagicPods (GPL-3.0), AirPodsDesktop (GPL-3.0), airpods-helper (MIT) *seen*, mousepods (Apache-2.0) *seen* | AACP over classic L2CAP PSM 0x1001; BLE Continuity adverts for battery | battery, noise modes, ear detection, conversation awareness, head tracking | mostly GPL | Android offers apps no classic L2CAP socket: LibrePods needs root or Xposed. Battery from adverts needs a BLE scan permission in all three apps. Proposal. |
| Google Pixel Buds Pro / Pro 2 | pbpctrl (MIT / Apache-2.0) *read*, PixelBudsManager (MIT) *seen*, opencontrolpixelbudspro2 (AGPL) *seen*, Gadgetbridge (Pixel Buds A) | RFCOMM "Maestro" `25e97ff7-…`, pw_rpc + protobuf in HDLC | battery, ANC, EQ, settings | MIT / Apache | Needs a protobuf and pw_rpc client in a JVM module; a good next brand. |
| Xiaomi, Redmi Buds | MiBudsController (MIT) *seen*, redmi-buds-linux (MIT, with PROTOCOL.md and xiaomi_auth.py) *seen*, MiBudsClient (GPL-3.0), Gadgetbridge (AGPL) | RFCOMM, JieLi-style frames with challenge-response authentication | battery, ANC, EQ, gestures | MIT | The authentication step has to be ported and checked; not done in this round. Next candidate. |
| JBL | earshot (MIT, BLE gen 2 and Airoha models) *read*, MyJBxHeadsetControl (MIT, Quantum 950) *seen*, jbl-on-mac (GPL-3.0) *seen* | BLE GATT (gen 2), Airoha RACE (some), USB (Quantum) | battery, ANC, EQ | MIT | BLE: Hush's GATT channel has never run and connecting over LE to a classic-bonded headset needs care; three different stacks. |
| Skullcandy | earshot Bragi module (MIT) *read* | RFCOMM, PPP framing, protobuf, AES-CCM session | modes, EQ | MIT | Encrypted session handshake; large port. |
| Soundcore Sleep A20/A30, Liberty 5 Pro / Pro Max, Liberty Buds 2, Liberty 4, 4 Pro, Space 2, Life series | earshot (MIT), OpenSCQ30 (GPL-3.0) *read*, SoundcoreManager (no licence) *seen* | same vendor service | battery, modes (read) | MIT / GPL | Layouts unknown, disputed or read-only at the source; Sleep earbuds have their own state format. |
| SoundPEATS | OpenPeats (MIT) *seen*, budsctl (MIT) *seen*, soundpeats-linux (MIT) *seen*, Gadgetbridge (AGPL) | BLE (Capsule3 Pro), RFCOMM on others | ANC, EQ, battery | MIT | Not read in depth this round. Candidate. |
| 1MORE | aero-q32-console (MIT, SPP) *seen*, Freak613/1more (MIT) *seen*, Gadgetbridge SonoFlow (AGPL) | RFCOMM | battery, ANC, presets | MIT | Not read in depth this round. Candidate (fits the engine as it is). |
| TOZO | tozo-eq (MIT, documented protocol) *read*, tozo-control (MIT) *read* | BLE GATT `b610`/`b611`/`b612` (or a 128-bit form) | battery, ANC, gaming mode, 10-band EQ with real frequencies | MIT | BLE only, and the units are found by a BLE name scan: a scan permission in all three apps. Proposal once the GATT channel is proven. |
| QCY | OpenQCY-Desktop (MIT) *seen*, OpenQCY (no licence) *seen*, QCYpods (no licence) *seen* | BLE (JieLi RCSP) | ANC, EQ, touch | MIT | BLE; JieLi authentication. |
| Baseus | baseus-desktop (MIT) *seen*, b4s (no licence) *seen* | BLE | ANC, EQ, battery | MIT | BLE. |
| Haylou | haylou-s30-pro-windows (MIT) *seen*, HLControl (GPL-3.0) *seen*, Gadgetbridge (AGPL) | RFCOMM / BLE | ANC, game mode, battery | MIT | One model, not read in depth. |
| Moondrop | SpaceTravel-Protocol (MIT, GAIA v3 over BLE) *seen*, Gadgetbridge (AGPL), FxxkMoondrop (GPL-3.0) | BLE GAIA v3 | ANC, EQ | MIT | GAIA framing is in `protocol/gaia`, but over BLE without the RFCOMM header; BLE not proven. |
| Motorola Moto Buds | MotoBudsDesktopUtility (GPL-3.0) *seen* | — | — | GPL | Not read. |
| EarFun, Teufel, Shokz, Ugreen, Cardo | Gadgetbridge (AGPL) | various | per coordinator | AGPL | Facts available; not done this round. |
| Bowers & Wilkins | HeadBridge (MIT, macOS) *seen* | — | — | MIT | Not read. |
| Audeze Maxwell | audeze-maxwell-battery (MIT), maxwell research (no licence) *seen* | USB HID (Airoha RACE) | battery | MIT | USB HID gaming headset: needs a USB host path. |
| Gaming headsets: Logitech, SteelSeries, Corsair, HyperX, Razer, Astro, Turtle Beach | HeadsetControl (GPL-3.0) *read*, Linux-Arctis-Manager (GPL-3.0), arctis-battery-percentage (MIT), HyperX battery monitors (MIT), eh-fifty (MIT, Astro A50) *seen* | USB HID (dongles) | battery, sidetone, lights, chat mix | GPL / MIT | A USB HID path (like the EarPods USB module) per device; facts are per product id. Proposal. |
| Sony INZONE | openinzone (GPL-3.0) *seen* | USB HID dongle | — | GPL | USB. |
| Nura | Nura-Windows (Apache-2.0) *seen* | — | — | Apache | Brand discontinued. |
| Marshall, Technics / Panasonic, Bang & Olufsen, Beats (beyond battery), Edifier, Audio-Technica, Shure, Denon, Philips, AKG, Jaybird, Poly / Plantronics, LG Tone, Tribit, Final, Devialet, Razer Hammerhead, FiiO (headphones) | none found that documents a control protocol (Edifier's mEDIFIER is cited by earshot but was not reviewed; Devialet and FiiO projects are speakers and USB DACs) | — | — | — | No usable source. |

Chipsets behind no-name earbuds (Airoha RACE, BES, Bluetrum, JieLi) are documented by race-toolkit (no licence) and
JieLi's own Apache-2.0 SDKs; they are not brands Hush can recognise by name, and the update channels they expose are
exactly what Hush must never open.

## How the new brands are built

`protocol/headset` holds a small contract: a `Driver` names its control channel (RFCOMM by service UUIDs and fallback
channels, or GATT), answers `start()`, `receive(bytes)` and each user action with frames, and keeps a `HeadsetState`
(batteries, firmware, noise modes, equalizer, toggles and choices, facts). `FakeHeadset` is the demo side. Each brand's
wire protocol is a plain Kotlin module next to it, tested on the JVM against its own fake.

`devices/kit` turns any driver into a brand: `KitModule` finds paired units by name, keeps one session, reconnects on
ACL connect, and gives every model a demo; `KitController` maps the state onto `NoiseControl`, `Equalizer` (band EQs),
battery parts, details and settings rows. A brand module is one file listing its models. `KitDemosTest` in
`devices/all` opens every model's demo through the controller and checks `Contract` on what it reports.

Never sent by any driver: firmware updates, factory resets, pairing-list changes, power off, find tones.

## Attribution

MIT-licensed projects whose protocol layouts or data Hush uses (each also named in its brand's About notice):

- earshot — Copyright (c) 2026 Earshot contributors
- bosectl — Copyright (c) 2026 Aaron Bockelie
- budsy — Copyright (c) 2026 Vedat Kılıç
- BudsControl — Copyright (c) 2026 amarsakore
- oppo-pods (Noctalia community plugins) — Copyright (c) 2026 osp54
- momentum4-control — Copyright (c) 2026 Ariazonaa
- momentumctl — Copyright (c) 2026 Galen Abell
- soundcorebridge — Copyright (c) 2026 Mervin

> Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
> documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
> rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
> persons to whom the Software is furnished to do so, subject to the following conditions:
>
> The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
> Software.
>
> THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
> WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
> COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
> OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

Apache License 2.0: RawS-Music's HeyMelody device profiles (https://github.com/QFDY-GZC/RawS-Music), through
BudsControl's catalog; see docs/HEYMELODY.md.

Read for facts only, nothing copied: Gadgetbridge (AGPL-3.0), GalaxyBudsClient (GPL-3.0), OpenFreebuds (GPL-3.0),
OpenSCQ30 (GPL-3.0), LibrePods (GPL-3.0), HeadsetControl (GPL-3.0).

## Known gaps and proposals

- **Strings.** Control titles, noise labels and model names of the new brands are English text in the pure-Kotlin
  protocol modules, so they are not translatable yet; only the kit's own section titles and note are resources
  (`kit_*`). Moving the protocol texts to resource ids needs a small key scheme in `HeadsetState`.
- **Preset-only equalizers** (Nothing, Samsung, Huawei, HeyMelody) are a picker on the Sound page, not the
  `Equalizer` capability (which needs bands), so scenes, AutoEq and the watch do not see them. A contract addition
  for preset-only equalizers would serve four brands.
- **Multipoint hosts** (HeyMelody, Huawei, Bose routing) and **gesture remapping** outside Nothing are left out.
- **GATT** is written (`GattChannel`) but no brand uses it yet; TOZO, QCY, Baseus, JBL and Moondrop wait on it.
