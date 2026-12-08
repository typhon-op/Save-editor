# Feature compatibility matrix

Legend: **Verified** = exercised by an automated test against the decoded format;
**Implemented** = wired end-to-end but only covered indirectly (no device test);
**Unavailable** = the format is not decoded, so the app shows it read-only or not at all.

## Games

| Feature | PES 2017 (Xbox 360 EU) | PES 2018 (Xbox 360 EU) |
| --- | --- | --- |
| Detect from payload | Verified (differential fixture, ≥ 80 % score) | Verified |
| Decrypt `EDIT` payload | Verified (byte-exact) | Verified |
| Re-encrypt / rebuild | Verified (byte-identical when unchanged) | Verified |
| Player record stride | Verified — 188 bytes | Verified — 188 bytes |
| Player count | 21 000 | 21 000 |
| Team table stride | 480 bytes | 480 bytes |
| Roster stride | 164 bytes | 164 bytes |

## Player editing (both games)

| Field group | Status | Evidence |
| --- | --- | --- |
| 23 attributes (ATK, DEF, GK, dribbling … coverage) | Verified | `PesLayoutTest` compares every field with the C reference |
| Age, height, weight, form, injury resistance | Verified | same |
| Weak-foot accuracy / usage, strong foot | Verified | same |
| Registered position (13 values) | Verified | same |
| Playable roles (13) | Verified | same |
| Playing style (18) | Verified | same |
| Skills (27 stored bits of the 41-skill list) | Verified | same |
| COM styles (7) | Verified | same |
| Player name, shirt name | Verified | differential decode + round trip |
| Skin, iris, boot id, glove id | Verified | differential decode |
| Sleeves, socks, undershorts, ankle/wrist tape | Verified | differential decode |
| Overall rating | Implemented (computed from verified attributes) | unit-tested digits in table |
| Club membership | Read-only | team table is decoded, squad numbers/contracts are not |
| Career budget, wages, contracts | Unavailable | not decoded |
| Career statistics / trophies | Unavailable | not decoded |
| Player growth curve | Unavailable | not decoded |

## Containers

| Container | Import | Inspect | Backup | Edit | Export |
| --- | --- | --- | --- | --- | --- |
| Xbox 360 STFS `CON `/`LIVE`/`PIRS` | Yes | Yes | Yes | Yes (same size only) | Yes, hash chain rebuilt |
| ZIP containing a save | Yes | Yes | Yes | Yes | Yes (payload) |
| Raw decrypted `EDIT` payload | Yes | Yes | Yes | Yes | Yes |
| Xbox 360 `SYSTEM` / `ML` / `BAL` career containers | Yes | Container level only | Yes | No career fields | Yes (unchanged/backed up) |
| Android native port backup ZIP | Yes | Yes | Yes | Names (verified offsets) | Yes, rebuilt ZIP |
| Extracted native `saves/<package>` tree | Yes | Yes | Yes | Names | Yes (raw `data.bin`) |
| Nested ZIP inside a backup ZIP | Yes (depth ≤ 3) | Yes | Yes | Yes | Yes (as raw payload) |

## Android native port backups (verified on the two supplied archives)

Both archives were produced by the ports' own *Back up saves* feature. Each content package
is a plain directory (`saves/<PACKAGE>/.xcontent`, `data.inf`, `data.png`, `data.bin`);
there is no STFS container and no RSA signature.

| Feature | PES 2017 backup | PES 2018 backup |
| --- | --- | --- |
| ZIP signature detection + recursive traversal | Verified | Verified |
| Packages found | 4 (`ML`, `BL`, `SYSTEM`, rotated `SYSTEM.bak`) | 3 (`ML`, `BL`, `SYSTEM`) |
| Game from save header (version marker) | Verified — 25 → PES 2017 | Verified — 80/81/67 → PES 2018 |
| Save type from header byte | Verified — `0x0A` ML, `0x0B` BAL, `0x10` SYSTEM | Verified |
| Team table (base 0x50, stride 0x520) | Verified — 498 teams | Verified — 503 teams |
| Team names / short names | Verified — `ARSENAL FC` / `ARS` | Verified — `ARSENAL FC` / `ARS` |
| Staff/manager table (stride 632) | Verified — 535 named, `M. BOLDWIN` | Verified — 510 named |
| Staff ↔ club binding (`club+0x1FC` id) | Verified — 497/497 ids resolve | Verified — 502/502 ids resolve |
| Edit team name, short name, player name | Verified round trip | Verified round trip |
| Export rebuilds the archive | Verified — re-imported and compared | Verified |
| Untouched data preserved | Verified — only edited fields differ | Verified — no-op export byte identical |
| Player attributes / skills | Records located read-only; attribute columns **unbound** | Same |
| Budget, wages, contracts, career stats | Not decoded — values absent from payload under all encodings tried | Same |
| Integrity block at 0x30 | Preserved unchanged (derivation unknown) | Preserved unchanged |
| Accepted by the game after editing | **Not observed** — no device/game available | **Not observed** |

## Career editing (Master League / Become a Legend inside a native-port package)

Legend as above: Verified = exercised by an automated test on real or synthetic data;
Calibrated = enabled only after a controlled baseline/changed comparison.

| Capability | Status |
| --- | --- |
| Career package identified (ML / BAL) and opened | Verified |
| Career club, league, season date from `data.inf` | Verified on both real backups |
| Become a Legend career player named from `data.inf` | Verified on both real backups |
| Career player record resolved in the player table | Implemented; the two supplied BL saves contain no name match, so the row stays empty there |
| Numeric career field with bounds, +/−, presets, original vs modified | Calibrated |
| **Master League Followers section** (dedicated panel, both games) | Calibrated — no built-in offset; the panel states plainly that nothing is shown until a followers field is bound |
| Followers read → validate → edit → export → re-import → readback | Verified on both real ML payloads (`CareerFollowersTest`), with only the field's 4 bytes changing |
| Nine training categories with progress bars | Calibrated (0–6 bounds are a proposal, shown with the observed values) |
| Focus points, manager's trust | Calibrated |
| Skills and playing styles | Not implemented — bit maps not established |
| Automatic backup before the first career edit | Implemented |
| Undo, revert field, revert all | Implemented |
| Experimental fields locked until explicitly enabled | Implemented |
| Export: rebuild → re-import → re-read → reject on any stray byte | Verified |

## Safety

| Behaviour | Status |
| --- | --- |
| Original buffer never mutated on import | Verified (`SessionRoundTripTest`) |
| No-op export is byte-identical | Verified (both games) |
| Export re-decrypts and re-reads every edited record | Implemented, blocks export on mismatch |
| STFS hash chain (L1/L2/master) rebuilt | Verified on a synthetic package |
| Header SHA-1 refreshed | Verified |
| Size-changing write rejected | Verified |
| RSA re-signing | **Unavailable** — needs the console keyvault |

## Android / device

| Requirement | Status |
| --- | --- |
| ARMv8.0-A safe | By construction: no native code in the APK |
| Landscape only + rotation gate with retry | Implemented |
| Offline, no accounts, no permissions | Manifest declares none |
| Android 7.0+ (API 24) | Configured, not device-tested |
| Tested on a physical device or emulator | **No** — see `VERIFICATION.md` |
