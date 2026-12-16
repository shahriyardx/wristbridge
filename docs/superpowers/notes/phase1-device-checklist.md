# Phase 1 device checklist

Watch: Galaxy Watch7 SM-L310, Wear OS 6. Phone: iPhone (iOS, paired via Settings > Bluetooth).

| Check | Result | Date |
|---|---|---|
| LE link finds ANCS + AMS | Pass | 2026-12-16 |
| iPhone notifications appear (Reddit, FaceTime, missed call) | Pass | 2026-12-16 |
| Pre-existing notifications arrive silently | Pass | 2026-12-16 |
| Missed call with empty app id gets a label | Pass (fixed) | 2026-12-16 |
| Media session mirrors iPhone playback (YouTube) | Pass | 2026-12-16 |
| Now Playing tile shows live track, play/pause/next | Pass (display); buttons: owner to confirm | 2026-12-16 |
| Reconnect after app restart | Pass, 65 ms (direct connect fix) | 2026-12-16 |
| Calls ring and play audio on the watch (system HFP) | Pass (owner) | 2026-12-16 |
| Contacts pull over PBAP | Pass (after "Sync Contacts" on) | 2026-12-16 |
| Notification action buttons (Clear/Decline) reach iPhone | Owner to confirm | |
| Incoming call shows only the system call UI | Owner to confirm | |
| WhatsApp call audio on watch | Owner to confirm | |
| Dial from Contacts | Owner to confirm (after contacts sync) | |
| Watch reboot: bridge starts without opening the app | Owner to confirm | |
| iPhone Bluetooth off/on: reconnects within 30 s | Owner to confirm | |
| Watch Bluetooth off/on: app link reconnects | Pass | 2026-12-16 |
| Watch Bluetooth off/on: calls (system HFP) | Fail: HFP stays down until iPhone taps the watch in Bluetooth settings; then calls work (owner) | 2026-12-16 |
| Calls still work after all of the above | Owner to confirm | |
| Battery use over 8 h connected | Owner to measure | |
