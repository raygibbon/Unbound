#!/bin/sh
# CART entry point for the pinned host tools, target libraries, engine and APK.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${RIFTDECK_DEPS_DIR:-"$root/build/riftdeck-deps"}
mkdir -p "$work"
work=$(CDPATH= cd -- "$work" && pwd)
. "$root/tools/riftdeck/build-guard.sh"
. "$root/tools/riftdeck/build-settings.sh"
riftdeck_build_lock
riftdeck_check_build_space
riftdeck_build_settings
riftdeck_run_stage dependencies sh "$root/tools/riftdeck/build-android-deps.sh"
riftdeck_run_stage engine sh "$root/tools/riftdeck/build-android-engine.sh"
riftdeck_run_stage apk sh "$root/tools/riftdeck/build-android-apk.sh"
