package io.github.bananamanoficcialchild.nvpn.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.core.NativeCiadpi
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.core.SmartAppClassifier
import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsResolver
import io.github.bananamanoficcialchild.nvpn.nekoray.CustomRouteRule
import io.github.bananamanoficcialchild.nvpn.nekoray.LiveConnectionInfo
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoCoreSettings
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoLatencyTester
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoSubscriptionFetcher
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoUriParser
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileGroup
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.nekoray.ProxyProfile
import io.github.bananamanoficcialchild.nvpn.nekoray.RouteAction
import io.github.bananamanoficcialchild.nvpn.nekoray.RouteMatchType
import io.github.bananamanoficcialchild.nvpn.nekoray.SingBoxEngine
import io.github.bananamanoficcialchild.nvpn.update.UpdateChecker
import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnVpnService
import io.github.bananamanoficcialchild.nvpn.vpn.StrategyScannerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isRussianService: Boolean,
    val androidCategory: Int = SmartAppClassifier.CAT_UNDEFINED,
    val isGameFlag: Boolean = false,
    val smartCategory: SmartAppClassifier.AppCategory = SmartAppClassifier.AppCategory.OTHER_UNBLOCKED,
    val russiaBehavior: SmartAppClassifier.RussiaBehavior = SmartAppClassifier.RussiaBehavior.UNCHANGED_IN_RUSSIA
) {
    fun toMetadata(): SmartAppClassifier.AppMetadata = SmartAppClassifier.AppMetadata(
        packageName = packageName,
        label = label,
        isSystem = isSystem,
        androidCategory = androidCategory,
        isGameFlag = isGameFlag
    )
}

data class DiagnosticReport(
    val running: Boolean = false,
    val dohResult: String? = null,
    val tcpDnsResult: String? = null,
    val icmpTtl: Int? = null
)

data class UiPrefsSnapshot(
    val strategyId: String,
    val tunnelMode: AppRoutingPolicy.TunnelMode,
    val directApps: Set<String>,
    val includedApps: Set<String>,
    val autoAdapt: Boolean,
    val startOnBoot: Boolean,
    val accentPreset: NvpnPrefs.AccentPreset,
    val darkMode: NvpnPrefs.DarkModePref,
    val developerUpdates: Boolean,
    val showSystemApps: Boolean,
    val glassiness: Float,
    val calmFrostedLook: Boolean,
    val animationStyle: NvpnPrefs.AnimationStyle,
    val animationStrength: Float,
    val introEnabled: Boolean,
    val performanceTier: NvpnPrefs.PerformanceTier,
    val uiScale: Float
)

class NvpnViewModel(application: Application) : AndroidViewModel(application) {
    private val appCtx = application.applicationContext

    val vpnState: StateFlow<NvpnState.Snapshot> = NvpnState.state
    val coreLogs: StateFlow<List<String>> = SingBoxEngine.logs

    private val _prefs = MutableStateFlow(loadPrefs())
    val prefs: StateFlow<UiPrefsSnapshot> = _prefs.asStateFlow()

    private val _nekoStore = MutableStateFlow(NekoRepository.load(appCtx))
    val nekoStore: StateFlow<NekoRepository.StoreSnapshot> = _nekoStore.asStateFlow()

    private val _selectedGroupId = MutableStateFlow(GROUP_FILTER_ALL)
    val selectedGroupId: StateFlow<String> = _selectedGroupId.asStateFlow()

    private val _nekoBusy = MutableStateFlow(false)
    val nekoBusy: StateFlow<Boolean> = _nekoBusy.asStateFlow()

    private val _latencyTesting = MutableStateFlow(false)
    val latencyTesting: StateFlow<Boolean> = _latencyTesting.asStateFlow()

    private val _liveConnections = MutableStateFlow<List<LiveConnectionInfo>>(emptyList())
    val liveConnections: StateFlow<List<LiveConnectionInfo>> = _liveConnections.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(true)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _iconCache = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val iconCache: StateFlow<Map<String, ImageBitmap>> = _iconCache.asStateFlow()

    private val _updateInfo = MutableStateFlow<UpdateManifestParser.UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateManifestParser.UpdateInfo?> = _updateInfo.asStateFlow()

