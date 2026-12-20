#!/bin/sh
# Package the debug prototype after build-android-deps.sh and build-android-engine.sh.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
. "$root/tools/riftdeck/native-profile.sh"
work=${RIFTDECK_DEPS_DIR:-"$root/build/riftdeck-deps"}
work=$(CDPATH= cd -- "$work" && pwd)
. "$root/tools/riftdeck/build-guard.sh"
riftdeck_build_lock
ndk=${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}
if [ -z "$ndk" ] || [ ! -f "$ndk/source.properties" ]; then echo 'Set ANDROID_NDK_HOME.' >&2; exit 1; fi
nonfree=${RIFTDECK_BUILD_NONFREE:-ON}
profile=${RIFTDECK_NATIVE_PROFILE:-RelWithDebInfo}
case "$nonfree:$profile" in
    ON:RelWithDebInfo) out="$work/apk-staging"; engine_build="$work/build/engine-android" ;;
    OFF:RelWithDebInfo) out="$work/apk-staging-free"; engine_build="$work/build/engine-android-free" ;;
    ON:*) out="$work/apk-staging"; engine_build="$work/build/engine-android-$profile" ;;
    OFF:*) out="$work/apk-staging-free"; engine_build="$work/build/engine-android-free-$profile" ;;
    *) echo 'RIFTDECK_BUILD_NONFREE must be ON or OFF.' >&2; exit 1 ;;
esac
# Stage pinned SDL Java glue and the receiver fix without rewriting unchanged
# source files. Never modify the extracted dependency source.
java_stage="$out/sdl-java"
python3 "$root/tools/riftdeck/stage-patched-tree.py" \
    "$work/src/sdl2/android-project/app/src/main/java" \
    "$java_stage/android-project/app/src/main/java" \
    "$root/patches/sdl2/0001-usb-permission-receiver.patch" \
    "$java_stage"
mkdir -p "$out/jniLibs/arm64-v8a" "$out/assets/engine"
if [ "$nonfree" = OFF ] && { [ -e "$out/assets/engine/brightmaps.pk3" ] || [ -e "$out/assets/engine/game_widescreen_gfx.pk3" ]; }; then
    echo "Unexpected nonfree resources in $out; inspect the staging directory." >&2; exit 1
fi
for name in uzdoom.pk3 game_support.pk3 lights.pk3; do
    cmake -E copy_if_different "$engine_build/$name" "$out/assets/engine/$name"
done
if [ "$nonfree" = ON ]; then
    for name in game_widescreen_gfx.pk3 brightmaps.pk3; do
        cmake -E copy_if_different "$engine_build/$name" "$out/assets/engine/$name"
    done
fi
soundfont=${RIFTDECK_SOUNDFONT:-"$root/soundfont/uzdoom.sf2"}
cmake -E copy_if_different "$soundfont" "$out/assets/engine/uzdoom.sf2"
python3 "$root/tools/riftdeck/stage-stripped-library.py" \
    "$engine_build/src/libmain.so" \
    "$out/jniLibs/arm64-v8a/libmain.so" \
    "$out/.build-state/libmain-stage.json" \
    "$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
# Reuse the same validated argument builder as the desktop launcher.
launch_tmp=$(mktemp "$out/jniLibs/arm64-v8a/.libriftlaunch.so.XXXXXX")
trap 'rm -f "$launch_tmp"' EXIT HUP INT TERM
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android24-clang" \
    -shared -fPIC -Wall -Wextra -Werror -I"$root/src/riftdeck" \
    "$root/tools/riftdeck/launch_jni.c" "$root/src/riftdeck/launch_spec.c" "$root/src/riftdeck/overlay/overlay.c" -lm \
    -o "$launch_tmp"
cmake -E copy_if_different "$launch_tmp" "$out/jniLibs/arm64-v8a/libriftlaunch.so"
rm -f "$launch_tmp"
for library in \
    "$work/build/sdl2-android/libSDL2.so" \
    "$work/build/mpg123-android/src/libmpg123/libmpg123.so" \
    "$work/build/openal-android/libopenal.so" \
    "$work/codecs-android/lib/libsndfile.so"; do
    cmake -E copy_if_different "$library" "$out/jniLibs/arm64-v8a/$(basename "$library")"
done
resource_dir=$("$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/clang" -print-resource-dir)
cmake -E copy_if_different "$resource_dir/lib/linux/aarch64/libomp.so" "$out/jniLibs/arm64-v8a/libomp.so"
cmake -E copy_if_different "$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$out/jniLibs/arm64-v8a/libc++_shared.so"
gradle=${RIFTDECK_GRADLE:-"$root/android/gradlew"}
if [ ! -x "$gradle" ]; then echo 'Set RIFTDECK_GRADLE to a Gradle 8.7 executable or wrapper.' >&2; exit 1; fi
"$gradle" -p "$root/android" ${RIFTDECK_GRADLE_OFFLINE:+--offline} -PriftdeckDepsDir="$work" -PriftdeckArtifactsDir="$out" -PriftdeckSdlJavaDir="$java_stage/android-project/app/src/main/java" assembleDebug
printf 'Debug APK: %s\n' "$root/android/app/build/outputs/apk/debug/app-debug.apk"
