# Samsung Galaxy Buds

Not tested on hardware. Sources: budsy (MIT, Vedat Kılıç; its author reports the Buds4 Pro working), and protocol
facts from Gadgetbridge (AGPL-3.0) and GalaxyBudsClient (GPL-3.0). Nothing was copied from the two copyleft projects;
the layout below is in our own words and the tests build their bytes from it.

## Transport

Bluetooth classic RFCOMM. The service record depends on the generation, so all four are tried, the expected one first:

| Models | Service UUID |
|---|---|
| Galaxy Buds (2019) | `00001102-0000-1000-8000-00805f9b34fd` |
| Buds+, Buds Live, Buds Pro | `00001101-0000-1000-8000-00805f9b34fb` (SPP) |
| Buds2 and newer | `2e73a4ad-332d-41fc-90e2-16bef06523f2` |
| some firmware ("alternative mode") | `f8620674-a1ed-41ab-a8b9-de9ad655729d` |

## Frame

| | Galaxy Buds (2019) | Every later model |
|---|---|---|
| Start | `FE` | `FD` (some new firmware answers with `FC`) |
| Header | type byte (0 request, 1 response), then size byte | 16-bit little-endian: size in bits 0-9, `0x1000` response, `0x2000` fragment |
| Body | message id, payload | message id, payload |
| CRC | CRC-16/XMODEM (polynomial 0x1021, start 0) over id + payload, low byte first | same |
| End | `EE` | `DD` (`CC` after `FC`) |

Size counts the id, the payload and the two CRC bytes.

## Messages

| Id | Direction | Meaning |
|---|---|---|
| `0x60` | push | Status: revision, battery left, battery right, coupled, main side, placement, case battery |
| `0x61` | push, and sent empty as a request | Extended status (below) |
| `0x77` | push | Noise control changed on the earbud: byte 0 is the mode |
| `0x26` | request / reply | Debug data; the firmware build name is an ASCII run of a capital letter, three digits and eight capitals or digits |
| `0x29` | request / reply | Serial numbers: 11 ASCII bytes left, 11 right |
| `0x88` | write | Manager info, sent first: `01 01 00 01` |
| `0x78` | write | Noise control: 0 off, 1 noise cancelling, 2 ambient, 3 adaptive |
| `0x98` | write | Buds Live noise cancelling: 1 on, 0 off |
| `0x80` | write | Buds and Buds+ ambient sound: 1 on, 0 off |
| `0x86` | write | Equalizer. Buds+ and later: one byte, 0 normal, 1 bass boost, 2 soft, 3 dynamic, 4 clear, 5 treble boost. Buds (2019): `enabled, 5 + preset` with presets 0-4 in the same order from bass boost |
| `0x90` | write | Lock touch controls: 1 locked (Buds+, Live and Pro; newer models take a longer payload, not used) |
| `0xAF` | write | Seamless connection: **0 on**, 1 off |
| `0x50`, `0xBB`-`0xBE` | write | Factory reset and firmware transfer. Never sent. |

Extended status payload:

| Byte | Galaxy Buds (2019) | Buds+ | Buds Live and later |
|---|---|---|---|
| 0 | revision | revision | revision |
| 2, 3 | battery left, right | same | same |
| 6 | wearing bits (bit 0 left, bit 4 right) | placement: left in the high nibble, right in the low | same as Buds+ |
| 7 | ambient on | case battery | case battery |
| 8 | | ambient on | |
| 9 | | | equalizer preset |
| 10 | equalizer on | | touch lock (1 = locked, up to Buds Pro) |
| 11 | equalizer preset (5-9 without Dolby) | equalizer preset | |
| 12 | | touch lock | Buds Live: 1 = noise cancelling on. Others: noise control mode |
| 19 | | | seamless connection, 0 = on |

Placement: 1 worn, 2 out of the ear, 3 in the open case, 4 in the closed case. An earbud in the case is charging; a
battery of 0 means "not known".

## Models

| Model | Frame | Noise control | Extras |
|---|---|---|---|
| Galaxy Buds (2019) | legacy | ambient / off | equalizer |
| Galaxy Buds+ | standard | ambient / off | equalizer, touch lock |
| Galaxy Buds Live | standard | noise cancelling / off | equalizer, touch lock, seamless connection |
| Galaxy Buds Pro | standard | noise cancelling / ambient / off | equalizer, touch lock, seamless connection |
| Buds2, Buds2 Pro, Buds FE, Buds Core, Buds3, Buds3 FE, Buds4 | standard | noise cancelling / ambient / off | equalizer, seamless connection |
| Buds3 Pro, Buds4 Pro | standard | noise cancelling / ambient / adaptive / off | equalizer, seamless connection |

Units are recognised by the Bluetooth name ("Galaxy Buds2 Pro (1A2B)"), most specific name first.

## Left out on purpose

Noise-cancelling strength and ambient volume (the sources disagree on which value is which and on the ranges), the
nine-band custom equalizer of the newest models (band frequencies are not documented), touch-and-hold remapping (the
action table differs per model), ringing the earbuds, the fit test, voice-detect settings, and everything that
resets or flashes.
