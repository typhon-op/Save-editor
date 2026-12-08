# Artifacts — v1.5.0

## v1.5.0 build outputs (local)

Built in this environment with JDK 17.0.21 + Android SDK 34. Only the unsigned APK is published
(Download link below); the other variants exist locally at the paths listed.

| Variant | Path | Size | SHA-256 |
| --- | --- | --- | --- |
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 8 795 859 B | `d6b4f56f6da0556ebf53e5bf9b6fdbf5e91027b65a49e745724c771fcecdb25c` |
| release (signed with the project keystore) | `app/build/outputs/apk/release/app-release.apk` | 1 397 846 B | `01b6bf9d3c7ada1c58ebae217318369a3e8571f8f469e70218f1d59df4618efe` |
| releaseUnsigned | `app/build/outputs/apk/releaseUnsigned/app-releaseUnsigned-unsigned.apk` | 1 389 678 B | `6fe556f2064bd2760eb32268fc9e37b237864e9733871464fccddb48c155e124` |

Package `com.typhon.peseditor` (debug suffix `.debug`), versionName 1.5.0, versionCode 7,
minSdk 24, targetSdk 34.

## Unsigned release APK

| | |
| --- | --- |
| File | `TYphonPESEditor-1.5.0-unsigned.apk` (build output `app-releaseUnsigned-unsigned.apk`) |
| Build task | `./gradlew --no-daemon :app:assembleReleaseUnsigned` — release variant, **not** signed |
| Size | 1 389 678 bytes (1.33 MiB) |
| SHA-256 | `6fe556f2064bd2760eb32268fc9e37b237864e9733871464fccddb48c155e124` |
| MD5 | `cabc9f3c8a9632f8d51e36841a66df8b` |
| Download | https://gofile.io/d/aCQRKHzw |

### Verification actually performed

1. `:app:compileReleaseUnsignedKotlin` and `:app:minifyReleaseUnsignedWithR8` **executed** in this
   build (not `UP-TO-DATE`), so the APK contains the current source including the staff-table fix.
2. `aapt2 dump badging` → `package: name='com.typhon.peseditor' versionCode='7'
   versionName='1.5.0-unsigned'`, `sdkVersion:'24'`, `targetSdkVersion:'34'`.
3. `unzip -l` lists no `META-INF/*.SF|RSA|DSA|EC` entry and `apksigner sign` was never run — the
   APK is unsigned.
4. Uploaded with `POST store-eu-par-1.gofile.io/contents/uploadfile`; the receipt reports
   size 1 389 678 and MD5 `cabc9f3c…`, identical to the local file, so the stored bytes are the
   built bytes. A direct re-download could not be repeated this time: Gofile now answers the
   `/download/<id>/<name>` path with its HTML page (HTTP 200, 3 407 B) and a redirect (HTTP 301)
   instead of the file, so integrity rests on the server's MD5 rather than a second local hash.

Reinstalling over the previous build still requires signing it with your own key
(`apksigner sign --ks <your.jks>`); Android will not install an unsigned APK.

v1.4.0 (versionCode 6) remains the previous working build; it is still in Git history and its
published APK link below is unchanged.

---

# Artifacts — v1.4.0

## Unsigned release APK

| | |
| --- | --- |
| File | `app-releaseUnsigned-unsigned.apk` |
| Build task | `./gradlew :app:assembleReleaseUnsigned` (release variant, **not** signed) |
| Package | `com.typhon.peseditor` |
| Version | 1.4.0 · versionCode 6 |
| Min SDK | 24 (Android 7.0) |
| Target SDK | 34 |
| Size | 1 391 046 bytes (1.33 MiB) |
| SHA-256 | `f1b2637d8dab7dac4be8da8b20cebe0c7d0ee1def9d5bb20d85d3878bf8d8ae0` |
| MD5 | `e20f3924efa8461b40baabba9b358827` |
| Download | https://gofile.io/d/OggFo3Df |

This build adds the split Master League / Become a Legend workspaces and the new navigation
hierarchy described in [README](../README.md).

### Verification actually performed

1. `aapt2 dump badging` →
   `package: name='com.typhon.peseditor' versionCode='6' versionName='1.4.0-unsigned'`,
   `sdkVersion:'24'`, `targetSdkVersion:'34'`.
2. `unzip -l` lists **no** `META-INF/*.SF`, `*.RSA`, `*.DSA` or `*.EC`; `apksigner sign` was
   never run. The APK is unsigned.
3. The exact file was uploaded to Gofile (`contents/uploadfile`, receipt `f9619f66-…`,
   server `store-eu-par-6`, folder `OggFo3Df`). Gofile's receipt MD5
   (`e20f3924efa8461b40baabba9b358827`) equals the local MD5.
4. The uploaded file was downloaded again from Gofile
   (`…/download/f9619f66-…/app-releaseUnsigned-unsigned.apk`, HTTP 200, 1 391 046 bytes) and
   hashed independently in the browser: SHA-256
   `f1b2637d8dab7dac4be8da8b20cebe0c7d0ee1def9d5bb20d85d3878bf8d8ae0` — identical to the
   local APK.

The APK is not installable as-is: Android requires a signature. Sign it with your own key
(`apksigner sign --ks <your.jks>`) before installing.

### Not verified

No Android device or emulator is available in this build environment, so the application was
never launched. The layout, scrolling and navigation of the new pages were **not** seen running;
they are covered by compilation and by the JVM tests of the data layer only.

### Previous build

v1.3.0 (versionCode 5), SHA-256
`fe19e107ae04e1bc99bb48939f7fa4ba78ff791ffae69bdcb9cb8b7eb25678b7`, still reachable at
https://gofile.io/d/fcRpEuAs.
