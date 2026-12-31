package io.github.bananamanoficcialchild.nvpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs

/** Optionally reconnects NVPN on device boot when Start-on-Boot is enabled and VPN permission is granted. */
class NvpnBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }
        if (!NvpnPrefs.isStartOnBootEnabled(context)) return
        if (VpnService.prepare(context) == null) {
            NvpnVpnService.startVpn(context)
        }
    }
}
