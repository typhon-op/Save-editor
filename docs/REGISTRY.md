# Repository registry

One index of everything this project consists of, so any item can be located and checked. Pairs
with [AUDIT.md](AUDIT.md) (what was measured), [SAVE_FORMAT.md](SAVE_FORMAT.md) (the format) and
[ARTIFACTS.md](ARTIFACTS.md) (the built APKs).

Everything under "In Git" is tracked on the working branch, so a clone reproduces it exactly.
The large inputs and build outputs are **deliberately not in Git** — their hashes are recorded
here instead, which is what makes them checkable.

## Documentation

| File | Contents |
| --- | --- |
| [`README.md`](../README.md) | version, headline results, format table, editable/unsupported matrix, limitations |
| [`docs/AUDIT.md`](AUDIT.md) | the audit: material inspected, corrections, §10 paired-save attempt |
| [`docs/SAVE_FORMAT.md`](SAVE_FORMAT.md) | measured byte layout, chunked zlib tail, binding results |
| [`docs/FEATURE_MATRIX.md`](FEATURE_MATRIX.md) | per-context feature status (PASS / PARTIAL / UNSUPPORTED) |
| [`docs/VERIFICATION.md`](VERIFICATION.md) | executed test and build output, with commands |
| [`docs/ARTIFACTS.md`](ARTIFACTS.md) | APK variants, sizes, SHA-256, release links |
| [`docs/BUILD.md`](BUILD.md) | toolchain and build instructions |
| [`docs/RELEASE_NOTES.md`](RELEASE_NOTES.md) | per-version notes |
| [`docs/icon-512.png`](icon-512.png), [`docs/stadium.jpg`](stadium.jpg) | store/graphic assets |

## Application source — `app/src/main` (31 Kotlin files)

| Group | Files |
| --- | --- |
| `ui/` | `App`, `Screens`, `CareerScreen`, `CareerEditors`, `EditorScreens`, `EditorState`, `Components`, `Theme`, `WorkspaceKit`, `MasterLeagueWorkspace`, `BecomeALegendWorkspace`, `ExportWorkspace` |
| `save/` | `NativeFormat`, `NativeWorkspace`, `CareerDiscovery`, `CareerCalibration`, `CareerEditor`, `CareerFields`, `CareerMetadata`, `CareerWorkspaces`, `SaveEngine`, `SaveStore`, `BackupImport` |
| `pes/` | `PesEngine`, `PlayerRecord`, `Fields` |
| `crypto/` | `PesCrypt`, `Mt19937` |
| `stfs/` | `StfsPackage` |
| `core/` | `BitCursor` |
| root | `MainActivity` |

## Test suites — `app/src/test` (11 suites, JVM unit tests)

`FixtureStructureTest`, `CareerFixtureTest`, `RealBackupFixtureTest`, `RealSaveEditorTest`,
`CareerEditingTest`, `CareerSeparationTest`, `CareerFollowersTest`, `NativeImportTest`,
`PesLayoutTest`, `SavePipelineTest`, `SessionRoundTripTest`.

Run with:

```
JAVA_HOME=$HOME/jdk17 ANDROID_HOME=$HOME/android-sdk ./gradlew --no-daemon \
  -Dorg.gradle.jvmargs="-Xmx1280m" --max-workers=2 :app:testDebugUnitTest
```

## Audit tools — `audit/` (Python 3, standard library only)

