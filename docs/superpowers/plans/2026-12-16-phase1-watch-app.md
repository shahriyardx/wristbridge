# WristBridge Phase 1 Watch App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Wear OS app that pairs a Galaxy Watch with an iPhone and mirrors iPhone notifications (ANCS), controls iPhone media (AMS), and reads iPhone contacts/recent calls (PBAP), with no iPhone app.

**Architecture:** Single Gradle app module, packages by feature (`pairing`, `ble`, `ancs`, `ams`, `pbap`, `service`, `settings`, `ui`, `tile`). A foreground `connectedDevice` service owns one LE GATT connection to the bonded iPhone and feeds ANCS/AMS managers; PBAP runs on demand over an RFCOMM socket. All byte-level protocol code is pure Kotlin with JVM unit tests.

**Tech Stack:** Kotlin, Gradle (version catalog + wrapper), Jetpack Compose for Wear OS Material 3 (`androidx.wear.compose:compose-material3`, Expressive components), `androidx.wear.protolayout` Material3 Tiles, `androidx.media3` session for MediaSession, DataStore Preferences, JUnit4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-16-phase1-watch-app-design.md`

## Global Constraints

- Package / app id `dev.wristbridge`, app name `WristBridge`. License GPL-3.0.
- `compileSdk 36`, `targetSdk 36`, `minSdk 33`. Uses-feature `android.hardware.type.watch`; meta-data `com.google.android.wearable.standalone=true`.
- UI only from Wear Compose Material 3 (Expressive): `AppScaffold`, `ScreenScaffold`, `TransformingLazyColumn`, `EdgeButton`, `TitleCard`, `ButtonGroup`, dynamic color. No raw UUIDs/logs outside the Diagnostics screen.
- No cloud, no accounts, no network permission.
- Never unbond, disable Bluetooth, or open/hold HFP; call handling stays with the system.
- No polling or continuous scanning; bonded `autoConnect = true` only.
- Swipe-dismiss of a mirrored notification is watch-only; only explicit action buttons send ANCS Perform Notification Action.
- ANCS `IncomingCall` (category 1) is never posted; `MissedCall` (2) and `Voicemail` (3) are.
- Toolchain: `JAVA_HOME=/opt/homebrew/opt/openjdk@17`, `ANDROID_SDK_ROOT=/opt/homebrew/share/android-commandlinetools`. Device: SM-L310 over wireless adb (`WATCH_IP`, port from `dns-sd -B _adb-tls-connect._tcp` then `dns-sd -L <name> _adb-tls-connect._tcp local.`).
- Library versions: latest stable that supports compileSdk 36 and compose-material3 Expressive (builder's choice, pinned in `gradle/libs.versions.toml`).

## Protocol constants (verbatim, used across tasks)

```
CCCD                       00002902-0000-1000-8000-00805f9b34fb
ANCS service               7905F431-B5CE-4E99-A40F-4B1E122D00D0
  Notification Source      9FBF120D-6301-42D9-8C58-25E699A21DBD
  Control Point            69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9
  Data Source              22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB
AMS service                89D3502B-0F36-433A-8EF4-C502AD55F8DC
  Remote Command           9B3C81D8-57B1-4A8A-B8DF-0E56F7CA51C2
  Entity Update            2F7CABCE-808D-411F-9A0C-BB92BA96C102
  Entity Attribute         C6B2F38C-23AB-46D8-A6AB-A3A870BBD5D7
