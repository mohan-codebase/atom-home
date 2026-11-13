#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
swiftc src/Protocol.swift src/LANTransport.swift src/FanMotion.swift src/Peers.swift tools/ProtocolChecks.swift -o "$WORK/ProtocolChecks"
"$WORK/ProtocolChecks"
