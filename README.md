# Helm

One cockpit for Android car head units. Map with spoken turns, music, calls, messages and your dashboard share one screen, so there is nothing to switch between while driving.

**[Download the APK (Helm 2.2.0, 2.7 MB)](dist/Helm-2.2.0.apk)**

![All 8 themes](docs/themes.png)

| | |
|---|---|
| **Map** | Live map in your theme's colours, search, fuel and parking nearby, a choice of routes, stops on the way, toll-free routes, spoken turns, rerouting. Save the streets around you to have them without internet. Or let Google Maps guide in the background, with its live traffic, while Helm shows its turns |
| **Voice** | Say it in Hindi or English: "Take me home", "केसरिया चलाओ", "Call Mum", "Tell Mum when I'll reach". Works with every part of Helm |
| **Music** | Controls whichever player is on: album art, seek, queue, switch between players. Learns your most played songs and starts any of them with one tap. Pin songs, albums and playlists next to them |
| **Phone** | Answer from any screen, dial your people in two taps, have messages read aloud, send quick replies, share your arrival time. SOS shows where you are and gets 112 ready to call |
| **My car** | Trips, km, fuel, mileage and service reminders. Remembers where you parked by itself. Up to four drivers, each with their own themes, songs, places and people |
| **Board** | Your own pages of widgets, moved and resized by hand |
| **Themes** | 8, each with its own material, speedometer, type and map |
| **Languages** | English and हिन्दी, on screen and in the spoken turns |

- [Install it on your unit](docs/INSTALL.md)
- [Research, requirements and driver-safety rules](docs/REQUIREMENTS.md)

## Build and test

Needs JDK 17 and the Android SDK (platform 37, build tools 36.0.0), with its path in `local.properties`.

```powershell
.\gradlew.bat :app:assembleRelease
```

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Add `"-Proborazzi.test.record=true"` to the test command to save a picture of every theme, space, screen shape and panel in `app/build/shots`.

## Where things are

| Folder | What it holds |
|---|---|
| `data` | The saved setup, the widget grid and the ready-made layouts |
| `map` | Map tiles and drawing, search, routes and turn-by-turn guidance |
| `system` | GPS and trip, music, calls and messages, apps, weather, volume and brightness |
| `talk` | Listening, understanding what was said, and doing it |
| `theme` | Colours, map colours, fonts, materials and backgrounds |
| `ui` | The cockpit and its spaces, widgets, gauges, clocks, settings and first-time setup |

**Adding a theme:** add one `HelmTheme(...)` entry to `Themes` in `theme/Theme.kt`. The gallery, the screenshots and the contrast test pick it up by themselves.

**Adding a text:** write it in English where it is shown, then add its line to `data/Hindi.kt`. A test fails while one is missing.

**Releasing a new version:** raise `versionCode` and `versionName`, build it with the key in `signing.properties`, and attach the APK to a GitHub release tagged like `v2.3.0`. Helm looks there once a day and tells the driver.

**Renaming the app:** change `app_name` in `res/values/strings.xml`. Leave `applicationId` alone once people have installed it.

Fonts are under the SIL Open Font License; the licence texts are in `app/src/main/assets/licenses`. Weather data by [Open-Meteo](https://open-meteo.com). Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors, with tiles by [OpenFreeMap](https://openfreemap.org), search by [Photon](https://photon.komoot.io) and routes by [OSRM](https://project-osrm.org) and, without tolls, [Valhalla](https://valhalla.openstreetmap.de). These are free community servers: see [what leaves the unit](docs/REQUIREMENTS.md#what-leaves-the-unit) before a large release.