PBAP PSE (SDP)             0000112F-0000-1000-8000-00805F9B34FB
PBAP OBEX Target           796135F0-F0C5-11D8-0966-0800200C9A66
```

ANCS Notification Source (8 bytes): EventID(1: 0 Added, 1 Modified, 2 Removed), EventFlags(1: Silent 0x01, Important 0x02, PreExisting 0x04, PositiveAction 0x08, NegativeAction 0x10), CategoryID(1: 0 Other … 11 Entertainment), CategoryCount(1), NotificationUID(uint32 LE).
ANCS commands on Control Point: 0 GetNotificationAttributes(UID LE, attr list; Title=1/Subtitle=2/Message=3 followed by uint16 LE max length), 1 GetAppAttributes(AppIdentifier UTF-8 NUL-terminated, attr 0 DisplayName), 2 PerformNotificationAction(UID LE, ActionID 0 positive / 1 negative). Attribute IDs: AppIdentifier 0, Title 1, Subtitle 2, Message 3, MessageSize 4, Date 5 (`yyyyMMdd'T'HHmmSS`), PositiveActionLabel 6, NegativeActionLabel 7. Data Source responses: CommandID, UID or AppIdentifier, then tuples (AttrID u8, Length u16 LE, Value), possibly split over several notifications.
AMS: Remote Command IDs Play 0, Pause 1, TogglePlayPause 2, NextTrack 3, PreviousTrack 4, VolumeUp 5, VolumeDown 6. Entities Player 0 (Name 0, PlaybackInfo 1 = "state,rate,elapsed", Volume 2), Queue 1, Track 2 (Artist 0, Album 1, Title 2, Duration 3). Entity Update write = EntityID + AttributeIDs; notification = EntityID, AttributeID, Flags (bit0 Truncated), UTF-8 value. PlaybackInfo state 0 Paused, 1 Playing, 2 Rewinding, 3 FastForwarding.

## Review Focus

1. **ANCS Data Source response split across multiple notifications** (long messages, MTU 23 fallback) → reassembled into one complete notification, never posted half-filled. Test in Task 4.
2. **iPhone goes out of range and comes back** → ANCS re-sends PreExisting notifications with new UIDs; watch must not show duplicates or buzz again. Test in Task 5 (`NotificationMirror` keyed by app id + title + date, PreExisting posted silently).
3. **Notification removed before its attributes arrive** → no ghost notification posted. Test in Task 5.
4. **vCard names in non-Latin scripts / folded lines / quoted-printable** (vCard 2.1) → names display correctly. Test in Task 9.
5. **OBEX response spanning several packets (`0x90` Continue)** for a large phonebook → full list assembled. Test in Task 9.

---

### Task 1: Project scaffold, theme, and install script

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/dev/wristbridge/MainActivity.kt`, `app/src/main/java/dev/wristbridge/ui/theme/Theme.kt`, `app/src/main/java/dev/wristbridge/ui/home/HomeScreen.kt`
- Create: `scripts/install.sh`, `LICENSE` (GPL-3.0 text), `README.md`, `.gitignore`

**Interfaces:**
- Produces: `@Composable fun WristBridgeTheme(content: @Composable () -> Unit)`; `MainActivity` hosting `AppScaffold` + `SwipeDismissableNavHost` with route `"home"`; `scripts/install.sh` (resolves adb port via dns-sd, `adb connect`, `./gradlew installDebug`, launches app).

