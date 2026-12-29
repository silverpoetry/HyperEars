# Edifier (BES/恒玄) Bluetooth Protocol Analysis

> Edifier W860NB PRO was verified on real hardware through Edifier Connect v8.4.39 traffic.
> Edifier 花再 Evo Pro was verified from community protocol-test captures supplied in
> [HyperEars PR #17](https://github.com/silverpoetry/HyperEars/pull/17), 2026-08-02.
> The current implementation independently models the captured interoperability facts.
>
> **Evidence levels:**
>
> - **W860NB PRO** — Full real-device verification (ANC, battery, capabilities, SPP framing)
> - **花再 Evo Pro** — Real-device verification (BES framing, `ancIndex=0x1B`, left/right battery
>   via `0xF2`, and `1/2/3→ANC`, `4→WIND`, `5→TRANSPARENCY`, `6→OFF`)
> - **FitBuds Turbo** — Contributor device verification in
>   [PR #62](https://github.com/silverpoetry/HyperEars/pull/62): plaintext payloads, `0xF2` left/right
>   battery, `0x1B` four-mode control and `0x08/0x09` game mode. Case readings remain unverified.
> - **W820NB** — V1 status frames on the base and Double Gold models. Double Gold battery
>   and noise readback verified on `0617c094`. See the V1 section below.
> - **Other models** — W830NB and STAX have family candidates. The V2 transport and
>   commands below describe candidates until confirmed by valid responses.

## SPP Connection

- **Service UUID**: `EDF00000-EDFE-DFED-FEDF-EDFEDFEDFEDF`
- **Fallback**: RFCOMM channel 1 via `BluetoothDevice.createRfcommSocket(1)`
- **Connection order**: First try `createRfcommSocketToServiceRecord(uuid)`, on failure retry with channel 1

## Frame Format (BLE v2, confirmed live)

**App → Device (Send):**

```text
[0xAA][APP_CODE][CMD_INDEX][LEN_H][LEN_L][PAYLOAD...][CRC]
```

Example: `AA EC D8 00 00 6E` (device function query)

**Device → App (Response):**

```text
[0xBB][APP_CODE][CMD_INDEX][LEN_H][LEN_L][PAYLOAD...][CRC]
```

Older firmware may use `0xCC`. Example: `BB EC D0 00 01 99 11` (battery response)

| Field | Size | Description |
|-------|------|-------------|
| Header | 1 byte | Send=`0xAA`(170), Receive=`0xBB`(187), Old=`0xCC`(204) |
| APP_CODE | 1 byte | `0xEC` (236) for app commands |
| CMD_INDEX | 1 byte | Command identifier (see below) |
| LENGTH | 2 bytes | Big-endian, payload length (not including header/CRC) |
| PAYLOAD | N bytes | XOR `0xA5` by default; plaintext on FitBuds Turbo |
| CRC | 1 byte | Sum of all preceding wire bytes & 0xFF |

### Payload Encryption (XOR 0xA5, confirmed)

The default dialect carries XOR-`0xA5` payloads in both directions. Key source:
`ECCommand.EncryptionCode.Encryption10.value` = `Opcodes.IF_ACMPEQ` = 165 = `0xA5`.

- Battery response: `0x99 ^ 0xA5 = 0x3C = 60%`
- ANC response: `B5 A0 ^ A5 A5 = 10 05` → ancIndex=16, ancValue=5
- ANC set (send): plaintext `10 04` is transmitted as `B5 A1`

### CRC Verified

- `AA EC D8 00 00` → 170+236+216 = 622 = 0x26E → `&0xFF` = `0x6E` ✓
- `AA EC D0 00 00` → 170+236+208 = 614 = 0x266 → `&0xFF` = `0x66` ✓
- `BB EC D0 00 01 99` → 187+236+208+0+1+153 = 785 = 0x311 → `&0xFF` = `0x11` ✓ (CRC over encrypted payload)

## ANC Control (confirmed live)

### Set ANC (cmd 0xC1 / 193)

```text
[ancIndex][ancValue]
```

- **ancIndex** = `0x10` (16) — ANC16 slot on W860NB PRO
- **ancValue** mapping (verified by live capture):

| ancValue | Mode (中文) | Mode (EN) | NoiseMode |
|----------|------------|-----------|-----------|
| 1 | 深度降噪 | Deep NC | ANC |
| 2 | 舒适降噪 | Comfort NC | ANC |
| 3 | 防风噪 | Wind noise | WIND |
| 4 | 环境声 | Ambient | TRANSPARENCY |
| 5 | 降噪关 | NC Off | OFF |

Live example: `AA EC C1 00 02 B5 A6 B4` = set wind noise mode
(plaintext `10 03` → encrypted `B5 A6`; CRC: AA+EC+C1+00+02+B5+A6 = 0x2B4 → &0xFF = 0xB4 ✓)

### Query ANC (cmd 0xCC / 204)

```text
[empty payload]
```

Response payload is 2-3 bytes, XOR-encrypted. After decrypt:

- byte[0] = ancIndex (`0x10`)
- byte[1] = ancValue (1-5, see mapping above)

Verified: `BB EC CC 00 02 B5 A0 CA` → `B5 A0` → decrypt `10 05` = NC off.

### Query Battery (cmd 0xD0 / 208)

```text
[empty payload]
```

Response example: `BB EC D0 00 01 99 11` — single-byte XOR-encrypted payload.
`0x99 ^ 0xA5 = 0x3C = 60%`. Percent may include charging flag in high bit (not yet confirmed).

## 花再 Evo Pro dialect (confirmed capture)

Evo Pro retains the same RFCOMM framing, checksum and XOR key, but it does not use W860NB PRO's
ANC slot or battery query.

| Property | Evo Pro value |
|---|---|
| ANC slot | `0x1B` |
| Battery source | `0xF2` device-state response |
| Battery topology exposed by HyperEars | Independent left/right values; case unknown |
| Noise values | `1/2/3=ANC`, `4=WIND`, `5=TRANSPARENCY`, `6=OFF` |

Captured ANC state:

```text
BB EC CC 00 02 BE A3 D6
                 └─ BE A3 XOR A5 A5 = 1B 06 → slot 0x1B, off
```

Captured device state:

```text
BB EC F2 00 06 A6 C1 C7 A5 A6 B4 CC
                 └─ payload XOR A5 = 03 64 62 00 03 11
                                      └─ └─ left 100%, right 98%
```

The leading `03` is frame metadata, not a 3% battery value. This interpretation is corroborated by
the same real-device session reporting full left/right batteries. HyperEars exposes bytes 1 and 2
as left and right levels. The remaining `0xF2` fields stay unclaimed until charging and case
semantics are independently captured; the case therefore remains unavailable. A wind-noise write
uses value `4`, for example:

```text
AA EC C1 00 02 BE A1 B8
                 └─ plaintext 1B 04
```

## FitBuds Turbo plaintext dialect

The exact normalized names `edifierfitbudsturbo` and `fitbudsturbo` select this candidate. It uses
the shared BES RFCOMM endpoints with plaintext responses and writes (`plaintextPayloads=true`).
Other adapters retain the XOR dialect. The contributor supplied these complete frames in PR #62:

```text
BB EC CC 00 02 1B 06 96                 mode slot 0x1B, OFF
BB EC F2 00 06 03 64 64 00 03 11 7E     left/right 100%, case offline
AA EC C1 00 02 1B 01 75                 set ANC
```

Only the observed `0x1B` dialect is accepted: `1/2/3=ANC`, `4=WIND`, `5=TRANSPARENCY`, `6=OFF`.
Game query `0x08` and write `0x09` use a single plaintext Boolean byte (`0` or `1`). A valid
game response cannot unlock noise controls, and noise confirmation does not wait for game state.
Noise writes publish their target after successful transport write and request one read-only
`0xCC` correction. Game writes wait for device state and request `0x08` readback.

FitClip Ultra and Turbo share model-owned game-state reset and typed control contracts. Turbo
reuses the native game card when only game state is known, then uses native three-state ANC with
independently visible wind/game options after noise confirmation. The shared card host restores
the original title, items and layout on unbind. Contributor protocol verification and subsequent
maintenance-layout verification are tracked separately in the PR.

## Unavailable TWS batteries

The shared `0xF2` parser maps left/right zero values to unavailable (`null`), following the
single-ear report supplied in [PR #61](https://github.com/silverpoetry/HyperEars/pull/61).
Each ear field must first decode to `0..100`; out-of-range fields invalidate the report.
A valid report with both ears unavailable is still a complete snapshot: it clears stale ear
levels and retains any readable case level. An offline case clears the old case reading too.
Aggregate `0xD0` and online case levels retain genuine zero percent values. The protocol-test
display uses a dash for missing readings and includes readable case telemetry.

## Other Key Commands (confirmed live)

| Command | Index (hex) | Direction | Notes |
|---------|-------------|-----------|-------|
| battery_query | 0xD0 | query | battery |
| anc_query | 0xCC | query | noise state |
| anc_set | 0xC1 | set | `[ancIndex][ancValue]` |
| device_state_query | 0xF2 | query | TWS state |
| version_query | 0xC6 | query | version |
| name_query | 0xC9 | query | device name |
| device_function_query | 0xD8 | query | capabilities bitmap |
| game_state_query | 0x08 | query | game mode |

## Device Name

- Bluetooth name confirmed: `EDIFIER W860NB Pro`
- Evo Pro capture name: `漫步者・花再 Evo Pro`

## Notes for HyperEars Integration

1. W860NB PRO is a **headphone** (formFactor = HEADPHONES)
2. SPP UUID `EDF00000-EDFE-DFED-FEDF-EDFEDFEDFEDF` is primary, fallback RFCOMM channel 1
3. Send header is `0xAA`, receive header is `0xBB` (older `0xCC`)
4. CRC = sum of all preceding bytes & 0xFF — confirmed
5. W860NB PRO uses slot `0x10` with values 1=depth, 2=comfort, 3=wind, 4=ambient, 5=off
6. Evo Pro uses slot `0x1B` with values 1/2/3=ANC, 4=wind, 5=ambient, 6=off
7. Default send and response payloads use XOR `0xA5`; FitBuds Turbo explicitly uses plaintext
8. The W860NB PRO executes ANC writes immediately; HyperEars skips the readback
   round-trip to keep control latency low
9. Family candidates start with no private battery or noise-control capability. A valid battery
   response opens private battery; a valid ANC state response records that device's returned
   supported dialect and only then opens writable noise modes. A D8 function reply confirms the
   BES transport but does not by itself claim battery or ANC support.
10. The stock MiLink card keeps its native transparency, ANC and off controls. After four-mode
    evidence is confirmed, HyperEars exposes WIND as a switch beside that native section. The same
    CardAdapter recognizes both the original ANC row and HyperOS 4's select-card row; the switch is
    rendered from authoritative Adapter state and keeps no duplicate UI state.

## W820NB V1 dialect (bleVersion = 1, confirmed by RFCOMM capture)

The W820NB units in [#140](https://github.com/silverpoetry/HyperEars/issues/140) and
[#156](https://github.com/silverpoetry/HyperEars/issues/156) sent the following V1 framing:

```text
Send:    [0xAA][LEN][CMD_INDEX][PAYLOAD...][CHECKSUM_H][CHECKSUM_L]
Receive: [0xBB][LEN][CMD_INDEX][PAYLOAD...][CHECKSUM_H][CHECKSUM_L]
```

- `LEN` = `payload.size + 1`; the command byte is counted and no separate length field follows.
- Payloads are plaintext; there is no XOR `0xA5` step.
- The 16-bit checksum is `(8217 + sum of all preceding bytes) & 0xFFFF`, transmitted big-endian.

A retail `EDIFIER W820NB` session captured while HyperEars 3.3.0 was connected shows the mismatch
directly: every BES v2 query (`AA EC D0 00 00 66`, `AA EC CC 00 00 62`, `AA EC D8 00 00 6E`) on
the `EDF00000-…` RFCOMM channel is ignored, while the headset pushes a V1 frame on its own:

```text
BB 02 C3 03 21 9C      A2DP state push, 8217 + BB + 02 + C3 + 03 = 0x219C
```

| Command | Index | Wire example |
|---|---|---|
| battery_query | `0xD0` | `AA 01 D0 21 94` → `BB 02 D0 35 21 DB`, payload `0x35` = 53% |
| anc_query | `0xCC` | `AA 01 CC 21 90` → `BB 03 CC 02 06 21 AB`, payload `[mode][level]` |
| anc_set | `0xC1` | `AA 02 C1 02 21 88` (mode) or `AA 03 C1 03 06 21 90` (mode + level) |
| a2dp_state (device) | `0xC3` | `BB 02 C3 03 21 9C` |

The unsolicited C3 report identifies framing only. Each capability needs its own read reply.
A valid D0 supplies battery. CC reports 1 (off), 2 (ANC) or 3 (transparency).
Read CC after a C1 write. Use the vendor service through SDP only, since #140 negotiated
channel 14. Never guess a fixed channel for this profile.

| Name | Transport and evidence |
| --- | --- |
| W820NB, with or without EDIFIER / 漫步者 | RFCOMM V1. [#140](https://github.com/silverpoetry/HyperEars/issues/140) still needs verification with class 0x1f00. |
| W820NB 双金标版 | Same profile. [Signed build 0617c094](https://github.com/silverpoetry/HyperEars/issues/156#issuecomment-8066643274) read 53% then 52% and noise modes without the previous restart loop. |
| W820NB Plus / 三金标版 / other suffixes | Standard audio only. [Plus 2025 BLE](https://github.com/mechanig/edifier-control) needs separate transport evidence for each version. |
| W830NB / W860NB | Keep V2 family candidates and the exact W860NB PRO configuration separate. |

Only a complete registered alias on an active A2DP connection can compensate for an absent
device class. The vendor SPP service alone cannot distinguish W820 revisions.
