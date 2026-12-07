# Release artifacts — v1.0.0

Source commit: `5d158f0a9362f5cd032a136fa7252a8dbee95a4f` (branch `main`,
[typhon-op/Save-editor](https://github.com/typhon-op/Save-editor))

## Downloads

| Build | Gofile | Size | SHA-256 |
| --- | --- | --- | --- |
| Release (signed, minified) | https://gofile.io/d/T4bF4jtm | 1 328 938 B | `8442eab36a9209bd281123fb511112d095c0e5f3ae6850029c5f94d8214758bf` |
| Debug (debuggable) | https://gofile.io/d/F5c3UpS8 | 8 516 955 B | `1f530a75d708e5146b0e1abe97984af2d4ac3fad133f6b6bb2cf2b47b18c4933` |

Gofile reports the uploaded MD5s as `a3e5bf119bc304336f4745c3fca6e689` (release) and
`ae738bff5e79c057d27b00bb6372edd8` (debug); both match the local files, so the uploads
are intact. Both download pages answered HTTP 200 at the time of writing.

Package ids: `com.typhon.peseditor` (release) and `com.typhon.peseditor.debug` (debug).

## Rebuild it yourself

```bash
git checkout 5d158f0
export JAVA_HOME=/path/to/jdk-17 ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The APK must reproduce `8442eab3…` exactly only if the same toolchain versions are used;
byte-for-byte reproducibility of Android packaging is not guaranteed across build tools.

## Checks run on the uploaded build

- `apksigner verify` → valid, `CN=TYphon Lhoucine`
- `aapt2 dump badging` → `com.typhon.peseditor`, v1.0.0, minSdk 24, targetSdk 34
- APK contents → no `lib/` directory (pure Kotlin, ARMv8.0-A safe)
- 17/17 JVM tests passing on this exact commit
