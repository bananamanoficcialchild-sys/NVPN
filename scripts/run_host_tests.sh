#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOST_OUT="$ROOT_DIR/native-out"

chmod +x "$ROOT_DIR/native/build_ciadpi.sh" "$ROOT_DIR/gradlew"
"$ROOT_DIR/native/build_ciadpi.sh" "$HOST_OUT" --host-only

echo "[nvpn-test] Running Gradle JVM + native host libciadpi.so tests..."
NVPN_HOST_LIB_DIR="$HOST_OUT/host" "$ROOT_DIR/gradlew" -p "$ROOT_DIR" testDebugUnitTest --no-daemon
