# SleepEQ

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0+-green.svg)](https://developer.android.com)

A lightweight, ad-free Android bedside music visualizer and Last.fm scrobbler for OLED screens. Built in Kotlin and Jetpack Compose for falling asleep to music with muted colors and no clutter.

---

## Features

- **OLED-friendly EQ visualizer:** Soft vertical bands driven live by microphone input, with four muted sleep palettes (**Ember**, **Lavender**, **Moss**, **Rose**) and sliders for intensity, saturation, and screen brightness.
- **Now Playing display:** Shows the current track and artist from Tidal (or other active media players).
- **Built-in Last.fm scrobbler:** Uses your own Last.fm API key and secret, tracks active playback time, queues failed scrobbles offline, and never stores your password.
- **Keep-alive foreground service:** Keeps the visualizer and scrobbler running together so aggressive Android skins don't kill them in the background.
- **Modular visualizers:** Built around a simple `VisualizerRenderer` interface so new styles can be added without touching audio or scrobbling code.

---

## Permissions

- **Microphone:** Live visualizer input (nothing is recorded or uploaded).
- **Internet:** Used only for Last.fm requests when connected.
- **Notification Access (optional):** Reads active track metadata from Tidal or other players.
- **Foreground Service & Wake Lock:** Keeps the app alive overnight.

---

## Build

Android SDK `35` (`minSdk = 26`), AGP `9.5.3`, Gradle `9.6.0`, Kotlin `2.4.0`.

```bash
gradle assembleDebug
```

---

## Author & License

Created by **Carlo Monjaraz-Tec** — [Apache 2.0](LICENSE).
