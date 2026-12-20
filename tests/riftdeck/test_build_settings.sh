#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
settings="$root/tools/riftdeck/build-settings.sh"
output=$(RIFTDECK_JOBS=2 RIFTDECK_CMAKE_GENERATOR='Unix Makefiles' \
    RIFTDECK_COMPILER_CACHE=off sh -c '. "$1"; riftdeck_build_settings; printf "%s|%s|%s" "$RIFTDECK_JOBS" "$RIFTDECK_CMAKE_GENERATOR" "$RIFTDECK_COMPILER_CACHE"' test "$settings")
[ "$output" = '[BUILD] generator=Unix Makefiles jobs=2 compiler_cache=off
2|Unix Makefiles|' ] || {
    printf 'Unexpected explicit build settings: %s\n' "$output" >&2
    exit 1
}

if RIFTDECK_JOBS=invalid sh -c '. "$1"; riftdeck_build_settings' test "$settings" >/dev/null 2>&1; then
    echo 'Invalid parallel job count was accepted' >&2
    exit 1
fi

if RIFTDECK_COMPILER_CACHE=missing-cache-command sh -c '. "$1"; riftdeck_build_settings' test "$settings" >/dev/null 2>&1; then
    echo 'Missing compiler cache was accepted' >&2
    exit 1
fi

if ! command -v ninja >/dev/null 2>&1 &&
    RIFTDECK_CMAKE_GENERATOR=Ninja sh -c '. "$1"; riftdeck_build_settings' test "$settings" >/dev/null 2>&1; then
    echo 'Ninja generator was accepted without Ninja installed' >&2
    exit 1
fi
echo 'PASS: explicit jobs, generator, and compiler-cache validation'
