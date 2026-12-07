# PES 2017 / 2018 Android native-port save format

Everything below was measured on the two real backups supplied for this work, by direct byte
inspection (`fixtures/raw/pes2017.zip`, `fixtures/raw/pes2018.zip`). No offset here is
guessed; each one is either reproduced on both games or explicitly marked unverified.

## What was obtained and inspected

| Reference | Result |
| --- | --- |
| `pes2017-saves-20261207-115748.zip` (MediaFire) | **downloaded**, SHA-256 `abd8744a…c51b9`, extracted, analysed |
| `pes2018-saves-20261207-120714.zip` (MediaFire) | **downloaded**, SHA-256 `e4aa74d0…656b`, extracted, analysed |
| `github.com/typhon-op/pes2017-recomp`, `dzakyraf/pes2017-recomp`, `tinysmall-bit/pes2018-recomp`, `sharifhidayatulloh/pes2018-recomp` | reachable; **not used** for the binary layout — the save payload is the authoritative evidence |
| `gofile.io` Android port APKs, XBOX 360 `default.xex` files (Dropbox, MediaFire) | **not downloaded** into this environment; they were not needed for the native-port payload |

The archive contents are identical in shape for both games:

```
saves/SYSTEM00000000/  {.xcontent, data.inf, data.png, data.bin}
saves/ML00000000/      {.xcontent, data.inf, data.png, data.bin}
saves/BL00000000/      {.xcontent, data.inf, data.png, data.bin}
saves/SYSTEM00000000.bak/   (PES 2017 only — a rotated copy)
```

`data.inf` = 0x80-byte title + 0x80-byte description (`"<club> / <league>\r\n<date>\r\n<league>"`).
`data.bin` is the plaintext payload written through `save0:` — **not** an encrypted PES payload
and **not** an STFS container.

## Header (`data.bin`)

```
0x00  u32 LE  save type           10 = Master League, 11 = Become a Legend, 16 = System
0x04  u32 BE  header size         0x00000050
0x08  u32 BE  declared size       fixed per save type (system: equals file size - 0x50)
0x0C  u32 BE  size tag            10000
0x20  u32 LE  version marker      25 = PES 2017 | 67, 80, 81 = PES 2018
0x30  32 B    opaque integrity block, never rewritten
0x50  …       first table
```

Version markers actually observed: PES 2017 ML/BL = 25, SYSTEM = 25. PES 2018 ML = 80,
BL = 81, SYSTEM = 67.

## Team table

```
base 0x50, stride 0x520 (1312)
+0x000  u32 BE key      (strictly ascending across the table)
+0x004  46 B   name      NUL terminated
+0x04A  6 B    short name (text, NUL, then 0xFF padding)
```

Record 1 is `00 00 00 65 | "ARSENAL FC" …` → key 0x65, name at 0x54, short `ARS` at 0x9A.

| | PES 2017 | PES 2018 |
| --- | --- | --- |
| Teams decoded | **498** | **503** |
| Table end | `0x9F890` | `0xA1230` |
| First / last name | `ARSENAL FC` … `THE OLD BOYS` | `ARSENAL FC` … `WORLD SELECTION` |

## Player record table

```
stride 632 (0x278)
+0x000  6 B   signature 32 32 32 32 02 02
+0x014  46 B  name field       (NUL padded to the end of the field)
+0x046  2 B   always FF FF
```

| | PES 2017 | PES 2018 |
| --- | --- | --- |
| Table base | `0xD08D0` | `0xC0890` |
| Records | **651** | **601** |
| Named records | 535 (ML) / 533 (BAL) | 510 (ML) / 508 (BAL) |
| Sample names | `N. GIVELET`, `J. ALCOCK`, `W. VODDEN` | `C. LAJARTE`, `F. CONQUEST`, `D. ALAGIC` |

The table is located **structurally**: the longest run of consecutive 632-byte records that
carry the signature and a NUL-padded, plausible name field. That is what fixes the previous
"0 players" result — the old detector required an equal id at record+0 and record+8, which
these records do not have.

### Why the previous build reported 0 players and 0 teams

Two independent causes:

1. The player table detector used a key pairing that no record in these payloads satisfies,
   so `players` was always empty and every player-dependent screen showed 0.
2. The player name field was read at `record+0x84`; the real field is `record+0x14`.

Team decoding did work in isolation, but the career screens were gated behind the empty
player model, so they displayed nothing usable.

## Master League manager record

The Master League backups carry **two extra named records at the end of the player table**,
holding the same user-entered text (`hassan` in both supplied saves):

| | PES 2017 ML | PES 2018 ML |
| --- | --- | --- |
| Record indices | 533, 534 | 508, 509 |
| Field | `record+0x14`, 46 bytes | `record+0x14`, 46 bytes |

The same two slots are **unnamed** in the Become a Legend backup of the same game, which is
the evidence that this pair is Master-League-only. Editing writes both records.

## Become a Legend

The created player is named in `data.inf` (`JMÉZLIO TAVARES / DIJON FCO` for PES 2018).
That exact text is also present in `data.bin` at `0x84FEDB` and `0x84FF02` (PES 2018 BL), i.e.
inside the career block, not inside the 601-record player table. For PES 2017 the career player
(`S. AGÜERO`) is a real roster player and appears nowhere in the payload — his data lives in the
base game files.

The editor therefore shows the decoded name from the package description, reports the payload
offsets where that text occurs, and searches the player table for a matching record. Those
offsets are **reported, not written**: the field width and terminator of that block were not
established.

## Not established (and what evidence is needed)

| Field | State | What would establish it |
| --- | --- | --- |
| PES 2017 main club balance | not verified | a baseline ML save + the same career after changing only the balance, diffed |
| PES 2018 Transfer Budget | not verified | same, changing only the transfer budget |
| PES 2018 Salary Budget | not verified | same, changing only the salary budget |
| Followers | not verified | paired saves changing only the follower count; if the number does not change, it is derived, not stored |
| Player attributes (shooting…stamina) | not verified | paired saves changing one attribute, or the base-game player database as a reference |
| BAL training / trust / focus / skills | not verified | paired saves per field |

The 632-byte record holds the name field, a 4-byte header and three repeating 30-byte blocks;
no column inside it could be tied to a named game value from a single sample, so no attribute
control is enabled.

## Editing guarantees enforced by code and tests

- The original bytes are never mutated; edits are applied to a copy.
- Only the verified name ranges are rewritten (`editedRanges()`); every other byte must be
  identical after export, which the tests assert byte by byte.
- The 32-byte integrity block at `0x30` is copied through untouched.
- Export is refused if re-importing the rebuilt package does not reproduce every edited field.
- Text is written as ISO-8859-1 so a fixed-width field never changes size.

