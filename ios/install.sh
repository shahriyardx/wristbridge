#!/usr/bin/env bash
# Builds WristBridge for your iPhone, installs and opens it. Asks for anything it needs and remembers it.
# With a free Apple ID the app expires after 7 days: just run this again.
set -euo pipefail
cd "$(dirname "$0")"

say() { printf '\033[1m%s\033[0m\n' "$*"; }
# Stops instead of looping when there's no one to answer (input closed).
ask() { local reply; if ! read -r -p "$1 " reply; then echo "No answer given; stopping." >&2; exit 1; fi; printf '%s' "$reply"; }
yes_no() { local r; r=$(ask "$1 [Y/n]"); [[ -z "$r" || "$r" =~ ^[Yy] ]]; }

# --- Tools -------------------------------------------------------------------------------------------
command -v xcodebuild >/dev/null || { echo "Install Xcode from the App Store first, then open it once." >&2; exit 1; }
if ! command -v xcodegen >/dev/null; then
  yes_no "xcodegen is needed to create the Xcode project. Install it with Homebrew?" || exit 1
  command -v brew >/dev/null || { echo "Install Homebrew first: https://brew.sh" >&2; exit 1; }
  brew install xcodegen
fi

# --- Apple team ---------------------------------------------------------------------------------------
# The team ID is in your Apple Development certificate (field OU). Xcode creates one when you sign in.
teams_from_keychain() {
  local tmp; tmp=$(mktemp -d)
  security find-certificate -a -c "Apple Development" -p 2>/dev/null |
    awk -v dir="$tmp" '/BEGIN CERT/ { n++ } { print > (dir "/" n ".pem") }'
  for pem in "$tmp"/*.pem; do
    [[ -f "$pem" ]] || continue
    subject=$(openssl x509 -in "$pem" -noout -subject 2>/dev/null) || continue
    team=$(sed -n 's/.*OU *= *\([A-Z0-9]\{10\}\).*/\1/p' <<<"$subject")
    name=$(sed -n 's/.*O *= *\([^,/]*\).*/\1/p' <<<"$subject")
    [[ -n "$team" ]] && echo "$team  $name"
  done | sort -u
  rm -rf "$tmp"
}

DEVELOPMENT_TEAM=${DEVELOPMENT_TEAM:-$(cat .team 2>/dev/null || true)}
if [[ -z "$DEVELOPMENT_TEAM" ]]; then
  teams=()
  while IFS= read -r line; do [[ -n "$line" ]] && teams+=("$line"); done < <(teams_from_keychain)
  if (( ${#teams[@]} == 0 )); then
    echo "No Apple Development certificate found." >&2
    echo "Open Xcode › Settings › Accounts, sign in with your Apple ID, then select your team and click Manage Certificates › + › Apple Development." >&2
    DEVELOPMENT_TEAM=$(ask "Or type your 10-character team ID:")
  elif (( ${#teams[@]} == 1 )); then
    DEVELOPMENT_TEAM=${teams[0]%% *}
    say "Using your Apple team ${teams[0]}"
  else
    echo "You have several Apple teams:"
    i=1; for t in "${teams[@]}"; do echo "  $i) $t"; i=$((i + 1)); done
    n=$(ask "Which one? [1-${#teams[@]}]")
    DEVELOPMENT_TEAM=${teams[$((n - 1))]%% *}
  fi
  [[ "$DEVELOPMENT_TEAM" =~ ^[A-Z0-9]{10}$ ]] || { echo "That doesn't look like a team ID." >&2; exit 1; }
  echo "$DEVELOPMENT_TEAM" > .team
fi
export DEVELOPMENT_TEAM

# --- iPhone -------------------------------------------------------------------------------------------
iphones() {
  xcrun devicectl list devices 2>/dev/null | awk '/iPhone/ && /available|connected/ {
    id = ""; for (i = 1; i <= NF; i++) if ($i ~ /^[0-9A-F]{8}-[0-9A-F]{16}$/) id = $i
    name = $0; sub(/  +.*/, "", name)
    if (id != "") print id "  " name
  }'
}

DEVICE=${DEVICE:-}
while [[ -z "$DEVICE" ]]; do
  found=()
  while IFS= read -r line; do [[ -n "$line" ]] && found+=("$line"); done < <(iphones)
  if (( ${#found[@]} == 1 )); then
    DEVICE=${found[0]%% *}
  elif (( ${#found[@]} > 1 )); then
    echo "Several iPhones are connected:"
    i=1; for f in "${found[@]}"; do echo "  $i) ${f#*  }"; i=$((i + 1)); done
    n=$(ask "Which one? [1-${#found[@]}]")
    DEVICE=${found[$((n - 1))]%% *}
  else
    echo "No iPhone found. Connect it with a cable, unlock it, tap Trust, and turn on"
    echo "Settings › Privacy & Security › Developer Mode (it restarts once)."
    ask "Press Enter when it's ready…" >/dev/null
  fi
done

# --- Build and install --------------------------------------------------------------------------------
say "Building WristBridge…"
xcodegen generate -q
mkdir -p build
if ! xcodebuild -project WristBridge.xcodeproj -scheme WristBridge -destination "id=$DEVICE" \
  -allowProvisioningUpdates -derivedDataPath build -quiet build > build/xcodebuild.log 2>&1; then
  grep -E 'error:' build/xcodebuild.log | sort -u | head -10 >&2
  echo "Build failed. Full log: ios/build/xcodebuild.log" >&2
  exit 1
fi
xcrun devicectl device install app --device "$DEVICE" build/Build/Products/Debug-iphoneos/WristBridge.app >/dev/null
if xcrun devicectl device process launch --device "$DEVICE" dev.wristbridge.ios >/dev/null 2>&1; then
  say "Installed and opened WristBridge."
else
  say "Installed WristBridge."
  echo "If it doesn't open: on the iPhone go to Settings › General › VPN & Device Management and trust your developer certificate."
fi
