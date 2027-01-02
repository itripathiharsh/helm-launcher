# Sound DNA: research, design and limits

Written 31 December 2026, before the first line of sound code. Measurements were made on the real unit in the car, parked.

## 1. Short answer

It can be done for real, without root and without a new library. A normal app may put Android's own equalizer and limiter
over **everything Android plays** on this unit. This was measured at the speakers, not assumed.

It cannot be done for sound that never passes through Android (on many units that is FM radio), and Dashscape cannot
drive the unit's own sound chip. Both are said openly in the app.

## 2. What was measured on the unit

Test tones, the same loudness each time. "Mix" is a meter on Android's final mix. "Mic" is the unit's microphone hearing the car's speakers.

| Asked for | Tone | Change in the mix | Change at the mic |
|---|---|---|---|
| Equalizer, +6 dB at 60 Hz | 60 Hz | +5.5 dB | +5.9 dB |
| Equalizer, -6 dB at 3.6 kHz | 3.6 kHz | -5.6 dB | -5.8 dB |
| DynamicsProcessing, +6 dB under 85 Hz | 60 Hz | +6.1 dB | +6.1 dB |
| DynamicsProcessing, -6 dB, 2 to 7 kHz | 3.6 kHz | -6.1 dB | -6.7 dB |
| DynamicsProcessing on session 0 (all apps), +6 dB | 60 Hz | not measurable there (1) | +6.0 dB |
| DynamicsProcessing on session 0, no change asked | 1 kHz | - | +0.2 dB |
| Everything switched off again | all | 0.0 to 0.1 dB from the start | 0.0 to 0.1 dB, 1.3 dB at 3.6 kHz (2) |

1. Android places its meter before this effect, so only the microphone can hear it.
2. One reading per tone. The 3.6 kHz figure is the size of the uncertainty of the microphone method there.

Not measured yet: Bluetooth music from a phone, FM radio, CarPlay, USB playback, loudness limits near full volume.

## 3. The unit

| Fact | Value | How it is known |
|---|---|---|
| Platform | AC8257, Android 9, 1024 x 600 | read |
| Android mixer | 48 kHz, stereo, 32 bit | read |
| Effects offered | Equalizer (5 bands, +-15 dB), Bass Boost, Virtualizer, Loudness Enhancer, Dynamics Processing, Reverb, Visualizer | read |
| Virtualizer for car speakers | refused | asked |
| Maker's sound app | `com.hzbhd.ui.dsp`, 16 bands, +-8 dB, balance, delay | seen |
| Maker's sound service | gives other apps an empty handle | read from its code |
| Sound chips its software knows | BU32107, BU37534, TDA7719, AKM7738, AKM7739 | read from its code |
| Which of them is inside | **not known** | 16 bands suggests BU32107, not verified |
| Volume | the maker's service sets it to 0 when nothing plays and back when something does | seen in the log |

## 4. What Android allows

- `Equalizer`, `BassBoost` and others since Android 2.3, `DynamicsProcessing` since Android 9.
- An effect on session 0 covers the whole output mix. Google calls that deprecated, needs `MODIFY_AUDIO_SETTINGS` for it (granted without asking) and has kept it working. A maker may switch it off, so it is **tried on every unit**, never assumed.
- The other way, waiting for each player to announce its session, depends on the player doing so. It is not used.
- An effect lives as long as the app that made it. If Android closes Dashscape, the original sound is back by itself.
- Only one app controls a given effect at a time. When another one takes it, Android says so.

## 5. Compatibility

| Unit | Expected | State |
|---|---|---|
| AC8257, Android 9 (this one) | Full: 24 bands and limiter | **Measured** |
| Any unit with Android 9 or newer | Full, if the maker left session 0 on | Tried when switched on |
| Any unit with Android 7 to 8.1 | Basic: the bands its equalizer has, no limiter | Tried when switched on |
| TS10 / TS18, FYT (own app `com.syu.eq`), UIS7862, Allwinner | As above, by Android version | **Not tested**, no unit here |
| Sound chip of any maker | None. The maker's own sound screen can be opened | By design |

## 6. Design

```
 taste + experience + speakers ---> Tuning (plain Kotlin, no Android) ---> curve, headroom
                                                                              |
 SoundDna (state, saving, ramps, checks) <-- reads back <-- SoundBox: Dynamics | Bands | none
```

- **Tuning** knows no hardware. The same wish gives a different curve for different speakers.
- **SoundBox** is the only place that touches Android's effects. A new kind of hardware is one more SoundBox.
- **SoundDna** says *on* only after reading the values back from Android. Otherwise it says what is wrong.

States the driver can see: on, off (the curve is a preview), another app has the equalizer, this unit refuses.

## 7. Speakers

Android cannot tell how many speakers a car has. It is asked once, in four taps, and shown as "told by you".

