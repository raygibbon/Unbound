#!/bin/sh

riftdeck_build_settings() {
    if [ "${RIFTDECK_BUILD_SETTINGS_READY:-}" = 1 ]; then return; fi

    cpu_count=$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo 1)
    case "$cpu_count" in ''|*[!0-9]*|0) cpu_count=1 ;; esac

    if [ -n "${RIFTDECK_JOBS:-}" ]; then
        case "$RIFTDECK_JOBS" in ''|*[!0-9]*|0)
            echo 'RIFTDECK_JOBS must be a positive integer.' >&2
            return 1
        esac
        jobs=$RIFTDECK_JOBS
    else
        available_kib=$(awk '/^MemAvailable:/ { print $2; exit }' /proc/meminfo 2>/dev/null)
        case "$available_kib" in ''|*[!0-9]*) available_kib=1536 ;; esac
        memory_jobs=$((available_kib / (1536 * 1024)))
        [ "$memory_jobs" -gt 0 ] || memory_jobs=1
        jobs=$cpu_count
        [ "$jobs" -le "$memory_jobs" ] || jobs=$memory_jobs
    fi
    RIFTDECK_JOBS=$jobs
    export RIFTDECK_JOBS

    if [ -z "${RIFTDECK_CMAKE_GENERATOR:-}" ]; then
        if command -v ninja >/dev/null 2>&1; then
            RIFTDECK_CMAKE_GENERATOR=Ninja
        else
            RIFTDECK_CMAKE_GENERATOR='Unix Makefiles'
        fi
    fi
    case "$RIFTDECK_CMAKE_GENERATOR" in
        Ninja|'Unix Makefiles') ;;
        *) echo "Unsupported Android CMake generator: $RIFTDECK_CMAKE_GENERATOR" >&2; return 1 ;;
    esac
    if [ "$RIFTDECK_CMAKE_GENERATOR" = Ninja ] && ! command -v ninja >/dev/null 2>&1; then
        echo 'RIFTDECK_CMAKE_GENERATOR=Ninja requires ninja on PATH.' >&2
        return 1
    fi
    export RIFTDECK_CMAKE_GENERATOR

    case "${RIFTDECK_COMPILER_CACHE:-auto}" in
        auto)
            if command -v sccache >/dev/null 2>&1; then
                RIFTDECK_COMPILER_CACHE=$(command -v sccache)
            elif command -v ccache >/dev/null 2>&1; then
                RIFTDECK_COMPILER_CACHE=$(command -v ccache)
            else
                RIFTDECK_COMPILER_CACHE=
            fi
            ;;
        off|'') RIFTDECK_COMPILER_CACHE= ;;
        *)
            if ! command -v "$RIFTDECK_COMPILER_CACHE" >/dev/null 2>&1; then
                echo "Compiler cache not found: $RIFTDECK_COMPILER_CACHE" >&2
                return 1
            fi
            RIFTDECK_COMPILER_CACHE=$(command -v "$RIFTDECK_COMPILER_CACHE")
            ;;
    esac
    export RIFTDECK_COMPILER_CACHE
    RIFTDECK_BUILD_SETTINGS_READY=1
    export RIFTDECK_BUILD_SETTINGS_READY
    printf '[BUILD] generator=%s jobs=%s compiler_cache=%s\n' \
        "$RIFTDECK_CMAKE_GENERATOR" "$RIFTDECK_JOBS" \
        "${RIFTDECK_COMPILER_CACHE:-off}"
}

riftdeck_run_stage() {
    label=$1
    shift
    started=$(date +%s)
    if "$@"; then status=0; else status=$?; fi
    ended=$(date +%s)
    printf '[TIMING] stage=%s seconds=%s status=%s\n' \
        "$label" "$((ended - started))" "$status"
    return "$status"
}
