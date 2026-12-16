# Phase 2 device checklist

Watch: Galaxy Watch7 SM-L310 (Wear OS 6). iPhone: iPhone17,2, WristBridge iPhone app (free signing).

| Check | Result | Date |
|---|---|---|
| iPhone app finds the watch and connects (HELLO, battery) | Pass | 2026-12-16 |
| iPhone app woken in background by the watch (`[bg] rx healthAvailable`) | Pass | 2026-12-16 |
| Watch collects steps / distance (Health Services passive) | Pass | 2026-12-16 |
| Health sync REQUEST/BATCH/ACK end to end ("health synced to 4") | Pass | 2026-12-16 |
| Steps visible in Apple Health with WristBridge as source; Sync now twice adds no duplicates | Owner to confirm | |
| Heart rate appears in Apple Health after a few hours of wear | Owner to confirm | |
| L2CAP bulk channel opens (psm 128) | Pass | 2026-12-16 |
| Watch as camera shutter: HID connects, photo taken in iPhone Camera app | Pass (owner) | 2026-12-16 |
| Shutter 3 s timer | Owner to confirm | |
| Files: list watch files in iPhone Files tab | Owner to confirm | |
| Files: send a photo to the watch → appears in watch Gallery | Owner to confirm | |
| Files: save a watch file to iPhone (Photos / Files app) | Owner to confirm | |
| Files: delete a file sent from iPhone | Owner to confirm | |
| Find iPhone from watch Home → iPhone notification with sound | Owner to confirm | |
| Find my watch from iPhone → watch rings until "Found it" | Owner to confirm | |
| iPhone battery shown on watch Home card | Owner to confirm | |
| Expiry banner appears < 48 h before the 7-day signature expires | Owner to confirm (day 6) | |
| Phase 1 still works: notifications, music tile, contacts, a call rings on the watch | Owner to confirm | |
| iPhone Health tab: steps ring, distance/floors, heart-rate chart, 7-day bars | Owner to confirm | |
| Watch Health screen, Home health card, Health tile | Pass (renders; 0 steps while on desk) | 2026-12-16 |
| iPhone Settings: metric toggles stop syncing that metric | Owner to confirm | |
| iPhone Settings: watch vibration / per-app mutes change the watch | Owner to confirm | |
| iPhone Settings: sync interval 15/30/60 | Owner to confirm | |
| iPhone Settings: accent recolors iPhone app and watch | Owner to confirm | |
| Health still syncs after reinstalling the watch app (new store id) | Owner to confirm | |
| File transfer resumes after walking out of range mid-transfer | Owner to confirm | |
| Watch Bluetooth off/on: iPhone app reconnects (GATT + bulk) | Owner to confirm | |
