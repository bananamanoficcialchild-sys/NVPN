#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOST_OUT="$ROOT_DIR/native-out"

chmod +x "$ROOT_DIR/native/build_ciadpi.sh" "$ROOT_DIR/native/fetch_singbox.sh" "$ROOT_DIR/gradlew"
"$ROOT_DIR/native/build_ciadpi.sh" "$HOST_OUT" --host-only
"$ROOT_DIR/native/fetch_singbox.sh" "$HOST_OUT/singbox" --host-only

echo "[nvpn-test] Running Gradle JVM + native host libciadpi.so + sing-box 1.14 check tests..."
NVPN_HOST_LIB_DIR="$HOST_OUT/host" \
NVPN_SINGBOX_BIN="$HOST_OUT/singbox/host/sing-box" \
  "$ROOT_DIR/gradlew" -p "$ROOT_DIR" testDebugUnitTest --no-daemon
