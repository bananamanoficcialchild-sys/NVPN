package io.github.bananamanoficcialchild.nvpn.vpn

import io.github.bananamanoficcialchild.nvpn.core.NativeTunForwarder
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.nekoray.ProxyProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide reactive state holder for NVPN connection status, active engine mode
 * (Built-in Anti-DPI, NekoRay sing-box VPN, or Hybrid Anti-DPI-Shielded sing-box),
 * active profile/strategy, background strategy-scan progress, traffic stats, and network label.
 */
object NvpnState {
    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        RELOADING,
        DISCONNECTING,
        ERROR
    }

    enum class EngineMode {
        BUILTIN_ANTIDPI,
        SINGBOX_VPN,
        HYBRID_SHIELDED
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
        val engineMode: EngineMode = EngineMode.BUILTIN_ANTIDPI,
        val activeProfileId: String = ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI,
        val activeProfileName: String = ProxyProfile.builtInAntiDpiProfile().name,
        val activeProfileType: ProfileType = ProfileType.BUILTIN_ANTIDPI,
        val activeStrategyId: String = NvpnStrategies.defaultStrategy().id,
        val activeCiadpiPort: Int = -1,
        val activeSingBoxPort: Int = -1,
        val activeClashApiPort: Int = -1,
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

    fun isDisconnecting(): Boolean = _state.value.connectionState == ConnectionState.DISCONNECTING
}
