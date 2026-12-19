package com.darkboyjyoti.opencode.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.darkboyjyoti.opencode.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionTag: String,
    val normalizedVersion: String,
    val releaseName: String,
    val changelog: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String,
    val publishedAt: String,
)

sealed interface AppUpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : AppUpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String? = null) : AppUpdateCheckResult
    data class Error(val message: String) : AppUpdateCheckResult
}

object AppUpdateManager {
    const val REPO_OWNER = "DARKBOYJYOTI"
    const val REPO_NAME = "termux-opencode"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val RELEASES_URL = "$REPO_URL/releases"
    const val ISSUES_URL = "$REPO_URL/issues"
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=25"

    val isStandalone: Boolean
        get() = BuildConfig.APPLICATION_ID.contains("standalone", ignoreCase = true)

    val appDisplayName: String
        get() = if (isStandalone) "OpenCode Standalone" else "OpenCode Termux"

    val editionLabel: String
        get() = if (isStandalone) "Standalone Edition (Built-in Debian Engine)" else "Termux Edition (Termux Bridge)"

    val currentVersion: String
        get() = BuildConfig.VERSION_NAME.removeSuffix("-debug").trim()

    val fullVersionLabel: String
        get() = "v${BuildConfig.VERSION_NAME}"

    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OpenCode-Android/${BuildConfig.VERSION_NAME}")
                .build()

            val bodyStr = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        403, 429 -> "GitHub API rate limit reached. Try again later."
                        404 -> "Releases repository not found."
                        else -> "GitHub returned HTTP ${resp.code}"
                    }
                    return@withContext AppUpdateCheckResult.Error(hint)
                }
                resp.body?.string().orEmpty()
            }

            if (bodyStr.isBlank()) {
                return@withContext AppUpdateCheckResult.UpToDate(currentVersion)
            }

            val releases = json.parseToJsonElement(bodyStr).jsonArray
            var bestCandidate: AppUpdateInfo? = null
            var latestSeenTag: String? = null

            for (elem in releases) {
                val obj = elem.jsonObject
                val isDraft = obj["draft"]?.jsonPrimitive?.booleanOrNull == true
                val isPrerelease = obj["prerelease"]?.jsonPrimitive?.booleanOrNull == true
                if (isDraft || isPrerelease) continue

                val tag = obj["tag_name"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (tag.isBlank()) continue
                val releaseName = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { tag }
                val body = obj["body"]?.jsonPrimitive?.content?.trim().orEmpty()
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { RELEASES_URL }
                val publishedAt = obj["published_at"]?.jsonPrimitive?.content?.trim().orEmpty()
                val assets = obj["assets"]?.jsonArray ?: continue

                val matchedApk = pickVariantApkAsset(
                    assets = assets,
                    tag = tag,
                    releaseName = releaseName,
                    standalone = isStandalone,
                ) ?: continue

                val normalized = extractSemver(tag) ?: extractSemver(releaseName) ?: extractSemver(matchedApk.first) ?: continue
                if (latestSeenTag == null) latestSeenTag = tag

                val info = AppUpdateInfo(
                    versionTag = tag,
                    normalizedVersion = normalized,
                    releaseName = releaseName,
                    changelog = body.ifBlank { "Bug fixes, stability improvements, and UI refinements." },
                    apkName = matchedApk.first,
                    apkUrl = matchedApk.second,
                    apkSizeBytes = matchedApk.third,
                    releasePageUrl = htmlUrl,
                    publishedAt = publishedAt,
                )

                if (bestCandidate == null || compareSemver(info.normalizedVersion, bestCandidate.normalizedVersion) > 0) {
                    bestCandidate = info
                }
            }

            if (bestCandidate != null && compareSemver(bestCandidate.normalizedVersion, currentVersion) > 0) {
                AppUpdateCheckResult.Available(bestCandidate)
            } else {
                AppUpdateCheckResult.UpToDate(currentVersion, latestSeenTag)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppUpdateCheckResult.Error(e.message?.take(140) ?: "Unable to reach GitHub Releases")
        }
    }

    private fun pickVariantApkAsset(
        assets: kotlinx.serialization.json.JsonArray,
        tag: String,
        releaseName: String,
        standalone: Boolean,
    ): Triple<String, String, Long>? {
        val apkAssets = assets.mapNotNull { a ->
            val o = a.jsonObject
            val name = o["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            val url = o["browser_download_url"]?.jsonPrimitive?.content?.trim().orEmpty()
            val size = o["size"]?.jsonPrimitive?.longOrNull ?: 0L
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                Triple(name, url, size)
            } else null
        }
        if (apkAssets.isEmpty()) return null

        val releaseApks = apkAssets.filterNot { it.first.contains("debug", ignoreCase = true) }
            .ifEmpty { apkAssets }
        val tagLower = "$tag $releaseName".lowercase()

        return if (standalone) {
            releaseApks.firstOrNull { it.first.contains("standalone", ignoreCase = true) }
                ?: if (tagLower.contains("standalone")) {
                    releaseApks.firstOrNull { !it.first.contains("termux", ignoreCase = true) }
                } else null
        } else {
            releaseApks.firstOrNull {
                val n = it.first.lowercase()
                (n.contains("termux") || n.contains("android-app")) && !n.contains("standalone")
            } ?: if (!tagLower.contains("standalone")) {
                releaseApks.firstOrNull { !it.first.contains("standalone", ignoreCase = true) }
            } else null
        }
    }

    fun extractSemver(raw: String): String? {
        val m = Regex("(\\d+\\.\\d+(?:\\.\\d+){0,2})").find(raw) ?: return null
        return m.groupValues[1]
    }

    fun compareSemver(a: String, b: String): Int {
        val pa = a.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    suspend fun downloadApk(
        context: Context,
        url: String,
        expectedSizeBytes: Long,
        onCallCreated: (Call) -> Unit,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val partFile = File(dir, "opencode-update.apk.part")
        val finalFile = File(dir, "opencode-update.apk")
        if (partFile.exists()) partFile.delete()
        if (finalFile.exists()) finalFile.delete()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenCode-Android/${BuildConfig.VERSION_NAME}")
            .build()

        val call = httpClient.newCall(req)
        onCallCreated(call)

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download response")
                val total = body.contentLength().takeIf { it > 0L } ?: expectedSizeBytes.coerceAtLeast(0L)
                var downloaded = 0L
                val startMs = System.currentTimeMillis()
                var lastEmitMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 120L || (total > 0L && downloaded >= total)) {
                                lastEmitMs = now
                                val elapsedSec = ((now - startMs).coerceAtLeast(1L)) / 1000.0
                                val speed = (downloaded / elapsedSec).toLong()
                                val pct = if (total > 0L) {
                                    ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                } else -1
                                onProgress(pct, downloaded, total, speed)
                            }
                        }
                        out.flush()
                    }
                }
            }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            val finalSize = finalFile.length()
            onProgress(100, finalSize, finalSize, 0L)
            finalFile
        } catch (e: Throwable) {
            runCatching { partFile.delete() }
            throw e
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun cleanOldUpdateApks(context: Context) {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { f -> runCatching { f.delete() } }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format("%.1f MB", mb)
            kb >= 1.0 -> String.format("%.0f KB", kb)
            else -> "$bytes B"
        }
    }
}
