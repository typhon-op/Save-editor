# TYphon Lhoucine — PES 2017/2018 Save Editor — v1.0.0

First public build. Android 7.0+ (API 24), landscape, offline, universal (no native code).

## Highlights

- **Real save engine, no placeholders.** Xbox 360 `EDIT` payloads are decrypted with the
  PES 2017/2018 master keys, parsed at bit level and re-encrypted. A no-op export is
  byte-identical to the import; every export is re-decrypted and re-read before it is
  handed back.
- **All 21 000 players.** Decoded from the 188-byte record table, verified field by field
  against the original C decoder for both games.
- **Master League** — browse every club, open its decoded squad, edit any squad player.
- **Become a Legend** — search and edit your created player with the same verified fields.
- **Player Database** — search, sort, filter, radar chart, attribute steppers, positions,
  playing styles, 27 skills + 7 COM styles, identity and appearance.
- **Save Manager** — import (STFS / ZIP / raw), private library, backups, restore into a
  new slot, integrity report, ROI of changed bytes and named field changes.
- **Xbox 360 packages** are written in place at the same size with the L1/L2/master hash
  chain and header SHA-1 rebuilt.
- **Dark cyber-football UI** with generated artwork, landscape gate with "TRY LANDSCAPE"
  retry, four accent themes.

## Deliberately not included

- Career budgets, wages, contracts and career statistics — the layout has no public
  reverse-engineering, so these are **not editable** instead of being guessed.
- RSA re-signing of the package — impossible without the console keyvault. The hash chain
  is rebuilt; signature handling is documented as a gap.
- Any game file, club crest or player likeness.

## Artifacts

| File | Size | SHA-256 |
| --- | --- | --- |
| `TYphon-PES-Save-Editor-1.0.0-release.apk` (`com.typhon.peseditor`) | 1 328 938 B | `8442eab36a9209bd281123fb511112d095c0e5f3ae6850029c5f94d8214758bf` |
| `TYphon-PES-Save-Editor-1.0.0-debug.apk` (`com.typhon.peseditor.debug`) | 8 516 955 B | `1f530a75d708e5146b0e1abe97984af2d4ac3fad133f6b6bb2cf2b47b18c4933` |

Signature: self-signed, `CN=TYphon Lhoucine` (key committed as
`app/keystore/typhon-release.jks` so updates install over each other).

## Testing

17 JVM tests, 0 failures — differential decode of both games, crypto round trips, STFS
hash chain, full import → edit → export → reopen → compare. Details and the explicit list
of what could not be tested (no device, no retail save, no console) are in
[VERIFICATION.md](VERIFICATION.md).

## Install

1. Allow installation from unknown sources for your file manager/browser.
2. Install the release APK.
3. Import a save you exported from your Xbox 360 (or a raw `EDIT` payload).
4. Keep a backup: Save Manager → **Backup original** before the first export.

If an older debug build is installed, uninstall it first (`com.typhon.peseditor.debug` is
a separate package and can coexist).
