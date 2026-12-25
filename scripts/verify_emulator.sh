#!/usr/bin/env bash
# Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
# Copyright (C) 2026 Darko Tadić
# SPDX-License-Identifier: GPL-3.0-only

set -euo pipefail

APK_PATH="release-out/${APK_NAME}"
APP_ID="com.daremediadownloader.android"

if [ ! -f "$APK_PATH" ]; then
  echo "ERROR: Expected APK not found at $APK_PATH"
  exit 1
fi

echo "=== 1. Testing clean install & cold launch of ${APK_NAME} ==="
adb uninstall "$APP_ID" >/dev/null 2>&1 || true
adb logcat -c
adb install "$APK_PATH"
adb shell am start -W -n "${APP_ID}/.MainActivity"
sleep 8

PID_CLEAN=$(adb shell pidof "$APP_ID" | tr -d '\r' || true)
echo "Clean launch PID: ${PID_CLEAN}"
if [ -z "$PID_CLEAN" ]; then
  echo "ERROR: App process died after clean launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
if adb logcat -d -s AndroidRuntime:E | grep -q "$APP_ID"; then
  echo "ERROR: FATAL EXCEPTION detected in Logcat after clean launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi

echo "=== 2. Testing in-place reinstall/upgrade & relaunch of ${APK_NAME} ==="
adb logcat -c
adb install -r "$APK_PATH"
adb shell am start -W -n "${APP_ID}/.MainActivity"
sleep 6

PID_UPGRADE=$(adb shell pidof "$APP_ID" | tr -d '\r' || true)
echo "Reinstall launch PID: ${PID_UPGRADE}"
if [ -z "$PID_UPGRADE" ]; then
  echo "ERROR: App process died after reinstall launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
if adb logcat -d -s AndroidRuntime:E | grep -q "$APP_ID"; then
  echo "ERROR: FATAL EXCEPTION detected in Logcat after reinstall launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi

adb logcat -d > release-out/emulator-launch-logcat.txt || true

echo "=== 3. Running Android Instrumented UI & Launch Tests ==="
adb uninstall "$APP_ID" >/dev/null 2>&1 || true
adb logcat -c
gradle connectedDebugAndroidTest --stacktrace

echo "=== ALL ANDROID EMULATOR INSTALL & UI TESTS PASSED ==="
