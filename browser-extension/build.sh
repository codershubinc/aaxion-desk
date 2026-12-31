#!/usr/bin/env bash
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR="$DIR/dist"
mkdir -p "$DIST_DIR"

FILES=(
  manifest.json
  lib/config.js
  lib/logger.js
  lib/auth.js
  lib/downloads.js
  lib/stats.js
  lib/ws.js
  background.js
  content.js
  content.css
  popup.html
  popup.js
  stats.html
  stats.js
  logs.html
  logs.js
  icons/aaxion.svg
  icons/aaxion-16.png
  icons/aaxion-32.png
  icons/aaxion-48.png
  icons/aaxion-64.png
  icons/aaxion-128.png
)

VERSION="$(python3 -c 'import json, sys; print(json.load(open(sys.argv[1]))["version"])' "$DIR/manifest.json")"

ZIP_VER="$DIST_DIR/aaxion-music-zen-v${VERSION}.zip"
XPI_VER="$DIST_DIR/aaxion-music-zen-v${VERSION}.xpi"
ZIP_OUT="$DIST_DIR/aaxion-music-zen.zip"
XPI_OUT="$DIST_DIR/aaxion-music-zen.xpi"

rm -f "$ZIP_VER" "$XPI_VER" "$ZIP_OUT" "$XPI_OUT"
(
  cd "$DIR"
  if command -v zip >/dev/null 2>&1; then
    zip -q -r "$ZIP_VER" "${FILES[@]}"
  else
    python3 - "$ZIP_VER" "${FILES[@]}" <<'PY'
import sys, zipfile
out_path, *files = sys.argv[1:]
with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
    for f in files:
        zf.write(f, arcname=f)
PY
  fi
  cp "$ZIP_VER" "$XPI_VER"
  cp "$ZIP_VER" "$ZIP_OUT"
  cp "$ZIP_VER" "$XPI_OUT"
)

echo "Built (v${VERSION}):"
echo "  $ZIP_VER"
echo "  $XPI_VER"
echo "  $ZIP_OUT"
echo "  $XPI_OUT"
