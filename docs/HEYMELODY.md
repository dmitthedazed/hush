# OPPO, OnePlus and realme earbuds (HeyMelody protocol)

Not tested on hardware. OPPO, OnePlus and realme earbuds share one control protocol, used by OPPO's HeyMelody app,
the OnePlus Buds app and realme Link. Hush builds it once (`protocol/heymelody`) and lists it under three brands
(`devices/oppo`, `devices/oneplus`, `devices/realme`).

## Sources and licences

- **BudsControl** by amarsakore (MIT): the frame layout, the command numbers, the parsers' rules, and the model catalog
  in `DeviceCatalog.swift`. Its author runs it on OnePlus earbuds; contributors added the Buds Pro 3.
- **oppo-pods**, a Noctalia community plugin by osp54 (MIT): the per-model noise-mode bit layouts and realme product
  ids, which BudsControl's catalog carries. Its README says the layouts were proven on real earbuds.
- **RawS-Music** HeyMelody device profiles (Apache License 2.0, https://github.com/QFDY-GZC/RawS-Music): the model list,
  equalizer preset numbers and feature flags, via BudsControl's catalog.
- Gadgetbridge (AGPL-3.0) was read for the realme model names only; no code was taken.

`HeyMelodyCatalog.kt` is generated from BudsControl's catalog by a script and carries that data unchanged; the rest of
the module is Hush's own code. The notices the licences ask for:

```
BudsControl — MIT License, Copyright (c) 2026 amarsakore
oppo-pods  — MIT License, Copyright (c) 2026 osp54
```

> Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
> documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
> rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
> persons to whom the Software is furnished to do so, subject to the following conditions: The above copyright notice
> and this permission notice shall be included in all copies or substantial portions of the Software. THE SOFTWARE IS
> PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED.

RawS-Music's profiles are licensed under the Apache License, Version 2.0 (https://www.apache.org/licenses/LICENSE-2.0);
they are distributed on an "AS IS" basis, without warranties or conditions of any kind. The catalog was converted to
Kotlin; no other change was made to the data.

## Transport

Bluetooth classic RFCOMM. Two service records exist on different generations, `0000079a-d102-11e1-9b23-00025b00a5a5`
and `00001107-d102-11e1-9b23-00025b00a5a5`; Hush tries both, then the Serial Port Profile.

## Frame

`AA, length, 00 00, command (u16 LE), sequence, payload length (u16 LE), payload`. The length counts everything after
it (payload + 7) and is LEB128: seven bits per byte, low group first, the top bit set while more bytes follow (long
frames such as host lists pass 127). There is no checksum. Replies carry the command with bit 15 set (`0x0106` →
`0x8106`); a reply's first payload byte is a status, 0 = success.

## Commands

| Command | Use | Payload |
|---|---|---|
| `0x0100` | hello | reply: status, then a capability bitmap (bit n in byte n / 8): 3 gestures, 5 find, 7 switches, 8 noise control, 10 equalizer, 34 custom EQ |
| `0x0103` | product id | reply: status, three bytes low first: `00 14 20 06` is product `062014` (OnePlus Buds Pro 2) |
| `0x0106` | battery | reply: status, count, then (part, value) pairs: 1 left, 2 right, 3 case; bits 0-6 level, bit 7 charging |
| `0x0205` | subscribe to pushes | `03 01 02 03` |
| `0x0204` | push | first byte the kind: 1 battery (as above), 2 wearing, 3 noise mode, 5 low latency, 6 hosts |
| `0x010C` | read noise mode | `01 01`; reply holds `01 01` and the mode mask (u16 LE, one bit set) |
| `0x0404` | set noise mode | `01 01` and the mask, as many bytes as the bit needs |
| `0x010F` | read equalizer preset | reply: status, preset id |
| `0x0406` | set equalizer preset | preset id |
| `0x010D` | read switches | `01 06` for low latency; reply: status, count, (id, value) pairs |
| `0x0403` | set switch | `06, 0/1` for low latency |

Noise "mode types": 1 off, 2 transparency, 3 mild, 4 max, 5 noise cancelling without a level, 6 voice enhancement,
7 smart, 8 moderate, 10 adaptive. Which mask bit selects which type differs per model, and some models report a mode
with another bit than the one that sets it (the Buds 4 set transparency with bit 2 and report bit 8); the catalog has
both layouts. Unknown OPPO and OnePlus models get the layout most share (off, transparency, plain noise cancelling);
unknown realme models get realme Link's single layout (off, transparency, mild, max, moderate, smart).

## What Hush does

The model is guessed from the Bluetooth name and settled by the product id. If the hello bitmap says the earbuds have
no noise control or no equalizer, that part is dropped and stays dropped when the product id is read. Noise control
shows noise cancelling, transparency and off; the cancelling level (max, moderate, mild, smart, adaptive, whichever the
model has) is a choice under noise control. After a mode change the mode is read back. Equalizer presets are listed by
the model's preset numbers; low latency is offered on models whose catalog entry lists it. The battery is read every
minute and on each push.

## Left out

Gesture remapping (allowed actions differ per model and are not in the catalog), the custom equalizer (it rewrites
stored curves on the earbuds), the multipoint host list and switching hosts, the find tone, the wearing state, and the
firmware version (its reply layout is not documented in an MIT or Apache source).

## Models

The add screen lists 27 OnePlus and 48 OPPO models by their catalog names, the six realme models Gadgetbridge names
(Buds Air 5 Pro, Air6 Pro, T100, T110, T200, T300), and one "Other … earbuds" entry per brand that takes any unlisted
`OnePlus …Buds`, `OPPO Enco …` or `realme Buds …` name and reads its layout from the product id. Chinese-market
variants that share a name with a listed model are not listed separately; their product ids still pick the right
layout.
