#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
xcodegen generate --spec project.yml
MODE="${1:-simulator}"
if [ "$MODE" = device ]; then
 xcodebuild -project AtomControl.xcodeproj -scheme AtomControl -configuration Debug -destination generic/platform=iOS -derivedDataPath build-device -allowProvisioningUpdates build
 WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
 mkdir -p "$WORK/Payload" ../dist
 cp -R build-device/Build/Products/Debug-iphoneos/AtomControl.app "$WORK/Payload/"
 IPA="$PWD/../dist/Atom-Control-iOS.ipa"
 (cd "$WORK" && zip -qry "$IPA" Payload)
else
 xcodebuild -project AtomControl.xcodeproj -scheme AtomControl -sdk iphonesimulator -configuration Debug -derivedDataPath build CODE_SIGNING_ALLOWED=NO build
fi
