# Real backup fixtures (not committed)

`fixtures/raw/` holds the two backup archives supplied for the native-port import work.
They are **private user save data** and are deliberately excluded from Git
(see the root `.gitignore`). They are kept in the development workspace only, so the
regression tests in `app/src/test/java/com/typhon/peseditor/RealBackupFixtureTest.kt`
can run whenever they are present.

```
fixtures/raw/pes2017.zip   PES 2017 Android native port backup (11 files, 24 MB unpacked)
fixtures/raw/pes2018.zip   PES 2018 Android native port backup (12 files, 24 MB unpacked)
```

Layout inside both archives (written by the ports' `SaveBackup`):

```
saves/profiles.txt
saves/<PACKAGE>/.xcontent      308-byte XCONTENT_DATA record
saves/<PACKAGE>/data.inf       title + description text
saves/<PACKAGE>/data.png       320x176 thumbnail
saves/<PACKAGE>/data.bin       the guest save file (parsed by NativeFormat)
```

Packages: `ML00000000` (Master League), `BL00000000` (Become a Legend),
`SYSTEM00000000` (settings) and, in the PES 2017 archive, a rotated
`SYSTEM00000000.bak` copy.

To re-run the fixture tests, place the two ZIPs here and run:

```
./gradlew :app:testDebugUnitTest --tests 'com.typhon.peseditor.RealBackupFixtureTest'
```

The tests skip (rather than fail) when the archives are absent, so a clean clone still
builds and tests without any user data.
