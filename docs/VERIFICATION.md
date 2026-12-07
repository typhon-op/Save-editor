# Verification report

Everything below was produced by running the commands on this source tree. Nothing is a
claim about behaviour that was not observed.

## v1.5.0 — 2026-12-07

Environment: Corretto OpenJDK 17.0.21, Gradle 8.7, Android SDK platform 34 and build-tools
34.0.0, on a 4 GB Linux container. Both real backup archives were present, so **no fixture test
was skipped**.

```
./gradlew :app:testDebugUnitTest
BUILD SUCCESSFUL

CareerEditingTest          tests= 11  failures=0  skipped=0
CareerFixtureTest          tests=  3  failures=0  skipped=0
CareerFollowersTest        tests=  3  failures=0  skipped=0
CareerSeparationTest       tests=  5  failures=0  skipped=0
FixtureStructureTest       tests= 13  failures=0  skipped=0   <- new in 1.5.0
NativeImportTest           tests= 14  failures=0  skipped=0
PesLayoutTest              tests=  5  failures=0  skipped=0
RealBackupFixtureTest      tests=  4  failures=0  skipped=0
RealSaveEditorTest         tests= 17  failures=0  skipped=0
SavePipelineTest           tests=  9  failures=0  skipped=0
SessionRoundTripTest       tests=  3  failures=0  skipped=0
                                  total= 87  failures=0  skipped=0
```

### `FixtureStructureTest` — the audit findings, on the real archives

| Test | Result |
| --- | --- |
| `staff table is bound to the club that names it` | **PASS** — LIVERPOOL FC→KLOPP, FC BARCELONA→ENRIQUE, SL BENFICA→VIT(ÓRIA), both games, both directions |
| `every staff reference in both games resolves` | **PASS** — 497/497 (2017), 502/502 (2018) non-sentinel ids resolve |
| `record id is the stored id, not the record signature` | **PASS** — every named record's id equals the u32 at `+0x10`; ids unique |
| `all four contexts complete import edit export and re-import` | **PASS** — 4/4 contexts: import → detect → decode → edit club name → export → re-import → value re-read, `0x30` block preserved, **0 bytes changed outside the edited field**, imported buffer unmutated |
| `all four contexts are detected independently` | **PASS** — types 0x0A/0x0B/0x10 and markers 25/80/81/67 |
| `become a legend edit survives export and re-import` | **PASS** — PES 2018 BAL, club + staff name, 0 collaterals |
| `staff edit in master league leaves every other club untouched` | **PASS** — every changed byte inside the 46-byte name field |
| `a name edit can never change the record length` | **PASS** — over-long names refused, payload size unchanged |
| `truncated payloads are rejected with a reason` | **PASS** — < 0x570 refused by the probe; header-valid but cut tables refused or warned |
| `a short staff table is reported instead of silently accepted` | **PASS** — 20 records → warning note, clubs still decode |
| `a broken header is rejected instead of half-decoded` | **PASS** — wrong header tag and unknown version both rejected |
| `system data is never treated as a career save` | **PASS** — SYSTEM exposes no career mode |
| `staff table survives in both career contexts but the manager pair does not` | **PASS** — BAL has staff, no ML manager pair |

### APK builds

```
./gradlew :app:assembleDebug          BUILD SUCCESSFUL
./gradlew :app:assembleRelease        BUILD SUCCESSFUL
./gradlew :app:assembleReleaseUnsigned BUILD SUCCESSFUL
```

| Variant | File | Size | SHA-256 | Badging |
| --- | --- | --- | --- | --- |
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 8 795 859 B | `d6b4f56f6da0556ebf53e5bf9b6fdbf5e91027b65a49e745724c771fcecdb25c` | `com.typhon.peseditor.debug`, versionCode 7, 1.5.0-debug, sdk 24, target 34 |
| release | `app/build/outputs/apk/release/app-release.apk` | 1 397 846 B | `01b6bf9d3c7ada1c58ebae217318369a3e8571f8f469e70218f1d59df4618efe` | `com.typhon.peseditor`, versionCode 7, 1.5.0 |
| releaseUnsigned | `app/build/outputs/apk/releaseUnsigned/app-releaseUnsigned-unsigned.apk` | 1 389 678 B | `6fe556f2064bd2760eb32268fc9e37b237864e9733871464fccddb48c155e124` | `com.typhon.peseditor`, versionCode 7, 1.5.0-unsigned |

Application version: **1.5.0, versionCode 7**.

### Build-host note (a real obstacle, resolved)

The first release attempt had the Gradle daemon killed during `minifyReleaseWithR8`: this host
has 4 GB of RAM, and a leftover Kotlin compile daemon held 1.5 GB while the Gradle daemon held
2.6 GB. Stopping that daemon and running R8 with a 2.4 GB heap and in-process Kotlin compilation
built all three APKs. The unit-test heap in `app/build.gradle.kts` was lowered from 3 GB to
1536 MB for the same reason; the largest fixture is 12 MB, so this changes no test behaviour.

### Not verified in 1.5.0

- The APKs were **not installed or launched** — no device or emulator exists in this container.
- An edited save was **not loaded by the game** (needs the Android port on a device). The `0x30`
  integrity block is preserved byte-for-byte, but whether the game validates it is unknown.
- The APKs were **not uploaded** to a sharing host in this environment; the paths and hashes
  above are the local build outputs.

---

# Earlier reports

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
