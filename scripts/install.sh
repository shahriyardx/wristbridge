#!/bin/sh
# Builds the debug APK, connects to the watch over wireless adb, installs and launches it.
# Wireless debugging must be on and this Mac paired with the watch (adb pair) once.
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}

name=$(timeout 6 dns-sd -B _adb-tls-connect._tcp 2>/dev/null | awk 'NR>4 && $2=="Add" {print $7; exit}')
[ -n "$name" ] || { echo "Watch not found. Turn on Wireless debugging and keep the screen awake."; exit 1; }
target=$(timeout 5 dns-sd -L "$name" _adb-tls-connect._tcp local. 2>/dev/null | sed -n 's/.*reached at \([^ ]*\) .*/\1/p' | head -1)
host=${WATCH_IP:-$(echo "$target" | cut -d: -f1)}
port=$(echo "$target" | cut -d: -f2)
case "$host" in *.local.) host=$(dscacheutil -q host -a name "${host%.}" | awk '/ip_address/ {print $2; exit}');; esac

adb connect "$host:$port" >/dev/null
export ANDROID_SERIAL="$host:$port"
./gradlew -q installDebug
adb shell am start -n dev.wristbridge/.MainActivity
