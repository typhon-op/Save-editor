# Release artifacts — v1.1.0

Source commit: `83f6de5` (branch `main`; the import engine landed in `20519c2`, followed by
the library-label fix and the artifact docs),
[typhon-op/Save-editor](https://github.com/typhon-op/Save-editor))
Build: `./gradlew :app:assembleRelease` / `:app:assembleDebug` from that commit.

## Downloads

| Build | Gofile | Size | SHA-256 |
| --- | --- | --- | --- |
| Release (signed, minified) | https://gofile.io/d/vcmJlDtn | 1 356 834 B | `d7cef6900079af0b7aa630be9519b10cb8eeb4d33de77b7fd89d4610a9ab9424` |
| Debug (debuggable) | https://gofile.io/d/1OD3mc2A | 8 647 190 B | `24ef4c28dd6cb7a974f7b142825f381ddc1b0341d8f93e8a2f327e243818bed2` |

Gofile reports the uploaded MD5s as `7d9c3f386fea1a77515d79755dbb008a` (release) and
`f477c73875d7650ed636436ce4f62a89` (debug); both match the local files, so the uploads
are intact. Both download pages answered HTTP 200 at the time of writing.

(Earlier v1.1.0 uploads `xtK9BWb1` / `Lr4TxHRW` predate a library-label fix and are
superseded by the links above.)

Package ids: `com.typhon.peseditor` (release, versionCode 2 / v1.1.0) and
`com.typhon.peseditor.debug` (debug). The release is signed with the project key
(`CN=TYphon Lhoucine`) so it installs over v1.0.0.

## Checks run on the uploaded build

- `apksigner verify --print-certs` → valid, `CN=TYphon Lhoucine, OU=PES Save Editor`
- `aapt2 dump badging` → `com.typhon.peseditor`, versionCode 2, versionName 1.1.0,
  minSdk 24, targetSdk 34
- APK contents → no `lib/` directory (pure Kotlin, ARMv8.0-A safe)
- 35/35 JVM tests passing on this exact commit, including the two real backups

## Rebuild it yourself

```bash
git checkout 83f6de5
export JAVA_HOME=/path/to/jdk-17 ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The APK must reproduce `d7cef690…` exactly only if the same toolchain versions are used;
byte-for-byte reproducibility of Android packaging is not guaranteed across build tools.

## Previous release

v1.0.0 (`5d158f0`): release `8442eab3…` — https://gofile.io/d/T4bF4jtm,
debug `1f530a75…` — https://gofile.io/d/F5c3UpS8.
