# PES 2017 / 2018 career save format — verified findings

This document records what was established from the **two real backups supplied for this work**
and what remains unverified. Nothing here is copied from a guess; every "verified" row was
measured on the actual files or exercised by an automated test on them.

Supplied archives (Android native ports, PES 2017 and PES 2018, Xbox 360 Europe builds):

```
pes2017.zip  -> saves/ML00000000/{.xcontent,data.bin,data.inf,data.png}
                saves/BL00000000/...
                saves/SYSTEM00000000/...          + rotated SYSTEM00000000.bak
pes2018.zip  -> saves/ML00000000, saves/BL00000000, saves/SYSTEM00000000
```

These are **not** Xbox 360 STFS packages. The ports emulate the content device as a plain
directory, so `data.bin` is the raw file the title wrote through `save0:`.

## Payload sizes (measured)

| Game | Package | Bytes |
| --- | --- | --- |
| PES 2017 | `ML00000000/data.bin` | 11 607 529 |
| PES 2017 | `BL00000000/data.bin` | 11 568 265 |
| PES 2017 | `SYSTEM00000000/data.bin` | 342 664 |
| PES 2018 | `ML00000000/data.bin` | 12 204 687 |
| PES 2018 | `BL00000000/data.bin` | 12 168 908 |
| PES 2018 | `SYSTEM00000000/data.bin` | 201 560 |

## Header (verified, both games, all packages)

```
0x00  u32 LE   save type        0x0A ML, 0x0B BAL, 0x10 system
0x04  u32 BE   header size      0x00000050
0x08  u32 BE   declared size
0x0C  u32 BE   size tag         10000 (0x2710)
0x20  u32 LE   version marker   25 -> PES 2017; 67/80/81 -> PES 2018
0x30  32 B     opaque block     written by the title; changes between saves; not
                                SHA-256/MD5 of the payload. NEVER rewritten by this app.
0x50  ...      tables
```

The 32 bytes at `0x30` differ between the ML and BAL saves of the *same* game, so they are not a
constant and their derivation is still unknown. The editor copies them byte for byte.

## Tables (verified)

| Structure | Offset | Stride | Count on the real saves |
| --- | --- | --- | --- |
| Team table | `0x50` | `0x520` (1 312) | 498 (PES 2017), 503 (PES 2018) |
| Team name | `+0x04` | 46-byte NUL-terminated UTF-8 | — |
| Team short name | `+0x4A` | 6 bytes, NUL then `0xFF` padding | — |
| Player name table | located by record signature | 632 | ≥ 500 records per save |
| Player name | `+0x84` | 46-byte NUL-terminated text | — |
| Transfer negotiations | `0x9259FC` (PES 2017) | 16-byte slots, 280 bytes/team | corroborates the PC PES 2017 ML layout |

The team table base/stride and the negotiation table offset match the publicly documented PC
`ML00000000` layout, which is independent corroboration for this save being the same structure.

## Package description (`data.inf`) — verified, and the only career text

`data.inf` is real career metadata written by the dashboard:

```
0x00  128 B   package title    "Master League" / "Become a Legend"
then          plain text, lines separated by CR/LF *and/or* NUL

Master League          Become a Legend
  "<CLUB> / <LEAGUE>"    "<PLAYER>"
  "<D/M/YYYY>"           "<CLUB> / <LEAGUE>"
  "<LEAGUE>"             "<D/M/YYYY>"
```

Measured values:

| Save | Title | Club / player | League | Season date |
| --- | --- | --- | --- | --- |
| PES 2017 ML | Master League | ARSENAL FC | English League | 01/08/2016 |
| PES 2017 BAL | Become a Legend | S. AGÜERO (player), MAN BLUE (club) | English League | 1/8/2016 |
| PES 2018 ML | Master League | LONDON FC | English League | — |
| PES 2018 BAL | Become a Legend | player named in `data.inf` | — | — |

## What is NOT in the payload (measured)

A full printable-string census of both ML and BL payloads returns **only** team names and player
names. There is **no manager/coach name text** anywhere in the ML or BAL payloads:

- `WENGER`, `Manager`, `MANAGER`, `COACH`, `Player 1` → zero hits in ML17, BL17, ML18, BL18.
- The only "name-like" strings are teams (`ARSENAL FC`, `L. HAMBURG`) and players (`M. BOLDWIN`).

**Consequence:** a "Manager Name" field cannot be *derived* from these saves. In PES 2017/2018 the
manager shown in ML is the coach record from the game/EDIT data, and the user-facing manager label
comes from the console profile ("User 1"/"Data 1", stored in `SYSTEM00000000/data.bin` at `0x54`).
Writing a text field at a guessed offset would corrupt unrelated data, so this editor does not do
it. It is bound only through a controlled calibration (see below).

Financial values (transfer funds, salary/transfer budget) and Become a Legend training, focus
points, trust and skills live in numeric tables. They contain no text and cannot be identified
from a single save by structure alone — the same bytes occur thousands of times.

## Field specification and confidence