| Script | Purpose |
| --- | --- |
| `audit_fixtures.py` | header, table and record census of the supplied saves |
| `record_stats.py` | per-field statistics across the 632-byte record table |
| `explore_records.py` | locates candidate record runs by signature |
| `bind_pairs.py` | same-offset binding over u8…u64 (LE/BE), u24, f32/f64, ×1…×10000 |
| `pair_probe.py` | context-anchored binding with a plaintext (entropy) filter |
| `pair_align.py` | block-level alignment for saves that drifted |
| `hash_join.py` | two-sided hash join, finds a shifted field |
| `decompress_chunks.py` | walks the 18-chunk zlib tail (each stream preceded by a 12-byte index entry), writes the inflated payload |
| `callgraph.py` | `owner` / `callers` / `disasm` for the port's `libpes17.so`: maps a direct call site to the enclosing guest function (`sub_832D18F0` = guest `0x832D18F0`) |
| `header_writers.py` | disassembles every caller of the write helper and scores them: `rev*` count, small-offset stores, header immediates, save-I/O calls (`--dump DIR` writes each body) |
| `const_scan.py` | scans the whole `.text` for `MOVZ` immediates (`0x50`, `0x2710`, `0x1027`, `0x5000`, …) and attributes each hit to its guest function — raw word decode, because capstone cannot hold the section |
| `roster_decode.py` | read-only decoder: inflates in memory, locates the 9,408 player records, prints the verified field map, `--check` verification suite, `--attribute-audit` |

`fixtures/raw/` is git-ignored, so these scripts need the archives placed there first (layout in
[SAVE_FORMAT.md](SAVE_FORMAT.md)).

## Measured inputs — not in Git (private backups)

`Pes saves.zip`, 14,353,695 B,
SHA-256 `7b49615a5066d7e8f23eb6bb292e139ff8b6ead99c3c84c21b113563feb3ef04`
(MediaFire `iffp2f324har9c0` and the Dropbox mirror serve this identical file). Extracted to
`fixtures/raw/pairs/`.

