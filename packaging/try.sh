#!/bin/sh
# Opens the packaged app on a virtual screen, to find parts that are missing from the package.
set -eu
cd "$(dirname "$0")/.."
app=app/build/compose/binaries/main/app/tidewise/bin/tidewise
work=$(mktemp -d)
status=0
dbus-daemon --session --nofork --address="unix:path=$work/bus" &
bus=$!
trap 'kill "$bus" 2>/dev/null; rm -rf "$work"' EXIT
# There is no graphics card on a build server.
export SKIKO_RENDER_API=SOFTWARE DBUS_SESSION_BUS_ADDRESS="unix:path=$work/bus" TIDEWISE_DATA="$work/data"
timeout 25 xvfb-run -a "$app" > "$work/log" 2>&1 || status=$?
cat "$work/log"
# 124 means it was still open when the time was up, as it should be.
[ "$status" = 124 ] || { echo "The app closed by itself ($status)"; exit 1; }
[ -s "$work/data/tidewise.json" ] || { echo "The app did not save"; exit 1; }
! grep -E 'Exception|Error|did not answer' "$work/log"
