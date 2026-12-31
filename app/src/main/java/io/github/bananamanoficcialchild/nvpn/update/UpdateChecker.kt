package io.github.bananamanoficcialchild.nvpn.update

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import io.github.bananamanoficcialchild.nvpn.BuildConfig
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Built-in GitHub auto-update checker and in-place APK installer for NVPN.
 * Fetches `nvpn.json` from the latest GitHub Release of `bananamanoficcialchild-sys/NVPN`
 * and installs matching ABI APKs signed with NVPN's permanent release keystore.
 */
object UpdateChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun latestManifestUrl(): String =
        "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest/download/${BuildConfig.UPDATE_MANIFEST_NAME}"

    suspend fun checkForUpdate(context: Context): Result<UpdateManifestParser.UpdateInfo?> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(latestManifestUrl())
                    .header("Accept", "application/json")
                    .header("User-Agent", "NVPN/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                    }
                    val body = resp.body?.string() ?: return@withContext Result.success(null)
                    val info = UpdateManifestParser.parseNvpnManifest(
                        jsonText = body,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        preferredAbis = Build.SUPPORTED_ABIS.toList(),
                        developerUpdatesEnabled = NvpnPrefs.isDeveloperUpdatesEnabled(context)
                    )
                    Result.success(info)
                }
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun downloadAndLaunchInstaller(
        context: Context,
        info: UpdateManifestParser.UpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "NVPN_${info.versionName}.apk")
            val req = Request.Builder()
                .url(info.downloadUrl)
                .header("User-Agent", "NVPN/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download HTTP ${resp.code}"))
                }
                val body = resp.body ?: return@withContext Result.failure(IllegalStateException("Empty APK body"))
                val total = body.contentLength().takeIf { it > 0L } ?: info.downloadSizeBytes
                var downloaded = 0L
                val buf = ByteArray(16_384)
                body.byteStream().use { input ->
                    apkFile.outputStream().use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n == -1) break
                            output.write(buf, 0, n)
                            downloaded += n
                            if (total > 0L) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
