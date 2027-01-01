# NVPN

**Zero-root Android Anti-DPI Tunnel + Full Multi-Protocol VPN Client** (`io.github.bananamanoficcialchild.nvpn`).

One polished Material 3 Liquid Glass app that handles **both**:
1. **Built-in Zero-Server Anti-Block (`libciadpi.so`)** — instant DPI bypass with no external VPN server needed, powered by the proven Russian cellular strategies from `bananamanoficcialchild-sys/TUBR`.
2. **Full Multi-Protocol VPN Client (`sing-box 1.14.13`)** — import **Mavix VPN**, Telegram bot subscriptions, V2Ray, Clash/Mihomo YAML, WireGuard `.conf`, QR codes, and deep links (`vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://`, `tuic://`, `wireguard://`, `anytls://`, `sub://`, `v2raytun://`, `happ://`, `hiddify://`, `nekobox://`, `clash://`) — plus optional **Hybrid Anti-DPI Shielding** to dial DPI-blocked VPN servers through `libciadpi.so`.

---

## Core Architecture (Zero Root, Android `VpnService`)

- **Dual-Engine Native Pipeline:**
  - **Built-in Anti-Block:** `libciadpi.so` (`hufrea/byedpi @ 306b65d4`) with post-connect `--tubr-mss` (`TCP_MAXSEG=128` → `1460`), `--tubr-wclamp`, non-root ICMP AutoTTL, JNI `VpnService.protect()`, and verified Russian `DoH → DoT :853 → TCP:53` DNS proxy (`NvpnDnsProxy`).
  - **Multi-Protocol VPN (`sing-box 1.14.13`):** Official `SagerNet/sing-box` Android binaries supporting VLESS (REALITY / XTLS-Vision / WS / gRPC / HTTPUpgrade), VMess, Trojan, Shadowsocks, Hysteria2, Hysteria1, TUIC, WireGuard (`endpoints`), AnyTLS, SOCKS5, HTTP, SSH, Multi-Hop Proxy Chains, and Custom JSON.
  - **Hybrid Anti-DPI Shield:** Optionally detours any imported TCP VPN server through local `libciadpi.so` (`127.0.0.1:<ciadpiPort>`) to defeat carrier DPI blocking of VPN endpoints.
  - **Native TUN Forwarder:** Patched `libhev-socks5-tunnel.so` (`2.21.0`) with dynamic `TProxySetDropNonDnsUdp` (cleanly drops QUIC `UDP:443` in Built-in Anti-DPI mode; relays full TCP+UDP in `sing-box` mode) and in-tunnel DNS interception.
- **Per-App Split Tunneling:** OS-level `addDisallowedApplication` (default Exclude mode) and `addAllowedApplication` (Include-only mode), plus a one-tap **"Exclude Russian Apps"** preset (Yandex, Sber, T-Bank, Alfa, VTB, Gosuslugi, Ozon, Wildberries, VK, Avito, etc.).
- **Routing, Diagnostics & UX:**
  - Domain/IP Routing presets (**Bypass RU & LAN**, **Global**, **Direct**), Ad-Block toggle, Custom Rules, TLS ClientHello Fragmentation, `h2mux`, Allow LAN proxy sharing, Live Clash API Connections, Core Logs, and JSON Backup/Restore.
  - Subscription traffic & expiry bars, QR code scanner & generator, batch TCP Ping & real URL Test, Sort by Latency, Select Fastest, Remove Duplicates, Clear Unreachable.
  - Floating Liquid Glass bottom navigation capsule with animated background scan fill, 8 accent themes + Material You, Quick Settings tile, auto-network adaptation (`:probe` process), 11 languages, and GitHub auto-updates.

---

## Verified Russian Cellular Top 5 Anti-DPI Strategies

Mandatory IPv4-only base prefix: `-i 127.0.0.1 -X -N -U -c 512 -u 1800 -T 2.5:65536 -W 1.5:1:65536`

1. **`step_split_dense` *(default)***: `-s1:8:1+s -r1+s` (Score 2785)
2. **`step_split_wide`**: `-s5:8:2+sm -r1+s` (Score 2778)
3. **`oob1_tlsrec_end`**: `-o1 -r-5+se` (Score 2709, fastest GGC 242 ms)
4. **`kernel_mss128_step`**: `--tubr-mss 128 -s5:8:2+sm -r1+s` (Score 2703, PQ-TLS ready)
5. **`auto_chain`**: `-s1:8:1+s -r1+s -At,r,s,c -Ls -o1 -r-5+se -At,r,s,c -Ls -r1+s -r1+sm -s0+s -s0+sm -s0+se -At,r,s,c -Ls -r-5+se -d1+s`

---

## Build & Verify

```bash
# Run host libciadpi.so JNI, sing-box 1.14 schema check & JVM unit tests
./scripts/run_host_tests.sh
```

Signed release APKs (`arm64-v8a` and `universal`, zero `.idsig` files) are built, emulator-verified across both engines, and published automatically via GitHub Actions.
