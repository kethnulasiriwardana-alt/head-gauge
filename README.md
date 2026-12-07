# Mitsubishi

A trip, fuel and service dashboard for Android car head units. It's software only: it uses the head unit's own GPS, with no OBD adapter or other hardware.

- **Drive**: six gauges for speed, fuel economy, trip cost, fuel level, accel/brake and outside temperature
- **0–100**: GPS performance timer for 0–100, 0–60, 80–120, 100–0 braking and 400 m, with personal bests
- **Trips**: logged automatically, with a driving score and a business or personal tag
- **Fuel**: fill-up log, real km/L from the full-tank method, and an alert when economy drops
- **Service and Docs**: reminders by distance or date, with repeating intervals
- **Day and night themes**: switch automatically at sunset, worked out from GPS

Stack: Kotlin, Jetpack Compose, Room (SQLite), Android LocationManager. It runs on Android 5 or newer and doesn't need Google Play Services.

---

## Build the APK without installing anything on your computer

### Option A: GitHub Actions (easiest)
1. Create a **private** repo on github.com and upload this folder, either by drag and drop or with `git push`.
2. Turn on the build. Either open a Codespace (Option B) and run `bash scripts/enable-cloud-build.sh` once,
   **or**, on github.com, choose **Add file → Create new file**, name it `.github/workflows/build-apk.yml`,
   paste in the contents of `cloud-setup/build-apk.yml`, and commit.
3. Open the **Actions** tab. The "Build APK" workflow runs on every push.
4. When it finishes, download **Mitsubishi-release** from the run's *Artifacts* section. Use the release build in the car: it's optimised and runs much more smoothly. The debug build is only for troubleshooting.

### Option B: GitHub Codespaces
1. On the repo page, go to **Code → Codespaces → Create codespace**.
2. In the terminal, install the Android SDK (first time only, takes a few minutes):
   ```bash
   bash scripts/setup-android.sh
   ```
   Optional: run `bash scripts/enable-cloud-build.sh` so future Codespaces do this automatically and GitHub builds on every push.
3. Build:
   ```bash
   bash gradlew assembleDebug
   ```
4. Right-click `app/build/outputs/apk/debug/app-debug.apk` and choose **Download**.

### Option C: Firebase Studio
1. At studio.firebase.google.com, choose **Import repo** and paste your GitHub repo URL.
2. On first open, `.idx/dev.nix` installs JDK 17 and the Android SDK.
3. In the terminal, run `bash gradlew assembleDebug`. If the SDK isn't there yet, run `bash scripts/setup-android.sh` first.

> GPS, CarPlay and the real screen behave differently in an emulator, so testing on the head unit itself is best.

---

## Install on the head unit
1. Copy the `.apk` to a USB drive and plug it in.
2. Open it with the unit's file manager. If asked, allow "Install unknown apps".
3. Open Mitsubishi and allow **Location** (and **Notifications** on newer units).
4. Optional: under **Settings → Allow auto-start at boot**, choose "Allow all the time" so logging starts with the car.

To update, install the new APK over the old one. Your data is kept.

---

## First-time setup in the app
1. **Settings**: enter your tank size, current odometer and fuel price, then tap Save.
2. **Fuel**: next time you fill up to full, log it as **Full tank**. After the *second* full fill-up, the app shows your real km/L.
3. **Service / Docs**: tap a preset (Oil change, Insurance…) and save it.

## How the numbers are worked out
| Gauge | Source |
|---|---|
| Speed | GPS (Doppler) speed, at the fastest rate the GPS chip supports (shown as HZ next to the GPS light) |
| Fuel economy | Real km/L from full-to-full fill-ups, adjusted live for speed band and harsh driving |
| Trip cost | Estimated litres for the trip × your fuel price |
| Fuel level | Tank size − fuel used since the last full fill-up (+ partial fills) |
| Accel / brake | Change in GPS speed; harsh events lower the score |
| Outside temp | Open-Meteo weather (needs internet; shows `--` offline) |

Trips start above 10 km/h and end after 5 minutes parked. A trip in progress is saved every 30 seconds, so cutting power at ACC-off doesn't lose it.

## Project layout
```
app/src/main/java/com/fortechz/apexdrive/
  data/       Room entities, DAOs, settings
  logic/      fuel maths, sunrise/sunset, dashboard values, weather
  tracking/   GPS service, trip detection, boot receiver
  ui/         theme (day/night), gauges, screens
```

The Anton font (`res/font/anton.ttf`) is under the SIL Open Font License.
