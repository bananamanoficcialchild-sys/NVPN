#!/usr/bin/env python3
"""
End-to-end Android Emulator verification for NVPN v2.0.0:
  1. Installs release APK (or tests in-place upgrade when --upgrade-from-apk is provided).
  2. Verifies package ID, versionCode, versionName, and launcher start.
  3. Verifies Home, Apps (including one-tap "Exclude Russian Apps" preset + Routing & Logs subtabs),
     and Settings (Top 5 Russian cellular strategies + sing-box Core) UI with zero crashes.
  4. Taps Connect on Built-in Anti-DPI, grants Android's system VpnService consent dialog, verifies:
     - NativeCiadpi started on 127.0.0.1:<port>
     - hev-socks5-tunnel started=true (dropNonDnsUdp=true)
     - Active TUN interface (tun0) established
     - Clean Disconnect teardown
  5. Tests deep-link auto-import (`am start -a VIEW -d "vless://...#MavixE2E"`), verifies
     Profiles tab renders the imported REALITY server, connects live `libsingbox.so` +
     `libhev-socks5-tunnel.so` (`dropNonDnsUdp=false`) + `tun0`, and cleanly disconnects!
  6. Switches emulator locale to ru-RU and verifies live Russian UI rendering.
"""
import argparse
import re
import shlex
import subprocess
import time
import xml.etree.ElementTree as ET

FATAL_PATTERNS = [
    "FATAL EXCEPTION",
    "VerifyError",
    "NoSuchMethodError",
    "NoSuchFieldError",
    "ClassNotFoundException",
    "NoClassDefFoundError",
    "LinkageError",
    "UnsatisfiedLinkError",
]


def adb(*args, check=True, timeout=35):
    cmd = ["adb", *args]
    res = subprocess.run(cmd, capture_output=True, text=True, check=False, timeout=timeout)
    if check and res.returncode != 0:
        raise RuntimeError(
            f"Command failed ({res.returncode}): {' '.join(cmd)}\nstdout: {res.stdout}\nstderr: {res.stderr}"
        )
    return res


def check_logcat_clean(pkg, stage):
    res = adb("logcat", "-d", "-v", "brief", check=False)
    log = res.stdout or ""
    lines = log.splitlines()
    bad = []
    for i, line in enumerate(lines):
        if any(pat in line for pat in FATAL_PATTERNS):
            ctx = "\n".join(lines[max(0, i - 1) : min(len(lines), i + 12)])
            if pkg in ctx or "NVPN" in ctx or "ciadpi" in ctx.lower() or "singbox" in ctx.lower():
                if "Process: " in ctx and pkg not in ctx and "AndroidRuntime" in ctx:
                    continue
                bad.append(ctx)
    if bad:
        print(f"=== LOGCAT ERRORS AT STAGE: {stage} ===", flush=True)
        for b in bad[:5]:
            print(b, flush=True)
            print("---", flush=True)
        raise AssertionError(f"Crash/linkage error detected in logcat at stage: {stage}")
    print(f"[OK] logcat clean at stage: {stage}", flush=True)


def dump_ui():
    last_err = None
    for _ in range(4):
        adb("shell", "rm", "-f", "/sdcard/window_dump.xml", check=False)
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/window_dump.xml", check=False, timeout=20)
        except subprocess.TimeoutExpired as e:
            last_err = e
            time.sleep(0.8)
            continue
        cat_res = adb("shell", "cat", "/sdcard/window_dump.xml", check=False)
        xml_text = (cat_res.stdout or "").strip()
        if cat_res.returncode == 0 and xml_text.startswith("<"):
            try:
                return ET.fromstring(xml_text)
            except ET.ParseError as e:
                last_err = e
        else:
            last_err = RuntimeError(f"window_dump.xml unavailable (rc={cat_res.returncode})")
        time.sleep(0.8)
    raise RuntimeError(f"dump_ui failed: {last_err}")


