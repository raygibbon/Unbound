#!/bin/sh

riftdeck_dependency_output_prepare() {
    label=$1 source_dir=$2 build_dir=$3 output=$4 validator=$5
    shift 5
    riftdeck_dependency_output_prepare_identity "$label" \
        "$source_dir/.riftdeck-integrity" "$build_dir" "$output" "$validator" "$@"
}

riftdeck_dependency_output_prepare_identity() {
    label=$1 source_identity=$2 build_dir=$3 output=$4 validator=$5
    shift 5
    stamp="$work/cache/dependency-outputs/$label.json"
    fingerprint=$(python3 "$root/tools/riftdeck/dependency-fingerprint.py" \
        "$source_identity" "$build_dir/CMakeCache.txt" \
        "$ndk/source.properties" "$output" "$@")
    if [ -f "$stamp" ]; then
        if python3 "$root/tools/riftdeck/cache-output.py" check \
            "$stamp" "$fingerprint" "$output" "$validator"; then
            return 0
        fi
        echo "[CACHE] Rebuilding invalid dependency output: $label"
    else
        echo "[CACHE] Establishing dependency output baseline: $label"
        if python3 "$root/tools/riftdeck/cache-output.py" validate "$output" "$validator"; then
            return 0
        fi
    fi
    rm -f "$output"
}

riftdeck_dependency_output_record() {
    label=$1 source_dir=$2 build_dir=$3 output=$4 validator=$5
    shift 5
    riftdeck_dependency_output_record_identity "$label" \
        "$source_dir/.riftdeck-integrity" "$build_dir" "$output" "$validator" "$@"
}

riftdeck_dependency_output_record_identity() {
    label=$1 source_identity=$2 build_dir=$3 output=$4 validator=$5
    shift 5
    stamp="$work/cache/dependency-outputs/$label.json"
    fingerprint=$(python3 "$root/tools/riftdeck/dependency-fingerprint.py" \
        "$source_identity" "$build_dir/CMakeCache.txt" \
        "$ndk/source.properties" "$output" "$@")
    python3 "$root/tools/riftdeck/cache-output.py" record \
        "$stamp" "$fingerprint" "$output" "$validator"
}
