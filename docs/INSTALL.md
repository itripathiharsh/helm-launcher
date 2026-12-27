# Installing Helm on your head unit

You need `Helm-1.0.0.apk` and a USB stick. It takes about five minutes with the car parked.

## 1. Install

1. Copy the APK to a USB stick and plug it into the head unit.
2. Open the unit's file manager and tap the APK. If Android says installing is blocked, tap **Settings** on that message, allow the file manager to install apps, and go back.
3. Open **Helm** and follow the four setup steps.

Some units ask for a password before installing. It is usually in the seller's listing or the manual.

## 2. Make it the home screen

On the last setup step, tap **Turn on** next to *Open Helm with the car*, choose **Helm**, then **Always**.
**Then leave the ignition on for about 15 seconds.** Many units only write this choice to storage after a short delay.

You can always go back: Android Settings > Apps > Default apps > Home app.

## 3. Song details and next turn

Tap **Turn on** next to *Song details and next turn*, find **Helm** in the list and switch it on.

**If the switch is greyed out** (Android 13 or newer): open Android Settings > Apps > Helm, tap the three dots in the corner,
choose **Allow restricted settings**, then try again.

Without this, the previous, play and next buttons still work, but Helm can't show the song or your next turn.

## If something doesn't work

| What you see | What to do |
|---|---|
| The factory launcher comes back after a restart | Set Helm as home again and wait 15 seconds before switching off. Some firmwares have their own launcher setting, often under Car settings or Factory settings. If yours forces its own launcher, use command 2 below |
| Speed says "Finding GPS" | Check that the GPS antenna is plugged in and has a view of the sky. The first fix can take a few minutes |
| Speed is a little lower than the dashboard | Normal: car speedometers read high. Settings > Driving > *Match my dashboard* |
| Buttons too small or too big | Settings > Home screen > *Button size* |
| Anything feels slow | Settings > Home screen > *Fewer animations*, and use command 4 below |
| Brightness slider only dims Helm | Settings > Setup > *Screen brightness* > Allow |
| Day and night theme don't follow the headlights | Only some units tell apps about the headlights. The others switch at sunrise and sunset, or by hand in *Quick controls* |
| You arranged something you don't like | Press and hold the home screen, then **Undo** |

## From a computer (optional)

Some firmwares hide the screens above. If yours allows USB or Wi-Fi debugging, these do the same job:

```powershell
adb install -r Helm-1.0.0.apk
```

```powershell
adb shell cmd package set-home-activity com.helm.launcher/com.helm.launcher.MainActivity
```

```powershell
adb shell cmd notification allow_listener com.helm.launcher/com.helm.launcher.system.HelmListener
```

```powershell
adb shell cmd package compile -m speed -f com.helm.launcher
```

The last one makes Android prepare the whole app in advance. Phones do this overnight while charging, but a head unit rarely gets the chance.

## Backup

Settings > Backup > **Save** writes one small file with your themes, layouts and places. **Load** brings it back, also on another unit.
Save one before a firmware update or a factory reset.

## Publishing or sharing your own build

The APK is signed with this computer's Android debug key, which is fine for installing it yourself. Before giving it to other people or putting it in
a store, make your own key **once** and keep a copy somewhere safe, because updates only install over a version signed with the same key:

```powershell
keytool -genkeypair -v -keystore helm.jks -alias helm -keyalg RSA -keysize 4096 -validity 10000
```

Then create `signing.properties` in the project folder. Git ignores both files.

```
storeFile=helm.jks
storePassword=...
keyAlias=helm
keyPassword=...
```

Changing the key later means uninstalling first, so save a backup in Helm before you switch.

If you plan to charge for the app, check the weather service's terms first: Open-Meteo's free service is for non-commercial use.
