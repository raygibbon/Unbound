#!/bin/sh
# Source from Android build scripts; Gradle APK signing is independent.
riftdeck_rel_flags='-O2 -g -DNDEBUG'
riftdeck_release_flags='-O3 -DNDEBUG'
case "${RIFTDECK_NATIVE_PROFILE:-RelWithDebInfo}" in
    Debug) riftdeck_build_type=Debug ;;
    Release) riftdeck_build_type=Release ;;
    RelWithDebInfo) riftdeck_build_type=RelWithDebInfo ;;
    Profiling) riftdeck_build_type=RelWithDebInfo; riftdeck_rel_flags="$riftdeck_rel_flags -fno-omit-frame-pointer" ;;
    *) echo 'RIFTDECK_NATIVE_PROFILE must be Debug, Release, RelWithDebInfo or Profiling.' >&2; exit 1 ;;
esac
