#!/bin/sh
# Build pinned host generators and ARM64 dependencies for the UZDoom probe.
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
. "$root/tools/riftdeck/dependency-cache.sh"
llvm_tools="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
archive_validator="archive:$llvm_tools/llvm-ar"
elf_validator="elf:$llvm_tools/llvm-readelf"
for cmd in cmake make curl sha256sum tar python3; do command -v "$cmd" >/dev/null || { echo "Missing $cmd" >&2; exit 1; }; done
sh "$root/tools/riftdeck/build-android-codecs.sh"
mkdir -p "$work/downloads" "$work/src" "$work/build"
fetch() {
    url=$1 archive=$2 checksum=$3
    if [ ! -f "$archive" ]; then
        curl -fL --retry 2 "$url" -o "$archive.part"
        mv "$archive.part" "$archive"
    fi
    printf '%s  %s\n' "$checksum" "$archive" | sha256sum -c -
}
sdl_commit=5d249570393f7a37e037abf22cd6012a4cc56a71
vpx_commit=d168454ecd099805c675d4a98c66f4891373302a
audio_commit=fd02a14049b7c34b62e94b449e0c1adcc839e459
openal_commit=d3875f333fb6abe2f39d82caca329414871ae53b
mpg_commit=4f9c9a6b20166260ea1c541ced78c8274af0e4d6
mpg_archive="$work/downloads/mpg123-$mpg_commit.tar.gz"
sdl_archive="$work/downloads/sdl2-$sdl_commit.tar.gz"
vpx_archive="$work/downloads/libvpx-$vpx_commit.tar.gz"
audio_archive="$work/downloads/audiolibs-$audio_commit.tar.gz"
openal_archive="$work/downloads/openal-$openal_commit.tar.gz"
fetch "https://github.com/libsdl-org/SDL/archive/$sdl_commit.tar.gz" "$sdl_archive" 10f1194f8d2e4a73ca1c7c553b3189d0b68ab9ef3544e8d2a268e4429456b373
fetch "https://github.com/webmproject/libvpx/archive/$vpx_commit.tar.gz" "$vpx_archive" 5f6519823db1cc67fba023dc5dcf33abcd3fbab65d7e3c6f1d8ff00917a8c1c6
fetch "https://github.com/emileb/AudioLibs_OpenTouch/archive/$audio_commit.tar.gz" "$audio_archive" 7b5057fc0904de19bc86ad30a57261224c6ee9430fbd88d7a1bbb3b0c65751b2
fetch "https://github.com/kcat/openal-soft/archive/$openal_commit.tar.gz" "$openal_archive" 395f7f3906455594e8d15df7f017d85d7f521d261c52a7756d85d6867182be51
fetch "https://codeload.github.com/sandstranger/MPG123-Android/tar.gz/$mpg_commit" "$mpg_archive" 3b6a632708d22745f3b38ed340f92e38938b7b1de26a8b1bab9a4d26a30e4510
for name in sdl2 libvpx audiolibs openal mpg123; do
    dir="$work/src/$name"
    case "$name" in
        sdl2) archive=$sdl_archive; checksum=10f1194f8d2e4a73ca1c7c553b3189d0b68ab9ef3544e8d2a268e4429456b373; target=sdl2-android ;;
        libvpx) archive=$vpx_archive; checksum=5f6519823db1cc67fba023dc5dcf33abcd3fbab65d7e3c6f1d8ff00917a8c1c6; target=libvpx-android ;;
        audiolibs) archive=$audio_archive; checksum=7b5057fc0904de19bc86ad30a57261224c6ee9430fbd88d7a1bbb3b0c65751b2; target=fluidlite-android ;;
        openal) archive=$openal_archive; checksum=395f7f3906455594e8d15df7f017d85d7f521d261c52a7756d85d6867182be51; target=openal-android ;;
        mpg123) archive=$mpg_archive; checksum=3b6a632708d22745f3b38ed340f92e38938b7b1de26a8b1bab9a4d26a30e4510; target=mpg123-android ;;
    esac
    if [ "$name" = mpg123 ]; then
        python3 "$root/tools/riftdeck/stage-android-dependency.py" \
            "$archive" "$checksum" "$dir" "$work/build/$target" src/include/mpg123.h
    else
        python3 "$root/tools/riftdeck/stage-android-dependency.py" \
            "$archive" "$checksum" "$dir" "$work/build/$target"
    fi
