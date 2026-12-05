# Huawei FreeBuds, FreeLace, FreeClip and Honor Earbuds 2

Not tested on hardware. Written from protocol facts published by OpenFreebuds (GPL-3.0, `openfreebuds/driver/huawei`)
and Gadgetbridge (AGPL-3.0); no code was copied or translated. Test bytes are built from this description.

## Transport

Bluetooth classic RFCOMM. Gadgetbridge opens the Serial Port Profile record (`00001101-…`); OpenFreebuds dials a fixed
RFCOMM channel instead: 16 on the oldest models (FreeBuds 4i, 5i, SE, FreeLace Pro), 1 on the rest. Hush tries the
SPP record first and the model's channel second.

## Frame

| Offset | Size | Field |
|---|---|---|
| 0 | 1 | `0x5A` |
| 1 | 2 | Length, big-endian: the bytes from offset 3 up to the CRC |
| 3 | 1 | `0x00` |
| 4 | 2 | Command (service, command) |
| 6 | n | Parameters, each `type, length, value` |
| 6+n | 2 | CRC-16/XMODEM (polynomial 0x1021, start 0) over everything before it, big-endian |

A read lists the wanted parameter types with length 0. The answer carries the same command; parameter 127 is a
result code on write acknowledgements.

## Commands

| Command | Use | Parameters |
|---|---|---|
| `01 07` | read device info | read 0-31; answer 3 = hardware version, 7 = firmware version, 9 = serial, 10 = sub-model, 15 = model (text) |
| `01 08` | read battery | read 1, 2, 3; answer 1 = overall level, 2 = left, right, case (three bytes), 3 = charging flags (any byte 1 = charging) |
| `01 27` | battery push | same parameters as the read answer |
| `2B 2A` | read noise control; also pushed on change | read 1, 2; answer parameter 1 = `level, mode` |
| `2B 04` | set noise control | parameter 1 = `mode, FF` to switch mode, or `active mode, level` to set the strength |
| `2B 03` | push | parameter 8 or 9 = 1 when the earbuds are worn |
| `2B 11` / `2B 10` | read / set pause when taken out | parameter 1 = 1 on |
| `2B 6C` | low latency | read parameter 2; write parameter 1 = 1 on |
| `2B A3` / `2B A2` | read / set connection preference | read answer parameter 2, write parameter 1: 0 = stable connection, 1 = sound quality |
| `2B 4A` | read equalizer | read 1-8; answer parameter 2 = active preset id (signed) |
| `2B 49` | set equalizer preset | parameter 1 = preset id |
| `2B 2F` / `2B 2E` | read / set dual connection | parameter 1 = 1 on |

Noise modes: 0 off, 1 noise cancelling, 2 awareness. Strength under noise cancelling: 1 cosy, 0 general, 2 ultra,
3 dynamic (only on models that have it). Under awareness: 1 voice boost, 2 normal. The source project always sends
`FF` as the second byte of a mode switch, so Hush does too.

Equalizer preset ids: default, bass boost, treble boost and voices, numbered per model (below). Custom curves use a
longer `2B 49` payload that also creates and deletes stored presets; Hush does not send it.

## Models

| Model (Bluetooth name) | Channel | Noise control | Other |
|---|---|---|---|
| HUAWEI FreeBuds 3 | 1 | not in the source | battery, info |
| HUAWEI FreeBuds 4i; HONOR Earbuds 2, 2 SE, 2 Lite | 16 | modes | pause when taken out |
| HUAWEI FreeBuds 5i | 16 | modes, strength with dynamic | pause, connection preference, low latency, presets 1/2/3/9 |
| HUAWEI FreeBuds 6i | 1 | modes, strength with dynamic | pause, connection preference, low latency, presets 1/2/3/9 |
| HUAWEI FreeBuds Pro | 1 | modes, strength with dynamic, voice boost | dual connection |
| HUAWEI FreeBuds Pro 2 | 1 | modes, strength | pause, connection preference, presets 1/2/3, dual connection |
| HUAWEI FreeBuds Pro 3, Pro 4 | 1 | modes, strength with dynamic, voice boost | pause, connection preference, presets 5/1/2/9, dual connection |
| HUAWEI FreeBuds Pro 5 | 1 | as Pro 3 | as Pro 3, plus low latency |
| HUAWEI FreeClip | 1 | none (open-ear) | pause, connection preference, presets 5/1/2/9, dual connection |
| HUAWEI FreeClip 2 | 1 | none (open-ear) | pause, presets 1/2/3/9 |
| HUAWEI FreeBuds SE | 16 | none | battery, info |
| HUAWEI FreeBuds SE 2 | 1 | none | low latency, presets 1/2/3/9 |
| HUAWEI FreeBuds SE 4 ANC | 1 | modes, strength with dynamic | low latency, presets 1/2/3/9 |
| HUAWEI FreeBuds Studio | 1 | modes, strength with dynamic, voice boost | one battery, pause, presets 1/2/3 (write only: the active one cannot be read) |
| HUAWEI FreeLace Pro | 16 | modes, strength | |
| HUAWEI FreeLace Pro 2 | 1 | modes, strength with dynamic, voice boost | one battery, connection preference, low latency, dual connection |

Preset lists read "default / bass boost / treble boost / voices" in the order given.

## Left out on purpose

Gesture remapping (double tap, triple tap, long press, swipe: each model takes a different option table), the list of
dual-connection hosts and connecting or forgetting one of them, custom equalizer curves (writing one creates a stored
preset on the earbuds), the voice-prompt language, and the log dump.
