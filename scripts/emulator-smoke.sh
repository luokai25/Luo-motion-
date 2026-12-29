#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
test -f "$APK"

dump_ui() {
  timeout 20s adb shell uiautomator dump /sdcard/luo-motion-window.xml >/dev/null 2>&1 || true
  timeout 10s adb exec-out cat /sdcard/luo-motion-window.xml 2>/dev/null || true
}

tap_text() {
  local label="$1"
  local xml
  xml="$(dump_ui)"
  local point
  point="$(printf '%s' "$xml" | python3 -c '
import re, sys, xml.etree.ElementTree as ET
label = sys.argv[1]
root = ET.fromstring(sys.stdin.read())
for node in root.iter("node"):
    if node.attrib.get("text") == label or node.attrib.get("content-desc") == label:
        m = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((x1+x2)//2, (y1+y2)//2)
            raise SystemExit(0)
raise SystemExit(2)
' "$label")" || {
    echo "Could not find UI control: $label"
    printf '%s\n' "$xml"
    return 1
  }
  read -r x y <<< "$point"
  adb shell input tap "$x" "$y"
}

adb logcat -c
timeout 90s adb install -r "$APK"
adb shell pm grant com.luo.motion android.permission.CAMERA
adb shell pm grant com.luo.motion android.permission.POST_NOTIFICATIONS || true
adb shell settings put secure enabled_accessibility_services com.luo.motion/.GestureAccessibilityService
adb shell settings put secure accessibility_enabled 1
timeout 30s adb shell am start -W -n com.luo.motion/.MainActivity

sleep 3
tap_text "ACTIVATE"

ready=0
for _ in $(seq 1 35); do
  ui="$(dump_ui)"
  if printf '%s' "$ui" | grep -Eqi 'Camera running|Searching for a hand|Hand detected'; then
    ready=1
    break
  fi
  if printf '%s' "$ui" | grep -Eqi 'Activation timed out|Camera failed|Hand tracking failed|MediaPipe .* failed|Could not start'; then
    echo "Activation reported a failure:"
    printf '%s\n' "$ui"
    adb logcat -d -s AndroidRuntime:E
    exit 1
  fi
  sleep 1
done

if [ "$ready" -ne 1 ]; then
  echo "Camera/hand-tracking did not reach a ready state."
  printf '%s\n' "$(dump_ui)"
  adb logcat -d -s AndroidRuntime:E
  exit 1
fi

adb shell dumpsys activity services com.luo.motion | grep -q 'MotionService' || {
  echo "MotionService was not registered after activation."
  adb logcat -d -s AndroidRuntime:E
  exit 1
}

tap_text "TURN OFF"
for _ in $(seq 1 12); do
  if ! adb shell dumpsys activity services com.luo.motion | grep -q 'MotionService'; then
    break
  fi
  sleep 1
done
if adb shell dumpsys activity services com.luo.motion | grep -q 'MotionService'; then
  echo "MotionService did not stop after TURN OFF."
  adb logcat -d -s AndroidRuntime:E
  exit 1
fi

if adb logcat -d -s AndroidRuntime:E | grep -q 'FATAL EXCEPTION'; then
  echo "AndroidRuntime reported a fatal exception."
  adb logcat -d -s AndroidRuntime:E
  exit 1
fi

echo "Luo Motion emulator smoke test passed: launch, accessibility activation, camera/hand-tracking readiness, and clean stop."
