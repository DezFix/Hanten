# Development

**English** · [Русский](DEVELOPMENT.ru.md)

How to build Hanten, run the checks and publish a release.

## What you need

- JDK 17, for example [Temurin](https://adoptium.net/temurin/releases/).
- Android SDK: platform 36, build tools 36.0.0. The minimum supported version is SDK 23 (Android 6.0).
- Android Studio, if you prefer to work in an IDE.

## Commands

| Command | What it does |
|---|---|
| `./gradlew assembleDebug` | Builds `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease` | Builds the release APK, see [Signing](#signing) |
| `./gradlew testDebugUnitTest` | Runs unit tests |
| `./gradlew lintDebug` | Runs Android Lint |
| `./gradlew connectedDebugAndroidTest` | Runs tests on a connected device |

The `nightly` variant exists in `app/build.gradle` but is not published.

## Signing

The release build reads the key from environment variables. Without `KEYSTORE_FILE` the APK stays unsigned.

| Variable | Value |
|---|---|
| `KEYSTORE_FILE` | Path to the keystore |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password |

In GitHub these are repository secrets with the same names, but `KEYSTORE_FILE` holds the file itself in base64:

```bash
base64 -w 0 your-keystore.jks
```

All releases must be signed with one key. The app checks its SHA-256 fingerprint in `AppValidator.kt` and does not install an update signed with another one:

```text
D3:F2:AB:2D:82:AF:A0:AB:02:D5:F6:83:98:26:84:7D:85:0B:39:F8:02:65:77:7D:EB:DE:AB:E6:79:E3:CC:67
```

Never commit the keystore or passwords.

## CI

| Workflow | When it runs | What it does |
|---|---|---|
| `debug.yml` | Pull request to `main` or `devel`, push to `devel` | Unit tests, Lint, debug APK (kept for 7 days) |
| `release.yml` | Tag `v*` | Version check, unit tests, Lint, signed APK, GitHub release |
| `issue_moderator.yml` | Issues | Moderates issues |

The parsers have their own CI, described in [hanten-parsers](https://github.com/DezFix/hanten-parsers/blob/master/CONTRIBUTING.md).

## Release

1. Go through the [release checklist](SECURITY.md#release-checklist).
2. Set the same version in `app/build.gradle` and `app/src/main/AndroidManifest.xml`. The version code is `major * 10000 + minor * 100 + patch`: 30006 for 3.0.6.
3. Rename the "Не выпущено" section of `CHANGELOG.md` to `## 3.0.6`, without brackets or a date. This section becomes the text of the release. Add its translation to `CHANGELOG.en.md`.
4. Push the tag:

```bash
git tag v3.0.6
git push origin v3.0.6
```

If the versions do not match the tag, the release stops.

**The app reads `CHANGELOG.md`** from the `devel` branch and shows it to the user, so do not rename or move this file.

## If something goes wrong

| Problem | What to check |
|---|---|
| SDK location not found | `sdk.dir` in `local.properties` or the `ANDROID_HOME` variable |
| Keystore corrupted or password incorrect | The base64 of the file and the secrets. Locally: `keytool -list -v -keystore keystore.jks` |