| Set-up | Lowest notes | 45 to 100 Hz | Treble |
|---|---|---|---|
| A: 4 speakers | under 33 Hz taken away, nothing added up to 45 Hz | up to +4 dB | up to +5 dB |
| B: 4, subwoofer, amplifier | up to +6 dB | up to +6 dB | up to +5 dB |
| C: 6, tweeters, amplifier or DSP | the same without a subwoofer | up to +5 dB | up to +3.5 dB, tweeters are already bright |

An outside DSP is already tuned, so everything Dashscape adds is halved. More speakers never means more boost by itself.

These limits are cautious choices, not measurements of this car's speakers.

## 8. Safety

- Whatever is raised is first taken off the whole signal, so a boost can't push the sound over the top.
- On Android 9 and newer a limiter at -1 dB stands behind that.
- Changes glide over about a quarter of a second. Nothing jumps.
- The volume and the maker's sound settings are never touched.
- One tap brings back the original sound, and so does closing or uninstalling Dashscape.

## 9. Known limits

- No room echo, no fake surround: the unit refuses the virtualizer for speakers, and an echo would also sit on the navigation voice.
- The effect sits on all Android sound, so on spoken turns too.
- The maker's equalizer stays on underneath. For the cleanest result it should be on Flat.
- "Bass Boost" is not used, because its effect can't be predicted and it would add to the curve.
- No claim is made that a profile sounds *better*. That is for ears to decide.

## 10. Tested in the car

31 December 2026, parked, volume 24 of 52, speakers not yet told (so the careful curve was used). A separate small app played
the tones and listened, so every change came from Dashscape alone. Change at the microphone against the original sound, in dB,
average of two rounds; "curve" is what the engine worked out, less the headroom.

| Tone | Bass DNA | curve | Soothing, more bass | curve |
|---|---|---|---|---|
| 35 Hz | -4.9 | -8 | -5.1 | -8 |
| 60 Hz | -2.0 | 0 | -2.4 | 0 |
| 80 Hz | -0.6 | 0 | -1.1 | 0 |
| 125 Hz | 0.0 | -0.3 | -0.3 | 0 |
| 250 Hz | -3.4 | -4.1 | -2.5 | -2.8 |
| 1 kHz | -4.3 | -3.9 | -5.4 | -4.6 |
| 2 kHz | -3.6 | -3.5 | -8.3 | -5.4 |
| 4 kHz | -6.8 | -2.9 | -8.4 | -6.5 |
| 6 kHz | -3.4 | -2.7 | -5.9 | -6.5 |

- Up to 250 Hz the same sound measured twice agrees within 1 dB. From 1 kHz the car itself makes the microphone wander by 2 to 6 dB, so those rows show the direction, not the amount.
- The lowest notes were less exact than drawn. Android cuts the sound into slices and works in steps: 94 Hz wide with slices of 10 ms,
  47 with 20, 23 with 40. A first step that wide gave the bass at 60 Hz the setting meant for the rumble. A small model of this
  reproduces the readings of all three versions tried. The effect now uses 40 ms, and its bands end where Android's steps end.
- After that change, Bass DNA with voices two steps lower: 35 Hz -3.2 dB (the model said -3.2), 60 Hz +0.1, 80 Hz -0.1, 125 Hz +0.1, all three asked to stay at 0; 250 Hz -4.4.
- Off again: within 0.5 dB of the first reading up to 250 Hz.
- After the app was closed by force, Android removed the effect, started Dashscape again within a second, and the chosen sound was back.

Cost on the unit: Android's audio process takes about 4% of one of four cores while tones play with the effect on (measured with 20 ms
slices). The app's memory was 160 MB with it and 171 MB before, so no increase can be seen. The app grew by 49 KB. The page draws nothing
while nobody touches it; scrolling takes 15 ms a picture like every other page (77 before its glass was kept as pictures), dragging the
curve 45 to 75 ms a step (121 before).

Still to do, with the driver: music from an app by ear, Bluetooth, radio, USB, a restart of the unit, near full volume.

## 11. Sources

- [Equalizer](https://developer.android.com/reference/android/media/audiofx/Equalizer), [AudioEffect](https://developer.android.com/reference/kotlin/android/media/audiofx/AudioEffect), [DynamicsProcessing](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing), [Limiter](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing.Limiter)
- [Why equalizer apps are inconsistent](https://www.esper.io/blog/android-equalizer-apps-inconsistent)
- [Android's Visualizer source](https://android.googlesource.com/platform/frameworks/av/+/0ca0940321/media/libeffects/visualizer/EffectVisualizer.cpp)
- [FYT files with com.syu.eq](https://xdaforums.com/t/fyt-uis7862-s-tesla-style-units-768x1024-ui-asset-repack-project.4665690/)
- The unit itself, read only, 31 December 2026.
