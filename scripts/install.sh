#!/usr/bin/env bash
# Builds WristBridge and installs it on your Galaxy Watch over Wi-Fi. Asks for anything it needs.
# Optional overrides: WATCH=<ip:port> to skip discovery, JAVA_HOME / ANDROID_HOME for custom installs.
set -euo pipefail
cd "$(dirname "$0")/.."

say() { printf '\033[1m%s\033[0m\n' "$*"; }
# Stops instead of looping when there's no one to answer (input closed).
ask() { local reply; if ! read -r -p "$1 " reply; then echo "No answer given; stopping." >&2; exit 1; fi; printf '%s' "$reply"; }
yes_no() { local r; r=$(ask "$1 [Y/n]"); [[ -z "$r" || "$r" =~ ^[Yy] ]]; }
need_brew() { command -v brew >/dev/null || { echo "Homebrew is needed to install $1: https://brew.sh" >&2; exit 1; }; }

# --- Tools -------------------------------------------------------------------------------------------
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}
if [[ ! -x "$JAVA_HOME/bin/java" ]]; then
  yes_no "Java 17 is needed to build the watch app. Install it with Homebrew?" || exit 1
  need_brew "Java 17"; brew install openjdk@17
fi
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
if [[ ! -d "$ANDROID_HOME" ]]; then
  yes_no "The Android SDK is needed. Install it with Homebrew?" || exit 1
  need_brew "the Android SDK"; brew install --cask android-commandlinetools
  yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null || yes | sdkmanager --licenses >/dev/null
fi
if ! command -v adb >/dev/null; then
  yes_no "adb is needed to talk to the watch. Install it with Homebrew?" || exit 1
  need_brew "adb"; brew install --cask android-platform-tools
fi

# --- Find the watch ----------------------------------------------------------------------------------
# Watches with Wireless debugging on announce themselves on the network.
discover() {
  local names name target host port serial
  # Watches adb is already connected to (they stop announcing themselves while the screen is off).
  for serial in $(adb devices | awk 'NR > 1 && $2 == "device" && $1 ~ /:/ { print $1 }'); do
    adb -s "$serial" shell getprop ro.build.characteristics 2>/dev/null | grep -q watch && echo "$serial"
  done
  names=$( (dns-sd -B _adb-tls-connect._tcp & pid=$!; sleep 4; kill "$pid") 2>/dev/null | awk '$2 == "Add" { print $7 }' | sort -u)
  for name in $names; do
    target=$( (dns-sd -L "$name" _adb-tls-connect._tcp local. & pid=$!; sleep 2; kill "$pid") 2>/dev/null | sed -n 's/.*reached at \([^ ]*\) .*/\1/p' | head -1)
    host=${target%:*}; port=${target##*:}
    [[ -z "$host" || -z "$port" ]] && continue
    if [[ "$host" == *.local. ]]; then host=$(dscacheutil -q host -a name "${host%.}" | awk '/ip_address/ { print $2; exit }'); fi
    [[ -n "$host" ]] && echo "$host:$port"
  done
}

pair_new_watch() {
  say "Let's pair this computer with your watch (once)."
  echo "On the watch: Settings › Developer options › Wireless debugging › Pair new device."
  local pair code
  pair=$(ask "Enter the IP address & port shown there (e.g. 192.168.1.20:37123):")
  code=$(ask "Enter the 6-digit pairing code:")
  adb pair "$pair" "$code"
}

pick_watch() {
  if [[ -n "${WATCH:-}" ]]; then echo "$WATCH"; return; fi
  local found=()
  while :; do
    echo "Looking for watches on your Wi-Fi…" >&2
    found=()
    while IFS= read -r line; do [[ -n "$line" ]] && found+=("$line"); done < <(discover | awk '!seen[$0]++')
    if (( ${#found[@]} == 1 )); then echo "${found[0]}"; return; fi
    if (( ${#found[@]} > 1 )); then
      echo "Found several devices:" >&2
      local i=1; for f in "${found[@]}"; do echo "  $i) $f" >&2; i=$((i + 1)); done
      local n; n=$(ask "Which one is your watch? [1-${#found[@]}]")
      echo "${found[$((n - 1))]}"; return
    fi
    echo "No watch found. On the watch, turn on Settings › Developer options › Wireless debugging," >&2
    echo "keep its screen on, and make sure it's on the same Wi-Fi as this computer." >&2
    local choice; choice=$(ask "Press Enter to search again, type p to pair a new watch, or type the IP:port yourself:")
    case "$choice" in
      "") ;;
      p|P) pair_new_watch >&2 ;;
      *) echo "$choice"; return ;;
    esac
  done
}

WATCH_ADDR=$(pick_watch)
if ! adb connect "$WATCH_ADDR" | grep -q "connected"; then
  echo "Couldn't connect to $WATCH_ADDR." >&2
  if yes_no "Is this a watch you haven't paired with this computer yet? Pair it now?"; then
    pair_new_watch && adb connect "$WATCH_ADDR" >/dev/null
  else
    exit 1
  fi
fi
export ANDROID_SERIAL="$WATCH_ADDR"
model=$(adb shell getprop ro.product.model | tr -d '\r')
say "Installing WristBridge on ${model}…"

# --- Build and install --------------------------------------------------------------------------------
./gradlew -q installDebug
adb shell am start -n dev.wristbridge/.MainActivity >/dev/null
say "Done. Open WristBridge on the watch to finish setup."
