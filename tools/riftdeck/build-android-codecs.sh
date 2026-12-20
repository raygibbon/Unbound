#!/bin/sh
# Pinned Android codec chain for ZMusic's dynamically loaded libsndfile.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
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
[ -f "$ndk/build/cmake/android.toolchain.cmake" ] || { echo 'Android NDK is required' >&2; exit 1; }
. "$root/tools/riftdeck/dependency-cache.sh"
llvm_tools="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
archive_validator="archive:$llvm_tools/llvm-ar"
elf_validator="elf:$llvm_tools/llvm-readelf"
prefix="$work/codecs-android"
mkdir -p "$work/downloads" "$work/src" "$work/build" "$prefix"
fetch_stage() {
    name=$1 tag=$2 digest=$3 repo=$4
    archive="$work/downloads/$name-$tag.tar.gz"
    if [ ! -f "$archive" ]; then
        curl -fL --retry 2 "https://github.com/$repo/archive/refs/tags/$tag.tar.gz" -o "$archive.part"
        mv "$archive.part" "$archive"
    fi
    printf '%s  %s\n' "$digest" "$archive" | sha256sum -c -
    python3 "$root/tools/riftdeck/stage-android-dependency.py" "$archive" "$digest" "$work/src/codec-$name" "$work/build/codec-$name"
}
fetch_stage ogg v1.3.5 f6f1b04cfa4e98b70ffe775d5e302d9c6b98541f05159af6de2d6617817ed7d6 xiph/ogg
fetch_stage vorbis v1.3.7 270c76933d0934e42c5ee0a54a36280e2d87af1de3cc3e584806357e237afd13 xiph/vorbis
fetch_stage flac 1.4.3 0a4bb82a30609b606650d538a804a7b40205366ce8fc98871b0ecf3fbb0611ee xiph/flac
fetch_stage opus v1.5.2 9480e329e989f70d69886ded470c7f8cfe6c0667cc4196d4837ac9e668fb7404 xiph/opus
fetch_stage sndfile 1.2.2 ffe12ef8add3eaca876f04087734e6e8e029350082f3251f565fa9da55b52121 libsndfile/libsndfile
export PKG_CONFIG_LIBDIR="$prefix/lib/pkgconfig:$prefix/share/pkgconfig"
unset PKG_CONFIG_PATH
build_codec() {
    name=$1; shift
    case "$name" in
        ogg) outputs='libogg.a'; validator=$archive_validator ;;
        vorbis) outputs='lib/libvorbis.a lib/libvorbisenc.a lib/libvorbisfile.a'; validator=$archive_validator ;;
        flac) outputs='src/libFLAC/libFLAC.a'; validator=$archive_validator ;;
        opus) outputs='libopus.a'; validator=$archive_validator ;;
        sndfile) outputs='libsndfile.so'; validator=$elf_validator ;;
        *) echo "Unknown codec dependency: $name" >&2; return 1 ;;
    esac
    source_dir="$work/src/codec-$name"
    build_dir="$work/build/codec-$name"
    riftdeck_cmake_configure -S "$work/src/codec-$name" -B "$work/build/codec-$name" \
        -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
        -DCMAKE_POLICY_DEFAULT_CMP0057=NEW -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=24 -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_INSTALL_PREFIX="$prefix" \
        -DCMAKE_PREFIX_PATH="$prefix" -DCMAKE_FIND_ROOT_PATH="$prefix" -DBUILD_TESTING=OFF -DBUILD_PROGRAMS=OFF "$@"
    for relative_output in $outputs; do
        codec_cache_output prepare "$name" build "$build_dir/$relative_output" "$validator"
    done
    cmake --build "$build_dir" -j "$RIFTDECK_JOBS"
    for relative_output in $outputs; do
        codec_cache_output record "$name" build "$build_dir/$relative_output" "$validator"
    done
    for relative_output in $outputs; do
        build_output="$build_dir/$relative_output"
        installed_output="$prefix/lib/${relative_output##*/}"
        codec_cache_output prepare "$name" install "$installed_output" "$validator" "$build_output"
    done
    cmake --install "$build_dir"
    for relative_output in $outputs; do
        build_output="$build_dir/$relative_output"
        installed_output="$prefix/lib/${relative_output##*/}"
        codec_cache_output record "$name" install "$installed_output" "$validator" "$build_output"
    done
}
codec_cache_output() {
    action=$1 name=$2 stage=$3 output=$4 validator=$5
    shift 5
    label="codec-$name-$stage-${output##*/}"
    source_dir="$work/src/codec-$name"
    build_dir="$work/build/codec-$name"
    case "$name" in
        ogg|opus)
            if [ "$action" = prepare ]; then
                riftdeck_dependency_output_prepare "$label" "$source_dir" "$build_dir" \
                    "$output" "$validator" "$@"
            else
                riftdeck_dependency_output_record "$label" "$source_dir" "$build_dir" \
                    "$output" "$validator" "$@"
            fi
            ;;
        vorbis|flac)
            if [ "$action" = prepare ]; then
                riftdeck_dependency_output_prepare "$label" "$source_dir" "$build_dir" \
                    "$output" "$validator" "$@" "$prefix/lib/libogg.a" "$prefix/include/ogg"
            else
                riftdeck_dependency_output_record "$label" "$source_dir" "$build_dir" \
                    "$output" "$validator" "$@" "$prefix/lib/libogg.a" "$prefix/include/ogg"
            fi
            ;;
        sndfile)
            if [ "$action" = prepare ]; then
                riftdeck_dependency_output_prepare "$label" "$source_dir" "$build_dir" \
                    "$output" "$validator" "$@" \
                    "$prefix/lib/libFLAC.a" "$prefix/lib/libogg.a" "$prefix/lib/libopus.a" \
                    "$prefix/lib/libvorbis.a" "$prefix/lib/libvorbisenc.a" \
                    "$prefix/lib/libvorbisfile.a" "$prefix/include/FLAC" \
                    "$prefix/include/ogg" "$prefix/include/opus" "$prefix/include/vorbis"
            else
                riftdeck_dependency_output_record "$label" "$source_dir" "$build_dir" \
                    "$output" "$validator" "$@" \
                    "$prefix/lib/libFLAC.a" "$prefix/lib/libogg.a" "$prefix/lib/libopus.a" \
                    "$prefix/lib/libvorbis.a" "$prefix/lib/libvorbisenc.a" \
                    "$prefix/lib/libvorbisfile.a" "$prefix/include/FLAC" \
                    "$prefix/include/ogg" "$prefix/include/opus" "$prefix/include/vorbis"
            fi
            ;;
    esac
}
build_codec ogg -DBUILD_SHARED_LIBS=OFF
build_codec vorbis -DBUILD_SHARED_LIBS=OFF
build_codec flac -DBUILD_SHARED_LIBS=OFF -DBUILD_CXXLIBS=OFF -DINSTALL_MANPAGES=OFF
build_codec opus -DBUILD_SHARED_LIBS=OFF -DOPUS_BUILD_TESTING=OFF -DOPUS_BUILD_PROGRAMS=OFF
# ZMusic already decodes MP3 using its existing mpg123 integration.
build_codec sndfile -DBUILD_SHARED_LIBS=ON -DENABLE_EXTERNAL_LIBS=ON -DENABLE_MPEG=OFF
