#!/bin/sh
# Noninteractive codec smoke tests; fixtures are generated and do not contain game assets.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
work=${RIFTDECK_DEPS_DIR:-"$root/build/riftdeck-deps"}
ndk=${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}
adb=${ADB:-adb}
cc="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android24-clang"
tmp=$(mktemp -d); remote="/data/local/tmp/riftdeck-audio-$$"
cleanup() { "$adb" shell rm -rf "$remote" >/dev/null 2>&1 || true; rm -rf "$tmp"; }
trap cleanup EXIT HUP INT TERM
ffmpeg -hide_banner -loglevel error -f lavfi -i 'sine=frequency=440:sample_rate=44100:duration=0.2' -c:a pcm_s16le "$tmp/tone.wav"
ffmpeg -hide_banner -loglevel error -i "$tmp/tone.wav" -c:a libvorbis "$tmp/tone.ogg"
ffmpeg -hide_banner -loglevel error -i "$tmp/tone.wav" -c:a flac "$tmp/tone.flac"
ffmpeg -hide_banner -loglevel error -i "$tmp/tone.wav" -c:a libopus "$tmp/tone.opus"
ffmpeg -hide_banner -loglevel error -i "$tmp/tone.wav" -c:a libmp3lame "$tmp/tone.mp3"
"$cc" -Wall -Wextra -Werror -I"$work/codecs-android/include" "$root/tools/riftdeck/tests/sndfile-smoke.c" -ldl -o "$tmp/sndfile-smoke"
"$cc" -Wall -Wextra -Werror -I"$work/src/mpg123/src/include" "$root/tools/riftdeck/tests/mpg123-smoke.c" "$work/build/mpg123-android/src/libmpg123/libmpg123.so" -o "$tmp/mpg123-smoke"
cp "$work/codecs-android/lib/libsndfile.so" "$tmp/"
cp "$work/build/mpg123-android/src/libmpg123/libmpg123.so" "$tmp/"
"$adb" shell mkdir -p "$remote"
"$adb" push "$tmp/." "$remote/" >/dev/null
for format in wav ogg flac opus; do
    "$adb" shell "LD_LIBRARY_PATH=$remote $remote/sndfile-smoke $remote/tone.$format"
done
"$adb" shell "LD_LIBRARY_PATH=$remote $remote/mpg123-smoke $remote/tone.mp3"
printf 'not an audio file\n' > "$tmp/invalid.audio"
"$adb" push "$tmp/invalid.audio" "$remote/invalid.audio" >/dev/null
if "$adb" shell "LD_LIBRARY_PATH=$remote $remote/sndfile-smoke $remote/invalid.audio"; then
    echo 'FAIL: invalid audio was accepted' >&2; exit 1
fi
"$adb" shell mv "$remote/libsndfile.so" "$remote/libsndfile.hidden"
if "$adb" shell "LD_LIBRARY_PATH=$remote $remote/sndfile-smoke $remote/tone.wav"; then
    echo 'FAIL: missing libsndfile was accepted' >&2; exit 1
fi
printf '%s\n' 'PASS: Android dynamic loading and generated PCM, Vorbis, FLAC, Opus and MP3 decode smoke tests'
