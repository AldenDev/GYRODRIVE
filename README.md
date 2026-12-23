# GyroDrive

Android app that turns a phone into a **Bluetooth HID gamepad**: tilt the phone like a steering wheel
(gyroscope + accelerometer fusion), use touch pedals/buttons, and Windows 11 sees a standard
Bluetooth game controller. No receiver app is needed on the PC.

Kotlin · Jetpack Compose · `SensorManager` · `BluetoothHidDevice` · DataStore · Gradle Kotlin DSL. minSdk 28 (Android 9).

## Build

Requirements (already set up on this machine, see below for a fresh one):

| Tool | Version used |
|---|---|
| JDK | 17 (Temurin 17.0.20) |
| Android SDK | platform `android-35`, build-tools `35.0.0` |
| Gradle | 8.10.2 (via wrapper) · AGP 8.7.3 · Kotlin 2.0.21 |

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
.\gradlew.bat assembleDebug          # -> app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest      # 18 JVM unit tests
```

`local.properties` must contain `sdk.dir=...` (it is git-ignored; this machine uses `C:\Users\user\Android\Sdk`).

**Fresh machine:** install JDK 17, download the *classic* Android command-line tools
(`commandlinetools-win-11076708_latest.zip` - the newest tools bundle a JRE that Windows
Application Control may block), then
`sdkmanager --sdk_root=<dir> "platforms;android-35" "build-tools;35.0.0" "platform-tools"` and accept the licences.

**Install on the phone:** enable USB debugging, `adb install -r app\build\outputs\apk\debug\app-debug.apk`,
or copy the APK to the phone and open it.

## Architecture

```
com.gyrodrive
  MainActivity            navigation host (Home / Controller / Connection / Settings), immersive landscape
  ui/                     Compose screens, ControllerViewModel (glue), shared components, theme
  sensors/
    WheelAngleEstimator   pure-Kotlin complementary filter (gyro Z integration + gravity direction)
    GyroscopeManager      SensorManager wrapper, 200 Hz on a dedicated thread
    SteeringProcessor     angle -> deadzone -> response curve -> sensitivity -> invert -> smoothing
  input/GamepadMapper     UI state + bindings -> GamepadReport (trigger attack/release ramp)
  bluetooth/
    HidReportDescriptor   the HID descriptor (13-byte payload, Report ID 1)
    GamepadReport         payload encoder
    BluetoothController   BluetoothHidDevice registration, connection state, reconnect, diagnostics
  data/SettingsRepository DataStore persistence (+ BatteryMonitor)
  model/                  ControllerState, AppSettings, enums
