# Helm

A home screen for Android car head units: 15 themes, 5 layouts for 3 screen shapes, and big buttons that sit on the driver's side.

**[Download the APK (Helm 1.0.0, 2.4 MB)](https://github.com/itripathiharsh/helm-launcher/raw/main/dist/Helm-1.0.0.apk)**

![All 15 themes](docs/themes.png)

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

Add `"-Proborazzi.test.record=true"` to the test command to save a picture of every theme, layout and panel in `app/build/shots`.

## Where things are

| Folder | What it holds |
|---|---|
| `data` | The saved setup, the widget grid and the ready-made layouts |
| `system` | GPS and trip, music and next turn, apps, weather, volume and brightness |
| `theme` | Colours, fonts, shapes and backgrounds |
| `ui` | Home screen, widgets, gauges, clocks, app list, settings and first-time setup |

**Adding a theme:** add one `HelmTheme(...)` entry to `Themes` in `theme/Theme.kt`. The gallery, the screenshots and the contrast test pick it up by themselves.

**Renaming the app:** change `app_name` in `res/values/strings.xml`. Leave `applicationId` alone once people have installed it.

Fonts are under the SIL Open Font License; the licence texts are in `app/src/main/assets/licenses`. Weather data by [Open-Meteo](https://open-meteo.com).
