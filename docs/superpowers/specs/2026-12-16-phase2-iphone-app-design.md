# WristBridge Phase 2: iPhone App Design

Date: 2026-12-16
Status: approved 2026-12-16 (owner: "keep working until it's done"; open questions settled as author's calls below)

## Intent

Phase 1 made a Galaxy Watch usable with an iPhone with no iPhone app: notifications (ANCS), media (AMS), contacts and call history (PBAP), calls (system HFP). Phase 2 adds what needs code on the iPhone: **Apple Health sync, a camera remote, and a file manager**, in a native SwiftUI iPhone app with the iOS 26 Liquid Glass look. The owner wants "everything possible" a paid alternative (Bridge – Wear Sync) offers, but open source (GPL-3.0), free, and good-looking. Personal use first; maybe the App Store later, so code should stay publishable.

## Verified facts

- HealthKit works with the owner's **free** Apple ID team `YOUR_TEAM_ID`: a spike (`/Users/shahriyar/dev/apps/healthkit-spike`) signed with `com.apple.developer.healthkit`, got authorization and wrote a step sample (2026-12-16).
- iPhone: iPhone17,2, UDID `YOUR-IPHONE-UDID`, iOS 26+. Mac: Xcode 27.3, `xcodegen` installed. Owner trusted the dev certificate on the phone.
- Free signing: the app expires 7 days after each install; re-install from the Mac re-signs it. Phase 1 features keep working without the iPhone app.
- Watch: Galaxy Watch7 SM-L310, Wear OS 6 / Android 16 (SDK 36). Phase 1 app `dev.wristbridge` (Kotlin, Wear Compose M3, palette lavender `#D0BCFF` / peach `#FFB59B` / mint `#9CF2C8` on black). The watch and iPhone already share a DUAL (classic + LE) bond; the watch is LE central to the iPhone for ANCS/AMS.

## Goals

1. **Health → Apple Health.** Steps, heart rate, walking/running distance, floors climbed (and active calories only if Milestone 0 shows Health Services provides an active-only calorie type; total calories would inflate the Move ring, so they are dropped otherwise — author's call), recorded on the watch and written to Apple Health with WristBridge as the source. Background sync roughly every 15–30 min while in range; gaps (out of range, expired app) backfill on the next connection; never duplicate.
2. **Camera remote.** Watch Camera screen (and tile) with shutter, 3-second timer, front/back flip and a low-rate live preview (target 2–4 fps). The iPhone app must be open in the foreground (iOS rule); the watch shows "Open WristBridge on iPhone" otherwise. Photos save to the iPhone Photos library.
3. **File manager.** In the iPhone app: browse watch files, send photos from the iPhone library to the watch (they appear in the watch Gallery), and copy watch files to the iPhone (Photos for images/videos, Files app otherwise). Progress, cancel, and retry.
4. **iPhone app shell.** Tabs: Watch (connection, watch battery, last sync, expiry), Health (permissions, last sync per metric, "Sync now"), Camera (the viewfinder the watch drives), Files. Liquid Glass styling, matching the watch palette as accents.
5. **Expiry warning.** Local notification 1 day before the app's provisioning profile expires, and a banner in the Watch tab.
6. **Extras** (author's call, from Bridge's feature set): **Find iPhone** (watch button → iPhone posts a time-sensitive local notification with sound), **Find watch** (iPhone button → watch rings and vibrates until dismissed), **iPhone battery** shown on the watch Home card, and **delete watch files** from the iPhone Files tab.

## Non-goals

- Anything Phase 1 already does (notifications, media, contacts, calls) and message replies (impossible via ANCS).
- Sleep data (not exposed to third-party apps on Galaxy watches).
- Importing health history recorded before WristBridge was installed (Samsung Health history is not reachable through Health Services); onboarding says sync starts from install.
- Weather on the watch; video recording on the camera remote; Live Photo motion (Live Photos are sent as stills).
- Installing APKs on the watch (adb covers it).
- Mirroring watch settings (mutes, vibration) into the iPhone app.
- Wi-Fi or cloud transport; App Store submission.

## Anti-goals

- Must not break Phase 1: no unbonding, no Bluetooth toggling, no interference with ANCS/AMS/PBAP/HFP.
- Must not duplicate Health samples, even when batches are re-sent.
- Must not noticeably drain either battery: no polling loops; sensors via Health Services passive monitoring only.
- No raw protocol/debug UI outside a diagnostics screen.

## Constraints

- iPhone: SwiftUI, iOS 26 deployment target, Swift 6, CoreBluetooth, HealthKit, AVFoundation, PhotoKit. Project generated with `xcodegen` from `ios/project.yml` in this repo; team `YOUR_TEAM_ID`, bundle id `dev.wristbridge.ios`. Capabilities limited to what free signing allows (HealthKit verified; Background Modes `bluetooth-central` is a plist key, no entitlement).
- Watch: extend the existing Phase 1 app (same package, same single-threaded bridge scope, same theme). Health via `androidx.health:health-services-client` passive monitoring; Wear OS 6 health permissions.
- License GPL-3.0; both apps live in this repo (`app/` watch, `ios/` iPhone).

## Approaches considered

1. **Bluetooth: custom GATT service on the watch + L2CAP for bulk data** — **chosen** by the owner. Works anywhere, wakes the iPhone app in the background, reuses the proven link. Slower for big files (~100–150 KB/s).
2. Wi-Fi on the local network: fast, but only at home, poor background behaviour on iOS, watch Wi-Fi drains battery. Health sync would stop away from home.
3. Bluetooth plus Wi-Fi for big files: best throughput, two transports to build. Possible later add-on if files feel slow.

## Design

### Transport

- **Watch** hosts a `BluetoothGattServer` with a WristBridge service (new 128-bit UUID) over the existing LE link:
  - `control` (write with response): iPhone → watch requests.
  - `events` (notify): watch → iPhone messages (health batches, camera commands, status).
  - `l2capPsm` (read): the PSM of an L2CAP channel the watch listens on (`listenUsingL2capChannel`, encrypted) for bulk streams (file transfer, camera preview frames).
- **iPhone** is a `CBCentralManager` with a restore identifier and the `bluetooth-central` background mode. It finds the watch via `retrieveConnectedPeripherals(withServices:)` (the link already exists from Phase 1) and keeps a pending `connect` so iOS relaunches it when the watch is back in range.
- **Messages**: small length-prefixed frames (type byte + payload, payload JSON for control, raw bytes for media). One codec shared in spirit by both sides; each side has unit tests with shared byte fixtures checked into the repo.

### Health

- Watch: `PassiveMonitoringClient` registers for steps, heart rate, calories, distance, floors; a `PassiveListenerService` appends data points to a local SQLite table with a monotonic sequence id.
- Every ~15 min while connected, and on "Sync now", the watch notifies `events` that new data exists; the iPhone requests batches from its last acknowledged sequence id, writes them to HealthKit, then acknowledges. The watch prunes acknowledged rows older than 7 days, and keeps unacknowledged rows up to 30 days (oldest dropped first beyond that). If nothing is acknowledged for 24 h, the watch Home card shows "Health sync paused — open WristBridge on iPhone" (author's calls).
- HealthKit dedup: every sample carries `HKMetadataKeySyncIdentifier` (watch sample id) and `HKMetadataKeySyncVersion`, so re-sent batches replace rather than duplicate.

### Camera

- Watch Camera screen (+ tile): big cookie shutter, timer toggle, flip. Sends `camera.open/shutter/flip/timer` over `control`/`events`.
- iPhone Camera tab runs `AVCaptureSession`; while a watch session is active it streams downscaled JPEG preview frames (~240 px, quality ~0.5) over L2CAP, dropping frames when the channel backs up. Shutter → `AVCapturePhotoOutput` → saved to Photos (add-only permission) → watch shows a thumbnail confirmation.

### Files

- Watch exposes: images/videos/audio through MediaStore, plus a `WristBridge` folder in the app's storage. Incoming photos are inserted into MediaStore `Pictures/WristBridge` so the Gallery shows them.
- iPhone Files tab lists watch items (paged), sends picked photos (`PhotosPicker`), and receives files to Photos or the app's Documents folder (visible in the Files app via `UIFileSharingEnabled` / `LSSupportsOpeningDocumentsInPlace`).
- Videos can be sent too; the iPhone shows an estimated time first (~100–150 KB/s) and lets the user cancel.
- Delete: the iPhone can delete watch items (MediaStore delete or app-folder file), with a confirmation.
- Transfers stream over L2CAP with a header (name, size, type), chunk checksums, resume from offset after a drop, and cancel.

### Expiry

- At launch the iPhone app reads `embedded.mobileprovision` → `ExpirationDate`, schedules a local notification 24 h before, and shows a banner in the Watch tab.

### Milestones

0. **Go/no-go spike:** iPhone app discovers the watch's GATT service over the existing link, exchanges a message, and is woken in the background by a watch notification after being suspended. Also record which Health Services data types the SM-L310 supports (active vs total calories). Stop and report if the transport fails.
1. iPhone app shell + transport + Health sync end to end.
2. Camera remote.
3. File manager.
4. Extras (find iPhone, find watch, iPhone battery).

### Testing

- Unit tests: frame codec (both sides, shared fixtures), health batching/ack/dedup logic, transfer resume logic, expiry date parsing.
- Device checklist per milestone on SM-L310 + the owner's iPhone, including "Phase 1 still works" (notifications, music, contacts, calls).

## Left to the builder

- Exact UUIDs, frame layout details, JSON field names.
- Storage choice on the watch (Room vs plain SQLite).
- Whether L2CAP also carries control traffic once open.
- Tab icons and Liquid Glass component choices within the stated look.
