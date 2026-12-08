# Save-engine audit — 2026-12-07 (milestone 1.5.0)

Technical audit of the PES 2017 / PES 2018 native-port save engine, performed on the two real
backups supplied for this project. Every claim below is backed by a measurement on those files;
the scripts that produce the measurements are in `audit/`.

## 1. Material inspected

| Reference | Result |
| --- | --- |
| `pes2017-saves-20261207-115748.zip` (MediaFire) | **downloaded**, SHA-256 `abd8744ac98f154dec3e58ba61537c6c57cfa52fda7dfedee9c9e1e94fec51b9` |
| `pes2018-saves-20261207-120714.zip` (MediaFire) | **downloaded**, SHA-256 `e4aa74d04aedc67894ae723865db03b42075d9b988e1c94749eedd4eb1ee656b` |
| PES 2017 native-port APK (`gofile.io/d/09ESQZUs`) | **downloaded** 2026-12-08 — `PES2017-v0.2.4-tfix6-newengine-adrenotools-signed.apk`, 50,366,493 B, SHA-256 `82e4f49a41e512677f6a2980de675749d59b4f95a99234e996b86348ead1fa0d`; inspected, see §11 |
| PES 2018 native-port APK (`gofile.io/d/PoXDIC9G`) | **not downloaded** — the 2017 build answered every question asked of it |
| `Pes saves.zip` (MediaFire → Dropbox mirror) | **downloaded**, SHA-256 `7b49615a…feb3ef04`; paired saves, analysed in §10 |
| PES 2017 `default.xex` (Dropbox) | **not downloaded** — console executable, not the save payload |
| PES 2018 `default.xex` (MediaFire) | **not downloaded**, same reason |

Both archives are produced by the ports' own *Back up saves* feature and contain plain
directories, not STFS containers:

```
saves/SYSTEM00000000/{.xcontent,data.inf,data.png,data.bin}
saves/ML00000000/    {…}      PES 2017 only also has saves/SYSTEM00000000.bak/
saves/BL00000000/    {…}
```

File sizes: 2017 ML 11 607 529 B, 2017 BL 11 568 265 B, 2017 SYSTEM 342 664 B,
2018 ML 12 204 687 B, 2018 BL 12 168 908 B, 2018 SYSTEM 201 560 B.

## 2. Confirmed structure of `data.bin`

Measured with `audit/audit_fixtures.py` and `audit/record_stats.py`.

| Region | Layout | Evidence |
| --- | --- | --- |
| Header `0x00` | u32 LE save type `0x0A` ML / `0x0B` BAL / `0x10` SYSTEM | all six payloads |
| Header `0x04` | u32 BE `0x50` (header size) | all six |
| Header `0x08` | u32 BE declared size, e.g. `0xEC19EC` (2017), `0xF52320` (2018) | all six |
| Header `0x20` | u32 LE version marker `25` (2017), `80`/`81`/`67` (2018) | all six |
| `0x30` | 32 opaque bytes, different in every save | not a plain digest of any tested slice (§11) |
| `0x50` | club table, stride `0x520` | 498 (2017) / 503 (2018) names |
| club `+0x04` | 46-byte name | `ARSENAL FC` … `THE OLD BOYS` / `WORLD SELECTION` |
| club `+0x4A` | 6-byte short name (text, NUL, `0xFF` padding) | `ARS`, `LIV`, … |
| club `+0x1FC` | u32 BE **staff id** | see §3 |
| `0xD08D0` / `0xC0890` | 632-byte entry table | 651 (2017) / 601 (2018) entries |
| entry `+0x00` | signature `32 32 32 32 02 02` | every entry |
| entry `+0x10` | u32 BE **entry id** | see §3 |
| entry `+0x14` | 46-byte name | 535 (2017 ML) / 510 (2018 ML) named |
| entry `+0x46` | `FF FF` | every entry |

The documented counts are confirmed exactly: **498 / 503 clubs**, **651 / 601 entries**,
**535 / 510 named** (ML), **533 / 508 named** (BAL). The earlier claim that the table base or
the record count was wrong was itself wrong — it came from a scanner that jumped over the true
table start (see D-3).

