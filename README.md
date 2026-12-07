# TYphon Lhoucine — PES 2017 / 2018 Save Editor

A native Android save editor for **PES 2017** and **PES 2018** Android native-port career saves.
Pure Kotlin + Jetpack Compose, landscape, fully offline, no accounts, no permissions, no native
libraries.

```
Package        com.typhon.peseditor
Version        1.3.0 (versionCode 5)
Min Android    7.0 / API 24
Target         API 34
Architecture   Universal, no NDK, no lib/ directory in the APK
```

## 1.3.0 — what changed

The editing tables are now **permanently visible**. They are rendered at launch, before any
save is imported, with every row showing `UNKNOWN — LOAD SAVE` and every control inert.
Importing a real package fills the same rows with decoded values.

The root cause of the reported "0 players / 0 teams" is fixed: the old parser looked for a
player record table with a signature that does not exist in these saves, so it never found
one. The verified layout (below) is now used, and the two supplied backups decode to
**498 / 503 teams** and **651 / 601 player records** with real names.

## Verified save format (Android native port, `data.bin`)

Confirmed on the two supplied real backups. Full evidence in
[docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md).

| Region | Offset | Layout |
| --- | --- | --- |
| Header | `0x00` | u32 LE save type · u32 BE `0x50` · u32 BE declared size · u32 BE `10000` |
| Version | `0x20` | u32 LE `25` = PES 2017, `67`/`80`/`81` = PES 2018 |
| Integrity block | `0x30` | 32 opaque bytes — never rewritten |
| Team table | `0x50` | stride `0x520`: 4-byte key, 46-byte name at `+0x04`, short name at `+0x4A` |
| Player table | 2017 `0xD08D0` · 2018 `0xC0890` | stride `632`: signature `32 32 32 32 02 02`, 46-byte name at `+0x14` |

Counts: PES 2017 = 498 teams / 651 player records (535 named). PES 2018 = 503 teams / 601
player records (510 named). The player table is located structurally (longest run of records
carrying the signature and a NUL-padded name field), never by a hard-coded offset.

## What is editable — and what is not

| Field | Status | Evidence |
| --- | --- | --- |
| Team name (46 bytes, `record+0x04`) | **EDITABLE** | real save, export → re-import → re-read |
| Team short name (6 bytes, `record+0x4A`) | **EDITABLE** | real save, round trip |
| Player name (46 bytes, `record+0x14`) | **EDITABLE** | real save, round trip |
| Master League manager name (ML-only record pair) | **EDITABLE** | ML backups only; same slots unnamed in the BAL backups |
| Master League main balance (PES 2017) / Transfer + Salary budget (PES 2018) | **NOT VERIFIED** | no byte range could be established from one sample |
| Followers | **NOT VERIFIED** | not found; needs a paired save |
| Player attributes (shooting/passing/…) | **NOT VERIFIED** | no attribute column could be tied to a named value |
| BAL training, focus, trust, skills, playing styles | **NOT VERIFIED** | see above |
| System data | **UNSUPPORTED** | settings only, no tables |

Nothing is ever shown as a number unless a byte range behind it was decoded. The status
vocabulary is exactly: `UNKNOWN — LOAD SAVE`, `LOADING`, `VERIFIED`, `EDITABLE`,
`NOT FOUND`, `NOT VERIFIED`, `UNSUPPORTED`.

PES 2017 shows **one** main club financial value and no Transfer/Salary split. PES 2018 shows
**Transfer Budget and Salary Budget as separate rows**, plus an optional club balance row.
The two games' finance structures are never mixed.

## Editing pipeline

Import → validate → locate the verified field → show the original value → validate the
request → write into a working copy → track the change → undo / revert → export the rebuilt
package → re-import it → re-read the field → confirm the exact value → confirm every
unrelated byte is unchanged. A backup of the untouched import is written automatically before
the first edit.

## Tests

`./gradlew :app:testDebugUnitTest` — **69 tests, 0 failures, 0 skipped**:

- `RealSaveEditorTest` (17) — the two real backups: 498/503 teams, 651/601 player records,
  known real names, the player table base, the manager pair, a player/team/manager edit that
  survives export + re-import, a byte check proving nothing outside the edited fields changed,
  undo, no-op identity, and the finance split.
- `RealBackupFixtureTest` (4), `CareerFixtureTest` (3) — the same archives at the career layer.
- `NativeImportTest` (14), `CareerEditingTest` (11), `CareerFollowersTest` (3),
  `SavePipelineTest` (9), `SessionRoundTripTest` (3), `PesLayoutTest` (5) — format, router,
  container and layout regression tests.

The tests read `fixtures/raw/pes2017.zip` and `fixtures/raw/pes2018.zip`; they skip when those
private archives are absent.

## Downloads

Unsigned release APK, SHA-256 and the verified links: [docs/ARTIFACTS.md](docs/ARTIFACTS.md).
The APK is deliberately **unsigned** (no `META-INF/*.SF`, `apksigner verify` reports
`Missing META-INF/MANIFEST.MF`).

## Honest limitations

- **No Android device or emulator was available in this build environment.** The APK was
  built, its manifest verified with `aapt2 dump badging`, and its bytes re-downloaded and
  hashed — but the interface itself was not launched on a device here. The screens are
  covered only by source review and the JVM engine tests, not by a UI test.
- **No console/in-game test.** An edited save has not been loaded by the game itself.
- **Attributes, money and Followers are not decoded** and are shown with honest statuses.
  Establishing them needs paired saves: a baseline, then the same career after changing one
  value in the game, imported and diffed.
- **System data** (`0x10`) is recognised but holds settings only.
- **Xbox 360 STFS containers** are still read by the separate container path, but native-port
  directory packages are the priority and the only format verified against real fixtures here.