done
riftdeck_cmake_configure -S "$root" -B "$work/build/host" -DNO_OPENAL=ON -DHAVE_VULKAN=OFF -DDYN_OPENAL=OFF
host_dependency_output() {
    action=$1 label=$2 output=$3 validator=$4
    shift 4
    if [ "$action" = prepare ]; then
        riftdeck_dependency_output_prepare_identity "$label" "$root/CMakeLists.txt" \
            "$work/build/host" "$output" "$validator" \
            "$root/tools/CMakeLists.txt" "$root/tools/re2c" "$root/tools/lemon" \
            "$root/tools/zipdir" "$root/libraries/miniz" "$root/libraries/bzip2" \
            "$root/libraries/lzma" "$@"
    else
        riftdeck_dependency_output_record_identity "$label" "$root/CMakeLists.txt" \
            "$work/build/host" "$output" "$validator" \
            "$root/tools/CMakeLists.txt" "$root/tools/re2c" "$root/tools/lemon" \
            "$root/tools/zipdir" "$root/libraries/miniz" "$root/libraries/bzip2" \
            "$root/libraries/lzma" "$@"
    fi
}
host_dependency_output prepare host-re2c "$work/build/host/tools/re2c/re2c" executable
host_dependency_output prepare host-lemon "$work/build/host/tools/lemon/lemon" executable
host_dependency_output prepare host-zipdir "$work/build/host/tools/zipdir/zipdir" executable
host_dependency_output prepare host-lemon-template "$work/build/host/tools/lemon/lempar.c" file
cmake --build "$work/build/host" --target re2c lemon zipdir -j "$RIFTDECK_JOBS"
cmake -E copy_if_different "$root/tools/lemon/lempar.c" "$work/build/host/tools/lemon/lempar.c"
host_dependency_output record host-re2c "$work/build/host/tools/re2c/re2c" executable
host_dependency_output record host-lemon "$work/build/host/tools/lemon/lemon" executable
host_dependency_output record host-zipdir "$work/build/host/tools/zipdir/zipdir" executable
host_dependency_output record host-lemon-template "$work/build/host/tools/lemon/lempar.c" file
mkdir -p "$work/empty-pkgconfig"
export PKG_CONFIG_LIBDIR="$work/empty-pkgconfig"
unset PKG_CONFIG_PATH
riftdeck_cmake_configure -S "$work/src/sdl2" -B "$work/build/sdl2-android" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=24 -DCMAKE_BUILD_TYPE="$riftdeck_build_type" \
    -DCMAKE_C_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" -DCMAKE_CXX_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" \
    -DCMAKE_C_FLAGS_RELEASE="$riftdeck_release_flags" -DCMAKE_CXX_FLAGS_RELEASE="$riftdeck_release_flags" \
    -DSDL_SHARED=ON -DSDL_STATIC=OFF -DSDL_TEST=OFF
riftdeck_dependency_output_prepare sdl2 "$work/src/sdl2" "$work/build/sdl2-android" \
    "$work/build/sdl2-android/libSDL2.so" "$elf_validator"
cmake --build "$work/build/sdl2-android" -j "$RIFTDECK_JOBS"
riftdeck_dependency_output_record sdl2 "$work/src/sdl2" "$work/build/sdl2-android" \
    "$work/build/sdl2-android/libSDL2.so" "$elf_validator"
riftdeck_cmake_configure -S "$work/src/openal" -B "$work/build/openal-android" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DCMAKE_POLICY_DEFAULT_CMP0057=NEW -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=24 -DCMAKE_BUILD_TYPE="$riftdeck_build_type" \
    -DCMAKE_C_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" -DCMAKE_CXX_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" \
    -DCMAKE_C_FLAGS_RELEASE="$riftdeck_release_flags" -DCMAKE_CXX_FLAGS_RELEASE="$riftdeck_release_flags" \
    -DALSOFT_UTILS=OFF -DALSOFT_EXAMPLES=OFF -DALSOFT_TESTS=OFF
riftdeck_dependency_output_prepare openal "$work/src/openal" "$work/build/openal-android" \
    "$work/build/openal-android/libopenal.so" "$elf_validator"
cmake --build "$work/build/openal-android" -j "$RIFTDECK_JOBS"
riftdeck_dependency_output_record openal "$work/src/openal" "$work/build/openal-android" \
    "$work/build/openal-android/libopenal.so" "$elf_validator"
# The fork ships a corrected Android header; its generic copy has an unmatched #endif.
if ! cmp -s "$work/src/mpg123/android/mpg123.h" "$work/src/mpg123/src/include/mpg123.h"; then
    cp "$work/src/mpg123/android/mpg123.h" "$work/src/mpg123/src/include/mpg123.h"
fi
riftdeck_cmake_configure -S "$work/src/mpg123/ports/cmake" -B "$work/build/mpg123-android" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=24 -DCMAKE_BUILD_TYPE="$riftdeck_build_type" \
    -DCMAKE_C_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" -DCMAKE_CXX_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" \
    -DCMAKE_C_FLAGS_RELEASE="$riftdeck_release_flags" -DCMAKE_CXX_FLAGS_RELEASE="$riftdeck_release_flags" \
    -DBUILD_LIBOUT123=OFF -DBUILD_SHARED_LIBS=ON