## 3. The decisive finding: this table is club staff, not players

The 632-byte entries are **club staff / management records**, not the playable player
database. Three independent pieces of evidence:

1. **Structural binding.** Club record `+0x1FC` holds a u32 BE id. In PES 2017 **497 of 498**
   clubs carry a non-sentinel value and **all 497 resolve** to an entry whose `+0x10` id is
   exactly that value (PES 2018: **502 of 503**, all 502 resolve). Clubs without staff store
   `FF FF FF F5`.
2. **Identity against the real game.**
   - index 8 `LIVERPOOL FC` → `J. KLOPP` (Liverpool manager 2015-2024)
   - index 43/49 `FC BARCELONA` → `LUIS ENRIQUE` (Barcelona manager 2014-2017)
   - index 100/111 `SL BENFICA` → `RUI VITÓRIA` (Benfica manager 2015-2019)
3. **Absence of real players.** The names Messi, Ronaldo, Buffon, Neuer, Hazard and Griezmann
   occur **nowhere** in any of the four career payloads. Real player data lives in the base
   game, not in the career save.

Consequence: the previous build labelled this table "Master League player database" and
described the rows as players. That label is wrong. The entries that the app edits are staff
names (club managers plus additional staff), and the "player attributes" shown for them would
be staff fields, not football attributes.

## 4. Confirmed defects

| Id | Defect | Root cause | State |
| --- | --- | --- | --- |
| D-1 | Every entry reported the same id `0x32323232` (decimal 875 770 417) | the id was read from `record+0`, which is the 6-byte record signature `32 32 32 32 02 02`; the real id is the u32 BE at `record+0x10` | **fixed** |
| D-2 | The 632-byte table was presented as a player database | the table was never semantically identified; only its names were decoded | **fixed in the model and documentation**; the UI still uses the word "player" in places (see §8) |
| D-3 | The table scan could report a wrong base and a smaller count | after a candidate run it advanced by `count * stride`, so a false signature match before the real table made the scan jump over the true table start | **fixed** (advance one byte) |
| D-4 | Player/team association was not decoded at all | `TeamRecord.playerIds` were parsed from a roster layout that does not exist in this format, so every club reported 0 players | **replaced** with the verified `club+0x1FC` → entry id binding |
| D-5 | Master League finances, Followers, attributes and BAL training are displayed as rows | they are placeholders with `NOT VERIFIED` status and no byte range | **unchanged, still unsupported** (see §6) |
| D-6 | BAL created player is decoded only as text from `data.inf` | the career block stores the name (`JMÉZLIO TAVARES` at `0x84FEDB` and `0x84FF02` in the 2018 BAL payload) but no field of that block could be tied to a named game value | **unchanged, still unsupported** |

Nothing was removed: the name editors, the export/verify pipeline, undo, the four slots and the
detection router all keep working.

## 5. What the save does NOT contain (measured)

| Question | Measurement | Conclusion |
| --- | --- | --- |
| Real player database | 0 occurrences in the plaintext area of 4 payloads; present in the inflated chunk payload (`MESSI` 8× in 2017, 6× in 2018) | the roster is in the compressed tail, not in the plaintext tables (see §10) |
| Player attributes for a named player | the 651/601 entries are staff; 204 of 632 bytes are constant across all entries and no column can be tied to a known value | **cannot be decoded from these files** |
| ML budget / Followers | a single sample per save type; no paired baseline/changed save exists | **cannot be decoded** (a paired save is required) |
| BAL player attributes | name located in the career block; surrounding 0x278-byte records contain repeating 33-byte blocks whose fields cannot be named | **cannot be decoded** |
| Checksum / integrity at `0x30` | 32 bytes, different per save; not SHA-256 of the whole file, the body, or the header | derivation **unknown**; preserved byte-for-byte on export (never rewritten) |

The only honest way to close those gaps is a **paired save**: save a baseline, change exactly
one value in the game, save again, and diff. The engine already implements that workflow
(`CareerCalibration`), which binds an offset only when the diff proves it, and rejects pairs of
different type/game/size.

## 6. Feature status after this milestone