| Game | Mode | Field | Offset | Type | Endianness | Length | Range | Dependencies | Confidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 2017/2018 | ML | Team name | `team+0x04` | text | UTF-8, NUL | 46 | 45 usable bytes | none | **Verified** |
| 2017/2018 | ML | Team short name | `team+0x4A` | text | UTF-8, NUL, `0xFF` pad | 6 | 4 usable bytes | none | **Verified** |
| 2017/2018 | ML | Player name | `player+0x84` | text | UTF-8, NUL | 46 | 45 usable bytes | none | **Verified** |
| 2017/2018 | ML/BAL | Career club / player identity | `data.inf` | text | UTF-8 | — | — | package metadata | **Verified (read)** |
| any | BAL | Career player name | resolved from `data.inf` | text | UTF-8 | 46 | 45 | name must match a player record | Verified on synthetic saves; **not matched** on the two supplied BL saves |
| any | ML | Manager name | — | text | — | — | — | — | **Unverified** — no such text exists in the payload |
| any | ML | Transfer funds | — | u32 | LE (assumed) | 4 | 0…99 999 999 900 | — | **Unverified** — needs calibration |
| any | ML | Salary / transfer budget | — | u32 | LE (assumed) | 4 | 0…99 999 999 900 | sibling of transfer funds | **Unverified** — needs calibration |
| any | BAL | Nine training categories | — | 9 × u8 run | — | 9 | 0…6 (proposed) | adjacent categories | **Unverified** — needs calibration |
| any | BAL | Focus points | — | u32 | LE (assumed) | 4 | 0…99 999 | — | **Unverified** — needs calibration |
| any | BAL | Manager's trust | — | u8 | — | 1 | 0…100 (proposed) | — | **Unverified** — needs calibration |
| any | BAL | Skills / playing styles | — | bit mask | — | — | — | skill ID map | **Not implemented** — bit positions not established |

Proposed ranges (0–6 training, 0–100 trust) are treated as *proposals*: they are the bounds the
calibrated control enforces, and the observed before/after values are shown so the user can see
whether the real range matches.

## Controlled calibration (the only supported way to add a field)

`CareerCalibration` implements the required procedure:

1. Save a baseline in-game; import it.
2. Change **one** thing in the game and save again; import that save too.
3. The app diffs the two payloads, reports every changed region with its aligned type and the
   before/after value, and refuses pairs that are not the same game, mode and size.
4. Bind a region to a named role (manager name, transfer funds, training run, focus, trust…).
   The bound offset comes from the diff — never from a constant — and the profile is stored
   locally per game/mode.

A bound field is marked VERIFIED for that save family and survives a rebuild + re-read check.

### Samples needed to ship built-in (no-calibration) fields

To turn the unverified rows into built-in verified fields, two saves of the **same** career are
required per field, differing only in that field:

- PES 2017 ML: baseline + manager renamed (or funds changed by a known amount).
- PES 2018 ML: baseline + transfer budget changed, then + salary budget changed.
- PES 2017/2018 BAL: baseline + one training category, then focus points, then manager trust.

With those pairs the offsets become verified for everyone and can ship in the built-in profile
instead of requiring the user to calibrate.

## Safety properties (implemented and tested)

- Import never mutates the original buffer; a working copy is edited.
- Every export writes only bytes owned by an edited field; all other bytes are copied.
- The `0x30` opaque block is copied unchanged and checked after rebuild.
- Export re-imports the archive, re-reads every edited field and fails on any mismatch or any
  byte changed outside the edited ranges.
- An untouched career export is byte-identical.
- A backup of the untouched original is written before the first career edit.

## Master League Followers — what was established, and what is missing

Goal: locate the Master League club's follower count (distinct from club popularity, supporters
and stadium attendance) as its own numeric field.

### Evidence gathered

| Probe | PES 2017 ML | PES 2018 ML |
| --- | --- | --- |
| Text search for `follower` (ASCII + UTF-16, case-insensitive) | no hit | no hit |
| Text search for `popularity` / `attendance` / `supporters` | no hit | no hit |
| Per-team u32 scan inside the 0x520-byte team record (`+0x00 … +0x520`, 498 / 503 teams) | no table; candidate slots at `+0xF8 … +0x120` max out at 65535 (16-bit roster-like) | same shape, max 65535 |
| Long monotonic u32 runs anywhere in the payload (follower counts cluster) | none | none |
| Android port `libpes17.so` (recompiled title code) strings/symbols | stripped (`.dynsym` only), no follower/save symbols | stripped, no follower/save symbols |
| Supplied reference recomp repos (`pes2017-recomp`, `pes2018-recomp`) | runtime port (kernel/GPU/content), no save-layout code | same |

### Conclusion

The followers value **cannot be identified from one save per game**, and the two saves supplied
are different careers (PES 2017 `ARSENAL FC`, PES 2018 `LONDON FC`), so they cannot be diffed
against each other either. An offset written into the app without this evidence would be a guess,
so none is shipped.

### What would identify it (one change, both games independently)

1. In the game, note the current follower count for the ML club.
2. Back up saves (port *Back up saves*) → baseline archive.
3. Change **only** the follower count (play/advance until it moves), changing nothing else.
4. Back up again → changed archive.
5. Import both in the app → Calibration → baseline + changed → **Analyse pair** → bind the single
   aligned u32 that differs as **Followers**.

Repeat per game and per save family (new career, promoted club, different season); the role is
per-profile, so PES 2017 and PES 2018 never share a binding.

Until then the Followers section is present, honest and inert: it states that the field is not
established and disables writing.
