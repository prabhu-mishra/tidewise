#!/bin/sh
# Opens the packaged app on a virtual screen, to find parts that are missing from the package.
set -eu
cd "$(dirname "$0")/.."
app=app/build/compose/binaries/main/app/tidewise/bin/tidewise
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
status=0
TIDEWISE_DATA="$work/data" timeout 25 xvfb-run -a dbus-run-session -- "$app" > "$work/log" 2>&1 || status=$?
cat "$work/log"
# 124 means it was still open when the time was up, as it should be.
[ "$status" = 124 ] || { echo "The app closed by itself ($status)"; exit 1; }
[ -s "$work/data/tidewise.json" ] || { echo "The app did not save"; exit 1; }
! grep -E 'Exception|Error|did not answer' "$work/log"
