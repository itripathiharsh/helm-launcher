# Helm: requirements and design rules

A home-screen replacement for aftermarket Android head units. Research done 25 Dec 2026.

## Who it is for

Drivers with a Teyes, Junsun, FYT, Topway, Joying or similar unit who find the stock launcher ugly, slow or rigid.

## What the hardware is really like

| Finding | What Helm does |
|---|---|
| 77% of sampled units really run Android 8.1–10, whatever they claim | Supports Android 7+ and is tested against 8.1. Never trusts the version string |
| The cheapest have 1 GB RAM and an OpenGL ES 2 GPU | No live blur, no video, no 3D. Backgrounds are painted once and reused |
| Some ROMs set a 1.5x font scale | Ignores the system font scale and offers its own size setting |
| Screens range from 800x480 to ultrawide and portrait | Three separate layout families, not one stretched layout |
| ROMs kill apps without warning when the ignition goes off | Settings are saved at once, with a second good copy |
| Some units drop notification access on low-RAM Android 8.1–10 | Music buttons fall back to hardware media keys |

## What drivers complain about in other launchers, and the answer here

1. Updates break things: small codebase, few dependencies, automated tests on every layout and theme.
2. Music card only works with some players: follows whichever app is really playing.
3. Google Maps only: any navigation app, with a next-turn card read from its own notification.
4. Setup lost: atomic saves, backup file, undo.
5. Paywalls and nags: none.
6. Too rigid or too complex: good presets first, drag-and-resize editor for those who want it.

## Driver-safety rules (tokens in code)

| Rule | Value |
|---|---|
| Smallest touch target | 76 dp |
| Gap between separate targets | 8 dp inside a control group, 16 dp or more between groups |
| Main text / secondary text | 32 / 24, never below 18 for labels |
| Speed and other glance text | 40 or larger |
| Contrast | text 7:1 or better, muted text 4.5:1 or better, checked by a unit test for every theme |
| Motion | 150–250 ms, no looping animation, no scrolling text |
| While moving | editing, theme design, search keyboard and setup are locked |

## Scope of 1.0

**In:** home role, 15 themes including day/night pairs, theme tweaks, 5 layouts for each of 3 screen shapes, grid editor with undo,
12 widgets including Android widgets, dock on either side, app drawer, driver side, media control, next-turn card,
GPS speed and trip, weather, parked-car saver, backup and restore, start apps on boot, setup assistant.

**Later:** OBD and tyre pressure, picture-in-picture maps (needs the maker's signing key on most units),
steering-wheel remapping, sharing themes between users.
