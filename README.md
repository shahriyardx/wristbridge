<p align="center"><img src="docs/assets/logo.png" width="128" alt="WristBridge logo"></p>

# WristBridge

Use a Samsung Galaxy Watch (Wear OS 4+) with an iPhone. Open source, no iPhone app, no cloud.

Phase 1 is a watch app that talks to the Bluetooth services iOS already offers to paired accessories:
notifications (ANCS), media control (AMS) and contacts/call history (PBAP). Calls use the watch's
built-in hands-free support once the watch is paired in iPhone Settings > Bluetooth.

## What works

- **Notifications**: every iPhone notification shows on the watch, with the app's own actions (Clear, Decline…). Swiping away only clears it on the watch. Mute apps in Settings.
- **Music**: Now Playing screen, a tile, and the watch's own media controls drive whatever plays on the iPhone. Turn the bezel for volume.
- **Contacts and recent calls** from the iPhone, with tap to call.
- **Calls**: handled by the watch's built-in hands-free support.

## iPhone settings

On the iPhone, open Settings > Bluetooth, tap ⓘ next to the watch and turn on:

- **Share System Notifications** (notifications)
- **Sync Contacts** (contacts and recent calls)

## iPhone app (optional)

`ios/` holds a SwiftUI app (iOS 26, Liquid Glass) that adds:

- **Apple Health sync**: steps, heart rate, distance and floors from the watch, in the background while nearby.
- **Files**: browse watch files, send photos/videos to the watch, save watch files to the iPhone.
- **Find my watch / Find iPhone**, and the iPhone's battery on the watch.

The watch's **Camera** screen is a Bluetooth shutter for the iPhone's own Camera app; it needs no iPhone app.

Build and install with a free Apple ID (re-run every 7 days, the app warns a day before it expires):

```
ios/install.sh
```

Requires Xcode, `xcodegen` (`brew install xcodegen`), and the iPhone connected with Developer Mode on.

## Build and install

Requires JDK 17 and the Android SDK (compileSdk 37). The watch must have Wireless debugging on and be
paired with this Mac once (`adb pair <ip>:<port> <code>`).

```
scripts/install.sh
```

## License

GPL-3.0. See `LICENSE`.