Status vocabulary required by the milestone: PASS / PARTIAL / UNSUPPORTED / FAILED / NOT TESTED.

| Context | Field group | Status | Basis |
| --- | --- | --- | --- |
| PES 2017 ML | club name, short name | **PASS** | real fixture, export → re-import, byte-exact |
| PES 2017 ML | staff/manager name (632-byte table) | **PASS** | real fixture, export → re-import, only that field's bytes change |
| PES 2017 ML | ML manager pair (`hassan`) | **PASS** | real fixture, both records written |
| PES 2017 ML | staff ↔ club association | **PASS** | 497/497 ids resolve; Klopp/Enrique/Vitória spot checks |
| PES 2017 ML | budget, Followers, attributes | **UNSUPPORTED** | no byte range can be established from one sample |
| PES 2017 BAL | club name, staff name | **PASS** | real fixture, export → re-import |
| PES 2017 BAL | created player `S. AGÜERO` data | **UNSUPPORTED** | his record is inside the uninflated zlib tail; no attribute column is bound (§10) |
| PES 2017 BAL | training, trust, focus | **UNSUPPORTED** | no verified field |
| PES 2018 ML | club name, short name, staff name | **PASS** | real fixture, export → re-import |
| PES 2018 ML | Transfer/Salary budget, Followers | **UNSUPPORTED** | no byte range; structures are not assumed identical to 2017 |
| PES 2018 BAL | club name, staff name | **PASS** | real fixture, export → re-import |
| PES 2018 BAL | created player `JMÉZLIO TAVARES` attributes | **UNSUPPORTED** | name located, fields not decodable |
| All | detected from payload, not filename | **PASS** | version marker + type byte + declared size |
| All | unknown bytes preserved on export | **PASS** | byte-level diff outside edited ranges |
| All | in-game acceptance of an edited save | **NOT TESTED** | no device/port available here; `0x30` derivation unknown |
| All | APK launched on a device | **NOT TESTED** | no emulator/device in this environment |

## 7. Fixes implemented in 1.5.0

- `NativeFormat.PLAYER_ID = 0x10` and `TEAM_STAFF = 0x1FC` constants with the evidence in the
  source comments; `NativePlayer.id` now reads the stored id.
- `NativeTeam.staffId` + `hasStaff`; `NativeSave.staffFor(team)`, `staffForTeamIndex(index)`,
  `clubOf(entry)` resolve the association from the stored id.
- `findPlayerTable` advances one byte per step, so a false signature match can no longer hide
  the real table start.
- Version 1.5.0 (versionCode 7).
- New `FixtureStructureTest` regression suite (see §9).
- Analysis scripts committed under `audit/` so every measurement above can be reproduced with
  `python3 audit/audit_fixtures.py` and `python3 audit/record_stats.py`.

## 8. Known, still-open items

- The UI text still says "Player database" / "player records" for the staff table. Renaming
  every screen label was deliberately left out of this engine milestone (it changes no binary
  behaviour) and is the next cosmetic-but-honest fix.
- BAL and ML attribute editors remain unbound; they show `NOT VERIFIED` and cannot write.
- The `0x30` integrity block is copied through untouched. If the game validates it, an edited
  save may be rejected in-game; that cannot be determined without the port running.

## 9. Results

- Unit tests: **87 / 87 pass, 0 failures, 0 skipped** (both real archives present, so no
  fixture test skipped). New suite `FixtureStructureTest` (13 tests), including the full
  import → edit → export → re-import cycle for all four contexts.
- APKs: debug 8 795 859 B, releaseUnsigned 1 389 678 B, release 1 397 846 B — all
  `versionCode 7`, `versionName 1.5.0`. Copies in `artifacts/`.
- Not verified: launching the APK on a device, and loading an edited save in the game. No
  device or emulator exists in this environment.

See [VERIFICATION.md](VERIFICATION.md) for the executed test and build output.

## 10. Paired-save binding attempt (batch 2)