- [ ] **Step 1:** Install toolchain: `brew install gradle`; `sdkmanager --sdk_root=$ANDROID_SDK_ROOT "platforms;android-36" "build-tools;36.0.0"`. Generate wrapper with `gradle wrapper`.
- [ ] **Step 2:** Write the Gradle files and manifest per Global Constraints. `WristBridgeTheme` wraps `MaterialTheme` with `dynamicColorScheme(context) ?: ColorScheme()`. `HomeScreen` shows a `ScreenScaffold` with a `TransformingLazyColumn` containing a title "WristBridge" and an `EdgeButton` labelled "Set up".
- [ ] **Step 3:** Run `./gradlew assembleDebug testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 4:** Run `scripts/install.sh`. Expected: app launches on SM-L310 and Home renders on the round screen.
- [ ] **Step 5:** Commit `chore: scaffold WristBridge Wear OS app`.

### Task 2: Bonded iPhone discovery, LE connect, Diagnostics — GO/NO-GO GATE

**Files:**
- Create: `app/src/main/java/dev/wristbridge/pairing/PhoneLocator.kt`, `app/src/main/java/dev/wristbridge/ble/Uuids.kt`, `app/src/main/java/dev/wristbridge/ble/PhoneLink.kt`, `app/src/main/java/dev/wristbridge/ui/diagnostics/DiagnosticsScreen.kt`
- Test: `app/src/test/java/dev/wristbridge/pairing/PhoneLocatorTest.kt`

**Interfaces:**
- Produces: `object Uuids` with every constant above as `java.util.UUID`; `fun pickIphone(bonded: List<BondedDeviceInfo>): BondedDeviceInfo?` where `data class BondedDeviceInfo(val address: String, val name: String?, val uuids: List<String>)`; `class PhoneLink(context: Context)` exposing `val state: StateFlow<LinkState>` (`sealed interface LinkState { Disconnected; Connecting; Connected(val services: List<UUID>) }`), `fun connect(address: String)`, `fun close()`.

- [ ] **Step 1: Write failing test** `pickIphone returns device advertising Handsfree_AG and Apple UUID` — input list with a headset (only `0000110b`) and an iPhone (`0000111f` Handsfree_AG + `00000000-deca-fade-deca-deafdecacafe`); assert returns the iPhone. Second test: empty list → `null`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest --tests '*PhoneLocatorTest*'`. Expected: FAIL (unresolved reference).
- [ ] **Step 3:** Implement `pickIphone` (match Handsfree_AG `0000111f-…` and the Apple UUID) and `PhoneLink` (`connectGatt(ctx, true, cb, TRANSPORT_LE)`, `requestMtu(512)`, `discoverServices()`, publish service UUIDs). `DiagnosticsScreen` lists bonded iPhone name/address, link state, and each discovered service UUID with a ✓ for ANCS and AMS. Route `"diagnostics"` from Home.
- [ ] **Step 4:** Run unit tests: PASS. Install; on iPhone ensure watch's "Share System Notifications" is on.
- [ ] **Step 5: GATE.** On device, Diagnostics must show ANCS ✓ and AMS ✓. If not: stop, record what was discovered and the iPhone Bluetooth settings state in `docs/superpowers/notes/ancs-gate.md`, and report to the owner before any further task.
- [ ] **Step 6:** Commit `feat: locate bonded iPhone and probe ANCS/AMS over LE`.

### Task 3: Serial GATT operation queue

**Files:**
- Create: `app/src/main/java/dev/wristbridge/ble/GattQueue.kt`
- Modify: `app/src/main/java/dev/wristbridge/ble/PhoneLink.kt` (route all reads/writes/descriptor writes through the queue)
- Test: `app/src/test/java/dev/wristbridge/ble/GattQueueTest.kt`

**Interfaces:**
- Produces: `class GattQueue(scope: CoroutineScope, timeoutMs: Long = 5_000, execute: (GattOp) -> Boolean)` with `suspend fun submit(op: GattOp): Int` (returns GATT status, `-1` on timeout), `fun onComplete(status: Int)` (called from `BluetoothGattCallback`), `fun clear()`; `sealed interface GattOp { WriteChar(uuid, bytes, withResponse); EnableNotify(charUuid); Read(uuid) }`. `PhoneLink` gains `suspend fun write(charUuid: UUID, bytes: ByteArray)`, `suspend fun enableNotifications(charUuid: UUID)`, and `val notifications: SharedFlow<Pair<UUID, ByteArray>>`.

- [ ] **Step 1: Write failing tests:** `ops run strictly one at a time` (second op not started until `onComplete`); `timeout advances queue` (no completion within `timeoutMs` → next op starts, failed op reports error); `clear on disconnect drops pending ops`.
- [ ] **Step 2:** Run tests: FAIL.
- [ ] **Step 3:** Implement with a `Channel<GattOp>` consumer coroutine and `withTimeout`.
- [ ] **Step 4:** Run tests: PASS.
- [ ] **Step 5:** Commit `feat: serial GATT operation queue`.

### Task 4: ANCS codec

