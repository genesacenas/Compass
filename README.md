# Compass

<p align="center">
  <img src="docs/dial-dark.png" width="30%" alt="Dial, dark theme">
  <img src="docs/dial-light.png" width="30%" alt="Dial, light theme">
  <img src="docs/sighting.png" width="30%" alt="Sighting view">
</p>

> A beginner-friendly Android app in plain Java. No Gradle, no IDE needed. Fork it, read it, change it.

A simple, clean Android compass written in **plain Java**, built **without Gradle**.
It is small on purpose, so you can read all of it, change things, and see what happens.

## Features

- Points to **magnetic north** or **true north** (tap the chip at the bottom)
- Switches to a **sighting compass** when you hold the phone upright, for aiming at distant landmarks
- Shows the **exact degrees** and the **cardinal direction** (16 points, e.g. "South-southeast")
- **Sensor status** (tap the triangle icon): accuracy, field strength, calibration tip
- **Haptic feedback**: a tick every 15°, a click at E/S/W, a strong click at North
- **Light and dark theme** (follows the phone, or choose in Settings)

Toolbar icons, left to right: **view mode** (Auto / Dial only / Sighting only), **sensor status**, **settings**.

## How it works, block by block

Think of the app as four blocks. Each takes an input and produces an output.

| # | Block | File | Input | Output |
|---|-------|------|-------|--------|
| 1 | Sensors | `CompassSensor.java` | phone sensors | heading(s) in degrees + "upright?" |
| 2 | True north | `DeclinationProvider.java` | approximate location | declination in degrees |
| 3 | Conductor | `MainActivity.java` | blocks 1 and 2 | heading + text for the view, haptics, buttons |
| 4 | Drawing | `CompassView.java` | heading, name, mode | the dial or ruler on screen |

Small helpers: `Direction.java` (angle maths, 320° → "Northwest") and `Prefs.java` (saved settings).

**Block 1** asks Android for the rotation vector sensor, turns it into a rotation matrix, and reads two headings from it:
the top edge of the phone (flat) and the back of the phone (upright). If the phone has no rotation sensor it builds the same matrix from the accelerometer and magnetometer.

**Block 2** uses `GeomagneticField` to find the gap between magnetic and true north for where you are:
`true = magnetic + declination`. It only needs an approximate location, so the permission is `ACCESS_COARSE_LOCATION`.

**Block 3** picks the right heading, adds the declination, smooths the number so it doesn't jitter, and passes it on.

**Block 4** draws everything with `Canvas`. Read `onDraw()` top to bottom.

## Project layout

```
AndroidManifest.xml          app name, permission, launcher activity
build.sh                     builds the APK without Gradle
src/com/bainamigo/compass/   the 6 Java files
res/layout/                  screen layouts (XML)
res/values/                  text, colours, themes
res/values-night/            makes the dark theme the default on dark-mode phones
res/drawable/                icons and the chip background
.github/workflows/           build.yml and release.yml
```

## Build it yourself

You need JDK 17+, the Android SDK (platform `android-34` and any recent `build-tools`), and `zip`.

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./build.sh
```

The APK appears at `build/Compass.apk`. Install it with `adb install -r build/Compass.apk`
or copy it to your phone.

`build.sh` calls these tools in order: `aapt2 compile`, `aapt2 link`, `javac`, `d8`, `zip`, `zipalign`, `apksigner`.
Every step is echoed, so you can run any of them by hand to see what it does.
Using Termux or a different layout? Set `ANDROID_JAR`, `AAPT2`, `D8`, `ZIPALIGN` and `APKSIGNER` to the tool paths.

## GitHub Actions

| Workflow | When it runs | What it does |
|----------|--------------|--------------|
| `build.yml` | push to `main`/`master`, pull requests, manual | builds the APK and uploads it as an artifact (Actions tab → run → Artifacts) |
| `release.yml` | you push a tag starting with `v` | builds the APK and publishes `Compass-<tag>.apk` as a GitHub release |

### Signing (so updates install over older versions)

Without a key, the workflows sign with a temporary debug key. That works for testing, but every build has a different signature, so Android refuses to update an older install. To use your own permanent key:

```bash
# 1. create a key once (keep the file and passwords safe, and never commit them)
keytool -genkeypair -keystore release.jks -alias compass -keyalg RSA -keysize 2048 -validity 10000

# 2. turn it into text
base64 -w0 release.jks > release.jks.b64        # on macOS: base64 -i release.jks
```

Then in your repo go to **Settings → Secrets and variables → Actions** and add:

| Secret | Value |
|--------|-------|
| `KEYSTORE_B64` | contents of `release.jks.b64` |
| `KEYSTORE_PASS` | the keystore password |
| `KEY_ALIAS` | `compass` (the alias you used) |
| `KEY_PASS` | the key password (can be the same as the keystore password) |

### Publishing a release

```bash
git tag v1.0.0
git push origin v1.0.0
```

The tag `v1.0.0` becomes the version name `1.0.0`. The version code is the workflow run number, which always goes up.

## Things to try (good first changes)

- **Colours**: edit `res/values/colors.xml`.
- **Haptic spacing**: in `MainActivity.tickHaptics()` change `15f` (and `24`) to tick every 10° or 30°.
- **Smoothing**: change `SMOOTHING` in `MainActivity` (smaller = calmer, larger = faster).
- **Tick density**: in `CompassView.drawDial()` change `a += 2` to `a += 5`.
- **Sighting width**: in `drawRuler()` change `w / 100f` to show more or fewer degrees.
- **Switch point**: in `CompassSensor.publish()` change `0.5f` / `0.6f` to change how upright the phone must be.
- **Landscape**: the app is locked to portrait to keep the maths simple. Try removing `screenOrientation` in the manifest and using `getWindowManager().getDefaultDisplay().getRotation()` with `SensorManager.remapCoordinateSystem()`.

## Notes

- Compasses are affected by metal, magnets, speakers and car bodies. If the status icon turns orange or red, move the phone in a figure-8.
- True north needs a location. If the phone has no recent location, it asks the network for one fix; until it arrives, 0° declination is used.

## License

MIT. See the [LICENSE](LICENSE) file.
