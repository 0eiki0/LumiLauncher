# LumiLauncher

Ein minimalistischer Android-Launcher für das Pixel 10 (Android 13 oder neuer), geschrieben in Kotlin und Jetpack Compose.

## Funktionen

- **Homescreen ohne Google-Suchleiste:** große, schlanke Uhr mit Datum, darunter das Wetter, deine Widgets und das App-Raster.
- **Echtes Zellenraster mit mehreren Seiten:** Apps bleiben genau dort, wo du sie ablegst, und Lücken bleiben frei. Spalten (3–7), Zeilen (3–9), Icongröße, App-Namen und einfarbige Icons sind einstellbar.
- **Seitenpunkte:** zeigen, auf welcher Seite du bist. Eine kleine Zeitung ganz vorne steht für die News-Seite. Auf Wunsch blenden sie sich nach dem Wischen aus.
- **Dock:** 0 bis 6 Plätze, auf allen Seiten gleich, Höhe einstellbar.
- **Ordner:** App auf App ziehen ergibt einen Ordner. Ordner lassen sich umbenennen (im geöffneten Ordner auf den Namen tippen), sortieren und auflösen.
- **Drag & Drop:** lange drücken und ziehen. An den Bildschirmrand ziehen wechselt die Seite. Am rechten Rand der letzten Seite entsteht eine neue Seite, und leere Seiten verschwinden automatisch. Nach oben auf „Entfernen“ ziehen nimmt eine App vom Homescreen.
- **Verknüpfungen:** „Zum Startbildschirm hinzufügen“ aus anderen Apps, z. B. eine Webseite aus Chrome. Sie lassen sich wie Apps verschieben, umbenennen und in Ordner legen. Dafür muss Lumi der Standard-Launcher sein.
- **Notfall-Startseite:** Stürzt Lumi mehrmals hintereinander ab, startet es ohne Widgets. Hilft das nicht, erscheint eine einfache Seite mit App-Liste, Update und Absturzbericht.
- **Import aus Lawnchair:** übernimmt Seiten, Positionen, Lücken, Ordner, Dock und Rastergröße aus einer `.lawnchairbackup`-Datei.
- **Wetter-Widget:** aktuelle Temperatur, Zustand, gefühlte Temperatur und eine 5-Tage-Vorhersage. Die Daten kommen von Open-Meteo (kostenlos, ohne Konto). Als Ort dient entweder ein fest gewählter Ort oder der ungefähre Standort.
- **Echte Android-Widgets:** jedes installierte Widget lässt sich hinzufügen, z. B. Kalender, Google-Wetter oder Musik. Im Bearbeiten-Modus kannst du Widgets verschieben, in der Höhe ändern und entfernen.
- **News-Seite ganz links:** Schlagzeilen aus RSS-/Atom-Feeds, nach Zeit sortiert, mit Filter nach Quelle. Zum Aktualisieren nach unten ziehen. Voreingestellt sind Tagesschau, SPIEGEL und heise. Weitere Vorschläge sind ZEIT, FAZ, SZ, golem, t3n und BBC, und eigene Feed-URLs sind möglich.
  - **Neu / Alle:** Standardmäßig zeigt die Seite nur Beiträge, die du noch nicht gesehen hast. Als gesehen gilt ein Beitrag, der auf dem Bildschirm war, wenn die Seite lang genug offen war (einstellbar von sofort bis 30 Sekunden, Standard 5), oder den du geöffnet hast. Mit „Alle“ siehst du wieder alles, gelesene Beiträge sind dann abgeblendet.
  - **Titelbilder:** aus den Feeds (media:thumbnail, enclosure oder erstes Bild im Inhalt), der neueste Beitrag mit Bild erscheint groß.
  - **Lesen im Vollbild:** Beiträge öffnen sich im Vollbild direkt aus dem Launcher (Chrome Custom Tab), Zurück oder ✕ führt wieder zu den News. Ohne Chrome oder wenn abgeschaltet, öffnet sich der normale Browser.
  - **Unschärfe:** wie stark das Hintergrundbild hinter der News-Seite und hinter Menüs/Ordnern weichgezeichnet wird, ist unter *Lumi-Einstellungen* einstellbar.
