package io.github.bananamanoficcialchild.nvpn.core

import android.content.Context
import android.content.SharedPreferences

/**
 * Persistent settings store for NVPN: active strategy, split-tunnel mode, per-app bypass/direct
 * lists, Russian preset state, per-network winning strategy cache, TUBR accent themes + dark mode,
 * auto-network adaptation, start-on-boot, and update preferences.
 */
object NvpnPrefs {
    private const val PREFS_NAME = "nvpn_prefs"
    private const val KEY_STRATEGY_ID = "strategy_id"
    private const val KEY_TUNNEL_MODE = "tunnel_mode"
    private const val KEY_DIRECT_APPS = "direct_apps"
    private const val KEY_INCLUDED_APPS = "included_apps"
    private const val KEY_APP_RULES_JSON = "app_rules_json"
    private const val KEY_LAST_NETWORK_SIG = "last_network_sig"
    private const val KEY_NET_STRATEGIES = "net_strategies_json"
    private const val KEY_AUTO_ADAPT = "auto_network_adapt"
    private const val KEY_START_ON_BOOT = "start_on_boot"
    private const val KEY_WAS_CONNECTED = "was_connected"
    private const val KEY_ACCENT_THEME = "accent_theme"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_DEV_UPDATES = "developer_updates"
    private const val KEY_SHOW_SYSTEM_APPS = "show_system_apps"
    private const val MAX_SAVED_NETWORKS = 20

    enum class AccentPreset(val key: String) {
        CRIMSON("crimson"),
        OCEAN("ocean"),
        EMERALD("emerald"),
        SUNSET("sunset"),
        PURPLE("purple"),
        ROSE("rose"),
        GOLD("gold"),
        WALLPAPER("wallpaper");

        companion object {
            fun fromKey(key: String?): AccentPreset =
                entries.firstOrNull { it.key == key } ?: OCEAN
        }
    }

    enum class DarkModePref(val key: String) {
        SYSTEM("system"),
        DARK("dark"),
        LIGHT("light");

        companion object {
            fun fromKey(key: String?): DarkModePref =
                entries.firstOrNull { it.key == key } ?: SYSTEM
        }
    }

    private fun prefs(context: Context): SharedPreferences {
        val app = context.applicationContext ?: context
        return app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getStrategyId(context: Context): String {
        val raw = prefs(context).getString(KEY_STRATEGY_ID, NvpnStrategies.defaultStrategy().id)
        return NvpnStrategies.byId(raw).id
    }

    fun setStrategyId(context: Context, strategyId: String) {
        val valid = NvpnStrategies.byId(strategyId).id
        prefs(context).edit().putString(KEY_STRATEGY_ID, valid).apply()
    }

    fun getTunnelMode(context: Context): AppRoutingPolicy.TunnelMode =
        AppRoutingPolicy.TunnelMode.fromKey(prefs(context).getString(KEY_TUNNEL_MODE, null))

    fun setTunnelMode(context: Context, mode: AppRoutingPolicy.TunnelMode) {
        prefs(context).edit().putString(KEY_TUNNEL_MODE, mode.key).apply()
    }

    fun getDirectApps(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DIRECT_APPS, emptySet())?.toSet() ?: emptySet()

    fun setDirectApps(context: Context, packages: Set<String>) {
        prefs(context).edit().putStringSet(KEY_DIRECT_APPS, LinkedHashSet(packages)).apply()
        syncRulesSnapshot(context)
    }

    fun getIncludedApps(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_INCLUDED_APPS, emptySet())?.toSet() ?: emptySet()

    fun setIncludedApps(context: Context, packages: Set<String>) {
        prefs(context).edit().putStringSet(KEY_INCLUDED_APPS, LinkedHashSet(packages)).apply()
        syncRulesSnapshot(context)
    }

    fun getAppRules(context: Context): Map<String, AppRoutingPolicy.AppRouteRule> =
        AppRoutingPolicy.deserializeRules(prefs(context).getString(KEY_APP_RULES_JSON, null))

    private fun syncRulesSnapshot(context: Context) {
        val rules = linkedMapOf<String, AppRoutingPolicy.AppRouteRule>()
        for (pkg in getDirectApps(context)) {
            rules[pkg] = AppRoutingPolicy.AppRouteRule(pkg, AppRoutingPolicy.AppRouteMode.DIRECT)
        }
        for (pkg in getIncludedApps(context)) {
            if (pkg !in rules) {
                rules[pkg] = AppRoutingPolicy.AppRouteRule(pkg, AppRoutingPolicy.AppRouteMode.BYPASS_DPI)
            }
        }
        prefs(context).edit().putString(KEY_APP_RULES_JSON, AppRoutingPolicy.serializeRules(rules)).apply()
    }

    fun getLastNetworkSig(context: Context): String =
        prefs(context).getString(KEY_LAST_NETWORK_SIG, "") ?: ""

    fun setLastNetworkSig(context: Context, sig: String) {
        prefs(context).edit().putString(KEY_LAST_NETWORK_SIG, sig).apply()
    }

    fun getSavedStrategyForNetwork(context: Context, sig: String): String? {
        val rawMap = prefs(context).getString(KEY_NET_STRATEGIES, "{}")
        val id = NetworkSignaturePolicy.lookupNetworkStrategy(rawMap, sig) ?: return null
        return NvpnStrategies.byId(id).id
    }

    fun saveStrategyForNetwork(context: Context, sig: String, strategyId: String) {
        if (sig.isBlank()) return
        val valid = NvpnStrategies.byId(strategyId).id
        val p = prefs(context)
        val updated = NetworkSignaturePolicy.updateNetworkStrategyMap(
            p.getString(KEY_NET_STRATEGIES, "{}"),
            sig,
            valid,
            MAX_SAVED_NETWORKS
        )
        p.edit()
            .putString(KEY_LAST_NETWORK_SIG, sig)
            .putString(KEY_NET_STRATEGIES, updated)
            .apply()
    }

    fun isAutoAdaptEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_ADAPT, true)

    fun setAutoAdaptEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_ADAPT, enabled).apply()
    }

    fun isStartOnBootEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_START_ON_BOOT, false)

    fun setStartOnBootEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_START_ON_BOOT, enabled).apply()
    }

    fun wasConnected(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WAS_CONNECTED, false)

    fun setWasConnected(context: Context, connected: Boolean) {
        prefs(context).edit().putBoolean(KEY_WAS_CONNECTED, connected).apply()
    }

    fun getAccentPreset(context: Context): AccentPreset =
        AccentPreset.fromKey(prefs(context).getString(KEY_ACCENT_THEME, null))

    fun setAccentPreset(context: Context, preset: AccentPreset) {
        prefs(context).edit().putString(KEY_ACCENT_THEME, preset.key).apply()
    }

    fun getDarkMode(context: Context): DarkModePref =
        DarkModePref.fromKey(prefs(context).getString(KEY_DARK_MODE, null))

    fun setDarkMode(context: Context, mode: DarkModePref) {
        prefs(context).edit().putString(KEY_DARK_MODE, mode.key).apply()
    }

    fun isDeveloperUpdatesEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DEV_UPDATES, false)

    fun setDeveloperUpdatesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DEV_UPDATES, enabled).apply()
    }

    fun isShowSystemApps(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_SYSTEM_APPS, false)

    fun setShowSystemApps(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_SYSTEM_APPS, show).apply()
    }
}
