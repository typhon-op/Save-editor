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
| `SYSTEM`, `ML`, `BAL` career containers | Yes | Container level only | Yes | No career fields | Yes (unchanged/backed up) |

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