- **App-Drawer:** nach oben wischen zeigt alle Apps, mit lokaler Suche (keine Google-Suche). Enter startet den ersten Treffer. Apps lassen sich direkt aus dem Drawer auf den Homescreen ziehen.
- **VPN-Anzeige:** im Kopfbereich gegenüber vom Wetter, die Uhr steht in der Mitte. Mit [VPN Warden](https://github.com/0eiki0/VPN-Warden) zeigt sie Status (Geschützt, Teilweise geschützt, Verbinde, Internet gesperrt, Nicht verbunden), Verbindung, Netz und Datenrate des Tunnels; dafür einmal unter *Lumi-Einstellungen → VPN-Anzeige* den Zugriff erlauben. Ohne VPN Warden nur, ob irgendein VPN aktiv ist, und die Datenrate des ganzen Geräts. Die Datenrate lässt sich dort abschalten, sie wird dann auch nicht gemessen. Tippen öffnet VPN Warden.
- **Wetter:** links oder rechts, Schriftgröße 80–160 % (*Lumi-Einstellungen → Wetter → Darstellung*). Die VPN-Anzeige hat einen eigenen Regler.
- **Aktualisierung einstellbar:** Wetter alle 15 min bis 3 h, Standort fürs Wetter jedes Mal oder höchstens alle 30 min bis 6 h, VPN-Anzeige alle 1 bis 10 Sekunden (nach 15 Sekunden auf dem Homescreen seltener).
- **Benachrichtigungen am Icon:** ein Punkt oder die Anzahl offener Benachrichtigungen, auch an Ordnern (Summe). Farbe und Stil einstellbar unter *Lumi-Einstellungen → App-Symbole* (Farbe des App-Icons, Systemfarbe, Vorgaben oder eigene Farbe). Braucht einmalig den Benachrichtigungszugriff. Bei nicht aus dem Play Store installierten Apps verlangt Android vorher unter *App-Info → ⋮ → Eingeschränkte Einstellungen zulassen* eine Freigabe.
- **Apps umbenennen:** lange auf eine App drücken → „Umbenennen“. Der eigene Name gilt überall (Homescreen, Ordner, Drawer, Suche); „Zurücksetzen“ stellt den Originalnamen wieder her. Eigene Namen aus Lawnchair werden beim Import übernommen.

## Bedienung

| Geste | Aktion |
|---|---|
| Nach oben wischen | Alle Apps |
| Nach unten wischen | Benachrichtigungen |
| Nach rechts wischen | News-Seite |
| Lange auf freie Fläche drücken | Widget hinzufügen / Widgets bearbeiten / Hintergrund / Einstellungen |
| Lange auf App/Ordner drücken | Menü (Shortcuts, umbenennen, entfernen, App-Info, Ordner auflösen) |
| Lange drücken und ziehen | Verschieben; auf eine App = Ordner; an den Rand = Seite wechseln |
| Im Ordner lange drücken und ziehen | Ordner blendet sich aus, App an beliebige Stelle legen |
| Lange auf App drücken (Drawer) | Shortcuts, zum Homescreen, umbenennen, ausblenden, deinstallieren |
| Im Drawer lange drücken und ziehen | Drawer schließt sich, App an beliebige Stelle, in einen Ordner oder ins Dock legen |
| Auf die Uhr tippen | Wecker |
| Auf das Datum tippen | Kalender |
| Auf das Wetter tippen | 5-Tage-Vorhersage zeigen und Wetter aktualisieren |

## Installation

1. `LumiLauncher.apk` aufs Handy kopieren und öffnen. Dafür musst du „Unbekannte Apps installieren“ für die Dateien-App oder den Browser erlauben.
   Alternativ per USB-Debugging:
   ```bash
   adb install LumiLauncher.apk
   ```
2. Die App **„Lumi-Einstellungen“** öffnen, auf **„Als Standard festlegen“** tippen und *LumiLauncher* wählen.
3. In den Einstellungen unter *Wetter* einen Ort suchen oder „Aktuellen Standort verwenden“ einschalten.
4. Optional: Unter *Von anderem Launcher übernehmen* die Lawnchair-Sicherung auswählen.

Zurück zum Pixel Launcher geht es jederzeit unter *Einstellungen → Apps → Standard-Apps → Start-App*.

## Automatische Updates

LumiLauncher prüft alle 6 Stunden die [GitHub-Releases](https://github.com/0eiki0/LumiLauncher/releases) und lädt eine neuere Version, sobald du auf dem Homescreen bist, und installiert sie, wenn der Bildschirm aus ist (spätestens nach einem Tag auf dem Homescreen). Ein- und ausschalten lässt sich das unter *Lumi-Einstellungen → Updates*. Dort kannst du auch von Hand nach Updates suchen.

- Einmalig braucht LumiLauncher die Berechtigung **„Unbekannte Apps installieren“**.
- Das **erste** Update musst du einmal bestätigen. Danach ist LumiLauncher selbst als installierende App eingetragen, und Android installiert weitere Updates ohne Nachfrage.
- Die heruntergeladene APK wird vor der Installation geprüft: richtiges Paket, höhere Version, gleicher Signaturschlüssel.

### Neue Version veröffentlichen

**Per Knopf (am einfachsten, auch in der GitHub-App):** *Actions → Release-APK bauen → Run workflow*, die neue Version eintragen (z. B. `1.2.0`) und starten. Der Workflow führt die Tests aus, baut die signierte APK aus dem aktuellen Stand von `main`, legt das Release an und hängt `LumiLauncher-1.2.0.apk` an. Eine Version, die es schon gibt oder die nicht höher ist als die letzte, lehnt er ab.

**Oder von Hand:** Unter *Releases → Draft a new release* einen Tag wie `1.2.0` anlegen und veröffentlichen. Derselbe Workflow baut dann die APK und hängt sie an.

Die Apps auf den Handys finden das Update beim nächsten Prüfen.

Vor dem ersten Release müssen unter *Settings → Secrets and variables → Actions* diese Secrets angelegt sein:

| Secret | Inhalt |
|---|---|
| `LUMI_KEYSTORE_BASE64` | Der Signaturschlüssel als Base64-Text |
| `LUMI_KEYSTORE_PASSWORD` | Das Passwort des Schlüssels |
| `LUMI_KEY_ALIAS` | optional, Standard `androiddebugkey` |
| `LUMI_KEY_PASSWORD` | optional, Standard wie `LUMI_KEYSTORE_PASSWORD` |

Den Schlüssel gut aufbewahren: Mit einem anderen Schlüssel signierte Versionen lassen sich nicht als Update installieren.

## Sicherung und Umzug

Unter *Lumi-Einstellungen → Sicherung* lässt sich der Homescreen als JSON-Datei sichern und wieder
einspielen: Raster, Seiten, Dock, Ordner, eigene App-Namen, ausgeblendete Apps und alle Einstellungen.
Nicht enthalten sind Widgets und Android-Berechtigungen.

**Neuer Paketname:** Ab Version 1.1.0 heißt das Paket `de.lumilauncher` statt `com.minimal.launcher`.
Für Android ist das eine neue App. Die letzte Version unter dem alten Namen erkennt das Update,
speichert vor der Installation automatisch eine Sicherung in *Download* und installiert die neue App
daneben. Die neue App bietet beim ersten Start an, diese Sicherung zu übernehmen. Danach die neue App
als Standard-Launcher festlegen, Widgets und Berechtigungen neu einrichten und die alte App deinstallieren.

## Selbst bauen

Voraussetzungen: Android Studio oder JDK 17+ und Android SDK 37.2.

```bash
./gradlew assembleRelease
```

Die APK liegt danach in `app/build/outputs/apk/release/`. Sie ist mit dem Debug-Schlüssel signiert, damit sie sich direkt installieren lässt.

## Projektstruktur

```
app/src/main/java/com/minimal/launcher/
  MainActivity.kt          Homescreen-Activity (HOME-Intent), Widget-Host
  Prefs.kt                 alle Einstellungen
  apps/AppRepository.kt    installierte Apps, Icons, Shortcuts
  home/                    Raster-Modell (Seiten, Dock, Ordner), Speicherung, Lawnchair-Import
  weather/                 Open-Meteo-Wetter, Ortssuche, Standort
  news/                    RSS-/Atom-Parser, Feeds, Titelbilder, Gesehen-Liste, Lese-Ansicht
  widgets/                 Android-Widget-Host (AppWidgetHost)
  ui/                      Homescreen, Drawer, News, Wetter, VPN-Anzeige, Widgets
  vpn/                     VPN-Status (VPN Warden oder Android) und Datenrate
  settings/                Einstellungs-Activity
```

## Tests

```bash
./gradlew testDebugUnitTest
```

Den Import und die Screenshots kannst du mit einer eigenen Sicherung prüfen (die Datei wird nicht ins Projekt kopiert):

```bash
./gradlew testDebugUnitTest -Plawnchair.backup=/pfad/zur/Sicherung.lawnchairbackup -Pshots.dir=/tmp/shots
```

## Grenzen

- Die Übersicht der zuletzt genutzten Apps („Recents“) bleibt beim Pixel fest im System und lässt sich von keinem anderen Launcher ersetzen.
- App-Shortcuts beim langen Drücken erscheinen erst, wenn LumiLauncher der Standard-Launcher ist.
- Widgets aus Lawnchair werden nicht übernommen, weil sie an Lawnchair gebunden sind. Füge sie neu hinzu: Sie erscheinen auf Seite 1 im Bereich von Uhr und Wetter.
