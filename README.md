# NVPN

Standalone, zero-root Android anti-DPI VPN built on Android's `VpnService`, combining the real-world Russian cellular-tuned `libciadpi.so` engine (`hufrea/byedpi @ 306b65d4`) with `libhev-socks5-tunnel.so` (`2.21.0`), an encrypted in-tunnel DNS guard, and OS-level per-app split tunneling.

## Key Features

- **Zero-Root `VpnService` Architecture**
  - Routes phone traffic through native `libhev-socks5-tunnel.so` → local `127.0.0.1` `libciadpi.so` with two-layer loop protection (self-app exclusion + native JNI `VpnService.protect(fd)` on every outbound socket).
  - Reuses proven custom kernel hooks from `TUBR`: post-connect `--tubr-mss` (`TCP_MAXSEG=128` restored to `1460` after first send for PQ-TLS), `--tubr-wclamp`, and non-root ICMP `AutoTTL`.
- **Per-App Split Tunneling**
  - **Exclude mode (default):** OS-level `addDisallowedApplication` keeps excluded apps 100% direct with zero overhead.
  - **Include-only mode:** `addAllowedApplication` routes only selected apps through NVPN.
  - One-tap **Exclude Russian Apps** preset auto-detects installed Yandex, Sber, T-Bank/Tinkoff, Alfa, VTB, Gosuslugi, Ozon, Wildberries, VK, Avito, and carrier apps.
  - Extensible per-app routing model (`BYPASS_DPI`, `DIRECT`, and reserved `EXTERNAL_SOCKS5` hook for future relay profiles).
- **Verified Russian Cellular Top 5 Strategies (`-X` IPv4-only enforced)**
  1. `step_split_dense` *(default)*: `-s1:8:1+s -r1+s` (Score 2785)
  2. `step_split_wide`: `-s5:8:2+sm -r1+s` (Score 2778)
  3. `oob1_tlsrec_end`: `-o1 -r-5+se` (Score 2709, fastest GGC 242 ms)
  4. `kernel_mss128_step`: `--tubr-mss 128 -s5:8:2+sm -r1+s` (Score 2703)
  5. `auto_chain`: 4-family orthogonal failover chain
- **Encrypted In-Tunnel Russian DNS & QUIC Guard**
  - Intercepts UDP:53 & virtual TCP:53 inside the tunnel: **DoH** (`94.140.14.14`, `8.8.8.8`, `208.67.222.222`, …) → **DoT `:853`** → **`TCP:53`** fallback, suppressing `AAAA`/`HTTPS` records to prevent IPv6/QUIC leaks.
- **Smart Auto-Adaptation & TUBR-Style UX**
  - Monitors underlying physical networks (`NET_CAPABILITY_NOT_VPN`), remembers winning strategies per Wi-Fi/carrier, and rescans Top 5 in an isolated `:probe` process without interrupting active VPN connections.
  - Material 3 Liquid Glass floating navigation capsule with animated accent scan-progress fill, 8 accent palettes, Android Quick Settings tile, 11 languages, and built-in GitHub Releases auto-updater.

## Building & Testing

```bash
# Run host libciadpi.so JNI + JVM unit tests
./scripts/run_host_tests.sh
```

Signed release APKs (`arm64-v8a` & `universal`) are built, emulator-verified, and published automatically via `.github/workflows/release.yml`.
