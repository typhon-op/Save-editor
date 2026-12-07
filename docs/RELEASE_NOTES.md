# TYphon Lhoucine — PES 2017/2018 Save Editor — v1.5.0

Android 7.0+ (API 24), landscape, offline, universal (no native code).

## v1.5.0 — save-engine audit (no new editors)

A correctness milestone. Nothing was added to the UI; what changed is what the engine knows.

### The table is club staff, not players

The 632-byte table was audited against the real backups and is the **club staff/management**
table:

- club record `+0x1FC` holds a u32 BE staff id, and it resolves into the table for **497 of
  498** clubs (PES 2017) and **502 of 503** (PES 2018) — every non-sentinel id resolves;
- the resolved entries are the real managers: index 8 `LIVERPOOL FC` → `J. KLOPP`, index 43/49
  `FC BARCELONA` → `LUIS ENRIQUE`, index 100/111 `SL BENFICA` → `RUI VITÓRIA`;
- no real player name (Messi, Ronaldo, Buffon, Neuer, Hazard, Griezmann) occurs anywhere in the
  four career payloads.

Editing those names is still real and still round-trips; the app was simply calling them
players. The engine, the import notes and the docs now call them staff.

### Fixes

- **Record id.** Every entry reported `0x32323232` (875 770 417) because the id was read from
  the record signature at `+0`. The id is the u32 BE at `+0x10`; it is now decoded, and the
  real ids are unique across named entries.
- **Table scan.** After a candidate run the scanner advanced a whole run, so a false signature
  match before the real table could hide the true start and report a wrong base and a short
  count. It now advances one byte.
- **Roster association.** `TeamRecord.playerIds` were read from a roster layout that does not
  exist in this format, so every club reported 0 associated entries. Replaced by the verified
  `+0x1FC` id binding.
- **Short tables.** A career payload whose staff table is missing or shorter than 500 records
  now says so in the import notes instead of passing as a complete save.

### Tests

`./gradlew :app:testDebugUnitTest` — **87 tests, 0 failures, 0 skipped**, including the new
`FixtureStructureTest` (13), which runs the full import → edit → export → re-import cycle for
each of the four contexts on the real archives.

### Still unsupported (unchanged, and now with a documented reason)

Attributes, Master League budgets, Followers and BAL development values have no verifiable byte
range in these files. No offset was invented for them. See [AUDIT.md](AUDIT.md).

---

# TYphon Lhoucine — PES 2017/2018 Save Editor — v1.2.1

Android 7.0+ (API 24), landscape, offline, universal (no native code).

## v1.2.1 — Master League Followers

### What was added

- **A Followers section on the Master League screen of both games**, sitting above the field
  list. It shows the club's follower count with the same engine as every other career field:
  original vs modified value, a bounded numeric control with +/−, presets, apply, undo,
  revert-field, revert-all, automatic backup before the first change, export with binary
  verification and a re-import readback.
- `ML_FOLLOWERS` is a first-class calibration role (Master League only, u32, 0 – 100 000 000),
  so a followers field can be bound per save family from the existing calibration workbench
  (Baseline + changed save → Analyse pair → Bind as Followers).
- **No built-in offset is shipped.** The supplied ML saves contain no per-team follower table:
  every aligned u32 inside the 0x520-byte team record was scanned and the per-team values top
  out at 65535 (roster-like 16-bit data), the payloads contain no text naming followers, and
  the two Android ports' `libpes17.so` are stripped and carry no follower/save-layout symbols.
  So until a followers field is bound for a save, the section says so explicitly and shows no
  number rather than a guess.

### Why it is not pre-bound

Followers is a single value in a 11–12 MB payload with no text anchor and no per-team table, so
it can only be pinpointed by a controlled comparison: save a baseline, change **only** the
followers in-game, save again, then bind the diff. `docs/SAVE_FORMAT.md` records the evidence and
what is still missing.

### Also in this release

- New `releaseUnsigned` Gradle variant: the release build with `signingConfig = null` for
  third-party re-signing. The normal `release` configuration is untouched.
- Tests: 52/52 JVM tests pass, including `CareerFollowersTest` (one round-trip test per game on
  the real backups) and the existing career, import and layout suites.

---

# TYphon Lhoucine — PES 2017/2018 Save Editor — v1.2.0

Android 7.0+ (API 24), landscape, offline, universal (no native code).

## What this release adds