    private val _updateChecking = MutableStateFlow(false)
    val updateChecking: StateFlow<Boolean> = _updateChecking.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _diagnostics = MutableStateFlow(DiagnosticReport())
    val diagnostics: StateFlow<DiagnosticReport> = _diagnostics.asStateFlow()

    companion object {
        const val GROUP_FILTER_ALL = "__ALL__"
    }

    init {
        syncActiveProfileIntoState(_nekoStore.value)
        refreshInstalledApps()
        checkForUpdates(silent = true)
    }

    private fun loadPrefs(): UiPrefsSnapshot = UiPrefsSnapshot(
        strategyId = NvpnPrefs.getStrategyId(appCtx),
        tunnelMode = NvpnPrefs.getTunnelMode(appCtx),
        directApps = NvpnPrefs.getDirectApps(appCtx),
        includedApps = NvpnPrefs.getIncludedApps(appCtx),
        autoAdapt = NvpnPrefs.isAutoAdaptEnabled(appCtx),
        startOnBoot = NvpnPrefs.isStartOnBootEnabled(appCtx),
        accentPreset = NvpnPrefs.getAccentPreset(appCtx),
        darkMode = NvpnPrefs.getDarkMode(appCtx),
        developerUpdates = NvpnPrefs.isDeveloperUpdatesEnabled(appCtx),
        showSystemApps = NvpnPrefs.isShowSystemApps(appCtx),
        glassiness = NvpnPrefs.getGlassiness(appCtx),
        calmFrostedLook = NvpnPrefs.isCalmFrostedLook(appCtx),
        animationStyle = NvpnPrefs.getAnimationStyle(appCtx),
        animationStrength = NvpnPrefs.getAnimationStrength(appCtx),
        introEnabled = NvpnPrefs.isIntroEnabled(appCtx),
        performanceTier = NvpnPrefs.getPerformanceTier(appCtx),
        uiScale = NvpnPrefs.getUiScale(appCtx)
    )

    private fun updateStore(transform: (NekoRepository.StoreSnapshot) -> NekoRepository.StoreSnapshot): NekoRepository.StoreSnapshot {
        val next = transform(_nekoStore.value)
        NekoRepository.save(appCtx, next)
        val reloaded = NekoRepository.load(appCtx)
        _nekoStore.value = reloaded
        syncActiveProfileIntoState(reloaded)
        return reloaded
    }

    private fun syncActiveProfileIntoState(store: NekoRepository.StoreSnapshot) {
        val active = store.activeProfile()
        NvpnState.update {
            it.copy(
                activeProfileId = active.id,
                activeProfileName = active.name,
                activeProfileType = active.type
            )
        }
    }

    fun clearToast() {
        _statusToast.value = null
    }

    fun showToast(msg: String) {
        _statusToast.value = msg
    }

    // -------------------------------------------------------------------------
    // NekoRay / NekoBox / Mavix Profile & Subscription Management
    // -------------------------------------------------------------------------

    fun selectGroupFilter(groupId: String) {
        _selectedGroupId.value = groupId
    }

    fun selectProfile(profileId: String) {
        val current = _nekoStore.value
        if (current.profiles.none { it.id == profileId }) return
        val changed = current.activeProfileId != profileId
        updateStore { it.copy(activeProfileId = profileId) }
        if (changed && NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun importFromText(rawText: String, targetGroupId: String? = null, autoSelectFirst: Boolean = false) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            showToast("Clipboard is empty")
            return
        }
        val groupForProfiles = targetGroupId
            ?.takeIf { it != GROUP_FILTER_ALL && it != ProfileGroup.GROUP_ID_BUILTIN }
            ?: ProfileGroup.GROUP_ID_DEFAULT

        when (val res = NekoUriParser.parseAny(trimmed, groupForProfiles)) {
            is NekoUriParser.ImportResult.SubscriptionUrl -> {
                addOrUpdateSubscription(
                    name = res.suggestedName ?: "Subscription",
                    url = res.url,
                    autoSelectFirst = autoSelectFirst
                )
            }
            is NekoUriParser.ImportResult.Profiles -> {
                val imported = res.items
                val next = updateStore { snap ->
                    val nextActive = if (autoSelectFirst && imported.isNotEmpty()) imported.first().id else snap.activeProfileId
                    snap.copy(
                        profiles = snap.profiles + imported,
                        activeProfileId = nextActive
                    )
                }
                if (autoSelectFirst && imported.isNotEmpty() && NvpnState.isConnectedOrConnecting()) {
                    NvpnVpnService.reloadVpnIfRunning(appCtx)
                }
                _selectedGroupId.value = groupForProfiles
                showToast("Imported ${imported.size} profile(s) · total ${next.profiles.size}")
            }
            is NekoUriParser.ImportResult.Error -> {
                showToast("Import failed: ${res.message}")
            }
        }
    }

