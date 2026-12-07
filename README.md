# TYphon Lhoucine — PES 2017 / 2018 Save Editor

A native Android save editor for **PES 2017** and **PES 2018** on **Xbox 360 (Europe)**.
Pure Kotlin + Jetpack Compose, landscape-only, fully offline, no accounts, no permissions,
no native libraries (so it runs on any ARMv8.0-A device — nothing requires ARMv8.2/LSE).

![TYphon icon](docs/icon-512.png)

```
Package        com.typhon.peseditor
Version        1.0.0 (versionCode 1)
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
| Backups, restore, integrity check, byte/field comparison | Implemented and exercised by the engine tests |
| Career budget, salaries, contracts, career stats | **Not decoded — deliberately not editable** |
| RSA re-signing of the package | **Not possible without the console keyvault — not attempted** |

Anything the format does not expose is shown disabled or documented, never faked.

## Save formats accepted

Drop any of these on the Import button (SAF picker):

1. A raw Xbox 360 `CON `/`LIVE`/`PIRS` package exported by Horizon or a USB copy of the
   game's save (`EDIT00000000`, `SYSTEM`, Master League / BAL career containers).
2. A ZIP archive containing one of the above.
3. A decrypted raw `EDIT` payload (for example from 4ccEditor).

Career (`ML00000000`, `BL00000000`) and `SYSTEM` containers are recognised at container
level: they can be imported, backed up, compared and exported unchanged, but their
internal career records are not part of the decoded edit payload. Attempting to open
their contents as a player database is refused with a confidence score instead of
producing garbage.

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

- **No console testing.** The engine is verified by JVM tests and a compiled C reference,
  but no Xbox 360 was available to load an exported save in-game. Treat the first export
  as something to test on a copy.
- **RSA signature.** Xbox 360 packages carry a signature made with the console's private
  key. The hash chain (L1/L2/master + header SHA-1) is rebuilt, but re-signing is
  impossible without the keyvault. Save editors on this platform normally handle this by
  re-signing with a keyvault on PC; that is a documented gap here, not a hidden one.
- **Career internals.** Budgets, wages, contracts and career statistics live in blocks
  whose layout has no public reverse-engineering. They are not guessed.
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

`./gradlew :app:testDebugUnitTest` — **17 tests, all passing**:

- `PesLayoutTest` (5) — differential decode of PES 2017 and PES 2018 fixtures against a
  compiled copy of the reference decoder: every numeric field, skill, COM style, position,
  name and appearance value; byte-identical no-op write; real 188-byte stride.
- `SavePipelineTest` (9) — encryption round trip for both keys, wrong-key rejection,
  game detection, database parse + write, clamping, STFS file table/extract/write/reject
  size change, hash chain and header hash refresh.
- `SessionRoundTripTest` (3) — the exact UI path: import → edit → rebuild → verify →
  reopen → compare, for both games; no-op export is byte-identical; revert restores the
  original record.

Details in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Downloads

Release and debug APKs, SHA-256 sums and the verified Gofile links:
[docs/ARTIFACTS.md](docs/ARTIFACTS.md).

## Feature matrix and release notes

- [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md)
- [docs/RELEASE_NOTES.md](docs/RELEASE_NOTES.md)

## Credits & licences

- Player layout knowledge: **4ccEditor** by The 4chan Cup (zlib licence).
- Container crypto and master keys: **pesXdecrypter** (public domain / Unlicense).
- STFS structure: **Free60** documentation.
- App artwork: generated for this project; no club crests, no licensed player likenesses,
  no game assets are bundled.

This app edits saves you already own. It ships no game files.
