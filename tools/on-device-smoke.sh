#!/bin/sh
# فحص النسخة على جهاز: التشغيل والتشخيص في ملف واحد.
#
# On-device smoke run: the run and the diagnosis in one file.
#
# السبب في الملف ده: `android-emulator-runner` بينفّذ كل سطر من `script` في `sh -c` لوحده، فالمتغيرات
# مش بتتنقل بين السطور، وعلامة \ في آخر السطر مش بتتوصل. السكربت كله هنا في ملف واحد بيتنفّذ بأمر
# واحد، فالمتغيرات والحالات بتشتغل عادي.
#
# Why this file exists: `android-emulator-runner` runs every line of `script` in its own `sh -c`, so
# variables do not carry between lines and a trailing \ is not joined. The whole script lives here and
# runs as one command, so variables and state work normally.
#
# وكل فشل بيتطبع كتعليق `::error::` على التشغيل: اللوج محتاج توكن، والتعليقات مفتوحة.
# Every failure is printed as an `::error::` annotation on the run: the log needs a token, the
# annotations are open.
#
# المتغيرات اللي بتيجي من الـworkflow: MAAT_OWNER_EMAILS وMAAT_APP_CHECK_DEBUG_TOKEN.
# Variables coming from the workflow: MAAT_OWNER_EMAILS and MAAT_APP_CHECK_DEBUG_TOKEN.
set -u

TMP="${RUNNER_TEMP:-/tmp}"
LOG="$TMP/logcat.txt"
PKG="$TMP/package.txt"

device_abi() { adb shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r'; }
device_sdk() { adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r'; }

echo "device abi=$(device_abi) sdk=$(device_sdk)"

# التشغيل نفسه. الفشل بيتسجل في status والسكربت بيكمّل، عشان التشخيص يتنفّذ مهما حصل.
# The run itself. A failure is kept in status and the script carries on, so the diagnosis always runs.
status=0
./gradlew connectedDebugAndroidTest -PMAAT_OWNER_EMAILS="${MAAT_OWNER_EMAILS:-}" -PMAAT_APP_CHECK_DEBUG_TOKEN="${MAAT_APP_CHECK_DEBUG_TOKEN:-}" --stacktrace || status=$?
echo "connectedDebugAndroidTest exit=$status"

# الحزمة المثبتة ومعماريتها: بيفرّق بين «التثبيت رفض» و«التثبيت نجح والمكتبة الأصلية فشلت».
# The installed package and its ABI: it separates "the install was refused" from "installed, then a
# native library failed".
adb shell dumpsys package com.maat.legal > "$PKG" 2>/dev/null || true
pkg_lines=$(grep -E 'primaryCpuAbi|versionName' "$PKG" 2>/dev/null | tr -d '\r' | tr '\n' ' ' || true)
echo "::error::smoke device: abi=$(device_abi) sdk=$(device_sdk) | package: ${pkg_lines:-not installed} | gradle exit=$status"

adb logcat -d > "$LOG" 2>/dev/null || true

# رفض تثبيت أو فشل تحميل مكتبة أصلية، كل واحد في تعليق.
# An install refusal or a native library load failure, each as its own annotation.
grep -m2 -E 'INSTALL_FAILED|UnsatisfiedLinkError|dlopen failed' "$LOG" 2>/dev/null | sed 's/^/::error::native or install: /' || true

# استثناء عند الإقلاع قبل تركيب الشاشة.
# A launch exception before the screen is attached.
grep -m1 'FATAL EXCEPTION' "$LOG" 2>/dev/null | sed 's/^/::error::crash: /' || true

# كل تست وقع باسمه ورسالته، من ملفات JUnit.
# Every failing test by name and message, from the JUnit files.
python3 tools/android-test-report.py --annotate || true

# بعد الفحص نفسه: مخالفة StrictMode أو heap dump من LeakCanary في نفس المسار معناها إن اللي بنقيسه
# حصل فعلًا في الجولة دي، مش نظرية في الإعدادات.
# After the run itself: a StrictMode violation or a LeakCanary heap dump in the same path means what
# we measure actually happened on this run, not in theory in the configuration.
if grep -q "StrictMode policy violation" "$LOG" 2>/dev/null; then
  echo "::error::StrictMode violation during the smoke run:"
  grep -A6 "StrictMode policy violation" "$LOG" | head -60
  status=1
fi

dumps=$(adb shell run-as com.maat.legal sh -c 'ls files/leakcanary/*.hprof 2>/dev/null; ls cache/leakcanary/*.hprof 2>/dev/null' || true)
if [ -n "$dumps" ]; then
  echo "::error::LeakCanary wrote a heap dump during the smoke run: $dumps"
  status=1
fi

if [ "$status" = 0 ]; then
  echo "No StrictMode violation and no leak dump in the smoke run."
fi
exit "$status"
