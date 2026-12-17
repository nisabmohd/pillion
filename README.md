# Pillion

Google Maps turn-by-turn and calls on your Hero motorcycle's console. Free, open source, no servers.

> **Unofficial. Not affiliated with Hero MotoCorp.** Built and tested on a Hero Xpulse 210; other
> Hero bikes with a Bluetooth console may work. Provided as is, without warranty. Keep your eyes on
> the road.

> **Modified version, 2026-12-15.** Based on [nisabmohd/pillion](https://github.com/nisabmohd/pillion) at `5e7bc6b`,
> for testing on a Hero Xpulse 200 4V. Changes: Spanish UI, Google Maps turns in Spanish, a diagnostic log
> (dev build only), and pairing lists every nearby device when no console is recognised. Same licence, GPL-3.0.

## How it works
1. Start a route in Google Maps (or from Pillion's Home / Work / Recent).
2. Pillion reads Google Maps' turn notification and sends each turn to your bike over Bluetooth.
3. Calls show on the console; answer or reject with the handlebar switch.

No internet permission, no account, no ads. Nothing leaves your phone.

## Install
Download the APK from Releases. On Android 13+, allow **restricted settings** for Pillion
(App info → ⋮) so it can read Google Maps turns.

## Support
Buy me a coffee · GitHub Sponsors · Star this repo.

## For contributors
Single-module Android app (Kotlin, Compose). Build with `./gradlew :app:assembleFossDebug` (`foss` = public app, `dev` = same + console bench).
Issues and pull requests are welcome.

Licence: GPL-3.0. Fonts: Racing Sans One, Inter, Rajdhani (OFL). Icons: Solar by 480 Design (CC BY 4.0).
