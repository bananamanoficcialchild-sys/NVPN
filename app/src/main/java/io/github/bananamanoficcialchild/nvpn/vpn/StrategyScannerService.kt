package io.github.bananamanoficcialchild.nvpn.vpn

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ResultReceiver
import android.util.Log
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Isolated background strategy scanner running in `android:process=":probe"`.
 *
 * Because `libciadpi.so` stores parsed flags in C globals (`struct params`), running scans in
 * `:probe` gives the scanner its own independent `libciadpi.so` instance on a separate loopback
 * port, allowing full Top-5 background scans while the live VPN tunnel in the main process
 * continues serving traffic with ZERO interruption.
 */
class StrategyScannerService : Service() {
    companion object {
        private const val TAG = "NVPN-Probe"
        const val CODE_PROGRESS = 1
        const val CODE_COMPLETE = 2

        const val EXTRA_RECEIVER = "receiver"
        const val EXTRA_PREFERRED_ID = "preferred_id"
        const val EXTRA_SINGLE_ONLY = "single_only"
        const val EXTRA_SCAN_ALL = "scan_all"
        const val EXTRA_TARGET_NET_SIG = "target_net_sig"

        const val KEY_INDEX = "index"
        const val KEY_TOTAL = "total"
        const val KEY_STRATEGY_NAME = "strategy_name"
        const val KEY_OK = "ok"
        const val KEY_TOO_SLOW = "too_slow"
        const val KEY_LATENCY_MS = "latency_ms"
        const val KEY_SPEED_KBPS = "speed_kbps"
        const val KEY_ERROR = "error"
        const val KEY_STRATEGY_ID = "strategy_id"
        const val KEY_TESTED_COUNT = "tested_count"

        private val mainScanning = AtomicBoolean(false)
        private val scanGen = AtomicInteger(0)

        /**
         * Launches an isolated `:probe` scan from the main process and updates [NvpnState.state]
         * scan progress (driving the Liquid Glass bottom nav accent progress fill).
         */
        fun startScan(
            context: Context,
            preferredStrategyId: String? = null,
            singleStrategyOnly: Boolean = false,
            scanAll: Boolean = true,
            targetNetworkSig: String? = null,
            onComplete: ((StrategyProbeEngine.ProbeResult) -> Unit)? = null
        ) {
            val app = context.applicationContext ?: context
            val gen = scanGen.incrementAndGet()
            mainScanning.set(true)

            val initialPref = preferredStrategyId ?: NvpnPrefs.getStrategyId(app)
            NvpnState.update {
                it.copy(
                    scan = NvpnState.ScanProgress(
                        active = true,
                        index = 0,
                        total = if (singleStrategyOnly) 1 else NvpnStrategies.ALL.size,
                        label = NvpnStrategies.byId(initialPref).shortName,
                        fraction = 0.08f,
                        completedBanner = null
                    )
                )
            }

            val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                    if (gen != scanGen.get() || resultData == null) return
                    when (resultCode) {
                        CODE_PROGRESS -> {
                            val idx = resultData.getInt(KEY_INDEX, 1)
                            val tot = resultData.getInt(KEY_TOTAL, 5).coerceAtLeast(1)
                            val name = resultData.getString(KEY_STRATEGY_NAME, "")
                            val frac = (idx.toFloat() / tot.toFloat()).coerceIn(0.1f, 0.95f)
                            NvpnState.update {
                                it.copy(
                                    scan = NvpnState.ScanProgress(
                                        active = true,
                                        index = idx,
                                        total = tot,
                                        label = name,
                                        fraction = frac,
                                        completedBanner = null
                                    )
                                )
                            }
                        }
                        CODE_COMPLETE -> {
                            mainScanning.set(false)
                            val res = StrategyProbeEngine.ProbeResult(
                                ok = resultData.getBoolean(KEY_OK, false),
                                tooSlow = resultData.getBoolean(KEY_TOO_SLOW, false),
                                latencyMs = resultData.getLong(KEY_LATENCY_MS, 0L),
                                speedKbps = resultData.getLong(KEY_SPEED_KBPS, 0L),
                                errorDetail = resultData.getString(KEY_ERROR),
                                strategyId = resultData.getString(KEY_STRATEGY_ID, initialPref),
                                strategyName = resultData.getString(KEY_STRATEGY_NAME, ""),
                                testedCount = resultData.getInt(KEY_TESTED_COUNT, 1)
                            )

                            if (res.ok) {
                                val currentId = NvpnPrefs.getStrategyId(app)
                                val sig = targetNetworkSig?.takeIf { it.isNotBlank() }
                                    ?: PhysicalNetworkMonitor.captureCurrentSignature(app)
                                if (sig.isNotBlank()) {
                                    NvpnPrefs.saveStrategyForNetwork(app, sig, res.strategyId)
                                }
                                NvpnPrefs.setStrategyId(app, res.strategyId)
                                if (res.strategyId != currentId && NvpnState.isConnectedOrConnecting()) {
                                    NvpnVpnService.switchStrategyIfRunning(app, res.strategyId)
                                } else {
                                    NvpnState.update { it.copy(activeStrategyId = res.strategyId) }
                                }
                            }

                            val banner = if (res.ok) {
                                "${res.strategyName} · ${res.latencyMs} ms · ${res.speedKbps} KB/s"
                            } else {
                                res.errorDetail ?: "Scan failed"
                            }
                            NvpnState.update {
                                it.copy(
                                    scan = NvpnState.ScanProgress(
                                        active = false,
                                        index = res.testedCount,
                                        total = res.testedCount,
                                        label = res.strategyName,
                                        fraction = 1f,
                                        completedBanner = banner
                                    )
                                )
                            }
                            onComplete?.invoke(res)
                        }
                    }
                }
            }

