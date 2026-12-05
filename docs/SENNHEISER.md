# Sennheiser

Not tested on hardware. Built from earshot (MIT, "Earshot contributors"), which documents Sennheiser's protocol from
momentum4-control (MIT) and momentumctl (MIT) captures and from facts read in Sennheiser's app. The frame layout and
the published battery exchange are used as test fixtures with that attribution; the driver is Hush's own.

## Transport

Bluetooth classic RFCOMM, service `a2129ff3-081b-4c45-8afe-469d9c4842ec` (Qualcomm GAIA v3), always found through
SDP: channel numbers differ per model, and the Accentum's iAP2 record is reported to power the headset off when it
sees GAIA frames, so no fixed channel is ever dialled. The 2020 models (MOMENTUM True Wireless 2, HD 4x0BT) use GAIA
v1/v2 on `…842eb` and are not driven.

## Frame

`FF, version (3), flags, length, vendor (2 bytes BE), command (2 bytes BE), payload, [XOR]`. Flags bit 0: a trailing
XOR of every earlier byte. Bit 1: the length is two bytes (and the version 4). The length counts the payload only.

Command word: `feature << 9 | type << 7 | pdu`. Type 0 request, 1 notification, 2 response (`+0x0100`), 3 error
(`+0x0180`, first payload byte the reason). Sennheiser's vendor id is `0x0495`.

Example: battery request `FF 03 00 00 04 95 06 03`, answer `FF 03 00 01 04 95 07 03 2A` (42 %).

## Commands (vendor 0x0495)

| Feature | Read | Write | Value |
|---|---|---|---|
| 0 core | `0001` feature list | `0007` register for pushes `[feature]` | `[more, (feature, version)…]` |
| 2 device | `0401` on-head detection | `0400` | 0/1 |
| 3 battery | `0603` battery, `0602` charging, `0601 [00]` auto-off | `0600 [00, seconds u16]` | `[p]` or `[L, R(, case)]`, 0xFF unknown; charging 0 / 1 / 2 full; auto-off 0, 900, 1800, 3600 s |
| 4 audio | `0806` sidetone, `080B` auto answer, `080D` smart pause, `0815` comfort call | one less | sidetone 0-2, others 0/1 |
| 8 equalizer | `1009` sub-mode | `1008` | bit 0 bass boost; only with feature 8 at version 6 or later |
| 9 versions | `1201` firmware, `1206` model string | | three u16; NUL-terminated text ("M4AEBT Black") |
| 12 transparency | `1805` on, `1803` level, `1801` pause music | one less | 0/1; level 0-100 (the app offers 1, 50, 100) |
| 13 noise cancelling | `1A05` on, `1A03` blend, `1A01` mode table | one less | blend 0 = full cancelling, 100 = full transparency; table pairs (1 anti-wind 0/1/2, 2 comfort, 3 adaptive) |

Never sent, though the protocol has them: factory reset `0040`, firmware update (feature 1), reboot `060F`, role
switch, pairing-list disconnect and delete `1403`/`1405`/`1406`, button remapping and reset, rename, hearing-profile
reset, sensor calibration.

## Noise control

Three modes stand for the two switches. Noise cancelling: transparency off if it was on, then noise cancelling on.
Transparency: on headbands noise cancelling has to be on first; then transparency on. Off: transparency off if on,
then noise cancelling off. Every change is read back.

| Family | Models | Extra |
|---|---|---|
| Slider | MOMENTUM 4, MOMENTUM 5, ACCENTUM Plus | cancelling strength (the blend), anti-wind, adaptive, comfort as switches |
| Two switches | ACCENTUM | nothing more (its mode table reads zeros) |
| Earbuds | MOMENTUM True Wireless 3 and 4, ACCENTUM True Wireless, MOMENTUM Sport | transparency level (low, medium, high), anti-wind off / max / auto |

Models are recognised by the Bluetooth name; the model string is shown in the details.

## Left out

The second-generation band equalizer (the band frequencies are not documented), button remapping, the list of
paired hosts.
