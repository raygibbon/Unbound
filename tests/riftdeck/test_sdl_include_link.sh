#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT HUP INT TERM
mkdir -p "$tmp/work/src/sdl2/include" "$tmp/work/include"
ln -s /old/checkout/include "$tmp/work/include/SDL2"
sh "$root/tools/riftdeck/repair-sdl-include-link.sh" "$tmp/work" >/dev/null
[ "$(readlink "$tmp/work/include/SDL2")" = ../src/sdl2/include ]
[ -d "$tmp/work/include/SDL2" ]
mv "$tmp/work" "$tmp/relocated"
[ -d "$tmp/relocated/include/SDL2" ]
sh "$root/tools/riftdeck/repair-sdl-include-link.sh" "$tmp/relocated" >/dev/null
rm "$tmp/relocated/include/SDL2"
mkdir "$tmp/relocated/include/SDL2"
if sh "$root/tools/riftdeck/repair-sdl-include-link.sh" "$tmp/relocated" >/dev/null 2>&1; then
    echo 'Replaced a non-symlink SDL2 include directory' >&2
    exit 1
fi
[ -d "$tmp/relocated/include/SDL2" ]
echo 'PASS: SDL include link relocation and non-symlink preservation'
