# Artifacts — v1.3.0

## Unsigned release APK

| | |
| --- | --- |
| File | `app-releaseUnsigned-unsigned.apk` |
| Build task | `./gradlew :app:assembleReleaseUnsigned` (release variant, **not** signed) |
| Package | `com.typhon.peseditor` |
| Version | 1.3.0 · versionCode 5 |
| Min SDK | 24 (Android 7.0) |
| Target SDK | 34 |
| Size | 1 406 614 bytes (1.34 MiB) |
| SHA-256 | `fe19e107ae04e1bc99bb48939f7fa4ba78ff791ffae69bdcb9cb8b7eb25678b7` |
| MD5 | `5bf65bcefd67e6fd7f3f0fb622edd27b` |
| Download | https://gofile.io/d/fcRpEuAs |

### Verification actually performed

1. `aapt2 dump badging` →
   `package: name='com.typhon.peseditor' versionCode='5' versionName='1.3.0-unsigned'`,
   `sdkVersion:'24'`, `targetSdkVersion:'34'`.
2. `unzip -l` lists **no** `META-INF/*.SF`, `*.RSA`, `*.DSA` or `*.EC`; `apksigner verify`
   reports `DOES NOT VERIFY — Missing META-INF/MANIFEST.MF`. The APK is unsigned, and
   `apksigner sign` was never run.
3. The exact file was uploaded to Gofile (`contents/uploadfile`, receipt `af4ed635-…`,
   folder `fcRpEuAs`). Gofile's own receipt MD5 (`5bf65bcefd67e6fd7f3f0fb622edd27b`) equals
   the local MD5.
4. The uploaded file was downloaded again from Gofile
   (`…/download/af4ed635-…/app-releaseUnsigned-unsigned.apk`, HTTP 200, 1 406 614 bytes) and
   hashed independently in the browser: SHA-256
   `fe19e107ae04e1bc99bb48939f7fa4ba78ff791ffae69bdcb9cb8b7eb25678b7` — identical to the
   local APK.

The APK is not installable as-is: Android requires a signature. Sign it with your own key
(`apksigner sign --ks <your.jks>`) or `adb install` it after zipalign/signing — this artifact
is delivered unsigned on purpose, as requested.

### Not verified

No Android device or emulator was available here, so the application was not launched.
Install and first-run behaviour is unverified.
