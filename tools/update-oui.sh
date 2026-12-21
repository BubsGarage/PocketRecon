#!/usr/bin/env bash
# Downloads the IEEE public MAC vendor registry into the app's assets,
# so PocketRecon can name Wi-Fi/BLE vendors fully offline.
# Run from the project folder:  ./tools/update-oui.sh
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="app/src/main/assets/oui.csv"
mkdir -p "$(dirname "$OUT")"
echo "Downloading IEEE OUI registry..."
curl -fL --retry 3 -A "PocketRecon-build" -o "$OUT.tmp" "https://standards-oui.ieee.org/oui/oui.csv"
# Count vendor records, whatever line endings the file uses (\n, \r\n or \r).
COUNT=$(tr '\r' '\n' < "$OUT.tmp" | grep -c '^MA-L,' || true)
if [ "${COUNT:-0}" -lt 10000 ]; then
  echo "Download looks wrong (only ${COUNT:-0} vendor records). Keeping the old file." >&2
  rm -f "$OUT.tmp"
  exit 1
fi
mv "$OUT.tmp" "$OUT"
echo "Saved $OUT ($COUNT vendor records)."
