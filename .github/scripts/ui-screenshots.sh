#!/usr/bin/env bash
# Installs the debug APK on a running emulator, opens the main and the add-place
# screens, and saves a screenshot and the view bounds of each into screenshots/.
set -euo pipefail
PKG=com.alexliu.positionnotify
OUT=screenshots
mkdir -p "$OUT"

adb install -r app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION POST_NOTIFICATIONS; do
  adb shell pm grant "$PKG" "android.permission.$p" || true
done

# Prints "x y" of the centre of the view with the given resource id.
center() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb shell cat /sdcard/ui.xml |
    grep -o "resource-id=\"$PKG:id/$1\"[^>]*bounds=\"\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]\"" |
    sed -E 's/.*\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\].*/\1 \2 \3 \4/' |
    awk '{print int(($1+$3)/2), int(($2+$4)/2)}' | head -1
}

shot() {
  sleep 3
  adb exec-out screencap -p > "$OUT/$1.png"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb shell cat /sdcard/ui.xml > "$OUT/$1.xml"
  echo "== $1: view bounds"
  grep -o "resource-id=\"$PKG:id/[a-zA-Z]*\"[^>]*bounds=\"[^\"]*\"" "$OUT/$1.xml" |
    sed -E "s/resource-id=\"$PKG:id\/([a-zA-Z]+)\".*bounds=\"([^\"]*)\"/\1 \2/"
}

adb shell am start -W -n "$PKG/.MainActivity"
shot main

read -r x y < <(center addButton)
adb shell input tap "$x" "$y"
shot edit

read -r x y < <(center saveButton)
adb shell input tap "$x" "$y"
shot edit-after-save