**Files:**
- Create: `app/src/main/java/dev/wristbridge/ancs/AncsCodec.kt`, `app/src/main/java/dev/wristbridge/ancs/AncsModels.kt`
- Test: `app/src/test/java/dev/wristbridge/ancs/AncsCodecTest.kt`

**Interfaces:**
- Produces: `data class NotificationEvent(val eventId: Int, val flags: Int, val category: Int, val uid: Long)`; `fun parseNotificationSource(b: ByteArray): NotificationEvent`; `fun getNotificationAttributes(uid: Long): ByteArray` (requests AppIdentifier, Title 64, Subtitle 64, Message 512, Date, PositiveActionLabel, NegativeActionLabel); `fun getAppAttributes(appId: String): ByteArray`; `fun performAction(uid: Long, positive: Boolean): ByteArray`; `class DataSourceAssembler { fun feed(chunk: ByteArray): AncsResponse? }` returning `sealed interface AncsResponse { NotificationAttrs(uid: Long, attrs: Map<Int, String>); AppAttrs(appId: String, attrs: Map<Int, String>) }` only when complete. `fun parseAncsDate(s: String): java.time.LocalDateTime?`.

- [ ] **Step 1: Write failing tests:**
  - `parseNotificationSource` on `00 18 04 01 2A 00 00 00` → `NotificationEvent(0, 0x18, 4, 42)`.
  - `getNotificationAttributes(42)` → bytes `00 2A 00 00 00 00 01 40 00 02 40 00 03 00 02 05 06 07`.
  - `performAction(42, false)` → `02 2A 00 00 00 01`.
  - `assembler reassembles response split across three chunks` → returns `null`, `null`, then `NotificationAttrs(42, {0:"com.apple.MobileSMS", 1:"Alice", 3:"Hi 👋"...})` (Review Focus 1).
  - `assembler handles zero-length attribute` → value `""`.
  - `parseAncsDate("20261216T183405")` → `2026-12-16T18:34:05`.
- [ ] **Step 2:** Run tests: FAIL.
- [ ] **Step 3:** Implement. Assembler knows the requested attribute list per command so it can tell when the tuple list is complete.
- [ ] **Step 4:** Run tests: PASS.
- [ ] **Step 5:** Commit `feat: ANCS codec and data source reassembly`.

### Task 5: Notification mirroring

**Files:**
- Create: `app/src/main/java/dev/wristbridge/ancs/AncsClient.kt`, `app/src/main/java/dev/wristbridge/ancs/NotificationMirror.kt`, `app/src/main/java/dev/wristbridge/ancs/AncsActionReceiver.kt`
- Test: `app/src/test/java/dev/wristbridge/ancs/NotificationMirrorTest.kt`

**Interfaces:**
- Consumes: `PhoneLink.write/enableNotifications/notifications` (Task 3), codec (Task 4).
- Produces: `class NotificationMirror(poster: Poster, muted: () -> Set<String>)` with `fun onEvent(e: NotificationEvent): Request?` (`Request.FetchAttrs(uid)` or null), `fun onAttrs(a: NotificationAttrs, appName: String?)`, `fun onDisconnect()`; `interface Poster { fun post(n: MirroredNotification); fun cancel(key: String) }`; `data class MirroredNotification(val key: String, val uid: Long, val appId: String, val appName: String, val title: String, val body: String, val time: LocalDateTime?, val category: Int, val silent: Boolean, val positiveLabel: String?, val negativeLabel: String?)`. `AncsClient(link, mirror, context)` wires it to the link and posts via `NotificationManagerCompat` (one channel per category, group per appId, actions are broadcasts to `AncsActionReceiver` carrying uid + positive flag). Delete intent only cancels locally.

- [ ] **Step 1: Write failing tests:**
  - `IncomingCall category is never fetched or posted`.
  - `Added then attrs posts once with correct fields`.
  - `Removed before attrs arrive posts nothing` (Review Focus 3).
  - `Removed after post cancels by key`.
  - `PreExisting posts silent=true`.
  - `reconnect with new UIDs for same appId+title+date does not repost or buzz` (Review Focus 2).
  - `muted appId is not posted`.
