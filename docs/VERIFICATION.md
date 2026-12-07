# Verification report

Everything below was produced by running the commands on this source tree. Nothing is a
claim about behaviour that was not observed.

## Automated tests

```
./gradlew :app:testDebugUnitTest
BUILD SUCCESSFUL

com.typhon.peseditor.PesLayoutTest           tests= 5  failures= 0
com.typhon.peseditor.SavePipelineTest        tests= 9  failures= 0
com.typhon.peseditor.SessionRoundTripTest    tests= 3  failures= 0
```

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
| Importing a real retail PES 2017/2018 save | No retail save file may be shipped or downloaded in this environment; tests use generated payloads with the real geometry and the real crypto. |
| Loading an exported save in the game | Requires a modified Xbox 360 and the game. |
| RSA-signed package accepted by the console | Cannot be produced without the keyvault. |
| SAF picker round trip | Android framework UI, untestable without a device. |

These gaps are stated in the README and the in-app About screen rather than papered over.
