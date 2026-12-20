#!/bin/sh
# Shared advisory lock and disk check for Android build entry points.
# Source this file after resolving $work. The descriptor remains open until the
# enclosing build exits and is inherited by its child scripts.
riftdeck_build_lock() {
    if [ "${RIFTDECK_BUILD_LOCK_DIR:-}" = "$work" ]; then return; fi
    if ! command -v flock >/dev/null 2>&1; then
        echo 'Android build requires flock to protect shared build artifacts.' >&2; return 1
    fi
    exec 9>"$work/.android-build.lock"
    if ! flock -n 9; then
        echo "Another Android build is using $work; wait for it to finish." >&2; return 1
    fi
    RIFTDECK_BUILD_LOCK_DIR=$work
    export RIFTDECK_BUILD_LOCK_DIR
}
riftdeck_check_build_space() {
    min=${RIFTDECK_MIN_FREE_MIB:-512}
    case "$min" in ''|*[!0-9]*) echo 'RIFTDECK_MIN_FREE_MIB must be a non-negative integer.' >&2; return 1 ;; esac
    free_kib=$(df -Pk "$work" | awk 'NR == 2 { print $4 }')
    case "$free_kib" in ''|*[!0-9]*) echo "Cannot determine free space for $work." >&2; return 1 ;; esac
    if [ "$free_kib" -lt "$((min * 1024))" ]; then
        echo "Insufficient free space for the Android engine build in $work: ${free_kib} KiB available, ${min} MiB required." >&2
        echo 'Free space or set RIFTDECK_DEPS_DIR to a filesystem with sufficient space. RIFTDECK_MIN_FREE_MIB overrides this minimum.' >&2
        return 1
    fi
}
