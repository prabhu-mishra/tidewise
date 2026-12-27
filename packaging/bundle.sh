#!/bin/sh
# Builds the Linux app and packs it for a release, with a checksum next to it.
set -eu
cd "$(dirname "$0")/.."
./gradlew :app:createDistributable --console=plain
app=app/build/compose/binaries/main/app
cp packaging/tidewise.desktop packaging/tidewise.svg LICENSE "$app/tidewise/"
mkdir -p build/release
tar -C "$app" --owner=0 --group=0 --numeric-owner -czf build/release/tidewise-linux-x64.tar.gz tidewise
cd build/release
sha256sum tidewise-linux-x64.tar.gz > tidewise-linux-x64.tar.gz.sha256
ls -lh
