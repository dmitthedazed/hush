# Soundcore (Anker)

Not tested on hardware. Built from earshot (MIT, "Earshot contributors"), whose Soundcore notes collect facts from
OpenSCQ30 (GPL-3.0), Gadgetbridge (AGPL-3.0) and soundcorebridge (MIT) plus captures of the official app. Hush uses the
layouts as published by earshot; nothing was taken from the two copyleft projects. The state request quoted in the
tests is earshot's.

## Transport

Bluetooth classic RFCOMM on Soundcore's vendor service, `0cf12d31-fac3-4553-bd80-d6832e7` followed by five hex digits
from the product code with bit 16 set (`…d6832e7b3947` for the Liberty 4 NC, A3947; two models publish an extra suffix). JBL publishes the same base, so names that say JBL
or Harman are never claimed. The firmware-update service of these earbuds (`66666666-…`) is never opened.

## Frame

| | Bytes |
|---|---|
| Phone to earbuds | `08 EE 00 00 00` |
| Earbuds to phone | `09 FF 00 00 01` |
| Then | category, code, total length (u16 LE, the whole frame including the checksum), body, checksum |

Checksum: the sum of every earlier byte, low 8 bits. Codes below `0x80` read, from `0x80` write. Example request:
`08 EE 00 00 00 01 01 0A 00 02`.

## State

`01 01` returns the whole state; Hush reads it on connect, every minute and after each change. Earbuds: battery left
and right at bytes 2 and 3, charging at 4 and 5, firmware at 6 and 11 (five ASCII characters each), serial at 16
(16 characters). Headphones: battery at 0, charging at 1, firmware at 2, serial at 7. The battery byte is a step,
not a percentage: 0-5 × 20 %, (0-9 + 1) × 10 %, or 0-10 × 10 %, depending on the model.

The sound-mode block sits at a model-specific offset and is pushed by itself as `06 01`:

| Byte | Meaning |
|---|---|
| 0 | 0 noise cancelling, 1 transparency, 2 normal |
| 1 | manual strength in the high nibble (1-3 or 1-5), adaptive level in the low nibble |
| 2 | transparency type, or a copy of byte 0 on some models |
| 3 | cancelling type (manual, adaptive, transportation or multi-scene) |
| 4 | bit 0 wind noise reduction, bit 1 wind detected (read-only) |
| 5… | model-specific, written back unchanged |

`06 81` writes the whole block back (read, change, write). Single settings are written with their own command and a
`[0|1]` body; auto power off takes `[enabled, duration index]`.

## When Hush writes

Only when the state has exactly the documented size, the length byte points at the mode block where the model has
one, and the serial starts with the model's digits. Otherwise the earbuds are shown read-only with a line saying so.
The Liberty 5, P40i, P31i and R60i NC get the empty `05 01` and `05 81` session start the app sends before their
first write.

## Models

| Model | Code | State | Mode block | Settings |
|---|---|---|---|---|
| Liberty 4 NC | A3947 | 159 | 126, 7 bytes | touch tone, gaming mode, sound leak compensation, multipoint, low battery prompt, auto off |
| Liberty 5 | A3957 | 154 | 119, 7 | wearing tone, multipoint, auto off, wear detection, touch tone, gaming mode |
| P40i | A3955 | 152 | 119, 7 | touch tone, multipoint, auto off, low battery prompt |
| R50i NC / P30i | A3959 | 91 | 64, 7 | touch tone, multipoint, auto off, gaming mode |
| A30i | A3958 | 91 | 64, 7 | touch tone, 3D surround, auto off |
| P31i, R60i NC | D1202 | 152 | 119, 8 | touch tone, low battery prompt, multipoint, auto off |
| Space A40 | A3936 | 143 | 117, 6 | touch tone, multipoint, auto off, gaming mode |
| Liberty 3 Pro | A3952 | 153 | 121, 6 | touch tone, wear detection, wearing tone, auto off |
| Space One | A3035 | 95 | 69, 6 | multipoint, auto off |
| Space One Pro | A3062 | 95 | 69, 6 | multipoint, auto off |
| Space Q45 | A3040 | 142 | 49, 6 | multipoint, auto off |

Setting offsets are in `protocol/soundcore/…/Soundcore.kt`.

## Never sent

Power off, pairing mode, forgetting or connecting hosts, the find tone, button reset, alarms, the fit test, and
anything on the update channel. Not built: the Sleep earbuds, the 2025 tag-length-value generation (Liberty 5 Pro and
others: no write commands documented), and the models whose layouts are not documented.
