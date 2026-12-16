# WristBridge Phase 1: Watch App Design

Date: 2026-12-16
Status: approved by owner 2026-12-16

## Intent

An open-source, free alternative to "Bridge - Wear Sync" so a Samsung Galaxy Watch can be used with an iPhone. The owner rejected Bridge because it is paid, closed source, and its UI looks poor. Phase 1 is a Wear OS watch app that works **with no iPhone app at all**, using only Bluetooth services iOS already offers to any paired accessory. It is for the owner's personal use first; an App Store / public release may follow later, so the code should be clean enough to publish.

The watch app must look professional: Material 3 Expressive, matching Wear OS 6 system apps.

## Verified facts (spike, 2026-12-16)

- Target watch: Galaxy Watch7 SM-L310, Wear OS 6, Android 16 (SDK 36), build `L310XXS2BZF4`. Setup was done once with an Android phone.
- Wear OS hides the watch from classic Bluetooth discovery. A third-party app calling `BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE` makes it visible; the iPhone then pairs from Settings > Bluetooth. Spike code: `/Users/shahriyar/dev/apps/watch-discoverable-spike`.
- The resulting bond is DUAL (classic + LE). The system `HeadsetClientService` connects as HFP hands-free to the iPhone; the owner confirmed call audio works on the watch with zero custom code.
- The iPhone advertises to the watch: `Handsfree_AG`, `AudioSource` (A2DP), `PBAP_PSE`, `MAS`, `NAP`, battery, plus Apple-specific UUIDs.
- Install path: `adb` over Wi-Fi (wireless debugging). No Play Store.

## Goals

1. **Pairing / onboarding**: guide the user to make the watch discoverable and pair from iPhone Settings, then confirm the iPhone is bonded and connected. Re-runnable from settings.
2. **iPhone notifications on the watch** via ANCS: show every iOS notification as a native Wear OS notification (app name, title, body, time), remove it when iOS removes it, and offer the iOS positive/negative actions (e.g. answer/decline, clear).
3. **Music control** via AMS: now-playing screen (track, artist, album, progress if available, play/pause, next, previous, volume up/down) and a Tile for quick access.
4. **Contacts and recent calls** read from the iPhone over PBAP, shown in a searchable list; tapping a number dials via the existing HFP link (system dialer intent).
5. **Status at a glance**: home screen showing connection state to the iPhone and which features are live.

## Non-goals (Phase 1)

- Call audio/answering logic: handled by the system HFP stack already.
- Any iPhone app, health sync, camera shutter, file manager (Phase 2/3).
- Replying to messages (ANCS has no reply; not possible without iPhone-side help).
- Outgoing WhatsApp/VoIP calls (user does not want them).
- Play Store distribution, other watch brands, round/square layout matrix beyond what Wear Compose gives for free.

## Anti-goals

- Must not break or degrade the system HFP call link (e.g. by unbonding, toggling Bluetooth, or holding the classic link in a way that blocks calls).
- Must not require a cloud server or account. Everything local over Bluetooth.
- Must not drain the battery noticeably: no polling, no constant scanning; rely on bonded autoConnect and notifications.
- Must not look like a debug tool. No raw UUIDs or logs in the main UI (a hidden diagnostics screen is fine).

## Constraints

- Wear OS 6 / SDK 36 target; minSdk 33 (Wear OS 4) so Watch4+ on current firmware works.
- Kotlin, Gradle (version catalog), Jetpack Compose for Wear OS **Material 3** (`androidx.wear.compose:compose-material3`) with the Expressive components and motion: `AppScaffold`/`ScreenScaffold`, `TransformingLazyColumn`, `EdgeButton`, `TitleCard`, `ButtonGroup`, shape morphing, dynamic color from the watch theme.
- Tiles via `androidx.wear.protolayout` Material3 for the media tile.
- Background work survives with a foreground service of type `connectedDevice`; register with `CompanionDeviceManager` if it grants better background privileges on Wear OS 6 (builder to verify).
- iOS only reveals ANCS/AMS GATT services to a bonded device, and only when "Share System Notifications" is on for that device in iPhone Bluetooth settings. Onboarding must tell the user to turn it on.
- PBAP client is a hidden system API on Android (`BluetoothPbapClient`), so the app must speak PBAP itself: RFCOMM client socket to UUID `0000112F-...` (PBAP PSE), OBEX session, pull `telecom/pb.vcf` and `telecom/cch.vcf`, parse vCard 2.1/3.0. iOS asks the user to allow contact sync for the device.

## Approaches considered

1. **Fork Galaxios** (open source, tested on Galaxy Watch7, uses ANCS+AMS). Fastest start, but inherits someone else's structure and UI, and the owner wants code they own and a polished M3 Expressive UI.
2. **Everything at once** (watch + iPhone app). Delays a usable result; the iPhone app is limited by 7-day sideload expiry anyway.
3. **Phased, from scratch, watch-only first** — **chosen**. Phase 1 gives daily value with no iPhone app and no expiry. Galaxios/WearBridge may be read as reference for ANCS bonding quirks, respecting their licenses.

