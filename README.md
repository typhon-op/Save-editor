# TYphon Lhoucine — PES 2017 / 2018 Save Editor

A native Android save editor for **PES 2017** and **PES 2018** Android native-port career saves.
Pure Kotlin + Jetpack Compose, landscape, fully offline, no accounts, no permissions, no native
libraries.

```
Package        com.typhon.peseditor
Version        1.5.0 (versionCode 7)
Min Android    7.0 / API 24
Target         API 34
Architecture   Universal, no NDK, no lib/ directory in the APK
```

## 1.5.0 — save-engine audit, and the table is staff, not players

The engine was audited against the two real backups byte by byte. Full evidence in
[docs/AUDIT.md](docs/AUDIT.md). The headline result is a correction, not a feature:

- The 632-byte table the app called the "Master League player database" is the **club
  staff/management table**. Club record `+0x1FC` stores a staff id that resolves into that
  table for **497 of 498** (PES 2017) and **502 of 503** (PES 2018) clubs, and the entries are
  real managers: `LIVERPOOL FC` → `J. KLOPP`, `FC BARCELONA` → `LUIS ENRIQUE`,
  `SL BENFICA` → `RUI VITÓRIA`. This plaintext table holds no playable player: the roster is in
  the save's compressed tail instead (see the 1.5.0 notes below and
  [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md#chunked-zlib-tail-where-the-roster-actually-lives)).
- **Fixed:** every record reported the id `0x32323232`, because the id was read from the
  record signature at `+0`. The real id is the u32 BE at `+0x10` and is now decoded and
  verified unique.
- **Fixed:** the table scanner advanced a whole record run after each candidate, so a false
  signature match could hide the real table start and report a wrong base and a short count.
- **Added:** verified staff ↔ club association (`staffFor` / `clubOf`) and a documented
  `+0x1FC` field, replacing the old roster layout that never existed in this format.
- **Added:** a short or missing staff table now warns instead of passing as a complete save,
  and truncated payloads are refused at the right layer.

Counts are confirmed unchanged and exact: **498 / 503 clubs**, **651 / 601 staff records**,
**535 / 510 named** (ML), **533 / 508 named** (BAL). Attributes, budgets and BAL development
values remain **unsupported**: they cannot be tied to a byte range from these files, and this
milestone did not invent offsets for them.

## 1.4.0 — two separate career editors

Master League and Become a Legend are now two independent workspaces inside one app. Each has
its own package, its own decoded tables, its own edits, its own undo stack and its own
selection; nothing is shared or filtered out of a mixed table.

| Workspace | Shows |
| --- | --- |
| Master League | Club information, manager name, per-game finances and Followers, team database, Master League player database, and the selected player's identity, position, attributes, skills and playing styles |
| Become a Legend | Created player, personal attributes, characteristics, BAL training and the BAL edit/export panel |

Navigation is now hierarchical: **Home · Career Editor (Master League, Become a Legend) ·
Save Manager · Comparison · Export / Validation**, plus Settings and About. Each item opens its
own page, and long lists inside a page are grouped into collapsible cards instead of one long
page.

Behaviour that is enforced, not just arranged:

- Four slots exist: PES 2017 ML, PES 2017 BAL, PES 2018 ML, PES 2018 BAL. Importing a backup
  registers its packages in their own slots and drops a rotated `.bak` copy.
- Importing a Master League package while the Become a Legend page is open reports
  “Master League package detected. Import a Become a Legend save to populate this section.” and
  never fills BAL from ML records.
- A search narrows the rows returned only: the header keeps reporting the real database total
  (`0 of 535` when nothing matches, not `0 players`).
- Switching pages persists each mode's selection, search and sort and restores them on return.
- Export and validation act on the active workspace only; the other mode's bytes are never
  rewritten.

`CareerSeparationTest` (5 tests) verifies all of that against the real backups.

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
| Team table | `0x50` | stride `0x520`: 4-byte key, 46-byte name at `+0x04`, short name at `+0x4A`, staff id at `+0x1FC` |
| Staff table | 2017 `0xD08D0` · 2018 `0xC0890` | stride `632`: signature `32 32 32 32 02 02`, id at `+0x10`, 46-byte name at `+0x14` |

Counts: PES 2017 = 498 teams / 651 staff records (535 named). PES 2018 = 503 teams / 601
staff records (510 named). The staff table is located structurally (longest run of records
carrying the signature and a NUL-padded name field), never by a hard-coded offset. A club's
staff entry is resolved from the id stored at club `+0x1FC`, never from the array index.

## What is editable — and what is not

| Field | Status | Evidence |
| --- | --- | --- |
| Team name (46 bytes, `record+0x04`) | **EDITABLE** | real save, export → re-import → re-read |
| Team short name (6 bytes, `record+0x4A`) | **EDITABLE** | real save, round trip |
| Staff/manager name (46 bytes, `record+0x14`) | **EDITABLE** | real save, round trip |
| Staff ↔ club association (`club+0x1FC` id) | **VERIFIED** | 497/497 and 502/502 ids resolve; Klopp / Luis Enrique / Rui Vitória spot checks |
| Master League manager name (ML-only record pair) | **EDITABLE** | ML backups only; same slots unnamed in the BAL backups |
| Master League main balance (PES 2017) / Transfer + Salary budget (PES 2018) | **NOT VERIFIED** | no byte range could be established from one sample |
| Followers | **NOT VERIFIED** | not found; needs a paired save |
| Player attributes (shooting/passing/…) | **UNSUPPORTED** | the roster sits inside the 18-chunk zlib tail, which the engine does not inflate; no attribute column is bound |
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

`./gradlew :app:testDebugUnitTest` — **87 tests, 0 failures, 0 skipped**:

- `RealSaveEditorTest` (17) — the two real backups: 498/503 teams, 651/601 player records,
  known real names, the player table base, the manager pair, a player/team/manager edit that
  survives export + re-import, a byte check proving nothing outside the edited fields changed,
  undo, no-op identity, and the finance split.
- `CareerSeparationTest` (5) — four independent slots, ML edits never reaching BAL, both games
  coexisting, search totals preserved, and an export of one mode leaving the other package
  byte-identical.
- `FixtureStructureTest` (13) — the audit findings, on the real backups: the staff↔club id
  binding (497/497 and 502/502), the real record id at `+0x10`, the four contexts detected
  independently, a full import → edit → export → re-import cycle for **each** of the four
  contexts with a byte check and the `0x30` block preserved, and rejection of truncated or
  damaged payloads.
- `RealBackupFixtureTest` (4), `CareerFixtureTest` (3) — the same archives at the career layer.
- `NativeImportTest` (14), `CareerEditingTest` (11), `CareerFollowersTest` (3),
  `SavePipelineTest` (9), `SessionRoundTripTest` (3), `PesLayoutTest` (5) — format, router,
  container and layout regression tests.

The tests read `fixtures/raw/pes2017.zip` and `fixtures/raw/pes2018.zip`; they skip when those
private archives are absent.

## Downloads

Unsigned release APK, SHA-256 and the verified links: [docs/ARTIFACTS.md](docs/ARTIFACTS.md).
Every document, source group, test suite, audit tool, input fixture hash and build output:
[docs/REGISTRY.md](docs/REGISTRY.md).
The APK is deliberately **unsigned** (no `META-INF/*.SF`, `apksigner verify` reports
`Missing META-INF/MANIFEST.MF`).

## Honest limitations

- **No Android device or emulator was available in this build environment.** The APK was
  built, its manifest verified with `aapt2 dump badging`, and its bytes re-downloaded and
  hashed — but the interface itself was not launched on a device here. The screens are
  covered only by source review and the JVM engine tests, not by a UI test.
- **No console/in-game test.** An edited save has not been loaded by the game itself.
- **Attributes, money and Followers are not decoded** and are shown with honest statuses.
  The career save *does* carry the roster, but inside an 18-stream zlib tail that inflates to
  4,711,392 bytes and that the engine never opens; the plaintext staff table is all it reads.
  The payload has since been decoded read-only (`audit/roster_decode.py`): 9,408 player records
  of 224 bytes, with name, short name, club id and contract expiry confirmed on all eight
  supplied saves — but the numeric block in those records is shared across players and no
  column behaves like a 1…99 attribute, so **no attribute column is bound**. Two paired saves
  were diffed and none of the four target fields could be bound either (see
  [docs/AUDIT.md](docs/AUDIT.md) §10), so a clean pair — edit only, no match played — is still
  needed before those editors can exist.
- **UI wording lags the audit**: screens still say "Player database" for the staff table. The
  model, the import notes and these docs say staff; renaming the labels is the next change.
- **System data** (`0x10`) is recognised but holds settings only.
- **Xbox 360 STFS containers** are still read by the separate container path, but native-port
  directory packages are the priority and the only format verified against real fixtures here.
