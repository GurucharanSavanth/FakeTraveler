#!/usr/bin/env bash
# drive.sh — install, drive and verify FakeTraveler v3 on an emulator over adb.
# Elements are addressed by their Compose testTag, which the app exposes as resource-id.
# Works on Linux and in Git Bash on Windows. Needs ANDROID_HOME; pick a device with ANDROID_SERIAL.
set -uo pipefail
export MSYS_NO_PATHCONV=1 # Git Bash would rewrite /sdcard/... into a Windows path

ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
ADB="$ANDROID_HOME/platform-tools/adb"
AVD="${AVD:-Pixel_10_Pro_XL}"
PKG=cl.coders.faketraveler
SHOTS="${SHOTS:-${TMPDIR:-/tmp}/ft-shots}"
APK="${APK:-app/build/outputs/apk/debug/app-debug.apk}"
mkdir -p "$SHOTS"

die() { echo "ERR: $*" >&2; exit 1; }
nodes() { "$ADB" exec-out uiautomator dump /dev/tty 2>/dev/null | tr '>' '\n'; }

# Center of the first node whose attribute $1 equals $2. Retries while the UI settles.
center() {
  local line
  for _ in 1 2 3 4 5; do
    line=$(nodes | grep -F -- "$1=\"$2\"" | head -1)
    if [ -n "$line" ]; then
      echo "$line" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' |
        awk '{print int(($1+$3)/2), int(($2+$4)/2)}'
      return
    fi
    sleep 0.5
  done
  return 1
}

tap() { local c; c=$(center resource-id "$1") || die "tag '$1' not on screen"; "$ADB" shell input tap $c; }
taptext() { local c; c=$(center text "$1") || die "text '$1' not on screen"; "$ADB" shell input tap $c; }

type_into() {
  tap "$1"
  "$ADB" shell "input keyevent KEYCODE_MOVE_END; input keyevent $(printf '67 %.0s' {1..24})"
  "$ADB" shell input text "$2"
}

boot() {
  "$ADB" shell true >/dev/null 2>&1 && { echo "device already up"; return; }
  "$ANDROID_HOME/emulator/emulator" -avd "$AVD" -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader_indirect >"$SHOTS/emulator.log" 2>&1 &
  "$ADB" wait-for-device
  until [ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
}

setup() {
  [ -f "$APK" ] || die "no APK at $APK (run ./gradlew :app:assembleDebug)"
  "$ADB" install -r "$APK" >/dev/null || die "install failed"
  "$ADB" shell appops set $PKG android:mock_location allow
  "$ADB" shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null # absent before 13
  "$ADB" shell settings put secure location_mode 3
}

launch() { "$ADB" shell am start -n $PKG/.MainActivity >/dev/null; }
ss() { "$ADB" exec-out screencap -p >"$SHOTS/${1:-shot}.png" && echo "$SHOTS/${1:-shot}.png"; }

# Ground truth: what the system reports, not what our UI claims. dumpsys keeps the last mock
# location after a stop, so whether we are mocking at all is asked of the service instead.
mockstatus() {
  "$ADB" shell dumpsys activity services $PKG | grep -q isForeground=true || { echo "not mocking"; return; }
  "$ADB" shell dumpsys location | grep -oE 'Location\[(gps|network|fused) [^]]*mock[^]]*' | sort -u
}

verify() {
  local want; want=$(printf '%.6f,%.6f' "$1" "$2")
  tap mode-FIXED; type_into lat "$1"; type_into lon "$2"
  "$ADB" shell input keyevent KEYCODE_BACK # hide the keyboard
  if mockstatus | grep -qF -- "$want"; then : # already there, and the button now reads Stop
  elif center resource-id apply >/dev/null; then tap apply; else tap start-stop; fi
  sleep 2
  if mockstatus | grep '\[gps' | grep -qF -- "$want"; then echo "PASS: gps reports mock $want"
  else mockstatus; die "gps does not report $want"; fi
}

cmd="${1:-help}"; shift || true
case "$cmd" in
  boot|setup|launch|tap|taptext|ss|mockstatus) "$cmd" "$@" ;;
  type) type_into "$@" ;;
  verify) verify "${1:--33.4489}" "${2:--70.6693}" ;;
  all) boot; setup; launch; verify "${1:--33.4489}" "${2:--70.6693}"; ss verify ;;
  quit) "$ADB" emu kill ;;
  *) echo "usage: drive.sh boot|setup|launch|tap TAG|taptext TEXT|type TAG TEXT|verify LAT LON|mockstatus|ss NAME|all LAT LON|quit" >&2; exit 1 ;;
esac