## Design

### Modules (single Gradle app module, packages by feature)

- `pairing`: discoverable request, bond state observation (`ACTION_BOND_STATE_CHANGED`, `ACTION_ACL_CONNECTED`), finding the bonded iPhone (device advertising `Handsfree_AG` + Apple UUIDs; persist its address).
- `ble`: one `BluetoothGatt` LE connection to the iPhone (`connectGatt(autoConnect = true, TRANSPORT_LE)`), service discovery, a serial command queue (Android GATT allows one outstanding op), MTU request, reconnect handling.
- `ancs`: Notification Source / Control Point / Data Source protocol; fetch app identifier, title, subtitle, message, date, positive/negative action labels; cache app display names; post/update/cancel Android notifications with `NotificationCompat`, one channel per iOS category; actions map to Perform Notification Action. Pre-existing notifications (EventFlags.PreExisting) are imported quietly.
- `ams`: Remote Command, Entity Update (Player, Queue, Track), Entity Attribute; exposes a `StateFlow<NowPlaying>`; mirrors into a `MediaSession` so the system's own media controls also work.
- `pbap`: RFCOMM + minimal OBEX client + vCard parser; repository with on-device cache (Room or DataStore; builder's choice) refreshed on demand and on connect.
- `service`: foreground `connectedDevice` service owning `ble`, `ancs`, `ams`; starts on boot and on ACL connect.
- `ui`: Compose Wear M3 Expressive screens.

Protocol parsers (ANCS, AMS, OBEX, vCard) are pure Kotlin with JVM unit tests using captured byte fixtures.

### Screens

```
 Home                 Now Playing           Contacts
 ┌──────────────┐     ┌──────────────┐      ┌──────────────┐
 │  iPhone ●    │     │  Song title  │      │ Search       │
 │  Connected   │     │  Artist      │      │ Recent calls │
 │ [Notifications]│   │ ⏮  ⏯  ⏭     │      │ Alice        │
 │ [Now playing]│     │  − vol +     │      │ Bob          │
 │ [Contacts]   │     │              │      │              │
 │ (Settings)   │     └──────────────┘      └──────────────┘
 └──────────────┘
```

- **Onboarding**: 3 steps (make visible, pair on iPhone, enable "Share System Notifications"), each auto-advancing on detected state, with an `EdgeButton` for the primary action.
- **Home**: status card + feature buttons in a `TransformingLazyColumn`.
- **Now Playing**: large expressive play/pause with shape morph, `ButtonGroup` for prev/next, volume via rotary/bezel input.
- **Contacts**: alphabetical list, search, recent calls on top; detail shows numbers; tap dials.
- **Settings**: per-app notification mute (by iOS bundle id), vibration on/off, re-pair, diagnostics.
- **Tile**: now-playing with play/pause/next.

Notifications appear in the system notification shade, not in a custom app list (native feel).

### Decisions from builder check (author's calls, owner may override)

- **First milestone is a go/no-go spike**: from the bonded watch, `connectGatt(TRANSPORT_LE)` to the iPhone and confirm the ANCS (`7905F431-B5CE-4E99-A40F-4B1E122D00D0`) and AMS (`89D3502B-0F36-433A-8EF4-C502AD55F8DC`) services are discovered and the iPhone shows "Share System Notifications". Only LE encryption is evidenced so far (from logs); nothing else proceeds until this passes.
- **Call notifications**: ANCS `IncomingCall` (category 1) is suppressed entirely, because the system HFP stack already shows its own ringing UI for cellular and CallKit/VoIP calls. `MissedCall` (category 2) and `Voicemail` are shown.
- **Tap to dial**: uses the system dial intent over the existing HFP link. Outgoing dialing is not yet verified on the SM-L310; if it fails, Contacts ships read-only and dialing is revisited.

### Owner decisions

- **Dismiss on watch is watch-only**: swiping a notification away cancels it locally and never sends an ANCS action to the iPhone. Only the explicit action buttons send Perform Notification Action.
- **iPhone only**: the Android setup phone is no longer paired. The app assumes a single bonded iPhone and need not filter Android-bridged notifications.
- **License: GPL-3.0.** Code from GPL-compatible projects (e.g. Galaxios, WearBridge, if their licenses allow) may be adapted with attribution.

### Testing

- JVM unit tests for all byte-level parsers and the GATT command queue.
- Manual on-device checklist on the SM-L310: pair from scratch, notification arrives/removes, actions (decline call, clear), music controls with Apple Music and Spotify, contacts pull, survive watch reboot and Bluetooth off/on, calls still work after all of the above.

## Left to the builder

- Exact Gradle/AGP/Compose versions (latest stable supporting compose-material3 Expressive).
- Storage choice for contacts cache and settings.
- Whether `CompanionDeviceManager` association is needed for reliable background.
- Icon and color details within M3 Expressive and dynamic color.
- App name/package: `WristBridge`, `dev.wristbridge` (my call; owner can rename).