The v1.1.0 release could import a career backup and rename teams and players, but the Master
League and Become a Legend screens held no real career data — the BAL screen said "Pick your
legend" and the ML club panel was empty. This release builds the career layer on top of the
verified format.

### Career workspace

- Both career modes open on the **actual package**: the Master League screen shows the career
  club, its league and the season date read from the package's `data.inf`; the Become a Legend
  screen shows the career player named there (`S. AGÜERO` in the supplied PES 2017 save,
  `MAN BLUE / English League`). No more empty panels.
- The screen now routes by career mode, so an ML package can never apply to BAL data or the
  reverse; switching packages rebuilds the career context.

### Field engine (safe by construction)

- Every editable field carries its byte offset, type, width, endianness, range, dependencies and
  a confidence level. Only bytes owned by an edited field are ever written.
- Text fields enforce the real byte width; numbers enforce min/max and refuse out-of-range input
  instead of silently clamping. Controls: numeric input, +/−, money presets, original vs modified
  comparison, progress bars for the nine training categories.
- **Experimental** fields stay locked until the user explicitly enables experimental editing.
- Undo, revert-field, revert-all, and an automatic backup of the untouched original before the
  first career modification.
- Export writes to a temporary payload, rebuilds the archive, re-imports it, re-reads every edited
  field and rejects the export if any byte outside the edited ranges moved. The opaque 32-byte
  block at `0x30` is preserved and checked.

### Controlled calibration (the honest path to manager/funds/training)

A single save cannot identify a numeric career field: the payload holds no manager-name text at
all, and money values occur thousands of times. So this release ships the mechanism the platform
requires — **controlled comparison**:

1. Import a baseline save.
2. Change one value in the game and save again; import that save too.
3. The app diffs the two payloads, lists every changed region with its aligned type and the
   before/after value, and rejects pairs from different games, modes or sizes.
4. Bind a region to a role: Manager name, Transfer funds, Salary budget, Training run, Focus
   points, Manager's trust, Career player name, Overall rating.

The bound offset comes from the diff, never from a constant, and is stored per game/mode. From
then on the field is a normal verified control with all the validation above. Roles exist for
PES 2017 and PES 2018, ML and BAL.

### What is deliberately not shipped as a fixed offset

- **Manager name** — the payloads contain no manager/coach text (verified by a full string
  census), so writing one at a guessed offset would corrupt neighbouring data.
- **Transfer funds, salary/transfer budget, nine training categories, focus points, manager's
  trust** — numeric tables, unidentifiable from one save.
- **Skills and playing styles** — the bit maps were not established, so no toggles were invented.

These become built-in fields as soon as a controlled pair is supplied; `docs/SAVE_FORMAT.md` lists
exactly which pairs are needed.

## Verified against the two supplied backups

| | PES 2017 | PES 2018 |
| --- | --- | --- |
| ML package description | ARSENAL FC / English League / 01/08/2016 | LONDON FC / English League |
| BAL package description | S. AGÜERO · MAN BLUE | player named in `data.inf` |
| Team table | 498 teams @ 0x50, stride 0x520 | 503 teams |
| Calibration on the real payload | PASS | PASS |
| Career export on the real payload | PASS — ≤ 4 bytes changed, integrity block intact | PASS |
| 49 JVM tests | all passing | all passing |

## Not verified

- No Android device or emulator was available: the app was compiled and the APKs inspected, but
  not launched; the SAF picker and the UI were not exercised interactively.
- No edited save was loaded back into the PES 2017/2018 port, so in-game acceptance is not
  claimed. The `0x30` integrity block is preserved unchanged, but its derivation is still unknown.

## Artifacts

| File | Size | SHA-256 |
| --- | --- | --- |
| `app-release.apk` (`com.typhon.peseditor`, signed) | 1 388 034 B | `760d69956c55575da003a3c8329ea9d62d16271df866ee9beff15343acc366bb` |
| `app-debug.apk` (`com.typhon.peseditor.debug`) | 8 680 831 B | `ca3ed2512d074e7c4d57239358839840bb1d48af2296894493dcb1db20737311` |

Downloads: release https://gofile.io/d/0xeqaYpv · debug https://gofile.io/d/Rq8kqCnM

Signature: self-signed, `CN=TYphon Lhoucine` (key committed as `app/keystore/typhon-release.jks`
so updates install over each other).

---

# TYphon Lhoucine — PES 2017/2018 Save Editor — v1.1.0

Android 7.0+ (API 24), landscape, offline, universal (no native code).

## The bug this release fixes

Importing a backup ZIP made by the **Android native ports' "Back up saves"** feature
always failed with:

