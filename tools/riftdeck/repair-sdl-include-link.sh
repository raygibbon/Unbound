#!/bin/sh
# Keep the generated include link relocatable, without replacing user files.
set -eu
work=$1
link="$work/include/SDL2"
target=../src/sdl2/include
mkdir -p "$work/include"
if [ -L "$link" ]; then
    if [ "$(readlink "$link")" = "$target" ]; then exit 0; fi
    rm "$link"
elif [ -e "$link" ]; then
    echo "Cannot repair SDL2 include link: $link is not a symlink" >&2
    exit 1
fi
ln -s "$target" "$link"
printf '[CACHE] repaired relocatable SDL2 include link: %s\n' "$link"
