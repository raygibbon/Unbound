#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
tmp=$(mktemp -d "${TMPDIR:-/tmp}/riftdeck-cart-test.XXXXXX")
trap 'rm -rf "$tmp"' EXIT HUP INT TERM
mkdir -p "$tmp/project/tools/riftdeck" "$tmp/project/build/tools"
cp "$root/tools/riftdeck/cart" "$root/tools/riftdeck/setup-cart.sh" "$tmp/project/tools/riftdeck/"
cat > "$tmp/cart" <<'EOF'
#!/bin/sh
printf 'cart %s\n' "$*" >> "$TRACE"
[ "${FAIL_TARGET:-}" != "${3:-}" ]
EOF
cat > "$tmp/adb" <<'EOF'
#!/bin/sh
printf 'adb %s\n' "$*" >> "$TRACE"
if [ "$1 $2" = 'shell pidof' ]; then echo 1234; fi
EOF
chmod +x "$tmp/cart" "$tmp/adb" "$tmp/project/tools/riftdeck/"*
export TRACE="$tmp/trace" RIFTDECK_CART_BIN="$tmp/cart" ADB="$tmp/adb"
"$tmp/project/tools/riftdeck/setup-cart.sh" > /dev/null
"$tmp/project/tools/riftdeck/setup-cart.sh" > /dev/null
"$tmp/project/build/tools/cart" android run debug > /dev/null
cat > "$tmp/expected" <<'EOF'
cart test --name android-apk
cart test --name android-verify
cart test --name android-install
adb shell am start -n org.riftdeck.app/.LauncherActivity
adb shell pidof org.riftdeck.app
adb logcat --pid=1234
EOF
diff -u "$tmp/expected" "$TRACE"
: > "$TRACE"
if FAIL_TARGET=android-verify "$tmp/project/build/tools/cart" android run debug > /dev/null 2>&1; then
    echo 'Failed verification must stop the run' >&2; exit 1
fi
if grep -Eq 'android-install|^adb ' "$TRACE"; then echo 'Run continued after failure' >&2; exit 1; fi
if "$tmp/project/build/tools/cart" android run release > /dev/null 2>&1; then echo 'Release must be rejected' >&2; exit 1; fi
: > "$TRACE"
"$tmp/project/build/tools/cart" test --name android-verify
grep -qx 'cart test --name android-verify' "$TRACE"
echo 'PASS: Cart Android adapter command routing and failure handling'
