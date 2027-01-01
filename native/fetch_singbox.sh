#!/usr/bin/env bash
set -euo pipefail

OUT_DIR="${1:?Usage: fetch_singbox.sh <out-dir> [--host-only]}"
MODE="${2:-android}"

SINGBOX_VERSION="1.14.13"
BASE_URL="https://github.com/SagerNet/sing-box/releases/download/v${SINGBOX_VERSION}"

mkdir -p "$OUT_DIR/cache"

if [ "$MODE" = "--host-only" ]; then
  ARCH_HOST="$(uname -m)"
  case "$ARCH_HOST" in
    x86_64) SB_ARCH="amd64" ;;
    aarch64|arm64) SB_ARCH="arm64" ;;
    *) echo "ERROR: Unsupported host arch: $ARCH_HOST" >&2; exit 1 ;;
  esac
  TAR="$OUT_DIR/cache/sing-box-${SINGBOX_VERSION}-linux-${SB_ARCH}.tar.gz"
  if [ ! -f "$TAR" ]; then
    echo "[nvpn-singbox] Downloading official SagerNet/sing-box v${SINGBOX_VERSION} (linux-${SB_ARCH})..."
    curl -fsSL -o "$TAR" "${BASE_URL}/sing-box-${SINGBOX_VERSION}-linux-${SB_ARCH}.tar.gz"
  fi
  mkdir -p "$OUT_DIR/host"
  tar -xzf "$TAR" -C "$OUT_DIR/cache"
  cp "$OUT_DIR/cache/sing-box-${SINGBOX_VERSION}-linux-${SB_ARCH}/sing-box" "$OUT_DIR/host/sing-box"
  chmod +x "$OUT_DIR/host/sing-box"
  "$OUT_DIR/host/sing-box" version | head -n 4
  exit 0
fi

fetch_abi() {
  local ABI="$1"
  local SB_ARCH="$2"
  local TAR="$OUT_DIR/cache/sing-box-${SINGBOX_VERSION}-android-${SB_ARCH}.tar.gz"
  local DEST_DIR="$OUT_DIR/jniLibs/$ABI"
  local DEST_SO="$DEST_DIR/libsingbox.so"
  mkdir -p "$DEST_DIR"
  if [ ! -f "$TAR" ]; then
    echo "[nvpn-singbox] Downloading SagerNet/sing-box v${SINGBOX_VERSION} (android-${SB_ARCH} -> $ABI)..."
    curl -fsSL -o "$TAR" "${BASE_URL}/sing-box-${SINGBOX_VERSION}-android-${SB_ARCH}.tar.gz"
  fi
  rm -rf "$OUT_DIR/cache/sing-box-${SINGBOX_VERSION}-android-${SB_ARCH}"
  tar -xzf "$TAR" -C "$OUT_DIR/cache"
  cp "$OUT_DIR/cache/sing-box-${SINGBOX_VERSION}-android-${SB_ARCH}/sing-box" "$DEST_SO"
  chmod 0755 "$DEST_SO"
  local SZ
  SZ=$(stat -c%s "$DEST_SO")
  if [ "$SZ" -lt 1000000 ]; then
    echo "ERROR: Unexpected size for $DEST_SO: $SZ bytes" >&2
    exit 1
  fi
  echo "  -> $DEST_SO ($SZ bytes)"
}

fetch_abi "arm64-v8a"   "arm64"
fetch_abi "armeabi-v7a" "arm"
fetch_abi "x86"         "386"
fetch_abi "x86_64"      "amd64"

ls -lh "$OUT_DIR/jniLibs/"*/libsingbox.so