    fun addOrUpdateSubscription(
        name: String,
        url: String,
        userAgent: String = ProfileGroup.DEFAULT_SUB_UA,
        autoSelectFirst: Boolean = false
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            showToast("Subscription URL must start with http:// or https://")
            return
        }
        viewModelScope.launch {
            _nekoBusy.value = true
            val existing = _nekoStore.value.groups.firstOrNull { it.subscriptionUrl.equals(cleanUrl, ignoreCase = true) }
            val groupId = existing?.id ?: UUID.randomUUID().toString()
            val result = NekoSubscriptionFetcher.fetchSubscription(cleanUrl, groupId, userAgent)
            _nekoBusy.value = false
            result.onSuccess { outcome ->
                val resolvedName = outcome.profileTitle?.takeIf { it.isNotBlank() }
                    ?: name.trim().ifBlank { existing?.name ?: "Subscription" }
                val newGroup = ProfileGroup(
                    id = groupId,
                    name = resolvedName,
                    subscriptionUrl = cleanUrl,
                    userAgent = userAgent,
                    autoUpdate = existing?.autoUpdate ?: true,
                    lastUpdatedMs = System.currentTimeMillis(),
                    subscriptionInfo = outcome.subscriptionInfo ?: existing?.subscriptionInfo,
                    isBuiltIn = false
                )
                updateStore { snap ->
                    val updatedGroups = if (existing != null) {
                        snap.groups.map { if (it.id == groupId) newGroup else it }
                    } else {
                        snap.groups + newGroup
                    }
                    val keptProfiles = snap.profiles.filter { it.groupId != groupId }
                    val newProfiles = keptProfiles + outcome.profiles
                    val nextActive = when {
                        autoSelectFirst && outcome.profiles.isNotEmpty() -> outcome.profiles.first().id
                        newProfiles.any { it.id == snap.activeProfileId } -> snap.activeProfileId
                        else -> ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI
                    }
                    snap.copy(groups = updatedGroups, profiles = newProfiles, activeProfileId = nextActive)
                }
                _selectedGroupId.value = groupId
                showToast("$resolvedName: ${outcome.profiles.size} servers updated")
            }.onFailure { err ->
                showToast("Subscription error: ${err.message}")
            }
        }
    }

    fun refreshSubscription(groupId: String) {
        val group = _nekoStore.value.groups.firstOrNull { it.id == groupId } ?: return
        if (!group.isSubscription) return
        addOrUpdateSubscription(group.name, group.subscriptionUrl, group.userAgent)
    }

    fun refreshAllSubscriptions() {
        val subGroups = _nekoStore.value.groups.filter { it.isSubscription }
        if (subGroups.isEmpty()) {
            showToast("No subscription groups to update")
            return
        }
        viewModelScope.launch {
            _nekoBusy.value = true
            var okCount = 0
            var totalServers = 0
            for (g in subGroups) {
                val res = NekoSubscriptionFetcher.fetchSubscription(g.subscriptionUrl, g.id, g.userAgent)
                res.onSuccess { outcome ->
                    okCount++
                    totalServers += outcome.profiles.size
                    val updatedGroup = g.copy(
                        name = outcome.profileTitle?.takeIf { it.isNotBlank() } ?: g.name,
                        lastUpdatedMs = System.currentTimeMillis(),
                        subscriptionInfo = outcome.subscriptionInfo ?: g.subscriptionInfo
                    )
                    updateStore { snap ->
                        val groups = snap.groups.map { if (it.id == g.id) updatedGroup else it }
                        val kept = snap.profiles.filter { it.groupId != g.id }
                        snap.copy(groups = groups, profiles = kept + outcome.profiles)
                    }
                }
            }
            _nekoBusy.value = false
            showToast("Updated $okCount/${subGroups.size} subscriptions ($totalServers servers)")
        }
    }

    fun deleteGroup(groupId: String) {
        if (groupId == ProfileGroup.GROUP_ID_BUILTIN || groupId == ProfileGroup.GROUP_ID_DEFAULT) return
        val activeWasInGroup = _nekoStore.value.profiles.any { it.id == _nekoStore.value.activeProfileId && it.groupId == groupId }
        updateStore { snap ->
            snap.copy(
                groups = snap.groups.filterNot { it.id == groupId },
                profiles = snap.profiles.filterNot { it.groupId == groupId },
                activeProfileId = if (activeWasInGroup) ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI else snap.activeProfileId
            )
        }
        if (_selectedGroupId.value == groupId) {
            _selectedGroupId.value = GROUP_FILTER_ALL
        }
        if (activeWasInGroup && NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun saveProfile(profile: ProxyProfile) {
        val isActive = _nekoStore.value.activeProfileId == profile.id
        updateStore { snap ->
            val exists = snap.profiles.any { it.id == profile.id }
            val nextProfiles = if (exists) {
                snap.profiles.map { if (it.id == profile.id) profile else it }
            } else {
                snap.profiles + profile
            }
            snap.copy(profiles = nextProfiles)
        }
        if (isActive && NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun deleteProfile(profileId: String) {
        if (profileId == ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI) return
        val wasActive = _nekoStore.value.activeProfileId == profileId
        updateStore { snap ->
            snap.copy(
                profiles = snap.profiles.filterNot { it.id == profileId },
                activeProfileId = if (wasActive) ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI else snap.activeProfileId
            )
        }
        if (wasActive && NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun toggleProfileShield(profileId: String) {
        val target = _nekoStore.value.profiles.firstOrNull { it.id == profileId } ?: return
        if (target.type == ProfileType.BUILTIN_ANTIDPI) return
        saveProfile(target.copy(shieldWithAntiDpi = !target.shieldWithAntiDpi))
    }

    fun testSingleProfileLatency(profileId: String, useUrlTest: Boolean) {
        val snap = _nekoStore.value
        val target = snap.profiles.firstOrNull { it.id == profileId } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val ms = if (useUrlTest) {
                NekoLatencyTester.testUrlLatency(appCtx, target, snap.profiles, snap.coreSettings)
            } else {
                NekoLatencyTester.testTcpPing(target)
            }
            updateStore { s ->
                s.copy(
                    profiles = s.profiles.map { p ->
                        if (p.id == profileId) p.copy(lastPingMs = ms, lastTestedAtMs = System.currentTimeMillis()) else p
                    }
                )
            }
            val label = if (ms >= 0) "${ms} ms" else "Timeout"
            showToast("${target.name}: $label")
        }
    }

    fun testVisibleProfilesLatency(groupFilter: String, useUrlTest: Boolean) {
        if (_latencyTesting.value) return
        val snap = _nekoStore.value
        val targets = if (groupFilter == GROUP_FILTER_ALL) {
            snap.profiles
        } else {
            snap.profiles.filter { it.groupId == groupFilter }
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _latencyTesting.value = true
            var okCount = 0
            NekoLatencyTester.batchTest(
                context = appCtx,
                targets = targets,
                allProfiles = snap.profiles,
                coreSettings = snap.coreSettings,
                useUrlTest = useUrlTest
            ) { id, ms ->
                if (ms >= 0) okCount++
                updateStore { s ->
                    s.copy(
                        profiles = s.profiles.map { p ->
                            if (p.id == id) p.copy(lastPingMs = ms, lastTestedAtMs = System.currentTimeMillis()) else p
                        }
                    )
                }
            }
            _latencyTesting.value = false
            val mode = if (useUrlTest) "URL Test" else "TCP Ping"
            showToast("$mode complete: $okCount/${targets.size} reachable")
        }
    }

    fun sortProfilesByLatency() {
        updateStore { snap ->
            val builtin = snap.profiles.filter { it.id == ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI }
            val rest = snap.profiles.filterNot { it.id == ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI }
                .sortedWith(
                    compareBy<ProxyProfile> { p ->
                        when {
                            p.lastPingMs >= 0 -> 0
                            p.lastPingMs == -1 -> 1
                            else -> 2
                        }
                    }.thenBy { if (it.lastPingMs >= 0) it.lastPingMs else Int.MAX_VALUE }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                )
            snap.copy(profiles = builtin + rest)
        }
        showToast("Profiles sorted by latency")
    }

    fun selectFastestProfile(groupFilter: String) {
        val snap = _nekoStore.value
        val candidates = (if (groupFilter == GROUP_FILTER_ALL) snap.profiles else snap.profiles.filter { it.groupId == groupFilter })
            .filter { it.lastPingMs >= 0 }
        val fastest = candidates.minByOrNull { it.lastPingMs }
        if (fastest == null) {
            showToast("Run Ping or URL Test first to find the fastest server")
            return
        }
        selectProfile(fastest.id)
        showToast("Selected fastest: ${fastest.name} (${fastest.lastPingMs} ms)")
    }

    fun removeDuplicateProfiles() {
        var removed = 0
        updateStore { snap ->
            val seen = HashSet<String>()
            val unique = mutableListOf<ProxyProfile>()
            for (p in snap.profiles) {
                if (p.id == ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI) {
                    unique.add(p)
                    continue
                }
                val key = "${p.type.key}|${p.server}|${p.port}|${p.uuid}|${p.password}|${p.method}|${p.sni}|${p.path}|${p.wgPeerPublicKey}"
                if (seen.add(key)) {
                    unique.add(p)
                } else {
                    removed++
                }
            }
            snap.copy(profiles = unique)
        }
        showToast("Removed $removed duplicate profile(s)")
    }

    fun clearUnavailableProfiles() {
        var removed = 0
        updateStore { snap ->
            val kept = snap.profiles.filter { p ->
                val drop = p.id != ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI && p.lastPingMs == NekoLatencyTester.RESULT_FAILED
                if (drop) removed++
                !drop
            }
            val nextActive = if (kept.any { it.id == snap.activeProfileId }) snap.activeProfileId else ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI
            snap.copy(profiles = kept, activeProfileId = nextActive)
        }
        showToast("Cleared $removed unreachable profile(s)")
    }

    fun updateCoreSettings(transform: (NekoCoreSettings) -> NekoCoreSettings) {
        updateStore { it.copy(coreSettings = transform(it.coreSettings)) }
        if (NvpnState.isConnectedOrConnecting() && _nekoStore.value.activeProfile().type != ProfileType.BUILTIN_ANTIDPI) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun addCustomRule(matchType: RouteMatchType, value: String, action: RouteAction) {
        val clean = value.trim()
        if (clean.isEmpty()) return
        val rule = CustomRouteRule(matchType = matchType, value = clean, action = action, enabled = true)
        updateStore { it.copy(customRules = it.customRules + rule) }
        if (NvpnState.isConnectedOrConnecting() && _nekoStore.value.activeProfile().type != ProfileType.BUILTIN_ANTIDPI) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun toggleCustomRule(ruleId: String) {
        updateStore { snap ->
            snap.copy(
                customRules = snap.customRules.map { r ->
                    if (r.id == ruleId) r.copy(enabled = !r.enabled) else r
                }
            )
        }
        if (NvpnState.isConnectedOrConnecting() && _nekoStore.value.activeProfile().type != ProfileType.BUILTIN_ANTIDPI) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun deleteCustomRule(ruleId: String) {
        updateStore { snap ->
            snap.copy(customRules = snap.customRules.filterNot { it.id == ruleId })
        }
        if (NvpnState.isConnectedOrConnecting() && _nekoStore.value.activeProfile().type != ProfileType.BUILTIN_ANTIDPI) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
    }

    fun refreshLiveConnections() {
        val port = vpnState.value.activeClashApiPort
        if (port <= 0) {
            _liveConnections.value = emptyList()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _liveConnections.value = SingBoxEngine.fetchLiveConnections(port)
        }
    }

    fun closeAllLiveConnections() {
        val port = vpnState.value.activeClashApiPort
        if (port <= 0) return
        viewModelScope.launch(Dispatchers.IO) {
            SingBoxEngine.closeAllConnections(port)
            _liveConnections.value = SingBoxEngine.fetchLiveConnections(port)
        }
    }

    fun clearCoreLogs() {
        SingBoxEngine.clearLogs()
    }

    fun exportBackupJson(): String = NekoRepository.toJson(_nekoStore.value)

    fun importBackupJson(jsonText: String): Boolean {
        val parsed = NekoRepository.fromJson(jsonText) ?: return false
        NekoRepository.save(appCtx, parsed)
        val reloaded = NekoRepository.load(appCtx)
        _nekoStore.value = reloaded
        syncActiveProfileIntoState(reloaded)
        showToast("Restored ${reloaded.profiles.size} profiles & ${reloaded.customRules.size} rules")
        return true
    }

    // -------------------------------------------------------------------------
    // Per-App Split Tunneling, Strategies, Diagnostics & GitHub Auto-Updates
    // -------------------------------------------------------------------------

    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _appsLoading.value = true
            val pm = appCtx.packageManager
            val selfPkg = appCtx.packageName
            val rawApps = try {
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
            } catch (_: Throwable) {
                emptyList()
            }
            val items = rawApps
                .asSequence()
                .filter { it.packageName != selfPkg }
                .map { info ->
                    val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    val label = try {
                        pm.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() }
                            ?: info.packageName
                    } catch (_: Throwable) {
                        info.packageName
                    }
                    val androidCat = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        info.category
                    } else {
                        SmartAppClassifier.CAT_UNDEFINED
                    }
                    @Suppress("DEPRECATION")
                    val isGame = androidCat == SmartAppClassifier.CAT_GAME ||
                        (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                    val meta = SmartAppClassifier.AppMetadata(
                        packageName = info.packageName,
                        label = label,
                        isSystem = isSys,
                        androidCategory = androidCat,
                        isGameFlag = isGame
                    )
                    val classified = SmartAppClassifier.classify(meta)
                    InstalledAppItem(
                        packageName = info.packageName,
                        label = label,
                        isSystem = isSys,
                        isRussianService = AppRoutingPolicy.isRussianServicePackage(info.packageName),
                        androidCategory = androidCat,
                        isGameFlag = isGame,
                        smartCategory = classified.category,
                        russiaBehavior = classified.russiaBehavior
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                .toList()
            _installedApps.value = items
            _appsLoading.value = false
        }
    }

    fun ensureAppIconLoaded(packageName: String) {
        if (_iconCache.value.containsKey(packageName)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val drawable = appCtx.packageManager.getApplicationIcon(packageName)
                val bmp = drawableToBitmap(drawable, 72)
                _iconCache.update { it + (packageName to bmp.asImageBitmap()) }
            } catch (_: Throwable) {
            }
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    fun setTunnelMode(mode: AppRoutingPolicy.TunnelMode) {
        NvpnPrefs.setTunnelMode(appCtx, mode)
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
    }

    fun setShowSystemApps(show: Boolean) {
        NvpnPrefs.setShowSystemApps(appCtx, show)
        _prefs.value = loadPrefs()
    }

    fun setAppRoutedViaNvpn(packageName: String, routeViaNvpn: Boolean) {
        val currentMode = _prefs.value.tunnelMode
        if (currentMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            val next = _prefs.value.directApps.toMutableSet()
            if (routeViaNvpn) next.remove(packageName) else next.add(packageName)
            NvpnPrefs.setDirectApps(appCtx, next)
        } else {
            val next = _prefs.value.includedApps.toMutableSet()
            if (routeViaNvpn) next.add(packageName) else next.remove(packageName)
            NvpnPrefs.setIncludedApps(appCtx, next)
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
    }

    fun applyExcludeRussianAppsPreset(): Int {
        val installed = _installedApps.value.map { it.packageName }
        val detected = AppRoutingPolicy.detectInstalledRussianApps(installed, appCtx.packageName)
        if (_prefs.value.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            val merged = _prefs.value.directApps + detected
            NvpnPrefs.setDirectApps(appCtx, merged)
        } else {
            val cleaned = _prefs.value.includedApps - detected
            NvpnPrefs.setIncludedApps(appCtx, cleaned)
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
        return detected.size
    }

    fun applyAiPlan(plan: SmartAppClassifier.AiPlan) {
        if (plan.isEmpty) {
            showToast(plan.summary)
            return
        }
        if (_prefs.value.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            val nextDirect = _prefs.value.directApps.toMutableSet()
            nextDirect.addAll(plan.setToDirect)
            nextDirect.removeAll(plan.setToNvpn)
            NvpnPrefs.setDirectApps(appCtx, nextDirect)
        } else {
            val nextIncluded = _prefs.value.includedApps.toMutableSet()
            nextIncluded.addAll(plan.setToNvpn)
            nextIncluded.removeAll(plan.setToDirect)
            NvpnPrefs.setIncludedApps(appCtx, nextIncluded)
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
        showToast(plan.summary)
    }

    fun exportInstalledAppsList(): String {
        val metas = _installedApps.value.map { it.toMetadata() }
        return SmartAppClassifier.exportAppListForLibrary(metas, includeSystemApps = _prefs.value.showSystemApps)
    }

    fun clearPerAppRules() {
        if (_prefs.value.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            NvpnPrefs.setDirectApps(appCtx, emptySet())
        } else {
            NvpnPrefs.setIncludedApps(appCtx, emptySet())
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
    }

    fun selectStrategy(strategyId: String) {
        val valid = NvpnStrategies.byId(strategyId).id
        NvpnVpnService.switchStrategyIfRunning(appCtx, valid)
        _prefs.value = loadPrefs()
    }

    fun scanAllStrategies() {
        StrategyScannerService.startScan(
            context = appCtx,
            preferredStrategyId = _prefs.value.strategyId,
            singleStrategyOnly = false,
            scanAll = true
        ) { result ->
            _prefs.value = loadPrefs()
            if (result.ok) {
                showToast("${result.strategyName} (${result.latencyMs} ms · ${result.speedKbps} KB/s)")
            } else {
                showToast(result.errorDetail ?: "Strategy scan failed")
            }
        }
    }

    fun testSingleStrategy(strategyId: String) {
        StrategyScannerService.startScan(
            context = appCtx,
            preferredStrategyId = strategyId,
            singleStrategyOnly = true,
            scanAll = false
        ) { result ->
            _prefs.value = loadPrefs()
            if (result.ok) {
                showToast("${result.strategyName}: OK (${result.latencyMs} ms · ${result.speedKbps} KB/s)")
            } else {
                showToast("${result.strategyName}: ${result.errorDetail ?: "Failed"}")
            }
        }
    }

    fun setAutoAdapt(enabled: Boolean) {
        NvpnPrefs.setAutoAdaptEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setStartOnBoot(enabled: Boolean) {
        NvpnPrefs.setStartOnBootEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setAccentPreset(preset: NvpnPrefs.AccentPreset) {
        NvpnPrefs.setAccentPreset(appCtx, preset)
        _prefs.value = loadPrefs()
    }

    fun setDarkMode(mode: NvpnPrefs.DarkModePref) {
        NvpnPrefs.setDarkMode(appCtx, mode)
        _prefs.value = loadPrefs()
    }

    fun setDeveloperUpdates(enabled: Boolean) {
        NvpnPrefs.setDeveloperUpdatesEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setGlassiness(value: Float) {
        NvpnPrefs.setGlassiness(appCtx, value)
        _prefs.value = loadPrefs()
    }

    fun setCalmFrostedLook(enabled: Boolean) {
        NvpnPrefs.setCalmFrostedLook(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setAnimationStyle(style: NvpnPrefs.AnimationStyle) {
        NvpnPrefs.setAnimationStyle(appCtx, style)
        _prefs.value = loadPrefs()
    }

    fun setAnimationStrength(value: Float) {
        NvpnPrefs.setAnimationStrength(appCtx, value)
        _prefs.value = loadPrefs()
    }

    fun setIntroEnabled(enabled: Boolean) {
        NvpnPrefs.setIntroEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setPerformanceTier(tier: NvpnPrefs.PerformanceTier) {
        NvpnPrefs.setPerformanceTier(appCtx, tier)
        _prefs.value = loadPrefs()
    }

    fun setUiScale(scale: Float) {
        NvpnPrefs.setUiScale(appCtx, scale)
        _prefs.value = loadPrefs()
    }

    /** Creates or updates a live sing-box `urltest` Auto-Fastest profile spanning all servers in [groupId]. */
    fun createAutoFastestProfileForGroup(groupId: String) {
        val snap = _nekoStore.value
        val group = snap.groups.firstOrNull { it.id == groupId } ?: return
        val members = snap.profiles.filter {
            it.groupId == groupId &&
                it.type != ProfileType.BUILTIN_ANTIDPI &&
                it.type != ProfileType.CHAIN &&
                it.type != ProfileType.URLTEST_GROUP &&
                it.type != ProfileType.CUSTOM_CONFIG
        }
        if (members.size < 2) {
            showToast("Need at least 2 servers in ${group.name} for Auto-Fastest")
            return
        }
        val autoId = "autofast_${group.id}"
        val autoProfile = ProxyProfile(
            id = autoId,
            groupId = group.id,
            name = "⚡ ${group.name} · Auto-Fastest",
            type = ProfileType.URLTEST_GROUP,
            chainIds = members.map { it.id }
        )
        updateStore { s ->
            val exists = s.profiles.any { it.id == autoId }
            val next = if (exists) s.profiles.map { if (it.id == autoId) autoProfile else it }
            else listOf(autoProfile) + s.profiles
            s.copy(profiles = next, activeProfileId = autoId)
        }
        if (NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.reloadVpnIfRunning(appCtx)
        }
        showToast("Auto-Fastest active across ${members.size} ${group.name} servers")
    }

    fun runDnsAndTtlDiagnostics() {
        if (_diagnostics.value.running) return
        viewModelScope.launch {
            _diagnostics.value = DiagnosticReport(running = true)
            val result = withContext(Dispatchers.IO) {
                val resolver = NvpnDnsResolver()
                val doh = try {
                    val t0 = System.nanoTime()
                    val ips = resolver.probeDoh(NvpnDnsResolver.DOH_ENDPOINTS.first(), "www.youtube.com")
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    if (ips.isNotEmpty()) "OK (${ms} ms · ${ips.first().hostAddress})" else "Empty"
                } catch (e: Exception) {
                    "Err (${e.javaClass.simpleName})"
                }
                val tcp = try {
                    val t0 = System.nanoTime()
                    val ips = resolver.probeTcpDns(NvpnDnsResolver.TCP_DNS_SERVERS.first(), "www.youtube.com")
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    if (ips.isNotEmpty()) "OK (${ms} ms · ${ips.first().hostAddress})" else "Empty"
                } catch (e: Exception) {
                    "Err (${e.javaClass.simpleName})"
                }
                val ttl = NativeCiadpi.probeInboundTtl("94.140.14.14").takeIf { it > 0 }
                DiagnosticReport(running = false, dohResult = doh, tcpDnsResult = tcp, icmpTtl = ttl)
            }
            _diagnostics.value = result
        }
    }

    fun checkForUpdates(silent: Boolean) {
        if (_updateChecking.value) return
        viewModelScope.launch {
            _updateChecking.value = true
            val res = UpdateChecker.checkForUpdate(appCtx)
            _updateChecking.value = false
            res.onSuccess { info ->
                _updateInfo.value = info
                if (!silent && info == null) {
                    showToast("NVPN is up to date")
                }
            }.onFailure { err ->
                if (!silent) {
                    showToast("Update check failed: ${err.message}")
                }
            }
        }
    }

    fun installAvailableUpdate() {
        val info = _updateInfo.value ?: return
        if (_updateDownloadProgress.value != null) return
        viewModelScope.launch {
            _updateDownloadProgress.value = 0.02f
            val res = UpdateChecker.downloadAndLaunchInstaller(appCtx, info) { p ->
                _updateDownloadProgress.value = p
            }
            _updateDownloadProgress.value = null
            res.onFailure { err ->
                showToast("Download failed: ${err.message}")
            }
        }
    }
}
