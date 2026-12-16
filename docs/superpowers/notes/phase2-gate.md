# Phase 2 go/no-go gate

2026-12-16, SM-L310 + iPhone17,2 (iOS 26+), free signing.

- Discovery: watch advertises the WristBridge service at low power; iPhone app scanned, connected, saved the peripheral id. PASS.
- Exchange: iPhone subscribed to `events`, received HELLO (battery). Watch received the subscription. PASS.
- Background wake: iPhone locked ~2 min (app suspended), watch sent HEALTH_AVAILABLE; iPhone log shows `[bg] rx healthAvailable`. PASS.
- After a watch app reinstall the iPhone first logs "WristBridge service not found", then recovers via service-changed rediscovery within 2 s.
- Health Services passive types on SM-L310: Calories, Daily Calories, Daily Distance, Daily Elevation Gain, Daily Floors, Daily Steps, Distance, Elevation Gain, Floors, HeartRate, Steps. No active-only calories → calories are not synced (spec rule).

Result: GO.
