#!/bin/sh
# Builds WristBridge for your iPhone, installs and opens it.
# Free Apple ID signing expires after 7 days: just run this again.
#
# First time: put your Apple team ID in ios/.team (Xcode › Settings › Accounts › your Apple ID › team),
# or run with DEVELOPMENT_TEAM=XXXXXXXXXX ios/install.sh
set -e
cd "$(dirname "$0")"

DEVELOPMENT_TEAM=${DEVELOPMENT_TEAM:-$(cat .team 2>/dev/null || true)}
if [ -z "$DEVELOPMENT_TEAM" ]; then
  echo "Set your Apple team ID first: echo YOUR_TEAM_ID > ios/.team" >&2
  exit 1
fi
export DEVELOPMENT_TEAM

# The first connected (or Wi-Fi paired) iPhone, unless DEVICE is set.
DEVICE=${DEVICE:-$(xcrun devicectl list devices 2>/dev/null | awk '/iPhone/ && /available|connected/ { for (i = 1; i <= NF; i++) if ($i ~ /^[0-9A-F]{8}-[0-9A-F]{16}$/) { print $i; exit } }')}
if [ -z "$DEVICE" ]; then
  echo "No iPhone found. Connect it with a cable, unlock it, and trust this Mac." >&2
  exit 1
fi

xcodegen generate -q
xcodebuild -project WristBridge.xcodeproj -scheme WristBridge -destination "id=$DEVICE" \
  -allowProvisioningUpdates -derivedDataPath build -quiet build
xcrun devicectl device install app --device "$DEVICE" build/Build/Products/Debug-iphoneos/WristBridge.app >/dev/null
xcrun devicectl device process launch --device "$DEVICE" dev.wristbridge.ios >/dev/null 2>&1 \
  && echo "Installed and opened WristBridge" \
  || echo "Installed WristBridge (unlock your iPhone and open it)"
