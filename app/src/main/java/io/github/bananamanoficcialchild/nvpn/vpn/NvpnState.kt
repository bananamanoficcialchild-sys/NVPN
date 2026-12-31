package io.github.bananamanoficcialchild.nvpn.vpn

import io.github.bananamanoficcialchild.nvpn.core.NativeTunForwarder
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide reactive state holder for NVPN connection status, active strategy,
 * background strategy-scan progress (driving the Liquid Glass bottom nav bar fill),
 * traffic stats, and current physical network label.
 */
object NvpnState {
    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        RELOADING,
        ERROR
    }

    data class ScanProgress(
        val active: Boolean = false,
        val index: Int = 0,
        val total: Int = 0,
        val label: String = "",
        val fraction: Float = 0f,
        val completedBanner: String? = null
    )

    data class Snapshot(
        val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
        val activeStrategyId: String = NvpnStrategies.defaultStrategy().id,
        val activeCiadpiPort: Int = -1,
        val activeDnsPort: Int = -1,
        val currentNetworkSig: String = "",
        val currentNetworkLabel: String = "",
        val stats: NativeTunForwarder.TrafficStats = NativeTunForwarder.TrafficStats(0, 0, 0, 0),
        val connectedSinceMs: Long = 0L,
        val lastError: String? = null,
        val scan: ScanProgress = ScanProgress()
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    fun update(transform: (Snapshot) -> Snapshot) {
        _state.update(transform)
    }

    fun isConnectedOrConnecting(): Boolean {
        val s = _state.value.connectionState
        return s == ConnectionState.CONNECTED ||
            s == ConnectionState.CONNECTING ||
            s == ConnectionState.RELOADING
    }
}