- [ ] **Step 2:** Run tests: FAIL.
- [ ] **Step 3:** Implement. `key` = `"$appId|$title|$date"`; maintain `uid → key` map, rebuilt after `onDisconnect`. Cache app display names from GetAppAttributes.
- [ ] **Step 4:** Run tests: PASS. Install; send an iMessage to the iPhone: appears on watch with app name; delete on iPhone removes it; a missed call shows; an incoming call shows only the system call UI.
- [ ] **Step 5:** Commit `feat: mirror iPhone notifications via ANCS`.

### Task 6: Foreground service and auto start

**Files:**
- Create: `app/src/main/java/dev/wristbridge/service/BridgeService.kt`, `app/src/main/java/dev/wristbridge/service/BootReceiver.kt`
- Modify: `app/src/main/AndroidManifest.xml` (service `foregroundServiceType="connectedDevice"`, permissions `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS`, `BLUETOOTH_CONNECT`, `RECEIVE_BOOT_COMPLETED`; receiver for `BOOT_COMPLETED` and `BluetoothDevice.ACTION_ACL_CONNECTED`)

**Interfaces:**
- Consumes: `PhoneLink`, `AncsClient` (and later `AmsClient`, Task 7).
- Produces: `BridgeService.start(context)`; `object BridgeState { val link: StateFlow<LinkState>; val nowPlaying: StateFlow<NowPlaying?> }` as the single source the UI reads.

- [ ] **Step 1:** Implement service: on start, `pickIphone` over bonded devices, `PhoneLink.connect`, start ANCS (and AMS once Task 7 lands). Ongoing notification is low-importance, text "Connected to <iPhone name>".
- [ ] **Step 2:** Run `./gradlew assembleDebug testDebugUnitTest`: PASS.
- [ ] **Step 3:** Device check: reboot watch (`adb reboot`) → notifications arrive without opening the app; toggle iPhone Bluetooth off/on → reconnects within 30 s; place a phone call → audio still on watch.
- [ ] **Step 4:** Commit `feat: background bridge service with auto start`.

### Task 7: AMS media control

**Files:**
- Create: `app/src/main/java/dev/wristbridge/ams/AmsCodec.kt`, `app/src/main/java/dev/wristbridge/ams/AmsClient.kt`, `app/src/main/java/dev/wristbridge/ams/MediaSessionMirror.kt`
- Test: `app/src/test/java/dev/wristbridge/ams/AmsCodecTest.kt`

**Interfaces:**
- Produces: `data class NowPlaying(val player: String, val title: String, val artist: String, val album: String, val durationSec: Double?, val state: Int, val elapsedSec: Double?, val volume: Float?)`; `fun subscribeTrack(): ByteArray` (`02 00 01 02 03`), `fun subscribePlayer(): ByteArray` (`00 00 01 02`), `fun command(id: Int): ByteArray`; `fun applyUpdate(current: NowPlaying, b: ByteArray): NowPlaying`; `AmsClient.send(command: Int)`; `MediaSessionMirror` exposes `NowPlaying` as a media3 `MediaSession` whose play/pause/next/prev call `AmsClient.send`.

- [ ] **Step 1: Write failing tests:** `applyUpdate Track Title`, `applyUpdate PlaybackInfo "1,1.0,12.5" → state 1 elapsed 12.5`, `applyUpdate truncated flag keeps value`, `subscribeTrack bytes`, `command(2) == byteArrayOf(2)`.
- [ ] **Step 2:** Run tests: FAIL.
- [ ] **Step 3:** Implement and wire into `BridgeService`.
- [ ] **Step 4:** Run tests: PASS. Device: play Apple Music and Spotify on iPhone → `BridgeState.nowPlaying` updates; system media controls on watch control the iPhone.
- [ ] **Step 5:** Commit `feat: control iPhone media via AMS`.

### Task 8: Now Playing screen and Tile

