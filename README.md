# Android Automotive Head Unit Launcher

Personal project, not affiliated with Toyota.

A Jetpack Compose Android Automotive (AAOS) launcher for a personal
head-unit demo: left app rail, three center cards (Drive Mode, Weather,
Now Playing), top status strip, and an interactive HVAC strip wired to
the Vehicle HAL via `CarPropertyManager`. The Pi image uses simulated
vehicle data.

The project demonstrates the AAOS *integration* surface: privileged-app
installation, Car API lifecycle, `callbackFlow` bridging from the VHAL
into Compose state, and driver distraction handling via
`CarUxRestrictionsManager`.

![Home screen running on AAOS](docs/screenshots/home.png)

*Home screen running on Android Automotive OS.*

## Reference UI

The dashboard is modeled after the in-car screen below:

- Top status bar with notification bell, brand pill, signal/carrier, BT,
  mic, location, clock
- Left app rail (Home, Nav, Music, Phone, Settings)
- Three primary cards: Drive Mode (brown), Weather (blue), Now Playing (green)
- Bottom HVAC strip with driver/passenger temp, seat heat, defrost, AUTO, fan, sync

## Architecture

```mermaid
flowchart LR
    subgraph launcherApp [app launcher - HOME APK]
        TopBar[TopStatusBar]
        AppRail[AppRail]
        Cards[3-up Cards]
        Hvac[HvacStrip]
        Scrim[UxRestrictionsScrim]
    end
    subgraph features
        DriveMode[feature drivemode]
        Media[feature media]
        Weather[feature weather]
        HvacFeat[feature hvac]
        AppRailFeat[feature apprail]
        TopStat[feature topstatus]
        UxFeat[feature uxrestrictions]
    end
    subgraph coreCar [core car]
        CarConn[CarConnectionManager]
        PropRepo[CarPropertyRepository]
    end
    Cards --> DriveMode
    Cards --> Media
    Cards --> Weather
    Hvac --> HvacFeat
    AppRail --> AppRailFeat
    TopBar --> TopStat
    Scrim --> UxFeat
    DriveMode --> PropRepo
    HvacFeat --> PropRepo
    UxFeat --> CarConn
    Media --> MediaSessionMgr[(MediaSessionManager)]
    Weather --> WxProvider[(weather-mock provider APK)]
    AppRailFeat --> PM[(PackageManager)]
    TopStat --> SysSvcs[(ConnectivityManager / BluetoothManager / LocationManager)]
    PropRepo --> CarConn
    CarConn --> Vhal[(Vehicle HAL via android.car)]
```

### Module layout

| Module                     | Type    | Purpose                                                                   |
|----------------------------|---------|---------------------------------------------------------------------------|
| `:app:launcher`            | apk     | HOME activity, immersive window, Hilt entry point, top-level composition  |
| `:core:car`                | lib     | `CarConnectionManager` + `CarPropertyRepository` Flow wrapper             |
| `:core:design`             | lib     | Toyota-flavored Material3 theme, `BigCard`, `LocalSpacing`                |
| `:feature:hvac`            | lib     | HVAC repo + ViewModel + `HvacStrip` composable                            |
| `:feature:drivemode`       | lib     | Gear + drive-mode card                                                    |
| `:feature:media`           | lib     | Live Now Playing card for the active MediaSession (Spotify, radio, BT)    |
| `:feature:weather`         | lib     | Weather card backed by mock ContentProvider                               |
| `:feature:apprail`         | lib     | Left rail (Home/Nav/Music/Phone/Settings/Apps) + All apps grid            |
| `:feature:topstatus`       | lib     | Top status strip (clock, connectivity, BT, mic, location)                 |
| `:feature:ev`              | lib     | EV battery widget + EV Charge Management screen (VHAL EV properties)       |
| `:feature:uxrestrictions`  | lib     | `CarUxRestrictionsManager` observer + driving banner                      |
| `:provider:weather-mock`   | apk     | Sibling APK exposing `content://com.oabdullo.weather/current`               |

## Build environment

- Android Studio Iguana / Hedgehog or newer
- AGP 8.5.2, Kotlin 1.9.24, JVM 17
- `compileSdk = 34`, `minSdk = 33`
- Gradle 8.13 via the committed wrapper (configured in [gradle/wrapper/gradle-wrapper.properties](gradle/wrapper/gradle-wrapper.properties))

