<p align="center">
  <img src="docs/assets/banner.png" alt="WristBridge: your Galaxy Watch, on your iPhone" width="100%">
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-5865F2"></a>
  <img alt="Wear OS 4+" src="https://img.shields.io/badge/Wear%20OS-4%2B-5865F2">
  <img alt="iOS 26+" src="https://img.shields.io/badge/iOS-26%2B-5865F2">
  <a href="https://github.com/shahriyardx/wristbridge/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/shahriyardx/wristbridge/actions/workflows/ci.yml/badge.svg"></a>
</p>

Samsung Galaxy Watches only officially work with Android phones. **WristBridge** makes a Galaxy Watch (Watch4 or newer) work with an iPhone. It's free and open source.

## What you get

| Works with just the watch app | Needs the optional iPhone app |
|---|---|
| iPhone notifications on your watch, with actions | Steps, heart rate, distance and floors in Apple Health |
| Calls ring and play on your watch | Send photos and videos to the watch, save watch files to iPhone |
| Control music playing on your iPhone | Find my watch / Find my iPhone |
| Your iPhone contacts and recent calls | iPhone battery on your watch |
| Camera shutter for the iPhone Camera app | Change watch settings from your iPhone |

<p align="center">
  <img src="docs/assets/screenshots/watch-home.png" width="200" alt="Watch home">
  <img src="docs/assets/screenshots/watch-music-tile.png" width="200" alt="Music tile">
  <img src="docs/assets/screenshots/watch-settings.png" width="200" alt="Settings">
  <img src="docs/assets/screenshots/watch-camera.png" width="200" alt="Camera shutter">
</p>

## Before you start

- A **Galaxy Watch4 or newer** (Wear OS 4+).
- An **Android phone, once**, to set up the watch. After that it isn't needed.
- A **Mac** to install the apps (there's no app store release yet).

## Install

**Easiest:** download `WristBridge-1.0.0.apk` from the [latest release](https://github.com/shahriyardx/wristbridge/releases/latest). Then follow steps 1, 2 and 4 below (from step 3 you only need `brew install --cask android-platform-tools`), and instead of step 5 run `adb install WristBridge-1.0.0.apk`.

### 1. The watch app

1. On the watch, open **Settings › About watch › Software** and tap **Software version** 5 times to unlock Developer options.
2. In **Settings › Developer options**, turn on **ADB debugging** and **Wireless debugging**. Keep the watch on the same Wi‑Fi as your Mac.
3. On your Mac, install the tools once:
   ```sh
   brew install openjdk@17
   brew install --cask android-platform-tools android-commandlinetools
   yes | sdkmanager --licenses
   ```
4. Pair the Mac with the watch (once). On the watch, tap **Wireless debugging › Pair new device**, then run the command it shows:
   ```sh
   adb pair <ip>:<port>      # enter the 6-digit code
   ```
5. Install:
   ```sh
   scripts/install.sh
   ```

### 2. Connect the watch to your iPhone

1. Open **WristBridge** on the watch and follow the setup. It makes the watch visible.
2. On the iPhone, open **Settings › Bluetooth** and tap your watch.
3. Tap **ⓘ** next to the watch and turn on **Share System Notifications** and **Sync Contacts**.

That's it: notifications, calls, music, contacts and the camera shutter work now.

### 3. The iPhone app (optional)

Adds Apple Health sync, file transfer, find‑my‑watch and settings.

**With SideStore or AltStore:** install `WristBridge-1.0.0.ipa` from the [latest release](https://github.com/shahriyardx/wristbridge/releases/latest); they sign it with your own Apple ID.

**From source** (needs Xcode and a free Apple ID):

1. Install the tool once: `brew install xcodegen`
2. Save your Apple team ID (Xcode › Settings › Accounts › your Apple ID):
   ```sh
   echo YOUR_TEAM_ID > ios/.team
   ```
3. Connect your iPhone with a cable, turn on **Settings › Privacy & Security › Developer Mode**, then:
   ```sh
   ios/install.sh
   ```
4. First launch only: on the iPhone, go to **Settings › General › VPN & Device Management** and trust your developer certificate.

> **Free Apple ID:** the iPhone app stops opening after 7 days. Run `ios/install.sh` again to renew it; the app warns you a day before. The watch app keeps working either way.

## Good to know

- **Replying to messages isn't possible.** iOS doesn't let accessories reply.
- **Sleep data** isn't available to apps on Galaxy watches.
- **Health history** starts when you install WristBridge; older Samsung Health data can't be read.
- If calls stop reaching the watch after it restarts Bluetooth, tap the watch in iPhone **Settings › Bluetooth** once.

## How it works

The watch talks to iOS the same way Bluetooth accessories do: **ANCS** for notifications, **AMS** for media, **PBAP** for contacts and **HFP** for calls. No iPhone app is involved. The iPhone app adds a small Bluetooth service of its own for health data, files and settings ([protocol](protocol/README.md)).

```
app/        Wear OS app (Kotlin, Jetpack Compose for Wear OS, Material 3 Expressive)
ios/        iPhone app (SwiftUI, iOS 26)
protocol/   Message format shared by both apps
docs/       Design notes and checklists
```

## Privacy

No servers, no accounts, no analytics. Everything stays on your watch and iPhone. See [PRIVACY.md](PRIVACY.md).

## Contributing

Bug reports and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

[GPL-3.0](LICENSE). Not affiliated with Samsung, Google or Apple.
