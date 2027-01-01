#!/usr/bin/env bash
set -euo pipefail

OUT_DIR="${1:?Usage: build_hev_tunnel.sh <out-dir>}"
HEV_TAG="2.21.0"
SRC_DIR="$OUT_DIR/src/hev-socks5-tunnel"

NDK_DIR="${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-}}"
if [ -z "$NDK_DIR" ] || [ ! -d "$NDK_DIR" ]; then
  ANDROID_SDK="${ANDROID_HOME:-/opt/android-sdk}"
  NDK_DIR="$(ls -d "$ANDROID_SDK"/ndk/* 2>/dev/null | sort -V | tail -n 1 || true)"
fi
if [ -z "$NDK_DIR" ] || [ ! -d "$NDK_DIR" ]; then
  echo "ERROR: Android NDK not found. Set ANDROID_NDK_HOME or install NDK under ANDROID_HOME/ndk/." >&2
  exit 1
fi

mkdir -p "$OUT_DIR/src"
if [ ! -d "$SRC_DIR/.git" ]; then
  echo "[nvpn-hev] Cloning heiher/hev-socks5-tunnel @ ${HEV_TAG} (with submodules)..."
  rm -rf "$SRC_DIR"
  git clone --depth 1 --branch "$HEV_TAG" --recursive https://github.com/heiher/hev-socks5-tunnel.git "$SRC_DIR"
else
  echo "[nvpn-hev] Resetting cached hev-socks5-tunnel @ ${HEV_TAG}..."
  git -C "$SRC_DIR" checkout -f -- .
fi

echo "[nvpn-hev] Patching hev-socks5-tunnel for NVPN JNI, in-tunnel DNS intercept, and QUIC drop..."
python3 - "$SRC_DIR" <<'PY'
import os, sys

src_dir = sys.argv[1]

# 1. Patch src/hev-jni.c: bind JNI to io/github/bananamanoficcialchild/nvpn/core/NativeTunForwarder
#    and expose TProxySetDnsPort(int port) so UDP:53 & virtual TCP:53 forward to local NvpnDnsProxy.
jni_path = os.path.join(src_dir, "src", "hev-jni.c")
with open(jni_path, "r", encoding="utf-8") as f:
    jni_src = f.read()

pkg_anchor = "#ifndef PKGNAME\n#define PKGNAME hev/htproxy\n#endif\n#ifndef CLSNAME\n#define CLSNAME TProxyService\n#endif"
assert pkg_anchor in jni_src, "Could not find PKGNAME/CLSNAME block in hev-jni.c"
jni_src = jni_src.replace(
    pkg_anchor,
    "#ifndef PKGNAME\n#define PKGNAME io/github/bananamanoficcialchild/nvpn/core\n#endif\n"
    "#ifndef CLSNAME\n#define CLSNAME NativeTunForwarder\n#endif\n"
    "extern void nvpn_set_dns_port (int port);\n"
    "extern void nvpn_set_drop_non_dns_udp (int drop);\n",
    1,
)

decl_anchor = "static jlongArray native_get_stats (JNIEnv *env, jobject thiz);"
assert decl_anchor in jni_src, "Could not find native_get_stats decl in hev-jni.c"
jni_src = jni_src.replace(
    decl_anchor,
    decl_anchor
    + "\nstatic void native_set_dns_port (JNIEnv *env, jobject thiz, jint port);"
    + "\nstatic void native_set_drop_non_dns_udp (JNIEnv *env, jobject thiz, jboolean drop);",
    1,
)

tbl_anchor = '{ "TProxyGetStats", "()[J", (void *)native_get_stats },'
assert tbl_anchor in jni_src, "Could not find TProxyGetStats entry in hev-jni.c"
jni_src = jni_src.replace(
    tbl_anchor,
    tbl_anchor
    + '\n    { "TProxySetDnsPort", "(I)V", (void *)native_set_dns_port },'
    + '\n    { "TProxySetDropNonDnsUdp", "(Z)V", (void *)native_set_drop_non_dns_udp },',
    1,
)