```

**Steering pipeline.** The wheel angle is the phone's rotation about the axis pointing out of the screen.
The gyroscope Z rate is integrated for instant response; the direction of gravity inside the screen plane
slowly pulls the estimate back (time constant 0.8 s), so gyro bias cannot accumulate into drift. The
correction is skipped when the phone is flat (direction undefined) and weakened when it is shaken.
Calibration waits until the phone is still for 0.5 s, then stores the neutral direction and measures the
gyro bias. It runs automatically when you open the controller and on **Recalibrate**.
Hold the phone **upright like a wheel** (screen facing you); holding it flat on a table is not supported.

**HID report** (Report ID 1, payload sent through `sendReport(device, 1, data)`, ID byte not included):

| Bytes | Field | Default binding |
|---|---|---|
| 0-1 | X, signed 16-bit | **Steering** (left stick X; right stick X selectable) |
| 2-3 / 4-5 / 6-7 | Y / Rx / Ry | centred |
| 8 | Z = left trigger 0-255 | Brake |
| 9 | Rz = right trigger 0-255 | Accelerator |
| 10-11 | 16 buttons: A=1 B=2 X=3 Y=4 LB=5 RB=6 Back=7 Start=8 L3=9 R3=10 | Handbrake=A, Nitro=B, Gear up=Y, Gear down=X, Reset=Start |
| 12 | hat switch (low nibble) | D-pad (assignable) |

`HidDescriptorTest` parses the real descriptor bytes and asserts that its input bits (104) equal the
payload size, that the report ID and axis ranges match the encoder, and the byte layout.

## Pair with Windows 11

1. On the phone open **GyroDrive → Connection**. Grant the Bluetooth permission (Android 12+). Wait for status **READY**.
2. Tap **Make phone discoverable (5 min)**.
3. Windows: **Settings → Bluetooth & devices → Add device → Bluetooth**, choose the phone, confirm the code on both screens.
4. Status on the phone must change to **CONNECTED** and show the PC name. If Windows says *Paired* but the app says READY, tap the PC in the **Paired devices** list in the app.
5. Verify in Windows: `Win+R` → `joy.cpl` → select the controller → **Properties**. Tilting the phone must move the X axis; Z/Rz react to brake/accelerator, buttons 1-8 light up.
6. Reconnecting later: open GyroDrive (it auto-reconnects to the last PC, up to 5 attempts) or click the phone in Windows.

If you reinstall a build with a different descriptor, **remove the phone in Windows and pair again** (Windows caches the descriptor).

## Roblox test procedure

1. Complete the Windows check in `joy.cpl` first. If the axes do not move there, Roblox cannot work either.
2. Close Roblox, connect the phone, open **Start Driving** (keep this screen on; sensors stop when the app is in the background).
3. Start Roblox and join a vehicle game. Roblox auto-switches to gamepad mode when it receives gamepad input; the on-screen hints should change to controller icons.
4. Check: tilt = steer, right pedal (RT) = throttle, left pedal (LT) = brake/reverse, A/B/X/Y per the game's controls.
5. If Roblox shows no gamepad reaction while `joy.cpl` works, see the limitation below.

## Known limitations and compatibility (please read)

* **This was built and unit-tested, but not yet tested on a physical phone or against Windows.** The build
  environment had no phone attached. Steps 6-10 of the test plan (HID registration on a device, Windows
  recognition, input in Windows, Roblox) must be confirmed by you; do not assume they pass.
* **Phone support for the HID Device profile varies.** `BluetoothHidDevice` exists from Android 9, but the
  OEM Bluetooth stack must implement the profile. It is generally available on Pixel/AOSP-like builds and many
  Samsung/Motorola/OnePlus devices; some Huawei/Honor, Xiaomi/HyperOS and carrier builds ship it disabled or broken.
  GyroDrive reports this explicitly (status *NOT SUPPORTED* with the reason) and never fakes a connection.
  Only one app at a time can own the HID Device role.
* **Windows sees a generic DirectInput HID gamepad, not an Xbox (XInput) controller.** Android does not let an app
  set the Bluetooth vendor/product ID, so Windows will not treat the phone as an Xbox 360/One pad. Many games
  accept generic gamepads, but some, **possibly including Roblox**, only read XInput/Windows.Gaming.Input
  controllers. Technically valid workarounds if Roblox ignores the phone: add the phone to **Steam** as a
  non-Steam game and use Steam Input (it can emulate an Xbox controller), or use a DirectInput→XInput wrapper such as
  x360ce / reWASD / DS4Windows-style tools. Each needs a one-time setup on the PC (so "no PC software" only holds for games that accept generic gamepads).
* Triggers are two separate axes (Z, Rz), unlike the Xbox combined-trigger axis; some DirectInput games expect that layout.
* Bluetooth Classic HID latency is typically 10-30 ms; GyroDrive sends at up to 125 Hz when values change.
* The controller must stay in the foreground: Android stops sensor delivery for background apps. The screen is kept awake on the controller screen.
* Pedals are on/off touch targets with a short analog ramp (≈80 ms rise, ≈50 ms fall), not pressure-sensitive.
* Android 12+ requires the *Nearby devices* permission; on 9-11 the classic Bluetooth permissions are used.
* Without a gyroscope the app falls back to the accelerometer only (works, but noisier).
