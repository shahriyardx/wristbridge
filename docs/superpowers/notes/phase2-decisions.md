# Phase 2 decisions and deferred items

## Decisions made on the owner's behalf

- Ruling: fixture test checks frame header+payload bytes, not JSON key order (org.json key order is unspecified); JSON payloads use sorted compact keys in fixtures.
- GATE PASSED (docs/superpowers/notes/phase2-gate.md). Ruling: watch advertises the service at low power while the iPhone app isn't subscribed — iOS retrieveConnectedPeripherals doesn't see the watch's server otherwise — cost: small advertising power draw while the iPhone app is away.
- Ruling: debug-only DebugReceiver (src/debug) for adb-driven ping/health checks — never in release builds.
- Ruling: calories dropped — SM-L310 only offers total Calories.
- Ruling: SampleSource.delete(ackedBefore, unackedBefore) replaces prune(now) on the source; retention math lives in HealthBatcher.prune — keeps the store dumb and the rule testable.
- Ruling: syncPaused takes a Long (first-use time when never acked) instead of Long? — same behaviour, simpler call site.
- Ruling: health permission requested from watch Settings ("Allow health access"), not onboarding — keeps first-run short. Granted via adb for testing.
- Ruling: plausibility ranges — steps 0…100k, HR 25…250 bpm, distance 0…200 km, floors 0…1000 per sample.
- Device: watch PSM 128 assigned, iPhone log "bulk channel open (psm 128)". Ruling: throughput measured during file transfer (Task 12) instead of a separate Diagnostics bulk test — same data path, one less debug UI.
- Ruling: iPhone camera runs only while the Camera tab is visible and app active (iOS rule); otherwise replies ready:false → watch shows "Open WristBridge on iPhone".
- Ruling: Camera tile launches MainActivity with route extra (no in-tile preview — tiles can't stream).
- Ruling: camera remote is now a Bluetooth HID consumer-control "Volume Up" shutter for the built-in iOS Camera app; iPhone Camera tab, preview streaming, and watch CameraRemote/CameraSession removed; CAMERA_* frames reserved. HID connects only while the watch Camera screen is open, so iOS doesn't treat the watch as a keyboard otherwise. Test `ShutterReportsTest` RED→GREEN. Device: HID connected to iPhone (state Ready); actual photo capture needs owner with Camera app open — checklist. Review Focus #4 (camera unreachable) now covered by the "Couldn't connect" state, not a unit test.
- Ruling: no image thumbnails in the Files list (each would be a full-file Bluetooth download); SF Symbols by type instead — cost: less visual list.
- Ruling: WatchLink.request/waitFor helper added; FILE_END for uploads goes on the bulk channel (matches watch handler), verdict FILE_RESULT over GATT.
- Ruling: media permissions on watch granted via adb for testing; a Settings toggle for them is not added (deferred minor: owner must grant once via adb or a future toggle).
- Ruling: Find iPhone uses a normal notification with sound (time-sensitive/critical alerts need entitlements a free account can't get) — cost: silenced by Focus/silent switch.
- fixed upgrade duplicates — first store id adopted without cursor reset (HealthSync.storeCheck) — tests testFirstStoreIdIsAdoptedWithoutResettingCursor / testChangedStoreIdResetsCursor / testSameOrMissingStoreKeepsCursor RED→GREEN. Ruling: data synced before this build keeps the old wb-<id> identifiers; new data uses wb-<store>-<id> — no duplicates since cursor is kept.

## Deferred minor issues

- HKHealthStore.save fails while iPhone locked → background syncs retry later; noisy lastError.
- FindWatch.ringtone static shared across threads; iPhone 'Stop ringing' state not reset when watch taps Found it.
- starting a new file action cancels the running one without a message.
- accent can differ between apps if changed while the watch is offline (no reconcile on connect); watch shows lavender for a frame at launch.
- HealthKit read permission not checked separately from write.
- disabled metrics are still acked/pruned on the watch, so re-enabling can't backfill them.
