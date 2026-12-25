#!/usr/bin/env bash
# Packs the Samsung TV app: bash samsung/build.sh [output.wgt]. It is not signed; the installer does that (see README.md).
set -euo pipefail
out="$(realpath -m "${1:-samsung/dist/GLZ-TV-Samsung.wgt}")"
cd "$(dirname "$0")"
mkdir -p "$(dirname "$out")"
rm -f "$out"
zip -q -X "$out" config.xml index.html main.js icon.png
echo "$out"