A second archive (`Pes saves.zip`, SHA-256
`7b49615a5066d7e8f23eb6bb292e139ff8b6ead99c3c84c21b113563feb3ef04`) supplied two saves per
game and mode, with the exact before/after values for four fields. It was obtained from Dropbox
after the MediaFire copy reported `ready: no`; the checksums match, so both links serve the same
file.

Tools written for the attempt, all under `audit/`:

| Tool | Purpose |
| --- | --- |
| `bind_pairs.py` | same-offset binding over u8…u64 (LE/BE), u24, f32/f64 and ×1…×10000 scales |
| `pair_probe.py` | context-anchored binding with a plaintext (entropy) filter |
| `pair_align.py` | block-level alignment, for saves that drifted |
| `hash_join.py` | two-sided hash join on the leading context, so a shifted field is still found |
| `decompress_chunks.py` | walks the 18-stream zlib tail and writes the inflated 4,711,392-byte payload |
| `roster_decode.py` | read-only decode of that payload: record locator, verified field map, `--check` suite |

Findings:

1. **The roster is compressed.** Every save ends in 18 independent zlib streams (17 × 262,144 B
plus a final 254,944 B, 4,711,392 B total); the inflated payload contains 17,704 player names in
plain text. Attributes therefore live in the payload, not in the plaintext record area. This is
a format fact, recorded in
[SAVE_FORMAT.md](SAVE_FORMAT.md#chunked-zlib-tail-where-the-roster-actually-lives); it does not
by itself expose an attribute offset.

   The payload was then decoded read-only (`audit/roster_decode.py`): 9,408 records of 224 bytes
   with the id, name, short name, club id and contract expiry confirmed on all eight saves. The
   attribute question is answered negatively for this array — its 48-byte block at `+0x49` takes
   only ~200 distinct values over 9,408 records and no column is confined to 1…99, so it is not a
   per-player stat table; the only per-player bytes are a high-entropy 48-byte block with no
   known plaintext. **Attributes remain UNBOUND** (details in
   [SAVE_FORMAT.md](SAVE_FORMAT.md#where-the-attributes-are-not)).
2. **Neither ML budget is stored as a number.** Both values are absent from the plaintext area and
from the inflated payload under every encoding and scale tried. They are derived or encoded.
3. **Swerve 2017** has exactly one plaintext 84 → 85 (`0x9BA683`), which is the last sample of a
deviation curve, not an attribute column, and has no counterpart in the inflated payload.
4. **Swerve 2018** and **Focus points** remain ambiguous (39 and thousands of candidates
respectively).

Conclusion: the paired saves did **not** bind these fields, and nothing was wired into the
engine on the strength of them. The attribute/budget/BAL editors stay `UNSUPPORTED`. The pairs
were captured after playing, so the noise floor (12,015–317,133 differing ranges per pair, plus
an inserted 632-byte staff record and 520-byte team record) is far above what a ±1 attribute
change can be separated from.

## 11. Inside the PES 2017 port APK (2026-12-08)

`PES2017-v0.2.4-tfix6-newengine-adrenotools-signed.apk`, 50,366,493 B, SHA-256
`82e4f49a41e512677f6a2980de675749d59b4f95a99234e996b86348ead1fa0d`, signed, `com.pes2017.recomp`
versionCode 61, versionName V0.2.4, minSdk 26, targetSdk 35. It was fetched to answer three
questions about the save writer.

| Part | Size | What it is |
| --- | --- | --- |
| `lib/arm64-v8a/libpes17.so` | 139,434,888 B | the game, recompiled Xbox 360 code: ELF64 AArch64, **no** `.debug_*` sections, 725,830 dynamic symbols of which 361,369 are `sub_XXXXXXXX` with no source name |
| `lib/arm64-v8a/libhook_impl.so` | 38,760 B | loader hooks (`hook_fopen`, `hook_android_dlopen_ext`, …) |
| `lib/arm64-v8a/libfile_redirect_hook.so` | 4,032 B | 6 symbols, exports a `fopen` hook |
| `classes.dex` | 1,199,280 B | Kotlin app: launcher, game-file install, save backup/restore |
| `assets/` | | `shader_cache.bin` only — no game data packs, no roster data |

The host layer (`kernel::MountDevice`, `kernel::ListContent`, `kernel::SaveRoot`, plus imports of
`NtCreateFile`/`NtWriteFile`/`XamContentCreateEx`) only emulates the console's file and handle
APIs; it holds no serializer. `data.bin` is written by the recompiled game code, which ships
without names, without DWARF and without zlib symbols of its own.

### The `0x30` block

- It is the **last 32 bytes of the 80-byte header** — `0x04` declares the header size as `0x50` —
  so the header ends exactly where the club table begins.
- All sixteen `data.bin` files on disk (eight saves plus the `.bak` copies) carry a different
  block.
- **Not a plain digest.** md5, sha1, sha256, blake2s and blake2b-256 were tried over 35 candidate
  slices (header alone, header with the block zeroed, `0x50`→first stream, inflated payload,
  whole file, records+payload in both orders, payload halves) with no match, and it is not two
  concatenated digests.
- The `.bak`/live pairs cannot separate a hash from a nonce: BL save 2 and its `.bak` differ in
  exactly 33 bytes — the 32-byte block plus one payload byte at `0x80AE53` — and a single changed
  input byte avalanches any hash anyway.
- **Derivation UNKNOWN**, so it stays copied through on export.

### Roster attribute names

The APK holds no roster attribute labels. `libpes17.so` has zero occurrences of
attack/defence/stamina/dribble/swerve/keeper as text (its only matches are
`XAudioGetDuckerAttackTime`), and the Kotlin strings that do match are the port's own controller
UI: the mentality pads (`"label": "ATTACK"`, `mentality_atk`), extra buttons ("Attack 1/2",
"Defense 1/2"), the skill wheel ("SPRINT DRIBBLE") and stick settings ("Soft Dribble", "Tight
Dribble"). PES's attribute names live in the game's data packs, which are not in the APK, so the
port APK cannot name the columns of the roster record.

### Hunting the save writer inside `libpes17.so`

The recompiled game keeps its PPC addresses as symbol names (`sub_832D18F0` is guest function
`0x832D18F0`), so direct call sites can be attributed to a guest function even without source
names. `audit/callgraph.py` does that (`owner`, `callers`, `disasm` modes). What it established
(2026-12-08):

| Guest function | Size | What it is |
| --- | --- | --- |
| `sub_832D18F0` | 212 B | the **only** wrapper that calls `__imp__XamContentCreateEx`; sole caller is `sub_832D1A28` |
| `sub_832D1A28` | 164 B | content-open wrapper: sets the guest state word, marshals args, returns the handle |
| `sub_832D1AB0` | 572 B | write helper — two `NtWriteFile` calls, reached from 16 sites in 13 functions |
| `sub_832D6C70` | 2,720 B | `NtCreateFile` + `NtWriteFile` in one function (create-then-write) |

Six call sites, in five functions, call the content-open wrapper (`sub_82EDD710`,
`sub_824FBA90` twice, `sub_83079F60`, `sub_8310AD18`, `sub_8310B2D8`); sixteen call sites, in
thirteen functions, call the write helper. None of them carries a name, a string, or a
recognisable serializer shape, and the searches below found no handle on the one that lays out
the `0x50` header and the chunk index:

- the chunk size `262144` is materialised by a `MOVZ` in 88 places, but **none** of them is
  inside any save function traced above, so the writer does not carry the chunk size as a code
  constant — it is loaded from memory or derived from the payload length;
- the zlib header byte pair actually used (`78 DA`) appears in **no** `MOVZ` at all; the five
  `789C` immediates sit in four guest functions (`sub_831D785C`, `sub_831D787C`, `sub_83277870`,
  `sub_835F7878`), none of which is among the save call sites;
- the sizes are not usable as addressable literals either: `4711392` (`0x47E000`) occurs once in
  `.rodata`, at an unaligned offset inside a larger blob, and `0x40000` is too common to
  discriminate (52 aligned `u32` occurrences).

So the writer is one of those sixteen call sites and cannot yet be named. What the `0x30` block
is has therefore **not** been established; the export path keeps copying it byte-for-byte. The
thirteen callers were then disassembled one at a time (next subsection); none of them lays out
the `0x50` header.

Two further measured negatives narrow it down without settling it:

- the 32 bytes occur **exactly once** in each file, so they are not a copy of another field of
  the same save (checked all 16 `data.bin` files);
- all sixteen differ from each other, including ML and SYSTEM written in the same session, so the
  block is per-save rather than a console, device or user identifier — it is either derived from
  the save's content or a fresh nonce per write.

### The thirteen write-helper callers, disassembled and ranked (2026-12-08)

All sixteen call sites of `sub_832D1AB0`, in thirteen guest functions, were disassembled with
capstone (`audit/header_writers.py` dumps every body; `audit/const_scan.py` scans the whole
`.text` for header constants). Sizes and instruction counts are the symbol's own `st_size`.

What all sixteen sites do, verified instruction by instruction:

- each stages the length as **`[ctx+0x10] + 0x50`** before `bl 0x5205818` — the canonical form is
  `ldr x9,[x19,#0x10]; add x8,x9,#0x50; stp x8,xzr,[x19,#0x30]` plus `mov x0,x19; mov x1,x20`;
- after the call the same function reads its **result back at `buf[[ctx+0x10]+0x50]`**
  (`add w8,w8,#0x50; ldr w8,[x20,w8,uxtw]; rev w8,w8`), branching on the sign bit;
- so `0x50` there is a fixed slot in the guest serialiser frame — the helper's return word — not
  the header size being written.

What the helper itself does (`sub_832D1AB0`, 572 B): `sub w9,w8,#0x80` reserves `0x80` bytes at
`[ctx+0x10]`, `rev w8` + `str w8,[x20,w9]` writes a big-endian length at `buf[cursor-0x80]`, the word
`0x03010000` is stored at the old cursor (`str w13,[x20,w8,uxtw]`), and the payload goes out
through `__imp__NtWriteFile` at `0x52058ec`. Its zero-payload branch
(`0x5205940`–`0x5205958`) advances by `0x50` instead of `0x80`.

| Guest function | Size | Insns | Sites | `rev*` | `add #0x50` | Direct callers |
| --- | --- | --- | --- | --- | --- | --- |
| `sub_824100E8` | 4,936 B | 1,234 | 1 | 95 | 2 | `sub_824109B8` |
| `sub_8240FCD8` | 2,668 B | 667 | 2 | 55 | 3 | `sub_8240A878`, `sub_8240B060`, `sub_8240F968`, `sub_824109B8` |
| `sub_8240F968` | 1,884 B | 471 | 1 | 19 | 4 | `sub_824109B8` |
| `sub_83AE4588` | 1,544 B | 386 | 2 | 38 | **0** | 26 sites (`sub_83AE48A0`, `sub_83AE5208`, …) |
| `sub_831DBC10` | 1,252 B | 313 | 2 | 12 | 4 | `sub_831DBE50`, `sub_831DBE58`, `sub_831E8A30` |
| `sub_824FB6B0` | 1,092 B | 273 | 1 | 16 | 6 | `sub_824FBA90` (4 sites) |
| `sub_83079D78` | 540 B | 135 | 1 | 2 | 2 | `sub_8307C388` (3 sites) |
| `sub_831F95C8` | 536 B | 134 | 1 | 10 | 2 | **none** — indirect only |
| `sub_8352D450` | 536 B | 134 | 1 | 7 | 3 | `sub_8352D7A8` |
| `sub_832B5C10` | 376 B | 94 | 1 | 5 | 2 | **none** — indirect only |
| `sub_83AE47A8` | 368 B | 92 | 1 | 13 | 2 | `sub_83AE4EA0`, `sub_83AE6BA0` |
| `sub_832B5B98` | 268 B | 67 | 1 | 5 | 2 | **none** — indirect only |
| `sub_82EDCC98` | 240 B | 60 | 1 | 7 | 1 | `sub_82E83B48`, `sub_82E854F8` |

Ranking for "lays out the `0x50` header", from the measurements only — **not** a name:

1. **`sub_824FB6B0`** — the only one reached from the file-creating function,
   `sub_824FBA90`, which is also the only open-caller that stages a save type and a
   `0x50`/`0x58` block (below); called from it four times.
2. **`sub_8240F968`, `sub_8240FCD8`, `sub_824100E8`** — a cluster: `sub_824109B8` calls all three
   (`+0xa4`, `+0xcc`, `+0x178`), so one function assembles those three record types.
3. **`sub_831DBC10`, `sub_831F95C8`, `sub_832B5B98`, `sub_832B5C10`** — serialiser-shaped, but
   `sub_831F95C8`/`sub_832B5B98`/`sub_832B5C10` have no direct `bl` callers at all: they are
   entered through the guest dispatch tables (`ldr w8,[ctx+0xe8]` … `blr x8`).
4. **`sub_82EDCC98`, `sub_83079D78`, `sub_8352D450`, `sub_83AE47A8`** — small single-record
   writers with one or three callers each.
5. **`sub_83AE4588`** last: it never forms the `+0x50` frame (zero `add #0x50`) and has 26
   callers, i.e. it is the generic one, not a save-file header writer.

Three measured negatives keep this from becoming a name:

- the header field `0x0C` is big-endian `10000` in all six payloads, but `MOVZ 0x2710` occurs at
  113 sites in `.text` and **not one** is inside any of the thirteen callers, nor inside the five
  open-callers, nor inside `sub_832D1A28`/`sub_832D1A68`/`sub_832D19A8`;
- no function among the thirteen stores to a fixed record offset of `+4`, `+8` or `+0x0C` — the
  `0x04` (`0x50`) and `0x08` (declared size) header fields are therefore not written as struct
  fields in any of them (grep over the dumped bodies);
- the save types `0x0A`/`0x0B` are materialised in none of the thirteen; the only type-like
  immediate is `mov w9,#0x10` in `sub_824100E8+0x3c`, and nothing there shows it is a save type.

One level up, `sub_824FBA90` (4,640 B, 59 `rev*`, and a caller of `sub_824FB6B0`) is the closest
thing to a header writer found so far: it stages the type with `mov w9,#0xa; str x9,[ctx+0xf0]`
(`0x4ad6cec`, repeated at `0x4ad6f40`), reserves the block with
`mov w8,#0x50; mov w9,#0x58; csel x8,x9,x8,eq; add x8,x10,x8; str x8,[x19]`
(`0x4ad6db0`–`0x4ad6dd8`), and calls `sub_832D1A28` (content-open) twice and
`sub_824FB6B0` four times. It still carries no `10000`, so the header is **not** fully traced and
`sub_824FBA90` is a candidate, not a finding. The `0x30` block stays unresolved and the export
path keeps copying it byte-for-byte.

### Tracing the `0x0C` = 10000 field upward from `sub_824FBA90` (2026-12-08)

The upward trace and the constant search below were run with `audit/callgraph.py` and raw
instruction decoding; every claim is a direct reading of `libpes17.so`, not an inference from
the save format.

**The upward call chain stops after one level.** `callgraph.py callers` reports exactly four
direct `bl` callers of `sub_824FBA90`: `sub_824FC208` (`+0x60`), `sub_824FC250` (`+0x68`),
`sub_824FC550` (`+0x140`) and `sub_824FC6A0` (`+0x134`). A second `callers` run returns **zero**
direct call sites for those four, and their bodies show why: they are ordinary functions whose
prologues save `x29/x30`, but nothing `bl`s them. They are reached through the guest dispatch
path (function pointers / continuation addresses staged in the context, e.g. `stp x9,x8,[x0,#0xf8]`
where `x8` is the in-function continuation address). The static trace upward cannot go past them.

**None of the traced bodies writes a header field.** The body dumps of `sub_824FBA90`, the four
wrappers and `sub_824FB6B0` contain no store to `+4`, `+8`, `+0x0C` or `+0x30` against the save
buffer; the only small-offset stores are into the guest register file `[x19+…]`. The save-buffer
writes all use `[x20, wN]` with `wN = [ctx+0x10] + 0x50|0x90|0x134|0x138|0x140|0x14c`.

**No code in `.text` builds 10000 outside the 113 `MOVZ` sites.** To rule out other encodings:

| Encoding that could produce `0x2710` | Sites in `.text` | Result |
| --- | --- | --- |
| `MOVZ` imm16 = `0x2710` (any `hw`) | 113 | none in the save chain (listed below) |
| `LDR` literal reading a word = `0x2710` | **0** | — |
| `ORR`/`AND`/`EOR`/`ANDS` bitmask immediate = `0x2710` | **0** | the value is not a valid AArch64 bitmask |
| `ADD`/`SUB` immediate | **0** | `0x2710` is not `imm12` or `imm12<<12` |
| `MOVN` | **0** | cannot yield `0x2710` (16-bit shift) |

The 113 sites are spread over 83 functions; **not one is** `sub_824FBA90`,
`sub_824FB6B0`, any of the four wrappers, `sub_832D1A28`, `sub_832D1A68`, `sub_832D18F0`,
`sub_832D1AB0`, `sub_832D1BD8` or `sub_832D1DD0`, and none is a native content function either
(`__imp__XamContentCreateEx`, `kernel::WriteFileAtomically`, `__imp__NtWriteFile`,
`kernel::ListContent`). The two `0x2710` sites closest to the save code do not store a header:

- `sub_832CF830` `+0x204` — `mov w8,#0x2710; b …` inside a run of `mov w8,#0x…` size returns
  (`0x2a30`, `0x3520`, `0x3840`, …), i.e. a case value in a size selector;
- `sub_832D0270` `+0x83c` — `mov w9,#0x2710; cmp w8,w9; b.eq …`, followed by
  `mov w9,#0x28a0; cmp w8,w9`, i.e. a comparison of the caller's value against a table of
  selectors, not a store.

**The files show that `0x0C` is a fixed descriptor field, not a per-save result.** Measured on all
eight `data.bin` payloads: `0x0C` = `00 00 27 10` in every one. Comparing the paired saves of the
same slot (`s1` vs `s2`, PES 2017 and 2018, ML/BL/SYSTEM — six pairs) shows **only bytes
`0x30..0x4F` differ**; `0x00..0x2F` are identical, including the `0x08` size word. So the save
routine rewrites the 32-byte block and leaves the rest of the header as it already was. The header
is also consistent with a single big-endian struct: `0x00` is one byte (`0x0A`/`0x0B`/`0x10`) and
`0x20` is one byte (25 / 80 / 81 / 67), each followed by three zero bytes, so no mixed endianness
is involved.

**There is no `0x50`-byte header template in the library.** A whole-file regex search for
`[0a|0b|10] 00 00 00 | 00 00 00 50 | ?? ?? ?? ?? | 00 00 27 10` (wildcard size field) returns
**0 hits**, and the type-agnostic form also returns 0. So the header is neither built as an
immediate nor stored as a static blob in `libpes17.so`.

**Result: the source of `10000` is not in this library, and no function can be named.** The value
is not materialised, stored or compared by any function in the traced chain, and it is not a
static template in the library. The remaining candidates are guest data that the library does not
contain — the game's own data image (loaded from `default.xex`, which was never obtained for this
workspace) or a header copied from an existing save. Neither can be checked from the material
here, so this stays **NOT TESTED**, and `sub_824FBA90` remains a candidate for the `0x50` block,
not the confirmed header writer.

For completeness, the write path itself is confirmed: `sub_832D1AB0` calls the native thunk
`__imp__NtWriteFile` at `0x52058ec`, and the port's content container is native
(`__imp__XamContentCreateEx` reads the `0x134`-byte `.xcontent` struct with the string at
`0x2b71792`; `kernel::WriteFileAtomically` is the atomic file writer). Those functions hold no
`MOVZ 0x2710` site either.

### How the file was obtained (for repeats)

Gofile's API refuses folder listing for guest accounts (`{"status":"error-notPremium"}`; the
legacy `getContent` endpoint answers `error-notFound`). The public page still renders the file
list in a browser, and its download URL
(`cold-na-phx-4.gofile.io/download/web/<file id>/<name>`) is only served to a session holding
that browser's guest `accountToken` cookie — without it the request redirects back to the HTML
page.