The PES 2017 port itself, `PES2017-v0.2.4-tfix6-newengine-adrenotools-signed.apk` (50,366,493 B,
SHA-256 `82e4f49a41e512677f6a2980de675749d59b4f95a99234e996b86348ead1fa0d`, package
`com.pes2017.recomp` V0.2.4), from `gofile.io/d/09ESQZUs`, unpacked under `fixtures/raw/port/`.
What it contains, and what it did and did not answer about the save writer, is in
[AUDIT.md](AUDIT.md#11-inside-the-pes-2017-port-apk-2026-12-08).

Primary `data.bin` of each save set:

| Fixture | Bytes | SHA-256 |
| --- | --- | --- |
| `p17/s1/…/BL00000000` | 11,568,265 | `8a05b3adad7791645ff7bbad9f611adb42371d2f180dddc577f4618074706415` |
| `p17/s1/…/ML00000000` | 11,607,529 | `faa5339a17dffb13ac46b0880d7c7be5624ecff4d13099fe2a00253bba0a5c2e` |
| `p17/s1/…/SYSTEM00000000` | 342,664 | `5cba7199b995d3fdc9015994f6f63288647a7c4df494255458aa5966f1543664` |
| `p17/s2/…/BL00000000` | 11,584,721 | `6c10c9808657eaec62df4779b71d2cc8caaf6abb33dcac08b751323a1998b522` |
| `p17/s2/…/ML00000000` | 11,607,967 | `a8053a68489d2a6e51f3a1c96c2c4a25f209b66ca82688681148da634de854a9` |
| `p17/s2/…/SYSTEM00000000` | 342,664 | `e546062665c8268b55c2c286e622aa88f0dc1791fb89d39e5f08a500795e0080` |
| `p18/s1/…/BL00000000` | 12,168,908 | `0dda40bee72f74b4fc073c74f1d7755cfe63be4ab368adf1d7d69ef175e8fb75` |
| `p18/s1/…/ML00000000` | 12,204,687 | `083e8b87f84f3919ff50685cfb6f3b235023700857a5dab15efa2019152e2499` |
| `p18/s1/…/SYSTEM00000000` | 201,560 | `a4abf0d4707c9ee3a20d5ffa50775fd77a991373d33d2a696398d1767ade0a7b` |
| `p18/s2/…/BL00000000` | 12,191,871 | `57d16ea5838f72b15a4ab13eddfc3f442f576295ed7ce7d456f8c1e1c02a8eb9` |
| `p18/s2/…/ML00000000` | 12,210,369 | `6a9120956a59e111b3f7862796df88110a7cb9124a255b285d1ead381e61513f` |
| `p18/s2/…/SYSTEM00000000` | 201,560 | `9532649f34f106900e185f6cbeb730eab4ce24697856491535ef81c24920c1fd` |

`p17/s1 BL` and `p18/s1 BL` hash identically to the single-sample fixtures in
`fixtures/raw/p17/saves/BL00000000` and `fixtures/raw/p18/saves/BL00000000`, i.e. save 1 of each
pair *is* the earlier sample and save 2 is the edited one. The `.bak` copies in `p17/s2` are
byte-identical duplicates of the neighbouring `BL`/`ML` files.

## Derived payloads — not in Git (reproducible)

`audit/decompress_chunks.py <data.bin> <out.bin>` inflates the 18-stream tail to 4,711,392 bytes
(17 × 262,144 + 254,944):

| Payload | SHA-256 |
| --- | --- |
| `p17_s1_BL` | `369c1147a2a1b4eb902dde3e86d4e2afff31446884f37a648b39c0afbe9dedfe` |
| `p17_s1_ML` | `52f96a3690847e0a4315a6a8a8cd6b9404675d755524f92233a78b325e0f7be7` |
| `p17_s2_BL` | `f59b56189610630b1c6e9deb5d4af34c9f1765121c3474cda4491f3f23b0aabb` |
| `p17_s2_ML` | `6cae8b513fc144cfcd742388f71835683f1b3fce246eab7d7c659b88303dfbb9` |
| `p18_s1_BL` | `1b2f4780f33e1a8764ea009ad6a2d4bc1181648361e5d967d9f6629472632edc` |
| `p18_s1_ML` | `b251e538d971a77788fcc71502812323fdd68f9c1ad80bc95c3dfff4c3a582b3` |
| `p18_s2_BL` | `83200ff26336293489363dc0105c4e298e5d5a12326a4f9deccb6904e0f693d0` |
| `p18_s2_ML` | `129e5405ed4018c3e587921198d1ddc2d1a247e18debe55d66e7cb117a293971` |

## Build outputs — not in Git (12 MB, rebuildable)

Package `com.typhon.peseditor`, versionName 1.5.0, versionCode 7, minSdk 24, targetSdk 34.

| Variant | Bytes | SHA-256 | MD5 |
| --- | --- | --- | --- |
| debug | 8,795,859 | `d6b4f56f6da0556ebf53e5bf9b6fdbf5e91027b65a49e745724c771fcecdb25c` | `457d244e508e72c3d018bfaa0568462e` |
| release | 1,397,846 | `01b6bf9d3c7ada1c58ebae217318369a3e8571f8f469e70218f1d59df4618efe` | `d035acf9af871aa86e9c0549d75cc253` |
| releaseUnsigned | 1,389,678 | `6fe556f2064bd2760eb32268fc9e37b237864e9733871464fccddb48c155e124` | `cabc9f3c8a9632f8d51e36841a66df8b` |

Paths and the verified download links are in [ARTIFACTS.md](ARTIFACTS.md).

## Deliberately excluded from Git

| Path | Why |
| --- | --- |
| `fixtures/raw/` (280 MB) | the supplied save backups are private user data and the port APK is third-party; only their hashes are published here |
| `artifacts/*.apk` (12 MB) | build output, matched by the repo's existing `*.apk` ignore rule; hashes in [ARTIFACTS.md](ARTIFACTS.md) |
| `app/build/`, `.gradle/`, `local.properties` | ordinary build and machine configuration |

`.gitignore` also excludes `__pycache__/` and `*.pyc` so the Python audit tools cannot leave
bytecode in the tree.
