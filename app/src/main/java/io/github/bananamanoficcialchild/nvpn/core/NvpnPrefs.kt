package io.github.bananamanoficcialchild.nvpn.core

import android.content.Context
import android.content.SharedPreferences

/**
 * Persistent settings store for NVPN: active strategy, split-tunnel mode, per-app bypass/direct
 * lists, Russian preset state, per-network winning strategy cache, all 9 NewTUBE themes + dark mode,
 * full NewTUBE appearance & motion preferences (glassiness, calm frosted look, animation style &
 * strength, Huygens ripples, launch intro, performance tier, UI scale), auto-network adaptation,
 * start-on-boot, and update preferences.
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
    private const val KEY_GLASSINESS = "nt_glassiness"
    private const val KEY_CALM_FROSTED = "nt_calm_frosted"
    private const val KEY_ANIM_STYLE = "nt_anim_style"
    private const val KEY_ANIM_STRENGTH = "nt_anim_strength"
    private const val KEY_RIPPLES_ENABLED = "nt_ripples_enabled"
    private const val KEY_INTRO_ENABLED = "nt_intro_enabled"
    private const val KEY_PERF_TIER = "nt_perf_tier"
    private const val KEY_UI_SCALE = "nt_ui_scale"
    private const val MAX_SAVED_NETWORKS = 20

    enum class AccentPreset(val key: String, val displayName: String) {
        CRIMSON("crimson", "NewTUBE"),
        GOLD("gold", "Gold"),
        PURPLE("purple", "Purple"),
        OCEAN("ocean", "Ocean"),
        EMERALD("emerald", "Emerald"),
        ROSE("rose", "Rose"),
        SUNSET("sunset", "Sunset"),
        WALLPAPER("wallpaper", "Material You"),
        GOOGLE("google", "Google");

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

    /** Exact 5 NewTUBE animation curves from motion.js. */
    enum class AnimationStyle(val key: String, val label: String, val baseDurationMs: Int) {
        LIQUID("liquid", "Liquid Glass", 320),
        SILKY("silky", "Silky", 390),
        SNAPPY("snappy", "Snappy", 190),
        PLAYFUL("playful", "Playful", 360),
        MINIMAL("minimal", "Minimal", 120);

        companion object {
            fun fromKey(key: String?): AnimationStyle =
                entries.firstOrNull { it.key == key } ?: LIQUID
        }
    }

    enum class PerformanceTier(val key: String, val label: String) {
        AUTO("auto", "Auto"),
        ULTRA("ultra", "Ultra"),
        HIGH("high", "High"),
        BALANCED("balanced", "Balanced"),
        LITE("lite", "Lite");

        companion object {
            fun fromKey(key: String?): PerformanceTier =
                entries.firstOrNull { it.key == key } ?: AUTO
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

    fun getGlassiness(context: Context): Float =
        prefs(context).getFloat(KEY_GLASSINESS, 0.78f).coerceIn(0f, 1f)

    fun setGlassiness(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_GLASSINESS, value.coerceIn(0f, 1f)).apply()
    }

    fun isCalmFrostedLook(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CALM_FROSTED, false)

    fun setCalmFrostedLook(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CALM_FROSTED, enabled).apply()
    }

    fun getAnimationStyle(context: Context): AnimationStyle =
        AnimationStyle.fromKey(prefs(context).getString(KEY_ANIM_STYLE, null))

    fun setAnimationStyle(context: Context, style: AnimationStyle) {
        prefs(context).edit().putString(KEY_ANIM_STYLE, style.key).apply()
    }

    fun getAnimationStrength(context: Context): Float =
        prefs(context).getFloat(KEY_ANIM_STRENGTH, 1.0f).coerceIn(0f, 1.5f)

    fun setAnimationStrength(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_ANIM_STRENGTH, value.coerceIn(0f, 1.5f)).apply()
    }

    fun isRipplesEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RIPPLES_ENABLED, true)

    fun setRipplesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RIPPLES_ENABLED, enabled).apply()
    }

    fun isIntroEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INTRO_ENABLED, true)

    fun setIntroEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_INTRO_ENABLED, enabled).apply()
    }

    fun getPerformanceTier(context: Context): PerformanceTier =
        PerformanceTier.fromKey(prefs(context).getString(KEY_PERF_TIER, null))

    fun setPerformanceTier(context: Context, tier: PerformanceTier) {
        prefs(context).edit().putString(KEY_PERF_TIER, tier.key).apply()
    }

    fun getUiScale(context: Context): Float =
        prefs(context).getFloat(KEY_UI_SCALE, 1.0f).coerceIn(0.85f, 1.15f)

    fun setUiScale(context: Context, scale: Float) {
        prefs(context).edit().putFloat(KEY_UI_SCALE, scale.coerceIn(0.85f, 1.15f)).apply()
    }
}