riftdeck_dependency_output_prepare mpg123 "$work/src/mpg123" "$work/build/mpg123-android" \
    "$work/build/mpg123-android/src/libmpg123/libmpg123.so" "$elf_validator" \
    "$work/src/mpg123/src/include/mpg123.h"
cmake --build "$work/build/mpg123-android" --target libmpg123 -j "$RIFTDECK_JOBS"
riftdeck_dependency_output_record mpg123 "$work/src/mpg123" "$work/build/mpg123-android" \
    "$work/build/mpg123-android/src/libmpg123/libmpg123.so" "$elf_validator" \
    "$work/src/mpg123/src/include/mpg123.h"
riftdeck_cmake_configure -S "$work/src/audiolibs/fluidsynth-lite" -B "$work/build/fluidlite-android" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=24 -DCMAKE_BUILD_TYPE="$riftdeck_build_type" \
    -DCMAKE_C_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" -DCMAKE_CXX_FLAGS_RELWITHDEBINFO="$riftdeck_rel_flags" \
    -DCMAKE_C_FLAGS_RELEASE="$riftdeck_release_flags" -DCMAKE_CXX_FLAGS_RELEASE="$riftdeck_release_flags" \
    -DBUILD_SHARED_LIBS=OFF \
    '-DCMAKE_C_FLAGS=-Wno-error=single-bit-bitfield-constant-conversion -Wno-error=unused-but-set-variable'
riftdeck_dependency_output_prepare fluidlite "$work/src/audiolibs" \
    "$work/build/fluidlite-android" "$work/build/fluidlite-android/src/libfluidsynth.a" \
    "$archive_validator"
cmake --build "$work/build/fluidlite-android" -j "$RIFTDECK_JOBS"
riftdeck_dependency_output_record fluidlite "$work/src/audiolibs" \
    "$work/build/fluidlite-android" "$work/build/fluidlite-android/src/libfluidsynth.a" \
    "$archive_validator"
python3 "$root/tools/riftdeck/check-fluidlite-api.py" \
    "$root/libraries/ZMusic/source/mididevices/music_fluidsynth_mididevice.cpp" \
    "$work/build/fluidlite-android/src/libfluidsynth.a" \
    "$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-nm"
mkdir -p "$work/build/libvpx-android" "$work/include"
sh "$root/tools/riftdeck/repair-sdl-include-link.sh" "$work"
(
    cd "$work/build/libvpx-android"
    PATH="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"; export PATH
    export CC=aarch64-linux-android24-clang CXX=aarch64-linux-android24-clang++
    export AR=llvm-ar AS=aarch64-linux-android24-clang LD=aarch64-linux-android24-clang
    export RANLIB=llvm-ranlib STRIP=llvm-strip
    vpx_configure_args='--target=arm64-android-gcc --disable-examples --disable-tools --disable-docs --disable-unit-tests --disable-webm-io --enable-pic --disable-shared'
    vpx_compiler_version=$(aarch64-linux-android24-clang --version | sed -n '1p')
    vpx_make_version=$(make --version | sed -n '1p')
    vpx_source_identity=$(cat "$work/src/libvpx/.riftdeck-integrity")
    vpx_fingerprint=$(printf '%s\n' "$vpx_commit" "$vpx_source_identity" "$ndk" \
        "$work/src/libvpx" "$work/build/libvpx-android" "$vpx_compiler_version" \
        "$vpx_make_version" "$vpx_configure_args" | sha256sum | awk '{print $1}')
    vpx_archive="$work/build/libvpx-android/libvpx.a"
    vpx_stamp="$work/build/libvpx-android/.riftdeck-output.json"
    archive_tool="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-ar"
    if python3 "$root/tools/riftdeck/cache-output.py" check \
        "$vpx_stamp" "$vpx_fingerprint" "$vpx_archive" "$archive_tool"; then
        :
    else
        rm -f "$vpx_archive"
        "$work/src/libvpx/configure" $vpx_configure_args
        python3 "$root/tools/riftdeck/repair-libvpx-dependencies.py" \
            "$work/build/libvpx-android" "$work/src/libvpx"
        make -j "$RIFTDECK_JOBS"
        python3 "$root/tools/riftdeck/cache-output.py" record \
            "$vpx_stamp" "$vpx_fingerprint" "$vpx_archive" "$archive_tool"
    fi
)
printf 'Host tools: %s\nSDL2: %s\nlibvpx: %s\n' "$work/build/host/ImportExecutables.cmake" "$work/build/sdl2-android/libSDL2.so" "$work/build/libvpx-android/libvpx.a"
