#!/usr/bin/env bash
set -euo pipefail
apk=${1:?Give an absolute debug APK path}
serial=${2:?Give the serial of the authorized Android test device}
adb_device() { adb -s "$serial" "$@"; }

test -f "$apk"
adb_device get-state
adb_device shell getprop ro.build.version.release
boot="$(adb_device shell getprop sys.boot_completed | tr -d '\r\n')"
if [ "$boot" != 1 ]; then
    printf '%s\n' 'Android boot has not completed.' >&2
    exit 1
fi
adb_device install -r "$apk"
adb_device shell am force-stop uz.choylashamiz.app
adb_device shell am start -W -n uz.choylashamiz.app/.MainActivity
adb_device shell pm path uz.choylashamiz.app
adb_device shell pidof uz.choylashamiz.app
