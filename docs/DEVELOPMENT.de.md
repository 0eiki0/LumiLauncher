# Entwicklung

[English](DEVELOPMENT.md) · **Deutsch** · [Zurück zur Übersicht](../README.de.md)

## Bauen

Du brauchst Android Studio oder JDK 17+ und das Android SDK 37.2.

```bash
./gradlew assembleRelease
```

Die APK liegt danach in `app/build/outputs/apk/release/`. Ohne eigenen Schlüssel ist sie mit dem Debug-Schlüssel signiert: Sie lässt sich direkt installieren, aber nicht als Update über eine offizielle Version.

## Tests

```bash
./gradlew testDebugUnitTest
```

Bilder für die README, aus der echten Oberfläche mit Beispieldaten:

```bash
./gradlew testDebugUnitTest --tests '*ReadmeShotsTest' -Pshots.dir=/tmp/shots
```

Den Import mit einer eigenen Lawnchair-Sicherung prüfen (die Datei wird nicht ins Projekt kopiert):

```bash
./gradlew testDebugUnitTest -Plawnchair.backup=/pfad/zur/Sicherung.lawnchairbackup -Pshots.dir=/tmp/shots
```

## Texte

Jeder Text der Oberfläche steht in beiden Sprachen direkt an seiner Stelle: `tr("Deutsch", "English")`. Das Ergebnis nicht in einer Konstanten speichern, sonst wirkt ein Sprachwechsel nicht. `LanguageTest` geht alle Einstellungsseiten durch und schlägt fehl, wenn in der englischen Version Deutsch stehen bleibt.

## Projektstruktur

```
app/src/main/java/com/minimal/launcher/
  MainActivity.kt   Homescreen-Activity, Widget-Host
  Prefs.kt          alle Einstellungen
  apps/             installierte Apps, Icons, Shortcuts
  backup/           Sicherung und Wiederherstellung
  home/             Raster-Modell, Speicherung, Lawnchair-Import
  news/             RSS-/Atom-Parser, Feeds, Bilder, Gesehen-Liste
  notifications/    Benachrichtigungen am Icon
  settings/         Einstellungen
  ui/               Homescreen, App-Übersicht, News, Wetter, VPN-Anzeige
  update/           Update-Suche und Installation
  vpn/              VPN-Status und Datenrate
  weather/          Open-Meteo, Ortssuche, Standort
  widgets/          Android-Widgets
```

## Version veröffentlichen

Unter *Actions → Release-APK bauen → Run workflow* die neue Version eintragen, zum Beispiel `1.2.0`. Der Workflow führt die Tests aus, baut die signierte APK aus `main` und legt das Release an. Versionen, die es schon gibt oder die nicht höher sind als die letzte, lehnt er ab.

Alternativ von Hand ein Release mit einem Tag wie `1.2.0` veröffentlichen. Derselbe Workflow hängt dann die APK an.

Dafür nötig sind diese Secrets unter *Settings → Secrets and variables → Actions*:

| Secret | Inhalt |
|---|---|
| `LUMI_KEYSTORE_BASE64` | Signaturschlüssel als Base64-Text |
| `LUMI_KEYSTORE_PASSWORD` | Passwort des Schlüssels |
| `LUMI_KEY_ALIAS` | optional, Standard `androiddebugkey` |
| `LUMI_KEY_PASSWORD` | optional, Standard wie `LUMI_KEYSTORE_PASSWORD` |

Den Schlüssel gut aufbewahren: Mit einem anderen Schlüssel signierte Versionen lassen sich nicht als Update installieren.
