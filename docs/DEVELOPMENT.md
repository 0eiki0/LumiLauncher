# Development

**English** · [Deutsch](DEVELOPMENT.de.md) · [Back to the overview](../README.md)

## Build

You need Android Studio or JDK 17+ and the Android SDK 37.2.

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Without your own key it is signed with the debug key, so it can be installed directly but not as an update over an official release.

## Tests

```bash
./gradlew testDebugUnitTest
```

Screenshots for the README, rendered from the real interface with sample data:

```bash
./gradlew testDebugUnitTest --tests '*ReadmeShotsTest' -Pshots.dir=/tmp/shots
```

To test the import with your own Lawnchair backup (the file is not copied into the project):

```bash
./gradlew testDebugUnitTest -Plawnchair.backup=/path/to/backup.lawnchairbackup -Pshots.dir=/tmp/shots
```

## Texts

Every text in the interface is written in both languages right where it is used: `tr("Deutsch", "English")`. Do not store the result in a constant, or switching the language has no effect. `LanguageTest` goes through all settings pages and fails if German text is left in the English version.

## Project structure

```
app/src/main/java/com/minimal/launcher/
  MainActivity.kt   home screen activity, widget host
  Prefs.kt          all settings
  apps/             installed apps, icons, shortcuts
  backup/           backup and restore
  home/             grid model, storage, Lawnchair import
  news/             RSS/Atom parser, feeds, pictures, seen list
  notifications/    notification badges
  settings/         settings screens
  ui/               home screen, drawer, news, weather, VPN status
  update/           update check and installation
  vpn/              VPN status and data rate
  weather/          Open-Meteo, place search, location
  widgets/          Android widgets
```

## Publish a version

Run the workflow *Release-APK bauen* under *Actions → Run workflow* and enter the new version, for example `1.2.0`. It runs the tests, builds the signed APK from `main` and creates the release. Versions that already exist or are not higher than the latest one are rejected.

Alternatively, publish a release with a tag such as `1.2.0` by hand. The same workflow then attaches the APK.

These secrets are required under *Settings → Secrets and variables → Actions*:

| Secret | Content |
|---|---|
| `LUMI_KEYSTORE_BASE64` | Signing key as Base64 text |
| `LUMI_KEYSTORE_PASSWORD` | Password of the key store |
| `LUMI_KEY_ALIAS` | optional, default `androiddebugkey` |
| `LUMI_KEY_PASSWORD` | optional, defaults to `LUMI_KEYSTORE_PASSWORD` |

Keep the key safe: versions signed with a different key cannot be installed as an update.
