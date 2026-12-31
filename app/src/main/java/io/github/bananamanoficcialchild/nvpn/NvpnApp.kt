package io.github.bananamanoficcialchild.nvpn

import android.app.Application
import io.github.bananamanoficcialchild.nvpn.core.NetworkSignaturePolicy
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import io.github.bananamanoficcialchild.nvpn.vpn.PhysicalNetworkMonitor

class NvpnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Only register network monitoring in the main process (not in isolated :probe process).
        val procName = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            packageName
        }
        if (procName == packageName) {
            val savedStrategy = NvpnPrefs.getStrategyId(this)
            val sig = PhysicalNetworkMonitor.captureCurrentSignature(this)
            NvpnState.update {
                it.copy(
                    activeStrategyId = savedStrategy,
                    currentNetworkSig = sig,
                    currentNetworkLabel = NetworkSignaturePolicy.formatDisplayLabel(sig)
                )
            }
            PhysicalNetworkMonitor.register(this)
        }
    }
}
