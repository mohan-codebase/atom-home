#!/bin/sh
# Builds Atom Control for Windows (64-bit) and zips it to dist/Atom-Control-Windows-x64.zip.
# Runs on macOS: no Wine needed. (The .exe keeps Electron's default file icon; the window and taskbar use the app icon.)
set -e
cd "$(dirname "$0")"
[ -d node_modules/electron ] || npm install --no-audit --no-fund
node test.js
rm -rf build
# The packager runs on Electron's own Node: its unzip step silently does nothing on newer Node versions (26 and up).
ELECTRON="$(node -e "process.stdout.write(require('electron'))")"
ELECTRON_RUN_AS_NODE=1 ELECTRON_NO_ASAR=1 "$ELECTRON" node_modules/@electron/packager/bin/electron-packager.mjs . "Atom Control" --platform=win32 --arch=x64 --out=build --overwrite \
  --app-copyright="© 2026 Mohanavenkatesh A" --ignore='^/build' --ignore='^/test\.js$' --ignore='^/build\.sh$' >/dev/null
mkdir -p ../dist
rm -f ../dist/Atom-Control-Windows-x64.zip
(cd build && zip -qry ../../dist/Atom-Control-Windows-x64.zip "Atom Control-win32-x64")
echo "Built dist/Atom-Control-Windows-x64.zip ($(du -h ../dist/Atom-Control-Windows-x64.zip | cut -f1))"
