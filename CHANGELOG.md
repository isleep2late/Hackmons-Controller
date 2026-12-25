# Changelog

## v0.4.1

GC Bridge only (the APK, versionCode 8); the PC programs stay at 0.2.4.

* **Virtual Xbox controller: B and X on the GameCube controller are no longer swapped.** 0.4.0
  sent the face buttons by position, so the GameCube's B (left of A) reached games as Xbox X,
  and its X (right of A) as Xbox B. Now each button arrives under the letter printed on it:
  A is A, B is B, X is X, Y is Y. Z, ZL, L, R, Start, the D-pad and the sticks are unchanged,
  and so is the Pro controller, whose face buttons still go by position.
* **Coming from 0.4.0, uninstall it first.** The 0.4.0 APK was signed with a different key by
  mistake, so Android refuses to install 0.4.1 over it. Uninstalling deletes GC Bridge's
  recordings and settings: save recordings first with **Recordings… > Copy to Downloads**, and
  allow GC Bridge in Shizuku again afterwards. 0.3.1 and 0.3.0 update in place. The release
  build now uses their key and stops if the certificate is any other.
* If you swapped B and X in a game's own controller settings to work around this, undo that.
* A user reports that 0.4.0's virtual controller works well in use apart from this swap. The
  0.4.1 change itself is covered by the JVM unit tests (from the controller's report to the
  Xbox key code), **not yet tried on a real controller or phone**.

## v0.4.0

GC Bridge only (the APK, versionCode 7); the PC programs stay at 0.2.4.

* **Play games on the phone with the Switch 2 GameCube / Pro controller: a virtual Xbox
  controller.** Android has no driver for these pads, so games (Minecraft, Roblox, ...) got
  the buttons in the report's own order, no D-pad (the pad sends it as four plain buttons) and
  a reversed stick, and **Set up this controller** could not help: it only corrects GC
  Bridge's own overlay and recordings. The new section **Play games on this phone (virtual
  controller)** has the switch *Give games a virtual Xbox controller* (off by default,
  remembered). With it on, whatever **USB capture** or **Bluetooth capture** reads is given to
  Android as an Xbox 360 pad (045e:028e, "Xbox 360 Controller (GC Bridge)"): A/B/X/Y, LB/RB,
  Start, sticks, analog triggers and a real D-pad, laid out the way every game expects.