**Files:**
- Create: `app/src/main/java/dev/wristbridge/ui/media/NowPlayingScreen.kt`, `app/src/main/java/dev/wristbridge/tile/NowPlayingTileService.kt`
- Modify: manifest (tile service + preview), Home (route `"media"`)

**Interfaces:**
- Consumes: `BridgeState.nowPlaying`, `AmsClient.send`.

- [ ] **Step 1:** Screen: title/artist with marquee, large play/pause `IconButton` with shape morph on toggle, `ButtonGroup` prev/next, rotary input sends VolumeUp/VolumeDown (one command per detent, debounced 100 ms), empty state "Nothing playing on iPhone".
- [ ] **Step 2:** Tile (protolayout material3): title, artist, play/pause and next as clickable `LoadAction` → broadcast to `AmsClient`. Refresh tile on `nowPlaying` change via `TileService.getUpdater`.
- [ ] **Step 3:** `./gradlew assembleDebug`: PASS. Device: screen and tile both control playback; tile updates on track change.
- [ ] **Step 4:** Commit `feat: now playing screen and tile`.

### Task 9: PBAP client and vCard parser

**Files:**
- Create: `app/src/main/java/dev/wristbridge/pbap/Obex.kt`, `app/src/main/java/dev/wristbridge/pbap/VCard.kt`, `app/src/main/java/dev/wristbridge/pbap/PbapClient.kt`, `app/src/main/java/dev/wristbridge/pbap/ContactsRepository.kt`
- Test: `app/src/test/java/dev/wristbridge/pbap/ObexTest.kt`, `app/src/test/java/dev/wristbridge/pbap/VCardTest.kt`

**Interfaces:**
- Produces: `data class Contact(val name: String, val numbers: List<Phone>)`, `data class Phone(val label: String, val number: String)`, `data class CallEntry(val name: String?, val number: String, val type: String, val time: LocalDateTime?)`; `fun parseVCards(text: String): List<VCardEntry>`; `object Obex { fun connect(target: ByteArray): ByteArray; fun get(name: String, type: String): ByteArray; fun parseResponse(b: ByteArray): ObexResponse }`; `class PbapClient(socketFactory: () -> Pair<InputStream, OutputStream>)` with `suspend fun pullPhonebook(): List<Contact>` and `suspend fun pullCallHistory(): List<CallEntry>`; `ContactsRepository` with `val contacts: StateFlow<List<Contact>>`, `val recent: StateFlow<List<CallEntry>>`, `suspend fun refresh()`, cached in a JSON file in `filesDir`.

- [ ] **Step 1: Write failing tests:**
  - `Obex.connect` encodes opcode `0x80`, version `0x10`, flags `0x00`, max packet `0xFFFF`, Target header `0x46` with the PBAP target UUID.
  - `PbapClient assembles multi-packet GET (0x90 then 0xA0)` with a fake stream (Review Focus 5).
  - `parseVCards` vCard 3.0 with two TEL types.
  - `parseVCards` vCard 2.1 `N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=E5=BC=A0;=E4=B8=89` → name `张 三`-style decoded correctly, plus a folded line (Review Focus 4).
  - `parseVCards` call history entry `X-IRMC-CALL-DATETIME;MISSED:20261216T101500` → type `missed`, time set.
- [ ] **Step 2:** Run tests: FAIL.
- [ ] **Step 3:** Implement. Socket: `device.createRfcommSocketToServiceRecord(PBAP PSE UUID)`. GET name `telecom/pb.vcf` and `telecom/cch.vcf`, type `x-bt/phonebook`, app params Format = vCard 3.0.
- [ ] **Step 4:** Run tests: PASS. Device: refresh → iPhone asks to allow contact sync; after allowing, contact count matches iPhone.
- [ ] **Step 5:** Commit `feat: read iPhone contacts and call history over PBAP`.

### Task 10: Contacts screen and dialing

**Files:**
- Create: `app/src/main/java/dev/wristbridge/ui/contacts/ContactsScreen.kt`, `app/src/main/java/dev/wristbridge/ui/contacts/ContactDetailScreen.kt`
- Modify: Home (route `"contacts"`, `"contact/{index}"`)

