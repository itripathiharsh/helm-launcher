# Installing Dashscape on your head unit

You need `Dashscape-2.13.0.apk` and a USB stick. It takes about five minutes with the car parked.

**Looking for Helm?** Dashscape is Helm with a new name, since 2.9.0. It installs over Helm 2.1.0 or later as a normal update.

**Coming from 2.1.0 or later?** Install 2.13.0 over it. Everything stays.

**Coming from Helm 1.0.0 or 2.0.0?** Android won't install 2.13.0 over it, because Dashscape now has its own signing key. In the old Helm open **Settings > Backup** and tap **Save**, uninstall it, install 2.13.0, then tap **Load** on the same page.

## 1. Install

1. Copy the APK to a USB stick and plug it into the head unit.
2. Open the unit's file manager and tap the APK. If Android says installing is blocked, tap **Settings** on that message, allow the file manager to install apps, and go back.
3. Open **Dashscape**. The first page lists every switch Dashscape needs: tap **Turn on** next to each one, switch Dashscape on, and go back. Then follow the three short steps after it.

Some units ask for a password before installing. It is usually in the seller's listing or the manual.

## 2. Make it the home screen

On the first setup page, tap **Turn on** next to *Open Dashscape with the car*, choose **Dashscape**, then **Always**.
**Then leave the ignition on for about 15 seconds.** Many units only write this choice to storage after a short delay.

You can always go back: Android Settings > Apps > Default apps > Home app.

## 3. Music, calls and messages

Tap **Turn on** next to *Music, calls and messages*, find **Dashscape** in the list and switch it on.

**If the switch is greyed out** (Android 13 or newer): open Android Settings > Apps > Dashscape, tap the three dots in the corner,
choose **Allow restricted settings**, then try again.

Without this, the previous, play and next buttons still work, but Dashscape can't show songs, calls, messages or another app's next turn.

## 4. Voice

Tap **Turn on** next to *Voice*, then use the microphone in the menu bar. Settings > Voice lists what you can say and lets you choose Hindi or English.

Dashscape listens only after you tap, unless you add **Hey Dashscape** on the same page. It is an extra download of 10 MB, so it needs the internet once, from a phone's hotspot for example. After that it works without. Then you can say "Hey Dashscape" in any app: Dashscape comes to the front and listens. It needs *Appear on top* to come forward.

Did you use "Hey Dashscape" in 2.5.0 or older? It was part of the app then. After updating, Dashscape asks once if you want to download it again.
The microphone stays on for that, and Android shows its sign. The sound is only checked on the unit and never kept.

Dashscape can do everything Dashscape has a button for, and open any app, but it can't press buttons inside other apps.
Messages are never sent before you say yes or press send yourself, and 112 is never called without your tap.

## 5. Back from other apps

Tap **Turn on** next to *Appear on top* on the first setup page. A small round Dashscape button then floats over Spotify, YouTube and every other app.
Tap it to come back, hold it to talk, drag it where it doesn't bother you. Settings > Apps switches it off. It needs Android 8 or newer. Android hides every floating button inside its own settings and while it asks for a permission.

## 6. Your car (optional)

- **Papers:** Settings > My car. Enter the dates of insurance, PUC, licence and registration once, and the FASTag balance.
- **Car reader:** plug a Bluetooth OBD2 adapter (ELM327) into the socket under the dashboard and switch the ignition on. Pair it in Android's Bluetooth settings, often with the code 1234 or 0000, then choose it under Settings > My car > *Plug-in car reader*. Adapters that only work with Wi-Fi or with iPhones don't work. Dashscape only reads the car and never changes anything in it.
- **On the road:** Settings > Driving has the road's speed limit, speed cameras, breaks, louder at speed, and *Notice a crash*, which is off until you switch it on.

*Notice a crash* is new and has not been proven in real crashes. A deep pothole may set it off and it can miss a real one, so never rely on it alone.

## Updates

Dashscape looks for a new version while it is open and has internet, and downloads it by itself (about 3 MB). A popup then says so while the car is parked: tap **Install**. The first time, Android asks you to allow Dashscape to install apps: switch it on and go back. Your setup, places and songs stay.

Later is fine too: Settings > Setup shows the new version until you install it. **Check now** there looks at once, and **Update by itself** switches it all off. Nothing is installed before you tap. Version 2.10.0 and older look only once a day and can miss a release, so install 2.13.0 by hand one last time.

## If something doesn't work

