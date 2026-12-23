<div align="center">

<img src="docs/images/logo.svg" width="96" alt="LumiLauncher Logo">

# LumiLauncher

**A minimalist, battery-friendly home screen for Android.**<br>
No ads, no account, no search bar in the way.

[![Latest release](https://img.shields.io/github/v/release/0eiki0/LumiLauncher?label=release&color=4c6ef5)](https://github.com/0eiki0/LumiLauncher/releases/latest)
![Android 13+](https://img.shields.io/badge/Android-13%2B-34a853)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-f08c00)](LICENSE)

**English** · [Deutsch](README.de.md)

### [⬇ Download the latest APK](https://github.com/0eiki0/LumiLauncher/releases/latest)

<img src="docs/images/en/home.webp" width="30%" alt="Home screen with clock, weather, VPN status and apps">
<img src="docs/images/en/weather.webp" width="30%" alt="Five-day weather forecast">
<img src="docs/images/en/news.webp" width="30%" alt="News page with headlines and pictures">

<sub>Real app interface with made-up sample apps and news.</sub>

</div>

**Contents:** [Features](#features) · [Installation](#installation) · [Gestures](#gestures) · [Battery](#battery) · [Privacy and permissions](#privacy-and-permissions) · [Updates](#updates) · [Backup](#backup) · [FAQ](#faq) · [Development](#development) · [License](#license)

## Features

### Home screen
- **A true grid with several pages.** Apps stay exactly where you put them, and gaps stay empty. 3–7 columns, 3–9 rows.
- **Dock** with up to 6 slots and adjustable height.
- **Folders:** drag one app onto another. Folders can be renamed, sorted and dissolved.
- **Widgets:** add any Android widget, then move it, change its height or remove it.
- **App icons your way:** size, labels, single-colour icons, custom names, hidden apps.
- **Notification badges** as a dot or a number, in a colour of your choice.
- **New apps** go straight to the home screen or only to the app drawer, as you like.
- **Shortcuts from other apps**, such as a web page added to the home screen from Chrome.

### At a glance
- **Clock and date** in a slim, large font.
- **Weather** from Open-Meteo, free and without an account. Tap it for the five-day forecast.
- **News page** to the left of the home screen: headlines from any RSS or Atom feed, with pictures. By default it only shows what you have not seen yet. BBC News is preset in English, Tagesschau, SPIEGEL and heise in German. All of them can be replaced.
- **VPN status:** shows whether a VPN is active. Together with [VPN Warden](https://github.com/0eiki0/VPN-Warden) it also shows the connection, the network and, if you like, the data rate.

### Everyday use
- **App drawer** with instant local search. Press Enter to open the first match.
- **Import from Lawnchair:** pages, positions, folders, dock and custom names from a `.lawnchairbackup` file.
- **English and German.** Lumi follows the language of your phone, or you choose one in the settings.
- **Safe start:** after repeated crashes Lumi starts without widgets and, if that does not help, with a simple emergency page. That page still lists all your apps.

<p align="center">
  <img src="docs/images/en/folder.webp" width="30%" alt="Open folder">
  <img src="docs/images/en/settings.webp" width="30%" alt="Settings for grid and dock">
</p>

## Installation

**You need** a phone with Android 13 or newer. Lumi is developed for the Pixel 10; other devices should work but are not tested regularly.

1. Download the APK from the [latest release](https://github.com/0eiki0/LumiLauncher/releases/latest) and open it. Android asks you to allow installing unknown apps for your browser or file manager.
2. Open **Lumi Settings**, tap **Set as default** and choose *LumiLauncher*.
3. Optional: pick a place under **Weather**, choose your feeds under **News**, or import your Lawnchair backup under **Import from Lawnchair**.

**Going back** is always possible in Android's settings: *Apps → Default apps → Home app*.

## Gestures

| Gesture | Action |
|---|---|
| Swipe up | All apps |
| Swipe down | Notifications |
| Swipe right on the first page | News |
| Long-press an empty spot | Widgets, wallpaper, settings |
| Long-press an app or folder | Menu: shortcuts, rename, remove, app info |
| Long-press and drag | Move; onto an app creates a folder; to the edge changes the page |
| Tap the clock / date / weather | Alarms / calendar / forecast |

## Battery

Lumi is built to do nothing when you are not looking at it:

- **No scheduled background jobs:** no alarms, no periodic background work, no permanent location tracking.
- **Weather and VPN status** are only refreshed while the home screen is visible.
- **The browser** is only started when you open an article.
- **Notification badges** are the exception: Android briefly wakes Lumi for new notifications. Turn badges off to avoid this.

To save even more, choose a fixed place for the weather and switch off the VPN data rate.

## Privacy and permissions

There are no ads, no analytics and no account. Your layout and settings stay on your phone, unless you export a backup or Android's own device backup is enabled. Lumi connects to:

| Service | What for | What is sent |
|---|---|---|
| Open-Meteo | Weather, place search | Coordinates rounded to about 1 km, or the place you search for |
| Your news feeds | Headlines and pictures | A normal request to the feeds you enabled |
| GitHub | Update check and download | A normal request, no personal data |

As with any internet connection, these services see your IP address. If you use your current location, Android's built-in geocoder looks up the place name.

| Permission | Needed for | Required? |
|---|---|---|
| Internet, network state | Weather, news, updates | Yes |
| Approximate location | Weather at your current location | Optional |
| Notification access | Badges; Lumi counts notifications and does not store their content | Optional |
| Install unknown apps | Automatic updates | Optional |
| VPN Warden status | Detailed VPN status | Optional |

## Updates

Lumi checks GitHub for a new version about every 6 hours while you are on the home screen, downloads it and installs it once the screen is off. You have to confirm the first update; after that, Android installs updates without asking. Package, version and signature are verified before every installation. You can turn this off or check manually under **Updates**.

## Backup

Under **Backup** you can save the layout, folders, custom names and all settings to a file and restore them later. Widgets and Android permissions are not included and have to be set up again.

## FAQ

<details>
<summary><b>I cannot turn on notification badges.</b></summary>

Android restricts this access for apps installed outside the Play Store. Open Lumi's app info, tap **⋮** and allow restricted settings. Then try again.
</details>

<details>
<summary><b>App shortcuts or "Add to home screen" do not work.</b></summary>

Android only allows them for the default launcher. Set Lumi as default first.
</details>

<details>
<summary><b>Can Lumi replace the recent apps screen?</b></summary>

No. It belongs to the system launcher and cannot be replaced by other launchers.
</details>

<details>
<summary><b>Why are my Lawnchair widgets missing after the import?</b></summary>

Android ties widgets to the launcher they were created in. Add them again in Lumi.
</details>

<details>
<summary><b>I am still using a version older than 1.1.0.</b></summary>

The package name changed to `de.lumilauncher` with 1.1.0, so Android treats it as a new app. The old version saves a backup to *Download* and installs the new app next to it. Import the backup when the new app offers it, set it as default, then uninstall the old one.
</details>

## Development

Lumi is written in Kotlin with Jetpack Compose. How to build it, run the tests and publish a version is described in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

Found a bug or have an idea? [Open an issue](https://github.com/0eiki0/LumiLauncher/issues). For crashes, please add the report from **Lumi Settings → Crashes**, after checking it for anything you would rather keep private.

## License

LumiLauncher is free software under the [GNU General Public License v3.0](LICENSE). You may use, study, change and share it. If you distribute a changed version, you must publish its source code under the same license.