**Interfaces:**
- Consumes: `ContactsRepository`.

- [ ] **Step 1:** List: "Recent" section (last 10 `CallEntry`, missed in error color) then A–Z contacts in `TransformingLazyColumn`; search via `RemoteInput` text entry; pull-to-refresh replaced by a "Refresh" `EdgeButton`. Detail: one `Button` per number; tap fires `Intent(ACTION_CALL, "tel:<n>")` with `CALL_PHONE` permission, falling back to `ACTION_DIAL` if no handler.
- [ ] **Step 2:** `./gradlew assembleDebug`: PASS.
- [ ] **Step 3:** Device: tap a number → call is placed through iPhone with audio on watch. If no call happens, set detail buttons to display-only, note it in README, and report to owner.
- [ ] **Step 4:** Commit `feat: contacts and recent calls screens`.

### Task 11: Onboarding, Home status, Settings

**Files:**
- Create: `app/src/main/java/dev/wristbridge/pairing/DiscoverableRequester.kt`, `app/src/main/java/dev/wristbridge/ui/onboarding/OnboardingScreen.kt`, `app/src/main/java/dev/wristbridge/settings/SettingsStore.kt`, `app/src/main/java/dev/wristbridge/ui/settings/SettingsScreen.kt`
- Modify: `HomeScreen.kt`, `MainActivity.kt` (start destination `"onboarding"` when no bonded iPhone, else `"home"`), `NotificationMirror` caller (muted set + vibration from `SettingsStore`)

**Interfaces:**
- Produces: `SettingsStore(context)` with `val mutedApps: Flow<Set<String>>`, `val vibrate: Flow<Boolean>`, `suspend fun setMuted(appId: String, muted: Boolean)`, `suspend fun setVibrate(on: Boolean)`; `val seenApps: Flow<Map<String, String>>` (appId → display name, written by `AncsClient`).

- [ ] **Step 1:** Onboarding: three pages — (1) "Make watch visible" `EdgeButton` → `ACTION_REQUEST_DISCOVERABLE` 300 s (same flow as spike); (2) "On iPhone: Settings > Bluetooth > <watch name>" — auto-advances on `ACTION_BOND_STATE_CHANGED` BONDED for an iPhone; (3) "Turn on Share System Notifications" — auto-advances when `LinkState.Connected` lists ANCS. Then starts `BridgeService` and opens Home.
- [ ] **Step 2:** Home: `TitleCard` with iPhone name and status dot (Connected / Reconnecting / Not paired), feature buttons Notifications status, Now playing, Contacts, Settings.
- [ ] **Step 3:** Settings: vibration toggle, per-app mute toggles from `seenApps`, "Pair again" (opens onboarding), "Diagnostics".
- [ ] **Step 4:** `./gradlew assembleDebug testDebugUnitTest`: PASS.
- [ ] **Step 5:** Device: forget watch on iPhone, run onboarding from scratch to a working notification; mute Messages → iMessages stop appearing.
- [ ] **Step 6:** Commit `feat: onboarding, home status and settings`.

### Task 12: Final device checklist and docs

**Files:**
- Modify: `README.md` (what it does, limits, build/install via `scripts/install.sh`, iPhone settings to enable, GPL-3.0)
- Create: `docs/superpowers/notes/phase1-device-checklist.md`

- [ ] **Step 1:** Run full checklist on SM-L310 and record pass/fail with date: pairing from scratch; notification add/remove; positive/negative actions; missed call; incoming call shows only system UI; Apple Music + Spotify control; tile; contacts pull; dialing; watch reboot; iPhone Bluetooth off/on; calls still work afterwards; battery drain over 8 h idle connected (note % used).
- [ ] **Step 2:** `./gradlew lint testDebugUnitTest assembleRelease` (debug-signed release OK). Expected: no lint errors.
- [ ] **Step 3:** Commit `docs: phase 1 README and device checklist`.
