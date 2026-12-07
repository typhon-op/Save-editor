# Release artifacts — v1.2.1

## v1.2.1 — unsigned release APK

| Build | Variant | Package | Version | Size | SHA-256 | MD5 |
| --- | --- | --- | --- | --- | --- | --- |
| Unsigned release | `releaseUnsigned` | `com.typhon.peseditor` | 4 / 1.2.1-unsigned | 1 381 286 B | `6133318c9abbc6499833d34f30a6cb1f85f911dd5995324c7b41f2b624da31cf` | `fffddfb17a4a1240983afd04d6260034` |

Download: https://gofile.io/d/Njjx0QER (re-downloaded from that link and MD5-compared to the
built APK). Gofile's own reported MD5 for the upload is `fffddfb17a4a1240983afd04d6260034`,
identical to the local file.

Built with `./gradlew :app:assembleReleaseUnsigned` (same R8 minify/resource shrink as
`release`, `signingConfig = null`). The normal `release` signing configuration was not modified.

Unsigned evidence:

- `apksigner verify --verbose --print-certs` → exit 1, `DOES NOT VERIFY`,
  `ERROR: Missing META-INF/MANIFEST.MF`
- APK contents → no `META-INF/*.RSA|*.DSA|*.EC|*.SF` and no `MANIFEST.MF`
- `aapt2 dump badging` → `com.typhon.peseditor`, versionCode 4, versionName 1.2.1-unsigned,
  minSdk 24, targetSdk 34
- no `lib/` directory (pure Kotlin, ARMv8.0-A safe)
- 52/52 JVM tests passing on this commit

---

# Release artifacts — v1.2.0

Source commit: see the commit that adds this file (branch `freebuff/9adeeb71d00d13116db0dace`,
merged/served from `main`), [typhon-op/Save-editor](https://github.com/typhon-op/Save-editor).
Build: `./gradlew :app:assembleDebug :app:assembleRelease` from that commit, JDK 17, Android
SDK platform 34 / build-tools 34.0.0.

## Downloads

| Build | Gofile | Size | SHA-256 |
| --- | --- | --- | --- |
| Release (signed, minified) | https://gofile.io/d/0xeqaYpv | 1 388 034 B | `760d69956c55575da003a3c8329ea9d62d16271df866ee9beff15343acc366bb` |
| Debug (debuggable) | https://gofile.io/d/Rq8kqCnM | 8 680 831 B | `ca3ed2512d074e7c4d57239358839840bb1d48af2296894493dcb1db20737311` |

Gofile reported MD5s `0e99c52f559d6551f3352e1f761fc1be` (release) and
`0fbbf707a771d62f7430c687f8a8c489` (debug); both are byte-identical to the local files, so the
uploads are intact.

Package ids: `com.typhon.peseditor` (release, versionCode 3 / v1.2.0) and
`com.typhon.peseditor.debug` (debug). The release is signed with the project key
(`CN=TYphon Lhoucine`) so it installs over v1.1.0.

## Checks run on the uploaded build

- `apksigner verify --print-certs` → valid, `CN=TYphon Lhoucine, OU=PES Save Editor`
- `aapt2 dump badging` → `com.typhon.peseditor`, versionCode 3, versionName 1.2.0,
  minSdk 24, targetSdk 34
- APK contents → no `lib/` directory (pure Kotlin, ARMv8.0-A safe)
- 49/49 JVM tests passing on this commit, including the two real backups

## Not verified

No Android device or emulator was available, so the app was not launched, the SAF picker was not
exercised and no edited save was loaded back into the game. See `VERIFICATION.md`.

## Rebuild it yourself

```bash
git checkout <commit shown by: git log -1 --format=%H>
export JAVA_HOME=/path/to/jdk-17 ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Byte-for-byte reproducible Android packaging is not guaranteed across build tools.

## Previous release

v1.1.0 (`b4937e4`): release `d7cef690…` — https://gofile.io/d/vcmJlDtn,
debug `24ef4c28…` — https://gofile.io/d/1OD3mc2A.
