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

The `0x00` and `0x20` fields are one byte each, followed by three zero bytes in all eight
payloads, so the header is also consistent with one big-endian struct: u8 type, u32 BE header
size `0x50`, u32 BE size, u32 BE `10000`, u8 version at `0x20`. The byte values are the same
either way; this only matters for how the fields were produced.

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
inside the career block, not inside the 601-record staff table. For PES 2017 the career player
(`S. AGÜERO`) is a roster player: `AGUERO` occurs twice in the *inflated* payload
(see [Chunked zlib tail](#chunked-zlib-tail-where-the-roster-actually-lives)), which is where
the roster lives — not in the plaintext area.

The editor therefore shows the decoded name from the package description, reports the payload
offsets where that text occurs, and searches the player table for a matching record. Those
offsets are **reported, not written**: the field width and terminator of that block were not
established.

## Correction (2026-12-07): this table is club staff, not players

A second pass over the same payloads (`audit/audit_fixtures.py`, `audit/record_stats.py`)
established what the 632-byte records actually are.

```
club record +0x1FC   u32 BE   id of the staff entry belonging to this club
                              (FF FF FF F5 = no staff, FF FF FF FF = empty)
entry record +0x10   u32 BE   the entry's own id (0x32323232 is the SIGNATURE, not an id)
```

Measurements on the fixtures:

| | PES 2017 | PES 2018 |
| --- | --- | --- |
| clubs with a staff id | 497 / 498 | 502 / 503 |
| those ids resolving to an entry | **497** | **502** |
| named entries with unique ids | 534 of 535 | 509 of 510 |

The entries are the clubs' managers. Spot checks against the real game: index 8
`LIVERPOOL FC` → `J. KLOPP`, index 43/49 `FC BARCELONA` → `LUIS ENRIQUE`, index 100/111
`SL BENFICA` → `RUI VITÓRIA`.

Further evidence that this is not the playable player database: `MESSI`, `RONALDO`, `BUFFON`,
`NEUER`, `HAZARD` and `GRIEZMANN` occur **zero times in the plaintext area**. They do occur
inside the inflated chunk payload (`MESSI` 8× in 2017, 6× in 2018; `SUAREZ` 13× / 11×), which
is the roster this table is not.

Consequences for the editor:

- editing `entry+0x14` renames a club's manager/staff member (it still round-trips exactly);
- the old "player attributes" idea does not apply to this table: the fields inside a staff
  record are staff attributes, and no column in it could be tied to a named value;
- the old `TeamRecord.playerIds` roster (32 ids + 32 numbers) does not exist in this format and
  was replaced by the `+0x1FC` binding.

## Not established (and what evidence is needed)

> A second batch of saves supplied exactly the pairs listed below. Those pairs were diffed byte
> by byte; the outcome is recorded in
> [Paired-save binding results](#paired-save-binding-results-batch-2). Four fields were tested
> and **none could be bound**, so the table below is still the honest state.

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

## Chunked zlib tail: where the roster actually lives

Measured on all eight paired files (2017 and 2018, ML and BAL). After the plaintext record area
every save carries a run of **independent zlib streams**, each preceded by a 12-byte index entry:

| Save | first stream | streams | inflated payload |
| --- | --- | --- | --- |
| PES 2017 ML and BAL | `0xA43678` | 18 | 4,711,392 B |
| PES 2018 ML and BAL | `0xAD3FAC` | 18 | 4,711,392 B |

Seventeen streams inflate to 262,144 B each and the last to 254,944 B, so the payload is
**4,711,392 bytes** in every save of both games. Stream boundaries move between saves because
each chunk compresses to a different size (73 KB – 84 KB), so an offset inside a chunk is only
stable *after* inflation, and the walk to the next stream has to step over its 12-byte index
entry.

### The 12-byte chunk index (measured)

The 12 bytes that sit between two streams describe the stream that **follows** them, not the one
before. Every field is a big-endian `u32`, and all 18 entries were checked against the streams
themselves on five of the supplied payloads (2017 and 2018, ML and BAL):

| Record | Field 1 | Field 2 | Field 3 |
| --- | --- | --- | --- |
| 12 B immediately before stream *k* | inflated size of stream *k* (262,144, or 254,944 for the last) | compressed size of stream *k* — exactly the byte count the inflater consumes | running offset: `16 + Σ(compressed size + 12)` over streams 0…*k*; **0** in the entry before the last stream |
| 12 B immediately before that (i.e. 24 B before stream 0) | `0` | payload size, **4,711,392** | sum of the 18 compressed sizes (845,477 for 2017 save 1 ML) |

Read a save without trusting the index by inflating each stream and stepping by the bytes
actually consumed; the index is confirmation, not a required input.

`audit/decompress_chunks.py` writes the concatenated payload;
`audit/roster_decode.py` decodes it directly from a save, in memory, and verifies the result:

```
python3 audit/decompress_chunks.py fixtures/raw/pairs/p17/s1/saves/BL00000000/data.bin out.bin
python3 audit/roster_decode.py fixtures/raw/pairs/p17/s1/saves/BL00000000/data.bin --check
```

The payload is the **roster database**: a header, a fixed-stride array of player records, and a
trailing area that is mostly unused slots. It holds the player names in plain text (17,704
distinct ASCII strings in the 2017 BAL payload — `P. MERTESACKER`, `L. KOSCIELNY`, `A. RAMSEY`, …).

### Player record array (decoded, read-only)

| | Value |
| --- | --- |
| Records per payload | **9,408** (both games, ML and BAL) |
| Stride | 224 bytes |
| First record | `0x110` (2017), `0x10C` (2018) |
| Locator | 4-byte id repeated at `+0x00`/`+0x04`, then a NUL-padded name at `+0x08` |

Fields, relative to a record base, each reproduced by `roster_decode.py --check` on all eight
supplied saves:

| Offset | Size | Meaning | Status |
| --- | --- | --- | --- |
| `+0x00` | u32 BE | record id, repeated at `+0x04` | confirmed (9,408 unique) |
| `+0x08` | 46 B | name, UTF-8, NUL padded to the field end | confirmed |
| `+0x36` | 19 B | short name, UTF-8, NUL padded | confirmed (substring of the name for 8,938/9,408) |
| `+0x49` | 48 B | 12 × 4-byte entries, `ff ff` terminated | present, **meaning unresolved** |
| `+0x7A` | u16 BE | club id, `0xFFFF` = no club | confirmed as a grouping id |
| `+0x80` | date | u16 BE year, u8 month, u8 day | confirmed expiry (day always 31, month 1 or 8, years 2017–2022) |
| `+0xB0` | 48 B | per-record high-entropy block | present, **not decoded** |

Caveat on the club id: records are grouped club by club (Arsenal = `0x65` = 101 for 27
consecutive records, then 4071, …) and the value is stable inside a run, but the record's key
space is not the plaintext team table's key set, so the exact mapping to a team name is
**not** established.

### Where the attributes are not

The bytes that at first looked like stat columns are not per-player data. Measured on the 2017
BAL payload over all 9,408 records:

- the 48-byte block at `+0x49` takes only **200 distinct values** (the most common covers 528
  records, and 114 of 379 clubs share one value across their whole squad);
- **no** byte column and **no** 16-bit BE column has ≥40 distinct values confined to 1…99,
  which is the signature of a game attribute column;
- the only bytes unique to each record are the 48-byte block at `+0xB0` (6.24 bits/byte,
  9,408 distinct of 9,408), and nothing in the supplied saves is a known plaintext for it.

So **player attributes are not bound**, and no attribute editor is enabled. Reading or writing
them needs either a clean paired save that changes one attribute, or a decryption/known-plaintext
path for that trailing block. `roster_decode.py --attribute-audit` prints these numbers.

## Paired-save binding results (batch 2)

`Pes saves.zip` (MediaFire, later mirrored on Dropbox) — SHA-256
`7b49615a5066d7e8f23eb6bb292e139ff8b6ead99c3c84c21b113563feb3ef04`, 14,353,695 B, identical to
the MediaFire record — contains `Pes 2017/Save 1.zip`, `Save 2.zip` and the same two for 2018.
The stated edits are:

| Context | Field | before → after |
| --- | --- | --- |
| PES 2017 ML | Transfer budget | 32,550,980 → 31,113,430 |
| PES 2017 ML | Salary budget | 5,714,940 → 5,703,660 |
| PES 2017 BAL | Swerve | 84 → 85 |
| PES 2017 BAL | Focus points | 0 → 3 |
| PES 2018 ML | Salary budget | 15,547,700 → 15,917,860 |
| PES 2018 ML | Transfer budget | 40,886,160 → 40,725,930 |
| PES 2018 BAL | Swerve | 65 → 66 |
| PES 2018 BAL | Focus points | 0 → 3 |

Result: **none of these four fields could be bound.** What the measurements show:

- **ML budgets.** Neither value occurs anywhere in the save — plaintext area or inflated
  payload — under u16/u24/u32/u64 in either byte order at scale ×1…×10000 or ÷1…÷10000, nor as
  f32/f64. They are not stored as a plain number; they are derived from other data or encoded.
  No offset was invented to cover this.
- **BAL Swerve 2017.** Exactly one plaintext byte changes 84 → 85 (`0x9BA683`), and it sits at
  the end of a 47-sample curve whose tail reads `… 0x57 0x56 0x56 0x54 0x54`. That is a
  development-curve sample, not an attribute column, and no 84 → 85 exists in the inflated
  payload at all. It is therefore not evidence for the attribute offset.
- **BAL Swerve 2018.** 65 → 66 appears 39 times in the inflated payload and 8 times inside the
  compressed chunks; nothing in these pairs identifies which occurrence belongs to the edited
  player.
- **BAL Focus points.** 4,993 (2017) and 8,263 (2018) same-offset candidates change 0 → 3 in the
  save file; nothing in these pairs disambiguates them.

Cause of most of the noise: each pair was captured after playing, so 12,015 – 317,133 ranges
differ between the two saves. Diffing them also shows that one 632-byte staff record and one
520-byte team record were *inserted* between save 1 and save 2, which shifts every later offset.
A binding needs the edit made without advancing the career, and preferably with a larger delta
than ±1.