* It needs **[Shizuku](https://shizuku.rikka.app/download/)**, a separate free app started
  from Wireless debugging (no root; start it again after each restart of the phone): an
  ordinary app may not create an input device, Android's shell user may. GC Bridge runs
  Android's own `uinput` tool through Shizuku and writes it one line per change, at most one
  per 4 ms. Android 12 or newer. The status line says what is missing (Shizuku not running,
  permission not given, no capture running).
* A controller that Android reads itself is not copied (games would see two), and GC Bridge
  ignores its own virtual pad (rule `gcbridge-virtual`).
* The app now has its first library: the Shizuku client (`dev.rikka.shizuku:api` and
  `provider` 13.1.5). `scripts/build_apk_nosdk.py --fetch` downloads it too.
* **Partly tested on devices; not yet with a real controller or a game.** Confirmed: Android's
  `uinput` tool accepts the exact lines GC Bridge writes and registers the pad as 045e:028e
  with Android's Xbox layout (Samsung Android 13 and Android 17, fed over adb); on an AYN Thor
  (Android 13, Shizuku 13.6) the app asks for Shizuku's permission, creates the pad itself and
  keeps it up, and GC Bridge ignores it. The Thor's firmware re-exposes the pad as its own
  2020:0111 copy, as it does for any external controller. **Not confirmed:** a controller's
  input passing through USB capture or Bluetooth capture to the virtual pad, and a game
  reading it. The JVM unit tests (`VirtualPadEventsTest`) cover the register and inject lines,
  the Xbox key table, the D-pad hat and the status text. Please copy the log (Copy all) after
  trying it; lines starting `Virtual controller:` and `uinput` are the ones that matter.

## v0.3.1

GC Bridge only (the APK, versionCode 6); the PC programs stay at 0.2.4.

* **GC Bridge sends the controller only to the official is2l Remote.** Until now the feed
  trusted whatever app was installed under the name `com.isleep2late.remote`. Before it
  connects, and again when the connection is made, GC Bridge now checks that the installed
  is2l Remote is signed with the certificate of the is2l Remote releases (SHA-256
  `84b56217735286469bdc3db3eab919c275bf7d5a85a41b4fa13170e2758d866d`). That value was verified:
  `apksigner verify --print-certs` on the published `is2l-remote-0.1.0-android-arm64.apk`
  (package `com.isleep2late.remote`) prints it. When the installed app is signed with anything
  else, GC Bridge does not connect and sends nothing, and the status
  line in the **is2l Remote** section says: *The is2l Remote on this device is not the official
  release, so nothing is sent to it. Remove it and install is2l Remote from* the releases page.
  It checks again every three seconds, so installing the official release is enough.
* An is2l Remote you built yourself is signed with your own key and is therefore refused; use
  a released APK together with GC Bridge.
* **Not tested on a device**: checked by the JVM unit tests only (`RemoteFeedTest`, now 11).

## v0.3.0

GC Bridge only (the APK, versionCode 5); the PC programs stay at 0.2.4.

* **Play on your PC with is2l Remote.** [is2l Remote](https://github.com/isleep2late/is2l-remote/releases)
  is a separate program that lets you use a controller to play games remotely on your desktop.
  GC Bridge has a new **is2l Remote** section with the switch *Send this controller to is2l
  Remote* (off by default, remembered): GC Bridge stays the place where you set up, check and
  calibrate the controller, and is2l Remote carries it to the PC as a virtual Xbox-style
  controller. The status line says off, is2l Remote not installed (with the download address),
  connecting, or connected with the number of states sent.
* What is sent is the controller that produced input most recently. With is2l Remote in
  front, USB capture and Bluetooth capture keep sending everything; a controller that Android
  reads itself is sent only while the GC Bridge screen has the focus and is otherwise left to
  is2l Remote, which reads it completely by itself (Button capture alone has no sticks).
* How: GC Bridge binds to is2l Remote's feed service (`com.isleep2late.remote.PAD_FEED`) and
  posts the whole state (buttons in SDL order, four stick axes, two triggers, the name) on
  every change, at most once per 4 ms, and again every 500 ms; it says so when the controller
  is gone, and reconnects when is2l Remote restarts. No new permission.
* **Not tested on a device**: checked by the JVM unit tests only (`RemoteFeedTest`).

## v0.2.4

PC programs only; the Android app stays at 0.2.2.

* **The Linux bundle runs on older distributions.** Its SDL3 (still 3.4.16) is now built in the
  manylinux_2_28 container (`scripts/build_sdl3_linux.sh`, also used by the Release workflow),
  and the bundle takes no wheels newer than manylinux_2_28, so it needs glibc 2.28 instead of
  2.38: Ubuntu 20.04/22.04, Debian 11/12, Mint 20/21 and the like work now.
* **`./install-udev-rules`** (or `controllerlog udev-rules --install`; `controllerlog udev-rules`
  prints them): one-time set-up for a computer without Steam. It gives the user of the local
  desktop session the Switch 2 controllers over USB and `/dev/uinput` (the bridge), the same
  kind of `uaccess` rules Steam installs. Before this, such a computer could only fail with
  "can't open ... open failed".
* That message now says why: no permission (with the fix), or the controller is in use by
  another program (only one `live` can read it). It is logged once instead of every second.
* `doctor` on Linux checks access to every plugged-in Switch 2 controller.
* The launchers pass extra options through: `./live --bridge x360`, `./live-bridge --bridge-map ...`.

## v0.2.3

PC programs only (Windows and Linux bundles); the Android app stays at 0.2.2.

* **`--bridge` and `replay` now work on Linux.** They write `/dev/uinput` directly
  (`controllerlog/output/uinput_pad.py`, nothing to install) instead of needing `vgamepad`,
  which the Linux bundle never had. The virtual pads copy what the kernel's own drivers expose:
  `x360` is xpad's "Microsoft X-Box 360 pad" (045e:028e), `ds4` is hid-playstation's
  "Sony Interactive Entertainment Wireless Controller" (054c:05c4; no touchpad click), so SDL and
  other evdev readers map them like the real pads. Windows is unchanged (ViGEmBus).
* Why it matters: emulators that read pads through SDL2 or a kernel without a driver for the
  Switch 2 GameCube pad cannot start it, and on Linux `live` holds the pad while it runs, so
  nothing else saw a single press. `live --bridge x360` gives them a normal Xbox 360 pad.
  Checked on Ubuntu 24.04 (kernel 6.8): every button, both sticks and both triggers read back
  correctly through SDL3 3.4 and through SDL2 2.30 (both targets).
* New `live-bridge` / `live-bridge.cmd` launcher in the bundles: `live --record --open --bridge x360`.
* `doctor` on Linux checks `/dev/uinput` write access (and says how to get it) instead of
  reporting ViGEmBus/HidHide.

## v0.2.2

GC Bridge only (the APK, `releases/v0.2.2/`); the PC bundles stay at 0.2.1.

* **AYN Thor**: the NSO GameCube pad reaches Android there only as AYN's copy (ids 2020:0111, the
  same as the Thor's built-in "Odin Controller", with the pad's name). 0.2.1 drew it as a Switch
  pad and read its buttons by key code, so every button was wrong, D-down and D-right did
  nothing and the sticks were upside down. 0.2.2 recognises the copy by those ids plus
  "GameCube" in the name, reads it in the pad's own report order, flips both sticks' Y and
  scales them by the pad's calibration spans (the copy reaches only about 0.6 of full range).
  Home, Capture, C and the C-stick's left/right are not delivered by that copy; the overlay
  dims them. USB capture reads the pad itself and is meant to get them, but it has not yet
  been tried on the Thor. The built-in controls are left as they were.
  Measured on the Thor: device dumps and a press of every button (2026-10-02).
* One set of classification rules shared with isleep2late and iswitch2late, pinned by JSON
  fixtures in `tests/fixtures/pads/` built from those Thor captures; "gamecube" in a name is
  now tested before "nintendo".
* New **Controllers** section: the rule and reason per controller, **Ignore**, **Draw as**,
  **Set up this controller** (guided calibration with a live test, saved as a profile;
  export and import as JSON), **Export diagnostics** (clipboard, file, logcat). A device that
  starts sending codes its raw report never has is read by key code from then on, with a log
  line.
* The volume keys always reach Android, even from a gamepad.
* Background CPU: Android killed 0.2.1 in the background on the Thor ("excessive cpu 7450
  during 300064", limit 2 %). Cause found in the Thor log: the main screen kept its input-device
  listener while in the background, and on the Thor's two screens Android re-sends "input
  device changed" for the touch screens and AYN's virtual mouse on every display change (every
  few seconds while another app runs); each one rewrote a log of up to 60,000 characters and
  re-listed every input device, about 90 ms of main-thread time each (76 callbacks in the 150 s before the
  kill). The screen now listens only while it is visible, coalesces device refreshes, logs
  changes of gamepads only and redraws the log at most every 100 ms. Not yet measured on the
  Thor itself.
* `scripts/build_apk_nosdk.py --variant dev` builds "GC Bridge DEV"
  (`com.controllerlog.gcbridge.dev`, own recordings provider and Downloads folder, no USB
  attach chooser) to install beside the normal app.
* `controllerlog live --adb`: the same recognition, flip and scale for AYN's copy.

## v0.2.1

* The APK and both portable bundles are committed under `releases/v0.2.1/` for direct download.
* GC Bridge: correct button order and stick direction for the Switch 2 GameCube / Pro
  controller in gamepad mode (Android's generic HID driver numbers the report's buttons B, A,
  Y, X, R, ZR, Start, ... and the report's stick Y grows upwards). Confirmed by pressing on the
  GameCube controller.
* `controllerlog live --adb` gets the same table for these controllers.
* USB / Bluetooth readers (PC and app): the GameCube's A, B, X, Y bits are the ones named A,
  B, X, Y, so A is now `south` and B `west` (they were read like a Pro Controller's before).

## v0.2.0

### GC Bridge 0.2 (Android)

* Records any controller Android supports to `.ctlog`, the format the PC tools read
  (`controllerlog view` / `stats` / `render` / `convert` / `edit`). Record, Marker and Stop on
  the screen and in the notification; Recordings list with Share and Copy to Downloads.
* Floating controller overlay over other apps (drag, tap to collapse, size and opacity),
  drawn from the same layout files as the PC overlay.
* "Button capture": an accessibility service that keeps logging gamepad buttons while a game
  is in front. Sticks and hat D-pads are only seen while GC Bridge is in front, over USB
  capture or over Bluetooth capture (Android gives axes to the focused app only).
* USB capture: GC Bridge reads the Switch 2 GameCube / Pro controller itself (calibration from
  flash, Nintendo report, full analog triggers, 250 reports/s) in the background.
* Experimental Bluetooth LE reader for the same controllers (no pairing).
* Gamepad mode (the 0.1 behaviour: standard HID report over USB-C) is unchanged.
* 33 JVM unit tests cross-check the app against the Python side.
* Not yet run on a phone.

### PC

* Portable Windows and Linux programs (`controllerlog-0.2.0-windows-x64.zip`,
  `controllerlog-0.2.0-linux-x64.tar.gz`): own Python 3.14, all dependencies, SDL3; double-click
  `live.cmd` / `doctor.cmd` / `view.cmd` (Windows) or run `./live` (Linux).
* The Bluetooth Switch 2 reader maps the GameCube face buttons like SDL 3.4 and the USB reader
  (to be confirmed on hardware).
* `scripts/build_bundle.py` (portable programs) and `scripts/build_apk_nosdk.py` (APK without
  the Android SDK); CI and Release workflows.
* MIT license.

### Files in this release

| File | What it is |
|---|---|
| `GCBridge-0.2.apk` | the Android app (debug-signed; open it on the phone or `adb install -r`) |
| `controllerlog-0.2.0-windows-x64.zip` | portable Windows program, unzip anywhere |
| `controllerlog-0.2.0-linux-x64.tar.gz` | portable Linux program (x86-64) |
