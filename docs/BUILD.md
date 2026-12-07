# Building TYphon from source

## Requirements

| Tool | Version used | Notes |
| --- | --- | --- |
| JDK | 17 (Temurin 17.0.13) | AGP 8.4 requires 17+ |
| Android SDK | Platform 34 + Build-Tools 34.0.0 | `ANDROID_HOME` must point at it |
| Gradle | 8.7 (wrapper included) | no global install needed |
| OS | any | build is CPU-only, no NDK |

## Commands

```bash
git clone https://github.com/typhon-op/Save-editor.git
cd Save-editor

export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties      # if not already present

./gradlew :app:testDebugUnitTest     # 35 tests, must all pass
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
```

`./gradlew --no-daemon` is useful in CI or containers.

## Signing

`app/build.gradle.kts` signs release builds with `app/keystore/typhon-release.jks`
(alias `typhon`, store/key password `typhon-release`). The key is committed on purpose so
that every build of this project installs over the previous one and can be updated by
anyone reproducing the APK. It is not a secret and must not be used for anything else.

To sign with your own key instead, replace the `signingConfigs.release` block or pass:

```bash
./gradlew :app:assembleRelease \
  -Pandroid.injected.signing.store.file=/path/app.jks \
  -Pandroid.injected.signing.store.password=... \
  -Pandroid.injected.signing.key.alias=... \
  -Pandroid.injected.signing.key.password=...
```

## Build outputs

| Artifact | Size | SHA-256 |
| --- | --- | --- |
| `app-release.apk` (signed, minified) | 1 328 938 B | `8442eab36a9209bd281123fb511112d095c0e5f3ae6850029c5f94d8214758bf` |
| `app-debug.apk` (debuggable) | 8 516 955 B | `1f530a75d708e5146b0e1abe97984af2d4ac3fad133f6b6bb2cf2b47b18c4933` |

Verify a downloaded build:

```bash
sha256sum app-release.apk
apksigner verify --print-certs app-release.apk
aapt2 dump badging app-release.apk | head -3
```

## Why there is no NDK

All cryptography (MT19937 key schedule, PES stream cipher, STFS SHA-1 hash chain) and all
bit-field parsing is Kotlin/JVM. The APK contains no `lib/` directory, so it cannot pull in
ARMv8.2 instructions or LSE atomics through native code and runs on ARMv8.0-A hardware.
`minSdk 24` covers Android 7.0 and newer, 32- and 64-bit.

## Project layout

```
app/src/main/java/com/typhon/peseditor/
  core/BitCursor.kt        bit-level reader/writer (verified port)
  crypto/                  MT19937, PES header + stream cipher, master keys
  pes/                     field table, player/team records, both games' layouts
  stfs/                    Xbox 360 package parsing, extraction, in-place write, rehash
  save/                    detector, database, edit session, comparator, Android storage
  ui/                      Compose theme, components, screens, editor state
app/src/test/              35 tests + C-reference fixtures; real backups in fixtures/raw (not committed)
```
