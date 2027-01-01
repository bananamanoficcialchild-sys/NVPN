package io.github.bananamanoficcialchild.nvpn.nekoray

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Fetches NekoRay / NekoBox / Mavix VPN / Marzban / 3X-UI / Clash subscription URLs,
 * parsing `Subscription-Userinfo` (traffic used/total & expiration), `Profile-Title`
 * (including `base64:` titles), `Profile-Update-Interval`, `Support-URL`, and `Profile-Web-Page-URL`.
 */
object NekoSubscriptionFetcher {
    data class FetchOutcome(
        val profiles: List<ProxyProfile>,
        val profileTitle: String?,
        val subscriptionInfo: SubscriptionInfo?
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchSubscription(
        url: String,
        groupId: String,
        userAgent: String = ProfileGroup.DEFAULT_SUB_UA
    ): Result<FetchOutcome> = withContext(Dispatchers.IO) {
        val uasToTry = listOf(
            userAgent.ifBlank { ProfileGroup.DEFAULT_SUB_UA },
            "INCY/4.0.3",
            "Happ/4.13.0",
            "v2rayN/6.60",
            "HiddifyNext/2.5.7"
        ).distinct()
        val hwid = java.security.MessageDigest.getInstance("SHA-256")
            .digest((android.os.Build.FINGERPRINT + android.os.Build.MODEL + android.os.Build.BOARD).toByteArray())
            .joinToString("") { "%02x".format(it) }.take(16)

        var lastError: Throwable? = null
        for (ua in uasToTry) {
            try {
                val req = Request.Builder()
                    .url(url.trim())
                    .header("User-Agent", ua)
                    .header("Accept", "*/*")
                    .header("x-hwid", hwid)
                    .header("x-device-os", "Android")
                    .header("x-device-model", android.os.Build.MODEL)
                    .header("x-ver-os", android.os.Build.VERSION.RELEASE)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = IllegalStateException("Subscription HTTP ${resp.code}")
                        return@use
                    }
                    val body = resp.body?.string().orEmpty()
                    val parsed = NekoUriParser.parseAny(body, groupId)
                    if (parsed is NekoUriParser.ImportResult.Profiles && parsed.items.isNotEmpty()) {
                        val title = parseProfileTitle(resp.header("Profile-Title") ?: resp.header("profile-title"))
                        val subInfo = parseSubscriptionHeaders(
                            userInfoHeader = resp.header("Subscription-Userinfo") ?: resp.header("subscription-userinfo"),
                            intervalHeader = resp.header("Profile-Update-Interval") ?: resp.header("profile-update-interval"),
                            webPageUrl = resp.header("Profile-Web-Page-URL") ?: resp.header("profile-web-page-url") ?: "",
                            supportUrl = resp.header("Support-URL") ?: resp.header("support-url") ?: ""
                        )
                        return@withContext Result.success(
                            FetchOutcome(
                                profiles = parsed.items,
                                profileTitle = title,
                                subscriptionInfo = subInfo
                            )
                        )
                    } else {
                        lastError = IllegalStateException(
                            if (body.isBlank()) "Provider returned an empty subscription (link expired, device limit, or region block)"
                            else "No profiles found in subscription response"
                        )
                    }
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IllegalStateException("Failed to fetch subscription"))
    }

    fun parseProfileTitle(rawHeader: String?): String? {
        if (rawHeader.isNullOrBlank()) return null
        val trimmed = rawHeader.trim()
        if (trimmed.startsWith("base64:", ignoreCase = true)) {
            return NekoUriParser.decodeBase64Flexible(trimmed.substring(7).trim())
                ?.trim()?.takeIf { it.isNotEmpty() }
        }
        return trimmed
    }

    fun parseSubscriptionHeaders(
        userInfoHeader: String?,
        intervalHeader: String?,
        webPageUrl: String = "",
        supportUrl: String = ""
    ): SubscriptionInfo? {
        if (userInfoHeader.isNullOrBlank() && webPageUrl.isBlank() && supportUrl.isBlank()) {
            return null
        }
        var upload = 0L
        var download = 0L
        var total = 0L
        var expire = 0L
        if (!userInfoHeader.isNullOrBlank()) {
            for (part in userInfoHeader.split(';')) {
                val kv = part.trim().split('=')
                if (kv.size == 2) {
                    val v = kv[1].trim().toLongOrNull() ?: 0L
                    when (kv[0].trim().lowercase()) {
                        "upload" -> upload = v
                        "download" -> download = v
                        "total" -> total = v
                        "expire" -> expire = v
                    }
                }
            }
        }
        val interval = intervalHeader?.trim()?.toIntOrNull()?.coerceIn(1, 168) ?: 24
        return SubscriptionInfo(
            uploadBytes = upload,
            downloadBytes = download,
            totalBytes = total,
            expireEpochSec = expire,
            webPageUrl = webPageUrl.trim(),
            supportUrl = supportUrl.trim(),
            updateIntervalHours = interval
        )
    }
}
