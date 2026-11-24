#!/bin/bash
# Functional checks against the connected device (Galaxy S20 FE, API 33).
cd "$(dirname "$0")" || exit 1
export MSYS_NO_PATHCONV=1
SERIAL="${ORBIT_SERIAL:?Set ORBIT_SERIAL (no default serial is stored).}"
adbs() { MSYS_NO_PATHCONV=1 adb -s "$SERIAL" "$@"; }

dump() {
  adbs shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1
  adbs pull /sdcard/window.xml "$1" >/dev/null 2>&1
}

open_panel() {
  adbs shell input swipe 1000 1200 350 1200 350
  sleep 1.2
}

check() {
  # $1 file, $2 expected string, $3 label
  grep -q "$2" "$1" && echo "PASS: $3" || echo "FAIL: $3 (missing '$2')"
}
nocheck() {
  grep -q "$2" "$1" && echo "FAIL: $3 (found '$2')" || echo "PASS: $3"
}

adbs shell am force-stop dev.orbit.launcher
adbs shell am start -n dev.orbit.launcher/.MainActivity >/dev/null
sleep 4

# --- baseline: closed home
dump d1.xml
check d1.xml "Ana ekran olarak ayarla" "closed home renders default-home chip"
nocheck d1.xml "Uygulama panelini kapat" "closed home has no panel"

# --- vertical swipe in the gesture band must not open the panel
adbs shell input swipe 1000 1500 1000 800 300
sleep 0.8
dump d2.xml
nocheck d2.xml "Uygulama panelini kapat" "vertical swipe does not open panel"

# --- horizontal swipe away from the right band must not open the panel
adbs shell input swipe 600 1200 250 1200 300
sleep 0.8
dump d3.xml
nocheck d3.xml "Uygulama panelini kapat" "mid-screen swipe does not open panel"

# --- right-edge swipe opens the panel
open_panel
dump d4.xml
check d4.xml "Uygulama panelini kapat" "right-band swipe opens panel"
check d4.xml "Tümü" "filter chips render"
check d4.xml "Alfabetik uygulama indeksi" "A-Z index renders"

# --- quick tap on the handle also opens the panel
adbs shell input tap 1060 1200
sleep 1.0
dump d5.xml
check d5.xml "Uygulama panelini kapat" "handle tap opens panel"

# --- back closes the panel
adbs shell input keyevent 4
sleep 1.0
dump d6.xml
nocheck d6.xml "Uygulama panelini kapat" "back closes panel"
check d6.xml "Uygulama ara" "home search bar visible after back"

echo "--- done ---"
