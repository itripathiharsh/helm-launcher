# Dashscape: requirements and design rules

A home screen for aftermarket Android head units that puts map, music, calls and the dashboard in one place. Research done 25 Dec 2026.

## Who it is for

Drivers with a Teyes, Junsun, FYT, Topway, Joying or similar unit who find the stock launcher ugly, slow or rigid.

## What the hardware is really like

| Finding | What Dashscape does |
|---|---|
| 77% of sampled units really run Android 8.1–10, whatever they claim | Supports Android 7+ and is tested against 8.1. Never trusts the version string |
| The cheapest have 1 GB RAM and an OpenGL ES 2 GPU | No live blur, no video. Backgrounds and map tiles are painted once and reused as pictures |
| Some ROMs set a 1.5x font scale | Ignores the system font scale and offers its own size setting |
| Screens range from 800x480 to ultrawide and portrait | Three separate layout families, not one stretched layout |
| ROMs kill apps without warning when the ignition goes off | Settings are saved at once, with a second good copy |
| Some units drop notification access on low-RAM Android 8.1–10 | Music buttons fall back to hardware media keys |

## What drivers complain about in other launchers, and the answer here

1. Updates break things: small codebase, few dependencies, automated tests on every layout and theme.
2. Music card only works with some players: follows whichever app is really playing.
3. Google Maps only: Dashscape has its own map and spoken turns, and still shows the next turn of any other navigation app.
4. Setup lost: atomic saves, backup file, undo.
5. Paywalls and nags: none.
6. Too rigid or too complex: one cockpit that needs no arranging, and a board of widgets for those who want one.
7. Jumping between apps: map, music, calls and messages share one screen, and what you are not looking at stays in the side panel.

## Driver-safety rules (tokens in code)

| Rule | Value |
|---|---|
| Smallest touch target | 76 dp |
| Gap between separate targets | 8 dp inside a control group, 16 dp or more between groups |
| Main text / secondary text | 32 / 24, never below 18 for labels |
| Speed and other glance text | 40 or larger |
| Contrast | text 7:1 or better, muted text 4.5:1 or better, checked by a unit test for every theme |
| Motion | 150–250 ms, no looping animation, no scrolling text. Three steps: All, Fewer, Off. With Off nothing moves by itself and everything is drawn flat |
| While moving | editing, theme design, search keyboard, phone keypad and setup are locked, and messages are read aloud instead of shown |

## One cockpit

| Part | Rule |
|---|---|
| Menu bar | Map, Music, Phone, Board, Apps, Talk, Settings. Always there, on the engine page too. Press and hold an icon and slide it to its new place; the order stays the same on every page and in every theme. Not while driving |
| Instrument panel | Clock, weather, speed. Never moves between Map, Music and Phone |
| Shelf in the panel | Shows the job you left: the song while on the map, the next turn while in the music |
| Calls | Come up over any screen |

## What leaves the unit

| What | Where it goes | When |
|---|---|---|
| Which map area is on screen | tiles.openfreemap.org | While the map shows an area that is not saved yet. Can be switched off |
| Search text and position rounded to about 100 m | photon.komoot.io | When the driver searches |
| Exact position, for places nearby | photon.komoot.io | When the driver opens Fuel, Parking and so on |
| Start, stops and destination | router.project-osrm.org, or valhalla1.openstreetmap.de with *Avoid tolls* on | When the driver asks for a route, or leaves it |
| Which area to save | tiles.openfreemap.org | When the driver saves the streets around the car |
| What the driver says | The speech service on the unit, usually Google's | Only after the microphone is tapped or "Hey Dashscape" is heard |
| Which square of about 5 km the car is in, never the exact position | overpass-api.de | While driving, once per square every 45 days, for speed limits and cameras. Off with both switches, or with *Download the map* |
| Exact position, for the address | photon.komoot.io | When the driver opens SOS |
| The link that was shared | open.spotify.com | When the driver pins something from Spotify |
| Destination | The chosen navigation app | When the driver sets one in Settings and starts a trip |
| Nothing but the question itself | api.github.com | Every three hours while open, to see if a newer Dashscape is out. Can be switched off |
| Nothing but the download itself | github.com | When a newer Dashscape is out (can be switched off), or the driver gets the "Hey Dashscape" extra |
| Nothing but the question itself | api.github.com | When the driver taps *Get it* for CarReadout. The browser then downloads it from github.com |
| Nothing but the question itself | github.com | When the driver taps *Download* for "Hey Dashscape". The file is only used if it is exactly the one this Dashscape was built for |
| Position rounded to about 1 km | open-meteo.com | Only with weather switched on |

