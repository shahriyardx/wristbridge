#!/bin/sh
# Builds the release files into dist/: a signed watch APK and an .ipa for SideStore/AltStore.
# Needs the release key in ~/.wristbridge/keystore.properties (see CONTRIBUTING.md).
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
VERSION=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
[ -f "$HOME/.wristbridge/keystore.properties" ] || { echo "Missing ~/.wristbridge/keystore.properties" >&2; exit 1; }

rm -rf dist && mkdir -p dist
./gradlew -q testDebugUnitTest assembleRelease
cp app/build/outputs/apk/release/app-release.apk "dist/WristBridge-$VERSION.apk"

# Unsigned build, then ad-hoc signed with the entitlements so SideStore/AltStore keep HealthKit when re-signing.
(cd ios && xcodegen generate -q)
xcodebuild -project ios/WristBridge.xcodeproj -scheme WristBridge -configuration Release -destination 'generic/platform=iOS' \
  -derivedDataPath ios/build/ipa CODE_SIGNING_ALLOWED=NO -quiet build
mkdir -p dist/Payload
cp -R ios/build/ipa/Build/Products/Release-iphoneos/WristBridge.app dist/Payload/
codesign -f -s - --entitlements ios/WristBridge/WristBridge.entitlements dist/Payload/WristBridge.app
(cd dist && zip -qry "WristBridge-$VERSION.ipa" Payload && rm -rf Payload)
(cd dist && shasum -a 256 WristBridge-* > SHA256SUMS.txt)
ls -lh dist
