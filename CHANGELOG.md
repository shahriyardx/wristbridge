# Changelog

## 1.0.1 — 2026-12-17

### Install scripts
- `scripts/install.sh` (watch) no longer needs any settings: it installs missing tools with Homebrew (after asking), finds the watch on your Wi‑Fi or among connected devices, lists choices when there are several, and walks you through pairing a new watch.
- `ios/install.sh` (iPhone) finds your Apple team from your Xcode signing certificate and remembers it, finds the connected iPhone, and only prints real build errors.
- Both scripts stop instead of waiting forever when there's no one to answer.

### Other
- The iPhone app builds without warnings.
- Cleaner README: round watch screenshots and an updated banner.

## 1.0.0 — 2026-12-17

First release.

If you installed a build from source before, run `adb uninstall dev.wristbridge` before installing the release APK (it's signed with a different key).

### Watch app (no iPhone app needed)
- iPhone notifications on the watch, with their actions (Clear, Decline…); mute apps per app.
- Calls ring and play on the watch (built-in hands-free; Wear OS handles audio).
- Music control for whatever plays on the iPhone: Now Playing screen, tile, and the watch's media controls.
- iPhone contacts and recent calls, with tap to call.
- Camera shutter for the iPhone Camera app (Bluetooth remote), with a 3-second timer.
- Home with iPhone status, a mini player, today's steps and heart rate; Health screen and tile.
- Setup on the watch: make visible, pair in iPhone Settings, allow notifications, finish setup.

### iPhone app (optional)
- Steps, heart rate, distance and floors to Apple Health, in the background, without duplicates.
- Send photos and videos to the watch; save watch files to Photos or Files; delete. Transfers queue up and run one at a time.
- Find my watch / Find my iPhone; iPhone battery on the watch.
- Change watch notifications, vibration, sync interval and accent colour from the iPhone.
- Warns a day before free-signing expiry.

### Known issues
- Rarely, after the Bluetooth link reconnects in the background, the iPhone app's requests can be rejected ("The command is invalid") until the watch app restarts. Opening WristBridge on the watch fixes it. Watch logs now record the cause; please report it if you see it.
- Replying to messages isn't possible (iOS doesn't allow it for accessories); sleep data isn't available on Galaxy watches.
