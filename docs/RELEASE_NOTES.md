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
