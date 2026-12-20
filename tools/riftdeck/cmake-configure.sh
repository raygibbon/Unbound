#!/bin/sh

riftdeck_cmake_configure() {
    if [ "$#" -ge 4 ] && [ "$1" = '-S' ] && [ "$3" = '-B' ]; then
        source_dir=$2
        build_dir=$4
        cache="$build_dir/CMakeCache.txt"
        if [ -f "$cache" ]; then
            cached_source=$(sed -n 's/^CMAKE_HOME_DIRECTORY:INTERNAL=//p' "$cache")
            if [ -n "$cached_source" ] && [ "$cached_source" != "$source_dir" ]; then
                index=1
                archive="$build_dir.previous-relocated-$index"
                while [ -e "$archive" ]; do
                    index=$((index + 1))
                    archive="$build_dir.previous-relocated-$index"
                done
                mv "$build_dir" "$archive"
                mkdir -p "$build_dir"
                printf '[CACHE] CMake source moved; preserving stale build tree at %s.\n' "$archive"
            else
                cached_generator=$(sed -n 's/^CMAKE_GENERATOR:INTERNAL=//p' "$cache")
                if [ -n "${RIFTDECK_CMAKE_GENERATOR:-}" ] &&
                    [ -n "$cached_generator" ] &&
                    [ "$cached_generator" != "$RIFTDECK_CMAKE_GENERATOR" ]; then
                    index=1
                    archive="$build_dir.previous-generator-$index"
                    while [ -e "$archive" ]; do
                        index=$((index + 1))
                        archive="$build_dir.previous-generator-$index"
                    done
                    mv "$build_dir" "$archive"
                    mkdir -p "$build_dir"
                    printf '[CACHE] CMake generator changed; preserving prior build tree at %s.\n' "$archive"
                fi
            fi
        fi
    fi
    if [ -n "${RIFTDECK_CMAKE_GENERATOR:-}" ]; then
        set -- -G "$RIFTDECK_CMAKE_GENERATOR" "$@"
    fi
    if [ -n "${RIFTDECK_COMPILER_CACHE:-}" ]; then
        set -- "$@" "-DCMAKE_C_COMPILER_LAUNCHER=$RIFTDECK_COMPILER_CACHE" \
            "-DCMAKE_CXX_COMPILER_LAUNCHER=$RIFTDECK_COMPILER_CACHE"
    fi
    log=$(mktemp "${TMPDIR:-/tmp}/riftdeck-cmake-configure.XXXXXX") || {
        echo 'Cannot create temporary CMake configure log.' >&2
        return 1
    }
    if cmake "$@" >"$log" 2>&1; then
        cat "$log"
        rm -f "$log"
        return 0
    else
        status=$?
    fi
    cat "$log"
    if grep -Fq 'The current CMakeCache.txt directory' "$log" &&
        grep -Fq 'is different than the directory' "$log"; then
        rm -f "$log"
        printf '%s\n' '[CACHE] CMake detected a relocated build tree; retrying after its cache-path refresh.'
        cmake "$@"
        return $?
    fi
    rm -f "$log"
    return "$status"
}
