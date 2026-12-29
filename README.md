# Dashscape

One cockpit for Android car head units. Map with spoken turns, music, calls, messages and your dashboard share one screen, so there is nothing to switch between while driving.

**[Download the APK (Dashscape 2.11.0, 3 MB)](dist/Dashscape-2.11.0.apk)**

![The 11 premium themes](docs/themes-premium.jpg)

![The 14 modern themes](docs/themes-modern.jpg)

![The 8 signature and small-screen themes](docs/themes-new.png)

![The 8 classic themes](docs/themes.png)

| | |
|---|---|
| **Map** | Live map in your theme's colours, search, fuel and parking nearby, a choice of routes, stops on the way, toll-free routes, spoken turns, rerouting. Save the streets around you to have them without internet. Or let Google Maps guide in the background, with its live traffic, while Dashscape shows its turns |
| **Voice** | Say it in Hindi or English: "Take me home", "केसरिया चलाओ", "Call Mum", "Tell Mum when I'll reach". Works with every part of Dashscape. Add "Hey Dashscape", a free extra download of 10 MB, and you don't have to touch anything |
| **Way back** | A small round button floats over every other app and brings you back to Dashscape. "Hey Dashscape" does the same by voice |
| **On the road** | The road's speed limit and speed cameras where the map knows them, a reminder to take a break, music that gets louder with speed, and a question after what feels like a crash |
| **Music** | Controls whichever player is on: album art, seek, queue, switch between players. Learns your most played songs and starts any of them with one tap. Pin songs, albums and playlists next to them |
| **Phone** | Answer from any screen, dial your people in two taps, have messages read aloud, send quick replies, share your arrival time. SOS shows where you are and gets 112 ready to call |
| **My car** | Trips, km, fuel, mileage and service reminders. Tells you before insurance, PUC or licence run out and when the FASTag gets low. With a plug-in OBD2 adapter: engine warnings in plain words, real fuel use and the battery. A live engine page shows revs, heat, battery, fuel and fault codes, straight from [CarReadout](https://carreadout.pages.dev), its sister app (1.10.0 or later), without opening it. Remembers where you parked by itself. Up to four drivers, each with their own themes, songs, places and people |
| **Board** | Your own pages of widgets, moved and resized by hand |
| **Themes** | 41. Eleven premium ones, each a cockpit of its own, fourteen modern ones with cards, light and your own car in the picture, and eight more, each with its own layout, dial, buttons, menu bar, map and album art. Three are drawn for 480-pixel screens. Eight classics |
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

**Adding a theme:** add one `HelmTheme(...)` entry in `theme/Modern.kt` or `theme/Signature.kt`. Its `Look` picks the layout, menu bar, icons, buttons, bars, album art and movement; `theme/Look.kt` lists what there is. The gallery, the screenshots and the contrast test pick it up by themselves.

**Adding a text:** write it in English where it is shown, then add its line to `data/Hindi.kt`. A test fails while one is missing.

**Releasing a new version:** raise `versionCode` and `versionName`, build it with the key in `signing.properties`, and attach the APK to a GitHub release tagged like `v2.11.0`. Dashscape looks there every three hours, and every two minutes while it has no internet. It downloads the new one by itself, tells the driver while the car is parked, and hands it to Android when they tap Install. Attach the light Dashscape too, renamed to end in `-light.bin`: only the light Dashscape looks for that name, and older versions would take a second `.apk` by mistake. Pre-releases are never offered.

**"Hey Dashscape"** lives in a release of its own, `voice-1`, marked as a pre-release so nobody is told to update to it. `voice/pack.sh` makes its files. Dashscape only accepts the exact files listed in `WakePack.kt`, so don't replace them: a changed one needs a new number.

**Renaming the app:** change `app_name` in `res/values/strings.xml`. Leave `applicationId` alone once people have installed it.

Fonts are under the SIL Open Font License. "Hey Dashscape" is found on the unit by [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) and its GigaSpeech keyword model, both under the Apache License 2.0 (the model with a small repair). The licence texts are in `app/src/main/assets/licenses`. Speed limits and cameras come from OpenStreetMap through [Overpass](https://overpass-api.de). Weather data by [Open-Meteo](https://open-meteo.com). Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors, with tiles by [OpenFreeMap](https://openfreemap.org), search by [Photon](https://photon.komoot.io) and routes by [OSRM](https://project-osrm.org) and, without tolls, [Valhalla](https://valhalla.openstreetmap.de). These are free community servers: see [what leaves the unit](docs/REQUIREMENTS.md#what-leaves-the-unit) before a large release.
