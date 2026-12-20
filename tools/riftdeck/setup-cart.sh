#!/bin/sh
# Create the familiar ignored build/tools/cart entry point after a checkout.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
mkdir -p "$root/build/tools"
target="$root/build/tools/cart"
if [ -e "$target" ] || [ -L "$target" ]; then
    if [ -L "$target" ] && [ "$(readlink "$target")" = '../../tools/riftdeck/cart' ]; then
        echo "Cart adapter already installed: $target"
        exit 0
    fi
    echo "Refusing to replace existing $target; inspect it first." >&2
    exit 1
fi
ln -s ../../tools/riftdeck/cart "$target"
echo "Created $target"