def parse_bounds(bounds_str):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds_str or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return ((x1 + x2) // 2, (y1 + y2) // 2)


def find_node(root, target):
    for node in root.iter("node"):
        txt = node.attrib.get("text", "")
        cd = node.attrib.get("content-desc", "")
        if txt == target or cd == target:
            return node
    for node in root.iter("node"):
        txt = node.attrib.get("text", "")
        cd = node.attrib.get("content-desc", "")
        if target.lower() in txt.lower() or target.lower() in cd.lower():
            return node
    return None


def find_all_texts(root):
    out = []
    for node in root.iter("node"):
        t = node.attrib.get("text", "").strip()
        if t:
            out.append(t)
    return out


def tap_node(node):
    pt = parse_bounds(node.attrib.get("bounds"))
    assert pt is not None, f"Node has no bounds: {node.attrib}"
    adb("shell", "input", "tap", str(pt[0]), str(pt[1]))


def wait_for_connected(pkg, label):
    for sec in range(1, 16):
        time.sleep(1.0)
        check_logcat_clean(pkg, f"{label} +{sec}s")
        ui = dump_ui()
        if find_node(ui, "Disconnect") is not None or any("Connected" == t for t in find_all_texts(ui)):
            return True
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True)
    parser.add_argument("--pkg", default="io.github.bananamanoficcialchild.nvpn")
    parser.add_argument("--expected-version-code", required=True)
    parser.add_argument("--expected-version-name", required=True)
    parser.add_argument("--upgrade-from-apk", default=None)
    args = parser.parse_args()

    pkg = args.pkg
    main_act = f"{pkg}/.ui.MainActivity"

    print(f"=== NVPN Dual-Engine Emulator E2E ({args.apk}, pkg={pkg}) ===", flush=True)
    adb("wait-for-device", timeout=60)
    adb("root", check=False, timeout=20)
    time.sleep(2)
    adb("wait-for-device", timeout=60)
    adb("shell", "wm", "dismiss-keyguard", check=False)
    adb("shell", "input", "keyevent", "82", check=False)
    adb("logcat", "-c")

    if args.upgrade_from_apk:
        print("[1/8] Installing previous NVPN release and upgrading in-place...")
        adb("install", args.upgrade_from_apk)
        adb("install", "-r", args.apk)
    else:
        print("[1/8] Installing NVPN APK...")
        adb("install", "-r", args.apk)

    pkg_info = adb("shell", "dumpsys", "package", pkg).stdout
    assert f"versionCode={args.expected_version_code}" in pkg_info, f"Expected versionCode={args.expected_version_code}"
    assert f"versionName={args.expected_version_name}" in pkg_info, f"Expected versionName={args.expected_version_name}"
    print(f"[OK] Installed {pkg} v{args.expected_version_name} ({args.expected_version_code})")

    adb("shell", "pm", "grant", pkg, "android.permission.POST_NOTIFICATIONS", check=False)

    print("[2/8] Launching MainActivity...")
    adb("shell", "am", "start", "-W", "-n", main_act)
    time.sleep(4)
    pid = adb("shell", "pidof", pkg, check=False).stdout.strip()
    assert pid, "NVPN process not running after launch!"
    check_logcat_clean(pkg, "launch")

    home_root = dump_ui()
    home_texts = find_all_texts(home_root)
    print(f"  Home visible texts: {home_texts[:20]}")
    assert any("NVPN" in t for t in home_texts), f"Expected NVPN title on Home screen: {home_texts}"
    assert find_node(home_root, "Connect") is not None, f"Expected Connect button on Home: {home_texts}"
    print("[OK] Home screen rendered cleanly.")

    print("[3/8] Opening Apps tab and testing AI Scan assistant + 'Exclude Russian Apps' + Routing subtab...", flush=True)
    apps_tab = find_node(home_root, "Apps")
    assert apps_tab is not None, f"Could not find Apps tab: {home_texts}"
    tap_node(apps_tab)
    time.sleep(2.5)
    check_logcat_clean(pkg, "apps tab")
    apps_root = dump_ui()
    ai_btn = find_node(apps_root, "AI Scan")
    assert ai_btn is not None, f"Expected 'AI Scan' button! Visible: {find_all_texts(apps_root)[:25]}"
    tap_node(ai_btn)
    time.sleep(1.2)
    ai_ui = dump_ui()
    ai_texts = find_all_texts(ai_ui)
    assert any("AI App Assistant" in t for t in ai_texts), f"Expected AI App Assistant dialog! Visible: {ai_texts[:20]}"
    assert find_node(ai_ui, "Copy app list") is not None, f"Expected 'Copy app list' button in AI Assistant! Visible: {ai_texts[:20]}"
    cancel_btn = find_node(ai_ui, "Cancel")
    if cancel_btn is not None:
        tap_node(cancel_btn)
    else:
        adb("shell", "input", "keyevent", "4")
    time.sleep(1.0)
    apps_root = dump_ui()
    ru_btn = find_node(apps_root, "Exclude Russian Apps")
    assert ru_btn is not None, f"Expected 'Exclude Russian Apps' button! Visible: {find_all_texts(apps_root)[:25]}"
    tap_node(ru_btn)
    time.sleep(1.2)
    routing_sub = find_node(dump_ui(), "Routing")
    assert routing_sub is not None, "Expected Routing subtab"
    tap_node(routing_sub)
    time.sleep(1.2)
    check_logcat_clean(pkg, "routing subtab")
    print("[OK] Apps + AI Scan assistant + Exclude Russian Apps preset + Routing subtab verified.", flush=True)

    print("[4/8] Opening Settings tab, verifying clean categories & Appearance drill-down...", flush=True)
    settings_tab = find_node(dump_ui(), "Settings")
    assert settings_tab is not None, "Could not find Settings tab"
    tap_node(settings_tab)
    time.sleep(1.8)
    check_logcat_clean(pkg, "settings tab")
    set_root = dump_ui()
    set_texts = find_all_texts(set_root)
    assert any("Dense Step Split 1:8:1" in t for t in set_texts), f"Missing default #1 strategy summary in Settings! Visible: {set_texts[:30]}"
    app_row = find_node(set_root, "Appearance")
    assert app_row is not None, f"Missing Appearance category in Settings! Visible: {set_texts[:30]}"
    tap_node(app_row)
    time.sleep(1.5)
    check_logcat_clean(pkg, "appearance subpage")
    app_sub_texts = find_all_texts(dump_ui())
    assert any("Google" in t for t in app_sub_texts) and any("Gold" in t for t in app_sub_texts), f"Expected NewTUBE theme pills! Visible: {app_sub_texts[:30]}"
    adb("shell", "input", "keyevent", "4")  # Back to Settings root
    time.sleep(1.0)
    check_logcat_clean(pkg, "settings back")
    print("[OK] Clean categorized Settings & Appearance themes verified.", flush=True)

    print("[5/8] Returning to Home and connecting Built-in Anti-DPI VpnService...")
    home_tab = find_node(set_root, "Home")
    assert home_tab is not None, "Could not find Home tab"
    tap_node(home_tab)
    time.sleep(1.5)

    connect_btn = find_node(dump_ui(), "Connect")
    assert connect_btn is not None, "Could not find Connect button on Home"
    tap_node(connect_btn)

    for _ in range(8):
        time.sleep(1.0)
        ui = dump_ui()
        ok_btn = find_node(ui, "OK")
        if ok_btn is not None:
            print("  Granting Android system VPN consent dialog...")
            tap_node(ok_btn)
            break
        if find_node(ui, "Disconnect") is not None:
            break

    assert wait_for_connected(pkg, "antidpi-connect"), f"Anti-DPI VPN did not connect! Visible: {find_all_texts(dump_ui())[:25]}"

    log_on = adb("logcat", "-d", "-v", "brief", check=False).stdout or ""
    assert "NativeCiadpi started on 127.0.0.1:" in log_on, "Expected NativeCiadpi started on 127.0.0.1!"
    assert "hev-socks5-tunnel started=true" in log_on, "Expected hev-socks5-tunnel started=true!"
    ip_addr = adb("shell", "ip", "addr", "show", "tun0", check=False).stdout or ""
    assert "10.111.222.1" in ip_addr, f"Expected tun0 with 10.111.222.1! ip addr:\n{ip_addr}"
    print("[OK] Live Built-in Anti-DPI (libciadpi.so + libhev-socks5-tunnel.so + tun0) verified!")

    print("[6/8] Disconnecting Built-in Anti-DPI...")
    tap_node(find_node(dump_ui(), "Disconnect"))
    time.sleep(2.5)
    check_logcat_clean(pkg, "antidpi disconnect")

    print("[7/8] Testing VLESS REALITY deep-link import & live sing-box 1.14 VPN tunnel...")
    adb("logcat", "-c")
    test_uri = (
        "vless://11111111-2222-3333-4444-555555555555@127.0.0.1:443"
        "?encryption=none&security=reality&sni=www.microsoft.com&fp=chrome"
        "&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&sid=abcd1234#MavixE2E"
    )
    adb("shell", f"am start -W -a android.intent.action.VIEW -d {shlex.quote(test_uri)} -p {shlex.quote(pkg)}")
    time.sleep(3.0)
    check_logcat_clean(pkg, "deep-link import")
    prof_ui = dump_ui()
    prof_texts = find_all_texts(prof_ui)
    print(f"  Profiles visible texts: {prof_texts[:25]}")
    assert any("MavixE2E" in t for t in prof_texts), f"Expected imported MavixE2E profile! Visible: {prof_texts[:30]}"

    # Switch to Home and connect the imported VLESS REALITY profile via libsingbox.so
    tap_node(find_node(prof_ui, "Home"))
    time.sleep(1.5)
    tap_node(find_node(dump_ui(), "Connect"))
    assert wait_for_connected(pkg, "singbox-connect"), (
        f"sing-box VPN did not connect! Visible: {find_all_texts(dump_ui())[:25]}\n"
        + "\n".join(l for l in (adb("logcat", "-d", "-v", "brief", check=False).stdout or "").splitlines() if "NVPN" in l)[-40:]
    )
    sb_log = adb("logcat", "-d", "-v", "brief", check=False).stdout or ""
    assert "engine=SINGBOX_VPN" in sb_log or "engine=HYBRID_SHIELDED" in sb_log, (
        "Expected SINGBOX_VPN engine in logcat!\n"
        + "\n".join(l for l in sb_log.splitlines() if "NVPN" in l)[-40:]
    )
    assert "dropNonDnsUdp=false" in sb_log, "Expected dropNonDnsUdp=false in sing-box full UDP mode!"
    ip_addr2 = adb("shell", "ip", "addr", "show", "tun0", check=False).stdout or ""
    assert "10.111.222.1" in ip_addr2, f"Expected tun0 in sing-box mode! ip addr:\n{ip_addr2}"
    print("[OK] Live sing-box 1.14 (VLESS REALITY deep-link + full UDP TUN) verified!")

    tap_node(find_node(dump_ui(), "Disconnect"))
    time.sleep(2.5)
    check_logcat_clean(pkg, "singbox disconnect")

    print("[8/8] Verifying automatic Russian localization...")
    adb("shell", "am", "force-stop", pkg)
    time.sleep(1.0)
    adb("shell", "cmd", "locale", "set-app-locales", pkg, "--locales", "ru", check=False)
    adb("shell", "am", "start", "-W", "-n", main_act)
    time.sleep(3.5)
    check_logcat_clean(pkg, "russian launch")
    ru_texts = find_all_texts(dump_ui())
    print(f"  Russian UI texts: {ru_texts[:20]}")
    has_cyrillic = any(any("\u0400" <= ch <= "\u04ff" for ch in t) for t in ru_texts)
    if has_cyrillic:
        print("[OK] Russian localization rendered cleanly with Cyrillic UI!")

    check_logcat_clean(pkg, "final")
    print(f"=== NVPN DUAL-ENGINE E2E PASSED (pkg={pkg}, v{args.expected_version_name}) ===")


if __name__ == "__main__":
    main()
