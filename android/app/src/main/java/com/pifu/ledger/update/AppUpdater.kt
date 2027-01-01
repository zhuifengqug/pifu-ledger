package com.pifu.ledger.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.pifu.ledger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ReleaseUpdateInfo(
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val apkSizeBytes: Long
)

@Serializable
private data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

@Serializable
private data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

@Serializable
private data class CustomManifestResponse(
    val version: String,
    val title: String = "",
    val notes: String = "",
    @SerialName("apk_url") val apkUrl: String,
    val size: Long = 0L
)

/**
 * In-app self-updater supporting GitHub Releases (with optional mainland China download proxy
 * fallback) as well as custom JSON update manifests. Uses FileProvider for one-tap in-place
 * overwrite installation preserving all local Room SQLite data.
 */
object AppUpdater {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val chinaProxyPrefixes = listOf(
        "https://ghfast.top/",
        "https://gh-proxy.com/"
    )

    suspend fun checkForUpdate(
        githubRepo: String,
        customManifestUrl: String = "",
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<ReleaseUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val latest = if (customManifestUrl.isNotBlank()) {
                fetchCustomManifest(customManifestUrl)
            } else {
                if (githubRepo.isBlank()) throw IllegalStateException("未配置更新仓库")
                fetchGitHubLatest(githubRepo)
            }
            if (latest != null && isNewerVersion(latest.versionName, currentVersion)) {
                latest
            } else {
                null
            }
        }
    }

    private fun fetchGitHubLatest(repo: String): ReleaseUpdateInfo? {
        val url = "https://api.github.com/repos/${repo.trim('/')}/releases/latest"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PifuLedger/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("检查更新失败 (HTTP ${resp.code})")
            val parsed = json.decodeFromString<GitHubReleaseResponse>(body)
            val apkAsset = parsed.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: return null
            val cleanVersion = parsed.tagName.trim().removePrefix("v").removePrefix("V")
            return ReleaseUpdateInfo(
                versionName = cleanVersion,
                title = parsed.name.ifBlank { "v$cleanVersion" },
                releaseNotes = parsed.body.ifBlank { "例行功能优化与体验升级" },
                downloadUrl = apkAsset.browserDownloadUrl,
                htmlUrl = parsed.htmlUrl,
                apkSizeBytes = apkAsset.size
            )
        }
    }

    private fun fetchCustomManifest(url: String): ReleaseUpdateInfo {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("检查更新失败 (HTTP ${resp.code})")
            val parsed = json.decodeFromString<CustomManifestResponse>(body)
            val cleanVersion = parsed.version.trim().removePrefix("v").removePrefix("V")
            return ReleaseUpdateInfo(
                versionName = cleanVersion,
                title = parsed.title.ifBlank { "v$cleanVersion" },
                releaseNotes = parsed.notes.ifBlank { "功能优化与问题修复" },
                downloadUrl = parsed.apkUrl,
                htmlUrl = url,
                apkSizeBytes = parsed.size
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: ReleaseUpdateInfo,
        useChinaMirror: Boolean,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached apks before downloading new one
            dir.listFiles()?.forEach { it.delete() }
            val outFile = File(dir, "pifu-ledger-${release.versionName}.apk")

            val candidateUrls = buildList {
                if (useChinaMirror && release.downloadUrl.startsWith("https://github.com/")) {
                    chinaProxyPrefixes.forEach { prefix -> add("$prefix${release.downloadUrl}") }
                }
                add(release.downloadUrl)
            }

            var lastError: Throwable? = null
            for (url in candidateUrls) {
                try {
                    downloadToFile(url, outFile, release.apkSizeBytes, onProgress)
                    if (outFile.length() > 100_000L) {
                        return@runCatching outFile
                    }
                } catch (t: Throwable) {
                    lastError = t
                    outFile.delete()
                }
            }
            throw lastError ?: IOException("下载更新包失败")
        }
    }

    private fun downloadToFile(
        url: String,
        target: File,
        expectedSize: Long,
        onProgress: (Float) -> Unit
    ) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "PifuLedger/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("下载失败 HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("空响应体")
            val total = body.contentLength().takeIf { it > 0L } ?: expectedSize
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0L) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            onProgress(1f)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    internal fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = local.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv > lv) return true
            if (rv < lv) return false
        }
        return false
    }
}
