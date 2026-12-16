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
  <img src="docs/assets/screenshots/watch-home.png" width="220" alt="Watch home: iPhone status and today's health">
  &nbsp;
  <img src="docs/assets/screenshots/watch-music-tile.png" width="220" alt="Music tile controlling the iPhone">
  &nbsp;
  <img src="docs/assets/screenshots/watch-camera.png" width="220" alt="Camera shutter for the iPhone Camera app">
</p>

<p align="center">
  <img src="docs/assets/screenshots/iphone-watch.png" width="180" alt="iPhone app: watch status, quick actions and today's activity">
  &nbsp;
  <img src="docs/assets/screenshots/iphone-health.png" width="180" alt="iPhone app: steps, heart rate and the last 7 days">
  &nbsp;
  <img src="docs/assets/screenshots/iphone-files.png" width="180" alt="iPhone app: files on the watch">
  &nbsp;
  <img src="docs/assets/screenshots/iphone-settings.png" width="180" alt="iPhone app: settings">
</p>

## Before you start

- A **Galaxy Watch4 or newer** (Wear OS 4+).
- An **Android phone, once**, to set up the watch. After that it isn't needed.
- A **computer** to install the watch app (Mac, Windows or Linux), and a **Mac** for the optional iPhone app.

## Install

### 1. The watch app

**Turn on Developer options on the watch** (once):

1. **Settings › About watch › Software**: tap **Software version** 5 times.
2. **Settings › Developer options**: turn on **ADB debugging** and **Wireless debugging**. Keep the watch on the same Wi‑Fi as your computer.

**Connect your computer to the watch** (once). You need `adb`: on a Mac `brew install --cask android-platform-tools`, on Windows/Linux the [Android platform tools](https://developer.android.com/tools/releases/platform-tools).

3. On the watch, tap **Wireless debugging › Pair new device** and run, with the numbers it shows:
   ```sh
   adb pair <ip>:<pairing-port>        # then type the 6-digit code
   ```
4. Back on the **Wireless debugging** screen, use the IP and port shown there (not the pairing port):
   ```sh
   adb connect <ip>:<port>
   ```

**Install WristBridge:**

5. Download the `.apk` from the [latest release](https://github.com/shahriyardx/wristbridge/releases/latest) and run (use the file name you downloaded):
   ```sh
   adb install WristBridge-1.0.1.apk
   ```

<details>
<summary>Build it yourself instead (Mac)</summary>

```sh
scripts/install.sh
```

It installs Java and the Android tools if they're missing, finds your watch on the Wi‑Fi (or helps you pair it), builds and installs.

Builds from source are signed with your own debug key. To switch between a self-built app and the release APK, run `adb uninstall dev.wristbridge` first; this deletes health readings the iPhone hasn't synced yet.
</details>

### 2. Connect the watch to your iPhone

1. Open **WristBridge** on the watch and follow the setup. It makes the watch visible.
2. On the iPhone, open **Settings › Bluetooth** and tap your watch.
3. Tap **ⓘ** next to the watch and turn on **Share System Notifications** and **Sync Contacts**.

That's it: notifications, calls, music, contacts and the camera shutter work now.

### 3. The iPhone app (optional)

Adds Apple Health sync, file transfer, find‑my‑watch and settings.

**With SideStore or AltStore:** install the `.ipa` from the [latest release](https://github.com/shahriyardx/wristbridge/releases/latest); they sign it with your own Apple ID.

**From source** (needs Xcode and a free Apple ID):

1. Connect your iPhone with a cable and turn on **Settings › Privacy & Security › Developer Mode**.
2. In Xcode, sign in once under **Settings › Accounts** with your Apple ID.
3. Run the installer. It installs anything missing, finds your Apple team and your iPhone, and asks if there's a choice:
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
