<div align="center">

<img src="docs/images/logo.svg" width="96" alt="LumiLauncher Logo">

# LumiLauncher

**Ein minimalistischer, akkuschonender Homescreen für Android.**<br>
Keine Werbung, kein Konto, keine Suchleiste im Weg.

[![Neueste Version](https://img.shields.io/github/v/release/0eiki0/LumiLauncher?label=Version&color=4c6ef5)](https://github.com/0eiki0/LumiLauncher/releases/latest)
![Android 13+](https://img.shields.io/badge/Android-13%2B-34a853)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff)
[![Lizenz: GPL-3.0](https://img.shields.io/badge/Lizenz-GPL--3.0-f08c00)](LICENSE)

[English](README.md) · **Deutsch**

### [⬇ Neueste APK herunterladen](https://github.com/0eiki0/LumiLauncher/releases/latest)

<img src="docs/images/de/home.webp" width="30%" alt="Homescreen mit Uhr, Wetter, VPN-Status und Apps">
<img src="docs/images/de/weather.webp" width="30%" alt="Wettervorhersage für fünf Tage">
<img src="docs/images/de/news.webp" width="30%" alt="News-Seite mit Schlagzeilen und Bildern">

<sub>Echte App-Oberfläche mit erfundenen Beispiel-Apps und -Nachrichten.</sub>

</div>

**Inhalt:** [Funktionen](#funktionen) · [Installation](#installation) · [Bedienung](#bedienung) · [Akku](#akku) · [Datenschutz und Berechtigungen](#datenschutz-und-berechtigungen) · [Updates](#updates) · [Sicherung](#sicherung) · [Häufige Fragen](#häufige-fragen) · [Entwicklung](#entwicklung) · [Lizenz](#lizenz)

## Funktionen

### Homescreen
- **Echtes Raster mit mehreren Seiten.** Apps bleiben genau dort, wo du sie ablegst, und Lücken bleiben frei. 3–7 Spalten, 3–9 Zeilen.
- **Dock** mit bis zu 6 Plätzen und einstellbarer Höhe.
- **Ordner:** eine App auf eine andere ziehen. Ordner lassen sich umbenennen, sortieren und auflösen.
- **Widgets:** jedes Android-Widget hinzufügen, verschieben, in der Höhe ändern und entfernen.
- **App-Symbole nach Wunsch:** Größe, Namen, einfarbige Icons, eigene App-Namen, ausgeblendete Apps.
- **Benachrichtigungen am Icon** als Punkt oder Zahl, Farbe frei wählbar.
- **Neue Apps** landen auf Wunsch sofort auf dem Homescreen oder nur in der App-Übersicht.
- **Verknüpfungen aus anderen Apps**, zum Beispiel eine Webseite aus Chrome.

### Auf einen Blick
- **Uhr und Datum** groß und schlank.
- **Wetter** von Open-Meteo, kostenlos und ohne Konto. Antippen zeigt die Vorhersage für fünf Tage.
- **News-Seite** links vom Homescreen: Schlagzeilen aus beliebigen RSS- und Atom-Feeds, mit Bildern. Standardmäßig siehst du nur, was du noch nicht gesehen hast. Voreingestellt sind Tagesschau, SPIEGEL und heise, auf Englisch BBC News. Alle sind austauschbar.
- **VPN-Anzeige:** zeigt, ob ein VPN aktiv ist. Zusammen mit [VPN Warden](https://github.com/0eiki0/VPN-Warden) auch Verbindung, Netz und auf Wunsch die Datenrate.

### Im Alltag
- **App-Übersicht** mit schneller, lokaler Suche. Enter öffnet den ersten Treffer.
- **Import aus Lawnchair:** Seiten, Positionen, Ordner, Dock und eigene Namen aus einer `.lawnchairbackup`-Datei.
- **Deutsch und Englisch.** Lumi richtet sich nach der Sprache deines Handys, oder du legst sie in den Einstellungen fest.
- **Sicherer Start:** Nach mehreren Abstürzen startet Lumi ohne Widgets und, falls das nicht hilft, mit einer einfachen Notfall-Seite. Auch dort findest du alle deine Apps.

<p align="center">
  <img src="docs/images/de/folder.webp" width="30%" alt="Geöffneter Ordner">
  <img src="docs/images/de/settings.webp" width="30%" alt="Einstellungen für Raster und Dock">
</p>

## Installation

**Du brauchst** ein Handy mit Android 13 oder neuer. Lumi wird für das Pixel 10 entwickelt; andere Geräte sollten funktionieren, werden aber nicht regelmäßig getestet.

1. Lade die APK aus dem [neuesten Release](https://github.com/0eiki0/LumiLauncher/releases/latest) herunter und öffne sie. Android fragt, ob dein Browser oder deine Dateien-App unbekannte Apps installieren darf.
2. Öffne die **Lumi-Einstellungen**, tippe auf **Als Standard festlegen** und wähle *LumiLauncher*.
3. Optional: unter **Wetter** einen Ort wählen, unter **News** deine Quellen aussuchen oder unter **Von Lawnchair übernehmen** deine Sicherung einlesen.

**Zurück** geht es jederzeit in den Android-Einstellungen: *Apps → Standard-Apps → Start-App*.

## Bedienung

| Geste | Aktion |
|---|---|
| Nach oben wischen | Alle Apps |
| Nach unten wischen | Benachrichtigungen |
| Auf der ersten Seite nach rechts wischen | News |
| Lange auf eine freie Stelle drücken | Widgets, Hintergrund, Einstellungen |
| Lange auf App oder Ordner drücken | Menü: Shortcuts, umbenennen, entfernen, App-Info |
| Lange drücken und ziehen | Verschieben; auf eine App ergibt einen Ordner; an den Rand wechselt die Seite |
| Auf Uhr / Datum / Wetter tippen | Wecker / Kalender / Vorhersage |

## Akku

Lumi soll nichts tun, solange du es nicht ansiehst:

- **Keine geplanten Hintergrundaufgaben:** kein Wecker, keine regelmäßigen Aufgaben, keine dauerhafte Ortung.
- **Wetter und VPN-Anzeige** aktualisieren sich nur, wenn der Homescreen zu sehen ist.
- **Der Browser** startet erst, wenn du einen Beitrag öffnest.
- **Benachrichtigungspunkte** sind die Ausnahme: Android weckt Lumi bei neuen Benachrichtigungen kurz. Wer das nicht möchte, schaltet sie aus.

Noch mehr sparst du mit einem festen Ort fürs Wetter und abgeschalteter VPN-Datenrate.

## Datenschutz und Berechtigungen

Es gibt keine Werbung, keine Nutzungsanalyse und kein Konto. Anordnung und Einstellungen bleiben auf deinem Handy, außer du exportierst eine Sicherung oder die Gerätesicherung von Android ist eingeschaltet. Lumi verbindet sich mit:

| Dienst | Wofür | Was gesendet wird |
|---|---|---|
| Open-Meteo | Wetter, Ortssuche | Auf etwa 1 km gerundete Koordinaten oder der gesuchte Ort |
| Deine News-Quellen | Schlagzeilen und Bilder | Eine normale Anfrage an die eingeschalteten Quellen |
| GitHub | Update-Suche und Download | Eine normale Anfrage, keine persönlichen Daten |

Wie bei jeder Internetverbindung sehen diese Dienste deine IP-Adresse. Nutzt du deinen aktuellen Standort, ermittelt die Ortssuche von Android den Ortsnamen.

| Berechtigung | Wofür | Nötig? |
|---|---|---|
| Internet, Netzwerkstatus | Wetter, News, Updates | Ja |
| Ungefährer Standort | Wetter am aktuellen Ort | Optional |
| Benachrichtigungszugriff | Punkte am Icon; Lumi zählt Benachrichtigungen und speichert ihren Inhalt nicht | Optional |
| Unbekannte Apps installieren | Automatische Updates | Optional |
| Status von VPN Warden | Ausführliche VPN-Anzeige | Optional |

## Updates

Lumi sucht etwa alle 6 Stunden auf GitHub nach einer neuen Version, während du auf dem Homescreen bist, lädt sie und installiert sie, sobald der Bildschirm aus ist. Das erste Update musst du bestätigen, danach installiert Android ohne Nachfrage. Vor jeder Installation prüft Lumi Paket, Version und Signatur. Unter **Updates** kannst du das abschalten oder von Hand suchen.

## Sicherung

Unter **Sicherung** speicherst du Anordnung, Ordner, eigene Namen und alle Einstellungen in einer Datei und spielst sie später wieder ein. Widgets und Android-Berechtigungen sind nicht enthalten und müssen neu eingerichtet werden.

## Häufige Fragen

<details>
<summary><b>Die Benachrichtigungspunkte lassen sich nicht einschalten.</b></summary>

Android beschränkt diesen Zugriff bei Apps, die nicht aus dem Play Store kommen. Öffne die App-Info von Lumi, tippe auf **⋮** und lasse eingeschränkte Einstellungen zu. Versuche es dann noch einmal.
</details>

<details>
<summary><b>App-Shortcuts oder „Zum Startbildschirm hinzufügen“ funktionieren nicht.</b></summary>

Android erlaubt sie nur dem Standard-Launcher. Lege Lumi zuerst als Standard fest.
</details>

<details>
<summary><b>Kann Lumi die Übersicht der zuletzt genutzten Apps ersetzen?</b></summary>

Nein. Sie gehört zum Launcher des Systems und lässt sich von anderen Launchern nicht ersetzen.
</details>

<details>
<summary><b>Warum fehlen nach dem Import meine Lawnchair-Widgets?</b></summary>

Android bindet Widgets an den Launcher, in dem sie angelegt wurden. Füge sie in Lumi neu hinzu.
</details>

<details>
<summary><b>Ich nutze noch eine Version vor 1.1.0.</b></summary>

Mit 1.1.0 wurde der Paketname zu `de.lumilauncher`, für Android ist das eine neue App. Die alte Version speichert eine Sicherung in *Download* und installiert die neue App daneben. Übernimm die Sicherung, wenn die neue App es anbietet, lege sie als Standard fest und deinstalliere dann die alte.
</details>

## Entwicklung

Lumi ist in Kotlin mit Jetpack Compose geschrieben. Wie du es baust, testest und eine Version veröffentlichst, steht in [docs/DEVELOPMENT.de.md](docs/DEVELOPMENT.de.md).

Fehler gefunden oder eine Idee? [Schreib ein Issue](https://github.com/0eiki0/LumiLauncher/issues). Bei Abstürzen hilft der Bericht unter **Lumi-Einstellungen → Abstürze**. Schau ihn vorher durch, ob etwas Privates darin steht.

## Lizenz

LumiLauncher ist freie Software unter der [GNU General Public License v3.0](LICENSE). Du darfst sie nutzen, untersuchen, verändern und weitergeben. Wer eine geänderte Version weitergibt, muss deren Quellcode unter derselben Lizenz offenlegen.
