# WristBridge

Use a Samsung Galaxy Watch (Wear OS 4+) with an iPhone. Open source, no iPhone app, no cloud.

Phase 1 is a watch app that talks to the Bluetooth services iOS already offers to paired accessories:
notifications (ANCS), media control (AMS) and contacts/call history (PBAP). Calls use the watch's
built-in hands-free support once the watch is paired in iPhone Settings > Bluetooth.

## Build and install

Requires JDK 17 and the Android SDK (compileSdk 37). The watch must have Wireless debugging on and be
paired with this Mac once (`adb pair <ip>:<port> <code>`).

```
scripts/install.sh
```

## License

GPL-3.0. See `LICENSE`.
