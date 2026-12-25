# GC Bridge (Android)

The Android side of Hackmons Controller. One app, four jobs (and since 0.3.0 a fifth, not yet
tested: [handing the controller to is2l Remote](#play-on-your-pc-with-is2l-remote) to play on
your PC; since 0.4.0 a sixth, also not yet tested: a
[virtual Xbox controller](#play-games-on-the-phone-virtual-controller) so that games on the
phone get the Switch 2 GameCube / Pro controller with the right buttons):

1. **Log controller input on the phone** to the same `.ctlog` format the PC tools use, so a
   recording made on the phone opens in `controllerlog view`, `stats`, `render`, `convert` and
   `edit` like one made on the PC.
2. **Show a floating controller overlay** ("display over other apps") whose buttons light up as
   you press them, movable and collapsible, drawn from the same layout files as the PC overlay
   (Xbox, PlayStation, Switch, GameCube, Game Boy, GBA, generic).
3. **Make the Switch 2 GameCube / Pro controller work over USB-C** as a normal Android gamepad
   (the original GC Bridge idea: it sends the controller's init sequence and asks for the
   standard HID report).
4. **Read the Switch 2 GameCube / Pro controller itself**, over USB (full analog triggers, 250
   reports/s) or, experimentally, over Bluetooth LE (no dongle, no pairing).

**Status: gamepad mode and the overlay have been tried on a Galaxy Z TriFold (0.2 showed the
buttons in the wrong places, fixed in 0.2.1).** Recording, button capture, USB capture and the
Bluetooth reader still wait for their first test. Please copy the app's log (Copy all) after
trying each part.

## Install

Download `GCBridge-<version>.apk` from the repository's Releases page (or build it, see below)
and either open it on the phone (allow "install unknown apps" for your browser / file manager
when asked) or install it from the PC:

```powershell
$adb = "$env:USERPROFILE\Android\Sdk\platform-tools\adb.exe"
& $adb install -r GCBridge-0.2.apk
```

If One UI blocks the install, turn off **Auto Blocker** (Settings > Security and privacy) for
the moment. The APK is debug-signed, like any `assembleDebug` build.

## Permissions the app asks for, and when

| Permission | Needed for | How to grant |
|---|---|---|
| USB device access | Start controller, USB capture | Android asks when you plug the controller in or tap the button |
| Display over other apps | the overlay | Show overlay opens the settings page the first time |
| Notifications (Android 13+) | the "recording…" notification with its Marker / Stop buttons | asked on the first Record |
| Accessibility service | button capture while a game is in front | Settings > Accessibility > Installed apps > GC Bridge button capture |
| Bluetooth (Nearby devices) | the Bluetooth reader | asked on Scan & connect |

The accessibility service reads **only gamepad / joystick key events** (see
`InputRouter.onKey`): keyboard typing, the screen and other apps' content are never read, and
no event is blocked or changed. On Android 13+ a sideloaded app can't be enabled as an
accessibility service until you allow restricted settings: **App info > ⋮ > Allow restricted
settings**, then enable it.

## Using it

The screen has these sections, top to bottom.

### Log & overlay

* The live preview draws the controller you used last.
* **Record** starts a `.ctlog` (a foreground service keeps it going while you play); **Stop
  recording** closes it. **Marker** writes a `m` row (a split) into the recording, also
  available from the notification.
* **Show overlay** puts the floating controller over other apps. Drag it to move it; tap it to
  collapse it into a small badge and tap the badge to bring it back. The layout, size and
  opacity are set below the buttons (`auto` picks the layout from the controller family).
* **Recordings…** lists the files, and offers Share (send to your PC, Drive, email...), Copy to
  Downloads (`Download/GC Bridge/`) and Delete. The files live in
  `Android/data/com.controllerlog.gcbridge/files/recordings/`, which is visible from a PC over
  USB file transfer, and are named `gcbridge_<date>_<time>.ctlog`.

What gets logged, by source:

| Source | Buttons | Sticks, triggers, hat D-pad | Works with a game in front? |
|---|---|---|---|
| Any controller Android supports, while the GC Bridge screen is in front | yes | yes | no (the game gets the input, not GC Bridge) |
| Same, with **Button capture** (accessibility) on | yes | no: Android delivers axes only to the focused app, and turns the DS4 / DualSense / Xbox hat D-pad into keys inside that app | **yes** |
| **USB capture** of the Switch 2 GameCube / Pro controller | yes | yes, full analog triggers, 250 Hz | yes, but the game can't see the controller while it runs |
| **Bluetooth capture** (experimental) | yes | yes | yes, but Android never sees a gamepad this way |

For system-wide capture with sticks, the PC route still exists:
`controllerlog live --adb` reads the phone's controllers over ADB (docs/ANDROID.md).

### Button capture everywhere

Tap **Accessibility settings**, enable *GC Bridge button capture*. The status line on the
screen says ON once Android has started the service. Buttons from every gamepad are then
logged and shown on the overlay in any app.

### USB: gamepad mode and capture mode

* **Start controller (gamepad mode)** is what GC Bridge 0.1 did: it runs automatically when
  the controller is plugged in (if you let GC Bridge open for it), sends the init sequence
  with the standard report (0x0A) selected, releases the controller and lets Android's own
  HID driver turn it into a gamepad for every game. The *Nintendo/SDL format (0x05)* radio
  button is a debug option: the kernel ignores that report.
* **Start USB capture** is the new mode: GC Bridge reads the controller itself. It reads the
  stick calibration and trigger rest values from the controller's flash, initialises it in
  Nintendo format, then claims the HID interface and streams every report into the log and
  the overlay, in the background. While it runs Android has **no** gamepad for this
  controller (claiming the interface detaches the kernel driver); Stop USB capture releases
  it, and a replug always brings the gamepad back.

**Button mapping, confirmed on the real controller (gamepad mode).** Android has no kernel
driver for the Switch 2 pads, so its generic HID driver numbers the standard report's 21
buttons in the report's own order: B, A, Y, X, R, ZR, Start, RS, D-down, D-right, D-left, D-up,
L, ZL, Minus, LS, Home, Capture, GR, GL, C. On the GameCube controller the R and L triggers
report their click in the R / L slots and Z sits in the ZR slot. GC Bridge 0.2.1 maps that
order positionally (A = bottom, B = left, X = right, Y = top, D-pad, Start, Z, and the trigger
clicks light the L / R bars) and flips the sticks' Y axis, which the report sends "up =
positive". The PC's `controllerlog live --adb` uses the same table. The same evidence fixed the
Nintendo-report (0x05) readers used by USB capture, Bluetooth capture and the PC: the
GameCube's A, B, X, Y live in the bits of those names, so A is `south` and B is `west`.

### Play games on the phone (virtual controller)

**The problem.** Android has no driver for the Switch 2 GameCube / Pro controller. In gamepad
mode its generic HID driver hands games the buttons in the report's own order (so A, B, X, Y
and the triggers land on the wrong actions), the D-pad as four plain buttons instead of a
D-pad, and the sticks with up and down reversed. Games such as Minecraft and Roblox have no
way to correct that, and neither has **Set up this controller**: a profile changes what GC
Bridge draws and records, never what another app receives.

**The fix (0.4.0).** GC Bridge reads the controller itself and gives Android a second,
virtual controller that looks like an Xbox 360 pad, which every game knows. Creating an
input device is not allowed to ordinary apps, so this goes through
[Shizuku](https://shizuku.rikka.app/download/), a separate free app that lets an app you
approve act as Android's shell user. No root.

**Status: partly tested; not yet with a real controller or a game.** Confirmed on devices:
Android's `uinput` tool accepts GC Bridge's lines and registers an Xbox 360 pad (045e:028e)
with Android's Xbox layout (Samsung, Android 13 and 17), and on an AYN Thor (Android 13) the
app gets Shizuku's permission, creates the pad and keeps it up. Not confirmed: a controller's
input passing through USB or Bluetooth capture to the pad, and a game reading it. On AYN
handhelds the firmware shows the pad as its own 2020:0111 copy, as it does for any external
controller. Please copy the log (Copy all) after trying it.

Steps:

1. Install Shizuku and start it the way its own screen explains (*Start via Wireless
   debugging*: pair once, then Start). It stops when the phone restarts; start it again then.
   Needs Android 12 or newer.
2. In GC Bridge, section **Play games on this phone (virtual controller)**, switch on **Give
   games a virtual Xbox controller** and answer *Allow* when Shizuku asks.
3. Plug the controller in and tap **Start USB capture** (or use Bluetooth capture). The
   status line should say `running, N updates sent to games`, and the **Controllers** section
   lists "Xbox 360 Controller (GC Bridge)" with the rule `gcbridge-virtual`.
4. Open the game. It sees one Xbox controller. Recording and the overlay keep working.

What the status line says, and what to do:

| Status | Meaning |
|---|---|
| `Shizuku is not running…` | install or start Shizuku (step 1) |
| `waiting for you to allow GC Bridge in Shizuku` | switch off and on again to be asked, or allow GC Bridge inside Shizuku |
| `ready, but no controller to copy` | start USB capture or Bluetooth capture |
| `failed: …` | the reason is in the log; GC Bridge tries again every 3 seconds |

Only controllers GC Bridge reads itself are copied. A controller Android already reads
(Xbox, DualSense, 8BitDo, ...) is a gamepad of its own and needs none of this. On the
GameCube controller every face button arrives under its own letter (since 0.4.1): A is A, B is
B, X is X, Y is Y. In 0.4.0 B and X went by position instead and came out swapped. Z is RB,
the small ZL button is LB, and the L and R triggers are LT and RT. The Pro controller's face
buttons go by position: its bottom button is A.

How it works: GC Bridge starts Android's `uinput -` tool through Shizuku, registers a pad
with xpad's ids and events (045e:028e, the table of `controllerlog/output/uinput_pad.py`) so
that Android applies its own Xbox 360 key layout, and writes one `inject` line per change
(at most one per 4 ms, the whole state again every 500 ms). Switching off, or stopping every
capture and leaving the screen, removes the pad.

### Using the controller in another app (RetroArch, emulators, games)

Apart from the [virtual controller](#play-games-on-the-phone-virtual-controller) above, GC
Bridge never hands input to other apps: it reads controllers, it does not create one.
Without the virtual controller an emulator sees a controller only if **Android itself** has
it as a gamepad, so this is the order to check.

1. **Stop any capture.** While **USB capture** or **Bluetooth capture** runs, Android has no
   gamepad for that controller at all — USB capture claims the HID interface, and the
   Bluetooth reader connects without Android's HID host. Tap *Stop USB capture* / *Stop*, and
   replug (USB) or power-cycle the pad (Bluetooth). Recording and the overlay are not what
   takes the pad away: *Record*, *Show overlay* and *Button capture* all leave Android's
   gamepad alone, so leave those on if you want the overlay over your game.
2. **Switch 2 GameCube / Pro over USB-C: use gamepad mode.** *Start controller (gamepad mode)*
   is the mode that gives the pad to Android (it runs by itself when you plug the controller
   in, if you let GC Bridge open for it). Without it these pads stay silent until the init
   sequence is sent, so they appear dead in every app.
3. **Check that Android sees it before blaming the emulator.** The **Controllers** section
   lists every gamepad Android knows, with the rule that classified it; the diagnostics list
   further down shows each input device's sources and axes. If the pad is listed and its
   buttons move the live preview on GC Bridge's own screen, Android has the gamepad and the
   problem is the emulator's mapping. If it is *not* listed, no app on the phone can see it:
   go back to steps 1–2, try another USB-C cable or port (charge-only cables and some hubs
   never enumerate the device), and on Bluetooth re-pair it in Android's settings.
4. **In RetroArch, bind the pad by hand.** There is no autoconfig profile for the Switch 2
   GameCube / Pro pads, and vendor copies (AYN's, for example) report ids that match nothing,
   so RetroArch's autoconfig lookup fails and every button comes out unbound even though the
   pad works everywhere else. Fix it in *Settings → Input → Port 1 Controls → Set All
   Controls* and press each button as asked. Useful while you do:
   * *Settings → Input → Max Users* must be at least 1, and the port's **Device Index** must
     name your pad, not `N/A`. If it says `N/A`, RetroArch did not bind the device to that
     port — set it there first.
   * If a wrong autoconfig keeps coming back over your binds, turn off
     *Settings → Input → Autoconfig* (auto-configure joypads) and bind again; don't use
     *Save Autoconfig* while the binds are still wrong.
   * Android's generic HID driver numbers these pads' buttons in the report's own order
     (B, A, Y, X, R, ZR, Start, …, see the table above), so RetroArch will print names that
     don't match the plastic. Bind by where the button is under your thumb, not by the name
     it shows.
   * RetroArch binds the device it saw at the time: if you plugged in or restarted capture
     since, unplug, replug and re-check Port 1 Controls.
5. **Other emulators.** Anything that uses Android's standard gamepad API (standalone Dolphin,
   melonDS, Citra/Yuzu forks, Delta, GSE) needs no extra step once Android has the gamepad,
   and most offer the same manual "press the button you want" mapping screen. If *no* app on
   the phone sees the pad, the problem is at the Android level (steps 1–3), not in the
   emulator.

Still stuck: **Export diagnostics** (or *Copy all*) with the controller connected and the
emulator's own input screen open, and send that block — it names every input device Android
reports, the rule GC Bridge applied, and the last 60 pad keys.

### Where that table was measured, and the AYN Thor

The table above was measured on a Galaxy Z TriFold, where Android sees the pad itself
(057e:2073 on its generic HID driver). On the AYN Thor (Android 13) the pad never reaches apps
directly: AYN's mapping service copies it to a virtual device with AYN's own ids (2020:0111,
the same ids as the Thor's built-in "Odin Controller") and the pad's name. That copy carries
the same raw button order, sticks "up = positive", and a full deflection of only about 0.6 of
the declared range; Home, Capture, C and the C-stick's left/right never arrive through it.
GC Bridge 0.2.2 recognises that copy by the AYN ids together with "GameCube" in the name (the
built-in controls stay as they were), reads it with the same table, flips the sticks' Y and
scales them by the pad's default calibration spans (1225/2048 left, 1120/2048 right). The
overlay dims Home, Capture and C for it. **USB capture** reads the pad itself and is meant to
get every button, both sticks fully and the analog triggers, but it has not yet been tried on
the Thor.

### Play on your PC with is2l Remote

[is2l Remote](https://github.com/isleep2late/is2l-remote/releases) is a separate program that
lets you use a controller to play games remotely on your desktop. GC Bridge is where you set
up, check and calibrate the controller; is2l Remote carries it to the PC as a virtual
Xbox-style controller. Since 0.3.0 GC Bridge can hand the controller it reads to is2l Remote
on the same phone, so a controller that only GC Bridge can read (the Switch 2 GameCube / Pro
pad over USB capture or Bluetooth capture) can be used there. A controller that Android reads
itself is read by is2l Remote directly while you play, without GC Bridge's saved profile.

**Status: NOT TESTED on a device.** The feed has only been checked by the JVM unit tests (the
packing of buttons and axes, the rate limit, the status text); nothing has yet been sent from
a real phone to a real is2l Remote. Please copy the log (Copy all) after trying it.

Steps:

1. Install is2l Remote from its
   [releases page](https://github.com/isleep2late/is2l-remote/releases) (a version that has
   the controller feed) and set it up with your PC as its own instructions say.
2. In GC Bridge, get the controller working first: the **Controllers** section should list it
   and the live preview should follow your presses. For a Switch 2 GameCube / Pro controller
   start **USB capture** or **Bluetooth capture**.
3. In the **is2l Remote** section switch on **Send this controller to is2l Remote**. The
   status line below it says `off`, `is2l Remote not installed` (with the download address),
   `connecting to is2l Remote` or `connected, N states sent`. The setting is remembered.
   Since 0.3.1 GC Bridge sends only to an is2l Remote signed with the certificate of the
   is2l Remote releases; for any other app under that name the status line says that it is
   not the official release and nothing is sent (a copy you built yourself counts as other).
4. Open is2l Remote and connect to the PC. While GC Bridge is sending, is2l Remote uses that
   controller as its first controller instead of reading one itself; when GC Bridge stops
   (switch off, controller gone, capture stopped) is2l Remote goes back to its own reading
   within two seconds.

The controller that is sent is the one that produced input most recently (the one the
overlay draws). What reaches is2l Remote while it, not GC Bridge, is on screen depends on the
source:

| Source in GC Bridge | With is2l Remote in front |
|---|---|
| The GC Bridge screen (any controller Android supports) | nothing: Android gives the input to the app that has the focus, so GC Bridge lets go of the controller (is2l Remote reads it itself again) as soon as its own screen loses the focus. Useful to check the connection, not to play |
| **Button capture** (accessibility) | nothing: it has buttons but no sticks or triggers, and a feed without sticks would take over from is2l Remote, which reads the same controller completely by itself |
| **USB capture** of the Switch 2 GameCube / Pro controller | everything: buttons, both sticks, analog triggers |
| **Bluetooth capture** (experimental) | everything the reader decodes |

How it works, for the curious: GC Bridge binds to is2l Remote's `PadFeedService` (action
`com.isleep2late.remote.PAD_FEED`, package `com.isleep2late.remote`) and posts the whole
state through an Android `Messenger`: a button bit mask in SDL order, the four stick axes and
two triggers, and the controller's name, on every change (at most one message per 4 ms) and
again every 500 ms; a second message says the controller is gone. Nothing leaves the phone
from GC Bridge itself, and it asks for no new permission. The feed lives as long as the
setting is on and the screen is visible, the capture service runs (recording, overlay, USB
or Bluetooth capture) or Button capture is on.

### Controllers: rules, set-up and profiles

The **Controllers** section lists each gamepad with the rule that classified it and why
(for example `ayn-copy-gamecube`, `s2-hidgeneric`, `builtin-untouched`, `generic`), and has
per controller:

* **Ignore**: GC Bridge no longer logs that device (a duplicate node, a pad you don't want).
* **Draw as**: which overlay layout to draw for it (auto = by its family).
* **Set up this controller**: a guided calibration: let go, then press each button when asked
  (10 s without input marks a button as not delivered), then hold each stick up and right for
  a second. The live test applies the result at once; **Save** keeps it as a profile, which
  then wins over the built-in rules for that device. **Export profile** writes it to
  Downloads/GC Bridge as `<model>-<date>.json`; **Import profile…** reads one back (the same
  format is read by isleep2late and iswitch2late).

**Export diagnostics** writes everything GC Bridge knows about the controllers (Android's view
of each device, the rule and routes, the last 60 pad keys, USB devices) to the clipboard, to
`Android/data/<package>/files/diagnostics/` and to logcat (tag `GCBridge`). **Copy all**
includes the same block. The volume keys always go to Android, even from a gamepad.

### Bluetooth capture (experimental)

Hold the controller's SYNC button until its LEDs run back and forth, tap **Scan & connect**
and grant the Bluetooth permission. The app scans for Nintendo's manufacturer data (company
0x0553), connects without pairing (a pairing attempt makes these controllers disconnect, so
never pair it in Android's Bluetooth settings), asks for a 247-byte MTU and a high connection
priority, subscribes to the report 0x05 notifications, sends the player LED and feature
commands, and reads the calibration blocks. It is a port of `controllerlog/input/switch2_ble.py`,
which has itself never been run against a real controller: expect to send logs. If the log
says the notifications are only 20 bytes, the MTU request was refused and sticks can't be
decoded.

Android itself never sees a gamepad this way (that would need a virtual input device, i.e.
root or Shizuku); the reader only feeds the log and the overlay.

### Diagnostics

The lower half of the screen is unchanged from 0.1: raw axes and key events of the last-used
gamepad, the USB log with every command and reply in hex, the list of Android input devices
with their sources and axes, and **Peek HID reports** (claims the HID interface for 2 seconds
and prints what arrives). **Copy all** puts everything on the clipboard.

## Build

With the Android SDK (JDK 21, platform android-37, build-tools 37.0.0):

```powershell
cd android\gcbridge
$env:JAVA_HOME    = "$env:USERPROFILE\Android\jdk-21"
$env:ANDROID_HOME = "$env:USERPROFILE\Android\Sdk"
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
.\gradlew.bat --stop
```

The APK is `app\build\outputs\apk\debug\app-debug.apk`. `local.properties` (not in version
control) holds `sdk.dir`. Versions: Android Gradle Plugin 9.4.1, Gradle 9.7.1, compileSdk 37,
targetSdk 36, minSdk 29. Plain Java, framework views only, one library (the Shizuku client,
for the virtual controller; JUnit for the tests). The Gradle build copies `controllerlog/layouts/*.json` into the APK's assets, so
the overlay always matches the PC layouts.

**Without the SDK** (a machine that can't reach dl.google.com, e.g. some cloud dev boxes):

```bash
python scripts/build_apk_nosdk.py --fetch    # aapt2, R8, android.jar, apksig, JUnit -> vendor/android-nosdk
python scripts/build_apk_nosdk.py --test     # -> app/build/outputs/apk/nosdk/app-debug.apk, runs the unit tests
```

`--variant dev` builds `app-dev.apk`: package `com.controllerlog.gcbridge.dev`, label "GC Bridge
DEV", its own recordings provider and Downloads folder ("GC Bridge DEV"), and no USB attach
chooser, so it installs beside the normal app with the same signer.

The JVM unit tests check, against the Python side of the repository: the init commands
(byte for byte against `switch2_usb.py`), report decoding and calibration (against vectors
generated by `tests/fixtures/switch2/make_java_vectors.py`), the BLE command bytes, the key /
axis mapping, the `.ctlog` writer (a sample file it wrote is read by the Python tests), the
JSON reader and every layout file. Since 0.2.2 they also replay the shared controller fixtures
in `tests/fixtures/pads/` (built from the AYN Thor captures; the same files are used by
isleep2late and iswitch2late) through the classifier, the button table and the axis routes,
and the Thor press sequence through the guided set-up.

## Layout

```
android/gcbridge/app/src/main/java/com/controllerlog/gcbridge/
  Pad.java               canonical buttons/axes (= controllerlog/model.py) and PadState
  Json.java              tiny JSON reader/writer (layouts, .ctlog rows)
  Layout.java            layout file model + validation; LayoutStore.java loads the assets
  PadView.java           draws a layout for a state (preview and overlay)
  OverlayWindow.java     the floating window: drag, collapse, size/opacity prefs
  AndroidInput.java      key codes / scan codes / axes -> canonical (as adb_backend.py)
  InputRouter.java       KeyEvent / MotionEvent -> InputHub
  PadIdentity.java       what Android says about a device; PadClassifier.java the shared rules
  PadClass.java          the result (rule, table, flips, scales); PadProfile.java saved profiles
  PadCalibration.java    the guided set-up; PadSettings.java profiles, ignore list, draw-as
  ControllerDiagnostics.java  the "Export diagnostics" text
  InputHub.java          state per controller, listeners, recording
  CtlogWriter.java       the .ctlog writer
  CaptureService.java    foreground service: recording, overlay, USB/BLE readers, notification
  RemoteFeed.java        sends the active controller's state to is2l Remote (bound Messenger)
  VirtualPad.java        the virtual Xbox pad for games; VirtualPadEvents.java its uinput lines
  ShizukuShell.java      runs a command as the shell user through Shizuku
  KeyCaptureService.java accessibility service (system-wide buttons)
  RecordingStore.java    recording files, Downloads export; RecordingProvider.java for sharing
  Switch2Protocol.java   commands, report decoding, calibration, BLE packets (pure Java)
  Switch2Usb.java        USB host: gamepad-mode init, Peek, and the capture loop
  Switch2Ble.java        Bluetooth LE reader (experimental)
  InputDiagnostics.java  input device descriptions
  MainActivity.java      the screen
app/src/test/java/...    JUnit tests (JVM)
```
