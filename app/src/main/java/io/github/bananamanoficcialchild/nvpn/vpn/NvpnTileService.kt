package io.github.bananamanoficcialchild.nvpn.vpn

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.ui.MainActivity

/**
 * Android Quick Settings Tile for one-tap NVPN toggle directly from the notification shade,
 * displaying the active Anti-DPI strategy or imported NekoRay/Mavix profile name as subtitle.
 */
class NvpnTileService : TileService() {
    companion object {
        fun requestListeningState(context: Context) {
            try {
                requestListeningState(context, ComponentName(context, NvpnTileService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        if (NvpnState.isDisconnecting()) return
        if (NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.stopVpn(this)
            syncTileState()
            return
        }

        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent == null) {
            NvpnVpnService.startVpn(this)
            syncTileState()
        } else {
            val launch = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra(MainActivity.EXTRA_AUTO_CONNECT, true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    10,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(launch)
            }
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val snap = NvpnState.state.value
        val active = snap.connectionState == NvpnState.ConnectionState.CONNECTED ||
            snap.connectionState == NvpnState.ConnectionState.CONNECTING ||
            snap.connectionState == NvpnState.ConnectionState.RELOADING
        val disconnecting = snap.connectionState == NvpnState.ConnectionState.DISCONNECTING
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val profile = NekoRepository.load(this).activeProfile()
            val activeLabel = if (profile.type == ProfileType.BUILTIN_ANTIDPI) {
                NvpnStrategies.byId(NvpnPrefs.getStrategyId(this)).shortName
            } else {
                profile.name
            }
            tile.subtitle = when {
                disconnecting -> getString(R.string.status_disconnecting)
                active -> activeLabel
                else -> getString(R.string.status_disconnected)
            }
        }
        tile.updateTile()
    }
}
