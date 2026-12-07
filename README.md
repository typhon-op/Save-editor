# TYphon Lhoucine — PES 2017 / 2018 Save Editor

A native Android save editor for **PES 2017** and **PES 2018** on **Xbox 360 (Europe)**.
Pure Kotlin + Jetpack Compose, landscape-only, fully offline, no accounts, no permissions,
no native libraries (so it runs on any ARMv8.0-A device — nothing requires ARMv8.2/LSE).

![TYphon icon](docs/icon-512.png)

```
Package        com.typhon.peseditor
Version        1.2.1 (versionCode 4)
Min Android    7.0 / API 24
Target         API 34
Architecture   Universal, no NDK, no lib/ directory in the APK
Orientation    Landscape (sensorLandscape) with a rotation gate
Network        None — the app never opens a socket
```

## What it actually does

| Area | Status |
| --- | --- |
| Decrypt PES 2017 / PES 2018 `EDIT` payloads | Verified — byte-exact round trip |
| Detect the game from the payload itself | Verified — structural score, ≥ 80 % confidence on fixtures |
| Read all 21 000 player records (188-byte stride, bit-packed) | Verified against a C reference decoder |
| Edit 23 attributes, age, height, weight, form, weak foot, injury resistance | Verified |
| Edit registered position, 13 playable roles, 18 playing styles | Verified |
| Toggle 27 player skills and 7 COM styles | Verified |
| Edit names, shirt names | Verified, fixed-size fields preserved |
| Appearance: skin, iris, boot/glove id, sleeves, socks, undershorts, tape | Verified field subset |
| Master League squads | Club squads are read from the team table and every squad player is editable |
| Become a Legend | Your created player lives in the same table — search, select and edit |
| Xbox 360 STFS (`CON `) packages | Read, extract, same-size in-place write, hash chain rebuilt |
| **Android native port backups** (`saves/<package>/data.bin`) | Verified on two real backups — Master League, Become a Legend, system data |
| Native career save teams | 498 (PES 2017) / 503 (PES 2018) real team names parsed and editable |
| Native career save players | 534 / 509 player name records parsed and editable |
| Career engine (ML / BAL) | Safe edit → rebuild → re-import → verify, with undo, backup and a per-field change log |
| Career package identity (`data.inf`) | Verified on both real backups — club, league, season date, BAL player |
| Master League **Followers** | Dedicated ML section on both games; the value is read, bounded, edited, verified, exported and re-read — but only after a followers field is bound for that save family. **No built-in offset is shipped**, because none could be established (see `docs/SAVE_FORMAT.md`) |
| Master League manager name, transfer funds, budgets | **Not shipped as a constant** — no verifiable offset exists in these saves; bound through controlled calibration |
| Become a Legend training, focus points, trust, skills | **Not shipped as a constant** — calibration roles implemented; skill bit maps not established |
| Backups, restore, integrity check, byte/field comparison | Implemented and exercised by the engine tests |
| Career budget, salaries, contracts, career stats | **Not decoded — deliberately not editable** |
| RSA re-signing of the package | **Not possible without the console keyvault — not attempted** |

Anything the format does not expose is shown disabled or documented, never faked.

## Save formats accepted

Drop any of these on the Import button (SAF picker). The importer decides by signature and
structure — never by filename:

1. **Android native port backup ZIP** (the ports' *Settings → Game files → Back up saves*).
   The archive is `saves/<PACKAGE>/{data.bin, data.inf, data.png, .xcontent}`; nested
   folders and nested ZIPs are inspected too. Each package is classified as Master League,
   Become a Legend or system data, and the game is identified from the save header.
2. A raw Xbox 360 `CON `/`LIVE`/`PIRS` package exported by Horizon or a USB copy of the
   game's save (`EDIT00000000`, `SYSTEM`, Master League / BAL career containers).
3. A ZIP archive containing one of the above, or a whole extracted save tree.
4. A single save file selected directly (`data.bin` from a native package, or a decrypted
   raw `EDIT` payload from 4ccEditor).

Native-port career saves are parsed for real: team names, short names and player name
records are read from the plaintext tables inside `data.bin`, and those fields are the
ones the editor offers to write. Attribute and finance tables are not decoded, so they are
shown as unavailable rather than guessed.

A ZIP is never handed to the PES decryption routine as if its own header were a save
header. Every rejection carries a technical report: which files were found, which were
accepted, and the exact structural reason the others were refused.

## Using it

1. Copy the save off the console (USB stick or FTP) and import it.
2. The app decrypts the payload, scores the format and shows the detected game.
3. Edit players in **Player Database**, **Master League** (by club) or
   **Become a Legend**. Every control maps to a verified bit-field.
4. Export with **Export + verify**: the app re-encrypts, decrypts again, re-reads every
   edited record and compares it with what you set. A failed check blocks the export.
5. Put the exported file back where the original came from.

A backup of the original bytes is created on request from **Save Manager**; restoring a
backup never overwrites the edited file.

## Honest limitations

- **No device testing.** Import and export logic is verified by JVM tests, including the
  two real native-port backups, but there was no Android device or emulator in the build
  environment to launch the app. Treat the first export as something to test on a copy.
- **No console testing.** No Xbox 360 was available to load an exported save in-game.
- **RSA signature.** Xbox 360 packages carry a signature made with the console's private
  key. The hash chain (L1/L2/master + header SHA-1) is rebuilt, but re-signing is
  impossible without the keyvault. Save editors on this platform normally handle this by
  re-signing with a keyvault on PC; that is a documented gap here, not a hidden one.
- **Career internals.** Budgets, wages, contracts, attributes and career statistics in
  native career saves live in tables whose layout is not decoded. They are not guessed.
- **Native save integrity block.** The 32 bytes at offset `0x30` of a native save change
  with the save but their derivation is unknown (it is not SHA-256/MD5 of the payload).
  The editor preserves it unchanged and only rewrites name fields, so edits do not disturb
  it — but in-game acceptance of an edited career save has not been observed.
- **Files must not change size** inside an STFS package; a size-changing write is rejected
  rather than corrupting the container.
- **Text is Latin-1** in the game's fixed fields; the editor warns implicitly by
  preserving the last byte of each string field.

## Building

See [docs/BUILD.md](docs/BUILD.md). Short version:

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:assembleRelease      # signed release APK
./gradlew :app:testDebugUnitTest    # 17 engine tests
```

The release build is signed with the project keystore at `app/keystore/typhon-release.jks`
(a throw-away key for this app, password `typhon-release`) so that updates install over
each other.

## Tests

`./gradlew :app:testDebugUnitTest` — **49 tests, all passing** (17 original engine tests, 18
import-format tests, 11 career-layer tests, 3 career tests on the real backups):

- `PesLayoutTest` (5) — differential decode of PES 2017 and PES 2018 fixtures against a
  compiled copy of the reference decoder: every numeric field, skill, COM style, position,
  name and appearance value; byte-identical no-op write; real 188-byte stride.
- `SavePipelineTest` (9) — encryption round trip for both keys, wrong-key rejection,
  game detection, database parse + write, clamping, STFS file table/extract/write/reject
  size change, hash chain and header hash refresh.
- `SessionRoundTripTest` (3) — the exact UI path: import → edit → rebuild → verify →
  reopen → compare, for both games; no-op export is byte-identical; revert restores the
  original record.
- `NativeImportTest` (13) — native-port header detection, both PES 2018 version markers,
  nested folders and nested ZIPs, individual file import, empty/corrupted/unrelated
  archives, rejected-candidate reporting, name truncation, and a full edit → rebuild →
  re-import round trip on a synthetic backup.
- `CareerEditingTest` (11) — package description parsing, career-player discovery, controlled
  calibration (single change, aligned 4-byte window, mismatched pairs rejected), field bounds,
  neighbour preservation, undo and a verified career export.
- `CareerFixtureTest` (3) — the career layer on the two real backups: description fields,
  calibration on the real 11–12 MB payload, and an edit whose export changes at most four bytes.
- `RealBackupFixtureTest` (4) — the two supplied backups: real team and player counts,
  known team/player names, edit round trip verified byte for byte, and a no-op export that
  is byte identical. Skips automatically when the private archives are absent.

Details in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Downloads

Release and debug APKs, SHA-256 sums and the verified Gofile links:
[docs/ARTIFACTS.md](docs/ARTIFACTS.md).

## Feature matrix, save format and release notes

- [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md) — verified format findings, field specification and
  confidence, and the controlled-calibration procedure
- [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md)
- [docs/RELEASE_NOTES.md](docs/RELEASE_NOTES.md)

## Credits & licences

- Player layout knowledge: **4ccEditor** by The 4chan Cup (zlib licence).
- Container crypto and master keys: **pesXdecrypter** (public domain / Unlicense).
- STFS structure: **Free60** documentation.
- App artwork: generated for this project; no club crests, no licensed player likenesses,
  no game assets are bundled.

This app edits saves you already own. It ships no game files.
