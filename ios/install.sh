#!/bin/sh
# Builds WristBridge for the connected iPhone, installs and launches it. Free signing: re-run every 7 days.
set -e
cd "$(dirname "$0")"
DEVICE=${DEVICE:-YOUR-IPHONE-UDID}
xcodegen generate -q
xcodebuild -project WristBridge.xcodeproj -scheme WristBridge -destination "id=$DEVICE" \
  -allowProvisioningUpdates -derivedDataPath build -quiet build
xcrun devicectl device install app --device "$DEVICE" build/Build/Products/Debug-iphoneos/WristBridge.app >/dev/null
xcrun devicectl device process launch --device "$DEVICE" dev.wristbridge.ios >/dev/null && echo "Launched WristBridge"
