# Helm: requirements and design rules

A home screen for aftermarket Android head units that puts map, music, calls and the dashboard in one place. Research done 25 Dec 2026.

## Who it is for

Drivers with a Teyes, Junsun, FYT, Topway, Joying or similar unit who find the stock launcher ugly, slow or rigid.

## What the hardware is really like

| Finding | What Helm does |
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
3. Google Maps only: Helm has its own map and spoken turns, and still shows the next turn of any other navigation app.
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
| Motion | 150–250 ms, no looping animation, no scrolling text |
| While moving | editing, theme design, search keyboard, phone keypad and setup are locked, and messages are read aloud instead of shown |

## One cockpit

| Part | Rule |
|---|---|
| Menu bar | Map, Music, Phone, Board, Apps, Talk, Settings. Always there, always in the same order |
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
| What the driver says | The speech service on the unit, usually Google's | Only after the microphone is tapped |
| Exact position, for the address | photon.komoot.io | When the driver opens SOS |
| The link that was shared | open.spotify.com | When the driver pins something from Spotify |
| Destination | The chosen navigation app | When the driver sets one in Settings and starts a trip |
| Nothing but the question itself | api.github.com | Once a day, to see if a newer Helm is out. Can be switched off |
| Position rounded to about 1 km | open-meteo.com | Only with weather switched on |

Calls, messages, people, trips and recent places stay on the unit. Trips and the parked car are also left out of Android's cloud backup. Messages are never written to storage.

**Before a large public release:** these map services are free community servers with fair-use limits and no guarantee.
Run your own copies or use a paid provider. The addresses are constants in `map/TileStore.kt` and `map/Route.kt`.

## Voice

| Rule | Why |
|---|---|
| Listens only after a tap or a press on the wheel | No microphone runs in the background |
| Meaning is worked out on the unit, by rules, not by an online AI | Free, quick, and nothing extra leaves the car |
| A message is read back and waits for a yes | A misheard word must not reach anybody |
| Emergency numbers are only dialled, never called | A misheard word must not call 112 |
| What isn't understood is never guessed at. Helm offers the map or the music instead | A wrong action while driving is worse than none |

## Scope of 2.2

**In:** home role, live map with search, routes and spoken turns, music with queue and player switching, calls and messages from any app,
8 themes that also colour the map, theme tweaks, 5 layouts for each of 3 screen shapes, grid editor with undo,
12 widgets including Android widgets, menu bar on either side, app drawer, driver side, media control, next-turn card,
GPS speed and trip, weather, parked-car saver, backup and restore, start apps on boot, setup assistant,
most played songs, route choice, stops, toll-free routes, saved map areas, update notice, English and Hindi,
voice control, another app's guidance behind Helm, automatic parking spot, pinned songs and playlists, SOS card, sharing the arrival time,
trips, fuel and service log, up to four drivers.

**Later:** live traffic on Helm's own map (no free source; Google Maps in the background has it), free conversation (needs a paid online AI), road speed limits, routes and search without internet, more languages, OBD and tyre pressure, picture-in-picture maps (needs the maker's signing key on most units),
steering-wheel remapping, sharing themes between users.