| What you see | What to do |
|---|---|
| "App blocked to protect your device" while installing | In some countries Google Play Protect stops every app from a file that can read notifications, which Dashscape needs for songs, calls and messages. Install `Dashscape-2.13.0-light.apk` instead: it leaves those out and keeps the rest. Leave Play Protect on. With a computer you can install the full Dashscape, see *From a computer* below |
| "This unit didn't install the update" | Tap **Use the browser**, or install the new APK from a USB stick like the first time |
| The factory launcher comes back after a restart | Set Dashscape as home again and wait 15 seconds before switching off. Some firmwares have their own launcher setting, often under Car settings or Factory settings. If yours forces its own launcher, use command 2 below |
| It says "No GPS signal" | Check that the GPS antenna is plugged in and has a view of the sky. The first fix can take a few minutes |
| Speed is a little lower than the dashboard | Normal: car speedometers read high. Settings > Driving > *Match my dashboard* |
| No internet in the car | Save the streets at home over Wi-Fi: Settings > Navigation > *Streets without internet*. New routes and searches still need internet |
| Dashscape is in the wrong language | Settings > Home screen > *Language* |
| The map stays empty | The unit needs internet the first time it shows an area. Check that Settings > Navigation > *Download the map* is on |
| Turns are not spoken | The unit needs a text-to-speech voice. Install *Speech Services by Google*, then check Settings > Navigation > *Spoken turns* |
| I prefer Google Maps or Waze | Settings > Navigation > *Navigation app*. Open Google Maps once by itself first and answer its questions. With *Stay in Dashscape* on, it guides in the background and Dashscape shows its turns. This needs step 3 |
| The navigation app stays in front | It is asking something, such as which route to take or its first-time questions. Answer once. *Appear on top* on the first setup page has to be on too |
| The microphone does nothing | The unit needs a speech service. Install *Speech Services by Google* or the Google app, then check Settings > Voice |
| Voice hears the wrong words | Settings > Voice > *I speak*. A microphone near the driver helps more than anything else |
| "Hey Dashscape" doesn't react | Say it in English, a little slowly, with the music lower. Check that Settings > Voice > *Hey Dashscape* is on. Android may stop it after a restart until Dashscape has been on the screen once |
| The Dashscape button doesn't show over other apps | Allow *Appear on top* on the first setup page, and check Settings > Apps > *Dashscape button over other apps* |
| No speed limit is shown | The road's limit isn't on OpenStreetMap yet, which is true for many roads in India. Anyone can add it at openstreetmap.org |
| The car reader doesn't answer | Ignition on, adapter pressed in fully, and no other app connected to it. Pair it again in Android if its light doesn't blink |
| Buttons too small or too big | Settings > Home screen > *Button size* |
| Anything feels slow | Settings > Home screen > *Animations* > **Off**. *Speed check* on the same page shows how many pictures a second your unit manages and which setting suits it. Command 4 below helps too |
| Brightness slider only dims Dashscape | Settings > Setup > *Screen brightness* > Allow |
| Day and night theme don't follow the headlights | Only some units tell apps about the headlights. The others switch at sunrise and sunset, or by hand in *Quick controls* |
| You arranged something you don't like | Press and hold the board, then **Undo** |

## From a computer (optional)

Some firmwares hide the screens above. If yours allows USB or Wi-Fi debugging, these do the same job:

```powershell
adb install -r Dashscape-2.13.0.apk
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

**Good to know:** slide a finger sideways to open your apps. To go back, slide again from a free spot between the apps, or tap the menu bar. On the map, start at the edge of the screen. Press and hold an icon in the menu bar, then slide it to the place you want. Settings > Themes > **Make it yours** has a wheel for any colour you like.

## Backup

Settings > Backup > **Save** writes one small file with your themes, layouts, places, drivers, songs, trips and fuel. **Load** brings it back, also on another unit.
Save one before a firmware update or a factory reset.

## Publishing or sharing your own build

Updates only install over a version signed with the same key. Dashscape's key is in the `keystore` folder and its password in `signing.properties`.
Neither is in Git, so **copy both to a safe place**: without them no update will ever install over the Dashscape people already have.

If you start your own version of Dashscape, make your own key once:

```powershell
keytool -genkeypair -v -keystore helm.jks -alias helm -keyalg RSA -keysize 4096 -validity 10000
```

Then create `signing.properties` in the project folder. Git ignores both. Without that file the build uses the computer's Android debug key, which is fine for trying it out.

```
storeFile=helm.jks
storePassword=...
keyAlias=helm
keyPassword=...
```

Changing the key later means uninstalling first, so save a backup in Dashscape before you switch.

If you plan to charge for the app, check the weather service's terms first: Open-Meteo's free service is for non-commercial use.
