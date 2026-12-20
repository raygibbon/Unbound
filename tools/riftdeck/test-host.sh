#!/bin/sh
# Deterministic host-side checks; no device or commercial content required.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
tmp=$(mktemp -d "${TMPDIR:-/tmp}/riftdeck-host-tests.XXXXXX")
trap 'rm -rf "$tmp"' EXIT HUP INT TERM
cd "$root"
sh tests/riftdeck/test_cart_adapter.sh
sh tests/riftdeck/test_native_profile.sh
sh tests/riftdeck/test_build_settings.sh
sh tests/riftdeck/test_sdl_include_link.sh
c++ -std=c++17 -Wall -Wextra -Werror -pthread -Isrc tests/riftdeck/test_shader_binary_cache.cpp -o "$tmp/shader-cache"
"$tmp/shader-cache" "$tmp"
c++ -std=c++17 -Wall -Wextra -Werror -Isrc tests/riftdeck/test_perf_buffer.cpp -o "$tmp/perf-buffer"
"$tmp/perf-buffer"
cc -std=c17 -Wall -Wextra -Werror -pedantic -Isrc/riftdeck/overlay -c src/riftdeck/overlay/overlay.c -o "$tmp/overlay.o"
cc -std=c17 -Wall -Wextra -Werror -pedantic -Isrc/riftdeck/overlay tests/riftdeck/test_overlay_core.c "$tmp/overlay.o" -lm -o "$tmp/overlay"
"$tmp/overlay"
c++ -std=c++17 -Wall -Wextra -Werror -pedantic -Isrc/riftdeck/overlay tests/riftdeck/test_overlay_cpp.cpp "$tmp/overlay.o" -lm -o "$tmp/overlay-cpp"
"$tmp/overlay-cpp"
for test in test_build_guard.py test_cache_maintenance.py test_cmake_configure.py test_engine_stage.py test_pk3_incremental.py test_dependency_stage.py test_cached_output.py test_dependency_fingerprint.py test_dependency_cache.py test_patched_tree_stage.py test_stripped_library.py test_libvpx_dependencies.py test_apk_verifier.py test_metrics_harness.py test_performance_capture.py test_touch_layout_contract.py test_gles_program_contract.py test_aim_contract.py test_unbound_theme.py; do
    python3 "tests/riftdeck/$test"
done
cc -std=c17 -Wall -Wextra -Werror -pedantic -Isrc/riftdeck tests/riftdeck/test_unbound_aim.c -o "$tmp/aim"
"$tmp/aim"
cc -std=c17 -Wall -Wextra -Werror -pedantic -fsanitize=address,undefined -Isrc/riftdeck \
    tests/riftdeck/test_touch_logic.c -lm -o "$tmp/touch"
"$tmp/touch"
cc -std=c17 -Wall -Wextra -Werror -pedantic -Wno-unused-function -fsanitize=address,undefined -Isrc/riftdeck \
    tests/riftdeck/test_touch_swap_strafe_aim.c -lm -o "$tmp/touch-swap"
"$tmp/touch-swap"
cc -std=c17 -Wall -Wextra -Werror -pedantic -fsanitize=address,undefined -Isrc/riftdeck \
    tests/riftdeck/test_input_ownership.c -o "$tmp/input"
"$tmp/input"
cc -std=c17 -Wall -Wextra -Werror -pedantic -fsanitize=address,undefined -Isrc/riftdeck \
    src/riftdeck/launch_spec.c tests/riftdeck/test_launch_spec.c -o "$tmp/launch"
"$tmp/launch"
java_root=$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")
cc -shared -fPIC -Wall -Wextra -Werror -I"$java_root/include" -I"$java_root/include/linux" \
    -Isrc/riftdeck tools/riftdeck/launch_jni.c src/riftdeck/launch_spec.c src/riftdeck/overlay/overlay.c -lm -o "$tmp/libriftlaunch.so"
javac -d "$tmp" tests/riftdeck/java-stubs/android/content/SharedPreferences.java \
    android/app/src/main/java/org/riftdeck/app/GamePackStore.java \
    android/app/src/main/java/org/riftdeck/app/BackgroundTasks.java \
    android/app/src/main/java/org/riftdeck/app/SnapshotCache.java \
    android/app/src/main/java/org/riftdeck/app/LibraryMetadata.java \
    android/app/src/main/java/org/riftdeck/app/ProfileConfigStore.java \
    android/app/src/main/java/org/riftdeck/app/WadInfo.java \
    android/app/src/main/java/org/riftdeck/app/ContentFingerprint.java \
    android/app/src/main/java/org/riftdeck/app/ManagedGames.java \
    android/app/src/main/java/org/riftdeck/app/LibrarySelection.java \
    android/app/src/main/java/org/riftdeck/app/LauncherLayout.java \
    android/app/src/main/java/org/riftdeck/app/ModSelection.java \
    android/app/src/main/java/org/riftdeck/app/GamePackLibrary.java \
    android/app/src/main/java/org/riftdeck/app/ArtworkSizing.java \
    android/app/src/main/java/org/riftdeck/app/PackConfigSeed.java \
    android/app/src/main/java/org/riftdeck/app/NativeLaunch.java \
    android/app/src/main/java/org/riftdeck/app/EngineArguments.java \
    android/app/src/main/java/org/riftdeck/app/EngineResources.java \
    android/app/src/main/java/org/riftdeck/app/TouchOptions.java \
    android/app/src/main/java/org/riftdeck/app/QuickTouchSettings.java \
    android/app/src/main/java/org/riftdeck/app/QuickAimSettings.java \
    android/app/src/main/java/org/riftdeck/app/ControllerProfiles.java \
    android/app/src/main/java/org/riftdeck/app/ProfileOptions.java \
    android/app/src/main/java/org/riftdeck/app/TouchLayout.java \
    android/app/src/main/java/org/riftdeck/app/MenuLayoutStorage.java \
    android/app/src/main/java/org/riftdeck/app/PhysicalBindings.java \
    android/app/src/main/java/org/riftdeck/app/AtomicFiles.java \
    android/app/src/main/java/org/riftdeck/app/EngineLock.java \
    android/app/src/main/java/org/riftdeck/app/PackManifest.java \
    android/app/src/main/java/org/riftdeck/app/PackResolution.java \
    tests/riftdeck/java/org/riftdeck/app/*.java
for test in QuickAimSettingsTest PackResolutionTest LibraryMetadataTest SnapshotCacheTest BackgroundTasksTest GamePackStoreHostTest ProfileConfigStoreHostTest EngineResourcesTest LauncherLayoutTest LibrarySelectionTest WadInfoTest ContentFingerprintTest ModSelectionTest GamePackLibraryTest ArtworkSizingTest PackConfigSeedTest NativeLaunchTest TouchOptionsTest QuickTouchSettingsTest ControllerProfilesTest ProfileOptionsTest TouchLayoutTest PhysicalBindingsTest AtomicFilesTest EngineLockTest PackManifestTest TouchSwapStrafeAimTest; do
    java -Djava.library.path="$tmp" -cp "$tmp" "org.riftdeck.app.$test"
done
printf '%s\n' 'PASS: host regression suite'
