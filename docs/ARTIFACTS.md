# Release artifacts — v1.1.0

Source commit: `20519c2` (branch `main`,
[typhon-op/Save-editor](https://github.com/typhon-op/Save-editor))
Build: `./gradlew :app:assembleRelease` / `:app:assembleDebug` from that commit.

## Downloads

| Build | Gofile | Size | SHA-256 |
| --- | --- | --- | --- |
| Release (signed, minified) | https://gofile.io/d/xtK9BWb1 | 1 356 106 B | `d38f6f4795887a5f017048947254e2882ac1542d344ed992fdfb2f9544af9035` |
| Debug (debuggable) | https://gofile.io/d/Lr4TxHRW | 8 587 799 B | `4d5b81e5c6901e807bc331d786dd6673578ddd6d7b1873d1d1bf235f8c122069` |

Gofile reports the uploaded MD5s as `d2627131edb0736119892dc621c0eb98` (release) and
`7b3e6cc763e13614f94a0810dd7e9983` (debug); both match the local files, so the uploads
are intact. Both download pages answered HTTP 200 at the time of writing.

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
git checkout 20519c2
export JAVA_HOME=/path/to/jdk-17 ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The APK must reproduce `d38f6f47…` exactly only if the same toolchain versions are used;
byte-for-byte reproducibility of Android packaging is not guaranteed across build tools.

## Previous release

v1.0.0 (`5d158f0`): release `8442eab3…` — https://gofile.io/d/T4bF4jtm,
debug `1f530a75…` — https://gofile.io/d/F5c3UpS8.
