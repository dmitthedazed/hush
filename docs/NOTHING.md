# Nothing and CMF earbuds

Not tested on hardware. Everything here was written from protocol facts published by Gadgetbridge (AGPL-3.0,
`service/devices/nothing`, `devices/nothing`); no code was copied or translated. The byte examples in the tests are
built from this description, not taken from captures.

## Transport

Bluetooth classic RFCOMM, service UUID `aeac4a03-dff5-498f-843a-34487cf133eb`. One request per frame; the earbuds
answer with a frame carrying the same command number with the top bit forced on.

## Frame

All multi-byte fields are little-endian.

| Offset | Size | Field |
|---|---|---|
| 0 | 1 | Start of frame, `0x55` |
| 1 | 2 | Control word |
| 3 | 2 | Command |
| 5 | 2 | Payload length |
| 7 | 1 | Frame sequence number |
| 8 | n | Payload |
| 8+n | 2 | CRC, only when the control word has bit `0x20` |

Control word: bits 0-4 are a response code (0 = success, anything else is an error and the frame is ignored), bit
`0x20` says a CRC follows, bit `0x40` is set by models that count frames, bits 8-11 are the device type (1 = TWS
earbuds; other types are ignored). Requests use `0x0120`; the battery request uses `0x5120`. Models that count frames
send `control | 0x40` and a sequence number that goes up by one per frame and wraps to 0 before reaching `0xFD`;
the others always send sequence 0.

CRC: CRC-16 with reflected polynomial `0xA001`, initial value `0xFFFF`, over every byte before the CRC.

Incoming commands are compared after setting bit `0x8000` (a reply to `0x4007` and a notification `0xC007` are the
same message).

## Commands

| Command | Direction | Payload |
|---|---|---|
| `0xC042` | read | Firmware version, reply is ASCII text |
| `0xC007` | read | Battery; also pushed as `0xE001` |
| `0xC00E` | read | In-ear detection, reply byte 2 is 1 when on |
| `0xC01E` | read | Noise mode; also pushed as `0xE003`. Reply `01 mode 00` |
| `0xC050` | read | EQ preset, reply byte 0 is the preset |
| `0xC04E` | read | Ultra Bass, reply `enabled level` (level is twice the 1-5 step) |
| `0xC04F` | read | Spatial audio, reply byte 0 is 1 when on |
| `0xC041` | read | Low latency, reply byte 0 is 1 when on |
| `0xC018` | read | Gestures: count, then `side 01 gesture action` per entry |
| `0xF004` | write | In-ear detection: `01 01 on` |
| `0xF00F` | write | Noise mode: `01 mode 00` |
| `0xF01D` | write | EQ preset: `preset 00` |
| `0xF051` | write | Ultra Bass: `enabled level*2` |
| `0xF052` | write | Spatial audio: `on` |
| `0xF040` | write | Low latency: `01` on, `02` off |
| `0xF003` | write | Gesture: `01 side 01 gesture action` |
| `0xF002` | write | Ring the earbuds: `01` start, `00` stop (not used by Hush) |
| `0xE002` | push | Case closed with the earbuds inside |

Battery payload: a count, then `id value` pairs. Id 2 = left, 3 = right, 4 = case. Bits 0-6 of the value are the
level in percent, bit 7 means charging.

Noise modes: 1 = noise cancelling (high), 2 = medium, 3 = light, 4 = adaptive, 5 = off, 7 = transparency.

EQ presets: 1 Rock, 2 Electronic, 3 Pop, 4 Enhance vocals, 5 Classical, 6 Custom, 7 Dirac OPTEO. Only the preset
number is known; the custom curve's own command is not, so Hush offers presets and no band editor.

Gestures: sides 2 = left, 3 = right; gestures 2 = double tap, 3 = triple tap, 7 = tap and hold, 9 = double tap and
hold. Actions: 1 none, 2 play/pause, 8 previous, 9 next, 0x0B voice assistant, 0x12 volume up, 0x13 volume down,
0x0A cycle ANC / transparency / off, 0x16 cycle ANC / transparency, 0x14 cycle ANC / off, 0x15 cycle transparency / off.

## Models

| Model | Bluetooth name | Counts frames | Noise modes | EQ presets | Extras |
|---|---|---|---|---|---|
| Ear (1) | `Nothing ear (1)` | no | ANC, light, transparency, off | none | in-ear, three gestures |
| Ear (2) | `Ear (2)` | no | ANC, light, transparency, off | none | in-ear |
| Ear (stick) | `Ear (stick)` | yes | none | none | in-ear |
| Ear (a) | `Nothing Ear (a)` | yes | ANC, medium, adaptive, off | none | in-ear, low latency |
| CMF Buds Pro 2 | `CMF Buds Pro 2` | no | ANC, light, transparency, off | all seven | in-ear, Ultra Bass |
| CMF Buds 2 | `CMF Buds 2` | no | ANC, light, transparency, off | all seven | in-ear, Ultra Bass, spatial audio |
| CMF Buds 2 Plus | `CMF Buds 2 Plus` | no | ANC, light, medium, adaptive, transparency, off | all but Dirac | in-ear, Ultra Bass, spatial audio, low latency, gestures |
| CMF Buds 2a | `CMF Buds 2a` | yes | ANC, transparency, off | all but Custom | Ultra Bass, low latency, gestures |

The source lists Ear (stick) with the default mode list (ANC and off) although it has no noise cancelling; Hush
leaves noise control out for it. Gesture remapping is known for the Ear (1) (three slots) and the two CMF models
above (all eight slots).

## What Hush does

Battery (left, right, case), firmware version, noise mode, EQ preset, in-ear detection, Ultra Bass and its level,
spatial audio, low latency and gesture remapping, each only on the models the table lists. Ringing the earbuds is not
sent. No firmware or reset command is known or used.