Calls, messages, people, trips, car papers, the FASTag balance, car readings and recent places stay on the unit. The sound that "Hey Dashscape" listens to is checked on the unit and never kept. Trips and the parked car are also left out of Android's cloud backup. Messages are never written to storage.

**Before a large public release:** these map services are free community servers with fair-use limits and no guarantee.
Run your own copies or use a paid provider. The addresses are constants in `map/TileStore.kt`, `map/Route.kt` and `system/Roads.kt`.

## Voice

| Rule | Why |
|---|---|
| Listens only after a tap, a press on the wheel or "Hey Dashscape" | The microphone runs in the background only if the driver switched "Hey Dashscape" on, and Android shows it |
| "Hey Dashscape" steps aside for calls, voice typing and other recording | One microphone, and a call matters more |
| Meaning is worked out on the unit, by rules, not by an online AI | Free, quick, and nothing extra leaves the car |
| A message is read back and waits for a yes | A misheard word must not reach anybody |
| Emergency numbers are only dialled, never called | A misheard word must not call 112 |
| What isn't understood is never guessed at. Dashscape offers the map or the music instead | A wrong action while driving is worse than none |

## Looking after the driver

| Rule | Why |
|---|---|
| An unknown limit shows nothing. Two roads side by side with different limits show nothing either | A wrong number is worse than none |
| The lower of the road's limit and the driver's own counts | The driver's own is a promise to themselves |
| Camera warnings are off to begin with where the unit's clock says Germany, France or Switzerland | They are not allowed there |
| Reminders for papers come only while parked, at 30, 14, 7, 3, 2, 1 and 0 days, then weekly | Something can be done about it then, and it doesn't nag |
| *Notice a crash* is off to begin with, asks first, and only opens the emergency page | A pothole must never call 112 |
| The car reader only ever sends questions | Nothing in the car can be changed by mistake |
| The volume the driver picks is the starting point. Muted stays muted | Dashscape only adds and takes away its own steps |

## Scope of 2.6

**In:** home role, live map with search, routes and spoken turns, music with queue and player switching, calls and messages from any app,
42 themes that also colour the map, 34 of them with their own layout and 3 of those for 480-pixel screens, theme tweaks, 5 layouts for each of 3 screen shapes, grid editor with undo,
12 widgets including Android widgets, menu bar in your own order, any colour of your own, a slide sideways to the apps, app drawer, driver side, media control, next-turn card,
GPS speed and trip, weather, parked-car saver, backup and restore, start apps on boot, setup assistant,
most played songs, route choice, stops, toll-free routes, saved map areas, update notice, English and Hindi,
voice control, another app's guidance behind Dashscape, automatic parking spot, pinned songs and playlists, SOS card, sharing the arrival time,
trips, fuel and service log, up to four drivers, a button back from other apps, "Hey Dashscape", road speed limits and cameras, car papers and FASTag,
break reminder, volume by speed, car readings over OBD2, crash question, CarReadout suggested once and from *My car*.

**Later:** live traffic on Dashscape's own map (no free source; Google Maps in the background has it), free conversation (needs a paid online AI), routes and search without internet, more languages, tyre pressure, clearing engine codes, picture-in-picture maps (needs the maker's signing key on most units),
steering-wheel remapping, sharing themes between users.
