package io.github.bananamanoficcialchild.nvpn.core

/**
 * Top 5 non-root Russian TSPU DPI bypass strategies for embedded libciadpi.so
 * (hufrea/byedpi @ 306b65d4, MIT), selected strictly from real-world Russian cellular
 * v2 benchmark measurements (HONOR DNP-NX9, Android SDK 37, VPN OFF, 93 tested,
 * 15 passed 3/3 with zero 192 KiB stalls).
 *
 * All strategies enforce `-X` (IPv4-only) because carrier IPv6 added ~90 ms latency,
 * and `-U` (disable UDP in ciadpi) while in-tunnel DNS is handled by NvpnDnsProxy.
 */
object NvpnStrategies {
    const val ID_STEP_SPLIT_DENSE = "step_split_dense"
    const val ID_STEP_SPLIT_WIDE = "step_split_wide"
    const val ID_OOB1_TLSREC_END = "oob1_tlsrec_end"
    const val ID_KERNEL_MSS128_STEP = "kernel_mss128_step"
    const val ID_AUTO_CHAIN = "auto_chain"

    /** Mandatory verified base prefix (always enforces -X IPv4-only). */
    val BASE_PREFIX: List<String> = listOf(
        "ciadpi",
        "-i", "127.0.0.1",
        "-X",
        "-N",
        "-U",
        "-c", "512",
        "-u", "1800",
        "-T", "2.5:65536",
        "-W", "1.5:1:65536"
    )

    data class Strategy(
        val id: String,
        val shortName: String,
        val category: String,
        val benchmarkSummary: String,
        val extraArgs: List<String>
    ) {
        val fullArgs: List<String> = BASE_PREFIX + extraArgs

        fun toArgsArray(): Array<String> = fullArgs.toTypedArray()

        fun hasAutoGroups(): Boolean =
            fullArgs.any { it == "-A" || it.startsWith("-A") || it == "--auto" }
    }

    val ALL: List<Strategy> = listOf(
        // #1 (Default — Score 2785, 3/3 pass, 206 ms web / 245 ms GGC, 179/434 KB/s, no stall)
        Strategy(
            id = ID_STEP_SPLIT_DENSE,
            shortName = "Dense Step Split 1:8:1 + TLSRec",
            category = "step_repeat",
            benchmarkSummary = "Score 2785 · 206 ms web · 179/434 KB/s",
            extraArgs = listOf("-s1:8:1+s", "-r1+s")
        ),
        // #2 (Score 2778 with -X, 3/3 pass, 221 ms web / 250 ms GGC, 163/428 KB/s, no stall)
        Strategy(
            id = ID_STEP_SPLIT_WIDE,
            shortName = "Wide Step Split 5:8:2 (IPv4) + TLSRec",
            category = "step_repeat",
            benchmarkSummary = "Score 2778 · 221 ms web · 163/428 KB/s",
            extraArgs = listOf("-s5:8:2+sm", "-r1+s")
        ),
        // #3 (Score 2709, 3/3 pass, fastest GGC ping 242 ms)
        Strategy(
            id = ID_OOB1_TLSREC_END,
            shortName = "OOB 1 + End-of-SNI TLSRec",
            category = "oob",
            benchmarkSummary = "Score 2709 · Fastest GGC 242 ms",
            extraArgs = listOf("-o1", "-r-5+se")
        ),
        // #4 (Score 2703, 3/3 pass, post-connect TCP_MAXSEG=128 for PQ-TLS)
        Strategy(
            id = ID_KERNEL_MSS128_STEP,
            shortName = "Kernel MSS 128 + Step Split",
            category = "kernel",
            benchmarkSummary = "Score 2703 · Post-connect TCP_MAXSEG=128",
            extraArgs = listOf("--tubr-mss", "128", "-s5:8:2+sm", "-r1+s")
        ),
        // #5 (4-family orthogonal failover chain built strictly from 3/3 v2 benchmark winners)
        Strategy(
            id = ID_AUTO_CHAIN,
            shortName = "Smart Multi-Chain (Auto)",
            category = "auto",
            benchmarkSummary = "4-family automatic failover chain",
            extraArgs = listOf(
                "-s1:8:1+s", "-r1+s", "-At,r,s,c", "-Ls",
                "-o1", "-r-5+se", "-At,r,s,c", "-Ls",
                "-r1+s", "-r1+sm", "-s0+s", "-s0+sm", "-s0+se", "-At,r,s,c", "-Ls",
                "-r-5+se", "-d1+s"
            )
        )
    )

    fun defaultStrategy(): Strategy = ALL.first()

    fun byId(id: String?): Strategy {
        if (id.isNullOrBlank()) return defaultStrategy()
        return ALL.firstOrNull { it.id == id } ?: defaultStrategy()
    }

    fun orderedWithPreferredFirst(preferredId: String?): List<Strategy> {
        val preferred = byId(preferredId)
        return buildList(ALL.size) {
            add(preferred)
            ALL.filterTo(this) { it.id != preferred.id }
        }
    }
}