impl_anchor = "#endif /* ANDROID */"
assert jni_src.count(impl_anchor) == 1, "Could not find #endif /* ANDROID */ in hev-jni.c"
jni_src = jni_src.replace(
    impl_anchor,
    "static void\nnative_set_dns_port (JNIEnv *env, jobject thiz, jint port)\n{\n"
    "    (void)env;\n    (void)thiz;\n    nvpn_set_dns_port ((int)port);\n}\n\n"
    "static void\nnative_set_drop_non_dns_udp (JNIEnv *env, jobject thiz, jboolean drop)\n{\n"
    "    (void)env;\n    (void)thiz;\n    nvpn_set_drop_non_dns_udp (drop == JNI_TRUE ? 1 : 0);\n}\n\n"
    + impl_anchor,
    1,
)
with open(jni_path, "w", encoding="utf-8") as f:
    f.write(jni_src)

# 2. Patch src/hev-socks5-tunnel.c:
#    - Add atomic g_nvpn_dns_port + async non-blocking UDP:53 forwarder task to 127.0.0.1:g_nvpn_dns_port.
#    - Cleanly drop non-53 UDP (e.g. QUIC UDP:443) when g_nvpn_drop_non_dns_udp is 1 (ciadpi -U mode),
#      and relay full UDP to SOCKS5 when g_nvpn_drop_non_dns_udp is 0 (sing-box NekoRay mode).
#    - Wait for any in-flight DNS tasks before lwIP teardown on quit.
tun_path = os.path.join(src_dir, "src", "hev-socks5-tunnel.c")
with open(tun_path, "r", encoding="utf-8") as f:
    tun_src = f.read()

inc_anchor = "#include <stdatomic.h>"
assert inc_anchor in tun_src, "Could not find stdatomic include in hev-socks5-tunnel.c"
tun_src = tun_src.replace(
    inc_anchor,
    inc_anchor + "\n#include <sys/socket.h>\n#include <netinet/in.h>\n#include <arpa/inet.h>\n#include <unistd.h>",
    1,
)

