#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
adb=${ADB:-${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb}
[ -x "$adb" ] || { echo "Set ADB or ANDROID_HOME to locate adb." >&2; exit 1; }
"$adb" install -r "$root/android/app/build/outputs/apk/debug/app-debug.apk"