Build with the wrapper (create `local.properties` with `sdk.dir=<path to Android SDK>`
if you're not using Android Studio):

```bash
./gradlew :app:launcher:assembleDebug
./gradlew :provider:weather-mock:assembleDebug
```

## Running on an AAOS emulator

You need a *userdebug* AAOS image (the `playstore` variant disallows
`adb root` which is required for the privileged-app install).

```bash
./tools/scripts/start-emulator.sh
```

This will:

1. `sdkmanager --install "system-images;android-34;android-automotive;x86_64"`
2. Create AVD `aaos_headunit` with the `automotive_1024p_landscape` profile
3. Boot the emulator with `-writable-system`
4. Wait for `sys.boot_completed`

Once it's up, install the launcher as a privileged app:

```bash
./tools/scripts/install-priv.sh
```

That script:

1. `adb root && adb remount`
2. Pushes the launcher APK to `/system/priv-app/HeadUnitLauncher/`
3. Pushes a privapp allowlist XML to `/etc/permissions/`
4. Installs the weather mock APK
5. Reboots
6. Sets the head-unit launcher as HOME via `cmd package set-home-activity`

Verify privileged permissions are granted:

```bash
adb shell dumpsys package com.oabdullo.launcher | grep -E 'granted=true|priv-app'
```

## Driving the HVAC properties on the emulator

The AAOS emulator ships a fake VHAL. Inject HVAC changes from the host:

```bash
# Set driver-side temp to 22 C
adb shell cmd car_service inject-vhal-event 0x05000000 22.0 -a 4

# Set fan speed to 5
adb shell cmd car_service inject-vhal-event 0x06000000 5

# Toggle AC on
adb shell cmd car_service inject-vhal-event 0x07000000 true

# Move the gear lever to D (0x0008)
adb shell cmd car_service inject-vhal-event 0x05000400 8
```

The HVAC strip and Drive Mode card will react in real time because their
flows are subscribed to the same VHAL change events.

## Running on a Raspberry Pi 4 (AAOS system image)

The launcher also ships as a **built-in system app** in an Android Automotive 14
image for the Raspberry Pi 4, built from AOSP `android-14.0.0_r67` plus
[raspberry-vanilla](https://github.com/raspberry-vanilla/android_local_manifest/tree/android-14.0)
(`lunch aosp_rpi4_car-ap2a-userdebug`). This is the build-time version of
`install-priv.sh`, done the way an OEM would in their build tree:

| File | What it does |
|------|--------------|
| [aosp/vendor/headunit/Android.bp](aosp/vendor/headunit/Android.bp) | `android_app_import` for the launcher (`privileged: true`, `overrides: ["CarLauncher"]`) and the weather mock; `preprocessed: true` keeps the Gradle v2 signature intact |
| [aosp/vendor/headunit/permissions/](aosp/vendor/headunit/permissions/) | privapp allowlist, installed to `/system/etc/permissions/` |
| [aosp/vendor/headunit/default-permissions/](aosp/vendor/headunit/default-permissions/) | pre-grants the runtime `CAR_ENERGY` permission at first boot (`/system/etc/default-permissions/`) |
| [aosp/vendor/headunit/headunit.mk](aosp/vendor/headunit/headunit.mk) | adds both apps to `PRODUCT_PACKAGES` and enables adb over TCP 5555 with key authorization (`ro.adb.secure=1`) |
| [aosp/install-into-aosp.sh](aosp/install-into-aosp.sh) | builds the APKs with Gradle, copies everything into `<aosp>/vendor/headunit`, and hooks `headunit.mk` into the product makefile |

```bash
aosp/install-into-aosp.sh ~/aosp                  # default product: device/brcm/rpi4/aosp_rpi4_car.mk
cd ~/aosp && source build/envsetup.sh && lunch aosp_rpi4_car-ap2a-userdebug
m systemimage                                     # then flash, or rewrite just the system partition
```

Because `CarLauncher` is overridden, the head-unit launcher is the only HOME
activity and boots straight up. The Pi image uses AOSP's default (emulated)
Vehicle HAL, so the same `cmd car_service inject-vhal-event` commands below
drive the HVAC strip and Drive Mode card on real hardware. The APKs keep their
debug signature, so `adb install -r` of a fresh Gradle build updates the system
copy in place during development.

### Toyota Audio Multimedia features

Modeled on the 2026 RAV4's Toyota Audio Multimedia system:

- **Configurable home screen**: long-press the widgets (or Quick controls →
  Edit home) to choose a **2- or 3-widget** layout from Navigation, Drive
  Mode, Weather, Audio and EV Battery. The layout persists across restarts.
- **Quick Control Menu** (upper right): Bluetooth, screen brightness,
  **light/dark mode** (the launcher's whole chrome switches palette; card
  brand colors stay), one-touch Roadside Assistance (mocked), and **ADAS
  toggles** (lane keep assist, lane departure / blind spot / forward
  collision warnings, automatic emergency braking) written straight to the
  VHAL `*_ENABLED` properties.
- **EV domain**: a State of Charge widget and an **EV Charge Management**
  screen (rail EV button): battery %, range, charge status, rate and time to
  limit, plus a charge-limit slider (20–100%, the VHAL's allowed steps),
  charging on/off and charge-port open/close via `EV_CHARGE_PERCENT_LIMIT`,
  `EV_CHARGE_SWITCH` and `EV_CHARGE_PORT_OPEN`.

The EV and ADAS controls need privileged car permissions
(`CONTROL_CAR_ENERGY[_PORTS]`, `READ/CONTROL_ADAS_SETTINGS`). Android only
grants a privileged permission to an *updated* system app if the copy in the
system image requests it, so after adding permissions rebuild `systemimage`
(or replace `/system/priv-app/HeadUnitLauncher` on a dev unit) rather than
relying on `adb install -r`. To simulate charging on the fake VHAL:

```bash
V=android.hardware.automotive.vehicle.IVehicle/default
adb shell dumpsys $V --set 0x11600309 -f 102000   # EV_BATTERY_LEVEL (Wh) -> 68%
adb shell dumpsys $V --set 0x11400f41 -i 1        # EV_CHARGE_STATE = CHARGING
adb shell dumpsys $V --set 0x1160030c -f 11000000 # charge rate 11 kW (mW)
```

### Climate strip and vehicle location

- **HVAC strip**: every control writes to the VHAL area it actually exposes,
  resolved at runtime from `CarPropertyConfig` (on the default VHAL the fan,
  AUTO and A/C are per-seat, `HVAC_DUAL_ON` is one combined seat area, and the
  rear windshield is `0x2`), and values are clamped to the config's min/max
  (fan 1-7, seat -2..2, 16-28 °C). Taps update the UI immediately (an
  optimistic overlay) and write on a background dispatcher; the VHAL echo then
  takes over. Temperature steps 1 °F per tap in Fahrenheit, and with SYNC on
  the driver setting is applied to the passenger.
- **Mock location**: the Pi has no GNSS, so the launcher registers `gps`,
  `network` and `fused` test providers and publishes a fixed fix at Toyota
  HQ, 6565 Headquarters Dr, Plano (33.08287, -96.84035), so Organic Maps and
  other apps see the car there. Android only accepts this from the selected
  mock-location app; grant it once per user (again after a userdata wipe):

  ```bash
  adb shell appops set --user 10 com.oabdullo.launcher android:mock_location allow
  ```

### Apps on the head unit

There is no Play Store on an AOSP image, so apps are sideloaded with
`adb connect <pi-ip>:5555 && adb install app.apk`:

- **All apps**: the rail's grid button opens an in-launcher grid of every
  launchable app (via `LauncherApps`, so newly installed apps appear without a
  reboot). This replaces the app grid that lived inside the overridden
  `CarLauncher`.
- **Media**: the Now Playing card mirrors whichever app holds the active
  media session. Tested with the Spotify phone APK: title, artist, album art,
  live progress, and prev / play-pause / next through `TransportControls`;
  tapping the art opens the app.
- **Maps**: AAOS ships `com.android.car.mapsplaceholder`, a stub that claims
  `CATEGORY_APP_MAPS`. The Nav button skips it and opens the first real app
  that handles `geo:` URIs. Tested with [Organic Maps](https://f-droid.org/packages/app.organicmaps/)
  from F-Droid (offline OpenStreetMap; Google Maps needs Play services).

## Stretch / not implemented

These were intentionally scoped out:

- Custom `CarSystemUI` APK that owns the actual top/bottom system bars
- Multi-display: passenger-screen variant
- Multi-user: driver vs. guest profile handoff
- Voice: `CarAppFocusManager` integration with the active assistant
- Real OEM drive-mode property (varies by manufacturer; we model it as
  a local enum)
- Production-grade unit/instrumentation test suite

## Layout

```
headunit-launcher/
  app/launcher/                    HOME APK
  core/car/                        Car API + property Flow plumbing
  core/design/                     Material3 theme + tokens
  feature/{hvac,drivemode,media,weather,apprail,topstatus,uxrestrictions}/
  provider/weather-mock/           Sibling APK with the weather provider
  tools/scripts/                   start-emulator.sh, install-priv.sh
  gradle/                          Version catalog + wrapper config
```