glob_anchor = "static HevList session_set;"
assert glob_anchor in tun_src, "Could not find session_set in hev-socks5-tunnel.c"
dns_helpers = """static HevList session_set;
static atomic_int g_nvpn_dns_port;
static atomic_int g_nvpn_drop_non_dns_udp;
static atomic_int g_nvpn_dns_active;

void
nvpn_set_dns_port (int port)
{
    atomic_store_explicit (&g_nvpn_dns_port, port > 0 ? port : 0, memory_order_release);
}

int
nvpn_get_dns_port (void)
{
    return atomic_load_explicit (&g_nvpn_dns_port, memory_order_acquire);
}

void
nvpn_set_drop_non_dns_udp (int drop)
{
    atomic_store_explicit (&g_nvpn_drop_non_dns_udp, drop ? 1 : 0, memory_order_release);
}

typedef struct _NvpnDnsQuery
{
    struct udp_pcb *pcb;
    ip_addr_t local_ip;
    u16_t local_port;
    size_t len;
    uint8_t data[1500];
} NvpnDnsQuery;

static int
nvpn_dns_yielder (HevTaskYieldType type, void *data)
{
    unsigned int *timeout_ms = (unsigned int *)data;
    if (!READ_ONCE (run))
        return -1;
    if (type == HEV_TASK_WAITIO) {
        if (*timeout_ms == 0)
            return -1;
        *timeout_ms = hev_task_sleep (*timeout_ms);
        if (!READ_ONCE (run) || *timeout_ms == 0)
            return -1;
        return 0;
    }
    hev_task_yield (type);
    return READ_ONCE (run) ? 0 : -1;
}

static void
nvpn_dns_task_entry (void *arg)
{
    NvpnDnsQuery *q = (NvpnDnsQuery *)arg;
    int dns_port = nvpn_get_dns_port ();
    int fd = -1;
    uint8_t resp[1500];
    ssize_t rlen = -1;

    if (dns_port > 0 && READ_ONCE (run)) {
        fd = hev_task_io_socket_socket (AF_INET, SOCK_DGRAM, 0);
        if (fd >= 0) {
            struct sockaddr_in dst;
            memset (&dst, 0, sizeof (dst));
            dst.sin_family = AF_INET;
            dst.sin_addr.s_addr = htonl (INADDR_LOOPBACK);
            dst.sin_port = htons ((uint16_t)dns_port);

            hev_task_add_fd (hev_task_self (), fd, POLLIN | POLLOUT);
            unsigned int to = 4000;
            ssize_t slen = hev_task_io_socket_sendto (
                fd, q->data, q->len, 0, (const struct sockaddr *)&dst,
                sizeof (dst), nvpn_dns_yielder, &to);
            if (slen == (ssize_t)q->len) {
                to = 4000;
                rlen = hev_task_io_socket_recvfrom (
                    fd, resp, sizeof (resp), 0, NULL, NULL,
                    nvpn_dns_yielder, &to);
            }
            hev_task_del_fd (hev_task_self (), fd);
            close (fd);
        }
    }

    hev_task_mutex_lock (&mutex);
    if (READ_ONCE (run) && rlen > 0 && rlen <= (ssize_t)sizeof (resp)) {
        struct pbuf *b = pbuf_alloc (PBUF_TRANSPORT, (u16_t)rlen, PBUF_RAM);
        if (b) {
            memcpy (b->payload, resp, (size_t)rlen);
            udp_sendfrom (q->pcb, b, &q->local_ip, q->local_port);
            pbuf_free (b);
        }
    }
    udp_recv (q->pcb, NULL, NULL);
    udp_remove (q->pcb);
    hev_task_mutex_unlock (&mutex);

    hev_free (q);
    atomic_fetch_sub_explicit (&g_nvpn_dns_active, 1, memory_order_release);
}

static void
nvpn_dns_udp_recv_handler (void *arg, struct udp_pcb *pcb, struct pbuf *p,
                           const ip_addr_t *addr, u16_t port)
{
    (void)arg;
    (void)addr;
    (void)port;
    NvpnDnsQuery *q = NULL;
    HevTask *task = NULL;

    if (!p || !READ_ONCE (run) || p->tot_len == 0 || p->tot_len > 1500) {
        if (p)
            pbuf_free (p);
        udp_recv (pcb, NULL, NULL);
        udp_remove (pcb);
        return;
    }

    q = hev_malloc (sizeof (NvpnDnsQuery));
    if (!q) {
        pbuf_free (p);
        udp_recv (pcb, NULL, NULL);
        udp_remove (pcb);
        return;
    }
    q->pcb = pcb;
    q->local_ip = pcb->local_ip;
    q->local_port = pcb->local_port;
    q->len = pbuf_copy_partial (p, q->data, p->tot_len, 0);
    pbuf_free (p);

    /* Detach callback immediately so lwIP won't fire again on this one-shot DNS PCB. */
    udp_recv (pcb, NULL, NULL);

    task = hev_task_new (hev_config_get_misc_task_stack_size ());
    if (!task) {
        udp_remove (pcb);
        hev_free (q);
        return;
    }

    atomic_fetch_add_explicit (&g_nvpn_dns_active, 1, memory_order_acq_rel);
    hev_task_run (task, nvpn_dns_task_entry, q);
}
"""
tun_src = tun_src.replace(glob_anchor, dns_helpers, 1)

udp_anchor = "    dns = hev_mapped_dns_get ();\n    if (dns && addr->type == IPADDR_TYPE_V4) {"
assert tun_src.count(udp_anchor) == 1, "Could not find unique hev_mapped_dns_get in udp_recv_handler"
udp_intercept = (
    "    if (nvpn_get_dns_port () > 0 && port == 53) {\n"
    "        udp_recv (pcb, nvpn_dns_udp_recv_handler, NULL);\n"
    "        return;\n"
    "    }\n"
    "    if (atomic_load_explicit (&g_nvpn_drop_non_dns_udp, memory_order_acquire)) {\n"
    "        /* Drop non-DNS UDP (incl. QUIC UDP:443) when ciadpi runs with -U. */\n"
    "        udp_recv (pcb, udp_drop_handler, NULL);\n"
    "        return;\n"
    "    }\n\n"
    + udp_anchor
)
tun_src = tun_src.replace(udp_anchor, udp_intercept, 1)

