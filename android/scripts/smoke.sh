#!/usr/bin/env bash
# Emulator smoke test: install, launch, check for crashes, verify the Bangla login screen renders.
# Every step is time-bounded so a hang fails fast instead of eating the job timeout.
set -euo pipefail
PKG=com.shikhi.education
OUT=smoke-output
mkdir -p "$OUT"

timeout 600 ./gradlew --no-daemon :app:installDebug
adb logcat -c
timeout 60 adb shell am start -W -n "$PKG/.MainActivity"

ok=0
for i in $(seq 1 30); do
  sleep 2
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || continue
  adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1 || continue
  if grep -q "লগইন করো" "$OUT/ui.xml"; then ok=1; break; fi
done

adb exec-out screencap -p > "$OUT/login.png" || true
adb logcat -d > "$OUT/logcat.txt" || true

if ! adb shell pidof "$PKG" > /dev/null; then
  echo "::error::App process is not running (crashed?)"; grep -A 30 "FATAL EXCEPTION" "$OUT/logcat.txt" || true; exit 1
fi
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "::error::Crash in logcat"; grep -A 30 "FATAL EXCEPTION" "$OUT/logcat.txt"; exit 1
fi
if [ "$ok" != 1 ]; then
  echo "::error::Bangla login screen text not found in UI hierarchy"; head -c 3000 "$OUT/ui.xml" || true; exit 1
fi
echo "Login screen rendered in Bangla."

# Tap the "অ্যাকাউন্ট খোলো" (create account) button and verify the registration screen.
bounds=$(grep -o 'text="অ্যাকাউন্ট খোলো"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' "$OUT/ui.xml" | grep -o 'bounds="[^"]*"' | head -1 || true)
if [ -n "$bounds" ]; then
  read -r x1 y1 x2 y2 <<<"$(echo "$bounds" | grep -o '[0-9]\+' | tr '\n' ' ')"
  adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
  sleep 3
  adb shell uiautomator dump /sdcard/ui2.xml > /dev/null 2>&1 && adb pull /sdcard/ui2.xml "$OUT/register.xml" > /dev/null 2>&1
  adb exec-out screencap -p > "$OUT/register.png" || true
  if grep -q "নতুন অ্যাকাউন্ট খোলো" "$OUT/register.xml"; then echo "Registration screen opened."; else echo "::error::Registration screen not shown"; exit 1; fi
else
  echo "::warning::Create-account button not found in UI dump; skipped navigation check"
fi
