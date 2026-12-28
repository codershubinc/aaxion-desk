#!/usr/bin/env bash
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR="$DIR/dist"
mkdir -p "$DIST_DIR"

FILES=(
  manifest.json
  background.js
  content.js
  content.css
  popup.html
  popup.js
  icons/aaxion.svg
  icons/aaxion-16.png
  icons/aaxion-32.png
  icons/aaxion-48.png
  icons/aaxion-64.png
  icons/aaxion-128.png
)

ZIP_OUT="$DIST_DIR/aaxion-music-zen.zip"
XPI_OUT="$DIST_DIR/aaxion-music-zen.xpi"

rm -f "$ZIP_OUT" "$XPI_OUT"
(
  cd "$DIR"
  if command -v zip >/dev/null 2>&1; then
    zip -q -r "$ZIP_OUT" "${FILES[@]}"
  else
    python3 - "$ZIP_OUT" "${FILES[@]}" <<'PY'
import sys, zipfile
out_path, *files = sys.argv[1:]
with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
    for f in files:
        zf.write(f, arcname=f)
PY
  fi
  cp "$ZIP_OUT" "$XPI_OUT"
)

echo "Built:"
echo "  $ZIP_OUT"
echo "  $XPI_OUT"