join_anchor = "    hev_task_join (task_lwip_io);\n    hev_task_join (task_lwip_timer);"
assert tun_src.count(join_anchor) == 1, "Could not find task join anchor in event_task_entry"
join_wait = (
    join_anchor + "\n"
    "    for (int wait_i = 0; wait_i < 200 && atomic_load_explicit (&g_nvpn_dns_active, memory_order_acquire) > 0; wait_i++) {\n"
    "        hev_task_sleep (10);\n"
    "    }"
)
tun_src = tun_src.replace(join_anchor, join_wait, 1)

with open(tun_path, "w", encoding="utf-8") as f:
    f.write(tun_src)

# 3. Patch src/hev-socks5-session-tcp.c: redirect TCP connections to virtual DNS 10.111.222.2:53 -> 127.0.0.1:<dns_port>.
tcp_path = os.path.join(src_dir, "src", "hev-socks5-session-tcp.c")
with open(tcp_path, "r", encoding="utf-8") as f:
    tcp_src = f.read()

tcp_anchor = "    res = hev_socks5_addr_from_lwip (&addr, &pcb->local_ip, pcb->local_port);"
assert tcp_src.count(tcp_anchor) == 1, "Could not find hev_socks5_addr_from_lwip in hev-socks5-session-tcp.c"
tcp_redirect = (
    "    extern int nvpn_get_dns_port (void);\n"
    "    ip_addr_t target_ip = pcb->local_ip;\n"
    "    u16_t target_port = pcb->local_port;\n"
    "    int nvpn_dns_p = nvpn_get_dns_port ();\n"
    "    if (nvpn_dns_p > 0 && target_port == 53 && IP_IS_V4 (&target_ip)) {\n"
    "        /* 10.111.222.2 in network byte order */\n"
    "        ip_addr_t vdns;\n"
    "        IP_ADDR4 (&vdns, 10, 111, 222, 2);\n"
    "        if (ip_addr_cmp (&target_ip, &vdns)) {\n"
    "            IP_ADDR4 (&target_ip, 127, 0, 0, 1);\n"
    "            target_port = (u16_t)nvpn_dns_p;\n"
    "        }\n"
    "    }\n"
    "    res = hev_socks5_addr_from_lwip (&addr, &target_ip, target_port);"
)
tcp_src = tcp_src.replace(tcp_anchor, tcp_redirect, 1)
with open(tcp_path, "w", encoding="utf-8") as f:
    f.write(tcp_src)

# 4. Patch Application.mk: build all 4 Android ABIs with API 26.
app_mk = os.path.join(src_dir, "Application.mk")
with open(app_mk, "w", encoding="utf-8") as f:
    f.write(
        "APP_ABI := arm64-v8a armeabi-v7a x86 x86_64\n"
        "APP_PLATFORM := android-26\n"
        "APP_CFLAGS += -O3 -DNDEBUG\n"
        "APP_LDFLAGS += -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384\n"
    )
PY

echo "[nvpn-hev] Building libhev-socks5-tunnel.so via ndk-build..."
"$NDK_DIR/ndk-build" \
  NDK_PROJECT_PATH="$SRC_DIR" \
  APP_BUILD_SCRIPT="$SRC_DIR/Android.mk" \
  NDK_APPLICATION_MK="$SRC_DIR/Application.mk" \
  NDK_LIBS_OUT="$OUT_DIR/jniLibs" \
  NDK_OUT="$OUT_DIR/obj" \
  APP_MODULES="hev-socks5-tunnel" \
  -j"$(nproc)"

for ABI in arm64-v8a armeabi-v7a x86 x86_64; do
  SO="$OUT_DIR/jniLibs/$ABI/libhev-socks5-tunnel.so"
  if [ ! -f "$SO" ]; then
    echo "ERROR: Missing built library $SO" >&2
    exit 1
  fi
done
ls -lh "$OUT_DIR/jniLibs/"*/libhev-socks5-tunnel.so