            val intent = Intent(app, StrategyScannerService::class.java).apply {
                putExtra(EXTRA_RECEIVER, receiver)
                putExtra(EXTRA_PREFERRED_ID, initialPref)
                putExtra(EXTRA_SINGLE_ONLY, singleStrategyOnly)
                putExtra(EXTRA_SCAN_ALL, scanAll)
                if (!targetNetworkSig.isNullOrBlank()) {
                    putExtra(EXTRA_TARGET_NET_SIG, targetNetworkSig)
                }
            }
            try {
                app.startService(intent)
            } catch (t: Throwable) {
                mainScanning.set(false)
                NvpnState.update {
                    it.copy(scan = NvpnState.ScanProgress(active = false, completedBanner = t.message))
                }
            }
        }

        fun isScanning(): Boolean = mainScanning.get()
    }

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nvpn-probe-worker").apply { isDaemon = true }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        @Suppress("DEPRECATION")
        val receiver = intent.getParcelableExtra<ResultReceiver>(EXTRA_RECEIVER)
        val preferredId = intent.getStringExtra(EXTRA_PREFERRED_ID)
        val singleOnly = intent.getBooleanExtra(EXTRA_SINGLE_ONLY, false)
        val scanAll = intent.getBooleanExtra(EXTRA_SCAN_ALL, true)

        executor.execute {
            try {
                Log.i(TAG, "Starting isolated :probe scan (preferred=$preferredId, singleOnly=$singleOnly, scanAll=$scanAll)")
                val result = StrategyProbeEngine.scanStrategies(
                    preferredStrategyId = preferredId,
                    singleStrategyOnly = singleOnly,
                    scanAll = scanAll,
                    progress = { index, total, name ->
                        receiver?.send(CODE_PROGRESS, Bundle().apply {
                            putInt(KEY_INDEX, index)
                            putInt(KEY_TOTAL, total)
                            putString(KEY_STRATEGY_NAME, name)
                        })
                    }
                )
                receiver?.send(CODE_COMPLETE, Bundle().apply {
                    putBoolean(KEY_OK, result.ok)
                    putBoolean(KEY_TOO_SLOW, result.tooSlow)
                    putLong(KEY_LATENCY_MS, result.latencyMs)
                    putLong(KEY_SPEED_KBPS, result.speedKbps)
                    putString(KEY_ERROR, result.errorDetail)
                    putString(KEY_STRATEGY_ID, result.strategyId)
                    putString(KEY_STRATEGY_NAME, result.strategyName)
                    putInt(KEY_TESTED_COUNT, result.testedCount)
                })
                Log.i(TAG, "Isolated :probe scan finished: ok=${result.ok}, winner=${result.strategyId}, ${result.latencyMs}ms, ${result.speedKbps}KB/s")
            } catch (t: Throwable) {
                Log.e(TAG, "Isolated :probe scan failed: ${t.message}", t)
                receiver?.send(CODE_COMPLETE, Bundle().apply {
                    putBoolean(KEY_OK, false)
                    putString(KEY_ERROR, t.message ?: "Probe error")
                    putString(KEY_STRATEGY_ID, preferredId ?: NvpnStrategies.defaultStrategy().id)
                    putString(KEY_STRATEGY_NAME, NvpnStrategies.byId(preferredId).shortName)
                })
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
