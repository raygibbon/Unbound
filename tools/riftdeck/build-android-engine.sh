#!/bin/sh
# Stage the current checkout and cross-compile it for ARM64.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
. "$root/tools/riftdeck/native-profile.sh"
work=${RIFTDECK_DEPS_DIR:-"$root/build/riftdeck-deps"}
mkdir -p "$work"
work=$(CDPATH= cd -- "$work" && pwd)
. "$root/tools/riftdeck/build-guard.sh"
. "$root/tools/riftdeck/build-settings.sh"
. "$root/tools/riftdeck/cmake-configure.sh"
riftdeck_build_lock
riftdeck_check_build_space
riftdeck_build_settings
if [ "${RIFTDECK_COMPILER_CACHE##*/}" = ccache ]; then
    CCACHE_DIR=${RIFTDECK_CCACHE_DIR:-"$work/cache/ccache"}
    mkdir -p "$CCACHE_DIR"
    export CCACHE_DIR
    CCACHE_COMPILERCHECK=content
    export CCACHE_COMPILERCHECK
fi
ndk=${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}
if [ -z "$ndk" ] || [ ! -f "$ndk/build/cmake/android.toolchain.cmake" ]; then
    echo 'Set ANDROID_NDK_HOME to Android NDK 27.0.12077973.' >&2; exit 1
fi
if ! grep -q 'Pkg.Revision = 27.0.12077973' "$ndk/source.properties"; then
    echo 'This build is pinned to Android NDK 27.0.12077973.' >&2; exit 1
fi
for file in "$work/build/host/ImportExecutables.cmake" "$work/build/sdl2-android/libSDL2.so" \
    "$work/build/libvpx-android/libvpx.a" "$work/build/fluidlite-android/src/libfluidsynth.a" \
    "$work/build/openal-android/libopenal.so" "$work/codecs-android/lib/libsndfile.so"; do
    if [ ! -f "$file" ]; then echo "Missing $file; run tools/riftdeck/build-android-deps.sh first." >&2; exit 1; fi
done
# The checkout is authoritative; native inputs and the patch series are staged
# incrementally without replacing the CMake build tree.
python3 "$root/tools/riftdeck/stage-android-engine.py" "$root" "$work"
stage="$work/engine-stage"
nonfree=${RIFTDECK_BUILD_NONFREE:-ON}
profile=${RIFTDECK_NATIVE_PROFILE:-RelWithDebInfo}
case "$nonfree:$profile" in
    ON:RelWithDebInfo) engine_build="$work/build/engine-android" ;;
    OFF:RelWithDebInfo) engine_build="$work/build/engine-android-free" ;;
    ON:*) engine_build="$work/build/engine-android-$profile" ;;
    OFF:*) engine_build="$work/build/engine-android-free-$profile" ;;
    *) echo 'RIFTDECK_BUILD_NONFREE must be ON or OFF.' >&2; exit 1 ;;
esac
mkdir -p "$work/empty-pkgconfig"
export PKG_CONFIG_LIBDIR="$work/empty-pkgconfig"
unset PKG_CONFIG_PATH
riftdeck_cmake_configure -S "$stage" -B "$engine_build" \
    -DBUILD_NONFREE="$nonfree" \
    -DCMAKE_BUILD_TYPE="$riftdeck_build_type" \
    -DCMAKE_C_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" \
    -DCMAKE_CXX_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" \
    -DCMAKE_C_FLAGS_RELEASE="$riftdeck_release_flags" \
    -DCMAKE_CXX_FLAGS_RELEASE="$riftdeck_release_flags" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=24 \
    -DIMPORT_EXECUTABLES="$work/build/host/ImportExecutables.cmake" \
    -DSDL2_INCLUDE_DIR="$work/include" -DSDL2_LIBRARY="$work/build/sdl2-android/libSDL2.so" \
    -DVPX_INCLUDE_DIR="$work/src/libvpx" -DVPX_LIBRARIES="$work/build/libvpx-android/libvpx.a" \
    -DRIFTDECK_FLUIDLITE_INCLUDE="$work/src/audiolibs/fluidsynth-lite/include" \
    -DRIFTDECK_FLUIDLITE_LIBRARY="$work/build/fluidlite-android/src/libfluidsynth.a" \
    -DFORCE_INTERNAL_WEBP=ON -DFORCE_INTERNAL_BZIP2=ON \
    -DNO_OPENAL=OFF -DDYN_OPENAL=ON -DHAVE_VULKAN=ON \
    -DVULKAN_USE_XLIB=OFF -DVULKAN_USE_WAYLAND=OFF
# The staged source has no .git directory. Use its native-input fingerprint so
# documentation, launcher, and artwork-only commits do not change engine identity.
snapshot=$(cut -c1-12 "$stage/.riftdeck-staged")
export GIT_DESCRIBE="5.0.3-riftdeck-engine-$snapshot"
SOURCE_DATE_EPOCH=$(git -C "$root" log -1 --format=%ct); export SOURCE_DATE_EPOCH
cmake --build "$engine_build" -j "${RIFTDECK_JOBS:-4}"
