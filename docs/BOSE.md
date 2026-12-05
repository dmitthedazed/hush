# Bose

Not tested on hardware. Built from bosectl (MIT, Aaron Bockelie), whose author ran each layout below on the real
headphones, cross-checked with earshot's notes (MIT). based-connect (GPL-3.0) was not used. bosectl's published
battery fixture for the QC Ultra Earbuds is quoted in the tests with that attribution.

## Transport

Bluetooth classic RFCOMM. The CSR-based models (QC35, QC45, QC SE, QuietComfort Headphones, QC Earbuds) answer on
channel 8, reached through the Serial Port record; the QC SC has been seen on 9, which is tried too. The QC Ultra
models and the Ultra Open Earbuds use channel 2. Hush dials the channel directly for those. The CSR models answer
nothing until a GET of `[0.1]` has been sent.

## Packet

`function block, function, flags, length, payload`. The low nibble of flags is the operator: 0 SET, 1 GET, 2 SETGET,
3 STATUS, 4 ERROR, 5 START, 6 RESULT, 7 PROCESSING. No start byte or checksum: packets follow each other and the
length cuts them. A GET is answered with STATUS; plain SET needs authentication on most blocks and is never used.

## Functions

| Address | Use | Payload |
|---|---|---|
| `0.1` | init | GET, sent first |
| `0.5` | firmware | ASCII |
| `2.2` | battery | one byte; earbuds: 4-byte records `level, FF, FF, component` with 1 right, 2 left, 3 case, 4 both buds |
| `1.6` | QC35 noise reduction | SETGET `[value]`: 0 off, 1 high, 2 wind, 3 low |
| `31.3` | listening mode | GET → `[index]`; START `[index, 0]` switches (1 instead of 0 plays the voice prompt) |
| `1.5` | QC Earbuds noise level | GET → `[steps, current, flags]`; SETGET `[current, 1]`; 0 is the most cancelling |
| `1.7` | three-band equalizer | GET → records `min, max, current (signed), band` for bass 0, mid 1, treble 2; SETGET `[value, band]`, −10…+10 |
| `1.10` | multipoint | GET → bit 1 of byte 0; SETGET `[1 or 0]` |
| `1.11` | self voice (sidetone) | GET → `[x, level]`; SETGET `[1, level]`: 0 off, 1 high, 2 medium, 3 low |

Built-in listening modes: 0 Quiet, 1 Aware on every model with modes; 2 Immersion and 3 Cinema on the QC Ultra line.
Higher indices are the user's own modes; Hush shows which one is active but does not edit them (the 39-byte mode
records differ per firmware).

## Models

| Model | Noise control | Extras |
|---|---|---|
| QuietComfort 35 (and II) | high / low / wind / off | self voice |
| QuietComfort 45, QuietComfort SE | Quiet / Aware | equalizer, multipoint, self voice |
| QuietComfort Headphones (2023) | Quiet / Aware | equalizer |
| QuietComfort Earbuds (2020) | Quiet / Aware, level 0-10 | equalizer, multipoint, self voice, left / right / case not reported separately |
| QuietComfort Ultra Headphones | Quiet / Aware / Immersion / Cinema | equalizer, multipoint, self voice |
| QuietComfort Ultra Earbuds | Quiet / Aware / Immersion / Cinema | equalizer, multipoint, self voice, left / right / case |
| Ultra Open Earbuds | none (open-ear) | equalizer, multipoint, left / right / case |

Only names containing "Bose" or "QuietComfort" are claimed. The equalizer's bands have names but no published
frequencies, so AutoEq is not offered on them.

## Never sent

Pairing mode, power off, audio routing between hosts, button remapping, renaming, editing or deleting custom modes,
and anything in the firmware-update blocks.
