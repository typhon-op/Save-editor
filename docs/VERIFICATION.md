# Verification report

Everything below was produced by running the commands on this source tree. Nothing is a
claim about behaviour that was not observed.

## Automated tests

```
./gradlew :app:testDebugUnitTest
BUILD SUCCESSFUL

com.typhon.peseditor.PesLayoutTest             tests=  5  failures= 0
com.typhon.peseditor.SavePipelineTest          tests=  9  failures= 0
com.typhon.peseditor.SessionRoundTripTest      tests=  3  failures= 0
com.typhon.peseditor.NativeImportTest          tests= 14  failures= 0
com.typhon.peseditor.RealBackupFixtureTest     tests=  4  failures= 0
com.typhon.peseditor.CareerEditingTest         tests= 11  failures= 0
com.typhon.peseditor.CareerFixtureTest         tests=  3  failures= 0
com.typhon.peseditor.CareerFollowersTest       tests=  3  failures= 0
                                            total= 52  failures= 0
```

### `CareerFollowersTest` — Master League Followers, one test per game

Runs twice, independently, on the real PES 2017 and PES 2018 Master League payloads. For each
game it: identifies the game from the payload header, binds the followers role to a slot handed
back by the controlled-comparison diff, reads the original value, edits it to 4 321 000, refuses
-1 and 100 000 001 instead of clamping, exports and verifies the payload, asserts that **no byte
outside the 4-byte field changed** (and that the `0x30` integrity block is untouched), rebuilds
the archive, re-imports it and reads the new value back, then checks undo and revert-all restore
the original bytes exactly. A third test asserts that an un-calibrated profile exposes no
followers control at all (so the UI cannot show a fabricated value).

### `NativeImportTest` — the multi-format router

Synthetic backups exercise: native header detection, both PES 2018 version markers
(67/80/81), unknown versions rejected with the reason, a ZIP with no save at all (must not
say "could not be decrypted"), nested directories holding several packages, a ZIP inside a
ZIP, an empty ZIP, a corrupted ZIP, a lone `data.bin`, name truncation to the field width,
edit → rebuild → re-import, an unmodified export that preserves every byte, and the
technical report listing rejected candidates.

### `RealBackupFixtureTest` — the two supplied backups

Run against the real archives in `fixtures/raw/` (private, not committed; the tests skip
when absent). Observed output:

```
PES2017 fixture: 498 teams, 534 players, player table at 0xD0AD8
PES2018 fixture: 503 teams, 509 players, player table at 0xC0A98
```

Assertions include: 4 packages (ML / BL / SYSTEM / rotated SYSTEM copy) and 3 packages
respectively, the detected game and save type, `ARSENAL FC` / `ARS` as team 0,
`LIVERPOOL FC` as team 8, player record `M. BOLDWIN`, an edit round trip where
`changedBytes ≤ 98` (only the three edited name fields), untouched neighbours unchanged,
and a no-op export whose re-imported `data.bin` is byte identical.

### `PesLayoutTest` — differential against a compiled C reference

Fixtures `pes17_data.bin` / `pes18_data.bin` are produced by compiling the original
decoder sources (zlib) with a small generator, then decoding the same synthetic payload
in Kotlin. The test compares, for every one of 21 000 records:

- all numeric attributes, position codes, playable roles, skill and COM bits,
- names and shirt names,
- shirt/boot/glove/skin/iris values,
- the byte-identical result of writing an unchanged record back,
- the edit round trip (set → write → re-read).

It also asserts the real geometry: `0x3C3E58 - 0x78 == 21000 × 188`.

### `SavePipelineTest` — crypto and container

- `encryption round trip is byte exact` for both keys, including header fields.
- `wrong key does not decrypt into a valid database` (confidence < 55).
- `detection identifies the correct game profile` (both games, ≥ 80 % confidence).
- `database parses all players and applies edits` (writes visible after re-parse,
  neighbouring records untouched).
- `field bounds are clamped` (attribute/age/position ranges).
- STFS: file table listed and payload extracted; same-size write re-hashes and verifies;
  L1/L2/master hashes and the header SHA-1 are refreshed; a size-changing write throws.

### `SessionRoundTripTest` — the exact UI path

For **both** games: import encrypted payload → `EditSession` (same class the UI uses) →
edit speed, finishing, position, name and shirt name → `buildExport()` → `verify()` →
re-import the exported bytes → values match, neighbour untouched → comparator reports
changed regions and named field changes. Also: an untouched session exports
byte-identically, and `revertAll()` restores the original record.

## Build verification

```
./gradlew :app:assembleDebug     BUILD SUCCESSFUL   app-debug.apk   8 516 955 B
./gradlew :app:assembleRelease   BUILD SUCCESSFUL   app-release.apk 1 328 938 B
```

Release APK inspected with the Android build tools:

| Check | Result |
| --- | --- |
| `aapt2 dump badging` | `package com.typhon.peseditor` v1.0.0, `sdkVersion 24`, `targetSdkVersion 34` |
| `apksigner verify --print-certs` | valid signature, `CN=TYphon Lhoucine` |
| APK contents | one `classes.dex`, `resources.arsc`, obfuscated `res/` (5 launcher densities, stadium artwork), **no `lib/` directory** |
| Permissions | none requested besides AGP's internal `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| `aapt2 dump resources` | `drawable/stadium`, `mipmap/ic_launcher`, `mipmap/ic_launcher_round` present |

## Not verified (and why)

| Item | Reason |
| --- | --- |
| Launching the app on a device or emulator | No emulator or physical Android device is available in the build environment. Only compilation and APK inspection were possible. |
| Importing a real retail Xbox 360 PES 2017/2018 save | No retail console save is available here; those tests use generated payloads with the real geometry and the real crypto. The two **Android native port backups** supplied for this work ARE tested directly (see `RealBackupFixtureTest`). |
| Loading an edited native career save in the game | Requires the Android port and a device; the integrity block at `0x30` is preserved but its derivation is unknown. |
| Loading an exported save in the game | Requires a modified Xbox 360 and the game. |
| RSA-signed package accepted by the console | Cannot be produced without the keyvault. |
| SAF picker round trip | Android framework UI, untestable without a device. |

These gaps are stated in the README and the in-app About screen rather than papered over.