> No PES save found inside the archive. This file is not a readable PES 2017/2018 save.
> The header could not be decrypted with either game key.

The cause was not the keys. The ports emulate the Xbox 360 content device as a plain
directory — `saves/<PACKAGE>/{.xcontent, data.inf, data.png, data.bin}` — so `data.bin`
is the raw guest save file, not an encrypted console payload. The old importer walked the
ZIP, handed each entry to the PES header decryptor and rejected every one of them.

## What now happens

- **Structural import.** A ZIP is detected by its own signature, entries are enumerated
  recursively (nested folders and nested ZIPs, depth ≤ 3, 4096 entries, 512 MB cap), and
  each candidate file is probed by structure. A ZIP is never handed to the save decryptor.
- **Native save parser.** `data.bin` is parsed from its 80-byte header: save type
  (`0x0A` Master League, `0x0B` Become a Legend, `0x10` system), declared size, version
  marker (25 → PES 2017; 67/80/81 → PES 2018), then the team table (base `0x50`, stride
  `0x520`) and the player name table (stride 632, located by record signature).
- **Career screen.** The detected game, source (Android native port), save type, package
  name, payload size and table details are shown, with every package in the backup listed
  and switchable. Team names, team short names and player names are editable; attribute
  and finance tables stay closed because they are not decoded.
- **Rebuild + verify.** Export rewrites only the edited name fields, rebuilds the ZIP with
  every other entry byte-identical, re-imports the result and compares every edited field
  before writing. The opaque 32-byte header block at `0x30` is preserved untouched.
- **Diagnostics.** Failures no longer collapse into one message: the error dialog offers a
  technical report listing every file found, its size, and why it was accepted or rejected
  (unsupported archive, empty archive, no save files, unsupported native format, wrong game
  version, corrupted save, undecryptable payload).
- **Existing features unchanged.** Xbox 360 STFS packages, `EDIT` payload editing with all
  21 000 players, backups, comparison and the whole UI still work exactly as before.

## Verified against the two supplied backups

| | PES 2017 backup | PES 2018 backup |
| --- | --- | --- |
| Packages found | 4 (ML, BAL, SYSTEM, rotated SYSTEM copy) | 3 (ML, BAL, SYSTEM) |
| Detected game / type | PES 2017 · Master League | PES 2018 · Master League |
| Teams parsed | 498 (`ARSENAL FC`, `LIVERPOOL FC`, …) | 503 |
| Player name records | 534 (`M. BOLDWIN`, …) | 509 |
| Edit round trip | PASS — 3 fields, ≤ 98 bytes changed, re-imported and compared | PASS |
| No-op export | Byte identical | Byte identical |

## Deliberately not included

- Native career attributes, skills, budgets, wages, contracts and career statistics — the
  tables are not decoded, so they are shown unavailable instead of guessed.
- RSA re-signing of Xbox 360 packages — impossible without the console keyvault.
- Any game file, club crest or player likeness.

## Artifacts

| File | Size | SHA-256 |
| --- | --- | --- |
| `TYphon-PES-Save-Editor-1.1.0-release.apk` (`com.typhon.peseditor`) | 1 356 834 B | `d7cef6900079af0b7aa630be9519b10cb8eeb4d33de77b7fd89d4610a9ab9424` |
| `TYphon-PES-Save-Editor-1.1.0-debug.apk` (`com.typhon.peseditor.debug`) | 8 647 190 B | `24ef4c28dd6cb7a974f7b142825f381ddc1b0341d8f93e8a2f327e243818bed2` |

Downloads: release https://gofile.io/d/vcmJlDtn · debug https://gofile.io/d/1OD3mc2A

Signature: self-signed, `CN=TYphon Lhoucine` (key committed as
`app/keystore/typhon-release.jks` so updates install over each other).

## Testing

35 JVM tests, 0 failures — the original 17 engine tests plus 18 new import tests, including
`RealBackupFixtureTest`, which runs the two real backups above. Details, and the explicit
list of what could not be tested (no Android device, no console, in-game acceptance of an
edited career save not observed), are in [VERIFICATION.md](VERIFICATION.md).

## Install

1. Allow installation from unknown sources for your file manager/browser.
2. Install the release APK (it upgrades v1.0.0 in place).
3. Import a backup ZIP from the port (Settings → Game files → Back up saves…) or an Xbox
   360 save.
4. Keep a backup: Save Manager / Career screen → **Backup original** before the first export.
